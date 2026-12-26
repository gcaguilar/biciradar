package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.AppUpdatePrompter
import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.core.ReviewPrompter
import com.gcaguilar.biciradar.core.SessionBootstrap
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceSnapshotBundle
import com.gcaguilar.biciradar.core.SurfaceSnapshotRepository
import com.gcaguilar.biciradar.core.UpdateAvailabilityState
import com.gcaguilar.biciradar.mobileui.initialization.AppInitializer
import com.gcaguilar.biciradar.mobileui.usecases.ChangelogUseCase
import com.gcaguilar.biciradar.mobileui.usecases.FeedbackUseCase
import com.gcaguilar.biciradar.mobileui.usecases.ResolveOnboardingPresentationUseCase
import com.gcaguilar.biciradar.mobileui.usecases.StartupUseCase
import com.gcaguilar.biciradar.testutils.FakeEngagementRepository
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppRootViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    AppRootSessionBootstrap.executeCount = 0
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `bootstrap exposes pending changelog for the latest cataloged version`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true, completedAtEpoch = 1L),
          lastSeenChangelogAppVersion = "0.19.0",
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )

      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )

      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )

      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )

      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      assertEquals(false, viewModel.uiState.value.startupLaunchReady)
      assertEquals(null, viewModel.uiState.value.cityConfigured)

      viewModel.onRefreshSignal()
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.settingsBootstrapped)
      // El arranque del teléfono debe restaurar la sesión; si no, monitoring
      // pide login en cada reinicio.
      assertEquals(1, AppRootSessionBootstrap.executeCount)
      assertTrue(viewModel.uiState.value.favoritesBootstrapped)
      assertTrue(viewModel.uiState.value.startupLaunchReady)
      assertEquals(true, viewModel.uiState.value.cityConfigured)
      assertNotNull(viewModel.uiState.value.changelogPresentation)
      assertEquals(
        "0.21.0",
        viewModel.uiState.value.changelogPresentation
          ?.highlightedVersion,
      )
    }

  @Test
  fun `bootstrap suppresses changelog while onboarding is still pending`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true),
          lastSeenChangelogAppVersion = "0.19.0",
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )

      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )

      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )

      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )

      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()

      assertEquals(null, viewModel.uiState.value.changelogPresentation)
      assertEquals(true, viewModel.uiState.value.cityConfigured)
      assertEquals("0.21.0", settingsRepository.lastSeenChangelogAppVersion.value)
    }

  @Test
  fun `auto completes onboarding milestones from favorites and saved places`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true),
        )
      val favoritesRepository =
        FakeAppRootFavoritesRepository().apply {
          favoriteIds.value = setOf("station-1")
          homeStationId.value = "station-1"
          workStationId.value = "station-2"
        }
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )

      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )

      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.19.1",
        )

      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )

      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.19.1",
        )

      advanceUntilIdle()

      assertTrue(settingsRepository.onboardingChecklist.value.firstStationSaved)
      assertTrue(settingsRepository.onboardingChecklist.value.savedPlacesConfigured)
      assertEquals(null, viewModel.uiState.value.changelogPresentation)
      assertEquals("0.19.1", settingsRepository.lastSeenChangelogAppVersion.value)
    }

  @Test
  fun `manual changelog dismissal persists last seen version`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true, completedAtEpoch = 1L),
          lastSeenChangelogAppVersion = "0.19.1",
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )

      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )

      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.19.1",
        )

      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )

      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.19.1",
        )

      advanceUntilIdle()
      viewModel.showChangelogHistory()
      advanceUntilIdle()

      assertNotNull(viewModel.uiState.value.changelogPresentation)

      viewModel.dismissChangelog()
      advanceUntilIdle()

      assertEquals("0.19.1", settingsRepository.lastSeenChangelogAppVersion.value)
      assertEquals(null, viewModel.uiState.value.changelogPresentation)
    }

  @Test
  fun `city configured in ui state reacts to checklist changes after bootstrap`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = false),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()
      assertEquals(true, viewModel.uiState.value.settingsBootstrapped)
      assertEquals(false, viewModel.uiState.value.cityConfigured)

      settingsRepository.setOnboardingChecklist(OnboardingChecklistSnapshot(cityConfirmed = true))
      advanceUntilIdle()
      assertEquals(true, viewModel.uiState.value.cityConfigured)

      settingsRepository.setOnboardingChecklist(OnboardingChecklistSnapshot(cityConfirmed = false))
      advanceUntilIdle()
      assertEquals(false, viewModel.uiState.value.cityConfigured)
    }

  @Test
  fun `refresh signal triggers station refresh and marks initial load finished`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()
      assertEquals(1, favoritesRepository.syncCount)
      assertEquals(1, stationsRepository.loadIfNeededCount)
      assertEquals(0, stationsRepository.forceRefreshCount)
      assertEquals(true, viewModel.uiState.value.initialLoadAttemptFinished)

      viewModel.onRefreshSignal()
      advanceUntilIdle()

      assertEquals(2, favoritesRepository.syncCount)
      assertEquals(1, stationsRepository.forceRefreshCount)
      assertEquals(true, viewModel.uiState.value.initialLoadAttemptFinished)
      assertEquals(true, viewModel.uiState.value.startupLaunchReady)
    }

  @Test
  fun `manual onboarding from settings stays visible`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist =
            OnboardingChecklistSnapshot(
              cityConfirmed = true,
              featureHighlightsSeen = true,
              locationDecisionMade = false,
              completedAtEpoch = null,
            ),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()
      assertEquals(true, viewModel.uiState.value.shouldShowGuidedOnboarding)

      viewModel.onOnboardingOpenedFromSettings()
      advanceUntilIdle()
      assertEquals(true, viewModel.uiState.value.shouldShowGuidedOnboarding)
    }

  @Test
  fun `skip onboarding marks every milestone as completed`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.shouldShowGuidedOnboarding)

      viewModel.onSkipOnboarding()
      advanceUntilIdle()

      assertTrue(settingsRepository.onboardingChecklist.value.isCompleted())
      assertTrue(settingsRepository.onboardingChecklist.value.firstStationSaved)
      assertTrue(settingsRepository.onboardingChecklist.value.savedPlacesConfigured)
      assertTrue(settingsRepository.onboardingChecklist.value.surfacesDiscovered)
      assertEquals(false, viewModel.uiState.value.shouldShowGuidedOnboarding)
    }

  @Test
  fun `onboarding location permission result records denial and marks decision`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist =
            OnboardingChecklistSnapshot(
              cityConfirmed = true,
              featureHighlightsSeen = true,
            ),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = FakeAppRootStationsRepository()
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()
      viewModel.onOnboardingLocationPermissionResult(granted = false)
      advanceUntilIdle()

      assertEquals(true, viewModel.uiState.value.locationPermissionDenied)
      assertEquals(true, settingsRepository.onboardingChecklist.value.locationDecisionMade)

      viewModel.onOnboardingLocationPermissionResult(granted = true)
      advanceUntilIdle()

      assertEquals(false, viewModel.uiState.value.locationPermissionDenied)
    }

  @Test
  fun `startup becomes ready while stations are still loading`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true, completedAtEpoch = 1L),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository =
        FakeAppRootStationsRepository().apply {
          state.value = StationsState(stations = emptyList(), isLoading = true)
        }
      val engagementRepository = FakeEngagementRepository()

      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.initialLoadAttemptFinished)
      assertEquals(true, viewModel.uiState.value.startupLaunchReady)
      assertEquals(true, viewModel.uiState.value.settingsBootstrapped)
      assertEquals(true, viewModel.uiState.value.favoritesBootstrapped)
    }

  @Test
  fun `refresh signals during an in-flight refresh coalesce into one follow-up refresh`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = GatedAppRootStationsRepository(gateFirstRefresh = true)
      val engagementRepository = FakeEngagementRepository()
      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      advanceUntilIdle()
      assertEquals(0, stationsRepository.forceRefreshCount)

      viewModel.onRefreshSignal()
      runCurrent()
      assertTrue(stationsRepository.firstRefreshStarted.isCompleted)
      assertEquals(1, stationsRepository.forceRefreshCount)

      viewModel.onRefreshSignal()
      viewModel.onRefreshSignal()
      assertEquals(1, stationsRepository.forceRefreshCount)

      stationsRepository.releaseFirstRefresh.complete(Unit)
      advanceUntilIdle()

      assertEquals(2, stationsRepository.forceRefreshCount)
      assertTrue(viewModel.uiState.value.initialLoadAttemptFinished)
    }

  @Test
  fun `pending refresh during startup load triggers one follow-up refresh`() =
    runTest(dispatcher) {
      val settingsRepository =
        FakeAppRootSettingsRepository(
          onboardingChecklist = OnboardingChecklistSnapshot(cityConfirmed = true),
        )
      val favoritesRepository = FakeAppRootFavoritesRepository()
      val stationsRepository = GatedAppRootStationsRepository(gateLoadIfNeeded = true)
      val engagementRepository = FakeEngagementRepository()
      val startupUseCase =
        StartupUseCase(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          favoritesPeerSync = favoritesRepository,
          stationsRepository = stationsRepository,
        )
      val feedbackUseCase =
        FeedbackUseCase(
          appUpdatePrompter = AppRootFakeAppUpdatePrompter(),
          reviewPrompter = AppRootFakeReviewPrompter(),
          engagementRepository = engagementRepository,
        )
      val changelogUseCase =
        ChangelogUseCase(
          settingsRepository = settingsRepository,
          appVersion = "0.21.0",
        )
      val appInitializer =
        AppInitializer(
          startupUseCase = startupUseCase,
          surfaceSnapshotRepository = AppRootFakeSurfaceSnapshotRepository(),
          sessionBootstrap = AppRootSessionBootstrap,
        )
      val viewModel =
        AppRootViewModel(
          startupUseCase = startupUseCase,
          feedbackUseCase = feedbackUseCase,
          changelogUseCase = changelogUseCase,
          appInitializer = appInitializer,
          onboardingCoordinator =
            OnboardingCoordinator(
              startupUseCase = startupUseCase,
              resolveOnboardingPresentationUseCase = ResolveOnboardingPresentationUseCase(),
            ),
          engagementCoordinator = EngagementCoordinator(feedbackUseCase),
          refreshOrchestrator = RefreshOrchestrator(startupUseCase, appInitializer),
          appVersion = "0.21.0",
        )

      runCurrent()
      assertTrue(stationsRepository.loadIfNeededStarted.isCompleted)
      assertEquals(0, stationsRepository.forceRefreshCount)

      viewModel.onRefreshSignal()
      assertEquals(0, stationsRepository.forceRefreshCount)

      stationsRepository.releaseLoadIfNeeded.complete(Unit)
      advanceUntilIdle()

      assertEquals(1, stationsRepository.loadIfNeededCount)
      assertEquals(1, stationsRepository.forceRefreshCount)
      assertTrue(viewModel.uiState.value.initialLoadAttemptFinished)
      assertTrue(viewModel.uiState.value.startupLaunchReady)
    }
}

