package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.RefreshWidgetDataUseCase
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.SurfaceMonitoringRepository
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceMonitoringStatus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Entry point for platform push receivers. Parses the backend data payload,
 * publishes it on [PushMessageBus] and refreshes the affected station cache so
 * widgets/watch surfaces render the new availability (plan §I).
 */
@SingleIn(AppScope::class)
@Inject
class PushMessageHandler(
  private val pushMessageBus: PushMessageBus,
  private val stationsRepository: StationsRepository,
  private val refreshWidgetDataUseCase: RefreshWidgetDataUseCase,
  private val surfaceMonitoringRepository: SurfaceMonitoringRepository,
  private val json: Json,
) {
  /** Handles the `data` map of a remote notification. */
  suspend fun onDataMessage(data: Map<String, String>): PushMessage? {
    val payload = data["payload"] ?: return null
    val message = runCatching { json.decodeFromString(PushMessage.serializer(), payload) }.getOrNull() ?: return null
    pushMessageBus.publish(message)
    surfaceMonitoringRepository.bootstrap()

    val alternative = message.alternative?.takeIf { it.stationId.isNotBlank() }
    val stationIdsToRefresh =
      buildList {
        add(message.stationId)
        alternative?.let { add(it.stationId) }
      }.distinct()
    // Refresca estación vigilada y alternativa antes de resolver el nombre y
    // completar; un fallo de red se tolera usando la caché actual.
    runCatching { stationsRepository.refreshAvailability(stationIdsToRefresh) }
      .onFailure { if (it is CancellationException) throw it }

    val terminal = terminalMonitoringUpdate(message)
    val session = surfaceMonitoringRepository.sessionFor(message.stationId)
    if (terminal != null && session != null && shouldCompleteMonitoring(message, session)) {
      val alternativeName = alternative?.let { alt -> resolveStationName(alt.stationId) }
      surfaceMonitoringRepository.completeMonitoringFromPushIfActive(
        stationId = message.stationId,
        expectedWindowId = session.windowId,
        expectedStartedAtEpoch = session.startedAtEpoch,
        status = terminal.status,
        bikesAvailable = terminal.bikesAvailable,
        docksAvailable = terminal.docksAvailable,
        alternativeStationId = alternative?.stationId,
        alternativeStationName = alternativeName,
        alternativeDistanceMeters = alternative?.distanceMeters,
      )
    }
    runCatching { refreshWidgetDataUseCase.execute() }
      .onFailure { if (it is CancellationException) throw it }
    return message
  }

  private suspend fun resolveStationName(stationId: String): String? {
    stationsRepository.stationById(stationId)?.name?.let { return it }
    runCatching { stationsRepository.loadIfNeeded() }
      .onFailure { if (it is CancellationException) throw it }
    return stationsRepository.stationById(stationId)?.name
  }
}

/** Datos que un evento push terminal aporta a la sesión de monitorización. */
internal data class TerminalMonitoringUpdate(
  val status: SurfaceMonitoringStatus,
  val bikesAvailable: Int? = null,
  val docksAvailable: Int? = null,
)

/**
 * Mapea los eventos push terminales de monitorización.
 *
 * - `BIKES_EMPTY` / `BIKES_EQUALS_ZERO` -> [SurfaceMonitoringStatus.ChangedToEmpty]
 *   con `bikesAvailable = 0`.
 * - `DOCKS_EMPTY` / `DOCKS_FULL` / `DOCKS_EQUALS_ZERO` ->
 *   [SurfaceMonitoringStatus.ChangedToFull] con `docksAvailable = 0`.
 * - `STATION_UNAVAILABLE` -> [SurfaceMonitoringStatus.Ended].
 * - Si el evento terminal trae una alternativa con id no en blanco ->
 *   [SurfaceMonitoringStatus.AlternativeAvailable] (conservando los ceros de
 *   bicis/huecos según el tipo de evento).
 *
 * `AVAILABLE` y los eventos `*_LOW` (p. ej. `BIKES_LOW`, `DOCKS_LOW`) no son
 * terminales y no cierran sesiones; cualquier evento desconocido devuelve
 * `null` de forma conservadora.
 */
internal fun terminalMonitoringUpdate(message: PushMessage): TerminalMonitoringUpdate? {
  val event = message.event.trim().uppercase()
  val bikesTerminal = event == "BIKES_EMPTY" || event == "BIKES_EQUALS_ZERO"
  val docksTerminal = event == "DOCKS_EMPTY" || event == "DOCKS_FULL" || event == "DOCKS_EQUALS_ZERO"
  val stationUnavailable = event == "STATION_UNAVAILABLE"
  if (!bikesTerminal && !docksTerminal && !stationUnavailable) return null
  val hasAlternative = message.alternative?.stationId?.isNotBlank() == true
  val status =
    when {
      hasAlternative -> SurfaceMonitoringStatus.AlternativeAvailable
      bikesTerminal -> SurfaceMonitoringStatus.ChangedToEmpty
      docksTerminal -> SurfaceMonitoringStatus.ChangedToFull
      else -> SurfaceMonitoringStatus.Ended
    }
  return TerminalMonitoringUpdate(
    status = status,
    bikesAvailable = 0.takeIf { bikesTerminal },
    docksAvailable = 0.takeIf { docksTerminal },
  )
}

/**
 * Decide si el push debe cerrar la sesión local: el evento debe ser terminal,
 * la sesión debe estar activa y, si ambos existen no vacíos, el `routineId`
 * del push debe coincidir con el `windowId` de la sesión.
 */
internal fun shouldCompleteMonitoring(
  message: PushMessage,
  session: SurfaceMonitoringSession?,
): Boolean {
  if (terminalMonitoringUpdate(message) == null) return false
  if (session == null || !session.isActive) return false
  val pushRoutineId = message.routineId?.takeIf { it.isNotBlank() }
  val sessionWindowId = session.windowId?.takeIf { it.isNotBlank() }
  if (pushRoutineId != null && sessionWindowId != null && pushRoutineId != sessionWindowId) return false
  return true
}
