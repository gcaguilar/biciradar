package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.backend.MonitoringWindowService
import com.gcaguilar.biciradar.core.backend.MonitoringWindowStart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private fun session(
  stationId: String,
  windowId: String,
) = SurfaceMonitoringSession(
  stationId = stationId,
  stationName = stationId,
  cityId = City.ZARAGOZA.id,
  kind = SurfaceMonitoringKind.Docks,
  status = SurfaceMonitoringStatus.Monitoring,
  bikesAvailable = 5,
  docksAvailable = 4,
  statusLevel = SurfaceStatusLevel.Good,
  startedAtEpoch = 1L,
  expiresAtEpoch = 600_000L,
  lastUpdatedEpoch = 1L,
  isActive = true,
  windowId = windowId,
)

class StationMonitoringCoordinationTest {
  @Test
  fun `stop waits for in-flight start and cancels the new window`() =
    runTest {
      val repository = CoordinatedMonitoringRepository()
      val windowService = CoordinatedWindowService()
      windowService.gate = CompletableDeferred()
      val startUseCase = StartStationMonitoring(repository, windowService)
      val stopUseCase = StopStationMonitoring(repository, windowService)

      val start = async { startUseCase.execute(stationId = "station-42") }
      runCurrent()
      assertEquals(1, windowService.enteredCount)
      assertEquals(0, repository.startCalls)

      val stop = async { stopUseCase.execute() }
      runCurrent()
      assertTrue(windowService.cancelledWindowIds.isEmpty())

      windowService.gate?.complete(Unit)
      runCurrent()
      val started = start.await()
      stop.await()

      assertTrue(started)
      assertEquals(1, repository.startCalls)
      assertEquals(listOf("window-1"), windowService.cancelledWindowIds)
      assertTrue(repository.stopCalled)
      assertFalse(repository.sessionFor("station-42")?.isActive == true)
    }

  @Test
  fun `cancel during local start releases only the uncommitted window`() =
    runTest {
      val repository = CoordinatedMonitoringRepository()
      val service = CoordinatedWindowService()
      val start = StartStationMonitoring(repository, service)
      assertTrue(start.execute("station-42"))
      repository.startGate = CompletableDeferred()
      val replacement = async { start.execute("station-42") }
      runCurrent()
      assertEquals(2, repository.startCalls)
      replacement.cancelAndJoin()

      assertEquals(listOf("window-2"), service.cancelledWindowIds)
      assertEquals("window-1", repository.sessionFor("station-42")?.windowId)
    }

  @Test
  fun `failed replacement leaves previous session and window untouched`() =
    runTest {
      val repository = CoordinatedMonitoringRepository()
      val windowService = CoordinatedWindowService()
      val startUseCase = StartStationMonitoring(repository, windowService)
      val stopUseCase = StopStationMonitoring(repository, windowService)

      assertTrue(startUseCase.execute(stationId = "station-42"))
      windowService.results += MonitoringWindowStart.Failed(TripMonitoringFailure.BackendUnavailable)

      assertFalse(startUseCase.execute(stationId = "station-42"))

      val session = repository.sessionFor("station-42")
      assertEquals("window-1", session?.windowId)
      assertTrue(session?.isActive == true)
      assertTrue(windowService.cancelledWindowIds.isEmpty())
      assertEquals(1, repository.startCalls)

      stopUseCase.execute()
      assertEquals(listOf("window-1"), windowService.cancelledWindowIds)
    }

  @Test
  fun `repository start failure cancels only the new window and keeps previous session`() =
    runTest {
      val repository = CoordinatedMonitoringRepository()
      val windowService = CoordinatedWindowService()
      val startUseCase = StartStationMonitoring(repository, windowService)

      assertTrue(startUseCase.execute(stationId = "station-42"))
      repository.startResults += false

      assertFalse(startUseCase.execute(stationId = "station-42"))

      val session = repository.sessionFor("station-42")
      assertEquals("window-1", session?.windowId)
      assertTrue(session?.isActive == true)
      assertEquals(listOf("window-2"), windowService.cancelledWindowIds)
    }

