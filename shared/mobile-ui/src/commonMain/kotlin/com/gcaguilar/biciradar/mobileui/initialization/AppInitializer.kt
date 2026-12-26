package com.gcaguilar.biciradar.mobileui.initialization

import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.core.SessionBootstrap
import com.gcaguilar.biciradar.core.SurfaceSnapshotRepository
import com.gcaguilar.biciradar.mobileui.usecases.StartupUseCase
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException

/**
 * Handles application bootstrap and startup data operations.
 *
 * [BootstrapSession] performs the one-time local repository restore (settings,
 * favorites, surface and routines). Peer/watch sync is deliberately kept out of
 * the splash path and started in the background by the caller.
 */
@Inject
internal class AppInitializer(
  private val startupUseCase: StartupUseCase,
  private val surfaceSnapshotRepository: SurfaceSnapshotRepository,
  private val sessionBootstrap: SessionBootstrap,
) {
  /**
   * Performs the complete bootstrap sequence.
   *
   * Settings failures propagate because settings are critical and must be
   * observable. The other repositories are restored in parallel inside
   * [sessionBootstrap] and tolerate non-critical failures.
   *
   * @param onSettingsBootstrapped Callback when settings are initialized
   * @param onFavoritesBootstrapped Callback when local favorites are initialized
   * @param updatePendingChangelog Callback to update pending changelog
   */
  suspend fun bootstrap(
    onSettingsBootstrapped: () -> Unit,
    onFavoritesBootstrapped: () -> Unit,
    updatePendingChangelog: () -> Unit,
  ) {
    sessionBootstrap.execute()
    onSettingsBootstrapped()
    updatePendingChangelog()
    onFavoritesBootstrapped()
  }

  /**
   * Loads stations if needed (for empty state retry).
   */
  suspend fun loadStationsIfNeeded() {
    startupUseCase.loadStationsIfNeeded()
  }

  /**
   * Syncs favorites from peer (non-critical; swallows errors).
   */
  suspend fun syncFavoritesFromPeer() {
    runCatching { startupUseCase.syncFavoritesFromPeer() }
      .onFailure { if (it is CancellationException) throw it }
  }

  /**
   * Refreshes the surface snapshot.
   */
  suspend fun refreshSurfaceSnapshot() {
    surfaceSnapshotRepository.refreshSnapshot()
  }

  /**
   * Forces a refresh of stations. Peer sync is attempted first but its failure
   * never blocks the station refresh.
   */
  suspend fun refreshStations() {
    runCatching { startupUseCase.syncFavoritesFromPeer() }
      .onFailure { if (it is CancellationException) throw it }
    startupUseCase.refreshStations()
  }

  /**
   * Checks if onboarding is completed.
   */
  fun isOnboardingCompleted(): Boolean = startupUseCase.isOnboardingCompleted()

  /**
   * Gets the current onboarding checklist.
   */
  fun currentOnboardingChecklist(): OnboardingChecklistSnapshot = startupUseCase.currentOnboardingChecklist()

  /**
   * Updates the onboarding checklist.
   */
  suspend fun updateOnboardingChecklist(transform: (OnboardingChecklistSnapshot) -> OnboardingChecklistSnapshot) {
    startupUseCase.updateOnboardingChecklist(transform)
  }
}
