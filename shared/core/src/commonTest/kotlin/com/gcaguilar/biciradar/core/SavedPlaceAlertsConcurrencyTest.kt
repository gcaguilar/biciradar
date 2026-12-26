package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.FileSystem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SavedPlaceAlertsConcurrencyTest {
  private fun testCoroutineScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

  private fun newRepo(
    root: String,
    fileSystem: FileSystem = FileSystem.SYSTEM,
  ): SavedPlaceAlertsRepositoryImpl =
    SavedPlaceAlertsRepositoryImpl(
      fileSystem = fileSystem,
      json = Json { ignoreUnknownKeys = true },
      storageDirectoryProvider =
        object : StorageDirectoryProvider {
          override val rootPath: String = root
        },
      scope = testCoroutineScope(),
    )

  private fun newRoot(prefix: String): String =
    "${FileSystem.SYSTEM_TEMPORARY_DIRECTORY}/biciradar-$prefix-${Random.nextInt()}"

  @Test
  fun `empty rules skip station loading`() =
    runTest {
      val stations = FakeStationsRepository()
      val evaluate = EvaluateSavedPlaceAlerts(newRepo(newRoot("empty")), stations, SavedPlaceAlertsEvaluator())
      assertTrue(evaluate.execute().isEmpty())
      assertEquals(0, stations.loadIfNeededCount)
    }

  @Test
  fun `cancellation inside file write still publishes committed rules`() =
    runTest {
      val fs = ToggleFailWritesFileSystem()
      val repo = newRepo(newRoot("cancel"), fs)
      repo.bootstrap()
      val target = SavedPlaceAlertTarget.Station("station", "zaragoza", "Uno")
      val mutation =
        launch {
          fs.cancelOnWrite = coroutineContext[Job]
          repo.createRule(target, SavedPlaceAlertCondition.BikesEqualsZero)
        }
      mutation.join()
      assertTrue(mutation.isCancelled)
      repo.createRule(target, SavedPlaceAlertCondition.DocksEqualsZero)
      assertEquals(2, repo.currentRules().size)
    }

  @Test
  fun `concurrent alert additions do not lose updates`() =
    runTest {
      val root = newRoot("alerts-concurrent-add")
      val repo = newRepo(root)
      repo.bootstrap()

      val targets =
        List(16) { index ->
          SavedPlaceAlertTarget.Station(
            stationId = "station-$index",
            cityId = "zaragoza",
            stationName = "Estación $index",
          )
        }
      val results =
        targets
          .mapIndexed { index, target ->
            async(Dispatchers.Default) {
              repo.createRule(target, SavedPlaceAlertCondition.BikesAtLeast(index + 1))
            }
          }.awaitAll()

      assertTrue(results.all { it is CreateAlertResult.Created })
      assertEquals(16, repo.currentRules().size)

      val reloaded = newRepo(root)
      reloaded.bootstrap()
      assertEquals(16, reloaded.currentRules().size)
      assertEquals(
        repo.currentRules().map { it.id }.sorted(),
        reloaded.currentRules().map { it.id }.sorted(),
      )
    }

  @Test
  fun `evaluation does not clobber a rule added while stations load`() =
    runTest {
      val root = newRoot("alerts-concurrent-evaluate")
      val repo = newRepo(root)
      repo.bootstrap()
      val firstTarget = SavedPlaceAlertTarget.Station("station-1", "zaragoza", "Uno")
      repo.createRule(firstTarget, SavedPlaceAlertCondition.BikesAtLeast(1))

      val loadStarted = CompletableDeferred<Unit>()
      val releaseLoad = CompletableDeferred<Unit>()
      val stations =
        object : StationsRepository {
          override val state =
            MutableStateFlow(
              StationsState(
                stations =
                  listOf(
                    Station(
                      id = "station-1",
                      name = "Uno",
                      address = "Centro",
                      location = GeoPoint(41.65, -0.88),
                      bikesAvailable = 2,
                      slotsFree = 5,
                      distanceMeters = 100,
                    ),
                    Station(
                      id = "station-2",
                      name = "Dos",
                      address = "Centro",
                      location = GeoPoint(41.651, -0.88),
                      bikesAvailable = 1,
                      slotsFree = 6,
                      distanceMeters = 200,
                    ),
                  ),
                isLoading = false,
              ),
            )

          override suspend fun loadIfNeeded() {
            loadStarted.complete(Unit)
            releaseLoad.await()
          }

          override suspend fun forceRefresh() = Unit

          override suspend fun refreshAvailability(stationIds: List<String>) = Unit

          override fun stationById(stationId: String): Station? =
            state.value.stations.firstOrNull { it.id == stationId }
        }
      val evaluate = EvaluateSavedPlaceAlerts(repo, stations, SavedPlaceAlertsEvaluator())

      val evaluationJob = launch { evaluate.execute(nowEpoch = 10_000L) }
      loadStarted.await()

      val secondTarget = SavedPlaceAlertTarget.Station("station-2", "zaragoza", "Dos")
      val added = repo.createRule(secondTarget, SavedPlaceAlertCondition.DocksAtLeast(1))
      assertIs<CreateAlertResult.Created>(added)

      val absent = SavedPlaceAlertTarget.Station("absent", "zaragoza", "Tres")
      repo.createRule(absent, SavedPlaceAlertCondition.BikesEqualsZero)
      releaseLoad.complete(Unit)
      evaluationJob.join()

      assertEquals(3, repo.currentRules().size)
      val reloaded = newRepo(root)
      reloaded.bootstrap()
      assertEquals(repo.currentRules(), reloaded.currentRules())
      val byStation = repo.currentRules().associateBy { it.target.stationId }
      assertTrue(byStation.getValue("station-1").lastConditionMatched)
      assertTrue(byStation.getValue("station-2").lastConditionMatched)
    }
}
