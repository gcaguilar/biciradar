package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.DEFAULT_SEARCH_RADIUS_METERS
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.LocalNotifier
import com.gcaguilar.biciradar.core.ObserveFavorites
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.TRIP_ALERT_DURATION_OPTIONS_SECONDS
import com.gcaguilar.biciradar.core.TripAlert
import com.gcaguilar.biciradar.core.TripDestination
import com.gcaguilar.biciradar.core.TripMonitoringFailure
import com.gcaguilar.biciradar.core.TripMonitoringState
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.filterStationsByQuery
import com.gcaguilar.biciradar.core.geo.GeoResult
import com.gcaguilar.biciradar.mobileui.usecases.GeoLocationUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SurfaceMonitoringUseCase
import com.gcaguilar.biciradar.mobileui.usecases.TripManagementUseCase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TripUiState(
  val query: String = "",
  val suggestions: List<GeoResult> = emptyList(),
  val isLoadingSuggestions: Boolean = false,
  val suggestionsError: String? = null,
  val selectedDurationSeconds: Int = TRIP_ALERT_DURATION_OPTIONS_SECONDS[0],
  val isReverseGeocoding: Boolean = false,
  val pickedLocation: GeoPoint? = null,
  val searchRadiusMeters: Int = DEFAULT_SEARCH_RADIUS_METERS,
  val mapPickerMode: TripMapPickerMode? = null,
  val selectedMapStation: Station? = null,
  val selectedMapLocationLabel: String? = null,
  val canConfirmMapSelection: Boolean = false,
  /** Estaciones locales filtradas por [query] mientras el picker está en modo estación. */
  val stationSearchResults: List<Station> = emptyList(),
  val destination: TripDestination? = null,
  val alert: TripAlert? = null,
  val isSearchingStation: Boolean = false,
  val searchError: String? = null,
  val nearestStationWithSlots: Station? = null,
  val distanceToStation: Int? = null,
  val monitoring: TripMonitoringState = TripMonitoringState(),
  val monitoringFailure: TripMonitoringFailure? = null,
  val stations: List<Station> = emptyList(),
  /** Favoritas de la ciudad actual, ordenadas por cercanía; atajos al elegir destino. */
  val favoriteStations: List<Station> = emptyList(),
  val userLocation: GeoPoint? = null,
  val dataFreshness: DataFreshness = DataFreshness.Unavailable,
  val lastUpdatedEpoch: Long? = null,
  val stationsLoading: Boolean = false,
  val authState: AuthState = AuthState.Anonymous,
  /** `false` en modo local: rutinas y vigilancia de estación dependen del backend. */
  val backendConfigured: Boolean = false,
  val authLoginInProgress: Boolean = false,
  val authLoginError: Boolean = false,
) {
  /**
   * Sin destino, sin estación elegida y sin viaje en marcha, la pantalla ofrece
   * planificar: elegir a dónde vas y gestionar rutinas. En cuanto hay destino,
   * una estación seleccionada a mano o el viaje está activo, esos bloques solo
   * estorban.
   */
  val showPlanning: Boolean
    get() = destination == null && nearestStationWithSlots == null && !monitoring.isActive
}

