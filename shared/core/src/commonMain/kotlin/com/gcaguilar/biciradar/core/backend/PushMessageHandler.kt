package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.RefreshWidgetDataUseCase
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.SurfaceMonitoringRepository
import com.gcaguilar.biciradar.core.SurfaceMonitoringStatus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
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
    // Cada evento cierra la ventana que vigilaba esa estación: las superficies
    // (Live Activity, reloj, widgets y notificación persistente) deben mostrar
    // el resultado terminal en vez de seguir contando atrás.
    val alternative = message.alternative
    val alternativeName =
      alternative?.let { alt ->
        stationsRepository.state.value.stations
          .firstOrNull { it.id == alt.stationId }
          ?.name
      }
    surfaceMonitoringRepository.completeMonitoringFromPush(
      stationId = message.stationId,
      status = terminalMonitoringStatus(message),
      bikesAvailable = 0.takeIf { message.event.startsWith("BIKES_") && message.event.isZeroEvent() },
      docksAvailable = 0.takeIf { message.event.startsWith("DOCKS_") && message.event.isZeroEvent() },
      alternativeStationId = alternative?.stationId,
      alternativeStationName = alternativeName,
      alternativeDistanceMeters = alternative?.distanceMeters,
    )
    runCatching { stationsRepository.refreshAvailability(listOf(message.stationId)) }
    runCatching { refreshWidgetDataUseCase.execute() }
    return message
  }

  private fun String.isZeroEvent(): Boolean = endsWith("EMPTY") || endsWith("FULL") || endsWith("EQUALS_ZERO")

  private fun terminalMonitoringStatus(message: PushMessage): SurfaceMonitoringStatus =
    when {
      message.alternative != null -> {
        SurfaceMonitoringStatus.AlternativeAvailable
      }

      message.event.startsWith("BIKES_") && message.event.isZeroEvent() -> {
        SurfaceMonitoringStatus.ChangedToEmpty
      }

      message.event.startsWith("DOCKS_") && message.event.isZeroEvent() -> {
        SurfaceMonitoringStatus.ChangedToFull
      }

      else -> {
        SurfaceMonitoringStatus.Ended
      }
    }
}
