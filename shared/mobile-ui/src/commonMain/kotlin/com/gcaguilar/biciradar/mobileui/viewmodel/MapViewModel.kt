package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.DEFAULT_SEARCH_RADIUS_METERS
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.NearbyStationSelection
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.SavedPlaceAlertsRepository
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.core.filterStationsByQuery
import com.gcaguilar.biciradar.core.launchForTripMode
import com.gcaguilar.biciradar.core.selectNearbyStationForTripMode
import com.gcaguilar.biciradar.mobileui.MapFilter
import com.gcaguilar.biciradar.mobileui.applyMapFilters
import com.gcaguilar.biciradar.mobileui.availableMapFilters
import com.gcaguilar.biciradar.mobileui.defaultAvailabilityMapFilterForTripMode
import com.gcaguilar.biciradar.mobileui.sanitizeActiveMapFilters
import com.gcaguilar.biciradar.mobileui.stationAvailabilityFilters
import com.gcaguilar.biciradar.mobileui.toggleMapFilterSelection
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class MapUiState(
  val stations: List<Station> = emptyList(),
  val favoriteIds: Set<String> = emptySet(),
  val loading: Boolean = false,
  val errorMessage: String? = null,
  val dataFreshness: DataFreshness = DataFreshness.Unavailable,
  val lastUpdatedEpoch: Long? = null,
  val nearestSelection: NearbyStationSelection =
    NearbyStationSelection(
      withinRadiusStation = null,
      fallbackStation = null,
      radiusMeters = DEFAULT_SEARCH_RADIUS_METERS,
    ),
  val searchQuery: String = "",
  val searchRadiusMeters: Int = DEFAULT_SEARCH_RADIUS_METERS,
  val userLocation: GeoPoint? = null,
  val availableFilters: Set<MapFilter> = emptySet(),
  val persistedActiveFilters: Set<MapFilter> = emptySet(),
  /** Explicit filters plus the trip mode's recommended availability filter, if none is explicit. */
  val activeFilters: Set<MapFilter> = emptySet(),
  val tripMode: TripMode = TripMode.Pedestrian,
  val selectedMapStation: Station? = null,
  val selectedMapStationId: String? = null,
  val hasExplicitMapSelection: Boolean = false,
  val isShowingNearestSelection: Boolean = false,
  val isShowingNearestFallback: Boolean = false,
  val isCardDismissed: Boolean = false,
  val recenterRequestToken: Int = 0,
  /** Number of alerts per station id, for the marker on the selected-station card. */
  val alertCountByStationId: Map<String, Int> = emptyMap(),
)

private data class MapMutableState(
  val searchQuery: String = "",
  val persistedActiveFilters: Set<MapFilter> = emptySet(),
  /** True once the user explicitly toggled an availability filter in this session. */
  val hasExplicitAvailabilityFilter: Boolean = false,
  val selectedMapStationId: String? = null,
  val hasExplicitMapSelection: Boolean = false,
  val isCardDismissed: Boolean = false,
  val recenterRequestToken: Int = 0,
)

private data class DerivedMapInputs(
  val stationsState: StationsState,
  val favoriteIds: Set<String>,
  val searchRadiusMeters: Int,
  val state: MapMutableState,
)

