package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.geo.distanceBetween
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Gestiona una o varias sesiones de monitorización concurrentes, indexadas por
 * `stationId`. Una rutina puede arrancar varias estaciones a la vez.
 *
 * Desde la migración al backend la comprobación real de estaciones vive en el
 * servidor y los avisos llegan por push: aquí sólo queda el estado de
 * visualización (cuenta atrás, caducidad y persistencia para widgets/reloj).
 */
interface SurfaceMonitoringRepository {
  /** Sesiones conocidas por estación (activas y finalizadas recientes). */
  val state: StateFlow<Map<String, SurfaceMonitoringSession>>

  suspend fun bootstrap()

  suspend fun startMonitoring(
    stationId: String,
    durationSeconds: Int = DEFAULT_SURFACE_MONITORING_DURATION_SECONDS,
    kind: SurfaceMonitoringKind = SurfaceMonitoringKind.Docks,
    /** Ventana de backend ya abierta para esta estación, si la hay. */
    windowId: String? = null,
  ): Boolean

  suspend fun startMonitoringFavoriteStation(
    durationSeconds: Int = DEFAULT_SURFACE_MONITORING_DURATION_SECONDS,
    kind: SurfaceMonitoringKind = SurfaceMonitoringKind.Docks,
  ): Boolean

  /** Detiene la sesión activa de [stationId], o todas las activas si es `null`. */
  fun stopMonitoring(stationId: String? = null)

  /**
   * Cierra la sesión de [stationId] a partir de un push terminal del backend,
   * conservando el estado final y la alternativa sugerida para que las
   * superficies (Live Activity, notificación persistente, reloj) muestren el
   * resultado en lugar de un simple "finalizada".
   *
   * La alternativa se reemplaza de forma atómica: si no se aporta
   * `alternativeStationId`, se limpian sus tres campos; nunca se mezcla un id
   * nuevo con nombre/distancia de una alternativa anterior. Marca la
   * monitorización como completada en engagement igual que el fin por
   * caducidad.
   */
  suspend fun completeMonitoringFromPush(
    stationId: String,
    status: SurfaceMonitoringStatus,
    bikesAvailable: Int? = null,
    docksAvailable: Int? = null,
    alternativeStationId: String? = null,
    alternativeStationName: String? = null,
    alternativeDistanceMeters: Int? = null,
  ) {
    stopMonitoring(stationId)
  }

  /**
   * Reemplaza el estado local con las sesiones visibles publicadas por el
   * teléfono (activas y terminales recientes). El teléfono es la fuente de
   * verdad: las sesiones que no vengan en [sessions] se retiran, y las que
   * vengan arrancan su cuenta atrás.
   */
  suspend fun applyRemoteSessions(sessions: List<SurfaceMonitoringSession>)

  suspend fun clearMonitoring()

  fun sessionFor(stationId: String): SurfaceMonitoringSession?

  fun activeSessions(): List<SurfaceMonitoringSession>
}

