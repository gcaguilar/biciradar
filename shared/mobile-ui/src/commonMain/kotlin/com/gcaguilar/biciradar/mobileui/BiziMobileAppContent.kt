package com.gcaguilar.biciradar.mobileui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gcaguilar.biciradar.core.AssistantAction
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.PlatformBindings
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobileui.components.buttons.RefreshButtonWithCountdown
import com.gcaguilar.biciradar.mobileui.screens.FavoritesScreen
import com.gcaguilar.biciradar.mobileui.screens.FavoritesSearchScreen
import com.gcaguilar.biciradar.mobileui.screens.NearbyScreen
import com.gcaguilar.biciradar.mobileui.screens.ProfileScreen
import com.gcaguilar.biciradar.mobileui.screens.RoutineEditorScreen
import com.gcaguilar.biciradar.mobileui.screens.RoutineListScreen
import com.gcaguilar.biciradar.mobileui.screens.ShortcutsScreen
import com.gcaguilar.biciradar.mobileui.screens.StationDetailScreen
import com.gcaguilar.biciradar.mobileui.screens.TripDestinationSearchScreen
import com.gcaguilar.biciradar.mobileui.screens.TripMapPickerScreen
import com.gcaguilar.biciradar.mobileui.screens.TripScreen
import com.gcaguilar.biciradar.mobileui.screens.rememberAssistantAnswerText
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineEditorEvent
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineEditorViewModel
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineListViewModel
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineStationPickerMode
import com.gcaguilar.biciradar.mobileui.viewmodel.TripMapPickerMode
import com.gcaguilar.biciradar.mobileui.viewmodel.sortedCitiesByDisplayName
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.launch

