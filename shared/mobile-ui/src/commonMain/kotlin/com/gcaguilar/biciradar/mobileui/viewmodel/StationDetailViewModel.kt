package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationHourlyPattern
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.backend.PatternsNotOfferedException
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestionRepository
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.StationDetailUseCase
import com.gcaguilar.biciradar.mobileui.usecases.savedPlaceAlertsAccess
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StationDetailUiState(
  val station: Station? = null,
  val userLocation: GeoPoint? = null,
  val dataFreshness: DataFreshness = DataFreshness.Unavailable,
  val lastUpdatedEpoch: Long? = null,
  val stationsLoading: Boolean = false,
  val isFavorite: Boolean = false,
  val isHomeStation: Boolean = false,
  val isWorkStation: Boolean = false,
  val supportsUsagePatterns: Boolean = false,
  val savedPlaceAlertsCityId: String = City.ZARAGOZA.id,
  val savedPlaceAlertRules: List<SavedPlaceAlertRule> = emptyList(),
  val patterns: List<StationHourlyPattern> = emptyList(),
  val patternsLoading: Boolean = true,
  val patternsError: Boolean = false,
  /** Per-station update time, falling back to the global state timestamp. */
  val stationUpdatedAtEpoch: Long? = null,
  /** Whether alerts can be delivered; anything but Available means existing alerts are paused. */
  val savedPlaceAlertsAccess: SavedPlaceAlertsAccess = SavedPlaceAlertsAccess.Available,
)

