package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.backend.MonitoringWindowService
import com.gcaguilar.biciradar.core.backend.MonitoringWindowStart
import com.gcaguilar.biciradar.core.backend.PushMessage
import com.gcaguilar.biciradar.core.backend.PushMessageBus
import com.gcaguilar.biciradar.core.backend.TripWindowStore
import com.gcaguilar.biciradar.testutils.FakeEngagementRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TripRepositoryConcurrencyTest {
  @Test
  fun `concurrent trip monitoring starts cancel the previous window and keep one active`() =
    runTest {
      val station =
        Station(
          id = "station-1",
          name = "Plaza Espana",
          address = "Centro",
          location = GeoPoint(41.65, -0.88),
          bikesAvailable = 5,
          slotsFree = 7,
          distanceMeters = 100,
        )
      val stations =
        FakeStationsRepository().apply {
          state.value =
            StationsState(
              stations = listOf(station),
              isLoading = false,
              lastUpdatedEpoch = 1_000L,
            )
        }
      val windowService = DelayedTripWindowService()
      val repository =
        TripRepositoryImpl(
          stationsRepository = stations,
          engagementRepository = FakeEngagementRepository(),
          scope = backgroundScope,
          pushMessageBus = PushMessageBus(),
          tripWindowStore = TripWindowStore(null),
          monitoringWindowService = windowService,
        )
      repository.selectStation(station)

      coroutineScope {
        awaitAll(
          async { repository.startMonitoring(durationSeconds = 600) },
          async { repository.startMonitoring(durationSeconds = 600) },
        )
      }

      assertEquals(2, windowService.startCount)
      assertEquals(listOf("window-1"), windowService.cancelledWindowIds)
      assertEquals("window-2", repository.state.value.activeWindowId)
      assertTrue(repository.state.value.monitoring.isActive)
      assertEquals(600, repository.state.value.monitoring.totalSeconds)
    }

  @Test
  fun `stop invalidates queued start waiting on an in-flight start`() =
    runTest {
      val station = tripTestStation()
      val stations = tripTestStations(station)
      val windowService = GatedTripWindowService()
      val repository = tripTestRepository(stations, windowService, backgroundScope)
      repository.selectStation(station)

      val first = async { repository.startMonitoring(durationSeconds = 600) }
      runCurrent()
      assertEquals(1, windowService.enteredCount)
      val second = async { repository.startMonitoring(durationSeconds = 600) }
      runCurrent()
      assertEquals(1, windowService.enteredCount)

      repository.stopMonitoring()
      windowService.release(0)
      runCurrent()
      first.await()
      second.await()

      assertEquals(1, windowService.startCount)
      assertEquals(listOf("window-1"), windowService.cancelledWindowIds)
      assertNull(repository.state.value.activeWindowId)
      assertFalse(repository.state.value.monitoring.isActive)
    }

  @Test
  fun `stop during in-flight start cancels the started window and stays stopped`() =
    runTest {
      val station = tripTestStation()
      val stations = tripTestStations(station)
      val windowService = GatedTripWindowService()
      val repository = tripTestRepository(stations, windowService, backgroundScope)
      repository.selectStation(station)

      val start = async { repository.startMonitoring(durationSeconds = 600) }
      runCurrent()
      assertEquals(1, windowService.enteredCount)

      repository.stopMonitoring()
      windowService.release(0)
      runCurrent()
      start.await()

      assertEquals(1, windowService.startCount)
      assertEquals(listOf("window-1"), windowService.cancelledWindowIds)
      assertNull(repository.state.value.activeWindowId)
      assertFalse(repository.state.value.monitoring.isActive)
    }

  @Test
  fun `stale countdown does not stop a replacement window`() =
    runTest {
      val station = tripTestStation()
      val stations = tripTestStations(station)
      val windowService = InstantTripWindowService()
      val repository = tripTestRepository(stations, windowService, backgroundScope)
      repository.selectStation(station)

      repository.startMonitoring(durationSeconds = 2)
      runCurrent()
      advanceTimeBy(1_000L)
      runCurrent()
      assertEquals("window-1", repository.state.value.activeWindowId)
      assertEquals(1, repository.state.value.monitoring.remainingSeconds)

      repository.startMonitoring(durationSeconds = 60)
      runCurrent()
      assertEquals("window-2", repository.state.value.activeWindowId)
      assertEquals(60, repository.state.value.monitoring.remainingSeconds)

      advanceTimeBy(1_000L)
      runCurrent()

      assertEquals("window-2", repository.state.value.activeWindowId)
      assertTrue(repository.state.value.monitoring.isActive)
      assertEquals(59, repository.state.value.monitoring.remainingSeconds)
    }

  @Test
  fun `stale push does not cancel a replacement window`() =
    runTest {
      val station = tripTestStation()
      val stations = tripTestStations(station)
      val windowService = InstantTripWindowService()
      val bus = PushMessageBus()
      val repository = tripTestRepository(stations, windowService, backgroundScope, bus)
      runCurrent()
      repository.selectStation(station)

      repository.startMonitoring(durationSeconds = 600)
      repository.startMonitoring(durationSeconds = 600)
      runCurrent()
      assertEquals("window-2", repository.state.value.activeWindowId)
      windowService.cancelledWindowIds.clear()

      bus.publish(
        PushMessage(
          cityId = "zaragoza",
          stationId = station.id,
          event = "DOCKS_EMPTY",
          routineId = "window-1",
        ),
      )
      runCurrent()

      assertEquals("window-2", repository.state.value.activeWindowId)
      assertTrue(repository.state.value.monitoring.isActive)
      assertNull(repository.state.value.alert)
      assertTrue(windowService.cancelledWindowIds.isEmpty())
    }

  private fun tripTestStation(): Station =
    Station(
      id = "station-1",
      name = "Plaza Espana",
      address = "Centro",
      location = GeoPoint(41.65, -0.88),
      bikesAvailable = 5,
      slotsFree = 7,
      distanceMeters = 100,
    )

  private fun tripTestStations(station: Station): FakeStationsRepository =
    FakeStationsRepository().apply {
      state.value =
        StationsState(
          stations = listOf(station),
          isLoading = false,
          lastUpdatedEpoch = 1_000L,
        )
    }

  private fun tripTestRepository(
    stations: FakeStationsRepository,
    windowService: MonitoringWindowService,
    scope: CoroutineScope,
    pushMessageBus: PushMessageBus = PushMessageBus(),
  ): TripRepositoryImpl =
    TripRepositoryImpl(
      stationsRepository = stations,
      engagementRepository = FakeEngagementRepository(),
      scope = scope,
      pushMessageBus = pushMessageBus,
      tripWindowStore = TripWindowStore(null),
      monitoringWindowService = windowService,
    )
}

