package com.gcaguilar.biciradar.core

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn

/**
 * Changes the selected city and triggers a full station refresh.
 *
 * If [city] is already selected, selected city, favorites, and station data are
 * left untouched, but onboarding still records that the city was confirmed.
 * Uses the same reset as the phone and updates the Apple surface snapshot.
 */
@SingleIn(AppScope::class)
@Inject
class UpdateSelectedCity(
  private val changeCityUseCase: ChangeCityUseCase,
  private val snapshot: SurfaceSnapshotRepository,
) {
  suspend fun execute(city: City) {
    changeCityUseCase.select(city, snapshot = snapshot)
  }
}
