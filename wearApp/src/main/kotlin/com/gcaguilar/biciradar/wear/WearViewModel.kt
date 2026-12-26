package com.gcaguilar.biciradar.wear

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.BootstrapSession
import com.gcaguilar.biciradar.core.DEFAULT_SURFACE_MONITORING_DURATION_SECONDS
import com.gcaguilar.biciradar.core.FindStationById
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.LocalNotifier
import com.gcaguilar.biciradar.core.ObserveFavorites
import com.gcaguilar.biciradar.core.ObserveStationsState
import com.gcaguilar.biciradar.core.ObserveSurfaceMonitoring
import com.gcaguilar.biciradar.core.ObserveSurfaceSnapshot
import com.gcaguilar.biciradar.core.RefreshStationAvailability
import com.gcaguilar.biciradar.core.RefreshStationDataIfNeeded
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.SharedGraph
import com.gcaguilar.biciradar.core.StartStationMonitoring
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StopStationMonitoring
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.SurfaceMonitoringRepository
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceSnapshotBundle
import com.gcaguilar.biciradar.core.SyncFavoritesFromPeer
import com.gcaguilar.biciradar.core.ToggleFavoriteStation
import com.gcaguilar.biciradar.core.TripMonitoringFailure
import com.gcaguilar.biciradar.core.WatchMonitoringBridge
import com.gcaguilar.biciradar.core.WatchMonitoringCommandResult
import com.gcaguilar.biciradar.wear.ongoing.MonitoringOngoingActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal enum class WearTab(
  @StringRes val labelRes: Int,
  val testTag: String,
) {
  Cercanas(R.string.wear_tab_nearby, WearTestTags.TabNearby),
  Favoritas(R.string.wear_tab_favorites, WearTestTags.TabFavorites),
}

internal data class WearRootUiState(
  val stations: List<Station> = emptyList(),
  val isLoading: Boolean = false,
  val errorMessage: String? = null,
  val feedbackMessage: String? = null,
  val feedbackNonce: Int = 0,
  val favoriteIds: Set<String> = emptySet(),
  val homeStationId: String? = null,
  val workStationId: String? = null,
  val surfaceBundle: SurfaceSnapshotBundle? = null,
  val activeMonitoring: SurfaceMonitoringSession? = null,
  val selectedStationId: String? = null,
  val currentTab: WearTab = WearTab.Cercanas,
  val canRouteOnWatch: Boolean = false,
  val canRouteInPhone: Boolean = false,
  val showLoading: Boolean = true,
)

