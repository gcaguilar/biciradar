package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.UpdateAvailabilityState
import com.gcaguilar.biciradar.mobileui.TopUpdateBanner
import com.gcaguilar.biciradar.mobileui.initialization.AppInitializer
import com.gcaguilar.biciradar.mobileui.usecases.FeedbackUseCase
import com.gcaguilar.biciradar.mobileui.usecases.OnboardingLaunchSource
import com.gcaguilar.biciradar.mobileui.usecases.OnboardingPresentationInput
import com.gcaguilar.biciradar.mobileui.usecases.ResolveOnboardingPresentationUseCase
import com.gcaguilar.biciradar.mobileui.usecases.StartupUseCase
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

internal data class OnboardingPresentationState(
  val onboardingChecklist: OnboardingChecklistSnapshot,
  val isCitySelectionRequired: Boolean,
  val shouldShowGuidedOnboarding: Boolean,
  val launchSource: OnboardingLaunchSource,
)

@Inject
internal class OnboardingCoordinator(
  private val startupUseCase: StartupUseCase,
  private val resolveOnboardingPresentationUseCase: ResolveOnboardingPresentationUseCase,
) {
  suspend fun updateChecklist(transform: (OnboardingChecklistSnapshot) -> OnboardingChecklistSnapshot) {
    startupUseCase.updateOnboardingChecklist(transform)
  }

  suspend fun skipOnboarding() {
    startupUseCase.updateOnboardingChecklist {
      it
        .copy(
          featureHighlightsSeen = true,
          locationDecisionMade = true,
          notificationsDecisionMade = true,
          firstStationSaved = true,
          savedPlacesConfigured = true,
          surfacesDiscovered = true,
        ).markCompleted()
    }
  }

  /**
   * Location is the only permission asked during onboarding, so deciding it finishes the guided
   * flow. Notifications are requested in context (alerts, routines, trip watching); favorites,
   * Casa/Trabajo and surfaces stay reachable from the Profile setup card.
   */
  suspend fun completeLocationStep() {
    startupUseCase.updateOnboardingChecklist {
      val decided = it.copy(featureHighlightsSeen = true, locationDecisionMade = true, surfacesDiscovered = true)
      if (decided.isCompleted()) decided else decided.markCompleted()
    }
  }

  suspend fun maybeAutoComplete(
    settingsBootstrapped: Boolean,
    runtime: AppRootRuntimeState,
  ) {
    if (!settingsBootstrapped) return
    // Users who stopped on a removed step (highlights/surfaces/notifications) already made the
    // location decision: close the flow instead of leaving them on an empty screen.
    val checklist = runtime.latestOnboardingChecklist
    if (checklist.cityConfirmed &&
      !checklist.isCompleted() &&
      checklist.locationDecisionMade
    ) {
      startupUseCase.updateOnboardingChecklist { snapshot ->
        if (snapshot.isCompleted()) snapshot else snapshot.markCompleted()
      }
    }
    if (runtime.latestOnboardingChecklist.cityConfirmed &&
      !runtime.latestOnboardingChecklist.firstStationSaved &&
      runtime.latestFavoriteIds.isNotEmpty()
    ) {
      startupUseCase.updateOnboardingChecklist { snapshot ->
        if (snapshot.firstStationSaved) snapshot else snapshot.copy(firstStationSaved = true)
      }
    }
    if (!runtime.latestOnboardingChecklist.savedPlacesConfigured &&
      runtime.latestHomeStationId != null &&
      runtime.latestWorkStationId != null
    ) {
      startupUseCase.updateOnboardingChecklist { snapshot ->
        if (snapshot.savedPlacesConfigured) snapshot else snapshot.copy(savedPlacesConfigured = true)
      }
    }
  }

  fun resolvePresentation(
    checklist: OnboardingChecklistSnapshot,
    cityConfigured: Boolean,
    runtime: AppRootRuntimeState,
  ): OnboardingPresentationState {
    val resolved =
      resolveOnboardingPresentationUseCase.execute(
        OnboardingPresentationInput(
          checklist = checklist,
          cityConfigured = cityConfigured,
          launchSource = runtime.onboardingLaunchSource,
        ),
      )

    return OnboardingPresentationState(
      onboardingChecklist = resolved.onboardingChecklist,
      isCitySelectionRequired = resolved.isCitySelectionRequired,
      shouldShowGuidedOnboarding = resolved.shouldShowGuidedOnboarding,
      launchSource =
        if (runtime.onboardingLaunchSource == OnboardingLaunchSource.Settings && !resolved.shouldShowGuidedOnboarding) {
          OnboardingLaunchSource.Automatic
        } else {
          runtime.onboardingLaunchSource
        },
    )
  }
}