private typealias FakeAppRootSettingsRepository = FakeSettingsRepository
private typealias FakeAppRootFavoritesRepository = FakeFavoritesRepository
private typealias FakeAppRootStationsRepository = FakeStationsRepository

private class AppRootFakeSurfaceSnapshotRepository : SurfaceSnapshotRepository {
  override val bundle: MutableStateFlow<SurfaceSnapshotBundle?> = MutableStateFlow(null)
  var bootstrapCount = 0
  var refreshCount = 0

  override suspend fun bootstrap() {
    bootstrapCount++
  }

  override suspend fun refreshSnapshot() {
    refreshCount++
  }

  override suspend fun saveMonitoringSessions(sessions: List<SurfaceMonitoringSession>) = Unit

  override fun currentBundle(): SurfaceSnapshotBundle? = bundle.value
}

private class AppRootFakeAppUpdatePrompter(
  private val availability: UpdateAvailabilityState = UpdateAvailabilityState.Unknown,
) : AppUpdatePrompter {
  override suspend fun checkForUpdate(): UpdateAvailabilityState = availability

  override suspend fun startFlexibleUpdate(): Boolean = false

  override suspend fun completeFlexibleUpdateIfReady(): Boolean = false

  override fun openStoreListing() = Unit
}

private class AppRootFakeReviewPrompter : ReviewPrompter {
  var requestCount = 0

