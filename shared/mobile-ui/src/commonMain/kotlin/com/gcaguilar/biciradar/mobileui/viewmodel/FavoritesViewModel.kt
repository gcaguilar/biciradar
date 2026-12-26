package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.FavoriteCategory
import com.gcaguilar.biciradar.core.FavoriteCategoryIds
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationHourlyPattern
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.core.backend.PatternsNotOfferedException
import com.gcaguilar.biciradar.core.findStationMatchingQuery
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestion
import com.gcaguilar.biciradar.core.suggestions.HomeWorkSuggestionRepository
import com.gcaguilar.biciradar.core.suggestions.SuggestedRole
import com.gcaguilar.biciradar.mobileui.usecases.FavoritePatternsUseCase
import com.gcaguilar.biciradar.mobileui.usecases.FavoritesManagementUseCase
import com.gcaguilar.biciradar.mobileui.usecases.RouteLaunchUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsUseCase
import com.gcaguilar.biciradar.mobileui.usecases.savedPlaceAlertsAccess
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A station the user opens habitually, offered as Casa or Trabajo. Computed and stored on device only. */
data class HomeWorkSuggestionUi(
  val station: Station,
  val role: SuggestedRole,
)

data class FavoritesUiState(
  val allStations: List<Station> = emptyList(),
  val favoriteStations: List<Station> = emptyList(),
  val favoriteIds: Set<String> = emptySet(),
  val homeStation: Station? = null,
  val workStation: Station? = null,
  val searchQuery: String = "",
  val assignmentCandidate: Station? = null,
  val savedPlaceAlertsCityId: String = City.ZARAGOZA.id,
  val savedPlaceAlertRules: List<SavedPlaceAlertRule> = emptyList(),
  val categories: List<FavoriteCategory> = emptyList(),
  val stationCategory: Map<String, String> = emptyMap(),
  val newCategoryName: String = "",
  val dataFreshness: DataFreshness = DataFreshness.Unavailable,
  val lastUpdatedEpoch: Long? = null,
  val stationsLoading: Boolean = false,
  val tripMode: TripMode = TripMode.Pedestrian,
  /** Whether alerts can be delivered; anything but Available means existing alerts are paused. */
  val savedPlaceAlertsAccess: SavedPlaceAlertsAccess = SavedPlaceAlertsAccess.Available,
  /** Dismissible suggestion to save a frequently opened station as Casa/Trabajo, or `null`. */
  val homeWorkSuggestion: HomeWorkSuggestionUi? = null,
  /** Hourly patterns by station id; only Casa/Trabajo stations are ever loaded. */
  val patterns: Map<String, List<StationHourlyPattern>> = emptyMap(),
  /** Whether usage patterns can exist for the selected city (supported and offered). */
  val supportsUsagePatterns: Boolean = false,
)

internal data class FavoritePatternsState(
  val patterns: Map<String, List<StationHourlyPattern>> = emptyMap(),
  val available: Boolean = false,
)

