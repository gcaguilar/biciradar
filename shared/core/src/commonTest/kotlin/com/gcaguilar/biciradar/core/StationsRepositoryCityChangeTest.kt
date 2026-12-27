package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StationsRepositoryCityChangeTest {
  @Test
  fun `city reset cancels old network work before publishing the new city`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.BARCELONA)
      val entered = CompletableDeferred<Unit>()
      val stations =
        repository(settings, { null }) { origin ->
          if (entered.complete(Unit)) awaitCancellation()
          listOf(station("madrid", origin))
        }
      val old = async { stations.loadIfNeeded() }
      entered.await()
      stations.resetForCityChange {
        assertTrue(old.isCancelled)
        settings.setSelectedCity(City.MADRID)
      }
      stations.forceRefresh()
      val loaded = stations.state.value.stations
      assertEquals("madrid", loaded.single().id)
    }

  private fun TestScope.repository(
    settingsRepository: SettingsRepository,
    currentLocation: suspend () -> GeoPoint?,
    fetchStations: suspend (GeoPoint) -> List<Station>,
  ) = StationsRepositoryImpl(
    remoteDataSource =
      object : StationsRemoteDataSource {
        override suspend fun fetchStations(origin: GeoPoint): List<Station> = fetchStations(origin)

        override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> = emptyMap()
      },
    cacheManager = NoOpStationsCacheManager(),
    locationProvider =
      object : LocationProvider {
        override suspend fun currentLocation(): GeoPoint? = currentLocation()
      },
    settingsRepository = settingsRepository,
    scope = backgroundScope,
    logger = NoOpLogger,
  )

  private fun station(
    id: String,
    origin: GeoPoint,
  ) = Station(
    id = id,
    name = "Station $id",
    address = "Street",
    location = origin,
    bikesAvailable = 4,
    slotsFree = 6,
    distanceMeters = 0,
  )

  @Test
  fun `cancelling loadIfNeeded during location lookup does not strand city refresh`() =
    runTest {
      val settingsRepository = FakeSettingsRepository(selectedCityValue = City.BARCELONA)
      val networkGate = CompletableDeferred<Unit>()
      val additionalLocationGate = CompletableDeferred<Unit>()
      var locationCalls = 0
      var networkCalls = 0
      val origin = GeoPoint(City.BARCELONA.defaultLatitude, City.BARCELONA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settingsRepository,
          currentLocation = {
            locationCalls++
            if (locationCalls > 1) additionalLocationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            networkGate.await()
            listOf(station("station-barcelona", origin))
          },
        )

      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertTrue(repository.state.value.isLoading)
      assertEquals(1, locationCalls)
      assertEquals(1, networkCalls)

      val extraLoad = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      assertEquals(2, locationCalls)
      extraLoad.cancelAndJoin()

      networkGate.complete(Unit)
      refresh.await()

      val state = repository.state.value
      assertFalse(state.isLoading)
      assertEquals(listOf("station-barcelona"), state.stations.map(Station::id))
    }

  @Test
  fun `older initial load cannot supersede a forceRefresh claimed after it`() =
    runTest {
      val settingsRepository = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val initialLocationGate = CompletableDeferred<Unit>()
      val networkGate = CompletableDeferred<Unit>()
      var locationCalls = 0
      var networkCalls = 0
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settingsRepository,
          currentLocation = {
            locationCalls++
            if (locationCalls == 1) initialLocationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            networkGate.await()
            listOf(station("station-zaragoza", origin))
          },
        )

      val initialLoad = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertTrue(repository.state.value.isLoading)

      initialLocationGate.complete(Unit)
      runCurrent()
      assertFalse(initialLoad.isCompleted)
      assertEquals(1, networkCalls)
      assertTrue(repository.state.value.isLoading)

      networkGate.complete(Unit)
      refresh.await()
      initialLoad.await()
      val state = repository.state.value
      assertFalse(state.isLoading)
      assertEquals(listOf("station-zaragoza"), state.stations.map(Station::id))
    }

  @Test
  fun `older initial load recovers after newer refresh is cancelled while waiting`() =
    runTest {
      val settingsRepository = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val initialLocationGate = CompletableDeferred<Unit>()
      val networkGate = CompletableDeferred<Unit>()
      var locationCalls = 0
      var networkCalls = 0
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settingsRepository,
          currentLocation = {
            locationCalls++
            if (locationCalls == 1) initialLocationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            if (networkCalls == 1) {
              networkGate.await()
              listOf(station("stale", it))
            } else {
              listOf(station("recovered", it))
            }
          },
        )

      val initialLoad = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertTrue(repository.state.value.isLoading)

      initialLocationGate.complete(Unit)
      runCurrent()
      assertFalse(initialLoad.isCompleted)
      assertEquals(1, networkCalls)

      refresh.cancel()
      runCurrent()
      initialLoad.await()
      refresh.join()

      assertTrue(refresh.isCancelled)
      assertEquals(2, networkCalls)
      val state = repository.state.value
      assertFalse(state.isLoading)
      assertEquals(listOf("recovered"), state.stations.map(Station::id))
    }

  @Test
  fun `cancelling forceRefresh during location lookup clears loading and allows retry`() =
    runTest {
      val settingsRepository = FakeSettingsRepository(selectedCityValue = City.MADRID)
      val locationGate = CompletableDeferred<Unit>()
      var blockLocation = true
      var networkCalls = 0
      val origin = GeoPoint(City.MADRID.defaultLatitude, City.MADRID.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settingsRepository,
          currentLocation = {
            if (blockLocation) locationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            listOf(station("station-madrid", origin))
          },
        )

      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertTrue(repository.state.value.isLoading)
      refresh.cancelAndJoin()
      assertFalse(repository.state.value.isLoading)

      blockLocation = false
      repository.loadIfNeeded()

      val state = repository.state.value
      assertFalse(state.isLoading)
      assertEquals(listOf("station-madrid"), state.stations.map(Station::id))
      assertEquals(1, networkCalls)
    }
}
