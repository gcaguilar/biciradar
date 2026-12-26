package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.ForwardingFileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.Sink
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SavedPlaceAlertsCoreTest {
  private fun testCoroutineScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

  @Test
  fun `saved place alerts repository persists rules across instances`() =
    runTest {
      val root = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-alerts-${Random.nextInt()}"
      val json = Json { ignoreUnknownKeys = true }
      val storage =
        object : StorageDirectoryProvider {
          override val rootPath: String = root
        }
      val repo =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = json,
          storageDirectoryProvider = storage,
          scope = testCoroutineScope(),
        )
      repo.bootstrap()
      val target = SavedPlaceAlertTarget.Home("station-home", "zaragoza", "Casa")
      repo.upsertRule(target, SavedPlaceAlertCondition.BikesAtLeast(1))
      assertEquals(1, repo.currentRules().size)
      assertEquals(SavedPlaceAlertCondition.BikesAtLeast(1), repo.ruleForTarget(target)?.condition)
      assertTrue(FileSystem.SYSTEM.exists("$root/saved_place_alerts.json".toPath()))

      val repoReloaded =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = json,
          storageDirectoryProvider = storage,
          scope = testCoroutineScope(),
        )
      repoReloaded.bootstrap()
      assertEquals(1, repoReloaded.currentRules().size)
      assertEquals(SavedPlaceAlertCondition.BikesAtLeast(1), repoReloaded.ruleForTarget(target)?.condition)
    }

  @Test
  fun `saved place alerts persist configured bike and dock thresholds across reloads`() =
    runTest {
      val root = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-alerts-thresholds-${Random.nextInt()}"
      val json = Json { ignoreUnknownKeys = true }
      val storage =
        object : StorageDirectoryProvider {
          override val rootPath: String = root
        }
      val repo =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = json,
          storageDirectoryProvider = storage,
          scope = testCoroutineScope(),
        )
      repo.bootstrap()
      val homeTarget = SavedPlaceAlertTarget.Home("station-home", "zaragoza", "Casa")
      val workTarget = SavedPlaceAlertTarget.Work("station-work", "zaragoza", "Trabajo")
      repo.upsertRule(homeTarget, SavedPlaceAlertCondition.BikesAtLeast(3))
      repo.upsertRule(workTarget, SavedPlaceAlertCondition.DocksAtLeast(5))

      assertEquals(
        SavedPlaceAlertCondition.BikesAtLeast(3),
        repo.ruleForTarget(homeTarget)?.condition,
      )
      assertEquals(
        SavedPlaceAlertCondition.DocksAtLeast(5),
        repo.ruleForTarget(workTarget)?.condition,
      )

      val repoReloaded =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = json,
          storageDirectoryProvider = storage,
          scope = testCoroutineScope(),
        )
      repoReloaded.bootstrap()
      assertEquals(2, repoReloaded.currentRules().size)
      assertEquals(
        SavedPlaceAlertCondition.BikesAtLeast(3),
        repoReloaded.ruleForTarget(homeTarget)?.condition,
      )
      assertEquals(
        SavedPlaceAlertCondition.DocksAtLeast(5),
        repoReloaded.ruleForTarget(workTarget)?.condition,
      )
    }

  @Test
  fun `saved place alert thresholds reject zero and negative counts`() {
    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertCondition.BikesAtLeast(0)
    }
    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertCondition.BikesAtLeast(-2)
    }
    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertCondition.DocksAtLeast(0)
    }
    assertFailsWith<IllegalArgumentException> {
      SavedPlaceAlertCondition.DocksAtLeast(-1)
    }
  }

  @Test
  fun `saved place alerts evaluator triggers when condition newly matches`() {
    val target = SavedPlaceAlertTarget.FavoriteStation("station-1", "zaragoza", "Plaza")
    val rule =
      SavedPlaceAlertRule(
        id = target.identityKey(),
        target = target,
        condition = SavedPlaceAlertCondition.BikesAtLeast(1),
        isEnabled = true,
        lastConditionMatched = false,
      )
    val station =
      Station(
        id = "station-1",
        name = "Plaza",
        address = "Centro",
        location = GeoPoint(41.65, -0.88),
        bikesAvailable = 2,
        slotsFree = 5,
        distanceMeters = 120,
      )
    val evaluation =
      SavedPlaceAlertsEvaluator().evaluate(
        rules = listOf(rule),
        stationsState = StationsState(stations = listOf(station)),
        nowEpoch = 9_000_000L,
      )
    assertEquals(1, evaluation.triggers.size)
    assertEquals("station-1", evaluation.triggers.first().stationId)
    assertEquals(9_000_000L, evaluation.updatedRules.single().lastTriggeredEpoch)
    assertEquals(true, evaluation.updatedRules.single().lastConditionMatched)
  }

  @Test
  fun `saved place alert persistence failure does not update rules or return triggers`() =
    runTest {
      val root = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-alerts-failure-${Random.nextInt()}"
      val fileSystem = AlertToggleFailWritesFileSystem()
      val repo =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = fileSystem,
          json = Json { ignoreUnknownKeys = true },
          storageDirectoryProvider =
            object : StorageDirectoryProvider {
              override val rootPath: String = root
            },
          scope = testCoroutineScope(),
        )
      repo.bootstrap()
      val target = SavedPlaceAlertTarget.Station("station-1", City.ZARAGOZA.id, "Plaza España")
      val created = assertIsCreated(repo.createRule(target, SavedPlaceAlertCondition.BikesAtLeast(1)))
      val stations = FakeStationsRepository()
      val evaluate = EvaluateSavedPlaceAlerts(repo, stations, SavedPlaceAlertsEvaluator())

      fileSystem.failWrites = true
      assertFailsWith<SavedPlaceAlertsPersistenceException> {
        repo.createRule(
          SavedPlaceAlertTarget.Station("station-2", City.ZARAGOZA.id, "Otra"),
          SavedPlaceAlertCondition.DocksAtLeast(1),
        )
      }
      assertEquals(listOf(created.rule.id), repo.currentRules().map { it.id })
      assertFailsWith<SavedPlaceAlertsPersistenceException> {
        evaluate.execute(nowEpoch = 10_000L)
      }
      assertFalse(repo.currentRules().single().lastConditionMatched)

      fileSystem.failWrites = false
      repo.createRule(
        SavedPlaceAlertTarget.Station("station-2", City.ZARAGOZA.id, "Otra"),
        SavedPlaceAlertCondition.DocksAtLeast(1),
      )
      assertEquals(2, repo.currentRules().size)
    }

  @Test
  fun `evaluate bootstraps an unbootstrapped repository before evaluating`() =
    runTest {
      val root = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-alerts-eval-bootstrap-${Random.nextInt()}"
      val storage =
        object : StorageDirectoryProvider {
          override val rootPath: String = root
        }
      val seed =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = Json { ignoreUnknownKeys = true },
          storageDirectoryProvider = storage,
          scope = testCoroutineScope(),
        )
      seed.bootstrap()
      val target = SavedPlaceAlertTarget.Station("station-1", City.ZARAGOZA.id, "Plaza España")
      seed.createRule(target, SavedPlaceAlertCondition.BikesAtLeast(1))

      val reloaded =
        SavedPlaceAlertsRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = Json { ignoreUnknownKeys = true },
          storageDirectoryProvider = storage,
          scope = testCoroutineScope(),
        )
      val evaluate = EvaluateSavedPlaceAlerts(reloaded, FakeStationsRepository(), SavedPlaceAlertsEvaluator())

      val triggers = evaluate.execute(nowEpoch = 10_000L)

      assertEquals(1, triggers.size)
      assertEquals("station-1", triggers.single().stationId)
      assertTrue(reloaded.currentRules().single().lastConditionMatched)
    }

  private fun assertIsCreated(result: CreateAlertResult): CreateAlertResult.Created =
    result as? CreateAlertResult.Created ?: error("expected Created but was $result")
}

private class AlertToggleFailWritesFileSystem : ForwardingFileSystem(FileSystem.SYSTEM) {
  var failWrites: Boolean = false

  override fun sink(
    file: Path,
    mustCreate: Boolean,
  ): Sink {
    if (failWrites) error("disk full")
    return super.sink(file, mustCreate)
  }
}
