package com.gcaguilar.biciradar.core

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.local.createJdbcDriver
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.runTest
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StationsRepositoryCityChangeJvmTest {
  @Test
  fun `city change refresh replaces old cached city after cancelled concurrent load`() =
    runTest {
      val database = createCityChangeTestDatabase()
      val cacheStore = StationCacheStore(database)
      cacheStore.save(
        cityId = City.ZARAGOZA.id,
        stations =
          listOf(
            Station(
              id = "station-zaragoza",
              name = "Old city station",
              address = "Centro",
              location = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude),
              bikesAvailable = 2,
              slotsFree = 8,
              distanceMeters = 0,
            ),
          ),
      )
      val settingsRepository = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      settingsRepository.setSelectedCity(City.BARCELONA)
      val networkGate = CompletableDeferred<Unit>()
      val locationGate = CompletableDeferred<Unit>()
      var locationCalls = 0
      var networkCalls = 0
      val repository =
        StationsRepositoryImpl(
          remoteDataSource =
            object : StationsRemoteDataSource {
              override suspend fun fetchStations(origin: GeoPoint): List<Station> {
                networkCalls++
                networkGate.await()
                return listOf(
                  Station(
                    id = "station-barcelona",
                    name = "New city station",
                    address = "Centro",
                    location = GeoPoint(City.BARCELONA.defaultLatitude, City.BARCELONA.defaultLongitude),
                    bikesAvailable = 5,
                    slotsFree = 5,
                    distanceMeters = 0,
                  ),
                )
              }

              override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> =
                emptyMap()
            },
          cacheManager =
            StationsCacheManagerImpl(
              database = database,
              cacheStore = cacheStore,
            ),
          locationProvider =
            object : LocationProvider {
              override suspend fun currentLocation(): GeoPoint? {
                locationCalls++
                if (locationCalls > 1) locationGate.await()
                return GeoPoint(City.BARCELONA.defaultLatitude, City.BARCELONA.defaultLongitude)
              }
            },
          settingsRepository = settingsRepository,
          scope = backgroundScope,
          logger = NoOpLogger,
        )

      repository.state.test {
        val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
        awaitMatch { state -> state.isLoading && state.stations.isEmpty() }

        val extraLoad = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
        assertEquals(2, locationCalls)
        extraLoad.cancelAndJoin()

        networkGate.complete(Unit)
        refresh.await()

        val state =
          awaitMatch { current ->
            !current.isLoading && current.stations.any { station -> station.id == "station-barcelona" }
          }
        assertFalse(state.isLoading)
        assertEquals(listOf("station-barcelona"), state.stations.map(Station::id))
        assertEquals(1, networkCalls)
        cancelAndIgnoreRemainingEvents()
      }
    }
}

private suspend fun <T> ReceiveTurbine<T>.awaitMatch(predicate: (T) -> Boolean): T {
  repeat(30) {
    val item = awaitItem()
    if (predicate(item)) return item
  }
  val fallback = awaitItem()
  assertTrue(predicate(fallback))
  return fallback
}

private fun createCityChangeTestDatabase(): BiciRadarDatabase {
  val dbPath = "${File(System.getProperty("java.io.tmpdir")).absolutePath}/biciradar-city-change-${Random.nextInt()}.db"
  val driver = createJdbcDriver(dbPath)
  return BiciRadarDatabase(driver)
}