  @Test
  fun `city reset cancels trip and surface windows and clears local monitoring`() =
    runTest {
      var tripCancelled = false
      val trip =
        object : TripRepository {
          var current = TripState(activeWindowId = "trip-window")

          override val state: StateFlow<TripState> = MutableStateFlow(current)

          override suspend fun setDestination(
            destination: TripDestination,
            searchRadiusMeters: Int,
          ) = Unit

          override suspend fun startMonitoring(durationSeconds: Int) = Unit

          override fun stopMonitoring() = Unit

          override fun clearTrip() = Unit

          override suspend fun cancelForCityChange() {
            tripCancelled = true
            current = TripState()
          }

          override fun dismissAlert() = Unit

          override suspend fun doFinalBackgroundCheck() = Unit
        }
      var cleared = false
      val monitoring =
        object : SurfaceMonitoringRepository by CoordinatedMonitoringRepository() {
          override fun activeSessions(): List<SurfaceMonitoringSession> = listOf(session("station-1", "surface-window"))

          override suspend fun clearMonitoring() {
            cleared = true
          }
        }
      val cancelled = mutableListOf<String>()
      val windows =
        object : MonitoringWindowService {
          override suspend fun start(
            stationId: String,
            durationSeconds: Int,
            kind: SurfaceMonitoringKind,
            threshold: Int?,
          ): MonitoringWindowStart = MonitoringWindowStart.Failed(TripMonitoringFailure.BackendUnavailable)

          override suspend fun cancel(windowId: String) {
            cancelled += windowId
          }
        }

      CancelCityMonitoring(trip, monitoring, windows).execute()

      assertTrue(tripCancelled)
      assertTrue(cleared)
      assertEquals(listOf("surface-window"), cancelled)
    }
}

private class CoordinatedWindowService : MonitoringWindowService {
  var gate: CompletableDeferred<Unit>? = null
  var enteredCount = 0
  var startCount = 0
  val results = mutableListOf<MonitoringWindowStart>()
  val cancelledWindowIds = mutableListOf<String>()

  override suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int?,
  ): MonitoringWindowStart {
    enteredCount += 1
    gate?.await()
    startCount += 1
    return results.removeFirstOrNull() ?: MonitoringWindowStart.Started("window-$startCount")
  }

  override suspend fun cancel(windowId: String) {
    yield()
    cancelledWindowIds += windowId
  }
}

private class CoordinatedMonitoringRepository : SurfaceMonitoringRepository {
  private val mutableState = MutableStateFlow<Map<String, SurfaceMonitoringSession>>(emptyMap())
  private var sessionCounter = 0L
  var startGate: CompletableDeferred<Unit>? = null
  var startCalls = 0
  var stopCalled = false
  val startResults = mutableListOf<Boolean>()

  override val state: StateFlow<Map<String, SurfaceMonitoringSession>> = mutableState

  override suspend fun bootstrap() = Unit

  override suspend fun startMonitoring(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    windowId: String?,
  ): Boolean {
    startCalls += 1
    startGate?.await()
    if (startResults.isNotEmpty() && !startResults.removeFirst()) return false
    sessionCounter += 1L
    val session =
      SurfaceMonitoringSession(
        stationId = stationId,
        stationName = stationId,
        cityId = City.ZARAGOZA.id,
        kind = kind,
        status = SurfaceMonitoringStatus.Monitoring,
        bikesAvailable = 5,
        docksAvailable = 4,
        statusLevel = SurfaceStatusLevel.Good,
        startedAtEpoch = sessionCounter,
        expiresAtEpoch = durationSeconds.toLong() * 1_000L,
        lastUpdatedEpoch = sessionCounter,
        isActive = true,
        windowId = windowId,
      )
    mutableState.value = mutableState.value + (stationId to session)
    return true
  }

  override suspend fun startMonitoringFavoriteStation(
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
  ): Boolean = false

  override fun stopMonitoring(stationId: String?) {
    stopCalled = true
    if (stationId == null) {
      mutableState.value =
        mutableState.value.mapValues { (_, session) ->
          session.copy(isActive = false, status = SurfaceMonitoringStatus.Ended)
        }
    } else {
      mutableState.value =
        mutableState.value.mapValues { (id, session) ->
          if (id == stationId) session.copy(isActive = false, status = SurfaceMonitoringStatus.Ended) else session
        }
    }
  }

  override suspend fun applyRemoteSessions(sessions: List<SurfaceMonitoringSession>) = Unit

  override suspend fun clearMonitoring() {
    mutableState.value = emptyMap()
  }

  override fun sessionFor(stationId: String): SurfaceMonitoringSession? = mutableState.value[stationId]

  override fun activeSessions(): List<SurfaceMonitoringSession> = mutableState.value.values.filter { it.isActive }
}
