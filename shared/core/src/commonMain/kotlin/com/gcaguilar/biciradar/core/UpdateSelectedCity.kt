package com.gcaguilar.biciradar.core

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * Changes the selected city and triggers a full station refresh.
 *
 * If [city] is already selected, selected city, favorites, and station data are
 * left untouched, but onboarding still records that the city was confirmed.
 * Does NOT clear favorites — use [ChangeCityUseCase] for the onboarding
 * flow that also clears user data.
 */
@SingleIn(AppScope::class)
@Inject
class UpdateSelectedCity(
  private val settingsRepository: SettingsRepository,
  private val refreshStationDataIfNeeded: RefreshStationDataIfNeeded,
) {
  suspend fun execute(city: City) {
    val sameCity = settingsRepository.currentSelectedCity().id == city.id
    settingsRepository.updateOnboardingChecklist { snapshot ->
      if (snapshot.cityConfirmed) snapshot else snapshot.copy(cityConfirmed = true)
    }
    if (sameCity) return
    settingsRepository.setSelectedCity(city)
    refreshStationDataIfNeeded.execute(forceRefresh = true)
  }
}