@FlowPreview
internal object BiziMobileAppContent {
  @Composable
  fun TripScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.TripViewModel,
    mobilePlatform: MobileUiPlatform,
    onOpenDestinationPicker: () -> Unit,
    onOpenStationPicker: () -> Unit,
    onOpenRoutines: () -> Unit,
    onCreateRoutineFromTrip: (String, String, Int, Int) -> Unit,
    paddingValues: PaddingValues,
  ) {
    val state by viewModel.uiState.collectAsState()
    TripScreen(
      state = state,
      mobilePlatform = mobilePlatform,
      onDismissAlert = viewModel::onDismissAlert,
      onClearTrip = viewModel::onClearTrip,
      onStopMonitoring = viewModel::onStopMonitoring,
      onDurationSelected = viewModel::onDurationSelected,
      onStartMonitoring = viewModel::onStartMonitoringRequested,
      onLogin = viewModel::onLogin,
      onRefreshStations = viewModel::onRefresh,
      onOpenDestinationPicker = onOpenDestinationPicker,
      onOpenStationPicker = onOpenStationPicker,
      onOpenRoutines = onOpenRoutines,
      onCreateRoutineFromTrip = onCreateRoutineFromTrip,
      onLaunchBikeRoute = viewModel::onLaunchBikeRoute,
      paddingValues = paddingValues,
    )
  }

  @Composable
  fun TripMapPickerScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.TripViewModel,
    mobilePlatform: MobileUiPlatform,
    pickerMode: TripMapPickerMode,
    isMapReady: Boolean,
    paddingValues: PaddingValues,
    onBack: () -> Unit,
  ) {
    val state by viewModel.uiState.collectAsState()
    TripMapPickerScreen(
      state = state,
      mobilePlatform = mobilePlatform,
      pickerMode = pickerMode,
      isMapReady = isMapReady,
      paddingValues = paddingValues,
      onBack = onBack,
      onCancelMapPicker = viewModel::onCancelMapPicker,
      onEnterMapPicker = viewModel::onEnterMapPicker,
      onStationPickedFromMap = viewModel::onStationPickedFromMap,
      onLocationPicked = viewModel::onLocationPicked,
      onQueryChange = viewModel::onQueryChange,
      onSuggestionSelected = viewModel::onSuggestionSelected,
      onConfirmMapSelection = viewModel::onConfirmMapSelection,
    )
  }

  @Composable
  fun TripDestinationSearchScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.TripViewModel,
    mobilePlatform: MobileUiPlatform,
    paddingValues: PaddingValues,
    onBack: () -> Unit,
    onOpenMapPicker: () -> Unit,
  ) {
    val state by viewModel.uiState.collectAsState()
    TripDestinationSearchScreen(
      state = state,
      mobilePlatform = mobilePlatform,
      paddingValues = paddingValues,
      onBack = onBack,
      onOpenMapPicker = onOpenMapPicker,
      onQueryChange = viewModel::onQueryChange,
      onSuggestionSelected = viewModel::onSuggestionSelected,
      onFavoriteSelected = viewModel::onFavoriteDestinationSelected,
    )
  }

  @Composable
  fun RoutinesScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.RoutineListViewModel,
    mobilePlatform: MobileUiPlatform,
    paddingValues: PaddingValues,
    onBack: () -> Unit,
    onCreateRoutine: () -> Unit,
    onEditRoutine: (String) -> Unit,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    RoutineListScreen(
      state = uiState,
      mobilePlatform = mobilePlatform,
      paddingValues = paddingValues,
      onBack = onBack,
      onCreateRoutine = onCreateRoutine,
      onEditRoutine = onEditRoutine,
      onToggleEnabled = viewModel::onToggleEnabled,
      onDeleteRoutine = viewModel::onDelete,
      onRetry = viewModel::onRetry,
      onLogin = viewModel::onLogin,
      onLogout = viewModel::onLogout,
    )
  }

  @Composable
  fun RoutineEditorScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.RoutineEditorViewModel,
    mobilePlatform: MobileUiPlatform,
    isMapReady: Boolean,
    paddingValues: PaddingValues,
    onBack: () -> Unit,
    onSaved: () -> Unit,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel) {
      viewModel.events.collect { event ->
        when (event) {
          is RoutineEditorEvent.Saved -> onSaved()
        }
      }
    }
    RoutineEditorScreen(
      state = uiState,
      mobilePlatform = mobilePlatform,
      isMapReady = isMapReady,
      paddingValues = paddingValues,
      onBack = onBack,
      onNameChange = viewModel::onNameChange,
      onDayToggle = viewModel::onDayToggle,
      onTimeChanged = viewModel::onTimeChanged,
      onAddStation = { viewModel.onEnterPicker(RoutineStationPickerMode.Favorites) },
      onRemoveStep = viewModel::onRemoveStep,
      onStepDurationSelected = viewModel::onStepDurationSelected,
      onStepKindSelected = viewModel::onStepKindSelected,
      onSave = viewModel::onSave,
      onExitPicker = viewModel::onExitPicker,
      onPickerModeChange = viewModel::onEnterPicker,
      onPickerQueryChange = viewModel::onPickerQueryChange,
      onStationPicked = { station ->
        viewModel.onAddStep(station)
        viewModel.onExitPicker()
      },
    )
  }

  @Composable
  fun NearbyScreenContent(
    state: com.gcaguilar.biciradar.mobileui.viewmodel.NearbyUiState,
    mobilePlatform: MobileUiPlatform,
    onStationSelected: (Station) -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit,
    onFavoriteToggle: (Station) -> Unit,
    onQuickRoute: (Station) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onTripModeSelected: (TripMode) -> Unit,
    onBikeTypeSelected: (com.gcaguilar.biciradar.mobileui.NearbyBikeType) -> Unit,
    onMaxDistanceSelected: (com.gcaguilar.biciradar.mobileui.NearbyMaxDistance) -> Unit,
    onFavoritesOnlyToggled: () -> Unit,
    onSortSelected: (com.gcaguilar.biciradar.mobileui.NearbySort) -> Unit,
    onClearFilters: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onClearSearchQuery: () -> Unit,
    refreshControl: @Composable () -> Unit,
    showFeedbackNudge: Boolean,
    onFeedbackOpened: () -> Unit,
    onFeedbackDismiss: () -> Unit,
    onOpenFeedbackForm: () -> Unit,
    paddingValues: PaddingValues,
  ) {
    var showFeedbackBottomSheet by remember { mutableStateOf(false) }
    LaunchedEffect(showFeedbackNudge) {
      showFeedbackBottomSheet = showFeedbackNudge
    }
    NearbyScreen(
      state = state,
      mobilePlatform = mobilePlatform,
      onStationSelected = onStationSelected,
      onRetry = onRetry,
      onRefresh = onRefresh,
      onFavoriteToggle = onFavoriteToggle,
      onQuickRoute = onQuickRoute,
      onRequestLocationPermission = onRequestLocationPermission,
      onOpenLocationSettings = onOpenLocationSettings,
      onTripModeSelected = onTripModeSelected,
      onBikeTypeSelected = onBikeTypeSelected,
      onMaxDistanceSelected = onMaxDistanceSelected,
      onFavoritesOnlyToggled = onFavoritesOnlyToggled,
      onSortSelected = onSortSelected,
      onClearFilters = onClearFilters,
      onSearchQueryChange = onSearchQueryChange,
      onClearSearchQuery = onClearSearchQuery,
      refreshControl = refreshControl,
      showFeedbackBottomSheet = showFeedbackBottomSheet,
      onFeedbackDismiss = {
        onFeedbackDismiss()
        showFeedbackBottomSheet = false
      },
      onOpenFeedbackForm = {
        onFeedbackOpened()
        onOpenFeedbackForm()
        showFeedbackBottomSheet = false
      },
      paddingValues = paddingValues,
    )
  }

  @Composable
  fun NearbyScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.NearbyViewModel,
    mobilePlatform: MobileUiPlatform,
    onStationSelected: (Station) -> Unit,
    showFeedbackNudge: Boolean,
    onFeedbackOpened: () -> Unit,
    onFeedbackDismiss: () -> Unit,
    onOpenFeedbackForm: () -> Unit,
    paddingValues: PaddingValues,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    NearbyScreenContent(
      state = uiState,
      mobilePlatform = mobilePlatform,
      onStationSelected = onStationSelected,
      onRetry = viewModel::onRetry,
      onRefresh = viewModel::onRefresh,
      onFavoriteToggle = viewModel::onFavoriteToggle,
      onQuickRoute = viewModel::onQuickRoute,
      onRequestLocationPermission = viewModel::onRequestLocationPermission,
      onOpenLocationSettings = viewModel::onOpenLocationSettings,
      onTripModeSelected = viewModel::onTripModeChanged,
      onBikeTypeSelected = viewModel::onBikeTypeSelected,
      onMaxDistanceSelected = viewModel::onMaxDistanceSelected,
      onFavoritesOnlyToggled = viewModel::onFavoritesOnlyToggled,
      onSortSelected = viewModel::onSortSelected,
      onClearFilters = viewModel::onClearFilters,
      onSearchQueryChange = viewModel::onSearchQueryChange,
      onClearSearchQuery = viewModel::onClearSearchQuery,
      refreshControl = {
        NearbyRefreshControl(
          viewModel = viewModel,
          loading = uiState.isLoading,
        )
      },
      showFeedbackNudge = showFeedbackNudge,
      onFeedbackOpened = onFeedbackOpened,
      onFeedbackDismiss = onFeedbackDismiss,
      onOpenFeedbackForm = onOpenFeedbackForm,
      paddingValues = paddingValues,
    )
  }

  @Composable
  private fun NearbyRefreshControl(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.NearbyViewModel,
    loading: Boolean,
  ) {
    val countdown by viewModel.refreshCountdownSeconds.collectAsState()
    RefreshButtonWithCountdown(
      countdown = countdown,
      loading = loading,
      onRefresh = viewModel::onRefresh,
    )
  }

  @Composable
  fun FavoritesScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.FavoritesViewModel,
    mobilePlatform: MobileUiPlatform,
    onOpenAssistant: () -> Unit,
    onStationSelected: (Station) -> Unit,
    onOpenSavedPlaceAlerts: () -> Unit,
    onOpenSearch: () -> Unit,
    paddingValues: PaddingValues,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    val alertsLoginState by viewModel.alertsLoginState.collectAsState()
    FavoritesScreen(
      state = uiState,
      mobilePlatform = mobilePlatform,
      onOpenAssistant = onOpenAssistant,
      onSearchQueryChange = viewModel::onSearchQueryChange,
      onStationSelected = onStationSelected,
      onAssignHomeStation = viewModel::onAssignHomeStation,
      onAssignWorkStation = viewModel::onAssignWorkStation,
      onClearHomeStation = viewModel::onClearHomeStation,
      onClearWorkStation = viewModel::onClearWorkStation,
      onRemoveFavorite = viewModel::onRemoveFavorite,
      onQuickRoute = viewModel::onQuickRoute,
      onRefreshStations = viewModel::onRefresh,
      onOpenSavedPlaceAlerts = onOpenSavedPlaceAlerts,
      onOpenSearch = onOpenSearch,
      paddingValues = paddingValues,
      onCreateCustomCategory = viewModel::onCreateCustomCategory,
      onNewCategoryNameChange = viewModel::onNewCategoryNameChange,
      onAssignCandidateToCategory = viewModel::onAssignCandidateToCategory,
      onRemoveCustomCategory = viewModel::onRemoveCustomCategory,
      onClearCategoryAssignment = viewModel::onClearCategoryAssignment,
      onUpsertSavedPlaceAlert = viewModel::onUpsertSavedPlaceAlert,
      onRemoveSavedPlaceAlertForTarget = viewModel::onRemoveSavedPlaceAlertForTarget,
      onSignIn = viewModel::onSignIn,
      alertsLoginState = alertsLoginState,
      onSignInDismissed = viewModel::onSignInDismissed,
      onAcceptHomeWorkSuggestion = viewModel::onAcceptHomeWorkSuggestion,
      onDismissHomeWorkSuggestion = viewModel::onDismissHomeWorkSuggestion,
    )
  }

  @Composable
  fun FavoritesSearchScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.FavoritesViewModel,
    mobilePlatform: MobileUiPlatform,
    onBack: () -> Unit,
    onStationSelected: (Station) -> Unit,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    FavoritesSearchScreen(
      mobilePlatform = mobilePlatform,
      allStations = uiState.allStations,
      favoriteStationIds = uiState.favoriteIds,
      homeStationId = uiState.homeStation?.id,
      workStationId = uiState.workStation?.id,
      categories = uiState.categories,
      stationCategory = uiState.stationCategory,
      searchQuery = uiState.searchQuery,
      newCategoryName = uiState.newCategoryName,
      onSearchQueryChange = viewModel::onSearchQueryChange,
      onNewCategoryNameChange = viewModel::onNewCategoryNameChange,
      onBack = onBack,
      onOpenStationDetails = onStationSelected,
      onToggleFavorite = viewModel::onToggleFavorite,
      onAssignHome = { station ->
        viewModel.onAssignHomeStation(station)
        onBack()
      },
      onAssignWork = { station ->
        viewModel.onAssignWorkStation(station)
        onBack()
      },
      onClearAssignment = { station, categoryId ->
        when (categoryId) {
          com.gcaguilar.biciradar.core.FavoriteCategoryIds.HOME -> viewModel.onClearHomeStation()
          com.gcaguilar.biciradar.core.FavoriteCategoryIds.WORK -> viewModel.onClearWorkStation()
          else -> viewModel.onRemoveFavorite(station)
        }
      },
      onAssignStationToCategory = { station, categoryId ->
        viewModel.onAssignStationToCategory(station, categoryId)
        onBack()
      },
      onCreateCustomCategory = {
        val label = uiState.newCategoryName.trim()
        if (label.isNotBlank()) {
          viewModel.onCreateCustomCategory(label)
          viewModel.onNewCategoryNameChange("")
        }
      },
    )
  }

  @Composable
  fun ProfileScreenContent(
    mobilePlatform: MobileUiPlatform,
    paddingValues: PaddingValues,
    searchRadiusMeters: Int,
    preferredMapApp: PreferredMapApp,
    themePreference: ThemePreference,
    selectedCity: City,
    onSearchRadiusSelected: (Int) -> Unit,
    onPreferredMapAppSelected: (PreferredMapApp) -> Unit,
    onThemePreferenceSelected: (ThemePreference) -> Unit,
    onCitySelected: (City) -> Unit,
    canSelectGoogleMapsInIos: Boolean = true,
    showProfileSetupCard: Boolean = false,
    onShowChangelog: () -> Unit = {},
    onOpenFeedback: () -> Unit = {},
    onOpenOnboarding: () -> Unit = {},
    onOpenShortcuts: () -> Unit = {},
    onOpenRoutines: () -> Unit = {},
    onOpenAlerts: () -> Unit = {},
    onRateApp: () -> Unit = {},
    onLogin: () -> Unit = {},
    onLogout: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onDismissAccountDeletionResult: () -> Unit = {},
    authState: com.gcaguilar.biciradar.core.auth.AuthState =
      com.gcaguilar.biciradar.core.auth.AuthState.Anonymous,
    authConfigured: Boolean = false,
    backendConfigured: Boolean = false,
    appVersion: String = "",
    locationPermissionStatus: com.gcaguilar.biciradar.mobileui.viewmodel.PermissionStatus =
      com.gcaguilar.biciradar.mobileui.viewmodel.PermissionStatus.NotRequested,
    notificationsPermissionStatus: com.gcaguilar.biciradar.mobileui.viewmodel.PermissionStatus =
      com.gcaguilar.biciradar.mobileui.viewmodel.PermissionStatus.NotRequested,
    onOpenAppSettings: () -> Unit = {},
  ) = ProfileScreen(
    state =
      com.gcaguilar.biciradar.mobileui.viewmodel.ProfileUiState(
        searchRadiusMeters = searchRadiusMeters,
        preferredMapApp = preferredMapApp,
        canSelectGoogleMapsInIos = canSelectGoogleMapsInIos,
        themePreference = themePreference,
        selectedCity = selectedCity,
        showProfileSetupCard = showProfileSetupCard,
        filteredCities = sortedCitiesByDisplayName,
        authState = authState,
        authConfigured = authConfigured,
        backendConfigured = backendConfigured,
        appVersion = appVersion,
        locationPermissionStatus = locationPermissionStatus,
        notificationsPermissionStatus = notificationsPermissionStatus,
      ),
    mobilePlatform = mobilePlatform,
    paddingValues = paddingValues,
    onSearchRadiusSelected = onSearchRadiusSelected,
    onPreferredMapAppSelected = onPreferredMapAppSelected,
    onThemePreferenceSelected = onThemePreferenceSelected,
    onCitySelected = onCitySelected,
    onCitySearchQueryChange = {},
    onClearCitySearchQuery = {},
    onShowChangelog = onShowChangelog,
    onOpenOnboarding = onOpenOnboarding,
    onOpenShortcuts = onOpenShortcuts,
    onOpenRoutines = onOpenRoutines,
    onOpenAlerts = onOpenAlerts,
    onClearUsageData = {},
    onDismissUsageDataCleared = {},
    onOpenFeedback = onOpenFeedback,
    onRateApp = onRateApp,
    onLogin = onLogin,
    onLogout = onLogout,
    onDeleteAccount = onDeleteAccount,
    onDismissAccountDeletionResult = onDismissAccountDeletionResult,
    onOpenAppSettings = onOpenAppSettings,
  )

  @Composable
  fun ProfileScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.ProfileViewModel,
    mobilePlatform: MobileUiPlatform,
    paddingValues: PaddingValues,
    onOpenOnboarding: () -> Unit,
    onOpenShortcuts: () -> Unit,
    platformBindings: PlatformBindings,
    onShowChangelogManual: () -> Unit,
    onOpenRoutines: () -> Unit = {},
    onOpenAlerts: () -> Unit = {},
  ) {
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel) {
      viewModel.refreshPermissions()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
      viewModel.refreshPermissions()
    }
    ProfileScreen(
      state = uiState,
      mobilePlatform = mobilePlatform,
      paddingValues = paddingValues,
      onSearchRadiusSelected = viewModel::onSearchRadiusSelected,
      onPreferredMapAppSelected = viewModel::onPreferredMapAppSelected,
      onThemePreferenceSelected = viewModel::onThemePreferenceSelected,
      onCitySelected = viewModel::onCitySelected,
      onCitySearchQueryChange = viewModel::onCitySearchQueryChange,
      onClearCitySearchQuery = viewModel::clearCitySearchQuery,
      onShowChangelog = onShowChangelogManual,
      onOpenOnboarding = onOpenOnboarding,
      onOpenShortcuts = onOpenShortcuts,
      onOpenRoutines = onOpenRoutines,
      onOpenAlerts = onOpenAlerts,
      onClearUsageData = viewModel::onClearUsageData,
      onDismissUsageDataCleared = viewModel::onDismissUsageDataCleared,
      onOpenFeedback = { platformBindings.externalLinks.openFeedbackForm() },
      onRateApp = {
        scope.launch {
          platformBindings.reviewPrompter.requestInAppReviewOrStoreFallback()
        }
      },
      onLogin = viewModel::onLogin,
      onLogout = viewModel::onLogout,
      onDeleteAccount = viewModel::onDeleteAccount,
      onDismissAccountDeletionResult = viewModel::onDismissAccountDeletionResult,
      onOpenAppSettings = viewModel::onOpenAppSettings,
    )
  }

  @Composable
  fun SavedPlaceAlertsScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.SavedPlaceAlertsViewModel,
    mobilePlatform: MobileUiPlatform,
    paddingValues: PaddingValues,
    onBack: () -> Unit,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    val alertsLoginState by viewModel.alertsLoginState.collectAsState()
    SavedPlaceAlertsListScreen(
      mobilePlatform = mobilePlatform,
      rules = uiState.rules,
      access = uiState.access,
      paddingValues = paddingValues,
      onBack = onBack,
      onSignIn = viewModel::onSignIn,
      loginState = alertsLoginState,
      onSignInDismissed = viewModel::onSignInDismissed,
      onSetEnabled = viewModel::onSetEnabled,
      onUpsert = viewModel::onUpsert,
      onRemoveRule = viewModel::onRemoveRule,
    )
  }

  @Composable
  fun ShortcutsScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.ShortcutsViewModel,
    mobilePlatform: MobileUiPlatform,
    paddingValues: PaddingValues,
    initialAction: AssistantAction?,
    onInitialActionConsumed: () -> Unit,
    onBack: () -> Unit,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    LaunchedEffect(viewModel, initialAction) {
      val action = initialAction ?: return@LaunchedEffect
      viewModel.resolveInitialAction(action)
      onInitialActionConsumed()
    }
    ShortcutsScreen(
      mobilePlatform = mobilePlatform,
      paddingValues = paddingValues,
      searchRadiusMeters = uiState.searchRadiusMeters,
      latestAnswer = rememberAssistantAnswerText(uiState.latestAnswer),
      onBack = onBack,
    )
  }

  @Composable
  fun MapScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.MapViewModel,
    mobilePlatform: MobileUiPlatform,
    isMapReady: Boolean,
    onStationSelected: (Station) -> Unit,
    paddingValues: PaddingValues,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    MapScreen(
      state = uiState,
      mobilePlatform = mobilePlatform,
      onRefreshStations = viewModel::onRefresh,
      isMapReady = isMapReady,
      onSearchQueryChange = viewModel::onSearchQueryChange,
      onStationSelected = onStationSelected,
      onRetry = viewModel::onRetry,
      onFavoriteToggle = viewModel::onFavoriteToggle,
      onQuickRoute = viewModel::onQuickRoute,
      onStationSelectedOnMap = viewModel::onStationSelected,
      onStationCardDismissed = viewModel::onStationCardDismissed,
      onRecenterRequested = viewModel::onRecenterRequested,
      onToggleFilter = viewModel::onToggleFilter,
      paddingValues = paddingValues,
    )
  }

  @Composable
  fun StationDetailScreenContent(
    viewModel: com.gcaguilar.biciradar.mobileui.viewmodel.StationDetailViewModel,
    mobilePlatform: MobileUiPlatform,
    isMapReady: Boolean,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
  ) {
    val uiState by viewModel.uiState.collectAsState()
    val alertsLoginState by viewModel.alertsLoginState.collectAsState()
    StationDetailScreen(
      state = uiState,
      mobilePlatform = mobilePlatform,
      isMapReady = isMapReady,
      onBack = onBack,
      onToggleFavorite = viewModel::onToggleFavorite,
      onToggleHome = viewModel::onToggleHome,
      onToggleWork = viewModel::onToggleWork,
      onRoute = { uiState.station?.let(viewModel::onRoute) },
      onUpsertSavedPlaceAlert = viewModel::onUpsertSavedPlaceAlert,
      onRemoveSavedPlaceAlertForTarget = viewModel::onRemoveSavedPlaceAlertForTarget,
      onSignIn = viewModel::onSignIn,
      alertsLoginState = alertsLoginState,
      onSignInDismissed = viewModel::onSignInDismissed,
      onRefresh = viewModel::onRefresh,
      showBackButton = showBackButton,
    )
  }
}
