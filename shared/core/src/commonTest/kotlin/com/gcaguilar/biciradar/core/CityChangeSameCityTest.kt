package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSavedPlaceAlertsRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceSnapshotRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CityChangeSameCityTest {
  @Test
  fun `Apple and peer changes both reset the previous city`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val favorites = CountingFavoritesRepository()
      val alerts = CountingAlertsRepository()
      val stations = FakeStationsRepository()
      val snapshot = FakeSurfaceSnapshotRepository()
      val change = ChangeCityUseCase(settings, favorites, stations, alerts)

      UpdateSelectedCity(change, snapshot).execute(City.MADRID)
      assertEquals(1, snapshot.refreshCount)
      change.select(City.BARCELONA, fromPeer = true)

      assertEquals(2, favorites.clearAllCount)
      assertEquals(listOf(City.ZARAGOZA.id, City.MADRID.id), alerts.removedCities)
      assertEquals(2, stations.forceRefreshCount)
    }

  @Test
  fun `re-selecting current city keeps favorites and rules but confirms onboarding and refreshes`() =
    runTest {
      val settings =
        FakeSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = false),
          selectedCityValue = City.ZARAGOZA,
        )
      val favorites = CountingFavoritesRepository()
      val alerts = CountingAlertsRepository()
      val stations = FakeStationsRepository()
      val useCase =
        ChangeCityUseCase(
          settingsRepository = settings,
          favoritesRepository = favorites,
          stationsRepository = stations,
          savedPlaceAlertsRepository = alerts,
        )

      useCase.execute(city = City.ZARAGOZA)

      assertEquals(City.ZARAGOZA, settings.selectedCity.value)
      assertEquals(0, favorites.clearAllCount)
      assertEquals(emptyList(), alerts.removedCities)
      assertTrue(settings.onboardingChecklist.value.cityConfirmed)
      assertEquals(1, stations.forceRefreshCount)
    }

  @Test
  fun `updating to current city confirms onboarding without refreshing`() =
    runTest {
      val settings =
        FakeSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = false),
          selectedCityValue = City.ZARAGOZA,
        )
      val stations = FakeStationsRepository()
      val snapshot = FakeSurfaceSnapshotRepository()
      val useCase =
        UpdateSelectedCity(
          ChangeCityUseCase(settings, CountingFavoritesRepository(), stations),
          snapshot,
        )

      useCase.execute(City.ZARAGOZA)

      assertEquals(City.ZARAGOZA, settings.selectedCity.value)
      assertTrue(settings.onboardingChecklist.value.cityConfirmed)
      assertEquals(0, stations.forceRefreshCount)
      assertEquals(0, stations.loadIfNeededCount)
      assertEquals(0, snapshot.bootstrapCount)
      assertEquals(0, snapshot.refreshCount)
    }

  @Test
  fun `changing city clears favorites and removes previous city rules`() =
    runTest {
      val settings = FakeSettingsRepository(selectedCityValue = City.ZARAGOZA)
      val favorites = CountingFavoritesRepository()
      val alerts = CountingAlertsRepository()
      val stations = FakeStationsRepository()
      val useCase =
        ChangeCityUseCase(
          settingsRepository = settings,
          favoritesRepository = favorites,
          stationsRepository = stations,
          savedPlaceAlertsRepository = alerts,
        )

      useCase.execute(city = City.BARCELONA)

      assertEquals(City.BARCELONA, settings.selectedCity.value)
      assertEquals(1, favorites.clearAllCount)
      assertEquals(listOf(City.ZARAGOZA.id), alerts.removedCities)
      assertEquals(1, stations.forceRefreshCount)
    }
}

private class CountingFavoritesRepository : FakeFavoritesRepository() {
  var clearAllCount = 0

  override suspend fun clearAll() {
    clearAllCount += 1
  }
}

private class CountingAlertsRepository : FakeSavedPlaceAlertsRepository() {
  val removedCities = mutableListOf<String>()

  override suspend fun removeRulesForCity(cityId: String) {
    removedCities += cityId
  }
}