private data class ResolvedMapSelection(
  val selectedId: String?,
  val selectedStation: Station?,
  val hasExplicitSelection: Boolean,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
@OptIn(ExperimentalCoroutinesApi::class)
internal class MapViewModel(
  private val settingsRepository: SettingsRepository,
  private val stationsRepository: StationsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val routeLauncher: RouteLauncher,
  private val savedPlaceAlertsRepository: SavedPlaceAlertsRepository,
) : ViewModel() {
  private val mutableState = MutableStateFlow(MapMutableState())

  // Internal flows — populated either from repos (production) or via push methods (tests/external)
  private val stationsStateInternal = MutableStateFlow(StationsState())
  private val favoriteIdsInternal = MutableStateFlow(emptySet<String>())
  private val alertCountsInternal = MutableStateFlow(emptyMap<String, Int>())

  private val searchPreferences: Flow<Pair<Int, TripMode>> =
    combine(
      settingsRepository.searchRadiusMeters,
      settingsRepository.tripMode,
    ) { radius, mode -> radius to mode }

  val uiState: StateFlow<MapUiState> =
    combine(
      stationsStateInternal,
      favoriteIdsInternal,
      searchPreferences,
      mutableState,
      alertCountsInternal,
    ) { stationsState, favoriteIds, (searchRadiusMeters, tripMode), state, alertCounts ->
      buildUiState(
        stationsState = stationsState,
        favoriteIds = favoriteIds,
        searchRadiusMeters = searchRadiusMeters,
        tripMode = tripMode,
        state = state,
      ).copy(alertCountByStationId = alertCounts)
    }.stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      MapUiState(),
    )

  init {
    // Forward from repos (production path)
    stationsRepository.state
      .onEach { stationsStateInternal.value = it }
      .launchIn(viewModelScope)
    favoritesRepository.favoriteIds
      .onEach { favoriteIdsInternal.value = it }
      .launchIn(viewModelScope)
    savedPlaceAlertsRepository.rules
      .onEach { rules -> alertCountsInternal.value = rules.groupingBy { it.target.stationId }.eachCount() }
      .launchIn(viewModelScope)

    viewModelScope.launch {
      settingsRepository.bootstrap()
      val persistedFilters =
        settingsRepository
          .persistedMapFilterNames()
          .mapNotNull { name -> MapFilter.entries.firstOrNull { it.name == name } }
          .toSet()
      mutableState.update { it.copy(persistedActiveFilters = persistedFilters) }
    }

    combine(
      stationsStateInternal,
      favoriteIdsInternal,
      settingsRepository.searchRadiusMeters,
      mutableState,
    ) { stationsState, favoriteIds, searchRadiusMeters, state ->
      DerivedMapInputs(
        stationsState = stationsState,
        favoriteIds = favoriteIds,
        searchRadiusMeters = searchRadiusMeters,
        state = state,
      )
    }.onEach(::reconcileDerivedState)
      .launchIn(viewModelScope)
  }

  // --- Push methods (used externally, e.g. from BiziNavHost, or in tests) ---

  fun onStationsChanged(stations: List<Station>) {
    stationsStateInternal.update { it.copy(stations = stations) }
  }

  fun onFavoriteIdsChanged(ids: Set<String>) {
    favoriteIdsInternal.value = ids
  }

  fun onAvailableFiltersChanged(availableFilters: Set<MapFilter>) {
    val current = mutableState.value.persistedActiveFilters
    val sanitized = sanitizeActiveMapFilters(current, availableFilters)
    if (sanitized != current) {
      val hasExplicitAvailability = stationAvailabilityFilters(sanitized).isNotEmpty()
      mutableState.update {
        it.copy(
          persistedActiveFilters = sanitized,
          hasExplicitAvailabilityFilter = it.hasExplicitAvailabilityFilter || hasExplicitAvailability,
        )
      }
      persistFilters(sanitized)
    }
  }

  fun reconcileSelection(
    mapStations: List<Station>,
    nearestSelection: NearbyStationSelection,
    searchQuery: String,
  ) {
    val selection =
      resolveSelection(
        mapStations = mapStations,
        nearestSelection = nearestSelection,
        searchQuery = searchQuery,
        requestedSelectedId = mutableState.value.selectedMapStationId,
        requestedExplicitSelection = mutableState.value.hasExplicitMapSelection,
      )
    mutableState.update {
      it.copy(
        selectedMapStationId = selection.selectedId,
        hasExplicitMapSelection = selection.hasExplicitSelection,
        isCardDismissed = false,
      )
    }
  }

  // --- Filter / UI methods ---

  fun onSearchQueryChange(query: String) {
    mutableState.update { it.copy(searchQuery = query) }
  }

  fun onPersistedMapFiltersChanged(filters: Set<MapFilter>) {
    mutableState.update {
      it.copy(
        persistedActiveFilters = filters,
        hasExplicitAvailabilityFilter = stationAvailabilityFilters(filters).isNotEmpty(),
      )
    }
    persistFilters(filters)
  }

  fun onToggleFilter(
    filter: MapFilter,
    availableFilters: Set<MapFilter>,
  ) {
    val currentEffective =
      effectiveMapFilters(
        persistedFilters = mutableState.value.persistedActiveFilters,
        availableFilters = availableFilters,
        tripMode = settingsRepository.tripMode.value,
        hasExplicitAvailabilityFilter = mutableState.value.hasExplicitAvailabilityFilter,
      )
    val toggled = toggleMapFilterSelection(currentEffective, filter)
    val next = sanitizeActiveMapFilters(toggled, availableFilters)
    mutableState.update {
      it.copy(
        persistedActiveFilters = next,
        hasExplicitAvailabilityFilter = true,
      )
    }
    persistFilters(next)
  }

  fun onTripModeChanged(mode: TripMode) {
    viewModelScope.launch {
      settingsRepository.setTripMode(mode)
    }
  }

  fun onStationSelected(stationId: String) {
    mutableState.update {
      it.copy(
        selectedMapStationId = stationId,
        hasExplicitMapSelection = true,
        isCardDismissed = false,
      )
    }
  }

  fun onStationCardDismissed() {
    mutableState.update { it.copy(isCardDismissed = true) }
  }

  fun onRecenterRequested() {
    mutableState.update {
      it.copy(
        recenterRequestToken = it.recenterRequestToken + 1,
        isCardDismissed = false,
      )
    }
  }

  fun onRefresh() {
    viewModelScope.launch { stationsRepository.forceRefresh() }
  }

  fun onRetry() {
    viewModelScope.launch { stationsRepository.loadIfNeeded() }
  }

  fun onFavoriteToggle(station: Station) {
    viewModelScope.launch { favoritesRepository.toggle(station.id) }
  }

  fun onQuickRoute(station: Station) {
    routeLauncher.launchForTripMode(station, settingsRepository.tripMode.value)
  }

  private fun buildUiState(
    stationsState: StationsState,
    favoriteIds: Set<String>,
    searchRadiusMeters: Int,
    tripMode: TripMode,
    state: MapMutableState,
  ): MapUiState {
    val filteredStations = filterStationsByQuery(stationsState.stations, state.searchQuery)
    val availableFilters = availableMapFilters(filteredStations)
    val persistedActiveFilters = sanitizeActiveMapFilters(state.persistedActiveFilters, availableFilters)
    val activeFilters =
      effectiveMapFilters(
        persistedFilters = persistedActiveFilters,
        availableFilters = availableFilters,
        tripMode = tripMode,
        hasExplicitAvailabilityFilter = state.hasExplicitAvailabilityFilter,
      )
    val mapStations = applyMapFilters(filteredStations, activeFilters)
    val nearestSelection = selectNearbyStationForTripMode(stationsState.stations, searchRadiusMeters, tripMode)
    // Trust mutableState directly — explicit reconciliation is done via reconcileSelection().
    val selectedStation = state.selectedMapStationId?.let { id -> mapStations.firstOrNull { it.id == id } }

    return MapUiState(
      stations = mapStations,
      favoriteIds = favoriteIds,
      loading = stationsState.isLoading,
      errorMessage = stationsState.errorMessage,
      dataFreshness = stationsState.freshness,
      lastUpdatedEpoch = stationsState.lastUpdatedEpoch,
      nearestSelection = nearestSelection,
      searchQuery = state.searchQuery,
      searchRadiusMeters = searchRadiusMeters,
      userLocation = stationsState.userLocation,
      availableFilters = availableFilters,
      persistedActiveFilters = persistedActiveFilters,
      activeFilters = activeFilters,
      tripMode = tripMode,
      selectedMapStation = selectedStation,
      selectedMapStationId = state.selectedMapStationId,
      hasExplicitMapSelection = state.hasExplicitMapSelection,
      isShowingNearestSelection =
        !state.hasExplicitMapSelection && state.selectedMapStationId == nearestSelection.highlightedStation?.id,
      isShowingNearestFallback =
        state.selectedMapStationId == nearestSelection.highlightedStation?.id && nearestSelection.usesFallback,
      isCardDismissed = state.isCardDismissed,
      recenterRequestToken = state.recenterRequestToken,
    )
  }

  private fun reconcileDerivedState(inputs: DerivedMapInputs) {
    val filteredStations = filterStationsByQuery(inputs.stationsState.stations, inputs.state.searchQuery)
    val availableFilters = availableMapFilters(filteredStations)
    val sanitizedFilters = sanitizeActiveMapFilters(inputs.state.persistedActiveFilters, availableFilters)
    if (sanitizedFilters != inputs.state.persistedActiveFilters) {
      mutableState.update { it.copy(persistedActiveFilters = sanitizedFilters) }
      persistFilters(sanitizedFilters)
      return
    }
  }

  private fun persistFilters(filters: Set<MapFilter>) {
    viewModelScope.launch {
      settingsRepository.setPersistedMapFilterNames(filters.mapTo(linkedSetOf()) { it.name })
    }
  }
}