private const val PATTERN_TTL_MILLIS = 60 * 60 * 1000L

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class FavoritesViewModel(
  private val favoritesManagementUseCase: FavoritesManagementUseCase,
  private val savedPlaceAlertsUseCase: SavedPlaceAlertsUseCase,
  private val routeLaunchUseCase: RouteLaunchUseCase,
  private val savedPlaceAlertsAccessUseCase: SavedPlaceAlertsAccessUseCase,
  private val homeWorkSuggestions: HomeWorkSuggestionRepository,
  private val favoritePatternsUseCase: FavoritePatternsUseCase,
) : ViewModel() {
  private val searchQuery = MutableStateFlow("")
  private val newCategoryName = MutableStateFlow("")
  private val cityRulesState: StateFlow<FavoritesCityRulesState> =
    combine(
      favoritesManagementUseCase.selectedCity,
      savedPlaceAlertsUseCase.rules,
    ) { selectedCity, alertRules ->
      FavoritesCityRulesState(
        selectedCity = selectedCity,
        savedPlaceAlertRules = alertRules,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        FavoritesCityRulesState(
          selectedCity = favoritesManagementUseCase.selectedCity.value,
          savedPlaceAlertRules = savedPlaceAlertsUseCase.rules.value,
        ),
    )

  private val relationBaseState: StateFlow<FavoritesRelationState> =
    combine(
      favoritesManagementUseCase.stationsState,
      favoritesManagementUseCase.favoriteIds,
      favoritesManagementUseCase.homeStationId,
      favoritesManagementUseCase.workStationId,
      cityRulesState,
    ) { stationsState, favoriteIds, homeStationId, workStationId, cityRulesState ->
      FavoritesRelationState(
        stations = stationsState.stations,
        favoriteIds = favoriteIds,
        favoriteStations =
          visibleFavoriteStations(
            stations = stationsState.stations,
            favoriteIds = favoriteIds,
            homeStationId = homeStationId,
            workStationId = workStationId,
          ),
        homeStationId = homeStationId,
        workStationId = workStationId,
        categories = emptyList(),
        stationCategory = emptyMap(),
        selectedCity = cityRulesState.selectedCity,
        savedPlaceAlertRules = cityRulesState.savedPlaceAlertRules,
        dataFreshness = stationsState.freshness,
        lastUpdatedEpoch = stationsState.lastUpdatedEpoch,
        stationsLoading = stationsState.isLoading,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        buildRelationState(
          stations = favoritesManagementUseCase.stationsState.value.stations,
          favoriteIds = favoritesManagementUseCase.favoriteIds.value,
          homeStationId = favoritesManagementUseCase.homeStationId.value,
          workStationId = favoritesManagementUseCase.workStationId.value,
          categories = emptyList(),
          stationCategory = emptyMap(),
          cityRulesState = cityRulesState.value,
          dataFreshness = favoritesManagementUseCase.stationsState.value.freshness,
          lastUpdatedEpoch = favoritesManagementUseCase.stationsState.value.lastUpdatedEpoch,
          stationsLoading = favoritesManagementUseCase.stationsState.value.isLoading,
        ),
    )

  private val relationState: StateFlow<FavoritesRelationState> =
    combine(
      relationBaseState,
      favoritesManagementUseCase.categories,
      favoritesManagementUseCase.stationCategory,
    ) { base, categories, stationCategory ->
      base.copy(categories = categories, stationCategory = stationCategory)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        buildRelationState(
          stations = favoritesManagementUseCase.stationsState.value.stations,
          favoriteIds = favoritesManagementUseCase.favoriteIds.value,
          homeStationId = favoritesManagementUseCase.homeStationId.value,
          workStationId = favoritesManagementUseCase.workStationId.value,
          categories = favoritesManagementUseCase.categories.value,
          stationCategory = favoritesManagementUseCase.stationCategory.value,
          cityRulesState = cityRulesState.value,
          dataFreshness = favoritesManagementUseCase.stationsState.value.freshness,
          lastUpdatedEpoch = favoritesManagementUseCase.stationsState.value.lastUpdatedEpoch,
          stationsLoading = favoritesManagementUseCase.stationsState.value.isLoading,
        ),
    )

  private val baseUiState: StateFlow<FavoritesUiState> =
    combine(
      relationState,
      searchQuery,
      newCategoryName,
      favoritesManagementUseCase.tripMode,
      savedPlaceAlertsAccessUseCase.authState,
    ) { relation, query, categoryName, tripMode, authState ->
      relation.toUiState(query, categoryName, tripMode, currentAccess(authState))
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        relationState.value.toUiState(
          searchQuery.value,
          newCategoryName.value,
          favoritesManagementUseCase.tripMode.value,
          savedPlaceAlertsAccessUseCase.currentAccess(),
        ),
    )

  private val suggestionState: StateFlow<HomeWorkSuggestion?> =
    homeWorkSuggestions
      .observeSuggestion()
      .stateIn(scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = null)

  private val patternState = MutableStateFlow(FavoritePatternsState())
  private val patternRefresh = MutableStateFlow(PatternRefreshRequest())
  private val patternCache = mutableMapOf<String, CachedPatterns>()
  private var patternsCityId: String? = null
  private var patternsOffered = true

  val uiState: StateFlow<FavoritesUiState> =
    combine(baseUiState, suggestionState, patternState) { base, suggestion, patterns ->
      base.withSuggestion(suggestion).withPatterns(patterns)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = baseUiState.value.withSuggestion(suggestionState.value).withPatterns(patternState.value),
    )

  init {
    observeHomeWorkPatterns()
  }

  private fun FavoritesUiState.withPatterns(state: FavoritePatternsState): FavoritesUiState =
    copy(patterns = state.patterns, supportsUsagePatterns = state.available)

  /** Loads patterns for Casa/Trabajo only (at most two stations), cached per city with a TTL. */
  private fun observeHomeWorkPatterns() {
    viewModelScope.launch {
      var appliedRefreshVersion = 0
      combine(
        favoritesManagementUseCase.selectedCity,
        favoritesManagementUseCase.homeStationId,
        favoritesManagementUseCase.workStationId,
        patternRefresh,
      ) { city, homeId, workId, refresh ->
        PatternObservation(
          city = city,
          ids = listOfNotNull(homeId, workId).distinct(),
          refresh = refresh,
        )
      }.collectLatest { observation ->
        val forceRefresh =
          observation.refresh.force && observation.refresh.version > appliedRefreshVersion
        syncPatterns(observation.city, observation.ids, forceRefresh)
        if (forceRefresh) appliedRefreshVersion = observation.refresh.version
      }
    }
  }

  private suspend fun syncPatterns(
    city: City,
    ids: List<String>,
    forceRefresh: Boolean,
  ) {
    if (city.id != patternsCityId) {
      patternsCityId = city.id
      patternCache.clear()
      patternsOffered = true
    }
    if (!favoritePatternsUseCase.supportsUsagePatterns(city)) {
      patternState.value = FavoritePatternsState()
      return
    }
    val now = favoritePatternsUseCase.nowMillis()
    val missing =
      if (forceRefresh) {
        ids
      } else {
        ids.filter { id -> patternCache[id]?.let { now - it.fetchedAt >= PATTERN_TTL_MILLIS } != false }
      }
    if (missing.isNotEmpty() && patternsOffered) {
      val results =
        coroutineScope {
          missing
            .map { id -> async { id to fetchPatternsOrNull(city.id, id) } }
            .awaitAll()
        }
      val fetchedAt = favoritePatternsUseCase.nowMillis()
      results.forEach { (id, patterns) ->
        if (patterns != null) patternCache[id] = CachedPatterns(fetchedAt, patterns)
      }
    }
    patternState.value =
      FavoritePatternsState(
        patterns = ids.mapNotNull { id -> patternCache[id]?.let { id to it.patterns } }.toMap(),
        available = patternsOffered,
      )
  }

  private suspend fun fetchPatternsOrNull(
    cityId: String,
    stationId: String,
  ): List<StationHourlyPattern>? =
    try {
      favoritePatternsUseCase.fetchPatterns(cityId, stationId)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: PatternsNotOfferedException) {
      patternsOffered = false
      null
    } catch (_: Exception) {
      null
    }

  private fun FavoritesUiState.withSuggestion(suggestion: HomeWorkSuggestion?): FavoritesUiState =
    copy(
      homeWorkSuggestion =
        suggestion?.let { s ->
          allStations.find { it.id == s.stationId }?.let { HomeWorkSuggestionUi(it, s.role) }
        },
    )

  /** Saves the suggested station as Casa/Trabajo through the regular assignment path. */
  fun onAcceptHomeWorkSuggestion() {
    val suggestion = uiState.value.homeWorkSuggestion ?: return
    viewModelScope.launch {
      when (suggestion.role) {
        SuggestedRole.Home -> favoritesManagementUseCase.setHomeStationId(suggestion.station.id)
        SuggestedRole.Work -> favoritesManagementUseCase.setWorkStationId(suggestion.station.id)
      }
    }
  }

  /** "Ahora no": never suggest this station for this role again. */
  fun onDismissHomeWorkSuggestion() {
    val suggestion = uiState.value.homeWorkSuggestion ?: return
    viewModelScope.launch {
      homeWorkSuggestions.dismiss(HomeWorkSuggestion(suggestion.station.id, suggestion.role))
    }
  }

  fun onSearchQueryChange(query: String) {
    searchQuery.update { query }
  }

  fun onRefresh() {
    patternRefresh.update { it.copy(version = it.version + 1, force = true) }
    viewModelScope.launch {
      favoritesManagementUseCase.forceRefresh()
    }
  }

  fun onNewCategoryNameChange(name: String) {
    newCategoryName.update { name }
  }

  fun onAssignHomeStation(station: Station) {
    viewModelScope.launch {
      favoritesManagementUseCase.setHomeStationId(station.id)
    }
  }

  fun onAssignWorkStation(station: Station) {
    viewModelScope.launch {
      favoritesManagementUseCase.setWorkStationId(station.id)
    }
  }

  fun onClearHomeStation() {
    viewModelScope.launch {
      if (homeStationId() == null) return@launch
      favoritesManagementUseCase.setHomeStationId(null)
    }
  }

  fun onClearWorkStation() {
    viewModelScope.launch {
      if (workStationId() == null) return@launch
      favoritesManagementUseCase.setWorkStationId(null)
    }
  }

  fun onRemoveFavorite(station: Station) {
    viewModelScope.launch {
      favoritesManagementUseCase.assignStationToCategory(station.id, null)
    }
  }

  fun onToggleFavorite(station: Station) {
    viewModelScope.launch {
      favoritesManagementUseCase.toggleFavorite(station.id)
    }
  }

  fun onCreateCustomCategory(label: String) {
    viewModelScope.launch {
      val id = "custom:${label.lowercase().replace("\\s+".toRegex(), "_")}:${kotlin.random.Random.nextInt(1_000_000)}"
      favoritesManagementUseCase.upsertCategory(id = id, label = label, isSystem = false)
      newCategoryName.update { "" }
    }
  }

  fun onAssignCandidateToCategory(categoryId: String) {
    val station = uiState.value.assignmentCandidate ?: return
    viewModelScope.launch {
      favoritesManagementUseCase.assignStationToCategory(station.id, categoryId)
    }
  }

  fun onAssignStationToCategory(
    station: Station,
    categoryId: String,
  ) {
    viewModelScope.launch {
      favoritesManagementUseCase.assignStationToCategory(station.id, categoryId)
    }
  }

  fun onRemoveCustomCategory(categoryId: String) {
    viewModelScope.launch {
      favoritesManagementUseCase.removeCategory(categoryId)
    }
  }

  fun onClearCategoryAssignment(categoryId: String) {
    viewModelScope.launch {
      when (categoryId) {
        FavoriteCategoryIds.HOME -> {
          favoritesManagementUseCase.setHomeStationId(null)
        }

        FavoriteCategoryIds.WORK -> {
          favoritesManagementUseCase.setWorkStationId(null)
        }

        else -> {
          uiState.value.stationCategory
            .filterValues { it == categoryId }
            .keys
            .forEach { stationId ->
              favoritesManagementUseCase.assignStationToCategory(stationId, null)
            }
        }
      }
    }
  }

  fun onQuickRoute(station: Station) {
    routeLaunchUseCase.launchRoute(station)
    viewModelScope.launch { homeWorkSuggestions.recordStationOpened(station.id) }
  }

  fun onUpsertSavedPlaceAlert(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
  ) {
    // Without an account the backend never delivers the alert: do not store it as if it were active.
    if (savedPlaceAlertsAccessUseCase.currentAccess() != SavedPlaceAlertsAccess.Available) return
    viewModelScope.launch {
      savedPlaceAlertsUseCase.upsertRule(target, condition)
    }
  }

  fun onSetStationAlertEnabled(
    ruleId: String,
    enabled: Boolean,
  ) {
    viewModelScope.launch { savedPlaceAlertsUseCase.setRuleEnabled(ruleId, enabled) }
  }

  fun onSignIn() {
    viewModelScope.launch { savedPlaceAlertsAccessUseCase.login() }
  }

  private fun currentAccess(authState: com.gcaguilar.biciradar.core.auth.AuthState): SavedPlaceAlertsAccess =
    savedPlaceAlertsAccess(authState, savedPlaceAlertsAccessUseCase.isBackendConfigured)

  fun onRemoveSavedPlaceAlertForTarget(target: SavedPlaceAlertTarget) {
    viewModelScope.launch {
      savedPlaceAlertsUseCase.removeRuleForTarget(target)
    }
  }

  private fun buildRelationState(
    stations: List<Station>,
    favoriteIds: Set<String>,
    homeStationId: String?,
    workStationId: String?,
    categories: List<FavoriteCategory>,
    stationCategory: Map<String, String>,
    cityRulesState: FavoritesCityRulesState,
    dataFreshness: DataFreshness,
    lastUpdatedEpoch: Long?,
    stationsLoading: Boolean,
  ): FavoritesRelationState =
    FavoritesRelationState(
      stations = stations,
      favoriteIds = favoriteIds,
      favoriteStations =
        visibleFavoriteStations(
          stations = stations,
          favoriteIds = favoriteIds,
          homeStationId = homeStationId,
          workStationId = workStationId,
        ),
      homeStationId = homeStationId,
      workStationId = workStationId,
      categories = categories,
      stationCategory = stationCategory,
      selectedCity = cityRulesState.selectedCity,
      savedPlaceAlertRules = cityRulesState.savedPlaceAlertRules,
      dataFreshness = dataFreshness,
      lastUpdatedEpoch = lastUpdatedEpoch,
      stationsLoading = stationsLoading,
    )

  private fun FavoritesRelationState.toUiState(
    query: String,
    categoryName: String,
    tripMode: TripMode,
    access: SavedPlaceAlertsAccess,
  ): FavoritesUiState =
    FavoritesUiState(
      allStations = stations,
      favoriteStations = favoriteStations,
      favoriteIds = favoriteIds,
      homeStation = stations.find { it.id == homeStationId },
      workStation = stations.find { it.id == workStationId },
      searchQuery = query,
      assignmentCandidate =
        query
          .takeIf { it.isNotBlank() }
          ?.let { findStationMatchingQuery(stations, it) },
      savedPlaceAlertsCityId = selectedCity.id,
      savedPlaceAlertRules = savedPlaceAlertRules,
      categories = categories,
      stationCategory = stationCategory,
      newCategoryName = categoryName,
      dataFreshness = dataFreshness,
      lastUpdatedEpoch = lastUpdatedEpoch,
      stationsLoading = stationsLoading,
      tripMode = tripMode,
      savedPlaceAlertsAccess = access,
    )

  private fun homeStationId(): String? = favoritesManagementUseCase.homeStationId.value

  private fun workStationId(): String? = favoritesManagementUseCase.workStationId.value
}

private data class PatternRefreshRequest(
  val version: Int = 0,
  val force: Boolean = false,
)

private data class PatternObservation(
  val city: City,
  val ids: List<String>,
  val refresh: PatternRefreshRequest,
)

private class CachedPatterns(
  val fetchedAt: Long,
  val patterns: List<StationHourlyPattern>,
)

internal data class FavoritesRelationState(
  val stations: List<Station>,
  val favoriteIds: Set<String>,
  val favoriteStations: List<Station>,
  val homeStationId: String?,
  val workStationId: String?,
  val categories: List<FavoriteCategory>,
  val stationCategory: Map<String, String>,
  val selectedCity: City,
  val savedPlaceAlertRules: List<SavedPlaceAlertRule>,
  val dataFreshness: DataFreshness,
  val lastUpdatedEpoch: Long?,
  val stationsLoading: Boolean,
)

internal data class FavoritesCityRulesState(
  val selectedCity: City,
  val savedPlaceAlertRules: List<SavedPlaceAlertRule>,
)
