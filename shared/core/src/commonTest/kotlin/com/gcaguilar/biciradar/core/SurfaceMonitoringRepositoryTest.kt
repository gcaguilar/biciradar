package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SurfaceMonitoringRepositoryTest {
  @Test
  fun `retention keeps active and recent terminal sessions in active first order`() {
    val now = 100_000L
    val active = repoSession("station-b", isActive = true, lastUpdatedEpoch = 1L)
    val recentTerminal =
      repoSession(
        stationId = "station-a",
        status = SurfaceMonitoringStatus.AlternativeAvailable,
        isActive = false,
        lastUpdatedEpoch = now - 60_000L,
        alternativeStationId = "alt",
        alternativeStationName = "Alternativa",
        alternativeDistanceMeters = 120,
      )
    val oldTerminal =
      repoSession(
        stationId = "station-c",
        status = SurfaceMonitoringStatus.Ended,
        isActive = false,
        lastUpdatedEpoch = now - TERMINAL_MONITORING_SESSION_RETENTION_MS - 1L,
      )

    val visible =
      retainVisibleMonitoringSessions(
        sessions = listOf(oldTerminal, recentTerminal, active),
        nowEpoch = now,
      )

    assertEquals(listOf("station-b", "station-a"), visible.map { it.stationId })
    assertEquals(120, visible.last().alternativeDistanceMeters)
  }

  @Test
  fun `terminal session survives snapshot refresh and widget refresh while another session is active`() =
    runTest {
      val temporaryRoot =
        "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-monitoring-retention-${Random.nextInt()}"
      val settings = FakeSettingsRepository()
      val favorites = FakeFavoritesRepository()
      val stations =
        FakeStationsRepository().apply {
          state.value =
            StationsState(
              stations =
                listOf(
                  repoStation("station-a", name = "Plaza España"),
                  repoStation("station-b", name = "Puerta del Carmen"),
                ),
              isLoading = false,
              lastUpdatedEpoch = 1_000L,
            )
        }
      val snapshotRepo =
        SurfaceSnapshotRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = testJson(),
          localNotifier = TestLocalNotifier(),
          permissionPrompter = TestPermissionPrompter(),
          storageDirectoryProvider =
            object : StorageDirectoryProvider {
              override val rootPath: String = temporaryRoot
            },
          settingsRepository = settings,
          favoritesRepository = favorites,
          stationsRepository = stations,
          scope = backgroundScope,
        )
      snapshotRepo.bootstrap()
      val engagement = RecordingEngagementRepository()
      val monitoring =
        SurfaceMonitoringRepositoryImpl(
          favoritesRepository = favorites,
          engagementRepository = engagement,
          scope = backgroundScope,
          settingsRepository = settings,
          stationsRepository = stations,
          surfaceSnapshotRepository = snapshotRepo,
        )
      monitoring.bootstrap()
      assertTrue(monitoring.startMonitoring("station-a", durationSeconds = 600, kind = SurfaceMonitoringKind.Docks))
      assertTrue(monitoring.startMonitoring("station-b", durationSeconds = 600, kind = SurfaceMonitoringKind.Bikes))

      monitoring.completeMonitoringFromPush(
        stationId = "station-a",
        status = SurfaceMonitoringStatus.AlternativeAvailable,
        bikesAvailable = null,
        docksAvailable = 0,
        alternativeStationId = "station-alt",
        alternativeStationName = "Estación alternativa",
        alternativeDistanceMeters = 230,
      )
      assertEquals(1, engagement.monitoringCompletedCount)

      assertTrue(RefreshWidgetDataUseCase(snapshotRepo, NoOpLogger).execute())

      val snapshot = snapshotRepo.currentBundle()
      assertNotNull(snapshot)
      assertEquals(setOf("station-a", "station-b"), snapshot.monitoringSessions.map { it.stationId }.toSet())
      val terminalA = snapshot.monitoringSessions.single { it.stationId == "station-a" }
      assertFalse(terminalA.isActive)
      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, terminalA.status)
      assertEquals("station-alt", terminalA.alternativeStationId)
      assertEquals("Estación alternativa", terminalA.alternativeStationName)
      assertEquals(230, terminalA.alternativeDistanceMeters)
      val activeB = snapshot.monitoringSessions.single { it.stationId == "station-b" }
      assertTrue(activeB.isActive)
      // La sesión principal es la activa si hay terminales recientes conviviendo.
      assertEquals("station-b", snapshot.monitoringSession?.stationId)
      assertTrue(FileSystem.SYSTEM.exists("$temporaryRoot/surface_snapshot.json".toPath()))

      // Restauración desde el snapshot persistido en otro proceso.
      val restoredSnapshotRepo =
        SurfaceSnapshotRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = testJson(),
          localNotifier = TestLocalNotifier(),
          permissionPrompter = TestPermissionPrompter(),
          storageDirectoryProvider =
            object : StorageDirectoryProvider {
              override val rootPath: String = temporaryRoot
            },
          settingsRepository = settings,
          favoritesRepository = favorites,
          stationsRepository = stations,
          scope = backgroundScope,
        )
      restoredSnapshotRepo.bootstrap()
      val restoredSnapshot = restoredSnapshotRepo.currentBundle()
      assertNotNull(restoredSnapshot)
      assertEquals(setOf("station-a", "station-b"), restoredSnapshot.monitoringSessions.map { it.stationId }.toSet())

      val restoredMonitoring =
        SurfaceMonitoringRepositoryImpl(
          favoritesRepository = favorites,
          engagementRepository = RecordingEngagementRepository(),
          scope = backgroundScope,
          settingsRepository = settings,
          stationsRepository = stations,
          surfaceSnapshotRepository = restoredSnapshotRepo,
        )
      restoredMonitoring.bootstrap()
      val restoredA = restoredMonitoring.sessionFor("station-a")
      assertNotNull(restoredA)
      assertFalse(restoredA.isActive)
      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, restoredA.status)
      assertEquals("station-alt", restoredA.alternativeStationId)
      assertEquals("Estación alternativa", restoredA.alternativeStationName)
      assertEquals(230, restoredA.alternativeDistanceMeters)
      assertTrue(restoredMonitoring.sessionFor("station-b")?.isActive == true)
    }

  @Test
  fun `saving sessions prunes expired terminal sessions`() =
    runTest {
      val temporaryRoot =
        "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-monitoring-prune-${Random.nextInt()}"
      val snapshotRepo = realSnapshotRepo(temporaryRoot, backgroundScope)
      snapshotRepo.bootstrap()
      val now = currentTimeMs()
      val oldTerminal =
        repoSession(
          stationId = "old",
          status = SurfaceMonitoringStatus.Ended,
          isActive = false,
          lastUpdatedEpoch = now - TERMINAL_MONITORING_SESSION_RETENTION_MS - 10_000L,
        )
      val active = repoSession("active", isActive = true, lastUpdatedEpoch = now, expiresAtEpoch = now + 600_000L)

      snapshotRepo.saveMonitoringSessions(listOf(oldTerminal, active))

      val sessions = snapshotRepo.currentBundle()?.monitoringSessions.orEmpty()
      assertEquals(listOf("active"), sessions.map { it.stationId })
    }

  @Test
  fun `completing with push replaces all alternative fields atomically`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository()
      val monitoring = monitoringRepo(snapshot, scope = backgroundScope)
      val active =
        repoSession(
          stationId = "station-a",
          isActive = true,
          lastUpdatedEpoch = currentTimeMs(),
          expiresAtEpoch = currentTimeMs() + 600_000L,
          alternativeStationId = "old-alt",
          alternativeStationName = "Old name",
          alternativeDistanceMeters = 999,
        )
      monitoring.applyRemoteSessions(listOf(active))

      monitoring.completeMonitoringFromPush(
        stationId = "station-a",
        status = SurfaceMonitoringStatus.AlternativeAvailable,
        alternativeStationId = "new-alt",
        alternativeStationName = null,
        alternativeDistanceMeters = null,
      )

      val completed = monitoring.sessionFor("station-a")
      assertNotNull(completed)
      assertEquals("new-alt", completed.alternativeStationId)
      assertNull(completed.alternativeStationName)
      assertNull(completed.alternativeDistanceMeters)
    }

  @Test
  fun `completing without alternative clears stale alternative fields`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository()
      val monitoring = monitoringRepo(snapshot, scope = backgroundScope)
      val active =
        repoSession(
          stationId = "station-a",
          isActive = true,
          lastUpdatedEpoch = currentTimeMs(),
          expiresAtEpoch = currentTimeMs() + 600_000L,
          alternativeStationId = "old-alt",
          alternativeStationName = "Old name",
          alternativeDistanceMeters = 999,
        )
      monitoring.applyRemoteSessions(listOf(active))

      monitoring.completeMonitoringFromPush(
        stationId = "station-a",
        status = SurfaceMonitoringStatus.ChangedToEmpty,
        bikesAvailable = 0,
      )

      val completed = monitoring.sessionFor("station-a")
      assertNotNull(completed)
      assertEquals(SurfaceMonitoringStatus.ChangedToEmpty, completed.status)
      assertEquals(0, completed.bikesAvailable)
      assertNull(completed.alternativeStationId)
      assertNull(completed.alternativeStationName)
      assertNull(completed.alternativeDistanceMeters)
    }

  @Test
  fun `concurrent starts and pushes for two stations do not lose updates`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository(saveDelayMs = 5L)
      val engagement = RecordingEngagementRepository()
      val monitoring = monitoringRepo(snapshot, engagement, backgroundScope)

      coroutineScope {
        awaitAll(
          async { monitoring.startMonitoring("station-a", durationSeconds = 600) },
          async { monitoring.startMonitoring("station-b", durationSeconds = 600) },
        )
      }
      assertEquals(setOf("station-a", "station-b"), monitoring.state.value.keys)
      assertEquals(
        setOf("station-a", "station-b"),
        snapshot.savedSessions
          .last()
          .map { it.stationId }
          .toSet(),
      )

      coroutineScope {
        awaitAll(
          async {
            monitoring.completeMonitoringFromPush(
              stationId = "station-a",
              status = SurfaceMonitoringStatus.ChangedToFull,
              docksAvailable = 0,
            )
          },
          async {
            monitoring.completeMonitoringFromPush(
              stationId = "station-b",
              status = SurfaceMonitoringStatus.AlternativeAvailable,
              bikesAvailable = 0,
              alternativeStationId = "alt-b",
              alternativeStationName = "Alternativa B",
              alternativeDistanceMeters = 140,
            )
          },
        )
      }

      val state = monitoring.state.value
      assertEquals(SurfaceMonitoringStatus.ChangedToFull, state.getValue("station-a").status)
      assertEquals(0, state.getValue("station-a").docksAvailable)
      assertEquals(SurfaceMonitoringStatus.AlternativeAvailable, state.getValue("station-b").status)
      assertEquals("alt-b", state.getValue("station-b").alternativeStationId)
      assertFalse(state.getValue("station-a").isActive)
      assertFalse(state.getValue("station-b").isActive)
      assertEquals(2, engagement.monitoringCompletedCount)
      val lastSaved = snapshot.savedSessions.last()
      assertEquals(setOf("station-a", "station-b"), lastSaved.map { it.stationId }.toSet())
      assertEquals(
        SurfaceMonitoringStatus.AlternativeAvailable,
        lastSaved.single { it.stationId == "station-b" }.status,
      )
    }

  @Test
  fun `concurrent push completions for the same station only complete once`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository(saveDelayMs = 5L)
      val engagement = RecordingEngagementRepository()
      val monitoring = monitoringRepo(snapshot, engagement, backgroundScope)
      monitoring.startMonitoring("station-a", durationSeconds = 600)

      coroutineScope {
        awaitAll(
          async {
            monitoring.completeMonitoringFromPush(
              stationId = "station-a",
              status = SurfaceMonitoringStatus.ChangedToFull,
              docksAvailable = 0,
            )
          },
          async {
            monitoring.completeMonitoringFromPush(
              stationId = "station-a",
              status = SurfaceMonitoringStatus.AlternativeAvailable,
              alternativeStationId = "alt-a",
            )
          },
        )
      }

      val session = monitoring.sessionFor("station-a")
      assertNotNull(session)
      assertFalse(session.isActive)
      assertTrue(
        session.status == SurfaceMonitoringStatus.ChangedToFull ||
          session.status == SurfaceMonitoringStatus.AlternativeAvailable,
      )
      assertEquals(1, engagement.monitoringCompletedCount)
    }

  @Test
  fun `clear waits for an in-flight bootstrap before removing restored sessions`() =
    runTest {
      val gate = CompletableDeferred<Unit>()
      val snapshot = RecordingSurfaceSnapshotRepository(bootstrapGate = gate)
      val session = repoSession("station-a", isActive = true, expiresAtEpoch = currentTimeMs() + 600_000L)
      snapshot.saveMonitoringSessions(listOf(session))
      val monitoring = monitoringRepo(snapshot, scope = backgroundScope)
      val restore = async(start = CoroutineStart.UNDISPATCHED) { monitoring.bootstrap() }
      val clear = async(start = CoroutineStart.UNDISPATCHED) { monitoring.clearMonitoring() }
      val waited = !clear.isCompleted
      gate.complete(Unit)
      restore.await()
      clear.await()

      assertTrue(waited)
      assertTrue(monitoring.state.value.isEmpty())
      assertTrue(snapshot.savedSessions.last().isEmpty())
    }

  @Test
  fun `cancelled push still persists terminal state`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository(saveDelayMs = 10L)
      val monitoring = monitoringRepo(snapshot, scope = backgroundScope)
      monitoring.startMonitoring("station-a", durationSeconds = 600)
      val completion =
        async(start = CoroutineStart.UNDISPATCHED) {
          monitoring.completeMonitoringFromPush("station-a", SurfaceMonitoringStatus.Ended)
        }
      completion.cancelAndJoin()

      assertFalse(
        snapshot.savedSessions
          .last()
          .single()
          .isActive,
      )
      assertEquals(
        SurfaceMonitoringStatus.Ended,
        snapshot.savedSessions
          .last()
          .single()
          .status,
      )
    }

  @Test
  fun `clearMonitoring removes active and recent terminal sessions`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository()
      val monitoring = monitoringRepo(snapshot, scope = backgroundScope)
      monitoring.startMonitoring("station-a", durationSeconds = 600)
      monitoring.completeMonitoringFromPush(
        stationId = "station-a",
        status = SurfaceMonitoringStatus.Ended,
      )
      monitoring.startMonitoring("station-b", durationSeconds = 600)

      monitoring.clearMonitoring()

      assertTrue(monitoring.state.value.isEmpty())
      assertTrue(snapshot.savedSessions.last().isEmpty())
    }

  @Test
  fun `stop monitoring updates state synchronously and keeps other sessions active`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository()
      val monitoring = monitoringRepo(snapshot, scope = backgroundScope)
      monitoring.startMonitoring("station-a", durationSeconds = 600)
      monitoring.startMonitoring("station-b", durationSeconds = 600)

      monitoring.stopMonitoring("station-a")

      val stopped = monitoring.sessionFor("station-a")
      assertNotNull(stopped)
      assertFalse(stopped.isActive)
      assertEquals(SurfaceMonitoringStatus.Ended, stopped.status)
      assertTrue(monitoring.sessionFor("station-b")?.isActive == true)
    }

  @Test
  fun `stale push completion does not close replacement session`() =
    runTest {
      val snapshot = RecordingSurfaceSnapshotRepository()
      val engagement = RecordingEngagementRepository()
      val monitoring = monitoringRepo(snapshot, engagement, backgroundScope)
      val now = currentTimeMs()
      val first =
        repoSession(
          stationId = "station-a",
          isActive = true,
          lastUpdatedEpoch = now,
          expiresAtEpoch = now + 600_000L,
        ).copy(windowId = "window-1", startedAtEpoch = now)
      val replacement = first.copy(windowId = "window-2", startedAtEpoch = now + 1L)
      monitoring.applyRemoteSessions(listOf(first))
      monitoring.applyRemoteSessions(listOf(replacement))

      val staleCompleted =
        monitoring.completeMonitoringFromPushIfActive(
          stationId = "station-a",
          expectedWindowId = "window-1",
          expectedStartedAtEpoch = first.startedAtEpoch,
          status = SurfaceMonitoringStatus.ChangedToFull,
          docksAvailable = 0,
        )

      assertFalse(staleCompleted)
      val stillActive = monitoring.sessionFor("station-a")
      assertNotNull(stillActive)
      assertTrue(stillActive.isActive)
      assertEquals("window-2", stillActive.windowId)
      assertEquals(0, engagement.monitoringCompletedCount)

      val completed =
        monitoring.completeMonitoringFromPushIfActive(
          stationId = "station-a",
          expectedWindowId = "window-2",
          expectedStartedAtEpoch = replacement.startedAtEpoch,
          status = SurfaceMonitoringStatus.ChangedToFull,
          docksAvailable = 0,
        )

      assertTrue(completed)
      assertFalse(monitoring.sessionFor("station-a")?.isActive == true)
      assertEquals(1, engagement.monitoringCompletedCount)
    }

  private fun realSnapshotRepo(
    temporaryRoot: String,
    scope: CoroutineScope,
    stations: FakeStationsRepository =
      FakeStationsRepository().apply {
        state.value =
          StationsState(
            stations = listOf(repoStation("active", name = "Active")),
            isLoading = false,
            lastUpdatedEpoch = 1_000L,
          )
      },
  ): SurfaceSnapshotRepositoryImpl =
    SurfaceSnapshotRepositoryImpl(
      fileSystem = FileSystem.SYSTEM,
      json = testJson(),
      localNotifier = TestLocalNotifier(),
      permissionPrompter = TestPermissionPrompter(),
      storageDirectoryProvider =
        object : StorageDirectoryProvider {
          override val rootPath: String = temporaryRoot
        },
      settingsRepository = FakeSettingsRepository(),
      favoritesRepository = FakeFavoritesRepository(),
      stationsRepository = stations,
      scope = scope,
    )

  private fun monitoringRepo(
    snapshot: SurfaceSnapshotRepository,
    engagement: EngagementRepository = RecordingEngagementRepository(),
    scope: CoroutineScope,
  ): SurfaceMonitoringRepositoryImpl {
    val stations =
      FakeStationsRepository().apply {
        state.value =
          StationsState(
            stations =
              listOf(
                repoStation("station-a", name = "Estación A"),
                repoStation("station-b", name = "Estación B"),
              ),
            isLoading = false,
            lastUpdatedEpoch = 1_000L,
          )
      }
    return SurfaceMonitoringRepositoryImpl(
      favoritesRepository = FakeFavoritesRepository(),
      engagementRepository = engagement,
      scope = scope,
      settingsRepository = FakeSettingsRepository(),
      stationsRepository = stations,
      surfaceSnapshotRepository = snapshot,
    )
  }

  private fun testJson(): Json =
    Json {
      ignoreUnknownKeys = true
      explicitNulls = false
    }
}

