package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.AppVersion
import com.gcaguilar.biciradar.core.AssistantAction
import com.gcaguilar.biciradar.core.ChangeCityUseCase
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.DeleteAccountResult
import com.gcaguilar.biciradar.core.DeleteAccountUseCase
import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.LocalNotifier
import com.gcaguilar.biciradar.core.PermissionPrompter
import com.gcaguilar.biciradar.core.PreferredMapApp
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.ThemePreference
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestionRepository
import com.gcaguilar.biciradar.mobileui.normalizedForSearch
import com.gcaguilar.biciradar.mobileui.usecases.SettingsAggregationUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ProfileUiState(
  val searchRadiusMeters: Int = 500,
  val preferredMapApp: PreferredMapApp = PreferredMapApp.GoogleMaps,
  val canSelectGoogleMapsInIos: Boolean = true,
  val themePreference: ThemePreference = ThemePreference.System,
  val selectedCity: City = City.ZARAGOZA,
  val latestAnswer: String = "Ask about stations, favorites, or routes",
  val assistantSuggestions: List<AssistantAction> = emptyList(),
  val shortcutGuides: List<ShortcutGuide> = emptyList(),
  val showProfileSetupCard: Boolean = false,
  val citySearchQuery: String = "",
  val filteredCities: List<City> = City.entries,
  val authState: AuthState = AuthState.Anonymous,
  val authConfigured: Boolean = false,
  val authLoginInProgress: Boolean = false,
  val authLoginError: Boolean = false,
  val authLogoutInProgress: Boolean = false,
  val backendConfigured: Boolean = false,
  val accountDeletion: AccountDeletionUiState = AccountDeletionUiState.Idle,
  val appVersion: String = "",
  val usageDataCleared: Boolean = false,
  val locationPermissionStatus: PermissionStatus = PermissionStatus.NotRequested,
  val notificationsPermissionStatus: PermissionStatus = PermissionStatus.NotRequested,
) {
  val locationPermissionGranted: Boolean
    get() = locationPermissionStatus == PermissionStatus.Granted

  val notificationsPermissionGranted: Boolean
    get() = notificationsPermissionStatus == PermissionStatus.Granted

  val accountModeSynced: Boolean
    get() = authState == AuthState.Authenticated && backendConfigured
}

/** Permission state shown in Settings, distinguishing never-requested from denied. */
enum class PermissionStatus {
  Granted,
  Denied,
  NotRequested,
}

/** Progress of the "delete account" action offered in Profile. */
enum class AccountDeletionUiState {
  Idle,
  Deleting,
  Succeeded,
  Failed,
}

data class ShortcutGuide(
  val title: String,
  val description: String,
  val icon: String,
)

internal val sortedCitiesByDisplayName = City.entries.sortedBy(City::displayName)

private data class AccountSessionUiState(
  val loginInProgress: Boolean = false,
  val loginError: Boolean = false,
  val logoutInProgress: Boolean = false,
)

private data class PermissionSnapshot(
  val locationGranted: Boolean = false,
  val notificationsGranted: Boolean = false,
)

private data class PermissionUiStatus(
  val location: PermissionStatus = PermissionStatus.NotRequested,
  val notifications: PermissionStatus = PermissionStatus.NotRequested,
)

private fun permissionStatus(
  granted: Boolean,
  decisionMade: Boolean,
): PermissionStatus =
  when {
    granted -> PermissionStatus.Granted
    decisionMade -> PermissionStatus.Denied
    else -> PermissionStatus.NotRequested
  }

