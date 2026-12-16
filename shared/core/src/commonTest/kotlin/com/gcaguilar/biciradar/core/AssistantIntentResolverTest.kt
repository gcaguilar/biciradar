package com.gcaguilar.biciradar.core

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AssistantIntentResolverTest {
  private val now = 10_000_000_000L
  private val resolver = DefaultAssistantIntentResolver { now }
  private val location = GeoPoint(41.65, -0.88)

  private fun station(
    id: String = "s1",
    name: String = "Plaza España",
    bikes: Int = 5,
    slots: Int = 3,
    distance: Int = 300,
    updatedAt: Long? = null,
  ) = Station(
    id = id,
    name = name,
    address = "Centro",
    location = location,
    bikesAvailable = bikes,
    slotsFree = slots,
    distanceMeters = distance,
    updatedAtEpoch = updatedAt,
  )

  private suspend fun resolve(
    action: AssistantAction,
    state: StationsState,
    favorites: Set<String> = emptySet(),
    radius: Int = 500,
  ) = resolver.resolve(action, state, favorites, radius)

  @Test
  fun `status carries live availability without freshness flags`() =
    runTest {
      val state = StationsState(stations = listOf(station(updatedAt = now - 30_000)), userLocation = location)

      val resolution = resolve(AssistantAction.StationStatus("s1"), state)

      val availability = assertIs<AssistantAnswer.Status>(resolution.answer).availability
      assertEquals("Plaza España", availability.stationName)
      assertEquals(5, availability.bikesAvailable)
      assertEquals(3, availability.slotsFree)
      assertFalse(availability.isOffline)
      assertFalse(availability.isStale)
      assertEquals("s1", resolution.highlightedStationId)
    }

  @Test
  fun `old station data is flagged stale with its age in minutes`() =
    runTest {
      val state = StationsState(stations = listOf(station(updatedAt = now - 12 * 60_000L)), userLocation = location)

      val availability =
        assertIs<AssistantAnswer.Bikes>(resolve(AssistantAction.StationBikeCount("s1"), state).answer).availability

      assertTrue(availability.isStale)
      assertFalse(availability.isOffline)
      assertTrue(availability.ageKnown)
      assertEquals(12, availability.ageMinutes)
    }

  @Test
  fun `failed refresh flags data as offline instead of live`() =
    runTest {
      val state =
        StationsState(
          stations = listOf(station(updatedAt = now - 60_000L)),
          userLocation = location,
          dataSource = StationDataSource.Cache,
          lastRefreshFailureEpoch = now - 1_000L,
        )

      val availability =
        assertIs<AssistantAnswer.Slots>(resolve(AssistantAction.StationSlotCount("s1"), state).answer).availability

      assertTrue(availability.isOffline)
      assertFalse(availability.isStale)
    }

  @Test
  fun `nearest within radius is not marked outside`() =
    runTest {
      val state = StationsState(stations = listOf(station(distance = 300)), userLocation = location)

      val answer = assertIs<AssistantAnswer.Nearest>(resolve(AssistantAction.NearestStationWithBikes, state).answer)

      assertFalse(answer.outsideRadius)
      assertTrue(answer.requiresBikes)
      assertEquals(300, answer.availability.distanceMeters)
    }

  @Test
  fun `nearest outside radius reports radius and distance`() =
    runTest {
      val state = StationsState(stations = listOf(station(distance = 700)), userLocation = location)

      val answer = assertIs<AssistantAnswer.Nearest>(resolve(AssistantAction.NearestStation, state).answer)

      assertTrue(answer.outsideRadius)
      assertEquals(500, answer.radiusMeters)
      assertEquals(700, answer.availability.distanceMeters)
    }

  @Test
  fun `nearest with no matching station returns NoNearest with the criterion`() =
    runTest {
      val state = StationsState(stations = listOf(station(bikes = 0)), userLocation = location)

      val answer = assertIs<AssistantAnswer.NoNearest>(resolve(AssistantAction.NearestStationWithBikes, state).answer)

      assertTrue(answer.requiresBikes)
      assertFalse(answer.requiresSlots)
    }

  @Test
  fun `nearest without user location asks for location instead of guessing`() =
    runTest {
      val state = StationsState(stations = listOf(station()), userLocation = null)

      val resolution = resolve(AssistantAction.NearestStation, state)

      assertEquals(AssistantAnswer.NoLocation, resolution.answer)
      assertNull(resolution.highlightedStationId)
    }

  @Test
  fun `no stations at all is data unavailable`() =
    runTest {
      val state = StationsState(stations = emptyList(), userLocation = location)

      assertEquals(AssistantAnswer.DataUnavailable, resolve(AssistantAction.NearestStation, state).answer)
      assertEquals(AssistantAnswer.DataUnavailable, resolve(AssistantAction.StationStatus("s1"), state).answer)
    }

  @Test
  fun `unknown station among loaded ones is station not found`() =
    runTest {
      val state = StationsState(stations = listOf(station()), userLocation = location)

      assertEquals(AssistantAnswer.StationNotFound, resolve(AssistantAction.StationStatus("other"), state).answer)
    }

  @Test
  fun `favorites list at most three names nearest first`() =
    runTest {
      val stations = (1..5).map { station(id = "s$it", name = "Station $it", distance = it * 100) }
      val state = StationsState(stations = stations, userLocation = location)

      val answer =
        assertIs<AssistantAnswer.Favorites>(
          resolve(AssistantAction.FavoriteStations, state, favorites = stations.map { it.id }.toSet()).answer,
        )

      assertEquals(5, answer.totalCount)
      assertEquals(listOf("Station 1", "Station 2", "Station 3"), answer.names)
      assertEquals(AssistantAnswer.NoFavorites, resolve(AssistantAction.FavoriteStations, state).answer)
    }

  @Test
  fun `spoken distance rounds to tens and kilometer tenths`() {
    assertEquals(300, spokenMetersRoundedToTens(297))
    assertEquals(10, spokenMetersRoundedToTens(3))
    assertEquals(1000, spokenMetersRoundedToTens(996))
    assertEquals(12, spokenKilometerTenths(1200))
    assertEquals(13, spokenKilometerTenths(1260))
  }

  @Test
  fun `pinned alias that is not set never falls back to a station named like it`() {
    val stations = listOf(station(id = "s1", name = "Casa de Campo"))

    assertNull(findStationMatchingQueryOrPinnedAlias(stations, "casa", homeStationId = null, workStationId = null))
    assertNull(findStationMatchingQueryOrPinnedAlias(stations, "trabajo", homeStationId = "s1", workStationId = null))
    assertEquals(
      "s1",
      findStationMatchingQueryOrPinnedAlias(stations, "casa", homeStationId = "s1", workStationId = null)?.id,
    )
  }
}