internal class WearViewModel(
  private val appContext: Context,
  private val observeStationsState: ObserveStationsState,
  private val observeFavorites: ObserveFavorites,
  private val observeSurfaceMonitoring: ObserveSurfaceMonitoring,
  private val observeSurfaceSnapshot: ObserveSurfaceSnapshot,
  private val bootstrapSession: BootstrapSession,
  private val syncFavoritesFromPeer: SyncFavoritesFromPeer,
  private val toggleFavoriteStation: ToggleFavoriteStation,
  private val refreshStationDataIfNeeded: RefreshStationDataIfNeeded,
  private val refreshStationAvailability: RefreshStationAvailability,
  private val findStationById: FindStationById,
  private val startStationMonitoring: StartStationMonitoring,
  private val stopStationMonitoring: StopStationMonitoring,
  private val routeLauncher: RouteLauncher,
  private val watchMonitoringBridge: WatchMonitoringBridge,
  private val surfaceMonitoringRepository: SurfaceMonitoringRepository,
  private val localNotifier: LocalNotifier,
) : ViewModel() {
  private val _uiState = MutableStateFlow(WearRootUiState(showLoading = true))
  val uiState: StateFlow<WearRootUiState> = _uiState.asStateFlow()

  private val text: WearText = ContextWearText(appContext)
  private val ongoingActivity = MonitoringOngoingActivity(appContext)
  private val phoneRouteRequester = WearPhoneRouteRequester(appContext)

  private var latestStations: List<Station> = emptyList()
  private var latestIsLoading: Boolean = false
  private var latestErrorMessage: String? = null
  private var latestFavoriteIds: Set<String> = emptySet()
  private var latestHomeStationId: String? = null
  private var latestWorkStationId: String? = null
  private var latestSurfaceBundle: SurfaceSnapshotBundle? = null
  private var latestActiveMonitoring: SurfaceMonitoringSession? = null
  private var latestFeedbackMessage: String? = null
  private var latestFeedbackNonce: Int = 0
  private var selectedStationId: String? = null
  private var currentTab: WearTab = WearTab.Cercanas
  private var canRouteOnWatch: Boolean = canLaunchWatchRoute()
  private var canRouteInPhone: Boolean = phoneRouteRequester.isRouteAvailable()
  private var initialLoadCompleted: Boolean = false

  private val refreshStateMutex = Mutex()
  private var refreshWorkerActive: Boolean = false
  private var pendingRefreshForce: Boolean = false
  private val pendingRefreshWaiters = mutableListOf<CompletableDeferred<Unit>>()
  private val monitoringCommandMutex = Mutex()

  init {
    phoneRouteRequester.setOnAvailabilityChanged { available ->
      viewModelScope.launch {
        if (canRouteInPhone != available) {
          canRouteInPhone = available
          publishUiState()
        }
      }
    }

    viewModelScope.launch {
      observeStationsState.state.collect { state ->
        latestStations = state.stations
        latestIsLoading = state.isLoading
        latestErrorMessage = state.errorMessage
        publishUiState()
      }
    }

    viewModelScope.launch {
      observeFavorites.favoriteIds.collect { ids ->
        latestFavoriteIds = ids
        publishUiState()
      }
    }

    viewModelScope.launch {
      observeFavorites.homeStationId.collect { homeStationId ->
        latestHomeStationId = homeStationId
        publishUiState()
      }
    }

    viewModelScope.launch {
      observeFavorites.workStationId.collect { workStationId ->
        latestWorkStationId = workStationId
        publishUiState()
      }
    }

    viewModelScope.launch {
      observeSurfaceMonitoring.state.collect { sessions ->
        val active = sessions.values.firstOrNull { it.isActive }
        // El teléfono es la fuente de verdad: si ya no queda sesión, la
        // cuenta atrás del reloj (y su ongoing activity) también termina.
        if (latestActiveMonitoring != null && active == null) {
          ongoingActivity.stop()
        }
        latestActiveMonitoring = active
        publishUiState()
      }
    }

    viewModelScope.launch {
      watchMonitoringBridge.commandResults.collect(::onMonitoringCommandResult)
    }

    viewModelScope.launch {
      observeSurfaceSnapshot.bundle.collect { bundle ->
        latestSurfaceBundle = bundle
        publishUiState()
      }
    }

    viewModelScope.launch {
      try {
        bootstrapSession.execute()
        refreshWearSurface(appContext)
      } finally {
        initialLoadCompleted = true
        publishUiState()
      }
    }
  }

  /**
   * Refresco periódico de la superficie del reloj. Lo arranca la UI sólo mientras la
   * pantalla está en primer plano (`repeatOnLifecycle(RESUMED)`) para no gastar batería
   * ni red con la pantalla apagada.
   */
  suspend fun runPeriodicRefresh() {
    while (true) {
      delay(60_000)
      try {
        refreshWearSurface(appContext)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        // Se reintenta en el siguiente ciclo; la UI conserva el último estado.
      }
    }
  }

  override fun onCleared() {
    phoneRouteRequester.clear()
    super.onCleared()
  }

  fun onPermissionRefresh(refreshKey: Int) {
    if (refreshKey <= 0) return
    viewModelScope.launch {
      refreshWearSurface(appContext)
    }
  }

  fun onLaunchStationRequested(stationId: String?) {
    selectedStationId = stationId
    publishUiState()
  }

  fun onStationSelected(stationId: String) {
    selectedStationId = stationId
    publishUiState()
  }

  fun onBackFromStationDetail() {
    selectedStationId = null
    publishUiState()
  }

  fun onTabSelected(tab: WearTab) {
    currentTab = tab
    publishUiState()
  }

  fun onLaunchTabRequested(tab: WearTab?) {
    if (tab == null) return
    selectedStationId = null
    currentTab = tab
    publishUiState()
  }

  fun onRetry() {
    viewModelScope.launch {
      refreshStationDataIfNeeded.execute()
    }
  }

  fun onRefresh() {
    viewModelScope.launch {
      refreshWearSurface(appContext, forceRefresh = true)
    }
  }

  fun onToggleFavorite(stationId: String) {
    viewModelScope.launch {
      toggleFavoriteStation.execute(stationId)
      refreshWearSurface(appContext)
    }
  }

  fun onToggleMonitoring(stationId: String) {
    viewModelScope.launch {
      monitoringCommandMutex.withLock {
        if (latestActiveMonitoring?.stationId == stationId) {
          stopStationMonitoring.execute(clear = true)
          watchMonitoringBridge.requestStop(stationId)
          ongoingActivity.stop()
        } else {
          startMonitoring(stationId)
        }
        FavoriteStationTileService.requestUpdate(appContext)
        NearbyStationsTileService.requestUpdate(appContext)
      }
    }
  }

  fun onStartMonitoringFavorite(stationId: String) {
    viewModelScope.launch {
      monitoringCommandMutex.withLock {
        startMonitoring(stationId)
        FavoriteStationTileService.requestUpdate(appContext)
        NearbyStationsTileService.requestUpdate(appContext)
      }
    }
  }

  /**
   * El reloj no tiene sesión Auth0 ni token push propios: la sesión es solo
   * visual y el teléfono es quien abre la ventana que avisa. La ongoing activity
   * se arranca antes de pedirlo para que un fallo inmediato (sin teléfono) la
   * retire siempre después y no quede colgada.
   */
  private suspend fun startMonitoring(stationId: String) {
    val canNotify =
      runCatching { localNotifier.requestPermission() }
        .onFailure { if (it is CancellationException) throw it }
        .getOrDefault(true)
    startStationMonitoring.execute(stationId = stationId, openWindow = false)
    if (canNotify) {
      findStationById.execute(stationId)?.let { station ->
        ongoingActivity.start(
          stationId = stationId,
          stationName = station.name,
          remainingSeconds = DEFAULT_SURFACE_MONITORING_DURATION_SECONDS,
          kind = SurfaceMonitoringKind.Docks,
        )
      }
    }
    watchMonitoringBridge.requestStart(
      stationId = stationId,
      durationSeconds = DEFAULT_SURFACE_MONITORING_DURATION_SECONDS,
      kind = SurfaceMonitoringKind.Docks,
    )
  }

  /** El teléfono no pudo vigilar: retira la cuenta atrás local y explica por qué. */
  private suspend fun onMonitoringCommandResult(result: WatchMonitoringCommandResult) {
    if (result.success) return
    val stationId = result.stationId ?: return
    stopStationMonitoring.execute(clear = false, stationId = stationId)
    ongoingActivity.stop()
    FavoriteStationTileService.requestUpdate(appContext)
    NearbyStationsTileService.requestUpdate(appContext)
    val messageRes =
      when {
        result.phoneUnreachable -> R.string.wear_feedback_phone_unreachable
        result.failure == TripMonitoringFailure.SignInRequired -> R.string.wear_feedback_sign_in
        result.failure == TripMonitoringFailure.NotificationsUnavailable -> R.string.wear_feedback_notifications
        result.failure == TripMonitoringFailure.BackendUnavailable -> R.string.wear_feedback_backend
        else -> R.string.wear_feedback_monitor_failed
      }
    emitFeedback(text.get(messageRes))
  }

  fun onStopMonitoring() {
    viewModelScope.launch {
      monitoringCommandMutex.withLock {
        stopStationMonitoring.execute(clear = true)
        watchMonitoringBridge.requestStop(stationId = null)
        ongoingActivity.stop()
        FavoriteStationTileService.requestUpdate(appContext)
        NearbyStationsTileService.requestUpdate(appContext)
      }
    }
  }

  fun onRoute(stationId: String) {
    val station = findStationById.execute(stationId) ?: return
    if (!canRouteOnWatch) {
      emitFeedback(text.get(R.string.wear_feedback_no_maps))
      return
    }
    routeLauncher.launch(station)
  }

  fun onRouteInPhone(stationId: String) {
    viewModelScope.launch {
      if (!canRouteInPhone) {
        emitFeedback(text.get(R.string.wear_feedback_open_phone))
        return@launch
      }
      val requested = phoneRouteRequester.requestRoute(stationId)
      if (!requested) {
        canRouteInPhone = phoneRouteRequester.isRouteAvailable()
        emitFeedback(text.get(R.string.wear_feedback_route_failed))
        publishUiState()
      }
    }
  }

  fun onFeedbackConsumed() {
    latestFeedbackMessage = null
    publishUiState()
  }

  private fun publishUiState() {
    _uiState.value =
      WearRootUiState(
        stations = latestStations,
        isLoading = latestIsLoading,
        errorMessage = latestErrorMessage,
        feedbackMessage = latestFeedbackMessage,
        feedbackNonce = latestFeedbackNonce,
        favoriteIds = latestFavoriteIds,
        homeStationId = latestHomeStationId,
        workStationId = latestWorkStationId,
        surfaceBundle = latestSurfaceBundle,
        activeMonitoring = latestActiveMonitoring,
        selectedStationId = selectedStationId,
        currentTab = currentTab,
        canRouteOnWatch = canRouteOnWatch,
        canRouteInPhone = canRouteInPhone,
        showLoading = latestIsLoading || !initialLoadCompleted,
      )
  }

  private suspend fun refreshWearSurface(
    context: Context,
    forceRefresh: Boolean = false,
  ) {
    val completion = CompletableDeferred<Unit>()
    var startWorker = false
    refreshStateMutex.withLock {
      pendingRefreshForce = pendingRefreshForce || forceRefresh
      pendingRefreshWaiters += completion
      if (!refreshWorkerActive) {
        refreshWorkerActive = true
        startWorker = true
      }
    }
    if (startWorker) {
      viewModelScope.launch { drainRefreshRequests(context) }
    }
    completion.await()
  }

  /**
   * Serializa los refrescos de la superficie: si llegan peticiones mientras hay uno en
   * curso se agrupan en un único refresco posterior, conservando `forceRefresh`. Así una
   * petición de permiso que coincide con el arranque no se pierde ni duplica llamadas.
   */
  private suspend fun drainRefreshRequests(context: Context) {
    var currentWaiters: List<CompletableDeferred<Unit>> = emptyList()
    var workerReleased = false
    try {
      while (true) {
        var forceRefresh = false
        var waiters: List<CompletableDeferred<Unit>> = emptyList()
        var done = false
        refreshStateMutex.withLock {
          if (pendingRefreshWaiters.isEmpty()) {
            refreshWorkerActive = false
            workerReleased = true
            done = true
          } else {
            forceRefresh = pendingRefreshForce
            pendingRefreshForce = false
            waiters = pendingRefreshWaiters.toList()
            pendingRefreshWaiters.clear()
          }
        }
        if (done) return
        currentWaiters = waiters
        var failure: Throwable? = null
        try {
          performRefreshWearSurface(context, forceRefresh)
        } catch (cancellation: CancellationException) {
          currentWaiters = emptyList()
          waiters.forEach { it.cancel(cancellation) }
          throw cancellation
        } catch (error: Throwable) {
          failure = error
        }
        currentWaiters = emptyList()
        waiters.forEach { waiter ->
          if (failure == null) {
            waiter.complete(Unit)
          } else {
            waiter.completeExceptionally(failure)
          }
        }
      }
    } finally {
      if (!workerReleased) {
        withContext(NonCancellable) {
          refreshStateMutex.withLock {
            refreshWorkerActive = false
            pendingRefreshForce = false
            val pendingWaiters = pendingRefreshWaiters.toList()
            pendingRefreshWaiters.clear()
            currentWaiters.forEach { it.cancel() }
            pendingWaiters.forEach { it.cancel() }
          }
        }
      }
    }
  }

  private suspend fun performRefreshWearSurface(
    context: Context,
    forceRefresh: Boolean,
  ) {
    syncFavoritesFromPeer.execute()
    // Espeja las sesiones reales del teléfono (puede haber terminado por push).
    watchMonitoringBridge.latestSessions()?.let { sessions ->
      surfaceMonitoringRepository.applyRemoteSessions(sessions)
    }
    canRouteOnWatch = canLaunchWatchRoute()
    canRouteInPhone = phoneRouteRequester.isRouteAvailable()
    if (forceRefresh) {
      refreshStationDataIfNeeded.execute(forceRefresh = true)
    } else {
      refreshStationDataIfNeeded.execute()
      val stationIds = latestStations.take(10).map { it.id }
      if (stationIds.isNotEmpty()) {
        refreshStationAvailability.execute(stationIds)
      }
    }
    FavoriteStationTileService.requestUpdate(context)
    NearbyStationsTileService.requestUpdate(context)
    publishUiState()
  }

  private fun emitFeedback(message: String) {
    latestFeedbackMessage = message
    latestFeedbackNonce += 1
    publishUiState()
  }

  private fun canLaunchWatchRoute(): Boolean =
    hasActivityForNavigation(
      googleNavigationUri(destination = FALLBACK_ROUTE_DESTINATION, mode = "w"),
      packageName = GOOGLE_MAPS_PACKAGE,
    ) ||
      hasActivityForNavigation(geoFallbackUri(destination = FALLBACK_ROUTE_DESTINATION))

  private fun hasActivityForNavigation(
    uri: Uri,
    packageName: String? = null,
  ): Boolean {
    val intent =
      Intent(Intent.ACTION_VIEW, uri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        packageName?.let(::setPackage)
      }
    return intent.resolveActivity(appContext.packageManager) != null
  }

  private fun googleNavigationUri(
    destination: GeoPoint,
    mode: String,
  ): Uri = Uri.parse("google.navigation:q=${destination.latitude},${destination.longitude}&mode=$mode")

  private fun geoFallbackUri(destination: GeoPoint): Uri =
    Uri.parse("geo:${destination.latitude},${destination.longitude}")

  private companion object {
    const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"
    val FALLBACK_ROUTE_DESTINATION = GeoPoint(latitude = 41.6488, longitude = -0.8891)
  }
}

