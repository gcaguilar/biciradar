package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.testCoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class FavoritesRepositoryConcurrencyTest {
  @Test
  fun `changing saved roles keeps displaced stations and publishes one consistent snapshot`() =
    runTest {
      val bridge = ScriptedWatchSyncBridge(null) { _, _ -> }
      val repository = createRepository(testDir(), bridge)
      repository.bootstrap()
      repository.assignStationToCategory("a", FavoriteCategoryIds.HOME)
      repository.assignStationToCategory("b", FavoriteCategoryIds.WORK)
      bridge.pushAttempts.clear()

      repository.assignStationToCategory("a", FavoriteCategoryIds.WORK)
      val snapshot = bridge.pushAttempts.single()
      assertEquals(null, snapshot.homeStationId)
      assertEquals("a", snapshot.workStationId)
      assertEquals(setOf("b"), snapshot.favoriteIds)

      repository.assignStationToCategory("b", FavoriteCategoryIds.HOME)
      repository.assignStationToCategory("a", FavoriteCategoryIds.HOME)
      assertEquals(FavoriteCategoryIds.FAVORITE, repository.stationCategory.value["b"])
      repository.assignStationToCategory("a", FavoriteCategoryIds.FAVORITE)
      assertEquals(null, repository.currentHomeStationId())
      assertEquals(null, repository.currentWorkStationId())
      assertEquals(setOf("a", "b"), repository.favoriteIds.value)
    }

  @Test
  fun `peer favorites from another city are ignored after reset`() =
    runTest {
      val dir = testDir()
      val settings =
        com.gcaguilar.biciradar.testutils
          .FakeSettingsRepository(selectedCityValue = City.BARCELONA)
      val bridge =
        ScriptedWatchSyncBridge(
          remote =
            FavoritesSyncSnapshot(
              favoriteIds = setOf("old-zaragoza"),
              updatedAt = 10L,
              cityId = City.ZARAGOZA.id,
            ),
        ) { _, _ -> }
      val repository = createRepository(dir, bridge, settings = settings)
      repository.bootstrap()

      repository.syncFromPeer()

      assertTrue(repository.favoriteIds.value.isEmpty())
    }

  @Test
  fun `phone reset publishes city and empty favorites only after city commit`() =
    runTest {
      val dir = testDir()
      val settings =
        com.gcaguilar.biciradar.testutils
          .FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val pushed = mutableListOf<FavoritesSyncSnapshot>()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) {
            pushed += snapshot
          }

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
        }
      val repository = createRepository(dir, bridge, settings = settings)
      repository.bootstrap()
      repository.toggle("old-zaragoza")
      pushed.clear()

      repository.clearForPeerCity()
      assertTrue(pushed.isEmpty())
      settings.setSelectedCity(City.BARCELONA)
      repository.publishCityReset()

      assertEquals(1, pushed.size)
      assertEquals(City.BARCELONA.id, pushed.single().cityId)
      assertTrue(pushed.single().favoriteIds.isEmpty())
    }

  @Test
  fun `timed out push is not marked pushed and is retried on peer sync`() =
    runTest {
      val dir = testDir()
      val bridge =
        ScriptedWatchSyncBridge(remote = FavoritesSyncSnapshot(updatedAt = 1L)) { attempt, _ ->
          if (attempt == 1) delay(10_000L)
        }
      val repository = createRepository(dir, bridge)
      repository.bootstrap()

      repository.toggle("station-1")

      assertEquals(1, bridge.pushAttempts.size)
      assertEquals(0L, dir.readMeta()["lastPushedUpdatedAt"] ?: 0L)

      repository.syncFromPeer()

      assertEquals(2, bridge.pushAttempts.size)
      val meta = dir.readMeta()
      assertTrue(meta.getValue("lastPushedUpdatedAt") > 0L)
      assertEquals(meta["localUpdatedAt"], meta["lastPushedUpdatedAt"])
    }

  @Test
  fun `failed push does not mark pushed and is retried on peer sync`() =
    runTest {
      val dir = testDir()
      val bridge =
        ScriptedWatchSyncBridge(remote = FavoritesSyncSnapshot(updatedAt = 1L)) { attempt, _ ->
          if (attempt == 1) error("watch unavailable")
        }
      val repository = createRepository(dir, bridge)
      repository.bootstrap()

      repository.toggle("station-1")

      assertEquals(1, bridge.pushAttempts.size)
      assertEquals(0L, dir.readMeta()["lastPushedUpdatedAt"] ?: 0L)

      repository.syncFromPeer()

      assertEquals(2, bridge.pushAttempts.size)
      val meta = dir.readMeta()
      assertTrue(meta.getValue("lastPushedUpdatedAt") > 0L)
      assertEquals(meta["localUpdatedAt"], meta["lastPushedUpdatedAt"])
    }

  @Test
  fun `cancelling a mutation cancels the pending push without marking it pushed`() =
    runTest {
      val dir = testDir()
      val pushStarted = CompletableDeferred<Unit>()
      val never = CompletableDeferred<Unit>()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) {
            pushStarted.complete(Unit)
            never.await()
          }

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
        }
      val repository = createRepository(dir, bridge)
      repository.bootstrap()

      val job = launch { repository.toggle("station-1") }
      pushStarted.await()
      job.cancel()
      job.join()

      assertTrue(job.isCancelled)
      assertEquals(0L, dir.readMeta()["lastPushedUpdatedAt"] ?: 0L)
    }

  @Test
  fun `peer sync does not overwrite a concurrent local edit`() =
    runTest {
      val dir = testDir()
      dir.writeSnapshot(FavoritesSyncSnapshot(favoriteIds = setOf("station-1"), updatedAt = 1_000L))
      dir.writeMeta(localUpdatedAt = 1_000L, lastPushedUpdatedAt = 0L)
      val remoteRequested = CompletableDeferred<Unit>()
      val releaseRemote = CompletableDeferred<Unit>()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = Unit

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? {
            remoteRequested.complete(Unit)
            releaseRemote.await()
            return FavoritesSyncSnapshot(favoriteIds = setOf("station-remote"), updatedAt = 2_000L)
          }
        }
      val repository = createRepository(dir, bridge)
      repository.bootstrap()

      val syncJob = launch { repository.syncFromPeer() }
      remoteRequested.await()
      val toggleJob = launch { repository.toggle("station-local-new") }
      yield()
      releaseRemote.complete(Unit)
      syncJob.join()
      toggleJob.join()

      assertEquals(
        setOf("station-remote", "station-local-new"),
        repository.favoriteIds.value,
      )
    }

  @Test
  fun `local home wins a concurrent remote home assignment`() =
    runTest {
      val dir = testDir()
      dir.writeSnapshot(FavoritesSyncSnapshot(favoriteIds = setOf("initial"), updatedAt = 1L))
      val started = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = Unit

          override suspend fun latestFavorites(): FavoritesSyncSnapshot {
            started.complete(Unit)
            release.await()
            return FavoritesSyncSnapshot(homeStationId = "remote", updatedAt = 2L)
          }
        }
      val repo = createRepository(dir, bridge)
      val sync = launch(Dispatchers.Default) { repo.syncFromPeer() }
      started.await()
      repo.setHomeStationId("local")
      release.complete(Unit)
      sync.join()
      assertEquals(mapOf("local" to FavoriteCategoryIds.HOME), repo.stationCategory.value)
    }

  @Test
  fun `cancellation inside file write still publishes committed favorites`() =
    runTest {
      val fs = ToggleFailWritesFileSystem()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = Unit

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
        }
      val repo = createRepository(testDir(), bridge, fs)
      repo.bootstrap()
      val mutation =
        launch {
          fs.cancelOnWrite = coroutineContext[Job]
          repo.toggle("first")
        }
      mutation.join()
      assertTrue(mutation.isCancelled)
      repo.toggle("second")
      assertEquals(setOf("first", "second"), repo.favoriteIds.value)
    }

  @Test
  fun `local mutations commit while a watch push is blocked`() =
    runTest {
      val dir = testDir()
      val firstPushStarted = CompletableDeferred<Unit>()
      val releaseFirstPush = CompletableDeferred<Unit>()
      val pushed = mutableListOf<FavoritesSyncSnapshot>()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) {
            pushed += snapshot
            if (pushed.size == 1) {
              firstPushStarted.complete(Unit)
              releaseFirstPush.await()
            }
          }

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
        }
      val repository = createRepository(dir, bridge)
      repository.bootstrap()

      val firstJob = launch(Dispatchers.Default) { repository.toggle("station-1") }
      awaitCondition { firstPushStarted.isCompleted }
      val secondJob = launch(Dispatchers.Default) { repository.toggle("station-2") }
      awaitCondition { repository.favoriteIds.value == setOf("station-1", "station-2") }
      assertEquals(1, pushed.size)

      releaseFirstPush.complete(Unit)
      firstJob.join()
      secondJob.join()

      assertEquals(setOf("station-1", "station-2"), repository.favoriteIds.value)
      assertEquals(2, pushed.size)
      assertEquals(setOf("station-1", "station-2"), pushed.last().favoriteIds)
    }

  @Test
  fun `watch pushes are ordered and do not regress meta on concurrent edits`() =
    runTest {
      val dir = testDir()
      val firstPushStarted = CompletableDeferred<Unit>()
      val releaseFirstPush = CompletableDeferred<Unit>()
      val pushed = mutableListOf<FavoritesSyncSnapshot>()
      val bridge =
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) {
            pushed += snapshot
            if (pushed.size == 1) {
              firstPushStarted.complete(Unit)
              releaseFirstPush.await()
            }
          }

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
        }
      val repository = createRepository(dir, bridge)
      repository.bootstrap()

      val firstJob = launch(Dispatchers.Default) { repository.toggle("station-1") }
      awaitCondition { firstPushStarted.isCompleted }
      val secondJob = launch(Dispatchers.Default) { repository.toggle("station-2") }
      releaseFirstPush.complete(Unit)
      firstJob.join()
      secondJob.join()

      assertEquals(2, pushed.size)
      assertEquals(setOf("station-1"), pushed[0].favoriteIds)
      assertEquals(setOf("station-1", "station-2"), pushed[1].favoriteIds)
      val meta = dir.readMeta()
      assertEquals(meta["localUpdatedAt"], meta["lastPushedUpdatedAt"])
    }

  @Test
  fun `failed file persistence keeps favorites state and sync meta unchanged`() =
    runTest {
      val dir = testDir()
      val fileSystem = ToggleFailWritesFileSystem()
      val repository =
        FavoritesRepositoryImpl(
          fileSystem = fileSystem,
          json = Json,
          storageDirectoryProvider =
            object : StorageDirectoryProvider {
              override val rootPath: String = dir.rootPath
            },
          watchSyncBridge =
            object : WatchSyncBridge {
              override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = Unit

              override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
            },
          scope = testCoroutineScope(),
        )
      repository.bootstrap()
      fileSystem.failWrites = true

      assertFailsWith<FavoritesPersistenceException> {
        repository.toggle("station-1")
      }

      assertTrue(repository.favoriteIds.value.isEmpty())
      assertTrue(dir.readMeta().isEmpty())
    }

  private suspend fun awaitCondition(predicate: () -> Boolean) {
    withContext(Dispatchers.Default) {
      withTimeout(5_000L) {
        while (!predicate()) delay(5L)
      }
    }
  }

  private fun createRepository(
    dir: ConcurrentFavoritesTestDir,
    bridge: WatchSyncBridge,
    fileSystem: FileSystem = FileSystem.SYSTEM,
    settings: SettingsRepository? = null,
  ): FavoritesRepositoryImpl =
    FavoritesRepositoryImpl(
      fileSystem = fileSystem,
      json = Json,
      storageDirectoryProvider =
        object : StorageDirectoryProvider {
          override val rootPath: String = dir.rootPath
        },
      watchSyncBridge = bridge,
      scope = testCoroutineScope(),
      settingsRepository = settings,
    )

  private fun testDir(): ConcurrentFavoritesTestDir {
    val rootPath = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-fav-concurrent-${Random.nextInt()}"
    FileSystem.SYSTEM.createDirectories(rootPath.toPath())
    return ConcurrentFavoritesTestDir(rootPath)
  }
}

