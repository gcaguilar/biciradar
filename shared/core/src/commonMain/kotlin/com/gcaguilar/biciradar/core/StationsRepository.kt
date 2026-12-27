package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.local.StationEntity
import com.gcaguilar.biciradar.core.local.toDomain
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val LOCATION_LOOKUP_TIMEOUT_MILLIS = 5_000L

interface StationsRepository {
  val state: StateFlow<StationsState>

  suspend fun loadIfNeeded()

  suspend fun forceRefresh()

  /**
   * Cancels in-flight requests, resets this city's state/cache and runs [change] while the city
   * gate is held. [change] must not re-enter this repository (or operations that wait on the same
   * city gate), or it will deadlock.
   */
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
  private var session = StationsSession()

  private var activeCityId: String? = null
  private var lastLoadedCityId: String? = null
  private var lastGoodLocation: GeoPoint? = null
  private var lastContentVersion = 0L
  private var lastCommittedGeneration = 0
  private var initialLoad: InitialLoad? = null
  private var nextGeneration = 0

  @kotlin.concurrent.Volatile private var fetchGeneration = 0

  private val activeRefreshes = mutableMapOf<Int, ActiveRefresh>()
  private val loadMutex = Mutex()
  private val availabilityMutex = Mutex()
  private val cityRequests = mutableSetOf<Job>()
  private val cityGate = Mutex()

  private class InitialLoad(
    val city: City,
    val generation: Int,
  ) {
    val result = CompletableDeferred<Unit>()
  }

  private class ActiveRefresh(
    val cityId: String,
    val result: CompletableDeferred<Boolean>,
    val job: Job,
  )

  private val useReactiveCache: Boolean = cacheManager.stationsFlow != null
  private val reactiveManager = cacheManager as? StationsCacheManagerImpl
  private val reactiveCacheFlow: Flow<StationsCacheSnapshot>? =
    if (useReactiveCache) {
      reactiveManager?.cacheSnapshotFlow
        ?: combine(
          cacheManager.stationsFlow!!,
          cacheManager.metadataFlow!!,
        ) { stations, metadata -> StationsCacheSnapshot(stations, metadata) }
    } else {
      null
    }
  private val projection = StationProjection()
  private var cacheObserverToken = 0L
  private var cacheObserverJob: Job? = null

  override val state: StateFlow<StationsState> = mutableState.asStateFlow()

