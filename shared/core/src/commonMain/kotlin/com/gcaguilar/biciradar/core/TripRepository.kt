package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.backend.MonitoringWindowService
import com.gcaguilar.biciradar.core.backend.MonitoringWindowStart
import com.gcaguilar.biciradar.core.backend.PushMessage
import com.gcaguilar.biciradar.core.backend.PushMessageBus
import com.gcaguilar.biciradar.core.backend.TripWindowStore
import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.geo.distanceBetween
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

val MONITORING_DURATION_OPTIONS_SECONDS = listOf(5 * 60, 10 * 60, 15 * 60, 20 * 60)

/** Trip alerts reach 30 min; routine steps keep [MONITORING_DURATION_OPTIONS_SECONDS]. */
val TRIP_ALERT_DURATION_OPTIONS_SECONDS = MONITORING_DURATION_OPTIONS_SECONDS + 30 * 60

data class TripDestination(
  val name: String,
  val location: GeoPoint,
)

data class TripAlert(
  val fullStation: Station,
  val alternativeStation: Station?,
  val alternativeDistanceMeters: Int?,
  /** Backend event that ended the window, e.g. `DOCKS_EMPTY` or `STATION_UNAVAILABLE`. */
  val event: String = "",
)

data class TripMonitoringState(
  val isActive: Boolean = false,
  val remainingSeconds: Int = 0,
  val totalSeconds: Int = 0,
)

/** Why [TripRepository.startMonitoring] could not open a backend window. */
enum class TripMonitoringFailure {
  SignInRequired,

  /** No push token: the backend would have nowhere to deliver the alert. */
  NotificationsUnavailable,
  BackendUnavailable,
}

data class TripState(
  val destination: TripDestination? = null,
  val nearestStationWithSlots: Station? = null,
  val distanceToStation: Int? = null,
  val monitoring: TripMonitoringState = TripMonitoringState(),
  val alert: TripAlert? = null,
  val isSearchingStation: Boolean = false,
  val searchError: String? = null,
  /** Backend monitoring-window id while a trip is being watched. */
  val activeWindowId: String? = null,
  /** Set when the last attempt to start watching failed; nothing is being watched. */
  val monitoringFailure: TripMonitoringFailure? = null,
)

/**
 * Reemplaza la estación elegida por su versión más reciente del listado sin
 * perder la distancia relativa al destino. Si no hay estación o ya no aparece,
 * el estado se queda como está.
 */
internal fun TripState.withFreshStation(stations: List<Station>): TripState {
  val current = nearestStationWithSlots ?: return this
  val fresh = stations.firstOrNull { it.id == current.id } ?: return this
  val updated = fresh.copy(distanceMeters = current.distanceMeters)
  return if (updated == current) this else copy(nearestStationWithSlots = updated)
}

interface TripRepository {
  val state: StateFlow<TripState>

  suspend fun setDestination(
    destination: TripDestination,
    searchRadiusMeters: Int,
  )

  suspend fun selectStation(station: Station) = Unit

  suspend fun startMonitoring(durationSeconds: Int)

  fun stopMonitoring()

  fun clearTrip()

  suspend fun cancelForCityChange() {
    clearTrip()
  }

  fun dismissAlert()

  /** Called by platform (e.g., iOS background task expiry) to do a final check and notify. */
  suspend fun doFinalBackgroundCheck()
}

private data class TripInternalState(
  val trip: TripState = TripState(),
  val stopGeneration: Long = 0L,
  val activeToken: Long? = null,
  val nextToken: Long = 1L,
)

private data class StartBaseOutcome(
  val previousWindowId: String?,
  val previousToken: Long?,
)

private data class StopOutcome(
  val windowId: String?,
  val token: Long?,
)

private data class PushOutcome(
  val windowId: String,
  val token: Long?,
)

@OptIn(ExperimentalForInheritanceCoroutinesApi::class)
private class TripStateFlow(
  private val source: StateFlow<TripInternalState>,
) : StateFlow<TripState> {
  override val value: TripState
    get() = source.value.trip

  override val replayCache: List<TripState>
    get() = listOf(value)

  override suspend fun collect(collector: FlowCollector<TripState>): Nothing {
    source.collect { internal -> collector.emit(internal.trip) }
    error("StateFlow collection completed unexpectedly")
  }
}

