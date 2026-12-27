package com.gcaguilar.biciradar.mobileui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import com.gcaguilar.biciradar.core.EmbeddedMapProvider
import com.gcaguilar.biciradar.core.PlatformBindings
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.SharedGraph
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.TripRepository
import com.gcaguilar.biciradar.core.isGoogleMapsReady
import com.gcaguilar.biciradar.mobile_ui.generated.resources.*
import com.gcaguilar.biciradar.mobileui.components.BiziNavigationShell
import com.gcaguilar.biciradar.mobileui.components.OverlayManager
import com.gcaguilar.biciradar.mobileui.di.MobileGraph
import com.gcaguilar.biciradar.mobileui.experience.GuidedOnboardingCallbacks
import com.gcaguilar.biciradar.mobileui.experience.GuidedOnboardingFlow
import com.gcaguilar.biciradar.mobileui.layout.BiziWindowInfo
import com.gcaguilar.biciradar.mobileui.layout.LocalBiziWindowInfo
import com.gcaguilar.biciradar.mobileui.navigation.AssistantLaunchRequest
import com.gcaguilar.biciradar.mobileui.navigation.MobileLaunchRequest
import com.gcaguilar.biciradar.mobileui.navigation.MobileTabNavigator
import com.gcaguilar.biciradar.mobileui.navigation.NavigationHost
import com.gcaguilar.biciradar.mobileui.navigation.NavigationHostConfig
import com.gcaguilar.biciradar.mobileui.navigation.Screen
import com.gcaguilar.biciradar.mobileui.navigation.navigateToPrimaryDestination
import com.gcaguilar.biciradar.mobileui.screens.CitySelectionScreen
import com.gcaguilar.biciradar.mobileui.state.AppState
import com.gcaguilar.biciradar.mobileui.state.rememberAppState
import com.gcaguilar.biciradar.mobileui.theme.ThemeProvider
import com.gcaguilar.biciradar.mobileui.theme.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.viewmodel.AppRootUiState
import com.gcaguilar.biciradar.mobileui.viewmodel.AppRootViewModel
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.metroViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Creates and remembers the navigation configuration.
 */
@Composable
private fun rememberNavigationConfig(
  navController: NavHostController,
  mobilePlatform: MobileUiPlatform,
  canSelectGoogleMapsInIos: Boolean,
  isMapReady: Boolean,
  appState: AppState,
  platformBindings: PlatformBindings,
  onOpenOnboarding: () -> Unit,
  onShowChangelogManual: () -> Unit,
  showNearbyFeedbackNudge: Boolean,
  onNearbyFeedbackOpened: () -> Unit,
  onNearbyFeedbackDismiss: () -> Unit,
  onOpenNearbyFeedbackForm: () -> Unit,
  onboardingLocationPermissionDenied: Boolean,
  onNavigateNative: ((Screen) -> Unit)?,
  onActivateNative: ((Screen) -> Unit)?,
): NavigationHostConfig {
  val onOpenAssistant =
    remember(navController) {
      { navController.navigate(Screen.Shortcuts) { launchSingleTop = true } }
    }
  val onInitialActionConsumed = remember(appState) { { appState.pendingAssistantAction = null } }
  val onInitialMapSearchQueryConsumed = remember(appState) { { appState.pendingMapSearchQuery = null } }

  return NavigationHostConfig(
    navController = navController,
    mobilePlatform = mobilePlatform,
    canSelectGoogleMapsInIos = canSelectGoogleMapsInIos,
    isMapReady = isMapReady,
    onOpenAssistant = onOpenAssistant,
    platformBindings = platformBindings,
    initialAssistantAction = appState.pendingAssistantAction,
    onInitialActionConsumed = onInitialActionConsumed,
    initialMapSearchQuery = appState.pendingMapSearchQuery,
    onInitialMapSearchQueryConsumed = onInitialMapSearchQueryConsumed,
    onOpenOnboarding = onOpenOnboarding,
    onShowChangelogManual = onShowChangelogManual,
    showNearbyFeedbackNudge = showNearbyFeedbackNudge,
    onNearbyFeedbackOpened = onNearbyFeedbackOpened,
    onNearbyFeedbackDismiss = onNearbyFeedbackDismiss,
    onOpenNearbyFeedbackForm = onOpenNearbyFeedbackForm,
    onboardingLocationPermissionDenied = onboardingLocationPermissionDenied,
    paddingValues = PaddingValues(),
    onNavigateNative = onNavigateNative,
    onActivateNative = onActivateNative,
  )
}