@Inject
internal class EngagementCoordinator(
  private val feedbackUseCase: FeedbackUseCase,
) {
  /** Serializes review attempts so concurrent startup signals cannot double-request. */
  private val reviewRequestMutex = Mutex()

  suspend fun maybeCheckForUpdates(
    runtimeState: MutableStateFlow<AppRootRuntimeState>,
    updateUiState: (TopUpdateBanner) -> Unit,
    clock: () -> Long,
  ) {
    if (runtimeState.value.updateCheckInFlight) return
    runtimeState.update { it.copy(updateCheckInFlight = true) }
    try {
      feedbackUseCase.markUpdateChecked(clock())
      when (val update = feedbackUseCase.checkForUpdate()) {
        is UpdateAvailabilityState.Available -> {
          updateUiState(
            TopUpdateBanner.Available(
              version = update.versionName,
              flexible = update.isFlexibleAllowed,
              storeUrl = update.storeUrl,
            ),
          )
        }

        is UpdateAvailabilityState.Downloaded -> {
          updateUiState(TopUpdateBanner.Downloaded(update.versionName))
        }

        else -> {
          Unit
        }
      }
    } finally {
      runtimeState.update { it.copy(updateCheckInFlight = false) }
    }
  }

  fun maybeShowFeedbackNudge(
    isOnboardingCompleted: Boolean,
    appVersion: String,
    clock: () -> Long,
  ): Boolean {
    if (!isOnboardingCompleted) return false
    return feedbackUseCase.shouldShowFeedbackNudge(appVersion, clock())
  }

  suspend fun maybeRequestInAppReview(
    isOnboardingCompleted: Boolean,
    dataFreshness: DataFreshness,
    appVersion: String,
    clock: () -> Long,
  ) {
    if (!isOnboardingCompleted) return
    if (!reviewRequestMutex.tryLock()) return
    try {
      val eligibility =
        feedbackUseCase.checkReviewEligibility(
          appVersion = appVersion,
          onboardingCompleted = isOnboardingCompleted,
          currentFreshness = dataFreshness,
          nowEpoch = clock(),
        )
      if (!eligibility.isEligible) return
      // Only consume the once-per-version slot when the platform call actually happened.
      if (feedbackUseCase.requestInAppReview()) {
        feedbackUseCase.markReviewPrompted(appVersion, clock())
      }
    } finally {
      reviewRequestMutex.unlock()
    }
  }

  /**
   * Inicia el polling de actualizaciones descargadas.
   *
   * Devuelve el [Job] para que el llamador (AppRootViewModel) lo gestione
   * en su propio ciclo de vida en lugar de almacenarlo en el estado.
   */
  fun startUpdatePolling(
    scope: CoroutineScope,
    updateUiState: (TopUpdateBanner) -> Unit,
  ): Job =
    scope.launch {
      while (true) {
        delay(3_000)
        val status = feedbackUseCase.checkForUpdate()
        if (status is UpdateAvailabilityState.Downloaded) {
          updateUiState(TopUpdateBanner.Downloaded(status.versionName))
          break
        }
      }
    }
}