internal class ToggleFailWritesFileSystem : ForwardingFileSystem(FileSystem.SYSTEM) {
  var failWrites: Boolean = false
  var cancelOnWrite: Job? = null

  override fun sink(
    file: Path,
    mustCreate: Boolean,
  ): Sink {
    cancelOnWrite?.cancel()
    if (failWrites) error("disk full")
    return super.sink(file, mustCreate)
  }
}

private class ConcurrentFavoritesTestDir(
  val rootPath: String,
) {
  private val fileSystem = FileSystem.SYSTEM

  fun writeSnapshot(snapshot: FavoritesSyncSnapshot) {
    fileSystem.write(snapshotPath()) {
      writeUtf8(FavoritesSyncCodec.encode(snapshot))
    }
  }

  fun writeMeta(
    localUpdatedAt: Long,
    lastPushedUpdatedAt: Long,
  ) {
    fileSystem.write(metaPath()) {
      writeUtf8("""{"localUpdatedAt":$localUpdatedAt,"lastPushedUpdatedAt":$lastPushedUpdatedAt}""")
    }
  }

  fun readMeta(): Map<String, Long> {
    val path = metaPath()
    if (!fileSystem.exists(path)) return emptyMap()
    val payload = Json.parseToJsonElement(fileSystem.read(path) { readUtf8() }).jsonObject
    return payload.mapValues { (_, value) -> value.jsonPrimitive.long }
  }

  private fun snapshotPath() = "$rootPath/favorites.json".toPath()

  private fun metaPath() = "$rootPath/favorites-sync-meta.json".toPath()
}

private class ScriptedWatchSyncBridge(
  var remote: FavoritesSyncSnapshot?,
  private val onPush: suspend (Int, FavoritesSyncSnapshot) -> Unit,
) : WatchSyncBridge {
  val pushAttempts = mutableListOf<FavoritesSyncSnapshot>()

  override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) {
    pushAttempts += snapshot
    onPush(pushAttempts.size, snapshot)
  }

  override suspend fun latestFavorites(): FavoritesSyncSnapshot? = remote
}