/**
 * App principal de BiciRadar.
 *
 * @param platformBindings Bindings de plataforma
 * @param graph Grafo de dependencias (si es null, se crea uno nuevo - no recomendado para producción)
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BiziMobileApp(
  platformBindings: PlatformBindings,
  graph: SharedGraph? = null,
  modifier: Modifier = Modifier,
  refreshKey: Any? = Unit,
  launchRequest: MobileLaunchRequest? = null,
  assistantLaunchRequest: AssistantLaunchRequest? = null,
  onTripRepositoryReady: ((TripRepository) -> Unit)? = null,
  onSurfaceMonitoringRepositoryReady: (() -> Unit)? = null,
  onSurfaceSnapshotRepositoryReady: (() -> Unit)? = null,
  onStartupReadyChanged: (Boolean) -> Unit = {},
  useInAppStartupSplash: Boolean = true,
  /**
   * When set, a native host (SwiftUI TabView/NavigationStack on iOS 26+, rendering
   * Liquid Glass automatically) owns the tab bar and back stack. Compose forwards every
   * push/tab-switch here instead of drawing its own chrome. Defaults to null so Android
   * and any iOS build without the native shell behave exactly as they do today.
   */
  onNavigateNative: ((Screen) -> Unit)? = null,
  onActivateNative: ((Screen) -> Unit)? = null,
  /**
   * Called once with the handle a native host uses to switch top-level tabs on this
   * app's single NavController (see [MobileTabNavigator]). Only the iOS Liquid Glass
   * shell passes this; Android leaves it null and keeps using [BiziBottomBar].
   */
  onTabNavigatorReady: ((MobileTabNavigator?) -> Unit)? = null,
  /**
   * Reports whether the native tab bar should be visible. `false` while bootstrap, city
   * selection, guided onboarding, or the in-app splash are showing, and also whenever the
   * window is Medium/Expanded (iPad, iPhone Duo unfolded, landscape tablets) because from
   * that width on Compose draws its own `MobileNavigationRail` and the native bar would
   * duplicate it. The iOS `UITabBar` overlay uses this to show/hide itself; Android leaves
   * it null and draws its own bottom bar inside the shell.
   */
  onNativeChromeVisibilityChanged: ((Boolean) -> Unit)? = null,
) {
  val mobilePlatform = remember { currentMobileUiPlatform() }
  val resolvedGraph: MobileGraph =
    remember(platformBindings, graph) {
      // ATENCIÓN: si `graph` no es una `MobileGraph` (típicamente porque el caller pasó
      // `null`), se crea un grafo NUEVO. Eso duplica todos los `@SingleIn(AppScope::class)`
      // — dos FavoritesRepository, dos StationsRepository, dos listeners reactivos sobre la
      // BD — y reintroduce el bug de iOS documentado en `BiziSharedGraph` (Swift). En
      // producción SIEMPRE debemos pasar un `graph` explícito propagado desde el singleton
      // de la app (Android: `BiziAppGraph.graph`; iOS: `BiziSharedGraph.graph`). Sólo el
      // entry point de Desktop y algunos tests entran aquí de forma legítima.
      (graph as? MobileGraph) ?: run {
        platformBindings.logger.warn(
          "BiziMobileApp",
          "BiziMobileApp invocado con graph=null. Se está creando un nuevo MobileGraph, " +
            "lo que duplica cada @SingleIn(AppScope::class). Si esto ocurre fuera de " +
            "Desktop/tests, es un bug de DI (ver historial del multi-graph en iOS).",
        )
        MobileGraph.Companion.create(platformBindings).also { createdGraph ->
          // Hosts that pass an existing graph already called onGraphCreated after creating
          // it (BiziAppGraph, BiziAppleGraph, WearAppGraph). Desktop/tests create the graph
          // here, so wire its platform hooks exactly once.
          platformBindings.onGraphCreated(createdGraph)
        }
      }
    }
  if (useInAppStartupSplash) {
    var localStartupPrepared by remember(resolvedGraph) { mutableStateOf(false) }
    if (!localStartupPrepared) {
      ThemeProvider(mobilePlatform, ThemePreference.System) {
        Surface(
          modifier = modifier.fillMaxSize().biziTestTagsAsResourceId(),
          color = pageBackgroundColor(mobilePlatform),
        ) {
          StartupSplashScreen(mobilePlatform = mobilePlatform)
        }
      }
      LaunchedEffect(resolvedGraph) {
        // Open/migrate the database and import legacy files off the UI thread so the
        // splash frame is never held behind old persisted data.
        withContext(Dispatchers.Default) {
          try {
            resolvedGraph.bootstrapSession.bootstrapLocalData()
          } catch (cancellation: CancellationException) {
            throw cancellation
          } catch (_: Throwable) {
            // The in-app bootstrap will retry and surface any persistent failure.
          }
        }
        localStartupPrepared = true
      }
      return
    }
  }
  val themePreference by resolvedGraph.observeSettings.themePreference.collectAsState()
  val scope = rememberCoroutineScope()

  LaunchedEffect(resolvedGraph) {
    // TODO: migrar a tripGraphFactory.createTripGraph() cuando el wrapper iOS
    //       gestione el ciclo de vida del TripGraph de forma aislada.
    @Suppress("DEPRECATION")
    onTripRepositoryReady?.invoke(resolvedGraph.tripRepository)
    onSurfaceMonitoringRepositoryReady?.invoke()
    onSurfaceSnapshotRepositoryReady?.invoke()
  }

  CompositionLocalProvider(LocalMetroViewModelFactory provides resolvedGraph.metroViewModelFactory) {
    val appRootViewModel = metroViewModel<AppRootViewModel>(key = "app-root")
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
      appRootViewModel.onAppResumed(mobilePlatform)
    }
    val appRootUiState by appRootViewModel.uiState.collectAsState()
    val onboardingChecklist = appRootUiState.onboardingChecklist
    val isCityConfigured = !(appRootUiState.isCitySelectionRequired)
    val shouldShowGuidedOnboarding = appRootUiState.shouldShowGuidedOnboarding

    val initialRefreshKey = remember { refreshKey }
    LaunchedEffect(refreshKey) {
      if (refreshKey != initialRefreshKey) {
        appRootViewModel.onRefreshSignal()
      }
    }

    LaunchedEffect(appRootUiState.startupLaunchReady) {
      onStartupReadyChanged(appRootUiState.startupLaunchReady)
    }

    val showStartupSplash = useInAppStartupSplash && !appRootUiState.startupLaunchReady

    // The navigation shell (and therefore any native tab chrome) is only on screen once
    // settings are bootstrapped, the city is chosen, guided onboarding is done, and the
    // in-app splash has finished. Everything before that is a full-screen gate that must
    // not be covered by the native tab bar.
    val nativeChromeVisible =
      appRootUiState.settingsBootstrapped &&
        isCityConfigured &&
        !shouldShowGuidedOnboarding &&
        !showStartupSplash

    ThemeProvider(mobilePlatform, themePreference) {
      val windowInfo = LocalBiziWindowInfo.current
      // A native iOS `UITabBar` is a bottom bar and nothing else: on Medium/Expanded windows
      // (iPad, iPhone Duo unfolded, landscape tablets) it would keep the app stuck in a
      // phone-shaped layout while the Compose rail — which is what every screen was sized
      // for — never appears. So the native bar is only part of the shell while the window is
      // Compact; from Medium on, Compose draws its own `MobileNavigationRail` and we report
      // the native bar as hidden (SwiftUI removes it from the hierarchy, freeing the space).
      // This callback is the single source of truth for both sides: SwiftUI never measures
      // the window itself, so both chrome layers can never disagree about the breakpoint.
      val nativeTabBarVisible = onActivateNative != null && nativeChromeVisible && !windowInfo.isWide
      LaunchedEffect(onNativeChromeVisibilityChanged, nativeTabBarVisible) {
        onNativeChromeVisibilityChanged?.invoke(nativeTabBarVisible)
      }
      Surface(
        modifier = modifier.fillMaxSize().biziTestTagsAsResourceId(),
        color = pageBackgroundColor(mobilePlatform),
      ) {
        when {
          !appRootUiState.settingsBootstrapped -> {
            if (useInAppStartupSplash) {
              StartupSplashScreen(mobilePlatform = mobilePlatform)
            } else {
              // Loading state while settings are being initialized
              Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
              ) {
                LoadingIndicator()
              }
            }
          }

          !isCityConfigured -> {
            CitySelectionScreen(
              onCitySelected = { city ->
                scope.launch {
                  resolvedGraph.changeCityUseCase.execute(city = city)
                }
              },
            )
          }

          shouldShowGuidedOnboarding -> {
            val onboardingCallbacks =
              remember(
                scope,
                platformBindings,
                appRootViewModel,
              ) {
                GuidedOnboardingCallbacks(
                  onRequestLocationPermission = {
                    scope.launch {
                      val granted = platformBindings.permissionPrompter.requestLocationPermission()
                      appRootViewModel.onOnboardingLocationPermissionResult(granted)
                      if (granted) appRootViewModel.onRefreshSignal()
                    }
                  },
                  onDismissLocationStep = {
                    appRootViewModel.onOnboardingLocationDecisionMade()
                  },
                  onSkipAll = {
                    appRootViewModel.onSkipOnboarding()
                  },
                )
              }
            GuidedOnboardingFlow(
              checklist = onboardingChecklist,
              callbacks = onboardingCallbacks,
            )
          }

          else -> {
            BiziAppShell(
              mobilePlatform = mobilePlatform,
              platformBindings = platformBindings,
              resolvedGraph = resolvedGraph,
              windowInfo = windowInfo,
              nativeTabBarVisible = nativeTabBarVisible,
              appRootViewModel = appRootViewModel,
              appRootUiState = appRootUiState,
              showStartupSplash = showStartupSplash,
              launchRequest = launchRequest,
              assistantLaunchRequest = assistantLaunchRequest,
              onNavigateNative = onNavigateNative,
              onActivateNative = onActivateNative,
              onTabNavigatorReady = onTabNavigatorReady,
            )
          }
        }
      }
    }
  } // end CompositionLocalProvider
}