private class DelayedTripWindowService : MonitoringWindowService {
  var startCount = 0
  val cancelledWindowIds = mutableListOf<String>()

  override suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int?,
  ): MonitoringWindowStart {
    startCount += 1
    val windowId = "window-$startCount"
    delay(10L)
    return MonitoringWindowStart.Started(windowId)
  }

  override suspend fun cancel(windowId: String) {
    cancelledWindowIds += windowId
  }
}

private class GatedTripWindowService : MonitoringWindowService {
  var startCount = 0
  var enteredCount = 0
  val cancelledWindowIds = mutableListOf<String>()
  private val gates = mutableListOf<CompletableDeferred<Unit>>()

  override suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int?,
  ): MonitoringWindowStart {
    startCount += 1
    enteredCount += 1
    val windowId = "window-$startCount"
    val gate = CompletableDeferred<Unit>()
    gates += gate
    gate.await()
    return MonitoringWindowStart.Started(windowId)
  }

  fun release(index: Int) {
    gates[index].complete(Unit)
  }

  override suspend fun cancel(windowId: String) {
    cancelledWindowIds += windowId
  }
}

private class InstantTripWindowService : MonitoringWindowService {
  var startCount = 0
  val cancelledWindowIds = mutableListOf<String>()

  override suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int?,
  ): MonitoringWindowStart {
    startCount += 1
    return MonitoringWindowStart.Started("window-$startCount")
  }

  override suspend fun cancel(windowId: String) {
    cancelledWindowIds += windowId
  }
}