@AssistedInject
class StationDetailViewModel(
  private val stationDetailUseCase: StationDetailUseCase,
  private val stationsRepository: StationsRepository,
  private val savedPlaceAlertsAccessUseCase: SavedPlaceAlertsAccessUseCase,
  private val homeWorkSuggestions: HomeWorkSuggestionRepository,
  @Assisted private val stationId: String,
) : ViewModel() {
  @AssistedFactory
  @ManualViewModelAssistedFactoryKey
  @ContributesIntoMap(AppScope::class)
  interface Factory : ManualViewModelAssistedFactory {
    fun create(stationId: String): StationDetailViewModel
  }

  private val effectiveStationsState: StateFlow<StationsState> = stationsRepository.state
  private val patternState = MutableStateFlow(PatternState())
  private val cityRulesState: StateFlow<StationDetailCityRulesState> =
    combine(
      stationDetailUseCase.selectedCity,
      stationDetailUseCase.alertRules,
    ) { selectedCity, alertRules ->
      StationDetailCityRulesState(
        selectedCity = selectedCity,
        savedPlaceAlertRules = alertRules,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        StationDetailCityRulesState(
          selectedCity = stationDetailUseCase.selectedCity.value,
          savedPlaceAlertRules = stationDetailUseCase.alertRules.value,
        ),
    )

  private val relationState: StateFlow<StationDetailRelationState> =
    combine(
      stationDetailUseCase.favoriteIds,
      stationDetailUseCase.homeStationId,
      stationDetailUseCase.workStationId,
      cityRulesState,
    ) { favoriteIds, homeStationId, workStationId, cityRulesState ->
      StationDetailRelationState(
        isFavorite = stationId in favoriteIds,
        isHomeStation = homeStationId == stationId,
        isWorkStation = workStationId == stationId,
        supportsUsagePatterns = stationDetailUseCase.supportsUsagePatterns(cityRulesState.selectedCity),
        savedPlaceAlertsCityId = cityRulesState.selectedCity.id,
        savedPlaceAlertRules = cityRulesState.savedPlaceAlertRules,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        buildRelationState(
          favoriteIds = stationDetailUseCase.favoriteIds.value,
          homeStationId = stationDetailUseCase.homeStationId.value,
          workStationId = stationDetailUseCase.workStationId.value,
          cityRulesState = cityRulesState.value,
        ),
    )

  val uiState: StateFlow<StationDetailUiState> =
    combine(
      relationState,
      patternState,
      effectiveStationsState,
      savedPlaceAlertsAccessUseCase.authState,
    ) { relation, patterns, stationsState, authState ->
      relation.toUiState(
        patterns,
        stationsState,
        savedPlaceAlertsAccess(authState, savedPlaceAlertsAccessUseCase.isBackendConfigured),
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        relationState.value.toUiState(
          patternState.value,
          effectiveStationsState.value,
          savedPlaceAlertsAccessUseCase.currentAccess(),
        ),
    )

  init {
    refreshPatterns()
    // Local-only usage counter that feeds the Casa/Trabajo suggestion.
    viewModelScope.launch { homeWorkSuggestions.recordStationOpened(stationId) }
  }

  fun refreshPatterns() {
    viewModelScope.launch {
      patternState.update { it.copy(loading = true, error = false) }
      val result = stationDetailUseCase.fetchStationPatterns(stationId)
      val failure = result.exceptionOrNull()
      if (failure is PatternsNotOfferedException) {
        // The backend has no history for this city: hide the card instead of
        // showing an empty state that will never fill.
        patternState.update { it.copy(patterns = emptyList(), loading = false, error = false, offered = false) }
        return@launch
      }
      val patterns = result.getOrNull()
      patternState.update {
        it.copy(
          patterns = patterns.orEmpty(),
          loading = false,
          error = patterns == null,
          offered = true,
        )
      }
    }
  }

  fun onRefresh() {
    viewModelScope.launch { stationsRepository.forceRefresh() }
  }

  fun onToggleFavorite() {
    viewModelScope.launch {
      stationDetailUseCase.toggleFavorite(stationId)
    }
  }

  fun onToggleHome() {
    viewModelScope.launch {
      stationDetailUseCase.toggleHomeStation(stationId)
    }
  }

  fun onToggleWork() {
    viewModelScope.launch {
      stationDetailUseCase.toggleWorkStation(stationId)
    }
  }

  fun onRoute(station: Station) {
    stationDetailUseCase.launchRoute(station)
    viewModelScope.launch { homeWorkSuggestions.recordStationOpened(station.id) }
  }

  fun onUpsertSavedPlaceAlert(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
  ) {
    // Without an account the backend never delivers the alert: do not store it as if it were active.
    if (savedPlaceAlertsAccessUseCase.currentAccess() != SavedPlaceAlertsAccess.Available) return
    viewModelScope.launch {
      stationDetailUseCase.upsertAlertRule(target, condition)
    }
  }

  val alertsLoginState: StateFlow<SavedPlaceAlertsLoginState> get() = savedPlaceAlertsAccessUseCase.loginState

  fun onSignInDismissed() = savedPlaceAlertsAccessUseCase.clearLoginError()

  fun onSignIn() {
    viewModelScope.launch { savedPlaceAlertsAccessUseCase.login() }
  }

  fun onRemoveSavedPlaceAlertForTarget(target: SavedPlaceAlertTarget) {
    viewModelScope.launch {
      stationDetailUseCase.removeAlertRuleForTarget(target)
    }
  }

  private fun buildRelationState(
    favoriteIds: Set<String>,
    homeStationId: String?,
    workStationId: String?,
    cityRulesState: StationDetailCityRulesState,
  ): StationDetailRelationState =
    StationDetailRelationState(
      isFavorite = stationId in favoriteIds,
      isHomeStation = homeStationId == stationId,
      isWorkStation = workStationId == stationId,
      supportsUsagePatterns = stationDetailUseCase.supportsUsagePatterns(cityRulesState.selectedCity),
      savedPlaceAlertsCityId = cityRulesState.selectedCity.id,
      savedPlaceAlertRules = cityRulesState.savedPlaceAlertRules,
    )

  private fun StationDetailRelationState.toUiState(
    patternsState: PatternState,
    stationsState: com.gcaguilar.biciradar.core.StationsState,
    access: SavedPlaceAlertsAccess,
  ): StationDetailUiState {
    val station = stationsState.stations.firstOrNull { it.id == stationId }
    return StationDetailUiState(
      station = station,
      userLocation = stationsState.userLocation,
      dataFreshness = stationsState.freshness,
      lastUpdatedEpoch = stationsState.lastUpdatedEpoch,
      stationsLoading = stationsState.isLoading,
      isFavorite = isFavorite,
      isHomeStation = isHomeStation,
      isWorkStation = isWorkStation,
      supportsUsagePatterns = supportsUsagePatterns && patternsState.offered,
      savedPlaceAlertsCityId = savedPlaceAlertsCityId,
      savedPlaceAlertRules = savedPlaceAlertRules,
      patterns = patternsState.patterns,
      patternsLoading = patternsState.loading,
      patternsError = patternsState.error,
      stationUpdatedAtEpoch = station?.updatedAtEpoch ?: stationsState.lastUpdatedEpoch,
      savedPlaceAlertsAccess = access,
    )
  }
}

internal data class PatternState(
  val patterns: List<StationHourlyPattern> = emptyList(),
  val loading: Boolean = true,
  val error: Boolean = false,
  /** False when the backend reported that this city has no usage history. */
  val offered: Boolean = true,
)

internal data class StationDetailRelationState(
  val isFavorite: Boolean,
  val isHomeStation: Boolean,
  val isWorkStation: Boolean,
  val supportsUsagePatterns: Boolean,
  val savedPlaceAlertsCityId: String,
  val savedPlaceAlertRules: List<SavedPlaceAlertRule>,
)

internal data class StationDetailCityRulesState(
  val selectedCity: City,
  val savedPlaceAlertRules: List<SavedPlaceAlertRule>,
)
