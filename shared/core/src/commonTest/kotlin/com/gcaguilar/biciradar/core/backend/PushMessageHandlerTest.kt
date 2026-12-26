package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.NoOpLogger
import com.gcaguilar.biciradar.core.RefreshWidgetDataUseCase
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceMonitoringStatus
import com.gcaguilar.biciradar.core.SurfaceStatusLevel
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceMonitoringRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceSnapshotRepository
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PushMessageHandlerTest {
  @Test
  fun `terminal push without alternative maps DOCKS_EMPTY to ChangedToFull with docks zero`() =
    runTest {
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
      val stations = RecordingStationsRepository()
      val widgetSnapshot = FakeSurfaceSnapshotRepository()
      val bus = PushMessageBus()
      val published = mutableListOf<PushMessage>()
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        bus.messages.collect { published += it }
      }
      val handler =
        PushMessageHandler(
          pushMessageBus = bus,
          stationsRepository = stations,
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(widgetSnapshot, NoOpLogger),
          surfaceMonitoringRepository = monitoring,
          json = Json,
        )
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "DOCKS_EMPTY",
          routineId = "window-1",
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      val completion = monitoring.completed.single()
      assertEquals("station-1", completion.stationId)
      assertEquals(SurfaceMonitoringStatus.ChangedToFull, completion.status)
      assertEquals(0, completion.docksAvailable)
      assertNull(completion.bikesAvailable)
      assertNull(completion.alternativeStationId)
      assertNull(completion.alternativeStationName)
      assertNull(completion.alternativeDistanceMeters)
      assertEquals(listOf("station-1"), stations.refreshedIds.single())
      assertEquals(1, widgetSnapshot.refreshCount)
      assertEquals(listOf(message), published)
    }

  @Test
  fun `terminal push with alternative refreshes stations first resolves name and forwards atomically`() =
    runTest {
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
      // La alternativa no está en caché hasta que refreshAvailability la trae.
      val refreshedStations = mutableListOf(station("station-1"))
      val stationsRepo =
        RecordingStationsRepository(
          stations = listOf(station("station-1")),
          onRefresh = { repo, _ ->
            refreshedStations += station("station-2", name = "Puerta del Carmen")
            repo.state.value = StationsState(stations = refreshedStations.toList(), lastUpdatedEpoch = 2_000L)
          },
        )
      val widgetSnapshot = FakeSurfaceSnapshotRepository()
      val handler =
        PushMessageHandler(
          pushMessageBus = PushMessageBus(),
          stationsRepository = stationsRepo,
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(widgetSnapshot, NoOpLogger),
          surfaceMonitoringRepository = monitoring,
          json = Json,
        )
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "DOCKS_EMPTY",
          routineId = "window-1",
          alternative =
            PushAlternative(
              stationId = "station-2",
              bikesAvailable = 4,
              slotsFree = 9,
              distanceMeters = 210,
            ),
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      assertEquals(listOf("station-1", "station-2"), stationsRepo.refreshedIds.single())
      val completion = monitoring.completed.single()
      assertEquals("station-1", completion.stationId)
      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, completion.status)
      assertEquals(0, completion.docksAvailable)
      assertNull(completion.bikesAvailable)
      assertEquals("station-2", completion.alternativeStationId)
      assertEquals("Puerta del Carmen", completion.alternativeStationName)
      assertEquals(210, completion.alternativeDistanceMeters)
      assertEquals(1, widgetSnapshot.refreshCount)
    }

  @Test
  fun `terminal BIKES_EQUALS_ZERO maps to ChangedToEmpty with bikes zero`() =
    runTest {
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
      val handler = handler(monitoring = monitoring)
      val message = PushMessage(cityId = "zaragoza", stationId = "station-1", event = "BIKES_EQUALS_ZERO")

      handler.onDataMessage(mapOf("payload" to encode(message)))

      val completion = monitoring.completed.single()
      assertEquals(SurfaceMonitoringStatus.ChangedToEmpty, completion.status)
      assertEquals(0, completion.bikesAvailable)
      assertNull(completion.docksAvailable)
    }

  @Test
  fun `terminal mapping matrix covers events and alternatives conservatively`() {
    fun update(
      event: String,
      alternative: PushAlternative? = null,
    ) = terminalMonitoringUpdate(
      PushMessage(cityId = "zaragoza", stationId = "station-1", event = event, alternative = alternative),
    )

    val bikesEmpty = update("BIKES_EMPTY")
    assertEquals(SurfaceMonitoringStatus.ChangedToEmpty, bikesEmpty?.status)
    assertEquals(0, bikesEmpty?.bikesAvailable)
    assertNull(bikesEmpty?.docksAvailable)

    val bikesZero = update("BIKES_EQUALS_ZERO")
    assertEquals(SurfaceMonitoringStatus.ChangedToEmpty, bikesZero?.status)
    assertEquals(0, bikesZero?.bikesAvailable)

    val docksEmpty = update("DOCKS_EMPTY")
    assertEquals(SurfaceMonitoringStatus.ChangedToFull, docksEmpty?.status)
    assertEquals(0, docksEmpty?.docksAvailable)

    val docksFull = update("DOCKS_FULL")
    assertEquals(SurfaceMonitoringStatus.ChangedToFull, docksFull?.status)
    assertEquals(0, docksFull?.docksAvailable)

    val docksZero = update("DOCKS_EQUALS_ZERO")
    assertEquals(SurfaceMonitoringStatus.ChangedToFull, docksZero?.status)
    assertEquals(0, docksZero?.docksAvailable)

    val unavailable = update("STATION_UNAVAILABLE")
    assertEquals(SurfaceMonitoringStatus.Ended, unavailable?.status)
    assertNull(unavailable?.bikesAvailable)
    assertNull(unavailable?.docksAvailable)

    val alternative =
      PushAlternative(
        stationId = "station-2",
        bikesAvailable = 5,
        slotsFree = 3,
        distanceMeters = 120,
      )
    val docsEmptyWithAlternative = update("DOCKS_EMPTY", alternative)
    assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, docsEmptyWithAlternative?.status)
    assertEquals(0, docsEmptyWithAlternative?.docksAvailable)

    val bikesZeroWithAlternative = update("BIKES_EQUALS_ZERO", alternative)
    assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, bikesZeroWithAlternative?.status)
    assertEquals(0, bikesZeroWithAlternative?.bikesAvailable)

    assertNull(update("AVAILABLE"))
    assertNull(update("BIKES_LOW"))
    assertNull(update("DOCKS_LOW"))
    assertNull(update("BIKES_LOW", alternative))
    assertNull(update("SOME_UNKNOWN_EVENT"))
  }

  @Test
  fun `routineId mismatch does not close session but publishes and refreshes data`() =
    runTest {
      val monitoring =
        RecordingMonitoringRepository(
          mapOf("station-1" to session("station-1", windowId = "window-1")),
        )
      val stations = RecordingStationsRepository()
      val widgetSnapshot = FakeSurfaceSnapshotRepository()
      val bus = PushMessageBus()
      val published = mutableListOf<PushMessage>()
      backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
        bus.messages.collect { published += it }
      }
      val handler =
        PushMessageHandler(
          pushMessageBus = bus,
          stationsRepository = stations,
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(widgetSnapshot, NoOpLogger),
          surfaceMonitoringRepository = monitoring,
          json = Json,
        )
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "DOCKS_EMPTY",
          routineId = "window-other",
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      assertEquals(emptyList(), monitoring.completed)
      assertEquals("window-1", monitoring.sessionFor("station-1")?.windowId)
      assertEquals(listOf(message), published)
      assertEquals(listOf("station-1"), stations.refreshedIds.single())
      assertEquals(1, widgetSnapshot.refreshCount)
    }

  @Test
  fun `push without routine id cannot close replacement created during refresh`() =
    runTest {
      val original = session("station-1", windowId = "window-1")
      val replacement = original.copy(windowId = "window-2")
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to original))
      val stations =
        RecordingStationsRepository(
          onRefresh = { _, _ -> monitoring.state.value = mapOf("station-1" to replacement) },
        )
      val message = PushMessage("zaragoza", "station-1", "DOCKS_EMPTY")

      handler(monitoring, stations).onDataMessage(mapOf("payload" to encode(message)))

      assertEquals(emptyList(), monitoring.completed)
      assertEquals(replacement, monitoring.sessionFor("station-1"))
    }

  @Test
  fun `stale push does not complete replacement session captured during name resolution`() =
    runTest {
      val original = session("station-1", windowId = "window-1")
      val replacement = session("station-1", windowId = "window-2").copy(startedAtEpoch = 1L)
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to original))
      val stations =
        RecordingStationsRepository(
          stations = listOf(station("station-1")),
          onLoadIfNeeded = {
            monitoring.state.value = mapOf("station-1" to replacement)
          },
        )
      val handler =
        PushMessageHandler(
          pushMessageBus = PushMessageBus(),
          stationsRepository = stations,
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(FakeSurfaceSnapshotRepository(), NoOpLogger),
          surfaceMonitoringRepository = monitoring,
          json = Json,
        )
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "DOCKS_EMPTY",
          routineId = "window-1",
          alternative =
            PushAlternative(
              stationId = "station-2",
              bikesAvailable = 4,
              slotsFree = 9,
              distanceMeters = 210,
            ),
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      assertEquals(emptyList(), monitoring.completed)
      assertEquals("window-2", monitoring.sessionFor("station-1")?.windowId)
      assertEquals(true, monitoring.sessionFor("station-1")?.isActive)
    }

  @Test
  fun `routineId matching session window closes session`() =
    runTest {
      val monitoring =
        RecordingMonitoringRepository(
          mapOf("station-1" to session("station-1", windowId = "window-1")),
        )
      val handler = handler(monitoring = monitoring)
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "DOCKS_FULL",
          routineId = "window-1",
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      assertEquals(1, monitoring.completed.size)
      assertEquals(SurfaceMonitoringStatus.ChangedToFull, monitoring.completed.single().status)
    }

  @Test
  fun `shouldCompleteMonitoring allows missing routine or window ids but rejects mismatch`() {
    val active = session("station-1", windowId = "window-1")
    val message = PushMessage(cityId = "zaragoza", stationId = "station-1", event = "DOCKS_EMPTY")

    assertEquals(false, shouldCompleteMonitoring(message.copy(routineId = "other"), active))
    assertEquals(true, shouldCompleteMonitoring(message.copy(routineId = "window-1"), active))
    assertEquals(true, shouldCompleteMonitoring(message.copy(routineId = null), active))
    assertEquals(true, shouldCompleteMonitoring(message.copy(routineId = "   "), active))
    assertEquals(
      true,
      shouldCompleteMonitoring(message.copy(routineId = "window-1"), active.copy(windowId = null)),
    )
    assertEquals(false, shouldCompleteMonitoring(message.copy(event = "AVAILABLE"), active))
    assertEquals(
      false,
      shouldCompleteMonitoring(message.copy(routineId = "window-1"), active.copy(isActive = false)),
    )
    assertNull(terminalMonitoringUpdate(message.copy(event = "BIKES_LOW")))
  }

  @Test
  fun `non terminal events publish and refresh without closing the session`() =
    runTest {
      for (event in listOf("AVAILABLE", "BIKES_LOW", "DOCKS_LOW")) {
        val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
        val stations = RecordingStationsRepository()
        val widgetSnapshot = FakeSurfaceSnapshotRepository()
        val bus = PushMessageBus()
        val published = mutableListOf<PushMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
          bus.messages.collect { published += it }
        }
        val handler =
          PushMessageHandler(
            pushMessageBus = bus,
            stationsRepository = stations,
            refreshWidgetDataUseCase = RefreshWidgetDataUseCase(widgetSnapshot, NoOpLogger),
            surfaceMonitoringRepository = monitoring,
            json = Json,
          )
        val message = PushMessage(cityId = "zaragoza", stationId = "station-1", event = event)

        handler.onDataMessage(mapOf("payload" to encode(message)))

        assertEquals(emptyList(), monitoring.completed, "event=$event")
        assertEquals(listOf(message), published, "event=$event")
        assertEquals(1, widgetSnapshot.refreshCount, "event=$event")
        assertEquals(listOf("station-1"), stations.refreshedIds.single(), "event=$event")
      }
    }

  @Test
  fun `STATION_UNAVAILABLE closes session as Ended`() =
    runTest {
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
      val handler = handler(monitoring = monitoring)

      handler.onDataMessage(
        mapOf(
          "payload" to
            encode(
              PushMessage(
                cityId = "zaragoza",
                stationId = "station-1",
                event = "STATION_UNAVAILABLE",
              ),
            ),
        ),
      )

      assertEquals(SurfaceMonitoringStatus.Ended, monitoring.completed.single().status)
      assertNull(monitoring.completed.single().bikesAvailable)
      assertNull(monitoring.completed.single().docksAvailable)
    }

  @Test
  fun `alternative name falls back to cached stations when refresh fails`() =
    runTest {
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
      val stations =
        RecordingStationsRepository(
          stations =
            listOf(
              station("station-1"),
              station("station-2", name = "Cached Alternative"),
            ),
          refreshFailure = IllegalStateException("offline"),
        )
      val widgetSnapshot = FakeSurfaceSnapshotRepository()
      val handler =
        PushMessageHandler(
          pushMessageBus = PushMessageBus(),
          stationsRepository = stations,
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(widgetSnapshot, NoOpLogger),
          surfaceMonitoringRepository = monitoring,
          json = Json,
        )
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "BIKES_EMPTY",
          alternative =
            PushAlternative(
              stationId = "station-2",
              bikesAvailable = 2,
              slotsFree = 8,
              distanceMeters = 95,
            ),
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, monitoring.completed.single().status)
      assertEquals("station-2", monitoring.completed.single().alternativeStationId)
      assertEquals("Cached Alternative", monitoring.completed.single().alternativeStationName)
      assertEquals(95, monitoring.completed.single().alternativeDistanceMeters)
      assertEquals(1, widgetSnapshot.refreshCount)
    }

  @Test
  fun `alternative without loaded stations still completes with id and distance`() =
    runTest {
      val monitoring = RecordingMonitoringRepository(mapOf("station-1" to session("station-1")))
      val stations =
        RecordingStationsRepository(
          stations = emptyList(),
          refreshFailure = IllegalStateException("offline"),
        )
      val widgetSnapshot = FakeSurfaceSnapshotRepository()
      val handler =
        PushMessageHandler(
          pushMessageBus = PushMessageBus(),
          stationsRepository = stations,
          refreshWidgetDataUseCase = RefreshWidgetDataUseCase(widgetSnapshot, NoOpLogger),
          surfaceMonitoringRepository = monitoring,
          json = Json,
        )
      val message =
        PushMessage(
          cityId = "zaragoza",
          stationId = "station-1",
          event = "DOCKS_EMPTY",
          alternative =
            PushAlternative(
              stationId = "station-2",
              bikesAvailable = 3,
              slotsFree = 7,
              distanceMeters = 180,
            ),
        )

      handler.onDataMessage(mapOf("payload" to encode(message)))

      val completion = monitoring.completed.single()
      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, completion.status)
      assertEquals("station-2", completion.alternativeStationId)
      assertNull(completion.alternativeStationName)
      assertEquals(180, completion.alternativeDistanceMeters)
      assertEquals(1, widgetSnapshot.refreshCount)
    }

  private fun handler(
    monitoring: RecordingMonitoringRepository,
    stations: RecordingStationsRepository = RecordingStationsRepository(),
  ): PushMessageHandler =
    PushMessageHandler(
      pushMessageBus = PushMessageBus(),
      stationsRepository = stations,
      refreshWidgetDataUseCase = RefreshWidgetDataUseCase(FakeSurfaceSnapshotRepository(), NoOpLogger),
      surfaceMonitoringRepository = monitoring,
      json = Json,
    )

  private fun encode(message: PushMessage): String = Json.encodeToString(PushMessage.serializer(), message)

  private class RecordingStationsRepository(
    stations: List<Station> = listOf(station("station-1")),
    private val refreshFailure: Throwable? = null,
    private val onRefresh: (RecordingStationsRepository, List<String>) -> Unit = { _, _ -> },
    private val onLoadIfNeeded: (RecordingStationsRepository) -> Unit = {},
  ) : FakeStationsRepository() {
    val refreshedIds = mutableListOf<List<String>>()
    var customLoadIfNeededCount = 0

    init {
      state.value = StationsState(stations = stations, isLoading = false, lastUpdatedEpoch = 1_000L)
    }

    override suspend fun refreshAvailability(stationIds: List<String>) {
      refreshedIds += stationIds
      refreshFailure?.let { throw it }
      onRefresh(this, stationIds)
    }

    override suspend fun loadIfNeeded() {
      customLoadIfNeededCount += 1
      onLoadIfNeeded(this)
    }
  }

  private class RecordingMonitoringRepository(
    initial: Map<String, SurfaceMonitoringSession>,
  ) : FakeSurfaceMonitoringRepository() {
    val completed = mutableListOf<CompletedMonitoring>()

    init {
      state.value = initial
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
      completed +=
        CompletedMonitoring(
          stationId = stationId,
          status = status,
          bikesAvailable = bikesAvailable,
          docksAvailable = docksAvailable,
          alternativeStationId = alternativeStationId,
          alternativeStationName = alternativeStationName,
          alternativeDistanceMeters = alternativeDistanceMeters,
        )
    }
  }

  private data class CompletedMonitoring(
    val stationId: String,
    val status: SurfaceMonitoringStatus,
    val bikesAvailable: Int?,
    val docksAvailable: Int?,
    val alternativeStationId: String?,
    val alternativeStationName: String?,
    val alternativeDistanceMeters: Int?,
  )
}

private fun station(
  id: String,
  name: String = id,
): Station =
  Station(
    id = id,
    name = name,
    address = "$id address",
    location = GeoPoint(41.65, -0.88),
    bikesAvailable = 5,
    slotsFree = 7,
    distanceMeters = 100,
  )

private fun session(
  stationId: String,
  windowId: String? = null,
) = SurfaceMonitoringSession(
  stationId = stationId,
  stationName = "Plaza España",
  cityId = "zaragoza",
  kind = SurfaceMonitoringKind.Docks,
  status = SurfaceMonitoringStatus.Monitoring,
  bikesAvailable = 3,
  docksAvailable = 0,
  statusLevel = SurfaceStatusLevel.Full,
  startedAtEpoch = 0,
  expiresAtEpoch = 1,
  lastUpdatedEpoch = 0,
  isActive = true,
  windowId = windowId,
)