@AssistedInject
internal class ProfileViewModel(
  private val settingsRepository: SettingsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val changeCityUseCase: ChangeCityUseCase,
  private val settingsAggregationUseCase: SettingsAggregationUseCase,
  private val deleteAccountUseCase: DeleteAccountUseCase,
  private val homeWorkSuggestions: HomeWorkSuggestionRepository,
  private val authProvider: AuthProvider,
  private val permissionPrompter: PermissionPrompter,
  private val localNotifier: LocalNotifier,
  @AppVersion private val appVersion: String,
  @Assisted val canSelectGoogleMapsInIos: Boolean,
  @Assisted val authConfigured: Boolean,
  @Assisted val backendConfigured: Boolean,
) : ViewModel() {
  @AssistedFactory
  @ManualViewModelAssistedFactoryKey
  @ContributesIntoMap(AppScope::class)
  interface Factory : ManualViewModelAssistedFactory {
    fun create(
      canSelectGoogleMapsInIos: Boolean,
      authConfigured: Boolean,
      backendConfigured: Boolean,
    ): ProfileViewModel
  }

  private val latestAnswer = MutableStateFlow("Ask about stations, favorites, or routes")
  private val assistantSuggestions = MutableStateFlow<List<AssistantAction>>(emptyList())
  private val shortcutGuides = MutableStateFlow<List<ShortcutGuide>>(emptyList())
  private val citySearchQuery = MutableStateFlow("")
  private val accountDeletion = MutableStateFlow(AccountDeletionUiState.Idle)
  private val accountSessionUiState = MutableStateFlow(AccountSessionUiState())
  private val permissionSnapshot = MutableStateFlow(PermissionSnapshot())
  private val usageDataCleared = MutableStateFlow(false)

  private val permissionUiStatus =
    combine(settingsRepository.onboardingChecklist, permissionSnapshot) { checklist, snapshot ->
      PermissionUiStatus(
        location = permissionStatus(snapshot.locationGranted, checklist.locationDecisionMade),
        notifications =
          permissionStatus(snapshot.notificationsGranted, checklist.notificationsDecisionMade),
      )
    }

  private val repositoryState =
    combine(
      settingsRepository.searchRadiusMeters,
      settingsRepository.preferredMapApp,
      settingsRepository.themePreference,
      settingsRepository.selectedCity,
      settingsRepository.onboardingChecklist,
    ) { searchRadius, preferredMapApp, themePreference, selectedCity, checklist ->
      ProfileUiState(
        searchRadiusMeters = searchRadius,
        preferredMapApp = preferredMapApp,
        canSelectGoogleMapsInIos = canSelectGoogleMapsInIos,
        themePreference = themePreference,
        selectedCity = selectedCity,
        showProfileSetupCard = settingsAggregationUseCase.shouldShowProfileSetupSection(checklist),
        authConfigured = authConfigured,
        backendConfigured = backendConfigured,
        appVersion = appVersion,
      )
    }

  val uiState: StateFlow<ProfileUiState> =
    combine(
      repositoryState,
      latestAnswer,
      assistantSuggestions,
      shortcutGuides,
      citySearchQuery,
    ) { base, answer, suggestions, guides, cityQuery ->
      val preferredMapApp = base.preferredMapApp
      val normalizedMapApp =
        if (!canSelectGoogleMapsInIos && preferredMapApp == PreferredMapApp.GoogleMaps) {
          PreferredMapApp.AppleMaps
        } else {
          preferredMapApp
        }
      val normalizedQuery = cityQuery.trim().normalizedForSearch()
      val filteredCities =
        if (normalizedQuery.isBlank()) {
          sortedCitiesByDisplayName
        } else {
          sortedCitiesByDisplayName
            .filter { city -> city.displayName.normalizedForSearch().contains(normalizedQuery) }
        }
      base.copy(
        preferredMapApp = normalizedMapApp,
        latestAnswer = answer,
        assistantSuggestions = suggestions,
        shortcutGuides = guides,
        citySearchQuery = cityQuery,
        filteredCities = filteredCities,
      )
    }.combine(authProvider.credentialsState) { state, authState ->
      state.copy(authState = authState)
    }.combine(accountDeletion) { state, deletion ->
      state.copy(accountDeletion = deletion)
    }.combine(accountSessionUiState) { state, session ->
      state.copy(
        authLoginInProgress = session.loginInProgress,
        authLoginError = session.loginError,
        authLogoutInProgress = session.logoutInProgress,
      )
    }.combine(permissionUiStatus) { state, permissions ->
      state.copy(
        locationPermissionStatus = permissions.location,
        notificationsPermissionStatus = permissions.notifications,
      )
    }.combine(usageDataCleared) { state, cleared ->
      state.copy(usageDataCleared = cleared)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        ProfileUiState(
          canSelectGoogleMapsInIos = canSelectGoogleMapsInIos,
          authConfigured = authConfigured,
          backendConfigured = backendConfigured,
          appVersion = appVersion,
        ),
    )

  init {
    settingsRepository.preferredMapApp
      .onEach { app ->
        if (!canSelectGoogleMapsInIos && app == PreferredMapApp.GoogleMaps) {
          settingsRepository.setPreferredMapApp(PreferredMapApp.AppleMaps)
        }
      }.launchIn(viewModelScope)
  }

  /** Re-checks platform location and notification permission after mount/resume. */
  fun refreshPermissions() {
    viewModelScope.launch {
      val locationGranted = permissionPrompter.hasLocationPermission()
      val notificationsGranted = localNotifier.hasPermission()
      permissionSnapshot.value =
        PermissionSnapshot(
          locationGranted = locationGranted,
          notificationsGranted = notificationsGranted,
        )
    }
  }

  /** Opens the platform app settings screen so denied permissions can be re-enabled. */
  fun onOpenAppSettings() {
    permissionPrompter.openAppSettings()
  }

  fun onSearchRadiusSelected(radius: Int) {
    viewModelScope.launch {
      settingsRepository.setSearchRadiusMeters(radius)
    }
  }

  fun onPreferredMapAppSelected(app: PreferredMapApp) {
    viewModelScope.launch {
      if (app == PreferredMapApp.GoogleMaps && !canSelectGoogleMapsInIos) {
        return@launch
      }
      settingsRepository.setPreferredMapApp(app)
    }
  }

  fun onThemePreferenceSelected(theme: ThemePreference) {
    viewModelScope.launch {
      settingsRepository.setThemePreference(theme)
    }
  }

  fun onCitySelected(city: City) {
    viewModelScope.launch {
      changeCityUseCase.execute(city = city)
    }
  }

  fun onCitySearchQueryChange(query: String) {
    citySearchQuery.update { query }
  }

  fun clearCitySearchQuery() {
    citySearchQuery.update { "" }
  }

  fun updateLatestAnswer(answer: String) {
    latestAnswer.update { answer }
  }

  fun setAssistantSuggestions(suggestions: List<AssistantAction>) {
    assistantSuggestions.update { suggestions }
  }

  fun setShortcutGuides(guides: List<ShortcutGuide>) {
    shortcutGuides.update { guides }
  }

  /**
   * Starts the interactive login from Profile. Without Auth0 configured the
   * action is a no-op so a local-only build never reports a technical error.
   */
  fun onLogin() {
    if (!authConfigured) return
    if (accountSessionUiState.value.loginInProgress) return
    accountSessionUiState.update { it.copy(loginInProgress = true, loginError = false) }
    viewModelScope.launch {
      val success =
        try {
          authProvider.login()
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Throwable) {
          false
        }
      accountSessionUiState.update { it.copy(loginInProgress = false, loginError = !success) }
    }
  }

  /** Closes the active session from Profile and clears any previous login error. */
  fun onLogout() {
    if (accountSessionUiState.value.logoutInProgress) return
    accountSessionUiState.update { it.copy(logoutInProgress = true, loginError = false) }
    viewModelScope.launch {
      try {
        authProvider.logout()
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Throwable) {
        // A logout failure must not crash the screen or leave the spinner stuck.
      }
      accountSessionUiState.update { it.copy(logoutInProgress = false) }
    }
  }

  fun onDismissAccountError() {
    accountSessionUiState.update { it.copy(loginError = false) }
  }

  /**
   * Deletes the signed-in account after the user confirmed it in Profile.
   *
   * Without an active session there is nothing to delete; the result dialog is
   * only shown for actual failures so the UI does not nag in anonymous mode.
   */
  fun onDeleteAccount() {
    if (accountDeletion.value == AccountDeletionUiState.Deleting) return
    viewModelScope.launch {
      accountDeletion.value = AccountDeletionUiState.Deleting
      accountDeletion.value =
        when (deleteAccountUseCase.execute()) {
          DeleteAccountResult.Deleted -> AccountDeletionUiState.Succeeded
          DeleteAccountResult.NotAuthenticated -> AccountDeletionUiState.Idle
          DeleteAccountResult.Failed -> AccountDeletionUiState.Failed
        }
    }
  }

  fun onDismissAccountDeletionResult() {
    accountDeletion.value = AccountDeletionUiState.Idle
  }

  /**
   * Deletes only the usage learned locally to suggest Casa/Trabajo. Favorites,
   * saved places and alerts are intentionally left untouched.
   */
  fun onClearUsageData() {
    viewModelScope.launch {
      homeWorkSuggestions.clear()
      usageDataCleared.value = true
    }
  }

  fun onDismissUsageDataCleared() {
    usageDataCleared.value = false
  }
}