/**
 * Implementación de TripRepository.
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class TripRepositoryImpl(
  private val stationsRepository: StationsRepository,
  private val engagementRepository: EngagementRepository,
  private val scope: CoroutineScope,
  private val pushMessageBus: PushMessageBus,
  private val tripWindowStore: TripWindowStore,
  private val monitoringWindowService: MonitoringWindowService,
) : TripRepository {
  private val internalState = MutableStateFlow(TripInternalState())
  override val state: StateFlow<TripState> = TripStateFlow(internalState)

  private val countdownJobs = MutableStateFlow<Map<Long, Job>>(emptyMap())
  private val startGate = MonitoringGate<Pair<Long, Int>, Unit>()

  init {
    // A trip does not survive process death: any persisted window is orphaned.
    val orphanWindow = tripWindowStore.current()
    if (orphanWindow != null) {
      scope.launch {
        monitoringWindowService.cancel(orphanWindow.windowId)
        tripWindowStore.clear(orphanWindow.windowId)
      }
    }
    scope.launch {
      pushMessageBus.messages.collect(::handlePush)
    }
    // Mantén la estación elegida al día cuando llega un refresco de disponibilidad.
    scope.launch {
      stationsRepository.state.collect { stationsState ->
        mutateInternal { current ->
          current.copy(trip = current.trip.withFreshStation(stationsState.stations)) to Unit
        }
      }
    }
  }

  private fun <R> mutateInternal(transform: (TripInternalState) -> Pair<TripInternalState, R>): R {
    while (true) {
      val current = internalState.value
      val (next, result) = transform(current)
      if (next == current) return result
      if (internalState.compareAndSet(current, next)) return result
    }
  }

  private fun removeCountdownJob(token: Long): Job? {
    while (true) {
      val current = countdownJobs.value
      val job = current[token] ?: return null
      val next = current - token
      if (countdownJobs.compareAndSet(current, next)) return job
    }
  }

  private fun cancelCountdownJob(token: Long?) {
    if (token == null) return
    removeCountdownJob(token)?.cancel()
  }

  private fun isWindowActive(
    token: Long,
    windowId: String,
  ): Boolean {
    val current = internalState.value
    return current.activeToken == token &&
      current.trip.activeWindowId == windowId &&
      current.trip.monitoring.isActive
  }

  override suspend fun setDestination(
    destination: TripDestination,
    searchRadiusMeters: Int,
  ) {
    stopMonitoring()
    mutateInternal { current ->
      current.copy(
        trip =
          current.trip.copy(
            destination = destination,
            nearestStationWithSlots = null,
            distanceToStation = null,
            alert = null,
            isSearchingStation = true,
            searchError = null,
          ),
      ) to Unit
    }
    findNearestStation(destination.location, searchRadiusMeters)
  }

  override suspend fun selectStation(station: Station) {
    stopMonitoring()
    val destination = internalState.value.trip.destination
    val distanceMeters =
      destination
        ?.let { distanceBetween(it.location, station.location) }
        ?: station.distanceMeters

    mutateInternal { current ->
      current.copy(
        trip =
          current.trip.copy(
            nearestStationWithSlots = station.copy(distanceMeters = distanceMeters),
            distanceToStation = distanceMeters,
            alert = null,
            isSearchingStation = false,
            searchError = null,
          ),
      ) to Unit
    }
  }

  private suspend fun findNearestStation(
    location: GeoPoint,
    searchRadiusMeters: Int,
  ) {
    val stations = stationsRepository.state.value.stations
    if (stations.isEmpty()) {
      mutateInternal { current ->
        current.copy(
          trip =
            current.trip.copy(
              isSearchingStation = false,
              searchError = "No station data available",
            ),
        ) to Unit
      }
      return
    }

    // Recalculate distances relative to the destination
    val stationsWithDistance =
      stations
        .map { station ->
          station.copy(distanceMeters = distanceBetween(location, station.location))
        }.sortedBy { it.distanceMeters }

    val selection =
      selectNearbyStationWithSlots(
        stations = stationsWithDistance,
        searchRadiusMeters = searchRadiusMeters,
      )
    val chosen = selection.highlightedStation

    if (chosen == null) {
      mutateInternal { current ->
        current.copy(
          trip =
            current.trip.copy(
              isSearchingStation = false,
              searchError = "No stations with free slots nearby",
            ),
        ) to Unit
      }
      return
    }

    mutateInternal { current ->
      current.copy(
        trip =
          current.trip.copy(
            nearestStationWithSlots = chosen,
            distanceToStation = chosen.distanceMeters,
            isSearchingStation = false,
            searchError = null,
          ),
      ) to Unit
    }
  }

  override suspend fun startMonitoring(durationSeconds: Int) {
    val requestGeneration = internalState.value.stopGeneration
    startGate.withLock(requestGeneration to durationSeconds) {
      if (internalState.value.stopGeneration != requestGeneration) return@withLock
      val station = internalState.value.trip.nearestStationWithSlots ?: return@withLock

      val begin =
        mutateInternal { current ->
          if (current.stopGeneration != requestGeneration) {
            current to null
          } else {
            val previousWindowId = current.trip.activeWindowId
            val previousToken = current.activeToken
            val cleared =
              current.copy(
                trip =
                  current.trip.copy(
                    activeWindowId = null,
                    monitoring = TripMonitoringState(isActive = false),
                    monitoringFailure = null,
                  ),
                activeToken = null,
              )
            cleared to StartBaseOutcome(previousWindowId = previousWindowId, previousToken = previousToken)
          }
        } ?: return@withLock
      cancelCountdownJob(begin.previousToken)
      begin.previousWindowId?.let { previousWindowId ->
        tripWindowStore.clear(previousWindowId)
        monitoringWindowService.cancel(previousWindowId)
        if (internalState.value.stopGeneration != requestGeneration) return@withLock
      }

      // The backend watches the station during an ephemeral window. `threshold = 1`
      // makes the detector emit only `DOCKS_EMPTY`, matching the previous
      // "alert when the station fills up" behaviour (plan §H). Without a window
      // nothing would ever notify the user, so a failure is reported instead of
      // showing a countdown that watches nothing.
      val start =
        monitoringWindowService.start(
          stationId = station.id,
          durationSeconds = durationSeconds,
          kind = SurfaceMonitoringKind.Docks,
          threshold = 1,
        )
      if (internalState.value.stopGeneration != requestGeneration) {
        if (start is MonitoringWindowStart.Started) {
          monitoringWindowService.cancel(start.windowId)
        }
        return@withLock
      }
      val windowId =
        when (start) {
          is MonitoringWindowStart.Started -> {
            start.windowId
          }

          is MonitoringWindowStart.Failed -> {
            mutateInternal { current ->
              if (current.stopGeneration != requestGeneration) {
                current to Unit
              } else {
                current.copy(
                  trip =
                    current.trip.copy(
                      monitoring = TripMonitoringState(isActive = false),
                      monitoringFailure = start.failure,
                    ),
                ) to Unit
              }
            }
            return@withLock
          }
        }

      val token =
        mutateInternal { current ->
          if (current.stopGeneration != requestGeneration) {
            current to null
          } else {
            val nextToken = current.nextToken
            val updatedTrip =
              current.trip.copy(
                alert = null,
                activeWindowId = windowId,
                monitoringFailure = null,
                monitoring =
                  TripMonitoringState(
                    isActive = true,
                    remainingSeconds = durationSeconds,
                    totalSeconds = durationSeconds,
                  ),
              )
            current.copy(
              trip = updatedTrip,
              activeToken = nextToken,
              nextToken = nextToken + 1L,
            ) to nextToken
          }
        }
      if (token == null) {
        monitoringWindowService.cancel(windowId)
        return@withLock
      }

      tripWindowStore.save(windowId = windowId, stationId = station.id, startedAt = currentTimeMs())
      if (!isWindowActive(token, windowId)) {
        tripWindowStore.clear(windowId)
        return@withLock
      }

      val countdownJob =
        scope.launch {
          runCountdown(
            token = token,
            windowId = windowId,
            durationSeconds = durationSeconds,
          )
        }
      countdownJobs.update { it + (token to countdownJob) }
      if (!isWindowActive(token, windowId)) {
        cancelCountdownJob(token)
      }
    }
  }

  private suspend fun runCountdown(
    token: Long,
    windowId: String,
    durationSeconds: Int,
  ) {
    if (durationSeconds <= 0) {
      expireMonitoring(token, windowId)
      return
    }
    var remaining = durationSeconds
    while (remaining > 0) {
      delay(1_000L)
      remaining -= 1
      val active =
        mutateInternal { current ->
          if (
            current.activeToken != token ||
            current.trip.activeWindowId != windowId ||
            !current.trip.monitoring.isActive
          ) {
            current to false
          } else {
            current.copy(
              trip =
                current.trip.copy(
                  monitoring = current.trip.monitoring.copy(remainingSeconds = remaining),
                ),
            ) to true
          }
        }
      if (!active) return
    }
    expireMonitoring(token, windowId)
  }

  private suspend fun expireMonitoring(
    token: Long,
    windowId: String,
  ) {
    val expired =
      mutateInternal { current ->
        if (
          current.activeToken != token ||
          current.trip.activeWindowId != windowId ||
          !current.trip.monitoring.isActive
        ) {
          current to false
        } else {
          current.copy(
            trip =
              current.trip.copy(
                monitoring = TripMonitoringState(isActive = false),
                activeWindowId = null,
                monitoringFailure = null,
              ),
            stopGeneration = current.stopGeneration + 1L,
            activeToken = null,
          ) to true
        }
      }
    if (!expired) return
    removeCountdownJob(token)
    tripWindowStore.clear(windowId)
    scope.launch { monitoringWindowService.cancel(windowId) }
    engagementRepository.markMonitoringCompleted()
  }

  /** Terminal push for the active trip window: surface the alternative and cancel early. */
  private suspend fun handlePush(message: PushMessage) {
    if (message.event !in TERMINAL_TRIP_EVENTS) return
    val windowId = message.routineId ?: return
    val current = internalState.value.trip
    if (current.activeWindowId != windowId) return

    val fullStation =
      current.nearestStationWithSlots
        ?.copy(slotsFree = 0)
        ?: stationFor(message.stationId)
        ?: return
    val alternative = message.alternative?.let(::stationFor)
    val outcome =
      mutateInternal { state ->
        if (state.trip.activeWindowId != windowId) {
          state to null
        } else {
          val updatedTrip =
            state.trip.copy(
              monitoring = TripMonitoringState(isActive = false),
              activeWindowId = null,
              alert =
                TripAlert(
                  fullStation = fullStation,
                  alternativeStation = alternative,
                  alternativeDistanceMeters = message.alternative?.distanceMeters,
                  event = message.event,
                ),
            )
          state.copy(trip = updatedTrip, activeToken = null) to
            PushOutcome(windowId = windowId, token = state.activeToken)
        }
      } ?: return
    cancelCountdownJob(outcome.token)
    tripWindowStore.clear(outcome.windowId)
    scope.launch { monitoringWindowService.cancel(outcome.windowId) }
    engagementRepository.markMonitoringCompleted()
  }

  private fun stationFor(stationId: String): Station? =
    stationsRepository.state.value.stations
      .firstOrNull { it.id == stationId }

  private fun stationFor(alternative: com.gcaguilar.biciradar.core.backend.PushAlternative): Station? {
    val existing = stationFor(alternative.stationId)
    return if (existing != null) {
      existing.copy(
        bikesAvailable = alternative.bikesAvailable,
        slotsFree = alternative.slotsFree,
        distanceMeters = alternative.distanceMeters,
      )
    } else {
      null
    }
  }

  override fun stopMonitoring() {
    stop(clear = false)
  }

  override fun clearTrip() {
    stop(clear = true)
  }

  override suspend fun cancelForCityChange() {
    val windowId = stop(clear = true)
    if (windowId != null) monitoringWindowService.cancel(windowId)
  }

  private fun stop(clear: Boolean): String? {
    val outcome =
      mutateInternal { current ->
        val windowId = current.trip.activeWindowId
        val token = current.activeToken
        val updated =
          current.copy(
            trip =
              if (clear) {
                TripState()
              } else {
                current.trip.copy(
                  monitoring = TripMonitoringState(isActive = false),
                  activeWindowId = null,
                  monitoringFailure = null,
                )
              },
            stopGeneration = current.stopGeneration + 1L,
            activeToken = null,
          )
        updated to StopOutcome(windowId = windowId, token = token)
      }
    cancelCountdownJob(outcome.token)
    outcome.windowId?.let { windowId ->
      tripWindowStore.clear(windowId)
      scope.launch { monitoringWindowService.cancel(windowId) }
    }
    return outcome.windowId
  }

  override fun dismissAlert() {
    mutateInternal { current ->
      current.copy(trip = current.trip.copy(alert = null)) to Unit
    }
  }

  /**
   * The backend guarantees window expiry, so there is no device-side final
   * check anymore; kept for API compatibility with the iOS background task.
   */
  override suspend fun doFinalBackgroundCheck() = Unit

  private companion object {
    val TERMINAL_TRIP_EVENTS = setOf("DOCKS_EMPTY", "DOCKS_FULL", "STATION_UNAVAILABLE")
  }
}
