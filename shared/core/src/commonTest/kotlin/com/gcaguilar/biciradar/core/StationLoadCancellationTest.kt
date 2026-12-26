package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StationLoadCancellationTest {
  private val gate = CompletableDeferred<Unit>()
  private var requests = 0

  private fun TestScope.repository(location: () -> GeoPoint? = { null }) =
    StationsRepositoryImpl(
      remoteDataSource =
        object : StationsRemoteDataSource {
          override suspend fun fetchStations(origin: GeoPoint): List<Station> {
            requests++
            gate.await()
            return emptyList()
          }

          override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> =
            throw CancellationException("availability")
        },
      cacheManager = NoOpStationsCacheManager(),
      locationProvider =
        object : LocationProvider {
          override suspend fun currentLocation(): GeoPoint? = location()
        },
      settingsRepository = FakeSettingsRepository(),
      scope = backgroundScope,
      logger = NoOpLogger,
    )

  @Test
  fun cancellingWaiterLeavesOwnerRunning() =
    runTest {
      val repository = repository()
      val owner = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      waiter.cancelAndJoin()
      assertTrue(owner.isActive)
      gate.complete(Unit)
      owner.await()
      assertEquals(1, requests)
    }

  @Test
  fun ownerCancellationReachesWaitersAndAllowsRetry() =
    runTest {
      val repository = repository()
      val owner = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { repository.loadIfNeeded() }
      owner.cancelAndJoin()
      assertFailsWith<CancellationException> { waiter.await() }
      assertFalse(repository.state.value.isLoading)
      gate.complete(Unit)
      repository.loadIfNeeded()
      assertEquals(2, requests)
    }

  @Test
  fun explicitCancellationIsNotConvertedToFallback() =
    runTest {
      val repository = repository { throw CancellationException("location") }
      gate.cancel()
      assertFailsWith<CancellationException> { repository.loadIfNeeded() }
      assertFailsWith<CancellationException> { repository.refreshAvailability(listOf("1")) }
      assertEquals(0, requests)
      val remote = repository()
      assertFailsWith<CancellationException> { remote.loadIfNeeded() }
      assertFalse(remote.state.value.isLoading)
    }
}