  override suspend fun requestInAppReview(): Boolean {
    requestCount++
    return true
  }

  override fun openStoreWriteReview() = Unit
}

/** Registra el bootstrap de sesión: restaura credenciales y arranca la sincronización. */
private object AppRootSessionBootstrap : SessionBootstrap {
  var executeCount = 0

  override suspend fun execute() {
    executeCount++
  }
}

private class GatedAppRootStationsRepository(
  private val gateFirstRefresh: Boolean = false,
  private val gateLoadIfNeeded: Boolean = false,
) : FakeStationsRepository() {
  val firstRefreshStarted = CompletableDeferred<Unit>()
  val releaseFirstRefresh = CompletableDeferred<Unit>()
  val loadIfNeededStarted = CompletableDeferred<Unit>()
  val releaseLoadIfNeeded = CompletableDeferred<Unit>()

  override suspend fun forceRefresh() {
    forceRefreshCount++
    if (gateFirstRefresh && forceRefreshCount == 1) {
      firstRefreshStarted.complete(Unit)
      releaseFirstRefresh.await()
    }
  }

  override suspend fun loadIfNeeded() {
    loadIfNeededCount++
    if (gateLoadIfNeeded) {
      loadIfNeededStarted.complete(Unit)
      releaseLoadIfNeeded.await()
    }
  }
}