@Inject
internal class RefreshOrchestrator(
  private val startupUseCase: StartupUseCase,
  private val appInitializer: AppInitializer,
) {
  private var emptyStateRetryCount = 0
  private val surfaceSnapshotJob = MutableStateFlow<Job?>(null)
  private val surfaceSnapshotPending = MutableStateFlow(false)

  fun maybeRefreshSurfaceSnapshot(
    scope: CoroutineScope,
    uiState: AppRootUiState,
  ) {
    if (!uiState.settingsBootstrapped || !uiState.favoritesBootstrapped) return
    surfaceSnapshotPending.value = true
    launchSurfaceSnapshotWorker(scope)
  }

  private fun launchSurfaceSnapshotWorker(scope: CoroutineScope) {
    val currentJob = surfaceSnapshotJob.value
    if (currentJob?.isActive == true) return
    val job =
      scope.launch(start = CoroutineStart.LAZY) {
        try {
          while (surfaceSnapshotPending.compareAndSet(expect = true, update = false)) {
            appInitializer.refreshSurfaceSnapshot()
          }
        } finally {
          val completedJob = coroutineContext[Job]
          if (completedJob != null && surfaceSnapshotJob.value === completedJob) {
            surfaceSnapshotJob.value = null
            if (!completedJob.isCancelled && surfaceSnapshotPending.value && scope.isActive) {
              launchSurfaceSnapshotWorker(scope)
            }
          }
        }
      }
    if (!surfaceSnapshotJob.compareAndSet(null, job)) {
      job.cancel()
      return
    }
    if (!job.start() && surfaceSnapshotJob.value === job) {
      surfaceSnapshotJob.value = null
      if (surfaceSnapshotPending.value && scope.isActive) {
        launchSurfaceSnapshotWorker(scope)
      }
    }
  }

  fun maybeRefreshStations(
    scope: CoroutineScope,
    uiState: AppRootUiState,
    runtimeState: MutableStateFlow<AppRootRuntimeState>,
    refreshJob: MutableStateFlow<Job?>,
    onInitialLoadFinished: () -> Unit,
    recomputeStartupLaunchReady: () -> Unit,
  ) {
    if (!uiState.settingsBootstrapped || !uiState.favoritesBootstrapped) return
    if (runtimeState.value.pendingRefreshSignals == 0) return
    launchSerializedRefresh(
      scope = scope,
      runtimeState = runtimeState,
      refreshJob = refreshJob,
      initialLoad = null,
      onInitialLoadFinished = onInitialLoadFinished,
      recomputeStartupLaunchReady = recomputeStartupLaunchReady,
    )
  }

  fun maybeLoadStationsOnStartup(
    scope: CoroutineScope,
    uiState: AppRootUiState,
    runtimeState: MutableStateFlow<AppRootRuntimeState>,
    refreshJob: MutableStateFlow<Job?>,
    onInitialLoadFinished: () -> Unit,
    recomputeStartupLaunchReady: () -> Unit,
  ) {
    if (!uiState.settingsBootstrapped || !uiState.favoritesBootstrapped) return
    launchSerializedRefresh(
      scope = scope,
      runtimeState = runtimeState,
      refreshJob = refreshJob,
      initialLoad = { appInitializer.loadStationsIfNeeded() },
      onInitialLoadFinished = onInitialLoadFinished,
      recomputeStartupLaunchReady = recomputeStartupLaunchReady,
    )
  }

  /**
   * Runs at most one station load/refresh worker at a time. Pending refresh signals are consumed
   * one pass at a time, so signals received while a pass is in flight coalesce into a single
   * follow-up pass instead of being dropped or overlapping the current request.
   */
  private fun launchSerializedRefresh(
    scope: CoroutineScope,
    runtimeState: MutableStateFlow<AppRootRuntimeState>,
    refreshJob: MutableStateFlow<Job?>,
    initialLoad: (suspend () -> Unit)?,
    onInitialLoadFinished: () -> Unit,
    recomputeStartupLaunchReady: () -> Unit,
  ) {
    if (refreshJob.value != null) return
    val job =
      scope.launch(start = CoroutineStart.LAZY) {
        try {
          if (initialLoad != null) {
            initialLoad()
            onInitialLoadFinished()
            recomputeStartupLaunchReady()
          }
          while (consumePendingRefreshSignals(runtimeState)) {
            appInitializer.refreshStations()
            onInitialLoadFinished()
            recomputeStartupLaunchReady()
          }
        } finally {
          val completedJob = coroutineContext[Job]
          if (completedJob != null && refreshJob.value === completedJob) {
            refreshJob.value = null
            if (!completedJob.isCancelled && runtimeState.value.pendingRefreshSignals > 0 && scope.isActive) {
              launchSerializedRefresh(
                scope = scope,
                runtimeState = runtimeState,
                refreshJob = refreshJob,
                initialLoad = null,
                onInitialLoadFinished = onInitialLoadFinished,
                recomputeStartupLaunchReady = recomputeStartupLaunchReady,
              )
            }
          }
        }
      }
    if (!refreshJob.compareAndSet(null, job)) {
      job.cancel()
      return
    }
    if (!job.start() && refreshJob.value === job) {
      refreshJob.value = null
    }
  }

  private fun consumePendingRefreshSignals(runtimeState: MutableStateFlow<AppRootRuntimeState>): Boolean {
    var hadPending = false
    runtimeState.update { state ->
      hadPending = state.pendingRefreshSignals > 0
      if (hadPending) state.copy(pendingRefreshSignals = 0) else state
    }
    return hadPending
  }

  fun maybeScheduleEmptyStateRetry(
    scope: CoroutineScope,
    emptyStateRetryJob: MutableStateFlow<Job?>,
    stationsState: StationsState,
  ) {
    if (stationsState.isLoading || stationsState.stations.isNotEmpty() || stationsState.errorMessage != null) {
      emptyStateRetryJob.value?.cancel()
      emptyStateRetryCount = 0
      return
    }
    if (emptyStateRetryCount >= MAX_EMPTY_STATE_RETRIES) return
    if (emptyStateRetryJob.value?.isActive == true) return

    emptyStateRetryJob.value =
      scope.launch {
        val delayMs = emptyStateRetryDelays[emptyStateRetryCount]
        delay(delayMs)
        emptyStateRetryCount++
        val latestState = startupUseCase.stationsState.value
        if (!latestState.isLoading && latestState.stations.isEmpty() && latestState.errorMessage == null) {
          appInitializer.loadStationsIfNeeded()
        }
      }
  }

  companion object {
    private const val MAX_EMPTY_STATE_RETRIES = 3
    private val emptyStateRetryDelays = longArrayOf(5_000L, 10_000L, 20_000L)
  }
}
