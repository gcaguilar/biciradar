package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.ChangeCityUseCase
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.EngagementSnapshot
import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.OnboardingChecklistSnapshot
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.auth.NoOpAuthProvider
import com.gcaguilar.biciradar.core.backend.BackendException
import com.gcaguilar.biciradar.mobileui.usecases.SettingsAggregationUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `incomplete checklist always shows setup card`() =
    runTest(dispatcher) {
      val settingsRepository = ProfileTestSettingsRepository()
      val favoritesRepository = ProfileTestFavoritesRepository()
      val stationsRepository = ProfileTestStationsRepository()
      val viewModel =
        ProfileViewModel(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          changeCityUseCase =
            ChangeCityUseCase(
              settingsRepository = settingsRepository,
              favoritesRepository = favoritesRepository,
              stationsRepository = stationsRepository,
            ),
          settingsAggregationUseCase = SettingsAggregationUseCase(settingsRepository),
          deleteAccountUseCase = testDeleteAccountUseCase(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          authProvider = NoOpAuthProvider,
          permissionPrompter = TestPermissionPrompter(),
          localNotifier = TestLocalNotifier(),
          appVersion = "1.0.0",
          canSelectGoogleMapsInIos = true,
          authConfigured = false,
          backendConfigured = false,
        )

      settingsRepository.onboardingChecklist.value = OnboardingChecklistSnapshot(cityConfirmed = true)
      advanceUntilIdle()
      assertEquals(true, viewModel.uiState.value.showProfileSetupCard)

      settingsRepository.onboardingChecklist.value =
        OnboardingChecklistSnapshot(cityConfirmed = true, completedAtEpoch = 1L)
      advanceUntilIdle()
      assertEquals(false, viewModel.uiState.value.showProfileSetupCard)

      settingsRepository.onboardingChecklist.value = OnboardingChecklistSnapshot(cityConfirmed = false)
      advanceUntilIdle()
      assertEquals(true, viewModel.uiState.value.showProfileSetupCard)
    }

  @Test
  fun `city selection delegates through public method`() =
    runTest(dispatcher) {
      val settingsRepository = ProfileTestSettingsRepository(city = City.ZARAGOZA)
      val favoritesRepository = ProfileTestFavoritesRepository()
      val stationsRepository = ProfileTestStationsRepository()
      val viewModel =
        ProfileViewModel(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          changeCityUseCase =
            ChangeCityUseCase(
              settingsRepository = settingsRepository,
              favoritesRepository = favoritesRepository,
              stationsRepository = stationsRepository,
            ),
          settingsAggregationUseCase = SettingsAggregationUseCase(settingsRepository),
          deleteAccountUseCase = testDeleteAccountUseCase(),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          authProvider = NoOpAuthProvider,
          permissionPrompter = TestPermissionPrompter(),
          localNotifier = TestLocalNotifier(),
          appVersion = "1.0.0",
          canSelectGoogleMapsInIos = true,
          authConfigured = false,
          backendConfigured = false,
        )

      viewModel.onCitySelected(City.MADRID)
      advanceUntilIdle()

      assertEquals(City.MADRID, settingsRepository.selectedCity.value)
      assertEquals(1, favoritesRepository.clearAllCalls)
      assertEquals(1, stationsRepository.forceRefreshCalls)
      assertEquals(true, settingsRepository.onboardingChecklist.value.cityConfirmed)
    }

  @Test
  fun `clearing usage data empties learned suggestions and reports it`() =
    runTest(dispatcher) {
      val settingsRepository = ProfileTestSettingsRepository()
      val favoritesRepository = ProfileTestFavoritesRepository()
      val stationsRepository = ProfileTestStationsRepository()
      val suggestions = FakeHomeWorkSuggestionRepository()
      val viewModel =
        ProfileViewModel(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          changeCityUseCase =
            ChangeCityUseCase(
              settingsRepository = settingsRepository,
              favoritesRepository = favoritesRepository,
              stationsRepository = stationsRepository,
            ),
          settingsAggregationUseCase = SettingsAggregationUseCase(settingsRepository),
          deleteAccountUseCase = testDeleteAccountUseCase(),
          homeWorkSuggestions = suggestions,
          authProvider = NoOpAuthProvider,
          permissionPrompter = TestPermissionPrompter(),
          localNotifier = TestLocalNotifier(),
          appVersion = "1.0.0",
          canSelectGoogleMapsInIos = true,
          authConfigured = false,
          backendConfigured = false,
        )
      advanceUntilIdle()
      assertFalse(viewModel.uiState.value.usageDataCleared)

      viewModel.onClearUsageData()
      advanceUntilIdle()

      assertTrue(suggestions.cleared)
      assertTrue(viewModel.uiState.value.usageDataCleared)
      assertEquals(0, favoritesRepository.clearAllCalls)

      viewModel.onDismissUsageDataCleared()
      advanceUntilIdle()
      assertFalse(viewModel.uiState.value.usageDataCleared)
    }

  @Test
  fun `deleting the account reports success and closes the session`() =
    runTest(dispatcher) {
      val settingsRepository = ProfileTestSettingsRepository()
      val favoritesRepository = ProfileTestFavoritesRepository()
      val stationsRepository = ProfileTestStationsRepository()
      val authProvider = TestAuthProvider()
      val backend = RecordingAccountBackendApi()
      val viewModel =
        ProfileViewModel(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          changeCityUseCase =
            ChangeCityUseCase(
              settingsRepository = settingsRepository,
              favoritesRepository = favoritesRepository,
              stationsRepository = stationsRepository,
            ),
          settingsAggregationUseCase = SettingsAggregationUseCase(settingsRepository),
          deleteAccountUseCase = testDeleteAccountUseCase(authProvider, backend),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          authProvider = authProvider,
          permissionPrompter = TestPermissionPrompter(),
          localNotifier = TestLocalNotifier(),
          appVersion = "1.0.0",
          canSelectGoogleMapsInIos = true,
          authConfigured = false,
          backendConfigured = false,
        )

      viewModel.onDeleteAccount()
      advanceUntilIdle()

      assertEquals(1, backend.deleteCalls)
      assertEquals(1, authProvider.logoutCalls)
      assertEquals(AuthState.Anonymous, authProvider.credentialsState.value)
      assertEquals(AccountDeletionUiState.Succeeded, viewModel.uiState.value.accountDeletion)
      assertEquals(AuthState.Anonymous, viewModel.uiState.value.authState)
    }

  @Test
  fun `a backend failure keeps the session and reports the error`() =
    runTest(dispatcher) {
      val settingsRepository = ProfileTestSettingsRepository()
      val favoritesRepository = ProfileTestFavoritesRepository()
      val stationsRepository = ProfileTestStationsRepository()
      val authProvider = TestAuthProvider()
      val backend = RecordingAccountBackendApi(failure = BackendException("backend down"))
      val viewModel =
        ProfileViewModel(
          settingsRepository = settingsRepository,
          favoritesRepository = favoritesRepository,
          changeCityUseCase =
            ChangeCityUseCase(
              settingsRepository = settingsRepository,
              favoritesRepository = favoritesRepository,
              stationsRepository = stationsRepository,
            ),
          settingsAggregationUseCase = SettingsAggregationUseCase(settingsRepository),
          deleteAccountUseCase = testDeleteAccountUseCase(authProvider, backend),
          homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
          authProvider = authProvider,
          permissionPrompter = TestPermissionPrompter(),
          localNotifier = TestLocalNotifier(),
          appVersion = "1.0.0",
          canSelectGoogleMapsInIos = true,
          authConfigured = false,
          backendConfigured = false,
        )

      viewModel.onDeleteAccount()
      advanceUntilIdle()

      assertEquals(1, backend.deleteCalls)
      assertEquals(0, authProvider.logoutCalls)
      assertEquals(AuthState.Authenticated, authProvider.credentialsState.value)
      assertEquals(AccountDeletionUiState.Failed, viewModel.uiState.value.accountDeletion)
    }

  @Test
  fun `profile state exposes auth and backend configuration`() =
    runTest(dispatcher) {
      val viewModel =
        profileViewModel(
          authProvider = TestAuthProvider(initialState = AuthState.Anonymous),
          authConfigured = true,
          backendConfigured = true,
        )
      advanceUntilIdle()

      assertTrue(viewModel.uiState.value.authConfigured)
      assertTrue(viewModel.uiState.value.backendConfigured)
      assertEquals(AuthState.Anonymous, viewModel.uiState.value.authState)
    }

  @Test
  fun `anonymous login success updates auth state`() =
    runTest(dispatcher) {
      val authProvider = TestAuthProvider(initialState = AuthState.Anonymous)
      val viewModel = profileViewModel(authProvider = authProvider, authConfigured = true)
      advanceUntilIdle()

      viewModel.onLogin()
      advanceUntilIdle()

      assertEquals(1, authProvider.loginCalls)
      assertEquals(AuthState.Authenticated, viewModel.uiState.value.authState)
      assertFalse(viewModel.uiState.value.authLoginInProgress)
      assertFalse(viewModel.uiState.value.authLoginError)
    }

  @Test
  fun `login failure activates account error without authenticating`() =
    runTest(dispatcher) {
      val authProvider =
        TestAuthProvider(initialState = AuthState.Anonymous, loginResult = false)
      val viewModel = profileViewModel(authProvider = authProvider, authConfigured = true)

      viewModel.onLogin()
      advanceUntilIdle()

      assertEquals(1, authProvider.loginCalls)
      assertEquals(AuthState.Anonymous, viewModel.uiState.value.authState)
      assertFalse(viewModel.uiState.value.authLoginInProgress)
      assertTrue(viewModel.uiState.value.authLoginError)

      viewModel.onDismissAccountError()
      advanceUntilIdle()
      assertFalse(viewModel.uiState.value.authLoginError)
    }

  @Test
  fun `login exception is reported as account error`() =
    runTest(dispatcher) {
      val authProvider =
        TestAuthProvider(
          initialState = AuthState.Anonymous,
          loginFailure = IllegalStateException("auth unavailable"),
        )
      val viewModel = profileViewModel(authProvider = authProvider, authConfigured = true)

      viewModel.onLogin()
      advanceUntilIdle()

      assertEquals(1, authProvider.loginCalls)
      assertEquals(AuthState.Anonymous, viewModel.uiState.value.authState)
      assertFalse(viewModel.uiState.value.authLoginInProgress)
      assertTrue(viewModel.uiState.value.authLoginError)
    }

  @Test
  fun `logout calls provider and returns to anonymous`() =
    runTest(dispatcher) {
      val authProvider = TestAuthProvider(initialState = AuthState.Authenticated)
      val viewModel = profileViewModel(authProvider = authProvider, authConfigured = true)
      advanceUntilIdle()

      viewModel.onLogout()
      advanceUntilIdle()

      assertEquals(1, authProvider.logoutCalls)
      assertEquals(AuthState.Anonymous, authProvider.credentialsState.value)
      assertEquals(AuthState.Anonymous, viewModel.uiState.value.authState)
      assertFalse(viewModel.uiState.value.authLogoutInProgress)
      assertFalse(viewModel.uiState.value.authLoginError)
    }

  @Test
  fun `login is ignored when auth is not configured`() =
    runTest(dispatcher) {
      val authProvider = TestAuthProvider(initialState = AuthState.Anonymous)
      val viewModel = profileViewModel(authProvider = authProvider, authConfigured = false)

      viewModel.onLogin()
      advanceUntilIdle()

      assertEquals(0, authProvider.loginCalls)
      assertEquals(AuthState.Anonymous, viewModel.uiState.value.authState)
      assertFalse(viewModel.uiState.value.authLoginInProgress)
      assertFalse(viewModel.uiState.value.authLoginError)
    }

  @Test
  fun `permissions report not requested before any decision`() =
    runTest(dispatcher) {
      val viewModel =
        profileViewModel(
          permissionPrompter = TestPermissionPrompter(locationGranted = false),
          localNotifier = TestLocalNotifier(notificationGranted = false),
        )

      viewModel.refreshPermissions()
      advanceUntilIdle()

      assertEquals(PermissionStatus.NotRequested, viewModel.uiState.value.locationPermissionStatus)
      assertEquals(
        PermissionStatus.NotRequested,
        viewModel.uiState.value.notificationsPermissionStatus,
      )
      assertFalse(viewModel.uiState.value.locationPermissionGranted)
      assertFalse(viewModel.uiState.value.notificationsPermissionGranted)
    }

  @Test
  fun `refresh permissions reports granted and denied states`() =
    runTest(dispatcher) {
      val settingsRepository =
        ProfileTestSettingsRepository().apply {
          onboardingChecklist.value =
            OnboardingChecklistSnapshot(
              locationDecisionMade = true,
              notificationsDecisionMade = true,
            )
        }
      val permissionPrompter = TestPermissionPrompter(locationGranted = true)
      val localNotifier = TestLocalNotifier(notificationGranted = false)
      val viewModel =
        profileViewModel(
          settingsRepository = settingsRepository,
          permissionPrompter = permissionPrompter,
          localNotifier = localNotifier,
        )

      viewModel.refreshPermissions()
      advanceUntilIdle()

      assertEquals(PermissionStatus.Granted, viewModel.uiState.value.locationPermissionStatus)
      assertEquals(PermissionStatus.Denied, viewModel.uiState.value.notificationsPermissionStatus)
      assertTrue(viewModel.uiState.value.locationPermissionGranted)
      assertFalse(viewModel.uiState.value.notificationsPermissionGranted)
    }

  @Test
  fun `refresh permissions picks up changes after returning from settings`() =
    runTest(dispatcher) {
      val settingsRepository =
        ProfileTestSettingsRepository().apply {
          onboardingChecklist.value =
            OnboardingChecklistSnapshot(
              locationDecisionMade = true,
              notificationsDecisionMade = true,
            )
        }
      val permissionPrompter = TestPermissionPrompter(locationGranted = false)
      val localNotifier = TestLocalNotifier(notificationGranted = false)
      val viewModel =
        profileViewModel(
          settingsRepository = settingsRepository,
          permissionPrompter = permissionPrompter,
          localNotifier = localNotifier,
        )

      viewModel.refreshPermissions()
      advanceUntilIdle()
      assertEquals(PermissionStatus.Denied, viewModel.uiState.value.locationPermissionStatus)
      assertEquals(PermissionStatus.Denied, viewModel.uiState.value.notificationsPermissionStatus)

      permissionPrompter.locationGranted = true
      localNotifier.notificationGranted = true
      viewModel.refreshPermissions()
      advanceUntilIdle()

      assertEquals(PermissionStatus.Granted, viewModel.uiState.value.locationPermissionStatus)
      assertEquals(PermissionStatus.Granted, viewModel.uiState.value.notificationsPermissionStatus)
    }

  @Test
  fun `open app settings delegates to permission prompter`() =
    runTest(dispatcher) {
      val permissionPrompter = TestPermissionPrompter()
      val viewModel = profileViewModel(permissionPrompter = permissionPrompter)
      advanceUntilIdle()

      viewModel.onOpenAppSettings()

      assertEquals(1, permissionPrompter.openSettingsCalls)
    }

  @Test
  fun `profile exposes app version and account mode`() =
    runTest(dispatcher) {
      val anonymousViewModel =
        profileViewModel(
          authProvider = TestAuthProvider(initialState = AuthState.Anonymous),
          authConfigured = true,
          backendConfigured = true,
          appVersion = "0.42.0",
        )
      advanceUntilIdle()

      assertEquals("0.42.0", anonymousViewModel.uiState.value.appVersion)
      assertFalse(anonymousViewModel.uiState.value.accountModeSynced)

      val syncedViewModel =
        profileViewModel(
          authProvider = TestAuthProvider(initialState = AuthState.Authenticated),
          authConfigured = true,
          backendConfigured = true,
          appVersion = "0.42.0",
        )
      advanceUntilIdle()
      assertTrue(syncedViewModel.uiState.value.accountModeSynced)

      val localOnlyViewModel =
        profileViewModel(
          authProvider = TestAuthProvider(initialState = AuthState.Authenticated),
          authConfigured = true,
          backendConfigured = false,
          appVersion = "0.42.0",
        )
      advanceUntilIdle()
      assertFalse(localOnlyViewModel.uiState.value.accountModeSynced)
    }
}