private fun repoStation(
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

private fun repoSession(
  stationId: String,
  status: SurfaceMonitoringStatus = SurfaceMonitoringStatus.Monitoring,
  isActive: Boolean = false,
  lastUpdatedEpoch: Long = 0L,
  expiresAtEpoch: Long = 1L,
  alternativeStationId: String? = null,
  alternativeStationName: String? = null,
  alternativeDistanceMeters: Int? = null,
): SurfaceMonitoringSession =
  SurfaceMonitoringSession(
    stationId = stationId,
    stationName = stationId,
    cityId = City.ZARAGOZA.id,
    kind = SurfaceMonitoringKind.Docks,
    status = status,
    bikesAvailable = 3,
    docksAvailable = 4,
    statusLevel = SurfaceStatusLevel.Good,
    startedAtEpoch = 0L,
    expiresAtEpoch = expiresAtEpoch,
    lastUpdatedEpoch = lastUpdatedEpoch,
    isActive = isActive,
    alternativeStationId = alternativeStationId,
    alternativeStationName = alternativeStationName,
    alternativeDistanceMeters = alternativeDistanceMeters,
  )

private class RecordingSurfaceSnapshotRepository(
  private val saveDelayMs: Long = 0L,
  private val bootstrapGate: CompletableDeferred<Unit>? = null,
) : SurfaceSnapshotRepository {
  private val mutableBundle = MutableStateFlow<SurfaceSnapshotBundle?>(null)
  val savedSessions = mutableListOf<List<SurfaceMonitoringSession>>()

  override val bundle: StateFlow<SurfaceSnapshotBundle?> = mutableBundle.asStateFlow()

  override suspend fun bootstrap() {
    bootstrapGate?.await()
  }

  override suspend fun refreshSnapshot() = Unit

  override suspend fun saveMonitoringSessions(sessions: List<SurfaceMonitoringSession>) {
    if (saveDelayMs > 0L) delay(saveDelayMs)
    savedSessions += sessions
    mutableBundle.value =
      SurfaceSnapshotBundle(
        generatedAtEpoch = currentTimeMs(),
        monitoringSession = sessions.firstOrNull(),
        monitoringSessions = sessions,
        state =
          SurfaceState(
            hasLocationPermission = true,
            hasNotificationPermission = true,
            hasFavoriteStation = false,
            isDataFresh = true,
            cityId = City.ZARAGOZA.id,
            cityName = City.ZARAGOZA.displayName,
          ),
      )
  }

  override fun currentBundle(): SurfaceSnapshotBundle? = mutableBundle.value
}

private class RecordingEngagementRepository : EngagementRepository {
  override val engagementSnapshot: StateFlow<EngagementSnapshot> = MutableStateFlow(EngagementSnapshot())
  var monitoringCompletedCount = 0

  override suspend fun bootstrap() = Unit

  override suspend fun markSessionStarted(nowEpoch: Long) = Unit

  override suspend fun markUsefulSession(nowEpoch: Long) = Unit

  override suspend fun markFavoriteCreated(nowEpoch: Long) = Unit

  override suspend fun markRouteOpened(nowEpoch: Long) = Unit

  override suspend fun markMonitoringCompleted(nowEpoch: Long) {
    monitoringCompletedCount += 1
  }

  override suspend fun markDataFreshnessObserved(freshness: DataFreshness) = Unit

  override suspend fun markFeedbackNudgeShown(
    appVersion: String,
    nowEpoch: Long,
  ) = Unit

  override suspend fun markFeedbackOpened(nowEpoch: Long) = Unit

  override suspend fun markFeedbackDismissed(nowEpoch: Long) = Unit

  override suspend fun markReviewPrompted(
    appVersion: String,
    nowEpoch: Long,
  ) = Unit

  override suspend fun markUpdateChecked(nowEpoch: Long) = Unit

  override suspend fun markUpdateBannerDismissed(
    version: String,
    nowEpoch: Long,
  ) = Unit

  override fun shouldShowFeedbackNudge(
    appVersion: String,
    nowEpoch: Long,
  ): Boolean = false

  override fun reviewEligibility(
    appVersion: String,
    onboardingCompleted: Boolean,
    currentFreshness: DataFreshness,
    nowEpoch: Long,
  ): ReviewEligibility =
    ReviewEligibility(
      isEligible = false,
      reason = ReviewEligibilityReason.NotEnoughPositiveSignals,
      positiveSignals = 0,
    )
}

private class TestLocalNotifier : LocalNotifier {
  override suspend fun hasPermission(): Boolean = true

  override suspend fun requestPermission(): Boolean = true

  override suspend fun notify(
    title: String,
    body: String,
  ) = Unit
}

private class TestPermissionPrompter : PermissionPrompter {
  override suspend fun hasLocationPermission(): Boolean = true

  override suspend fun requestLocationPermission(): Boolean = true
}
