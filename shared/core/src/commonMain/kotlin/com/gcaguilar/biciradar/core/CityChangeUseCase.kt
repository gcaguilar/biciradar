package com.gcaguilar.biciradar.core

import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@SingleIn(AppScope::class)
@Inject
class ChangeCityUseCase(
  private val settingsRepository: SettingsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val stationsRepository: StationsRepository,
  private val savedPlaceAlertsRepository: SavedPlaceAlertsRepository? = null,
  private val cancelCityMonitoring: CityMonitoringReset? = null,
) {
  private val requests = Mutex()
  private val transition = Mutex()
  private val active = mutableMapOf<Job, City>()

  suspend fun execute(city: City) = select(city)

  internal suspend fun select(
    city: City,
    fromPeer: Boolean = false,
    snapshot: SurfaceSnapshotRepository? = null,
  ): Unit =
    coroutineScope {
      val request = coroutineContext.job
      requests.withLock {
        active.filterValues { it != city }.keys.forEach { it.cancel() }
        active[request] = city
      }
      try {
        transition.withLock {
          ensureActive()
          settingsRepository.bootstrap()
          val previous = settingsRepository.currentSelectedCity()
          settingsRepository.updateOnboardingChecklist(OnboardingChecklistSnapshot::confirmCity)
          if (previous.id != city.id) {
            // A replacement may cancel the refresh, but must not interrupt the reset.
            withContext(NonCancellable) {
              stationsRepository.resetForCityChange {
                cancelCityMonitoring?.execute()
                savedPlaceAlertsRepository?.removeRulesForCity(previous.id)
                favoritesRepository.clearForPeerCity()
                settingsRepository.setSelectedCity(city)
              }
              if (!fromPeer) favoritesRepository.publishCityReset()
            }
          } else if (snapshot != null) {
            return@withLock
          }
          ensureActive()
          snapshot?.bootstrap()
          stationsRepository.forceRefresh()
          snapshot?.refreshSnapshot()
        }
      } finally {
        withContext(NonCancellable) {
          requests.withLock { active.remove(request) }
        }
      }
    }
}