/**
 * Implementación de SurfaceMonitoringRepository.
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 *
 * Todas las mutaciones de estado usan [MutableStateFlow.update] (atómico) y
 * las escrituras del snapshot se serializan con [saveSessions] para que dos
 * pushes/expiración concurrentes no se pisen; el mutex de guardado no se usa
 * para mutar estado ni se mantiene ningún lock mientras corren los workers.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class SurfaceMonitoringRepositoryImpl(
  private val favoritesRepository: FavoritesRepository,
  private val engagementRepository: EngagementRepository,
  private val scope: CoroutineScope,
  private val settingsRepository: SettingsRepository,
  private val stationsRepository: StationsRepository,
  private val surfaceSnapshotRepository: SurfaceSnapshotRepository,
) : SurfaceMonitoringRepository {
  private val mutableState = MutableStateFlow<Map<String, SurfaceMonitoringSession>>(emptyMap())
  private val countdownJobs = MutableStateFlow<Map<String, Job>>(emptyMap())

  @kotlin.concurrent.Volatile private var bootstrapped = false
  private val bootstrapMutex = Mutex()
  private val saveMutex = Mutex()

  override val state: StateFlow<Map<String, SurfaceMonitoringSession>> = mutableState.asStateFlow()

  override suspend fun bootstrap() {
    if (bootstrapped) return
    bootstrapMutex.withLock {
      if (bootstrapped) return
      surfaceSnapshotRepository.bootstrap()
      val bundle = surfaceSnapshotRepository.currentBundle()
      val persistedAll =
        bundle?.monitoringSessions?.takeIf { it.isNotEmpty() }
          ?: listOfNotNull(bundle?.monitoringSession)
      val nowEpoch = currentTimeMs()
      val persisted = retainVisibleMonitoringSessions(persistedAll, nowEpoch)
      val restored = mutableMapOf<String, SurfaceMonitoringSession>()
      persisted.forEach { session ->
        when {
          session.isActive && session.expiresAtEpoch > nowEpoch -> {
            restored[session.stationId] = session
          }

          session.isActive -> {
            restored[session.stationId] =
              session
                .completeWith(
                  status = SurfaceMonitoringStatus.Expired,
                  lastUpdatedEpoch = nowEpoch,
                )
          }

          else -> {
            restored[session.stationId] = session
          }
        }
      }
      mutableState.update { restored }
      bootstrapped = true
      restored.filterValues { it.isActive }.keys.forEach(::startWorkers)
      if (persisted.size != persistedAll.size || persisted.any { it.isActive && it.expiresAtEpoch <= nowEpoch }) {
        saveSessions()
      }
    }
  }

  override suspend fun startMonitoring(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    windowId: String?,
  ): Boolean {
    if (!bootstrapped) bootstrap()
    stationsRepository.loadIfNeeded()
    val station = stationsRepository.stationById(stationId) ?: return false
    val nowEpoch = currentTimeMs()
    val session =
      SurfaceMonitoringSession(
        stationId = station.id,
        stationName = station.name,
        cityId = settingsRepository.currentSelectedCity().id,
        kind = kind,
        status = SurfaceMonitoringStatus.Monitoring,
        bikesAvailable = station.bikesAvailable,
        docksAvailable = station.slotsFree,
        statusLevel = station.surfaceStatusLevel(),
        startedAtEpoch = nowEpoch,
        expiresAtEpoch = nowEpoch + (durationSeconds.coerceAtLeast(60) * 1000L),
        lastUpdatedEpoch = nowEpoch,
        isActive = true,
        windowId = windowId,
      )
    cancelWorkers(station.id)
    mutableState.update { current -> normalizeState(current + (station.id to session), nowEpoch) }
    saveSessions()
    startWorkers(station.id)
    return true
  }

  override suspend fun startMonitoringFavoriteStation(
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
  ): Boolean {
    if (!bootstrapped) bootstrap()
    stationsRepository.loadIfNeeded()
    val stations = stationsRepository.state.value.stations
    val homeStationId = favoritesRepository.currentHomeStationId()
    val favoriteStationId =
      when {
        homeStationId != null && stations.any { it.id == homeStationId } -> homeStationId
        else -> stations.firstOrNull { favoritesRepository.isFavorite(it.id) }?.id
      } ?: return false
    return startMonitoring(favoriteStationId, durationSeconds, kind)
  }

  override fun stopMonitoring(stationId: String?) {
    val nowEpoch = currentTimeMs()
    var stoppedStationIds: List<String> = emptyList()
    mutableState.update { current ->
      val targets =
        if (stationId == null) {
          current.values.filter { it.isActive }
        } else {
          listOfNotNull(current[stationId]?.takeIf { it.isActive })
        }
      stoppedStationIds = targets.map { it.stationId }
      if (targets.isEmpty()) {
        current
      } else {
        val updated = current.toMutableMap()
        targets.forEach { session ->
          updated[session.stationId] =
            session.completeWith(
              status = SurfaceMonitoringStatus.Ended,
              lastUpdatedEpoch = nowEpoch,
            )
        }
        normalizeState(updated, nowEpoch)
      }
    }
    if (stoppedStationIds.isEmpty()) return
    stoppedStationIds.forEach(::cancelWorkers)
    scope.launch { saveSessions() }
  }

  override suspend fun completeMonitoringFromPush(
    stationId: String,
    status: SurfaceMonitoringStatus,
    bikesAvailable: Int?,
    docksAvailable: Int?,
    alternativeStationId: String?,
    alternativeStationName: String?,
    alternativeDistanceMeters: Int?,
  ) {
    if (!bootstrapped) bootstrap()
    val nowEpoch = currentTimeMs()
    var completed = false
    mutableState.update { current ->
      val session = current[stationId]
      if (session == null || !session.isActive) {
        completed = false
        current
      } else {
        completed = true
        val completedSession =
          session.completeWith(
            status = status,
            bikesAvailable = bikesAvailable,
            docksAvailable = docksAvailable,
            alternativeStationId = alternativeStationId,
            alternativeStationName = alternativeStationName,
            alternativeDistanceMeters = alternativeDistanceMeters,
            lastUpdatedEpoch = nowEpoch,
          )
        normalizeState(current + (stationId to completedSession), nowEpoch)
      }
    }
    if (!completed) return
    cancelWorkers(stationId)
    saveSessions()
    engagementRepository.markMonitoringCompleted()
  }

  override suspend fun clearMonitoring() {
    cancelAllWorkers()
    mutableState.update { emptyMap() }
    saveSessions()
  }

  override suspend fun applyRemoteSessions(sessions: List<SurfaceMonitoringSession>) {
    if (!bootstrapped) bootstrap()
    val nowEpoch = currentTimeMs()
    val normalized =
      sessions.map { session ->
        if (session.isActive && session.expiresAtEpoch <= nowEpoch) {
          session.completeWith(
            status = SurfaceMonitoringStatus.Expired,
            lastUpdatedEpoch = nowEpoch,
          )
        } else {
          session
        }
      }
    val visible = retainVisibleMonitoringSessions(normalized, nowEpoch).associateBy { it.stationId }
    cancelAllWorkers()
    mutableState.update { visible }
    visible.values.filter { it.isActive }.forEach { startWorkers(it.stationId) }
    saveSessions()
  }

  override fun sessionFor(stationId: String): SurfaceMonitoringSession? = mutableState.value[stationId]

  override fun activeSessions(): List<SurfaceMonitoringSession> = mutableState.value.values.filter { it.isActive }

  private fun startWorkers(stationId: String) {
    val job =
      scope.launch(start = CoroutineStart.LAZY) {
        while (true) {
          delay(1_000L)
          val current = mutableState.value[stationId] ?: break
          if (!current.isActive) break
          if (current.remainingSeconds() <= 0) {
            finishMonitoring(
              stationId = stationId,
              status = SurfaceMonitoringStatus.Expired,
              expectedStartedAtEpoch = current.startedAtEpoch,
              expectedExpiresAtEpoch = current.expiresAtEpoch,
            )
            break
          }
        }
      }
    countdownJobs.update { jobs ->
      jobs[stationId]?.cancel()
      jobs + (stationId to job)
    }
    job.start()
  }

  private suspend fun finishMonitoring(
    stationId: String,
    status: SurfaceMonitoringStatus,
    expectedStartedAtEpoch: Long,
    expectedExpiresAtEpoch: Long,
  ) {
    val nowEpoch = currentTimeMs()
    var finished = false
    mutableState.update { current ->
      val session = current[stationId]
      val matchesExpected =
        session != null &&
          session.isActive &&
          session.startedAtEpoch == expectedStartedAtEpoch &&
          session.expiresAtEpoch == expectedExpiresAtEpoch
      if (!matchesExpected) {
        finished = false
        current
      } else {
        finished = true
        val completedSession =
          session.completeWith(
            status = status,
            lastUpdatedEpoch = nowEpoch,
          )
        normalizeState(current + (stationId to completedSession), nowEpoch)
      }
    }
    if (!finished) return
    cancelWorkers(stationId)
    saveSessions()
    engagementRepository.markMonitoringCompleted()
  }

  private suspend fun saveSessions() {
    saveMutex.withLock {
      // Se lee el estado más reciente dentro del lock de guardado: si otra
      // mutación ocurrió mientras se escribía el snapshot anterior, esta
      // escritura la incluye y nunca persiste un mapa más viejo.
      val snapshot = mutableState.value.values.toList()
      surfaceSnapshotRepository.saveMonitoringSessions(snapshot)
    }
  }

  private fun cancelWorkers(stationId: String) {
    countdownJobs.update { jobs ->
      jobs[stationId]?.cancel()
      jobs - stationId
    }
  }

  private fun cancelAllWorkers() {
    countdownJobs.update { jobs ->
      jobs.values.forEach { it.cancel() }
      emptyMap()
    }
  }

  /**
   * Aplica la política de retención al mapa en memoria (activas primero y
   * terminales recientes), podando terminales antiguas para que el estado no
   * crezca indefinidamente.
   */
  private fun normalizeState(
    sessions: Map<String, SurfaceMonitoringSession>,
    nowEpoch: Long,
  ): Map<String, SurfaceMonitoringSession> =
    retainVisibleMonitoringSessions(sessions.values.toList(), nowEpoch)
      .associateBy { it.stationId }
}

