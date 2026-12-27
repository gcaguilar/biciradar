package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StationsRepositoryImmediateStateJvmTest {
  @Test
  fun `loadIfNeeded exposes fresh cached stations immediately with real SQLDelight`() =
    runTest {
      withTestDatabase("immediate") { database ->
        val store = StationCacheStore(database)
        store.save(City.ZARAGOZA.id, listOf(station("cached", bikes = 4, slots = 6)))
        val observerDispatcher = PausedDispatcher()
        val observerScope = CoroutineScope(SupervisorJob() + observerDispatcher)
        var networkCalls = 0
        val repository =
          repository(
            database = database,
            scope = observerScope,
            fetchStations = {
              networkCalls++
              error("network should not be used for a fresh cache")
            },
          )

        try {
          repository.loadIfNeeded()

          val state = repository.state.value
          assertEquals(listOf("cached"), state.stations.map(Station::id))
          assertEquals(StationDataSource.Cache, state.dataSource)
          assertFalse(state.isLoading)
          assertNotNull(state.lastUpdatedEpoch)
          assertEquals(0, networkCalls)
          assertTrue(observerDispatcher.tasks.isNotEmpty())
        } finally {
          observerScope.cancel()
        }
      }
    }

  @Test
  fun `forceRefresh and availability publish state immediately with real SQLDelight`() =
    runTest {
      withTestDatabase("immediate") { database ->
        val store = StationCacheStore(database)
        val observerDispatcher = PausedDispatcher()
        val observerScope = CoroutineScope(SupervisorJob() + observerDispatcher)
        val repository =
          repository(
            database = database,
            scope = observerScope,
            fetchStations = { origin ->
              listOf(
                station(
                  id = "network",
                  origin = origin,
                  bikes = 3,
                  slots = 7,
                  updatedAtEpoch = 1_234L,
                ),
              )
            },
            fetchAvailability = {
              mapOf("network" to StationAvailability(bikesAvailable = 9, slotsFree = 1))
            },
          )

        try {
          repository.forceRefresh()

          val refreshed = repository.state.value
          assertEquals(listOf("network"), refreshed.stations.map(Station::id))
          assertEquals(3, refreshed.stations.single().bikesAvailable)
          assertEquals(1_234L, refreshed.stations.single().updatedAtEpoch)
          assertEquals(StationDataSource.Network, refreshed.dataSource)
          assertFalse(refreshed.isLoading)
          assertEquals(
            listOf("network"),
            store.loadStations(City.ZARAGOZA.id)?.map { it.id },
          )
          val globalUpdatedAt = assertNotNull(refreshed.lastUpdatedEpoch)

          repository.refreshAvailability(listOf("network"))

          val available = repository.state.value
          assertEquals(9, available.stations.single().bikesAvailable)
          assertEquals(1, available.stations.single().slotsFree)
          assertTrue(available.stations.single().updatedAtEpoch != 1_234L)
          assertEquals(globalUpdatedAt, available.lastUpdatedEpoch)
          assertEquals(globalUpdatedAt, store.lastUpdated(City.ZARAGOZA.id))
          assertEquals(StationDataSource.Network, available.dataSource)
          assertFalse(available.isLoading)
        } finally {
          observerScope.cancel()
        }
      }
    }

  @Test
  fun `availability does not update a foreign city cache when active city has no data`() =
    runTest {
      withTestDatabase("immediate") { database ->
        val store = StationCacheStore(database)
        store.save(City.ZARAGOZA.id, listOf(station("zaragoza", bikes = 4, slots = 6)))
        val globalUpdatedAt = assertNotNull(store.lastUpdated(City.ZARAGOZA.id))
        val observerDispatcher = PausedDispatcher()
        val observerScope = CoroutineScope(SupervisorJob() + observerDispatcher)
        val repository =
          repository(
            database = database,
            scope = observerScope,
            selectedCity = City.MADRID,
            fetchStations = { error("network should not be used") },
            fetchAvailability = {
              mapOf("zaragoza" to StationAvailability(bikesAvailable = 99, slotsFree = 0))
            },
          )

        try {
          repository.refreshAvailability(listOf("zaragoza"))

          val current = repository.state.value
          assertTrue(current.stations.isEmpty())
          val cached = assertNotNull(store.loadStations(City.ZARAGOZA.id)).single()
          assertEquals(4, cached.bikesAvailable)
          assertEquals(6, cached.slotsFree)
          assertEquals(globalUpdatedAt, store.lastUpdated(City.ZARAGOZA.id))
        } finally {
          observerScope.cancel()
        }
      }
    }

  private fun repository(
    database: BiciRadarDatabase,
    scope: CoroutineScope,
    selectedCity: City = City.ZARAGOZA,
    fetchStations: suspend (GeoPoint) -> List<Station>,
    fetchAvailability: suspend (List<String>) -> Map<String, StationAvailability> = { emptyMap() },
  ) = StationsRepositoryImpl(
    remoteDataSource =
      object : StationsRemoteDataSource {
        override suspend fun fetchStations(origin: GeoPoint): List<Station> = fetchStations(origin)

        override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> =
          fetchAvailability(stationIds)
      },
    cacheManager = StationsCacheManagerImpl(database, StationCacheStore(database)),
    locationProvider =
      object : LocationProvider {
        override suspend fun currentLocation(): GeoPoint? = null
      },
    settingsRepository = FakeSettingsRepository(selectedCityValue = selectedCity),
    scope = scope,
    logger = NoOpLogger,
  )

  private fun station(
    id: String,
    origin: GeoPoint = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude),
    bikes: Int = 4,
    slots: Int = 6,
    updatedAtEpoch: Long? = null,
  ) = Station(
    id = id,
    name = "Station $id",
    address = "Street",
    location = origin,
    bikesAvailable = bikes,
    slotsFree = slots,
    distanceMeters = 0,
    updatedAtEpoch = updatedAtEpoch,
  )
}

private class PausedDispatcher : CoroutineDispatcher() {
  val tasks = mutableListOf<Runnable>()

  override fun dispatch(
    context: CoroutineContext,
    block: Runnable,
  ) {
    tasks += block
  }
}
