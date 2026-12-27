package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.local.StationEntity
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StationsRepositoryAuditTest {
  @Test
  fun `loadIfNeeded during active forceRefresh waits without a second network request`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val networkGate = CompletableDeferred<Unit>()
      var locationCalls = 0
      var networkCalls = 0
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = {
            locationCalls++
            origin
          },
          fetchStations = {
            networkCalls++
            networkGate.await()
            listOf(station("zaragoza", origin))
          },
        )

      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      val load = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      assertEquals(1, networkCalls)
      assertEquals(2, locationCalls)
      assertTrue(repository.state.value.isLoading)

      networkGate.complete(Unit)
      refresh.await()
      load.await()

      assertEquals(1, networkCalls)
      assertFalse(repository.state.value.isLoading)
      assertEquals(
        listOf("zaragoza"),
        repository.state.value.stations
          .map(Station::id),
      )
    }

  @Test
  fun `stale refresh failure cannot overwrite a newer successful refresh`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var calls = 0
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = {
            val call = calls++
            gates[call].await()
            if (call == 0) error("old failure")
            listOf(station("new", origin))
          },
        )

      val oldRefresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      val newRefresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertEquals(2, calls)

      gates[1].complete(Unit)
      newRefresh.await()
      gates[0].complete(Unit)
      oldRefresh.await()

      val state = repository.state.value
      assertEquals(listOf("new"), state.stations.map(Station::id))
      assertNull(state.errorMessage)
      assertFalse(state.isLoading)
      assertEquals(StationDataSource.Network, state.dataSource)
    }

  @Test
  fun `stale refresh success is not cached over a newer refresh`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val cache = RecordingCacheManager()
      val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var calls = 0
      val repository =
        repository(
          settingsRepository = settings,
          cacheManager = cache,
          currentLocation = { origin },
          fetchStations = {
            val call = calls++
            gates[call].await()
            listOf(station(if (call == 0) "old" else "new", origin))
          },
        )

      val oldRefresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      val newRefresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      gates[1].complete(Unit)
      newRefresh.await()
      gates[0].complete(Unit)
      oldRefresh.await()

      assertEquals(
        listOf("new"),
        repository.state.value.stations
          .map(Station::id),
      )
      assertEquals(listOf(listOf("new")), cache.savedStationIds)
    }

  @Test
  fun `availability result is dropped after a newer full refresh committed`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val availabilityGate = CompletableDeferred<Map<String, StationAvailability>>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var stationCalls = 0
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = {
            stationCalls++
            listOf(station("station-1", origin, bikes = if (stationCalls == 1) 1 else 5))
          },
          fetchAvailability = { availabilityGate.await() },
        )

      repository.forceRefresh()
      assertEquals(
        1,
        repository.state.value.stations
          .single()
          .bikesAvailable,
      )

      val availability =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.refreshAvailability(listOf("station-1"))
        }
      repository.forceRefresh()
      assertEquals(
        5,
        repository.state.value.stations
          .single()
          .bikesAvailable,
      )

      availabilityGate.complete(mapOf("station-1" to StationAvailability(bikesAvailable = 99, slotsFree = 0)))
      availability.await()

      assertEquals(
        5,
        repository.state.value.stations
          .single()
          .bikesAvailable,
      )
      assertEquals(
        6,
        repository.state.value.stations
          .single()
          .slotsFree,
      )
    }

  @Test
  fun `partial availability refresh only updates matched stations in non-database mode`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = {
            listOf(
              station("station-1", origin, bikes = 2, slots = 8, updatedAtEpoch = 100L),
              station("station-2", origin, bikes = 3, slots = 7, updatedAtEpoch = 100L),
            )
          },
          fetchAvailability = {
            mapOf("station-1" to StationAvailability(bikesAvailable = 9, slotsFree = 1))
          },
        )

      repository.forceRefresh()
      val before = repository.state.value

      repository.refreshAvailability(listOf("station-1"))

      val after = repository.state.value
      val updated = after.stations.first { it.id == "station-1" }
      val untouched = after.stations.first { it.id == "station-2" }
      assertEquals(9, updated.bikesAvailable)
      assertEquals(1, updated.slotsFree)
      assertTrue(updated.updatedAtEpoch != 100L)
      assertEquals(3, untouched.bikesAvailable)
      assertEquals(7, untouched.slotsFree)
      assertEquals(100L, untouched.updatedAtEpoch)
      assertEquals(before.lastUpdatedEpoch, after.lastUpdatedEpoch)
      assertEquals(before.freshness, after.freshness)
      assertEquals(before.dataSource, after.dataSource)
      assertNull(after.errorMessage)
    }

  @Test
  fun `availability failure leaves loaded stations and error state untouched`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = { listOf(station("station-1", origin, bikes = 4, slots = 6)) },
          fetchAvailability = { error("availability offline") },
        )

      repository.forceRefresh()
      val before = repository.state.value

      repository.refreshAvailability(listOf("station-1"))

      assertEquals(before, repository.state.value)
    }

  @Test
  fun `city reset cancels pending availability and clears state and cache`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val cache = RecordingCacheManager()
      val availabilityGate = CompletableDeferred<Map<String, StationAvailability>>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          cacheManager = cache,
          currentLocation = { origin },
          fetchStations = { listOf(station(settings.currentSelectedCity().id, origin)) },
          fetchAvailability = { availabilityGate.await() },
        )

      repository.forceRefresh()
      assertEquals(
        listOf(City.ZARAGOZA.id),
        repository.state.value.stations
          .map(Station::id),
      )

      val availability =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.refreshAvailability(listOf("station-1"))
        }
      repository.resetForCityChange {
        assertTrue(
          repository.state.value.stations
            .isEmpty(),
        )
        assertFalse(repository.state.value.isLoading)
        settings.setSelectedCity(City.BARCELONA)
      }

      availability.join()
      assertTrue(availability.isCancelled)
      assertEquals(1, cache.clearCount)
      assertTrue(
        repository.state.value.stations
          .isEmpty(),
      )
      assertFalse(repository.state.value.isLoading)

      repository.forceRefresh()
      assertEquals(
        listOf(City.BARCELONA.id),
        repository.state.value.stations
          .map(Station::id),
      )
    }

  @Test
  fun `city reset clears last good location before loading the new city`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val oldLocation = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val requestedOrigins = mutableListOf<GeoPoint>()
      var useLocation = true
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { if (useLocation) oldLocation else null },
          fetchStations = { origin ->
            requestedOrigins += origin
            listOf(station(settings.currentSelectedCity().id, origin))
          },
        )

      repository.forceRefresh()
      repository.resetForCityChange {
        useLocation = false
        settings.setSelectedCity(City.MADRID)
      }
      repository.forceRefresh()

      assertEquals(oldLocation, requestedOrigins.first())
      assertEquals(
        GeoPoint(City.MADRID.defaultLatitude, City.MADRID.defaultLongitude),
        requestedOrigins.last(),
      )
    }

  @Test
  fun `direct city selection resets the previous active city on next request`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val cache = RecordingCacheManager()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          cacheManager = cache,
          currentLocation = { origin },
          fetchStations = { listOf(station(settings.currentSelectedCity().id, origin)) },
        )

      repository.forceRefresh()
      settings.setSelectedCity(City.VALENCIA)
      repository.forceRefresh()

      assertEquals(1, cache.clearCount)
      assertEquals(
        listOf(City.VALENCIA.id),
        repository.state.value.stations
          .map(Station::id),
      )
    }

  @Test
  fun `cancelled refresh clears loading and a later load retries cleanly`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val locationGate = CompletableDeferred<Unit>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var blockLocation = true
      var networkCalls = 0
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = {
            if (blockLocation) locationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            listOf(station("station-1", origin))
          },
        )

      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertTrue(repository.state.value.isLoading)
      refresh.cancelAndJoin()
      assertFalse(repository.state.value.isLoading)

      blockLocation = false
      repository.loadIfNeeded()
      assertEquals(1, networkCalls)
      assertFalse(repository.state.value.isLoading)
      assertEquals(
        listOf("station-1"),
        repository.state.value.stations
          .map(Station::id),
      )
    }

  @Test
  fun `cancelling while cache write is in flight still commits validated result`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val saveGate = CompletableDeferred<Unit>()
      val cache = RecordingCacheManager(saveGate = saveGate)
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          cacheManager = cache,
          currentLocation = { origin },
          fetchStations = { listOf(station("saved", it)) },
        )

      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertTrue(repository.state.value.isLoading)
      refresh.cancel()
      saveGate.complete(Unit)
      refresh.join()

      assertEquals(listOf(listOf("saved")), cache.savedStationIds)
      assertEquals(
        listOf("saved"),
        repository.state.value.stations
          .map(Station::id),
      )
      assertFalse(repository.state.value.isLoading)
    }

  @Test
  fun `concurrent partial availability requests are serialized and both applied`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val firstGate = CompletableDeferred<Unit>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val fetchOrder = mutableListOf<List<String>>()
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = {
            listOf(
              station("station-1", origin, bikes = 1, slots = 9),
              station("station-2", origin, bikes = 2, slots = 8),
            )
          },
          fetchAvailability = { ids ->
            fetchOrder += ids
            if (ids == listOf("station-1")) {
              firstGate.await()
              mapOf("station-1" to StationAvailability(bikesAvailable = 7, slotsFree = 3))
            } else {
              mapOf("station-2" to StationAvailability(bikesAvailable = 6, slotsFree = 4))
            }
          },
        )

      repository.forceRefresh()
      val first =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.refreshAvailability(listOf("station-1"))
        }
      val second =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.refreshAvailability(listOf("station-2"))
        }
      assertEquals(listOf(listOf("station-1")), fetchOrder)

      firstGate.complete(Unit)
      first.await()
      second.await()

      assertEquals(
        listOf(listOf("station-1"), listOf("station-2")),
        fetchOrder,
      )
      val state = repository.state.value
      val station1 = state.stations.first { it.id == "station-1" }
      val station2 = state.stations.first { it.id == "station-2" }
      assertEquals(7, station1.bikesAvailable)
      assertEquals(3, station1.slotsFree)
      assertEquals(6, station2.bikesAvailable)
      assertEquals(4, station2.slotsFree)
    }

  @Test
  fun `older load recovers when newer refresh is cancelled before publishing`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val initialLocationGate = CompletableDeferred<Unit>()
      val refreshNetworkGate = CompletableDeferred<Unit>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var locationCalls = 0
      var networkCalls = 0
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = {
            locationCalls++
            if (locationCalls == 1) initialLocationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            if (networkCalls == 1) {
              refreshNetworkGate.await()
              listOf(station("stale", it))
            } else {
              listOf(station("recovered", it))
            }
          },
        )

      val load = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      assertEquals(1, networkCalls)

      refresh.cancel()
      initialLocationGate.complete(Unit)
      load.await()
      refresh.join()

      assertTrue(refresh.isCancelled)
      assertEquals(2, networkCalls)
      assertEquals(
        listOf("recovered"),
        repository.state.value.stations
          .map(Station::id),
      )
      assertFalse(repository.state.value.isLoading)
    }

  @Test
  fun `load waiting on a cancelled refresh recovers with its own request`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val refreshNetworkGate = CompletableDeferred<Unit>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var networkCalls = 0
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = {
            networkCalls++
            if (networkCalls == 1) {
              refreshNetworkGate.await()
              listOf(station("stale", it))
            } else {
              listOf(station("recovered", it))
            }
          },
        )

      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      val load = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      assertEquals(1, networkCalls)

      refresh.cancel()
      load.await()
      refresh.join()

      assertTrue(refresh.isCancelled)
      assertEquals(2, networkCalls)
      assertEquals(
        listOf("recovered"),
        repository.state.value.stations
          .map(Station::id),
      )
      assertFalse(repository.state.value.isLoading)
    }

  @Test
  fun `older load does not overwrite a newer failed refresh result`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val initialLocationGate = CompletableDeferred<Unit>()
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      var locationCalls = 0
      var networkCalls = 0
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = {
            locationCalls++
            if (locationCalls == 1) initialLocationGate.await()
            origin
          },
          fetchStations = {
            networkCalls++
            error("refresh failed")
          },
        )

      val load = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      val refresh = async(start = CoroutineStart.UNDISPATCHED) { repository.forceRefresh() }
      refresh.await()
      initialLocationGate.complete(Unit)
      load.await()

      assertEquals(1, networkCalls)
      val state = repository.state.value
      assertTrue(state.stations.isEmpty())
      assertEquals("refresh failed", state.errorMessage)
      assertEquals(DataFreshness.Unavailable, state.freshness)
    }

  @Test
  fun `empty network response without database is unavailable not fresh`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val origin = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude)
      val repository =
        repository(
          settingsRepository = settings,
          currentLocation = { origin },
          fetchStations = { emptyList() },
        )

      repository.forceRefresh()

      val state = repository.state.value
      assertTrue(state.stations.isEmpty())
      assertEquals(DataFreshness.Unavailable, state.freshness)
      assertNull(state.lastUpdatedEpoch)
      assertEquals(StationDataSource.Network, state.dataSource)
      assertFalse(state.isLoading)
    }

  private fun TestScope.repository(
    settingsRepository: SettingsRepository,
    cacheManager: StationsCacheManager = NoOpStationsCacheManager(),
    currentLocation: suspend () -> GeoPoint?,
    fetchStations: suspend (GeoPoint) -> List<Station>,
    fetchAvailability: suspend (List<String>) -> Map<String, StationAvailability> = { emptyMap() },
  ) = StationsRepositoryImpl(
    remoteDataSource =
      object : StationsRemoteDataSource {
        override suspend fun fetchStations(origin: GeoPoint): List<Station> = fetchStations(origin)

        override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> =
          fetchAvailability(stationIds)
      },
    cacheManager = cacheManager,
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

private class RecordingCacheManager(
  private val saveGate: CompletableDeferred<Unit>? = null,
) : StationsCacheManager {
  val savedStationIds = mutableListOf<List<String>>()
  var clearCount = 0

  override val stationsFlow: Flow<List<StationEntity>>? = null

  override val metadataFlow: Flow<CacheMetadata?>? = null

  override fun isFresh(cityId: String): Boolean = false

  override fun lastUpdated(cityId: String): Long? = null

  override suspend fun save(
    cityId: String,
    stations: List<Station>,
  ) {
    saveGate?.await()
    savedStationIds += stations.map(Station::id)
  }

  @OptIn(kotlin.experimental.ExperimentalObjCRefinement::class)
  override suspend fun updateAvailability(
    availability: Map<String, Pair<Int, Int>>,
    refreshedAt: Long,
  ) = Unit

  override suspend fun clear() {
    clearCount++
  }
}