/**
 * Explicit filters plus the trip mode's recommended availability filter when the
 * user has not explicitly chosen one. The default is never persisted; it only
 * shapes what the map shows and which chip appears selected.
 */
private fun effectiveMapFilters(
  persistedFilters: Set<MapFilter>,
  availableFilters: Set<MapFilter>,
  tripMode: TripMode,
  hasExplicitAvailabilityFilter: Boolean,
): Set<MapFilter> {
  val sanitized = sanitizeActiveMapFilters(persistedFilters, availableFilters)
  if (hasExplicitAvailabilityFilter) return sanitized
  if (stationAvailabilityFilters(sanitized).isNotEmpty()) return sanitized

  val default = defaultAvailabilityMapFilterForTripMode(tripMode)
  if (default !in availableFilters) return sanitized

  return (sanitized + default).filterTo(linkedSetOf()) { it in availableFilters }
}

private fun resolveSelection(
  mapStations: List<Station>,
  nearestSelection: NearbyStationSelection,
  searchQuery: String,
  requestedSelectedId: String?,
  requestedExplicitSelection: Boolean,
): ResolvedMapSelection {
  var selectedId = requestedSelectedId
  var explicitSelection = requestedExplicitSelection

  val hasValidSelected = selectedId != null && mapStations.any { it.id == selectedId }
  if (!hasValidSelected) {
    selectedId =
      if (searchQuery.isNotBlank()) {
        mapStations.firstOrNull()?.id
      } else {
        val nearestId = nearestSelection.highlightedStation?.id
        nearestId?.takeIf { id -> mapStations.any { it.id == id } } ?: mapStations.firstOrNull()?.id
      }
    explicitSelection = false
  }

  if (searchQuery.isNotBlank()) {
    val firstMatchId = mapStations.firstOrNull()?.id
    if (firstMatchId != null && firstMatchId != selectedId) {
      selectedId = firstMatchId
      explicitSelection = false
    }
  }

  return ResolvedMapSelection(
    selectedId = selectedId,
    selectedStation = selectedId?.let { id -> mapStations.firstOrNull { it.id == id } },
    hasExplicitSelection = explicitSelection,
  )
}