@FlowPreview
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class TripViewModel(
  private val tripManagementUseCase: TripManagementUseCase,
  private val surfaceMonitoringUseCase: SurfaceMonitoringUseCase,
  private val geoLocationUseCase: GeoLocationUseCase,
  private val stationsRepository: StationsRepository,
  private val observeFavorites: ObserveFavorites,
  private val localNotifier: LocalNotifier,
  private val routeLauncher: RouteLauncher,
) : ViewModel() {
  private data class TripTransientUiState(
    val query: String = "",
    val suggestions: List<GeoResult> = emptyList(),
    val isLoadingSuggestions: Boolean = false,
    val suggestionsError: String? = null,
    val selectedDurationSeconds: Int = TRIP_ALERT_DURATION_OPTIONS_SECONDS[0],
    val isReverseGeocoding: Boolean = false,
    val pickedLocation: GeoPoint? = null,
    val mapPickerMode: TripMapPickerMode? = null,
    val selectedMapStation: Station? = null,
    val selectedMapLocationLabel: String? = null,
    val canConfirmMapSelection: Boolean = false,
    val authLoginInProgress: Boolean = false,
    val authLoginError: Boolean = false,
    /** Fallo local (p. ej. permisos denegados) que no pasa por el repositorio. */
    val localMonitoringFailure: TripMonitoringFailure? = null,
  )

  private val transientUiState = MutableStateFlow(TripTransientUiState())

  private val effectiveStationsState: StateFlow<StationsState> = stationsRepository.state

  /** Categorías y favoritas comparten la misma instantánea para no desalinearse. */
  private val stationsWithFavoriteIds =
    combine(effectiveStationsState, observeFavorites.favoriteIds) { stationsState, favoriteIds ->
      stationsState to favoriteIds
    }

  val uiState: StateFlow<TripUiState> =
    combine(
      transientUiState,
      tripManagementUseCase.searchRadiusMeters,
      tripManagementUseCase.tripState,
      stationsWithFavoriteIds,
      tripManagementUseCase.authState,
    ) { transient, radius, tripState, stationsSnapshot, authState ->
      val (stationsState, favoriteIds) = stationsSnapshot
      val stationSearchResults =
        if (transient.mapPickerMode == TripMapPickerMode.Station && transient.query.isNotBlank()) {
          filterStationsByQuery(stationsState.stations, transient.query)
        } else {
          emptyList()
        }
      TripUiState(
        query = transient.query,
        suggestions = transient.suggestions,
        isLoadingSuggestions = transient.isLoadingSuggestions,
        suggestionsError = transient.suggestionsError,
        selectedDurationSeconds = transient.selectedDurationSeconds,
        isReverseGeocoding = transient.isReverseGeocoding,
        pickedLocation = transient.pickedLocation,
        searchRadiusMeters = radius,
        mapPickerMode = transient.mapPickerMode,
        selectedMapStation = transient.selectedMapStation,
        selectedMapLocationLabel = transient.selectedMapLocationLabel,
        canConfirmMapSelection = transient.canConfirmMapSelection,
        stationSearchResults = stationSearchResults,
        destination = tripState.destination,
        alert = tripState.alert,
        isSearchingStation = tripState.isSearchingStation,
        searchError = tripState.searchError,
        nearestStationWithSlots = tripState.nearestStationWithSlots,
        distanceToStation = tripState.distanceToStation,
        monitoring = tripState.monitoring,
        monitoringFailure = transient.localMonitoringFailure ?: tripState.monitoringFailure,
        stations = stationsState.stations,
        favoriteStations =
          stationsState.stations
            .filter { it.id in favoriteIds }
            .sortedBy { it.distanceMeters },
        userLocation = stationsState.userLocation,
        dataFreshness = stationsState.freshness,
        lastUpdatedEpoch = stationsState.lastUpdatedEpoch,
        stationsLoading = stationsState.isLoading,
        authState = authState,
        backendConfigured = tripManagementUseCase.isBackendConfigured,
        authLoginInProgress = transient.authLoginInProgress,
        authLoginError = transient.authLoginError,
      )
    }.stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      TripUiState(
        searchRadiusMeters = tripManagementUseCase.searchRadiusMeters.value,
        destination = tripManagementUseCase.tripState.value.destination,
        alert = tripManagementUseCase.tripState.value.alert,
        isSearchingStation = tripManagementUseCase.tripState.value.isSearchingStation,
        searchError = tripManagementUseCase.tripState.value.searchError,
        nearestStationWithSlots = tripManagementUseCase.tripState.value.nearestStationWithSlots,
        distanceToStation = tripManagementUseCase.tripState.value.distanceToStation,
        monitoring = tripManagementUseCase.tripState.value.monitoring,
        stations = effectiveStationsState.value.stations,
        favoriteStations =
          effectiveStationsState.value.stations
            .filter { it.id in observeFavorites.favoriteIds.value }
            .sortedBy { it.distanceMeters },
        userLocation = effectiveStationsState.value.userLocation,
        dataFreshness = effectiveStationsState.value.freshness,
        lastUpdatedEpoch = effectiveStationsState.value.lastUpdatedEpoch,
        stationsLoading = effectiveStationsState.value.isLoading,
        authState = tripManagementUseCase.authState.value,
        backendConfigured = tripManagementUseCase.isBackendConfigured,
      ),
    )

  private val queryInput = MutableStateFlow("")
  private var monitoringStartInFlight = false
  private var locationPickToken = 0

  init {
    viewModelScope.launch {
      val preferredDuration = tripManagementUseCase.preferredMonitoringDurationSeconds()
      if (preferredDuration != null && preferredDuration in TRIP_ALERT_DURATION_OPTIONS_SECONDS) {
        transientUiState.update { it.copy(selectedDurationSeconds = preferredDuration) }
      }
    }
    queryInput
      .debounce(400)
      .distinctUntilChanged()
      .filter { it.isNotBlank() }
      .onEach { query ->
        if (transientUiState.value.mapPickerMode == TripMapPickerMode.Station) return@onEach
        if (transientUiState.value.query != query) return@onEach
        transientUiState.update {
          it.copy(
            isLoadingSuggestions = true,
            suggestionsError = null,
          )
        }
        val result =
          try {
            geoLocationUseCase.search(query)
          } catch (cancelled: CancellationException) {
            currentCoroutineContext().ensureActive()
            GeoLocationUseCase.GeoSearchResult.Error.Unknown(
              cancelled.message ?: "Search cancelled",
            )
          }
        if (transientUiState.value.query == query) {
          val errorMsg: String? =
            when (result) {
              is GeoLocationUseCase.GeoSearchResult.Error.Server -> "Location service unavailable"
              is GeoLocationUseCase.GeoSearchResult.Error.Network -> "Network error"
              is GeoLocationUseCase.GeoSearchResult.Error.Unknown -> "Search error: ${result.message}"
              else -> null
            }
          val suggestions =
            when (result) {
              is GeoLocationUseCase.GeoSearchResult.Success -> result.results
              else -> emptyList()
            }
          transientUiState.update {
            it.copy(
              suggestions = suggestions,
              isLoadingSuggestions = false,
              suggestionsError = errorMsg,
            )
          }
        }
      }.launchIn(viewModelScope)
  }

  fun onQueryChange(newQuery: String) {
    if (transientUiState.value.mapPickerMode == TripMapPickerMode.Station) {
      // En modo estación la búsqueda es local: nunca debe disparar geocoding.
      queryInput.update { "" }
      transientUiState.update {
        it.copy(
          query = newQuery,
          suggestions = emptyList(),
          isLoadingSuggestions = false,
          suggestionsError = null,
        )
      }
      return
    }
    transientUiState.update { it.copy(query = newQuery) }
    // Se actualiza también con vacío: si no, al borrar y volver a escribir la misma
    // búsqueda el `distinctUntilChanged` de `queryInput` se la traga y no busca.
    queryInput.update { newQuery }
    if (newQuery.isBlank()) {
      transientUiState.update {
        it.copy(
          suggestions = emptyList(),
          isLoadingSuggestions = false,
          suggestionsError = null,
        )
      }
      return
    }
  }

  fun onSuggestionSelected(result: GeoResult) {
    transientUiState.update {
      it.copy(
        query = result.tripDisplayLabel(),
        suggestions = emptyList(),
        isLoadingSuggestions = false,
        suggestionsError = null,
      )
    }
    viewModelScope.launch {
      commitDestination(
        name = result.tripDisplayLabel(),
        location = GeoPoint(result.latitude, result.longitude),
      )
    }
  }

  /** Atajo del buscador de destino: una estación favorita es un destino válido. */
  fun onFavoriteDestinationSelected(station: Station) {
    transientUiState.update {
      it.copy(
        query = station.name,
        suggestions = emptyList(),
        isLoadingSuggestions = false,
        suggestionsError = null,
      )
    }
    viewModelScope.launch {
      commitDestination(
        name = station.name,
        location = station.location,
      )
    }
  }

  fun onLocationPicked(location: GeoPoint) {
    val pickToken = ++locationPickToken
    transientUiState.update {
      it.copy(
        isReverseGeocoding = true,
        pickedLocation = location,
        selectedMapStation = null,
        selectedMapLocationLabel = null,
        canConfirmMapSelection = false,
        suggestionsError = null,
      )
    }

    viewModelScope.launch {
      try {
        val name =
          when (val result = geoLocationUseCase.reverseGeocode(location)) {
            is GeoLocationUseCase.ReverseGeocodeResult.Success -> result.name
            is GeoLocationUseCase.ReverseGeocodeResult.Fallback -> result.coordinates
          }

        val currentState = transientUiState.value
        if (pickToken != locationPickToken ||
          currentState.mapPickerMode != TripMapPickerMode.Destination ||
          currentState.pickedLocation != location
        ) {
          return@launch
        }

        transientUiState.update {
          it.copy(
            isReverseGeocoding = false,
            pickedLocation = location,
            selectedMapLocationLabel = name,
            canConfirmMapSelection = true,
          )
        }
      } finally {
        transientUiState.update { current ->
          if (pickToken == locationPickToken &&
            current.mapPickerMode == TripMapPickerMode.Destination &&
            current.pickedLocation == location &&
            current.isReverseGeocoding
          ) {
            current.copy(isReverseGeocoding = false)
          } else {
            current
          }
        }
      }
    }
  }

  fun onStationPickedFromMap(station: Station) {
    transientUiState.update {
      it.copy(
        pickedLocation = null,
        selectedMapStation = station,
        selectedMapLocationLabel = null,
        canConfirmMapSelection = true,
      )
    }
  }

  fun onConfirmMapSelection() {
    val selection = transientUiState.value
    when (selection.mapPickerMode) {
      TripMapPickerMode.Destination -> {
        val pickedLocation = selection.pickedLocation ?: return
        val pickedLabel = selection.selectedMapLocationLabel ?: formatLocationLabel(pickedLocation)
        viewModelScope.launch {
          commitDestination(
            name = pickedLabel,
            location = pickedLocation,
          )
        }
      }

      TripMapPickerMode.Station -> {
        val selectedStation = selection.selectedMapStation ?: return
        clearMapPickerState()
        viewModelScope.launch {
          tripManagementUseCase.selectStation(selectedStation)
        }
      }

      null -> {
        Unit
      }
    }
  }

  fun onEnterMapPicker(mode: TripMapPickerMode) {
    queryInput.update { "" }
    transientUiState.update {
      it.copy(
        query = "",
        suggestions = emptyList(),
        isLoadingSuggestions = false,
        suggestionsError = null,
        mapPickerMode = mode,
        pickedLocation = null,
        isReverseGeocoding = false,
        selectedMapStation = null,
        selectedMapLocationLabel = null,
        canConfirmMapSelection = false,
      )
    }
  }

  fun onDurationSelected(durationSeconds: Int) {
    transientUiState.update { it.copy(selectedDurationSeconds = durationSeconds) }
    viewModelScope.launch {
      tripManagementUseCase.setPreferredMonitoringDurationSeconds(durationSeconds)
    }
  }

  fun onStartMonitoring() {
    if (monitoringStartInFlight) return
    monitoringStartInFlight = true
    viewModelScope.launch {
      try {
        startMonitoringInternal()
      } finally {
        monitoringStartInFlight = false
      }
    }
  }

  fun onStartMonitoringRequested() {
    if (uiState.value.authState != AuthState.Authenticated) {
      onLogin()
      return
    }
    if (monitoringStartInFlight) return
    monitoringStartInFlight = true
    viewModelScope.launch {
      try {
        transientUiState.update { it.copy(localMonitoringFailure = null) }
        val hasPermission = localNotifier.requestPermission()
        if (hasPermission) {
          startMonitoringInternal()
        } else {
          transientUiState.update {
            it.copy(localMonitoringFailure = TripMonitoringFailure.NotificationsUnavailable)
          }
        }
      } finally {
        monitoringStartInFlight = false
      }
    }
  }

  private suspend fun startMonitoringInternal() {
    transientUiState.update { it.copy(localMonitoringFailure = null) }
    val durationSeconds = uiState.value.selectedDurationSeconds
    tripManagementUseCase.startMonitoring(durationSeconds)
    // Surfaces (widgets, watch) only mirror a watch the backend actually accepted.
    if (!tripManagementUseCase.tripState.value.monitoring.isActive) return
    tripManagementUseCase.nearestStationWithSlots?.let { stationId ->
      surfaceMonitoringUseCase.startMonitoring(
        stationId = stationId,
        durationSeconds = durationSeconds,
        kind = SurfaceMonitoringKind.Docks,
        windowId = tripManagementUseCase.tripState.value.activeWindowId,
      )
    }
  }

  /** Inicia sesión o registra una cuenta antes de poder vigilar la estación. */
  fun onLogin() {
    if (transientUiState.value.authLoginInProgress) return
    transientUiState.update { it.copy(authLoginInProgress = true, authLoginError = false) }
    viewModelScope.launch {
      val success = tripManagementUseCase.login()
      transientUiState.update { it.copy(authLoginInProgress = false, authLoginError = !success) }
    }
  }

  fun onRefresh() {
    viewModelScope.launch { stationsRepository.forceRefresh() }
  }

  fun onLaunchBikeRoute(station: Station) {
    routeLauncher.launchBikeToLocation(station.location)
  }

  fun onStopMonitoring() {
    val stationId = tripManagementUseCase.nearestStationWithSlots
    tripManagementUseCase.stopMonitoring()
    // Solo la sesión de superficie de este viaje: una rutina puede estar
    // vigilando otras estaciones a la vez.
    stationId?.let(surfaceMonitoringUseCase::stopMonitoring)
  }

  fun onClearTrip() {
    val stationId = tripManagementUseCase.nearestStationWithSlots
    queryInput.update { "" }
    transientUiState.update {
      it.copy(
        query = "",
        suggestions = emptyList(),
        isLoadingSuggestions = false,
        suggestionsError = null,
        isReverseGeocoding = false,
        pickedLocation = null,
        mapPickerMode = null,
        selectedMapStation = null,
        selectedMapLocationLabel = null,
        canConfirmMapSelection = false,
        localMonitoringFailure = null,
      )
    }
    tripManagementUseCase.clearTrip()
    viewModelScope.launch {
      stationId?.let(surfaceMonitoringUseCase::stopMonitoring)
    }
  }

  fun onDismissAlert() {
    tripManagementUseCase.dismissAlert()
  }

  fun onCancelMapPicker() {
    clearMapPickerState()
  }

  private suspend fun commitDestination(
    name: String,
    location: GeoPoint,
  ) {
    clearMapPickerState()
    tripManagementUseCase.setDestination(
      destination = TripDestination(name = name, location = location),
      searchRadiusMeters = uiState.value.searchRadiusMeters,
    )
  }

  private fun clearMapPickerState() {
    queryInput.update { "" }
    transientUiState.update {
      it.copy(
        query = "",
        suggestions = emptyList(),
        isLoadingSuggestions = false,
        suggestionsError = null,
        isReverseGeocoding = false,
        pickedLocation = null,
        mapPickerMode = null,
        selectedMapStation = null,
        selectedMapLocationLabel = null,
        canConfirmMapSelection = false,
      )
    }
  }
}

private fun formatLocationLabel(location: GeoPoint): String = "${location.latitude}, ${location.longitude}"

private fun GeoResult.tripDisplayLabel(): String {
  val primaryName = name.trim()
  if (primaryName.isBlank()) return address.trim()

  val addressParts =
    address
      .split(',')
      .map { it.trim() }
      .filter { it.isNotBlank() }
      .filterNot { it.equals(primaryName, ignoreCase = true) }
      .fold(mutableListOf<String>()) { acc, part ->
        if (acc.lastOrNull()?.equals(part, ignoreCase = true) != true) acc += part
        acc
      }

  if (addressParts.isEmpty()) return primaryName

  val context =
    addressParts
      .take(3)
      .joinToString(", ")

  return "$primaryName, $context"
}
