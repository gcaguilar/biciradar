package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestion
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestionRepositoryImpl
import com.gcaguilar.biciradar.core.suggestions.InMemoryStationUsageStore
import com.gcaguilar.biciradar.core.suggestions.SuggestedRole
import com.gcaguilar.biciradar.core.suggestions.UsageClock
import com.gcaguilar.biciradar.core.suggestions.UsageMoment
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeWorkSuggestionRepositoryTest {
  private class FakeClock(
    var moment: UsageMoment,
  ) : UsageClock {
    override fun now(): UsageMoment = moment
  }

  private val favorites = FakeFavoritesRepo()
  private val settings = FakeFavoriteSettingsRepository()
  private val store = InMemoryStationUsageStore()
  private val clock = FakeClock(UsageMoment(dayKey = 20_000, hour = 21, isWeekend = false))

  private fun station(
    id: String,
    bikes: Int = 4,
    slots: Int = 6,
  ) = Station(
    id = id,
    name = "Station $id",
    address = "",
    location = GeoPoint(41.64, -0.89),
    bikesAvailable = bikes,
    slotsFree = slots,
    distanceMeters = 0,
  )

  private fun repository(vararg stations: Station) =
    HomeWorkSuggestionRepositoryImpl(
      store = store,
      clock = clock,
      stationsRepository = FakeFavoriteStationsRepository(stations.toList()),
      favoritesRepository = favorites,
      settingsRepository = settings,
    )

  private suspend fun openOnDays(
    repository: HomeWorkSuggestionRepositoryImpl,
    stationId: String,
    days: IntRange,
    hour: Int,
  ) {
    days.forEach { offset ->
      clock.moment = UsageMoment(dayKey = 20_000L + offset, hour = hour, isWeekend = false)
      repository.recordStationOpened(stationId)
    }
    clock.moment = UsageMoment(dayKey = 20_000L + days.last, hour = hour, isWeekend = false)
  }

  @Test
  fun `evening opens on three days suggest Casa and dismissal is persisted`() =
    runTest {
      val repository = repository(station("a"))
      openOnDays(repository, "a", 0..2, hour = 21)

      val suggestion = repository.observeSuggestion().first()
      assertEquals(HomeWorkSuggestion("a", SuggestedRole.Home), suggestion)

      repository.dismiss(suggestion!!)
      assertNull(repository.observeSuggestion().first())
      // A second repository over the same store still honours the dismissal.
      assertNull(repository(station("a")).observeSuggestion().first())
    }

  @Test
  fun `no suggestion when Casa is already set or the station is out of service`() =
    runTest {
      val repository = repository(station("a"))
      openOnDays(repository, "a", 0..2, hour = 22)
      favorites.homeStationId.value = "b"
      assertNull(repository.observeSuggestion().first())

      favorites.homeStationId.value = null
      val outOfService = repository(station("a", bikes = 0, slots = 0))
      assertNull(outOfService.observeSuggestion().first())
    }

  @Test
  fun `views older than the expiry window are ignored`() =
    runTest {
      val repository = repository(station("a"))
      openOnDays(repository, "a", 0..2, hour = 21)
      clock.moment = UsageMoment(dayKey = 20_000L + 2 + 31, hour = 21, isWeekend = false)
      assertNull(repository.observeSuggestion().first())
    }

  @Test
  fun `clear removes learned usage and dismissals`() =
    runTest {
      val repository = repository(station("a"))
      openOnDays(repository, "a", 0..2, hour = 21)
      repository.dismiss(HomeWorkSuggestion("a", SuggestedRole.Home))
      repository.clear()
      assertEquals(emptyList(), store.views())
      assertEquals(emptySet(), store.dismissals(settings.selectedCity.value.id))
    }
}
