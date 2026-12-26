package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.DEFAULT_SEARCH_RADIUS_METERS
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.DatosBiziApi
import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.NearbyStationSelection
import com.gcaguilar.biciradar.core.PermissionPrompter
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationHourlyPattern
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.core.filterStationsByQuery
import com.gcaguilar.biciradar.core.geo.currentLocalTimeSnapshot
import com.gcaguilar.biciradar.core.launchForTripMode
import com.gcaguilar.biciradar.core.selectNearbyStationForTripMode
import com.gcaguilar.biciradar.core.selectNearbyStationWithBikes
import com.gcaguilar.biciradar.core.selectNearbyStationWithSlots
import com.gcaguilar.biciradar.core.stationsForTripMode
import com.gcaguilar.biciradar.mobileui.NearbyBikeType
import com.gcaguilar.biciradar.mobileui.NearbyFilters
import com.gcaguilar.biciradar.mobileui.NearbyMaxDistance
import com.gcaguilar.biciradar.mobileui.NearbySort
import com.gcaguilar.biciradar.mobileui.filterNearbyStations
import com.gcaguilar.biciradar.mobileui.sortNearbyStations
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsUseCase
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import com.gcaguilar.biciradar.mobileui.usecases.savedPlaceAlertsAccess
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class NearbyUiState(
  val stations: List<Station> = emptyList(),
  val favoriteIds: Set<String> = emptySet(),
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val nearestSelection: NearbyStationSelection =
    NearbyStationSelection(
      withinRadiusStation = null,
      fallbackStation = null,
      radiusMeters = DEFAULT_SEARCH_RADIUS_METERS,
    ),
  val searchRadiusMeters: Int = DEFAULT_SEARCH_RADIUS_METERS,
  val dataFreshness: DataFreshness = DataFreshness.Unavailable,
  val lastUpdatedEpoch: Long? = null,
  val nearestWithBikesSelection: NearbyStationSelection =
    NearbyStationSelection(
      withinRadiusStation = null,
      fallbackStation = null,
      radiusMeters = DEFAULT_SEARCH_RADIUS_METERS,
    ),
  val nearestWithSlotsSelection: NearbyStationSelection =
    NearbyStationSelection(
      withinRadiusStation = null,
      fallbackStation = null,
      radiusMeters = DEFAULT_SEARCH_RADIUS_METERS,
    ),
  val locationPermissionGranted: Boolean = true,
  /** `true` after the user denied location access and should be offered app settings. */
  val locationPermissionDenied: Boolean = false,
  val tripMode: TripMode = TripMode.Pedestrian,
  val filters: NearbyFilters = NearbyFilters(),
  /** Texto de búsqueda de estación dentro de la lista de Cerca. */
  val searchQuery: String = "",
  /** `true` cuando la ciudad distingue bicicletas eléctricas y mecánicas. */
  val supportsBikeTypeFilter: Boolean = false,
  /** Alertas activas y entregables (habilitadas y no pausadas), para el contador de la campana. */
  val activeAlertCount: Int = 0,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class NearbyViewModel(
  private val stationsRepository: StationsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val settingsRepository: SettingsRepository,
  private val routeLauncher: RouteLauncher,
  private val permissionPrompter: PermissionPrompter,
  private val datosBiziApi: DatosBiziApi,
  private val savedPlaceAlertsUseCase: SavedPlaceAlertsUseCase,
  private val savedPlaceAlertsAccessUseCase: SavedPlaceAlertsAccessUseCase,
) : ViewModel() {
  private val _refreshCountdownSeconds = MutableStateFlow(0)
  val refreshCountdownSeconds: StateFlow<Int> = _refreshCountdownSeconds.asStateFlow()
  private val locationPermissionGranted = MutableStateFlow(true)
  private val locationPermissionDenied = MutableStateFlow(false)
  private val filters = MutableStateFlow(NearbyFilters())
  private val searchQuery = MutableStateFlow("")
  private val patternCache = MutableStateFlow<Map<String, List<StationHourlyPattern>>>(emptyMap())

  // Paused alerts are not delivered, so they do not count as active (same rule as Favorites).
  private val activeAlertCount: StateFlow<Int> =
    combine(
      savedPlaceAlertsUseCase.rules,
      savedPlaceAlertsAccessUseCase.authState,
    ) { rules, authState ->
      val access = savedPlaceAlertsAccess(authState, savedPlaceAlertsAccessUseCase.isBackendConfigured)
      rules.count { it.isEnabled && !isSavedPlaceAlertPaused(it, access) }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue = 0,
    )

  val uiState: StateFlow<NearbyUiState> =
    combine(
      combine(
        stationsRepository.state,
        favoritesRepository.favoriteIds,
        settingsRepository.searchRadiusMeters,
        settingsRepository.tripMode,
        locationPermissionGranted,
      ) { stationsState, favoriteIds, radius, tripMode, locationGranted ->
        NearbyBaseState(
          stationsState = stationsState,
          favoriteIds = favoriteIds,
          radiusMeters = radius,
          tripMode = tripMode,
          locationPermissionGranted = locationGranted,
        )
      },
      combine(
        filters,
        searchQuery,
        patternCache,
        settingsRepository.selectedCity,
        locationPermissionDenied,
      ) { activeFilters, query, patterns, city, locationDenied ->
        NearbyOverlayState(
          filters = activeFilters,
          searchQuery = query,
          patterns = patterns,
          city = city,
          locationPermissionDenied = locationDenied,
        )
      },
      activeAlertCount,
    ) { base, overlay, alertCount ->
      buildNearbyUiState(base, overlay, alertCount)
    }.stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      NearbyUiState(),
    )

  /** Set to true while the Nearby screen is visible; false when it goes off-screen. */
  private val isActive = MutableStateFlow(false)

  init {
    observeRefreshCountdown()
    observeSelectedCity()
    observePredictedAvailabilitySort()
  }

  private fun observeRefreshCountdown() {
    viewModelScope.launch {
      val intervalSeconds = 300
      while (true) {
        isActive.first { it }
        for (remaining in intervalSeconds downTo 1) {
          if (!isActive.value) break
          _refreshCountdownSeconds.update { remaining }
          delay(1_000)
        }
        if (!isActive.value) {
          _refreshCountdownSeconds.update { 0 }
          continue
        }
        _refreshCountdownSeconds.update { 0 }
        val ids =
          stationsRepository.state.value.stations
            .take(20)
            .map { it.id }
        stationsRepository.refreshAvailability(ids)
      }
    }
  }

  /** Al cambiar de ciudad se descartan los filtros activos y la búsqueda. */
  private fun observeSelectedCity() {
    viewModelScope.launch {
      settingsRepository.selectedCity.collect {
        filters.value = NearbyFilters()
        searchQuery.value = ""
      }
    }
  }

  /** Precarga los patrones horarios cuando se ordena por disponibilidad prevista. */
  private fun observePredictedAvailabilitySort() {
    viewModelScope.launch {
      var lastCityId: String? = null
      combine(
        stationsRepository.state,
        filters,
        settingsRepository.selectedCity,
      ) { stationsState, activeFilters, city ->
        Triple(stationsState.stations, activeFilters.sort, city)
      }.distinctUntilChanged().collect { (stations, sort, city) ->
        if (city.id != lastCityId) {
          lastCityId = city.id
          patternCache.value = emptyMap()
        }
        if (sort == NearbySort.BEST_PREDICTED_AVAILABILITY && datosBiziApi.supports(city.id)) {
          loadMissingPatterns(stations, city.id)
        }
      }
    }
  }

  private suspend fun loadMissingPatterns(
    stations: List<Station>,
    cityId: String,
  ) {
    val missing =
      stations
        .take(PATTERN_STATION_LIMIT)
        .map(Station::id)
        .filterNot { it in patternCache.value }
    if (missing.isEmpty()) return

    val loaded = mutableMapOf<String, List<StationHourlyPattern>>()
    for (id in missing) {
      val patterns =
        try {
          datosBiziApi.fetchPatterns(cityId, id)
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          null
        } ?: continue
      loaded[id] = patterns
    }
    if (loaded.isNotEmpty()) {
      patternCache.update { it + loaded }
    }
  }

  private fun buildNearbyUiState(
    base: NearbyBaseState,
    overlay: NearbyOverlayState,
    activeAlertCount: Int,
  ): NearbyUiState {
    val localTime = currentLocalTimeSnapshot()
    val effectiveFilters =
      if (overlay.city.supportsEbikes) overlay.filters else overlay.filters.copy(bikeType = NearbyBikeType.BOTH)
    val modeStations = stationsForTripMode(base.stationsState.stations, base.tripMode)
    val filteredStations = filterNearbyStations(modeStations, effectiveFilters, base.favoriteIds)
    val searchedStations = filterStationsByQuery(stations = filteredStations, query = overlay.searchQuery)
    val visibleStations =
      sortNearbyStations(
        stations = searchedStations,
        sort = effectiveFilters.sort,
        tripMode = base.tripMode,
        patterns = overlay.patterns,
        hour = localTime.hour,
        isWeekend = localTime.isWeekend,
      )
    return NearbyUiState(
      stations = visibleStations,
      favoriteIds = base.favoriteIds,
      isLoading = base.stationsState.isLoading,
      errorMessage = base.stationsState.errorMessage,
      nearestSelection =
        selectNearbyStationForTripMode(
          base.stationsState.stations,
          base.radiusMeters,
          base.tripMode,
        ),
      searchRadiusMeters = base.radiusMeters,
      dataFreshness = base.stationsState.freshness,
      lastUpdatedEpoch = base.stationsState.lastUpdatedEpoch,
      nearestWithBikesSelection =
        selectNearbyStationWithBikes(base.stationsState.stations, base.radiusMeters),
      nearestWithSlotsSelection =
        selectNearbyStationWithSlots(base.stationsState.stations, base.radiusMeters),
      locationPermissionGranted = base.locationPermissionGranted,
      locationPermissionDenied = overlay.locationPermissionDenied,
      tripMode = base.tripMode,
      filters = effectiveFilters,
      searchQuery = overlay.searchQuery,
      supportsBikeTypeFilter = overlay.city.supportsEbikes,
      activeAlertCount = activeAlertCount,
    )
  }

  fun setActive(active: Boolean) {
    if (isActive.value == active) return
    isActive.update { active }
    if (active) {
      viewModelScope.launch {
        val becameGranted = syncLocationPermissionState()
        if (becameGranted) {
          stationsRepository.forceRefresh()
        } else {
          val snapshot = stationsRepository.state.value
          if (snapshot.stations.isEmpty() && !snapshot.isLoading && snapshot.errorMessage == null) {
            stationsRepository.loadIfNeeded()
          }
        }
      }
    }
  }

  /** Re-checks the platform permission after returning from system settings. */
  fun refreshLocationPermission() {
    viewModelScope.launch {
      val isGranted = permissionPrompter.hasLocationPermission()
      val wasDenied = locationPermissionDenied.value
      locationPermissionGranted.update { isGranted }
      if (isGranted) {
        locationPermissionDenied.update { false }
        if (wasDenied) {
          stationsRepository.forceRefresh()
        }
      }
    }
  }

  /** Re-checks the permission state saved during onboarding without prompting again. */
  fun onOnboardingLocationPermissionDenied() {
    viewModelScope.launch {
      val isGranted = permissionPrompter.hasLocationPermission()
      locationPermissionGranted.update { isGranted }
      locationPermissionDenied.update { !isGranted }
    }
  }

  private suspend fun syncLocationPermissionState(): Boolean {
    val wasGranted = locationPermissionGranted.value
    val isGranted = permissionPrompter.hasLocationPermission()
    locationPermissionGranted.update { isGranted }
    if (isGranted) {
      locationPermissionDenied.update { false }
    }
    return !wasGranted && isGranted
  }

  fun onRequestLocationPermission() {
    viewModelScope.launch {
      val wasGranted = locationPermissionGranted.value
      val requestResult = permissionPrompter.requestLocationPermission()
      val isGranted = requestResult || permissionPrompter.hasLocationPermission()
      locationPermissionGranted.update { isGranted }
      locationPermissionDenied.update { !isGranted }
      if (!wasGranted && isGranted) {
        stationsRepository.forceRefresh()
      }
    }
  }

  fun onOpenLocationSettings() {
    permissionPrompter.openAppSettings()
  }

  fun onRetry() {
    viewModelScope.launch {
      stationsRepository.forceRefresh()
    }
  }

  fun onRefresh() {
    viewModelScope.launch {
      syncLocationPermissionState()
      stationsRepository.forceRefresh()
    }
  }

  fun onFavoriteToggle(station: Station) {
    viewModelScope.launch {
      favoritesRepository.toggle(station.id)
    }
  }

  fun onQuickRoute(station: Station) {
    routeLauncher.launchForTripMode(station, settingsRepository.tripMode.value)
  }

  fun onTripModeChanged(mode: TripMode) {
    viewModelScope.launch {
      settingsRepository.setTripMode(mode)
    }
  }

  fun onBikeTypeSelected(bikeType: NearbyBikeType) {
    filters.update { it.copy(bikeType = bikeType) }
  }

  fun onMaxDistanceSelected(maxDistance: NearbyMaxDistance) {
    filters.update { it.copy(maxDistance = maxDistance) }
  }

  fun onFavoritesOnlyToggled() {
    filters.update { it.copy(favoritesOnly = !it.favoritesOnly) }
  }

  fun onSortSelected(sort: NearbySort) {
    filters.update { it.copy(sort = sort) }
  }

  fun onClearFilters() {
    filters.update { NearbyFilters() }
  }

  fun onSearchQueryChange(query: String) {
    searchQuery.value = query
  }

  fun onClearSearchQuery() {
    searchQuery.value = ""
  }

  private data class NearbyBaseState(
    val stationsState: StationsState,
    val favoriteIds: Set<String>,
    val radiusMeters: Int,
    val tripMode: TripMode,
    val locationPermissionGranted: Boolean,
  )

  private data class NearbyOverlayState(
    val filters: NearbyFilters,
    val searchQuery: String,
    val patterns: Map<String, List<StationHourlyPattern>>,
    val city: City,
    val locationPermissionDenied: Boolean,
  )

  private companion object {
    const val PATTERN_STATION_LIMIT = 20
  }
}