internal class WearViewModelFactory(
  private val appContext: Context,
  private val graph: SharedGraph,
  private val watchMonitoringBridge: WatchMonitoringBridge,
  private val localNotifier: LocalNotifier,
) {
  fun create(): WearViewModel =
    WearViewModel(
      appContext = appContext.applicationContext,
      observeStationsState = graph.observeStationsState,
      observeFavorites = graph.observeFavorites,
      observeSurfaceMonitoring = graph.observeSurfaceMonitoring,
      observeSurfaceSnapshot = graph.observeSurfaceSnapshot,
      bootstrapSession = graph.bootstrapSession,
      syncFavoritesFromPeer = graph.syncFavoritesFromPeer,
      toggleFavoriteStation = graph.toggleFavoriteStation,
      refreshStationDataIfNeeded = graph.refreshStationDataIfNeeded,
      refreshStationAvailability = graph.refreshStationAvailability,
      findStationById = graph.findStationById,
      startStationMonitoring = graph.startStationMonitoring,
      stopStationMonitoring = graph.stopStationMonitoring,
      routeLauncher = graph.routeLauncher,
      watchMonitoringBridge = watchMonitoringBridge,
      surfaceMonitoringRepository = graph.surfaceMonitoringRepository,
      localNotifier = localNotifier,
    )
}