  init {
    if (useReactiveCache) {
      startCacheObserverLocked()
    }
  }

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
    // change() runs while cityGate is held and must not re-enter this repository.
    withContext(NonCancellable) {
      cityGate.withLock {
        val pending = loadMutex.withLock { cityRequests.toList() }
        pending.forEach { it.cancel() }
        pending.joinAll()
        withCacheObserverPaused {
          loadMutex.withLock {
            activeCityId = null
            resetStateLocked()
          }
          change()
        }
      }
    }
  }

  private suspend fun prepareCityLocked(city: City) {
    val previousCityId = activeCityId
    if (previousCityId == city.id) return
    if (previousCityId != null) {
      withCacheObserverPaused {
        resetStateLocked()
        activeCityId = city.id
      }
    } else {
      activeCityId = city.id
    }
  }

  private suspend fun resetStateLocked() {
    initialLoad?.let { load ->
      load.result.completeExceptionally(CancellationException("City changed"))
    }
    initialLoad = null
    activeRefreshes.values.forEach { refresh -> refresh.result.complete(false) }
    activeRefreshes.clear()
    lastLoadedCityId = null
    lastGoodLocation = null
    fetchGeneration = ++nextGeneration
    lastContentVersion++
    lastCommittedGeneration = 0
    session = StationsSession()
    mutableState.value = StationsState(isLoading = false)
    cacheManager.clear()
  }

  private fun startCacheObserverLocked() {
    if (!useReactiveCache) return
    val token = ++cacheObserverToken
    cacheObserverJob?.cancel()
    cacheObserverJob =
      scope.launch {
        combine(
          reactiveCacheFlow!!,
          settingsRepository.selectedCity,
        ) { snapshot, city -> snapshot to city }
          .collect { (snapshot, city) ->
            loadMutex.withLock {
              if (token != cacheObserverToken) return@collect
              mutableState.value = projection.merge(snapshot.stations, snapshot.metadata, city, session)
            }
          }
      }
  }

  private fun stopCacheObserverLocked() {
    if (!useReactiveCache) return
    cacheObserverToken++
    cacheObserverJob?.cancel()
    cacheObserverJob = null
  }

  private suspend fun <T> withCacheObserverPaused(block: suspend () -> T): T {
    if (!useReactiveCache) return block()
    stopCacheObserverLocked()
    return try {
      block()
    } finally {
      startCacheObserverLocked()
    }
  }

  private suspend fun readCacheSnapshot(): StationsCacheSnapshot? {
    if (!useReactiveCache) return null
    reactiveManager?.let { return it.readSnapshot() }
    val stationsFlow = cacheManager.stationsFlow ?: return null
    val metadataFlow = cacheManager.metadataFlow ?: return null
    return StationsCacheSnapshot(stationsFlow.first(), metadataFlow.first())
  }

  private suspend fun publishReactiveStateLocked(city: City) {
    if (!useReactiveCache) return
    val snapshot = readCacheSnapshot() ?: return
    mutableState.value = projection.merge(snapshot.stations, snapshot.metadata, city, session)
  }

  private fun fallbackLocationLocked(city: City): GeoPoint =
    lastGoodLocation ?: GeoPoint(city.defaultLatitude, city.defaultLongitude)

  override suspend fun forceRefresh() = cityRequest { refreshCurrentCity() }

  private suspend fun refreshCurrentCity() {
    val attemptAt = currentTimeMs()
    val city = settingsRepository.currentSelectedCity()
    val requestJob = currentCoroutineContext().job
    val generation =
      loadMutex.withLock {
        prepareCityLocked(city)
        val reserved = ++nextGeneration
        fetchGeneration = reserved
        activeRefreshes[reserved] =
          ActiveRefresh(
            cityId = city.id,
            result = CompletableDeferred(),
            job = requestJob,
          )
        updateLoadingState(
          isLoading = true,
          errorMessage = null,
          lastRefreshAttemptEpoch = attemptAt,
          userLocation = null,
        )
        reserved
      }

    var completedNormally = false
    try {
      val currentLocation = fetchCurrentLocation()
      if (isStaleGeneration(generation)) {
        completedNormally = true
        return
      }
      var shouldFetch = false
      var origin = GeoPoint(city.defaultLatitude, city.defaultLongitude)
      loadMutex.withLock {
        if (isStaleGeneration(generation) || settingsRepository.currentSelectedCity().id != city.id) {
          return@withLock
        }
        if (currentLocation != null) {
          lastGoodLocation = currentLocation
        }
        updateLoadingState(
          isLoading = true,
          errorMessage = null,
          lastRefreshAttemptEpoch = attemptAt,
          userLocation = currentLocation,
        )
        origin = currentLocation ?: fallbackLocationLocked(city)
        shouldFetch = true
      }
      if (!shouldFetch) {
        completedNormally = true
        return
      }
      refreshStations(
        origin = origin,
        currentLocation = currentLocation,
        city = city,
        generation = generation,
      )
      completedNormally = true
    } finally {
      withContext(NonCancellable) {
        loadMutex.withLock {
          clearLoadingIfCurrentLocked(generation)
          val wasCurrent = generation == fetchGeneration
          val refresh = activeRefreshes.remove(generation)
          refresh?.result?.complete(completedNormally && wasCurrent)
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
        prepareCityLocked(city)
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
    while (true) {
      var waitFor: CompletableDeferred<Boolean>? = null
      var shouldFetch = false
      loadMutex.withLock {
        if (settingsRepository.currentSelectedCity().id != city.id) return
        if (lastLoadedCityId == city.id) return
        if (lastCommittedGeneration > load.generation) return

        val activeEntry =
          activeRefreshes.entries
            .filter { (_, refresh) -> refresh.cityId == city.id && refresh.job.isActive }
            .maxByOrNull { (generation, _) -> generation }
        if (activeEntry != null) {
          waitFor = activeEntry.value.result
          return@withLock
        }

        fetchGeneration = load.generation
        if (currentLocation != null) {
          lastGoodLocation = currentLocation
        }
        updateLoadingState(
          isLoading = true,
          errorMessage = null,
          lastRefreshAttemptEpoch = currentTimeMs(),
          userLocation = currentLocation,
        )
        if (cacheManager.isFresh(city.id)) {
          handleCacheHitLocked(currentLocation, city)
          return
        }
        shouldFetch = true
      }

      val awaiting = waitFor
      if (awaiting != null) {
        val completed = awaiting.await()
        if (completed) return
        continue
      }
      if (!shouldFetch) return

      val origin = currentLocation ?: loadMutex.withLock { fallbackLocationLocked(city) }
      refreshStations(
        origin = origin,
        currentLocation = currentLocation,
        city = city,
        generation = load.generation,
      )
      return
    }
  }

  override suspend fun refreshAvailability(stationIds: List<String>) = cityRequest { updateAvailability(stationIds) }

  private suspend fun updateAvailability(stationIds: List<String>) {
    if (stationIds.isEmpty()) return
    availabilityMutex.withLock {
      val city = settingsRepository.currentSelectedCity()
      val versionAtStart =
        loadMutex.withLock {
          prepareCityLocked(city)
          lastContentVersion
        }

      val availability =
        runCatchingCancellable {
          remoteDataSource.fetchAvailability(stationIds)
        }.onFailure { error ->
          logger.logNetworkFailure("StationsRepository", "Failed to refresh station availability", error)
        }.getOrNull() ?: return

      if (availability.isEmpty()) return

      val refreshedAt = currentTimeMs()
      loadMutex.withLock {
        if (lastContentVersion != versionAtStart) return
        if (settingsRepository.currentSelectedCity().id != city.id) return
        if (activeCityId != city.id) return

        val hasActiveData =
          if (useReactiveCache) {
            cacheManager.lastUpdated(city.id) != null
          } else {
            mutableState.value.stations.isNotEmpty()
          }
        if (!hasActiveData) return

        withContext(NonCancellable) {
          withCacheObserverPaused {
            cacheManager.updateAvailability(
              availability.mapValues { (_, value) -> value.bikesAvailable to value.slotsFree },
              refreshedAt,
            )
            applyAvailabilityUpdateLocked(city, availability, refreshedAt)
            lastContentVersion++
          }
        }
      }
    }
  }

  override fun stationById(stationId: String): Station? = state.value.stations.firstOrNull { it.id == stationId }

  // Helper methods

  private suspend fun fetchCurrentLocation(): GeoPoint? =
    withTimeoutOrNull(LOCATION_LOOKUP_TIMEOUT_MILLIS) {
      runCatchingCancellable { locationProvider.currentLocation() }.getOrNull()
    }

  private fun updateLoadingState(
    isLoading: Boolean,
    errorMessage: String?,
    lastRefreshAttemptEpoch: Long,
    userLocation: GeoPoint?,
  ) {
    session =
      session.copy(
        isLoading = isLoading,
        errorMessage = errorMessage,
        lastRefreshAttemptEpoch = lastRefreshAttemptEpoch,
        userLocation = userLocation ?: session.userLocation,
      )
    mutableState.update {
      it.copy(
        isLoading = isLoading,
        errorMessage = errorMessage,
        lastRefreshAttemptEpoch = lastRefreshAttemptEpoch,
        userLocation = userLocation ?: it.userLocation,
      )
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
        handleFetchFailure(error, currentLocation, city, generation)
      }
  }

  private suspend fun handleCacheHitLocked(
    currentLocation: GeoPoint?,
    city: City,
  ) {
    withContext(NonCancellable) {
      val lastUpdatedEpoch = cacheManager.lastUpdated(city.id)
      val now = currentTimeMs()
      session =
        StationsSession(
          isLoading = false,
          errorMessage = null,
          userLocation = currentLocation,
          lastRefreshAttemptEpoch = session.lastRefreshAttemptEpoch,
          lastRefreshFailureEpoch = null,
          dataSource = StationDataSource.Cache,
          servingCacheAfterFailure = false,
          hardFailure = false,
        )

      if (useReactiveCache) {
        publishReactiveStateLocked(city)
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
      lastContentVersion++
    }
  }

  private suspend fun handleFetchSuccess(
    stations: List<Station>,
    currentLocation: GeoPoint?,
    city: City,
    generation: Int,
  ) {
    loadMutex.withLock {
      if (generation != fetchGeneration) return
      if (settingsRepository.currentSelectedCity().id != city.id) return

      withContext(NonCancellable) {
        withCacheObserverPaused {
          val cityId = city.id
          val now = currentTimeMs()
          session =
            StationsSession(
              isLoading = false,
              errorMessage = null,
              userLocation = currentLocation,
              lastRefreshAttemptEpoch = now,
              lastRefreshFailureEpoch = null,
              dataSource = StationDataSource.Network,
              servingCacheAfterFailure = false,
              hardFailure = false,
            )
          cacheManager.save(cityId, stations)
          if (useReactiveCache) {
            publishReactiveStateLocked(city)
          } else {
            val lastUpdatedEpoch = now.takeIf { stations.isNotEmpty() }
            mutableState.value =
              StationsState(
                stations = stations,
                isLoading = false,
                userLocation = currentLocation,
                lastUpdatedEpoch = lastUpdatedEpoch,
                dataSource = StationDataSource.Network,
                freshness =
                  computeStationsFreshness(
                    lastUpdatedEpoch = lastUpdatedEpoch,
                    nowEpoch = now,
                    servingCacheAfterFailure = false,
                    stationsEmpty = stations.isEmpty(),
                    hardFailure = false,
                  ),
                lastRefreshAttemptEpoch = now,
                lastRefreshFailureEpoch = null,
              )
          }
          lastLoadedCityId = cityId
          lastContentVersion++
          lastCommittedGeneration = maxOf(lastCommittedGeneration, generation)
        }
      }
    }
  }

  private suspend fun handleFetchFailure(
    error: Throwable,
    currentLocation: GeoPoint?,
    city: City,
    generation: Int,
  ) {
    loadMutex.withLock {
      if (generation != fetchGeneration) return
      if (settingsRepository.currentSelectedCity().id != city.id) return

      logger.logNetworkFailure(
        "StationsRepository",
        "Failed to fetch stations for ${city.id}",
        error,
      )

      withContext(NonCancellable) {
        val lastUpdatedEpoch = cacheManager.lastUpdated(city.id)
        val now = currentTimeMs()

        if (lastUpdatedEpoch != null) {
          session =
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
          if (useReactiveCache) {
            publishReactiveStateLocked(city)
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
          lastLoadedCityId = city.id
          lastContentVersion++
          lastCommittedGeneration = maxOf(lastCommittedGeneration, generation)
        } else {
          val errorMessage = error.message ?: "No se pudo cargar BiciRadar."
          session =
            StationsSession(
              isLoading = false,
              errorMessage = errorMessage,
              userLocation = currentLocation,
              lastRefreshAttemptEpoch = now,
              lastRefreshFailureEpoch = now,
              dataSource = StationDataSource.Unavailable,
              servingCacheAfterFailure = false,
              hardFailure = true,
            )
          if (useReactiveCache) {
            mutableState.value = projection.merge(emptyList(), null, city, session)
          } else {
            mutableState.value =
              StationsState(
                stations = emptyList(),
                isLoading = false,
                errorMessage = errorMessage,
                userLocation = currentLocation,
                lastUpdatedEpoch = null,
                dataSource = StationDataSource.Unavailable,
                freshness = DataFreshness.Unavailable,
                lastRefreshAttemptEpoch = now,
                lastRefreshFailureEpoch = now,
              )
          }
          lastContentVersion++
          lastCommittedGeneration = maxOf(lastCommittedGeneration, generation)
        }
      }
    }
  }

  private suspend fun applyAvailabilityUpdateLocked(
    city: City,
    availability: Map<String, StationAvailability>,
    refreshedAt: Long,
  ) {
    session =
      session.copy(
        lastRefreshAttemptEpoch = refreshedAt,
        lastRefreshFailureEpoch = null,
        dataSource = StationDataSource.Network,
        servingCacheAfterFailure = false,
        hardFailure = false,
        errorMessage = null,
      )
    if (useReactiveCache) {
      publishReactiveStateLocked(city)
    } else {
      mutableState.update { current ->
        val updatedStations =
          current.stations.map { station ->
            val updated = availability[station.id]
            if (updated == null) {
              station
            } else {
              station.copy(
                bikesAvailable = updated.bikesAvailable,
                slotsFree = updated.slotsFree,
                updatedAtEpoch = refreshedAt,
              )
            }
          }
        current.copy(
          stations = updatedStations,
          dataSource = StationDataSource.Network,
          lastRefreshAttemptEpoch = refreshedAt,
          lastRefreshFailureEpoch = null,
          errorMessage = null,
        )
      }
    }
  }

  private fun clearLoadingIfCurrentLocked(generation: Int) {
    if (isStaleGeneration(generation)) return
    session = session.copy(isLoading = false)
    mutableState.update { it.copy(isLoading = false) }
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