private fun profileViewModel(
  authProvider: AuthProvider = NoOpAuthProvider,
  authConfigured: Boolean = false,
  backendConfigured: Boolean = false,
  settingsRepository: ProfileTestSettingsRepository = ProfileTestSettingsRepository(),
  permissionPrompter: TestPermissionPrompter = TestPermissionPrompter(),
  localNotifier: TestLocalNotifier = TestLocalNotifier(),
  appVersion: String = "1.0.0",
): ProfileViewModel {
  val favoriteRepository = ProfileTestFavoritesRepository()
  val stationsRepository = ProfileTestStationsRepository()
  return ProfileViewModel(
    settingsRepository = settingsRepository,
    favoritesRepository = favoriteRepository,
    changeCityUseCase =
      ChangeCityUseCase(
        settingsRepository = settingsRepository,
        favoritesRepository = favoriteRepository,
        stationsRepository = stationsRepository,
      ),
    settingsAggregationUseCase = SettingsAggregationUseCase(settingsRepository),
    deleteAccountUseCase = testDeleteAccountUseCase(authProvider),
    homeWorkSuggestions = FakeHomeWorkSuggestionRepository(),
    authProvider = authProvider,
    permissionPrompter = permissionPrompter,
    localNotifier = localNotifier,
    appVersion = appVersion,
    canSelectGoogleMapsInIos = true,
    authConfigured = authConfigured,
    backendConfigured = backendConfigured,
  )
}