/**
 * Heavy navigation shell: nav controller, launch coordinator and state collection are
 * only created once settings, city and onboarding are ready. The startup loading/city/
 * onboarding gates above never instantiate them.
 */
@Composable
private fun BiziAppShell(
  mobilePlatform: MobileUiPlatform,
  platformBindings: PlatformBindings,
  resolvedGraph: MobileGraph,
  windowInfo: BiziWindowInfo,
  nativeTabBarVisible: Boolean,
  appRootViewModel: AppRootViewModel,
  appRootUiState: AppRootUiState,
  showStartupSplash: Boolean,
  launchRequest: MobileLaunchRequest?,
  assistantLaunchRequest: AssistantLaunchRequest?,
  onNavigateNative: ((Screen) -> Unit)?,
  onActivateNative: ((Screen) -> Unit)?,
  onTabNavigatorReady: ((MobileTabNavigator?) -> Unit)?,
) {
  val mapSupportStatus = remember(platformBindings) { platformBindings.mapSupport.currentStatus() }
  val launchCoordinator =
    remember(resolvedGraph, platformBindings) {
      LaunchCoordinator(
        changeCityUseCase = resolvedGraph.changeCityUseCase,
        observeFavorites = resolvedGraph.observeFavorites,
        localNotifier = platformBindings.localNotifier,
        routeLauncher = resolvedGraph.routeLauncher,
        findStationById = resolvedGraph.findStationById,
        refreshStationDataIfNeeded = resolvedGraph.refreshStationDataIfNeeded,
        startStationMonitoring = resolvedGraph.startStationMonitoring,
      )
    }
  val appState = rememberAppState()
  val navController = rememberNavController()
  val stationsState by resolvedGraph.observeStationsState.state.collectAsState()
  val searchRadiusMeters by resolvedGraph.observeSettings.searchRadiusMeters.collectAsState()
  val preferredMapApp by resolvedGraph.observeSettings.preferredMapApp.collectAsState()
  val canSelectGoogleMapsInIos =
    remember(mobilePlatform, mapSupportStatus) {
      mobilePlatform != MobileUiPlatform.IOS || mapSupportStatus.googleMapsAppInstalled
    }
  val isMapReady =
    when {
      mobilePlatform == MobileUiPlatform.IOS && preferredMapApp == PreferredMapApp.GoogleMaps -> {
        mapSupportStatus.googleMapsSdkLinked && canSelectGoogleMapsInIos
      }

      mobilePlatform == MobileUiPlatform.IOS -> {
        false
      }

      else -> {
        when (mapSupportStatus.embeddedProvider) {
          EmbeddedMapProvider.GoogleMaps -> mapSupportStatus.isGoogleMapsReady()
          EmbeddedMapProvider.None -> false
          else -> true
        }
      }
    }
  val changelogPresentation = appRootUiState.changelogPresentation

  BiziLaunchEffects(
    startupLaunchReady = appRootUiState.startupLaunchReady,
    appState = appState,
    launchRequest = launchRequest,
    assistantLaunchRequest = assistantLaunchRequest,
    stationsState = stationsState,
    searchRadiusMeters = searchRadiusMeters,
    launchCoordinator = launchCoordinator,
    navController = navController,
  )

  Box(Modifier.fillMaxSize()) {
    AnimatedContent(
      targetState = showStartupSplash,
      transitionSpec = {
        fadeIn(animationSpec = tween(220)).togetherWith(fadeOut(animationSpec = tween(140)))
      },
      label = "startup-splash-transition",
    ) { splashVisible ->
      if (splashVisible) {
        StartupSplashScreen(mobilePlatform = mobilePlatform)
      } else {
        // Create navigation configuration
        val navConfig =
          rememberNavigationConfig(
            navController = navController,
            mobilePlatform = mobilePlatform,
            canSelectGoogleMapsInIos = canSelectGoogleMapsInIos,
            isMapReady = isMapReady,
            appState = appState,
            platformBindings = platformBindings,
            onOpenOnboarding = appRootViewModel::onOnboardingOpenedFromSettings,
            onShowChangelogManual = appRootViewModel::showChangelogHistory,
            showNearbyFeedbackNudge = appRootUiState.showFeedbackNudge,
            onNearbyFeedbackOpened = appRootViewModel::onFeedbackOpened,
            onNearbyFeedbackDismiss = appRootViewModel::onFeedbackDismissed,
            onOpenNearbyFeedbackForm = platformBindings.externalLinks::openFeedbackForm,
            onboardingLocationPermissionDenied = appRootUiState.locationPermissionDenied,
            onNavigateNative = onNavigateNative,
            onActivateNative = onActivateNative,
          )

        Box(modifier = Modifier.fillMaxSize()) {
          BiziNavigationShell(
            mobilePlatform = mobilePlatform,
            navController = navController,
            windowInfo = windowInfo,
            // A native `UITabBar` is present whenever onActivateNative is wired up
            // (see NativeNavContentView.swift) — that's the signal to hide Compose's
            // own bottom bar/rail. It only stays true while the window is Compact:
            // on Medium/Expanded windows the native bar is removed by SwiftUI (via
            // onNativeChromeVisibilityChanged) and Compose draws the navigation rail
            // instead. Pushes still stay inside Compose either way (see BiziNavHost.kt).
            useNativeChrome = nativeTabBarVisible,
          ) { innerPadding ->
            NavigationHost(
              config = navConfig.copy(paddingValues = innerPadding),
            )
            NativeTabNavigatorRegistration(
              navController = navController,
              onTabNavigatorReady = onTabNavigatorReady,
            )
          }
          OverlayManager(
            mobilePlatform = mobilePlatform,
            updateBanner = appRootUiState.topUpdateBanner,
            changelogSections = changelogPresentation?.sections ?: emptyList(),
            highlightedVersion = changelogPresentation?.highlightedVersion,
            showChangelog = !showStartupSplash && changelogPresentation != null,
            onDismissAvailableUpdate = appRootViewModel::dismissAvailableUpdate,
            onDismissDownloadedUpdate = appRootViewModel::dismissDownloadedUpdate,
            onStartUpdate = appRootViewModel::onStartUpdateRequested,
            onRestartToUpdate = appRootViewModel::onRestartToUpdateRequested,
            onChangelogDismiss = appRootViewModel::dismissChangelog,
          )
        }
      }
    }
  }
}

/**
 * Publishes the native-tab handle only while [NavigationHost] is mounted.
 *
 * `NavHost` assigns [NavHostController.graph] during its composition. Publishing earlier
 * allowed UIKit to call `selectTab()` while bootstrap/onboarding/splash was still on screen,
 * which attempted to navigate through a controller with no graph and terminated Kotlin/Native.
 */
@Composable
private fun NativeTabNavigatorRegistration(
  navController: NavHostController,
  onTabNavigatorReady: ((MobileTabNavigator?) -> Unit)?,
) {
  if (onTabNavigatorReady == null) return

  val latestOnTabNavigatorReady = rememberUpdatedState(onTabNavigatorReady)
  val tabNavigator =
    remember(navController) {
      MobileTabNavigator { screen -> navController.navigateToPrimaryDestination(screen) }
    }

  DisposableEffect(tabNavigator) {
    latestOnTabNavigatorReady.value.invoke(tabNavigator)
    onDispose { latestOnTabNavigatorReady.value.invoke(null) }
  }
}