/**
 * Cierra una sesión de forma atómica.
 *
 * Si se aporta una alternativa con id no en blanco se reemplazan los tres
 * campos juntos (el nombre/distancia ausentes quedan `null`, nunca heredan los
 * de una alternativa anterior). Si no hay id de alternativa se limpian los tres
 * campos para no dejar restos mezclados.
 */
internal fun SurfaceMonitoringSession.completeWith(
  status: SurfaceMonitoringStatus,
  lastUpdatedEpoch: Long,
  bikesAvailable: Int? = null,
  docksAvailable: Int? = null,
  alternativeStationId: String? = null,
  alternativeStationName: String? = null,
  alternativeDistanceMeters: Int? = null,
): SurfaceMonitoringSession {
  val hasAlternative = !alternativeStationId.isNullOrBlank()
  return copy(
    isActive = false,
    status = status,
    bikesAvailable = bikesAvailable ?: this.bikesAvailable,
    docksAvailable = docksAvailable ?: this.docksAvailable,
    lastUpdatedEpoch = lastUpdatedEpoch,
    alternativeStationId = alternativeStationId.takeIf { hasAlternative },
    alternativeStationName = alternativeStationName.takeIf { hasAlternative },
    alternativeDistanceMeters = alternativeDistanceMeters.takeIf { hasAlternative },
  )
}

internal fun selectAlternativeStation(
  monitoredStation: Station,
  candidates: List<Station>,
  kind: SurfaceMonitoringKind,
  maxRadiusMeters: Int,
): Station? =
  candidates
    .asSequence()
    .filter { it.id != monitoredStation.id }
    .map { candidate ->
      candidate.copy(distanceMeters = distanceBetween(monitoredStation.location, candidate.location))
    }.filter { candidate ->
      candidate.distanceMeters <= maxRadiusMeters &&
        when (kind) {
          SurfaceMonitoringKind.Bikes -> candidate.bikesAvailable > 0
          SurfaceMonitoringKind.Docks -> candidate.slotsFree > 0
        }
    }.sortedWith(
      compareByDescending<Station> {
        when (kind) {
          SurfaceMonitoringKind.Bikes -> it.bikesAvailable
          SurfaceMonitoringKind.Docks -> it.slotsFree
        }
      }.thenBy { it.distanceMeters },
    ).firstOrNull()