private class ProfileTestSettingsRepository(
  city: City = City.ZARAGOZA,
) : SettingsRepository {
  override val searchRadiusMeters = MutableStateFlow(500)
  override val preferredMapApp = MutableStateFlow(PreferredMapApp.AppleMaps)
  override val lastSeenChangelogVersion = MutableStateFlow(0)
  override val lastSeenChangelogAppVersion = MutableStateFlow<String?>(null)
  override val themePreference = MutableStateFlow(ThemePreference.System)
  override val selectedCity = MutableStateFlow(city)
  override val hasCompletedOnboarding = MutableStateFlow(false)
  override val onboardingChecklist = MutableStateFlow(OnboardingChecklistSnapshot())
  override val engagementSnapshot = MutableStateFlow(EngagementSnapshot())

  override suspend fun bootstrap() = Unit

  override fun currentSearchRadiusMeters(): Int = searchRadiusMeters.value

  override fun currentPreferredMapApp(): PreferredMapApp = preferredMapApp.value

  override fun currentSelectedCity(): City = selectedCity.value

  override fun currentLastSeenChangelogAppVersion(): String? = lastSeenChangelogAppVersion.value

  override suspend fun setSearchRadiusMeters(searchRadiusMeters: Int) = Unit

  override suspend fun setPreferredMapApp(preferredMapApp: PreferredMapApp) = Unit

  override suspend fun setLastSeenChangelogVersion(version: Int) = Unit

  override suspend fun setLastSeenChangelogAppVersion(version: String?) = Unit

  override suspend fun setThemePreference(preference: ThemePreference) = Unit

  override suspend fun setSelectedCity(city: City) {
    selectedCity.value = city
  }

  override suspend fun setHasCompletedOnboarding(completed: Boolean) {
    hasCompletedOnboarding.value = completed
  }

  override suspend fun setOnboardingChecklist(snapshot: OnboardingChecklistSnapshot) {
    onboardingChecklist.value = snapshot
    hasCompletedOnboarding.value = snapshot.isCompleted()
  }

  override suspend fun updateOnboardingChecklist(
    transform: (OnboardingChecklistSnapshot) -> OnboardingChecklistSnapshot,
  ) {
    val updated = transform(onboardingChecklist.value)
    onboardingChecklist.value = updated
    hasCompletedOnboarding.value = updated.isCompleted()
  }

  override suspend fun setEngagementSnapshot(snapshot: EngagementSnapshot) = Unit

  override suspend fun ensureChangelogStringBaseline(appVersion: String) = Unit
}

private class ProfileTestFavoritesRepository : FavoritesRepository {
  override val favoriteIds = MutableStateFlow(emptySet<String>())
  override val homeStationId = MutableStateFlow<String?>(null)
  override val workStationId = MutableStateFlow<String?>(null)
  var clearAllCalls = 0

  override suspend fun bootstrap() = Unit

  override suspend fun toggle(stationId: String) = Unit

  override suspend fun setHomeStationId(stationId: String?) = Unit

  override suspend fun setWorkStationId(stationId: String?) = Unit

  override suspend fun clearAll() {
    clearAllCalls++
  }

  override fun isFavorite(stationId: String): Boolean = stationId in favoriteIds.value

  override fun currentHomeStationId(): String? = homeStationId.value

  override fun currentWorkStationId(): String? = workStationId.value
}

private class ProfileTestStationsRepository : StationsRepository {
  override val state = MutableStateFlow(StationsState())
  var forceRefreshCalls = 0

  override suspend fun loadIfNeeded() = Unit

  override suspend fun forceRefresh() {
    forceRefreshCalls++
  }

  override suspend fun refreshAvailability(stationIds: List<String>) = Unit

  override fun stationById(stationId: String): Station? = null
}
