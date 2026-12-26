package com.gcaguilar.biciradar.core.geo

import com.gcaguilar.biciradar.core.AutocompleteResult
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.GooglePlacesApi
import com.gcaguilar.biciradar.core.PlaceDetails
import com.gcaguilar.biciradar.core.PlacePrediction
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GeoDeduplicationConcurrencyTest {
  private val plazaResult =
    GeoResult(
      id = "plaza",
      name = "Plaza Espana",
      address = "Plaza Espana, Zaragoza",
      latitude = 41.65,
      longitude = -0.88,
    )

  @Test
  fun `concurrent searches with the same normalized key share one fetch`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var calls = 0
      val useCase =
        GeoSearchUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> {
                calls++
                entered.complete(Unit)
                release.await()
                return listOf(plazaResult)
              }

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? = null
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      val owner = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("Plaza Espana") }
      entered.await()
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("  Plaza   Espana ") }
      assertTrue(waiter.isActive)

      release.complete(Unit)
      assertEquals(listOf(plazaResult), owner.await())
      assertEquals(listOf(plazaResult), waiter.await())
      assertEquals(1, calls)
    }

  @Test
  fun `case variants share single flight and cache`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var calls = 0
      val attemptedQueries = mutableListOf<String>()
      val useCase =
        GeoSearchUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> {
                calls++
                attemptedQueries += query
                entered.complete(Unit)
                release.await()
                return listOf(plazaResult)
              }

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? = null
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      val owner = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("Plaza Espana") }
      entered.await()
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("  PLAZA   ESPANA ") }
      assertTrue(waiter.isActive)

      release.complete(Unit)
      assertEquals(listOf(plazaResult), owner.await())
      assertEquals(listOf(plazaResult), waiter.await())
      assertEquals(1, calls)
      assertEquals("Plaza de España, Zaragoza", attemptedQueries.single())

      assertEquals(listOf(plazaResult), useCase.execute("plaza espana"))
      assertEquals(1, calls)
    }

  @Test
  fun `cancelling a search waiter does not cancel the owner`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var calls = 0
      val useCase =
        GeoSearchUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> {
                calls++
                entered.complete(Unit)
                release.await()
                return listOf(plazaResult)
              }

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? = null
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      val owner = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("Plaza Espana") }
      entered.await()
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("Plaza Espana") }
      waiter.cancelAndJoin()
      assertTrue(owner.isActive)

      release.complete(Unit)
      assertEquals(listOf(plazaResult), owner.await())
      assertEquals(1, calls)
    }

  @Test
  fun `failed search cleans up in-flight entry so a later call retries`() =
    runTest {
      var shouldFail = true
      var calls = 0
      val useCase =
        GeoSearchUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> {
                calls++
                if (shouldFail) throw GeoError.Server(500, "boom")
                return listOf(plazaResult)
              }

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? = null
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      assertFailsWith<GeoError.Server> { useCase.execute("Plaza Espana") }
      val callsAfterFailure = calls
      shouldFail = false

      val result = useCase.execute("Plaza Espana")
      assertEquals(listOf(plazaResult), result)
      assertEquals(callsAfterFailure + 1, calls)

      // Successful result is cached for the last completed key.
      assertEquals(listOf(plazaResult), useCase.execute("  Plaza   Espana "))
      assertEquals(callsAfterFailure + 1, calls)
    }

  @Test
  fun `concurrent search failure reaches waiters and allows retry`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var shouldFail = true
      var calls = 0
      val useCase =
        GeoSearchUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> {
                calls++
                entered.complete(Unit)
                release.await()
                if (shouldFail) throw GeoError.Server(503, "temporary")
                return listOf(plazaResult)
              }

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? = null
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      supervisorScope {
        val owner = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("Plaza Espana") }
        entered.await()
        val waiter = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute("Plaza Espana") }
        release.complete(Unit)
        assertFailsWith<GeoError.Server> { owner.await() }
        assertFailsWith<GeoError.Server> { waiter.await() }
      }

      shouldFail = false
      val callsBeforeRetry = calls
      assertEquals(listOf(plazaResult), useCase.execute("Plaza Espana"))
      assertEquals(callsBeforeRetry + 1, calls)
    }

  @Test
  fun `reverse geocode failure is not cached and can be retried`() =
    runTest {
      var calls = 0
      var shouldFail = true
      val location = GeoPoint(41.6492, -0.8833)
      val useCase =
        ReverseGeocodeUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? {
                calls++
                if (shouldFail) throw GeoError.Server(500, "boom")
                return plazaResult
              }
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      assertNull(useCase.execute(location))
      shouldFail = false
      assertEquals(plazaResult, useCase.execute(location))
      assertEquals(2, calls)
    }

  @Test
  fun `reverse geocode null result is not cached`() =
    runTest {
      var calls = 0
      val location = GeoPoint(41.6492, -0.8833)
      val useCase =
        ReverseGeocodeUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? {
                calls++
                return if (calls == 1) null else plazaResult
              }
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      assertNull(useCase.execute(location))
      assertEquals(plazaResult, useCase.execute(location))
      assertEquals(2, calls)
    }

  @Test
  fun `reverse geocode reuses cached success within threshold and fetches after moving`() =
    runTest {
      var calls = 0
      val origin = GeoPoint(41.6492, -0.8833)
      val nearby = GeoPoint(41.6494, -0.8833)
      val far = GeoPoint(41.6592, -0.8833)
      val secondResult = plazaResult.copy(id = "far", name = "Far")
      val useCase =
        ReverseGeocodeUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? {
                calls++
                return if (calls == 1) plazaResult else secondResult
              }
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      assertEquals(plazaResult, useCase.execute(origin))
      assertEquals(plazaResult, useCase.execute(nearby))
      assertEquals(1, calls)

      assertEquals(secondResult, useCase.execute(far))
      assertEquals(2, calls)
    }

  @Test
  fun `concurrent reverse geocode requests at nearby locations share one fetch`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var calls = 0
      val origin = GeoPoint(41.6492, -0.8833)
      val nearby = GeoPoint(41.6494, -0.8833)
      val useCase =
        ReverseGeocodeUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? {
                calls++
                entered.complete(Unit)
                release.await()
                return plazaResult
              }
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      val owner = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute(origin) }
      entered.await()
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute(nearby) }
      release.complete(Unit)

      assertEquals(plazaResult, owner.await())
      assertEquals(plazaResult, waiter.await())
      assertEquals(1, calls)
    }

  @Test
  fun `cancelling a reverse geocode waiter leaves the owner running`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var calls = 0
      val location = GeoPoint(41.6492, -0.8833)
      val useCase =
        ReverseGeocodeUseCase(
          geoApi =
            object : GeoApi {
              override suspend fun search(query: String): List<GeoResult> = emptyList()

              override suspend fun reverseGeocode(location: GeoPoint): GeoResult? {
                calls++
                entered.complete(Unit)
                release.await()
                return plazaResult
              }
            },
          googlePlacesApi = NoOpGooglePlacesApi(),
          googleMapsApiKey = null,
        )

      val owner = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute(location) }
      entered.await()
      val waiter = async(start = CoroutineStart.UNDISPATCHED) { useCase.execute(location) }
      waiter.cancelAndJoin()
      assertTrue(owner.isActive)

      release.complete(Unit)
      assertEquals(plazaResult, owner.await())
      assertEquals(1, calls)
    }

  private class NoOpGooglePlacesApi : GooglePlacesApi {
    override suspend fun autocomplete(
      query: String,
      biasLocation: GeoPoint?,
      apiKey: String,
    ): List<PlacePrediction> = emptyList()

    override suspend fun placeDetails(
      placeId: String,
      apiKey: String,
    ): PlaceDetails? = null

    override suspend fun reverseGeocode(
      location: GeoPoint,
      apiKey: String,
    ): String? = null

    override suspend fun autocompleteWithStatus(
      query: String,
      biasLocation: GeoPoint?,
      apiKey: String,
    ) = AutocompleteResult(predictions = emptyList(), status = "OK")
  }
}
