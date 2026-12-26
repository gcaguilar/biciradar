package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull

class SurfaceSnapshotConcurrencyTest {
  private fun testJson(): Json =
    Json {
      ignoreUnknownKeys = true
      explicitNulls = false
    }

  @Test
  fun `refresh and session save are serialized so saved sessions are not lost`() =
    runTest {
      val root =
        "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-surface-concurrent-${Random.nextInt()}"
      val refreshReachedNotifier = CompletableDeferred<Unit>()
      val releaseRefresh = CompletableDeferred<Unit>()
      val notifier =
        object : LocalNotifier {
          override suspend fun hasPermission(): Boolean {
            refreshReachedNotifier.complete(Unit)
            releaseRefresh.await()
            return true
          }

          override suspend fun requestPermission(): Boolean = true

          override suspend fun notify(
            title: String,
            body: String,
          ) = Unit
        }
      val prompter =
        object : PermissionPrompter {
          override suspend fun hasLocationPermission(): Boolean = true

          override suspend fun requestLocationPermission(): Boolean = true
        }
      val stations =
        FakeStationsRepository().apply {
          state.value =
            StationsState(
              stations =
                listOf(
                  Station(
                    id = "station-1",
                    name = "Plaza España",
                    address = "Centro",
                    location = GeoPoint(41.65, -0.88),
                    bikesAvailable = 5,
                    slotsFree = 6,
                    distanceMeters = 100,
                  ),
                ),
              isLoading = false,
              userLocation = GeoPoint(41.65, -0.88),
              lastUpdatedEpoch = 2_000L,
            )
        }
      val fs = ToggleFailWritesFileSystem()
      val repository =
        SurfaceSnapshotRepositoryImpl(
          fileSystem = fs,
          json = testJson(),
          localNotifier = notifier,
          permissionPrompter = prompter,
          storageDirectoryProvider =
            object : StorageDirectoryProvider {
              override val rootPath: String = root
            },
          settingsRepository = FakeSettingsRepository(),
          favoritesRepository = FakeFavoritesRepository(),
          stationsRepository = stations,
          scope = this,
        )
      repository.bootstrap()

      val now = currentTimeMs()
      val session =
        SurfaceMonitoringSession(
          stationId = "station-1",
          stationName = "Plaza España",
          cityId = City.ZARAGOZA.id,
          kind = SurfaceMonitoringKind.Bikes,
          status = SurfaceMonitoringStatus.Monitoring,
          bikesAvailable = 5,
          docksAvailable = 6,
          statusLevel = SurfaceStatusLevel.Good,
          startedAtEpoch = now,
          expiresAtEpoch = now + 600_000L,
          lastUpdatedEpoch = now,
          isActive = true,
        )

      fs.failWrites = true
      assertFailsWith<IllegalStateException> { repository.saveMonitoringSessions(listOf(session)) }
      assertNull(repository.currentBundle())
      fs.failWrites = false

      val refreshJob = launch { repository.refreshSnapshot() }
      refreshReachedNotifier.await()
      val saveJob = launch { repository.saveMonitoringSessions(listOf(session)) }
      yield()
      releaseRefresh.complete(Unit)
      refreshJob.join()
      saveJob.join()

      val sessions = repository.currentBundle()?.monitoringSessions.orEmpty()
      assertEquals(listOf("station-1"), sessions.map { it.stationId })
    }

  @Test
  fun `session save completes while refresh waits on permission callbacks`() =
    runTest {
      val root =
        "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-surface-permission-${Random.nextInt()}"
      val notifierEntered = CompletableDeferred<Unit>()
      val releaseNotifier = CompletableDeferred<Unit>()
      val notifier =
        object : LocalNotifier {
          override suspend fun hasPermission(): Boolean {
            notifierEntered.complete(Unit)
            releaseNotifier.await()
            return true
          }

          override suspend fun requestPermission(): Boolean = true

          override suspend fun notify(
            title: String,
            body: String,
          ) = Unit
        }
      val repository =
        SurfaceSnapshotRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = testJson(),
          localNotifier = notifier,
          permissionPrompter =
            object : PermissionPrompter {
              override suspend fun hasLocationPermission(): Boolean = true

              override suspend fun requestLocationPermission(): Boolean = true
            },
          storageDirectoryProvider =
            object : StorageDirectoryProvider {
              override val rootPath: String = root
            },
          settingsRepository = FakeSettingsRepository(),
          favoritesRepository = FakeFavoritesRepository(),
          stationsRepository = FakeStationsRepository(),
          scope = backgroundScope,
        )
      repository.bootstrap()
      val now = currentTimeMs()
      val session =
        SurfaceMonitoringSession(
          stationId = "station-1",
          stationName = "Plaza España",
          cityId = City.ZARAGOZA.id,
          kind = SurfaceMonitoringKind.Bikes,
          status = SurfaceMonitoringStatus.Monitoring,
          bikesAvailable = 5,
          docksAvailable = 7,
          statusLevel = SurfaceStatusLevel.Good,
          startedAtEpoch = now,
          expiresAtEpoch = now + 600_000L,
          lastUpdatedEpoch = now,
          isActive = true,
        )

      val refreshJob = launch(Dispatchers.Default) { repository.refreshSnapshot() }
      withContext(Dispatchers.Default) {
        withTimeout(5_000L) { notifierEntered.await() }
      }
      val saveJob =
        launch(Dispatchers.Default) {
          repository.saveMonitoringSessions(listOf(session))
        }
      withContext(Dispatchers.Default) {
        withTimeout(5_000L) { saveJob.join() }
      }
      assertEquals(
        listOf("station-1"),
        repository.currentBundle()?.monitoringSessions?.map { it.stationId },
      )
      assertFalse(releaseNotifier.isCompleted)

      releaseNotifier.complete(Unit)
      withContext(Dispatchers.Default) {
        withTimeout(5_000L) { refreshJob.join() }
      }
      assertEquals(
        listOf("station-1"),
        repository.currentBundle()?.monitoringSessions?.map { it.stationId },
      )
    }
}
