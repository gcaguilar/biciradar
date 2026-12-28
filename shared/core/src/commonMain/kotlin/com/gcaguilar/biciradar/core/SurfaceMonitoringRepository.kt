package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.geo.distanceBetween
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Gestiona una o varias sesiones de monitorización concurrentes, indexadas por
 * `stationId`. Una rutina puede arrancar varias estaciones a la vez.
 *
 * Desde la migración al backend la comprobación real de estaciones vive en el
 * servidor y los avisos llegan por push: aquí sólo queda el estado de
 * visualización (cuenta atrás, caducidad y persistencia para widgets/reloj).
 */
interface SurfaceMonitoringRepository {
  /** Invalidates starts queued or suspended before a clear. */
  val monitoringGeneration: Long
    get() = 0L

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
   * Cierra la sesión de [stationId] sólo si la sesión activa sigue siendo la
   * misma que capturó el push ([expectedWindowId] y [expectedStartedAtEpoch]).
   * Un push antiguo que llega después de reemplazar la monitorización no debe
   * cerrar ni marcar como completada la sesión nueva.
   *
   * La implementación por defecto conserva los fakes existentes validando la
   * sesión antes de delegar en [completeMonitoringFromPush].
   */
  suspend fun completeMonitoringFromPushIfActive(
    stationId: String,
    expectedWindowId: String?,
    expectedStartedAtEpoch: Long,
    status: SurfaceMonitoringStatus,
    bikesAvailable: Int? = null,
    docksAvailable: Int? = null,
    alternativeStationId: String? = null,
    alternativeStationName: String? = null,
    alternativeDistanceMeters: Int? = null,
  ): Boolean {
    val session = sessionFor(stationId) ?: return false
    if (!session.isActive) return false
    if (session.windowId != expectedWindowId || session.startedAtEpoch != expectedStartedAtEpoch) {
      return false
    }
    completeMonitoringFromPush(
      stationId = stationId,
      status = status,
      bikesAvailable = bikesAvailable,
      docksAvailable = docksAvailable,
      alternativeStationId = alternativeStationId,
      alternativeStationName = alternativeStationName,
      alternativeDistanceMeters = alternativeDistanceMeters,
    )
    return true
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

private data class StationMonitoring(
  val session: SurfaceMonitoringSession,
  val revision: Long,
  val worker: Job? = null,
)

private data class MonitoringInternalState(
  val stations: Map<String, StationMonitoring> = emptyMap(),
  val nextRevision: Long = 1L,
  val generation: Long = 0L,
)

private data class StopMonitoringOutcome(
  val stopped: Boolean,
  val workers: List<Job>,
)

private data class CompleteMonitoringOutcome(
  val completed: Boolean,
  val worker: Job?,
)

@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class MonitoringSessionStateFlow(
  private val source: StateFlow<MonitoringInternalState>,
) : StateFlow<Map<String, SurfaceMonitoringSession>> {
  override val value: Map<String, SurfaceMonitoringSession>
    get() = source.value.stations.mapValues { (_, entry) -> entry.session }

  override val replayCache: List<Map<String, SurfaceMonitoringSession>>
    get() = listOf(value)

  override suspend fun collect(collector: FlowCollector<Map<String, SurfaceMonitoringSession>>): Nothing {
    source.collect { internal -> collector.emit(internal.stations.mapValues { (_, entry) -> entry.session }) }
    error("StateFlow collection completed unexpectedly")
  }
}

/**
 * Implementación de SurfaceMonitoringRepository.
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 *
 * El estado de sesiones y sus workers viven en un único [MutableStateFlow] que
 * se muta con CAS: cada transición actualiza sesión y worker a la vez, de modo
 * que [stopMonitoring] puede ser síncrono sin locks ni esperas activas. Las
 * escrituras del snapshot se serializan aparte con [saveMutex] y se hacen fuera
 * de cualquier mutación de estado para no retener locks durante suspensión/IO.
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
  private val internalState = MutableStateFlow(MonitoringInternalState())
  override val state: StateFlow<Map<String, SurfaceMonitoringSession>> = MonitoringSessionStateFlow(internalState)

  override val monitoringGeneration: Long
    get() = internalState.value.generation

  @kotlin.concurrent.Volatile private var bootstrapped = false
  private val bootstrapMutex = Mutex()
  private val saveMutex = Mutex()

  private fun <R> mutateInternal(transform: (MonitoringInternalState) -> Pair<MonitoringInternalState, R>): R {
    while (true) {
      val current = internalState.value
      val (next, result) = transform(current)
      if (next == current) return result
      if (internalState.compareAndSet(current, next)) return result
    }
  }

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
      val cityId = settingsRepository.currentSelectedCity().id
      val persisted = retainVisibleMonitoringSessions(persistedAll.filter { it.cityId == cityId }, nowEpoch)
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
      val needsSave =
        persisted.size != persistedAll.size || persisted.any { it.isActive && it.expiresAtEpoch <= nowEpoch }
      val restoredWorkers =
        restored.values
          .filter { it.isActive && it.expiresAtEpoch > nowEpoch }
          .associate { session -> session.stationId to createCountdownJob(session.stationId, session) }
      val previousWorkers =
        mutateInternal { current ->
          var nextRevision = current.nextRevision
          val entries =
            restored.mapValues { (stationId, session) ->
              val revision = nextRevision++
              StationMonitoring(
                session = session,
                revision = revision,
                worker = restoredWorkers[stationId],
              )
            }
          current.copy(stations = entries, nextRevision = nextRevision) to
            current.stations.values.mapNotNull { it.worker }
        }
      previousWorkers.forEach { it.cancel() }
      restoredWorkers.values.forEach { it.start() }
      bootstrapped = true
      if (needsSave) {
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
    val generation = monitoringGeneration
    if (!bootstrapped) bootstrap()
    stationsRepository.loadIfNeeded()
    return startMonitoringLoaded(
      generation = generation,
      stationId = stationId,
      durationSeconds = durationSeconds,
      kind = kind,
      windowId = windowId,
    )
  }

  override suspend fun startMonitoringFavoriteStation(
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
  ): Boolean {
    val generation = monitoringGeneration
    if (!bootstrapped) bootstrap()
    stationsRepository.loadIfNeeded()
    val stations = stationsRepository.state.value.stations
    val homeStationId = favoritesRepository.currentHomeStationId()
    val favoriteStationId =
      when {
        homeStationId != null && stations.any { it.id == homeStationId } -> homeStationId
        else -> stations.firstOrNull { favoritesRepository.isFavorite(it.id) }?.id
      } ?: return false
    // Stations are already loaded above: avoid a second loadIfNeeded inside startMonitoring.
    return startMonitoringLoaded(
      generation = generation,
      stationId = favoriteStationId,
      durationSeconds = durationSeconds,
      kind = kind,
      windowId = null,
    )
  }

  private suspend fun startMonitoringLoaded(
    generation: Long,
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    windowId: String?,
  ): Boolean {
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
    val worker = createCountdownJob(station.id, session)
    val previousWorker =
      mutateInternal { current ->
        if (current.generation != generation) {
          worker.cancel()
          return@mutateInternal current to null
        }
        val revision = current.nextRevision
        val replaced =
          current.stations + (station.id to StationMonitoring(session, revision, worker))
        current.copy(
          stations = normalizeEntries(replaced, nowEpoch),
          nextRevision = revision + 1L,
        ) to current.stations[station.id]?.worker
      }
    if (worker.isCancelled) return false
    previousWorker?.cancel()
    worker.start()
    saveSessions()
    return true
  }

  override fun stopMonitoring(stationId: String?) {
    val nowEpoch = currentTimeMs()
    val outcome =
      mutateInternal { current ->
        val targets =
          if (stationId == null) {
            current.stations.filterValues { it.session.isActive }
          } else {
            current.stations[stationId]
              ?.takeIf { it.session.isActive }
              ?.let { mapOf(stationId to it) }
              .orEmpty()
          }
        if (targets.isEmpty()) {
          current to StopMonitoringOutcome(stopped = false, workers = emptyList())
        } else {
          val updated = current.stations.toMutableMap()
          val workers = mutableListOf<Job>()
          targets.forEach { (id, entry) ->
            val stoppedSession =
              entry.session.completeWith(
                status = SurfaceMonitoringStatus.Ended,
                lastUpdatedEpoch = nowEpoch,
              )
            updated[id] = entry.copy(session = stoppedSession, worker = null)
            entry.worker?.let(workers::add)
          }
          val stoppedState = current.copy(stations = normalizeEntries(updated, nowEpoch))
          stoppedState to StopMonitoringOutcome(stopped = true, workers = workers)
        }
      }
    outcome.workers.forEach { it.cancel() }
    if (!outcome.stopped) return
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
    completeMonitoringInternal(
      stationId = stationId,
      expectedWindowId = null,
      expectedStartedAtEpoch = null,
      matchWindowId = false,
      status = status,
      bikesAvailable = bikesAvailable,
      docksAvailable = docksAvailable,
      alternativeStationId = alternativeStationId,
      alternativeStationName = alternativeStationName,
      alternativeDistanceMeters = alternativeDistanceMeters,
    )
  }

  override suspend fun completeMonitoringFromPushIfActive(
    stationId: String,
    expectedWindowId: String?,
    expectedStartedAtEpoch: Long,
    status: SurfaceMonitoringStatus,
    bikesAvailable: Int?,
    docksAvailable: Int?,
    alternativeStationId: String?,
    alternativeStationName: String?,
    alternativeDistanceMeters: Int?,
  ): Boolean =
    completeMonitoringInternal(
      stationId = stationId,
      expectedWindowId = expectedWindowId,
      expectedStartedAtEpoch = expectedStartedAtEpoch,
      matchWindowId = true,
      status = status,
      bikesAvailable = bikesAvailable,
      docksAvailable = docksAvailable,
      alternativeStationId = alternativeStationId,
      alternativeStationName = alternativeStationName,
      alternativeDistanceMeters = alternativeDistanceMeters,
    )

  private suspend fun completeMonitoringInternal(
    stationId: String,
    expectedWindowId: String?,
    expectedStartedAtEpoch: Long?,
    matchWindowId: Boolean,
    status: SurfaceMonitoringStatus,
    bikesAvailable: Int?,
    docksAvailable: Int?,
    alternativeStationId: String?,
    alternativeStationName: String?,
    alternativeDistanceMeters: Int?,
  ): Boolean {
    if (!bootstrapped) bootstrap()
    val nowEpoch = currentTimeMs()
    val outcome =
      mutateInternal { current ->
        val entry = current.stations[stationId]
        val session = entry?.session
        val matchesExpected =
          session != null &&
            session.isActive &&
            (!matchWindowId || session.windowId == expectedWindowId) &&
            (expectedStartedAtEpoch == null || session.startedAtEpoch == expectedStartedAtEpoch)
        if (!matchesExpected) {
          current to CompleteMonitoringOutcome(completed = false, worker = null)
        } else {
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
          val updatedEntry = entry.copy(session = completedSession, worker = null)
          val updatedStations = normalizeEntries(current.stations + (stationId to updatedEntry), nowEpoch)
          current.copy(stations = updatedStations) to
            CompleteMonitoringOutcome(completed = true, worker = entry.worker)
        }
      }
    outcome.worker?.cancel()
    if (!outcome.completed) return false
    saveSessions()
    engagementRepository.markMonitoringCompleted()
    return true
  }

  override suspend fun clearMonitoring() {
    bootstrap()
    val workers =
      mutateInternal { current ->
        current.copy(stations = emptyMap(), generation = current.generation + 1L) to
          current.stations.values.mapNotNull { it.worker }
      }
    workers.forEach { it.cancel() }
    saveSessions()
  }

  override suspend fun applyRemoteSessions(sessions: List<SurfaceMonitoringSession>) {
    if (!bootstrapped) bootstrap()
    val nowEpoch = currentTimeMs()
    val cityId = settingsRepository.currentSelectedCity().id
    val local = sessions.filter { it.cityId == cityId }
    if (sessions.isNotEmpty() && local.isEmpty()) return
    val normalized =
      local.map { session ->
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
    val newWorkers =
      visible.values
        .filter { it.isActive }
        .associate { session -> session.stationId to createCountdownJob(session.stationId, session) }
    val previousWorkers =
      mutateInternal { current ->
        var nextRevision = current.nextRevision
        val entries =
          visible.mapValues { (stationId, session) ->
            val revision = nextRevision++
            StationMonitoring(
              session = session,
              revision = revision,
              worker = newWorkers[stationId],
            )
          }
        current.copy(stations = entries, nextRevision = nextRevision) to
          current.stations.values.mapNotNull { it.worker }
      }
    previousWorkers.forEach { it.cancel() }
    newWorkers.values.forEach { it.start() }
    saveSessions()
  }

  override fun sessionFor(stationId: String): SurfaceMonitoringSession? =
    internalState.value.stations[stationId]?.session

  override fun activeSessions(): List<SurfaceMonitoringSession> =
    internalState.value.stations.values
      .map { it.session }
      .filter { it.isActive }

  private fun createCountdownJob(
    stationId: String,
    expectedSession: SurfaceMonitoringSession,
  ): Job =
    scope.launch(start = CoroutineStart.LAZY) {
      while (true) {
        delay(1_000L)
        val current = internalState.value.stations[stationId]?.session ?: break
        if (!current.isActive) break
        if (
          current.startedAtEpoch != expectedSession.startedAtEpoch ||
          current.expiresAtEpoch != expectedSession.expiresAtEpoch
        ) {
          break
        }
        if (current.remainingSeconds() <= 0) {
          finishMonitoring(
            stationId = stationId,
            status = SurfaceMonitoringStatus.Expired,
            expectedStartedAtEpoch = expectedSession.startedAtEpoch,
            expectedExpiresAtEpoch = expectedSession.expiresAtEpoch,
          )
          break
        }
      }
    }

  private suspend fun finishMonitoring(
    stationId: String,
    status: SurfaceMonitoringStatus,
    expectedStartedAtEpoch: Long,
    expectedExpiresAtEpoch: Long,
  ) {
    val nowEpoch = currentTimeMs()
    val finished =
      mutateInternal { current ->
        val entry = current.stations[stationId]
        val session = entry?.session
        val matchesExpected =
          session != null &&
            session.isActive &&
            session.startedAtEpoch == expectedStartedAtEpoch &&
            session.expiresAtEpoch == expectedExpiresAtEpoch
        if (!matchesExpected) {
          current to false
        } else {
          val completedSession =
            session.completeWith(
              status = status,
              lastUpdatedEpoch = nowEpoch,
            )
          val updatedEntry = entry.copy(session = completedSession, worker = null)
          val updatedStations = normalizeEntries(current.stations + (stationId to updatedEntry), nowEpoch)
          current.copy(stations = updatedStations) to true
        }
      }
    if (!finished) return
    saveSessions()
    engagementRepository.markMonitoringCompleted()
  }

  private suspend fun saveSessions() {
    // Once published, the mutation must survive cancellation of the caller.
    withContext(NonCancellable) {
      saveMutex.withLock {
        // Se lee el estado más reciente dentro del lock de guardado: si otra
        // mutación ocurrió mientras se escribía el snapshot anterior, esta
        // escritura la incluye y nunca persiste un mapa más viejo.
        val snapshot =
          internalState.value.stations.values
            .map { it.session }
        surfaceSnapshotRepository.saveMonitoringSessions(snapshot)
      }
    }
  }

  private fun normalizeEntries(
    stations: Map<String, StationMonitoring>,
    nowEpoch: Long,
  ): Map<String, StationMonitoring> {
    val normalized = normalizeState(stations.mapValues { (_, entry) -> entry.session }, nowEpoch)
    return normalized.mapValues { (stationId, session) ->
      val entry = stations.getValue(stationId)
      if (entry.session == session) entry else entry.copy(session = session)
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
