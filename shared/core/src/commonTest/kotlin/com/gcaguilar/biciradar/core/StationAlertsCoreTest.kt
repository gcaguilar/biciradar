package com.gcaguilar.biciradar.core

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals

class StationAlertsCoreTest {
  private fun newRepo(
    root: String = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-station-alerts-${Random.nextInt()}",
  ) = SavedPlaceAlertsRepositoryImpl(
    fileSystem = FileSystem.SYSTEM,
    json = Json { ignoreUnknownKeys = true },
    storageDirectoryProvider =
      object : StorageDirectoryProvider {
        override val rootPath: String = root
      },
    scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
  )

  private val station = SavedPlaceAlertTarget.Station("s1", "zaragoza", "Plaza España")

  @Test
  fun `several alerts coexist on one station with their own ids`() =
    runTest {
      val repo = newRepo()
      repo.bootstrap()
      val a = repo.createRule(station, SavedPlaceAlertCondition.BikesEqualsZero)
      val b = repo.createRule(station, SavedPlaceAlertCondition.DocksAtLeast(3))
      assertIs<CreateAlertResult.Created>(a)
      assertIs<CreateAlertResult.Created>(b)
      assertNotEquals(a.rule.id, b.rule.id)
      assertEquals(2, repo.rulesForStation("s1", "zaragoza").size)
    }

  @Test
  fun `exact duplicate on the same station is rejected`() =
    runTest {
      val repo = newRepo()
      repo.bootstrap()
      repo.createRule(station, SavedPlaceAlertCondition.BikesAtLeast(2))
      val again = repo.createRule(station, SavedPlaceAlertCondition.BikesAtLeast(2))
      assertIs<CreateAlertResult.Duplicate>(again)
      assertEquals(1, repo.currentRules().size)
    }

  @Test
  fun `same condition on another station is not a duplicate`() =
    runTest {
      val repo = newRepo()
      repo.bootstrap()
      repo.createRule(station, SavedPlaceAlertCondition.BikesAtLeast(2))
      val other =
        repo.createRule(
          SavedPlaceAlertTarget.Station("s2", "zaragoza"),
          SavedPlaceAlertCondition.BikesAtLeast(2),
        )
      assertIs<CreateAlertResult.Created>(other)
    }

  @Test
  fun `rulesForStation finds alerts created from a saved place`() =
    runTest {
      val repo = newRepo()
      repo.bootstrap()
      repo.upsertRule(SavedPlaceAlertTarget.Home("s1", "zaragoza", "Casa"), SavedPlaceAlertCondition.BikesAtLeast(1))
      repo.createRule(station, SavedPlaceAlertCondition.DocksEqualsZero)
      assertEquals(2, repo.rulesForStation("s1", "zaragoza").size)
      assertEquals(0, repo.rulesForStation("s1", "madrid").size)
    }

  @Test
  fun `updating a condition keeps the id and rejects a duplicate`() =
    runTest {
      val repo = newRepo()
      repo.bootstrap()
      val first = repo.createRule(station, SavedPlaceAlertCondition.BikesEqualsZero) as CreateAlertResult.Created
      repo.createRule(station, SavedPlaceAlertCondition.DocksAtLeast(3))

      val updated = repo.updateRuleCondition(first.rule.id, SavedPlaceAlertCondition.BikesAtLeast(4))
      assertIs<CreateAlertResult.Created>(updated)
      assertEquals(first.rule.id, updated.rule.id)

      val clash = repo.updateRuleCondition(first.rule.id, SavedPlaceAlertCondition.DocksAtLeast(3))
      assertIs<CreateAlertResult.Duplicate>(clash)
    }

  @Test
  fun `station alerts survive a reload`() =
    runTest {
      val root = "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-station-alerts-reload-${Random.nextInt()}"
      val repo = newRepo(root)
      repo.bootstrap()
      repo.createRule(station, SavedPlaceAlertCondition.BikesEqualsZero)
      repo.createRule(station, SavedPlaceAlertCondition.DocksAtLeast(3))

      val reloaded = newRepo(root)
      reloaded.bootstrap()
      assertEquals(2, reloaded.rulesForStation("s1", "zaragoza").size)
      assertEquals(
        SavedPlaceKind.Station,
        reloaded
          .currentRules()
          .first()
          .target.kind,
      )
    }
}
