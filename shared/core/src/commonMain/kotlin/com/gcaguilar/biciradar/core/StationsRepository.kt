package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.local.StationEntity
import com.gcaguilar.biciradar.core.local.toDomain
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LOCATION_LOOKUP_TIMEOUT_MILLIS = 5_000L

interface StationsRepository {
  val state: StateFlow<StationsState>

  suspend fun loadIfNeeded()

  suspend fun forceRefresh()

  suspend fun resetForCityChange(change: suspend () -> Unit) = change()

  suspend fun refreshAvailability(stationIds: List<String>)

  fun stationById(stationId: String): Station?
}

internal data class StationsSession(
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val userLocation: GeoPoint? = null,
  val lastRefreshAttemptEpoch: Long? = null,
  val lastRefreshFailureEpoch: Long? = null,
  val dataSource: StationDataSource = StationDataSource.Network,
  val servingCacheAfterFailure: Boolean = false,
  val hardFailure: Boolean = false,
)

/**
 * Implementación de StationsRepository que delega responsabilidades específicas
 * a abstracciones dedicadas (SRP):
 * - [remoteDataSource]: Obtiene datos de la red
 * - [cacheManager]: Gestiona el caché local
 * - [locationProvider]: Proporciona la ubicación actual
 * - [settingsRepository]: Accede a la configuración (ciudad seleccionada)
 *
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class StationsRepositoryImpl(
  private val remoteDataSource: StationsRemoteDataSource,
  private val cacheManager: StationsCacheManager,
  private val locationProvider: LocationProvider,
  private val settingsRepository: SettingsRepository,
  private val scope: CoroutineScope,
  private val logger: Logger,
) : StationsRepository {
  private val mutableState = MutableStateFlow(StationsState(isLoading = false))
  private val sessionState = MutableStateFlow(StationsSession())

  private var lastLoadedCityId: String? = null
  private val loadMutex = Mutex()
  private val cityRequests = mutableSetOf<Job>()
  private val cityGate = Mutex()

  private suspend fun cityRequest(block: suspend () -> Unit) =
    coroutineScope {
      val request = coroutineContext.job
      cityGate.withLock { loadMutex.withLock { cityRequests.add(request) } }
      try {
        block()
      } finally {
        withContext(NonCancellable) {
          loadMutex.withLock { cityRequests.remove(request) }
        }
      }
    }

  override suspend fun resetForCityChange(change: suspend () -> Unit) {
    cityGate.withLock {
      val pending = loadMutex.withLock { cityRequests.toList() }
      pending.forEach { it.cancel() }
      pending.joinAll()
      lastLoadedCityId = null
      lastGoodLocation = null
      sessionState.value = StationsSession()
      mutableState.value = StationsState(isLoading = false)
      cacheManager.clear()
      change()
    }
  }

  private var initialLoad: InitialLoad? = null
  private var nextGeneration = 0

  private class InitialLoad(
    val city: City,
    val generation: Int,
  ) {
    val result = CompletableDeferred<Unit>()
  }

  private var lastGoodLocation: GeoPoint? = null

  @kotlin.concurrent.Volatile private var fetchGeneration = 0

  private val useReactiveCache: Boolean = cacheManager.stationsFlow != null

  override val state: StateFlow<StationsState> =
    if (useReactiveCache) {
      val projection = StationProjection()
      combine(
        cacheManager.stationsFlow!!,
        cacheManager.metadataFlow!!,
        settingsRepository.selectedCity,
        sessionState,
      ) { stations, metadata, city, session ->
        projection.merge(stations, metadata, city, session)
      }.stateIn(scope, SharingStarted.Eagerly, StationsState(isLoading = false))
    } else {
      mutableState.asStateFlow()
    }

  private fun fallbackLocation(city: City = settingsRepository.currentSelectedCity()): GeoPoint {
    lastGoodLocation?.let { return it }
    return GeoPoint(city.defaultLatitude, city.defaultLongitude)
  }

  override suspend fun forceRefresh() = cityRequest { refreshCurrentCity() }

  private suspend fun refreshCurrentCity() {
    val attemptAt = currentTimeMs()
    val generation =
      loadMutex.withLock {
        val reserved = ++nextGeneration
        fetchGeneration = reserved
        updateLoadingState(
          isLoading = true,
          errorMessage = null,
          lastRefreshAttemptEpoch = attemptAt,
          userLocation = null,
        )
        reserved
      }

    try {
      val currentLocation = fetchCurrentLocation()
      if (isStaleGeneration(generation)) return
      val city =
        loadMutex.withLock {
          if (isStaleGeneration(generation)) return
          updateLoadingState(
            isLoading = true,
            errorMessage = null,
            lastRefreshAttemptEpoch = attemptAt,
            userLocation = currentLocation,
          )
          settingsRepository.currentSelectedCity()
        }
      val origin = currentLocation ?: fallbackLocation(city)
      refreshStations(
        origin = origin,
        currentLocation = currentLocation,
        city = city,
        generation = generation,
      )
    } finally {
      withContext(NonCancellable) {
        loadMutex.withLock {
          clearLoadingIfCurrentLocked(generation)
        }
      }
    }
  }

  override suspend fun loadIfNeeded() = cityRequest { loadCurrentCity() }

  private suspend fun loadCurrentCity() {
    val city = settingsRepository.currentSelectedCity()
    var owner = false
    val load =
      loadMutex.withLock {
        if (lastLoadedCityId == city.id) return
        initialLoad?.takeIf { it.city == city && !it.result.isCompleted }
          ?: InitialLoad(city, ++nextGeneration).also {
            initialLoad = it
            owner = true
          }
      }
    if (!owner) return load.result.await()

    try {
      loadInitialStations(load)
      load.result.complete(Unit)
    } catch (error: Throwable) {
      load.result.completeExceptionally(error)
      throw error
    } finally {
      withContext(NonCancellable) {
        loadMutex.withLock {
          clearLoadingIfCurrentLocked(load.generation)
          if (initialLoad === load) initialLoad = null
        }
      }
    }
  }

  private suspend fun loadInitialStations(load: InitialLoad) {
    val city = load.city
    val currentLocation = fetchCurrentLocation()
    if (settingsRepository.currentSelectedCity() != city) return

    loadMutex.withLock {
      if (load.generation < fetchGeneration) return
      if (settingsRepository.currentSelectedCity() != city) return
      fetchGeneration = load.generation
      if (lastLoadedCityId != null && lastLoadedCityId != city.id) {
        cacheManager.clear()
        lastGoodLocation = currentLocation
        lastLoadedCityId = null
      }
      updateLoadingState(
        isLoading = true,
        errorMessage = null,
        lastRefreshAttemptEpoch = currentTimeMs(),
        userLocation = currentLocation,
      )
      if (cacheManager.isFresh(city.id)) {
        handleCacheHit(currentLocation, city)
        return
      }
    }

    val origin = currentLocation ?: fallbackLocation(city)
    refreshStations(origin = origin, currentLocation = currentLocation, city = city, generation = load.generation)
  }

  override suspend fun refreshAvailability(stationIds: List<String>) = cityRequest { updateAvailability(stationIds) }

  private suspend fun updateAvailability(stationIds: List<String>) {
    if (stationIds.isEmpty()) return

    val availability =
      runCatchingCancellable {
        remoteDataSource.fetchAvailability(stationIds)
      }.onFailure { error ->
        logger.logNetworkFailure("StationsRepository", "Failed to refresh station availability", error)
      }.getOrNull() ?: return

    if (availability.isEmpty()) return

    val refreshedAt = currentTimeMs()
    cacheManager.updateAvailability(
      availability.mapValues { (_, v) -> v.bikesAvailable to v.slotsFree },
      refreshedAt,
    )

    updateSessionAfterAvailabilityRefresh(refreshedAt)
  }

  override fun stationById(stationId: String): Station? = state.value.stations.firstOrNull { it.id == stationId }

  // Helper methods

  private suspend fun fetchCurrentLocation(): GeoPoint? =
    withTimeoutOrNull(LOCATION_LOOKUP_TIMEOUT_MILLIS) {
      runCatchingCancellable { locationProvider.currentLocation() }.getOrNull()
    }?.also { lastGoodLocation = it }

  private fun updateLoadingState(
    isLoading: Boolean,
    errorMessage: String?,
    lastRefreshAttemptEpoch: Long,
    userLocation: GeoPoint?,
  ) {
    if (useReactiveCache) {
      sessionState.update {
        it.copy(
          isLoading = isLoading,
          errorMessage = errorMessage,
          lastRefreshAttemptEpoch = lastRefreshAttemptEpoch,
          userLocation = userLocation ?: it.userLocation,
        )
      }
    } else {
      mutableState.update {
        it.copy(
          isLoading = isLoading,
          errorMessage = errorMessage,
          lastRefreshAttemptEpoch = lastRefreshAttemptEpoch,
        )
      }
    }
  }

  private suspend fun refreshStations(
    origin: GeoPoint,
    currentLocation: GeoPoint?,
    city: City,
    generation: Int,
  ) {
    runCatchingCancellable { remoteDataSource.fetchStations(origin) }
      .onSuccess { stations ->
        handleFetchSuccess(stations, currentLocation, city, generation)
      }.onFailure { error ->
        handleFetchFailure(error, currentLocation, city, origin, generation)
      }
  }

  private suspend fun handleCacheHit(
    currentLocation: GeoPoint?,
    city: City,
  ) {
    val lastUpdatedEpoch = cacheManager.lastUpdated(city.id)
    val now = currentTimeMs()

    if (useReactiveCache) {
      sessionState.value =
        StationsSession(
          isLoading = false,
          errorMessage = null,
          userLocation = currentLocation,
          lastRefreshAttemptEpoch = sessionState.value.lastRefreshAttemptEpoch,
          lastRefreshFailureEpoch = null,
          dataSource = StationDataSource.Cache,
          servingCacheAfterFailure = false,
          hardFailure = false,
        )
    } else {
      mutableState.value =
        StationsState(
          stations = emptyList(),
          isLoading = false,
          userLocation = currentLocation,
          lastUpdatedEpoch = lastUpdatedEpoch,
          dataSource = StationDataSource.Cache,
          freshness =
            computeStationsFreshness(
              lastUpdatedEpoch = lastUpdatedEpoch,
              nowEpoch = now,
              servingCacheAfterFailure = false,
              stationsEmpty = false,
              hardFailure = false,
            ),
        )
    }

    lastLoadedCityId = city.id
  }

  private suspend fun handleFetchSuccess(
    stations: List<Station>,
    currentLocation: GeoPoint?,
    city: City,
    generation: Int,
  ) {
    if (isStaleGeneration(generation)) return
    val cityId = city.id

    if (useReactiveCache) {
      sessionState.value =
        StationsSession(
          isLoading = false,
          errorMessage = null,
          userLocation = currentLocation,
          lastRefreshAttemptEpoch = currentTimeMs(),
          lastRefreshFailureEpoch = null,
          dataSource = StationDataSource.Network,
          servingCacheAfterFailure = false,
          hardFailure = false,
        )
    } else {
      mutableState.value =
        StationsState(
          stations = stations,
          isLoading = false,
          userLocation = currentLocation,
          lastUpdatedEpoch = currentTimeMs(),
          dataSource = StationDataSource.Network,
          freshness = DataFreshness.Fresh,
          lastRefreshAttemptEpoch = currentTimeMs(),
          lastRefreshFailureEpoch = null,
        )
    }

    cacheManager.save(cityId, stations)

    loadMutex.withLock {
      if (generation != fetchGeneration) return
      lastLoadedCityId = cityId
    }
  }

  private suspend fun handleFetchFailure(
    error: Throwable,
    currentLocation: GeoPoint?,
    city: City,
    origin: GeoPoint,
    generation: Int,
  ) {
    if (isStaleGeneration(generation)) return
    logger.logNetworkFailure(
      "StationsRepository",
      "Failed to fetch stations for ${city.id}",
      error,
    )

    val lastUpdatedEpoch = cacheManager.lastUpdated(city.id)
    val now = currentTimeMs()

    if (lastUpdatedEpoch != null) {
      if (useReactiveCache) {
        sessionState.value =
          StationsSession(
            isLoading = false,
            errorMessage = null,
            userLocation = currentLocation,
            lastRefreshAttemptEpoch = now,
            lastRefreshFailureEpoch = now,
            dataSource = StationDataSource.Cache,
            servingCacheAfterFailure = true,
            hardFailure = false,
          )
      } else {
        mutableState.value =
          StationsState(
            stations = emptyList(),
            isLoading = false,
            errorMessage = null,
            userLocation = currentLocation,
            lastUpdatedEpoch = lastUpdatedEpoch,
            dataSource = StationDataSource.Cache,
            freshness =
              computeStationsFreshness(
                lastUpdatedEpoch = lastUpdatedEpoch,
                nowEpoch = now,
                servingCacheAfterFailure = true,
                stationsEmpty = false,
                hardFailure = false,
              ),
            lastRefreshAttemptEpoch = now,
            lastRefreshFailureEpoch = now,
          )
      }

      loadMutex.withLock {
        if (generation != fetchGeneration) return
        lastLoadedCityId = city.id
      }
      return
    }

    if (useReactiveCache) {
      sessionState.value =
        StationsSession(
          isLoading = false,
          errorMessage = error.message ?: "No se pudo cargar BiciRadar.",
          userLocation = currentLocation,
          lastRefreshAttemptEpoch = now,
          lastRefreshFailureEpoch = now,
          dataSource = StationDataSource.Unavailable,
          servingCacheAfterFailure = false,
          hardFailure = true,
        )
    } else {
      mutableState.update {
        it.copy(
          isLoading = false,
          errorMessage = error.message ?: "No se pudo cargar BiciRadar.",
          userLocation = currentLocation,
          stations = emptyList(),
          lastUpdatedEpoch = null,
          dataSource = StationDataSource.Unavailable,
          freshness = DataFreshness.Unavailable,
          lastRefreshAttemptEpoch = now,
          lastRefreshFailureEpoch = now,
        )
      }
    }
  }

  private fun updateSessionAfterAvailabilityRefresh(refreshedAt: Long) {
    if (useReactiveCache) {
      sessionState.update {
        it.copy(
          lastRefreshAttemptEpoch = refreshedAt,
          lastRefreshFailureEpoch = null,
          dataSource = StationDataSource.Network,
          servingCacheAfterFailure = false,
          hardFailure = false,
          errorMessage = null,
        )
      }
    } else {
      mutableState.update { current ->
        current.copy(
          lastUpdatedEpoch = refreshedAt,
          dataSource = StationDataSource.Network,
          freshness = DataFreshness.Fresh,
          lastRefreshAttemptEpoch = refreshedAt,
          lastRefreshFailureEpoch = null,
          errorMessage = null,
        )
      }
    }
  }

  private fun clearLoadingIfCurrentLocked(generation: Int) {
    if (isStaleGeneration(generation)) return
    if (useReactiveCache) {
      sessionState.update { it.copy(isLoading = false) }
    } else {
      mutableState.update { it.copy(isLoading = false) }
    }
  }

  private fun isStaleGeneration(generation: Int): Boolean = generation != fetchGeneration
}

// Owned by one combine collector. SQLDelight emits a new list for every query result.
internal class StationProjection {
  private var rows: List<StationEntity>? = null
  private var origin: GeoPoint? = null
  private var projected = emptyList<Station>()

  fun merge(
    stations: List<StationEntity>,
    metadata: CacheMetadata?,
    city: City,
    session: StationsSession,
  ): StationsState {
    val location = session.userLocation ?: GeoPoint(city.defaultLatitude, city.defaultLongitude)
    if (session.hardFailure || metadata?.cityId != city.id || stations.isEmpty()) {
      rows = null
      projected = emptyList()
    } else if (rows !== stations || origin != location) {
      projected = stations.map { it.toDomain(location) }
      rows = stations
      origin = location
    }
    return mergeDbStationsState(projected, metadata, city, session)
  }
}

private fun mergeDbStationsState(
  stationsFromCache: List<Station>,
  metadata: CacheMetadata?,
  city: City,
  session: StationsSession,
): StationsState {
  val now = currentTimeMs()
  val lastUpdatedEpoch = metadata?.takeIf { it.cityId == city.id }?.lastUpdated

  if (session.hardFailure) {
    return StationsState(
      stations = emptyList(),
      isLoading = session.isLoading,
      errorMessage = session.errorMessage,
      userLocation = session.userLocation,
      lastUpdatedEpoch = lastUpdatedEpoch,
      dataSource = StationDataSource.Unavailable,
      freshness = DataFreshness.Unavailable,
      lastRefreshAttemptEpoch = session.lastRefreshAttemptEpoch,
      lastRefreshFailureEpoch = session.lastRefreshFailureEpoch,
    )
  }

  val stationsEmpty = stationsFromCache.isEmpty()
  val freshness =
    computeStationsFreshness(
      lastUpdatedEpoch = lastUpdatedEpoch,
      nowEpoch = now,
      servingCacheAfterFailure = session.servingCacheAfterFailure,
      stationsEmpty = stationsEmpty,
      hardFailure = false,
    )

  return StationsState(
    stations = stationsFromCache,
    isLoading = session.isLoading,
    errorMessage = session.errorMessage,
    userLocation = session.userLocation,
    lastUpdatedEpoch = lastUpdatedEpoch,
    dataSource = session.dataSource,
    freshness = freshness,
    lastRefreshAttemptEpoch = session.lastRefreshAttemptEpoch,
    lastRefreshFailureEpoch = session.lastRefreshFailureEpoch,
  )
}
