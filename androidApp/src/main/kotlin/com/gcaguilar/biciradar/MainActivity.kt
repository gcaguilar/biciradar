package com.gcaguilar.biciradar

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.auth0.android.provider.WebAuthProvider
import com.gcaguilar.biciradar.core.AppUpdateFlowOutcome
import com.gcaguilar.biciradar.core.SharedGraph
import com.gcaguilar.biciradar.mobileui.BiziMobileApp
import com.gcaguilar.biciradar.mobileui.LocalAndroidStationMapRenderer
import com.gcaguilar.biciradar.mobileui.navigation.AssistantLaunchRequest
import com.gcaguilar.biciradar.mobileui.navigation.MobileLaunchRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

/**
 * MainActivity que usa BiziAppGraph para obtener dependencias.
 *
 * Esto elimina:
 * - Creación duplicada de PlatformBindings
 * - Creación duplicada de SharedGraph
 * - Holders temporales para Services
 */
class MainActivity : ComponentActivity() {
  // Acceso al grafo singleton inicializado en Application
  private val graph: SharedGraph
    get() = BiziAppGraph.graph

  private val platformBindings
    get() = BiziAppGraph.platformBindings

  private var locationPermissionContinuation: kotlin.coroutines.Continuation<Boolean>? = null
  private val locationPermissionLauncher =
    registerForActivityResult(
      ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
      val granted = results.values.any { it }
      locationPermissionContinuation?.resume(granted)
      locationPermissionContinuation = null
    }

  // Coroutine continuation resumed when the user responds to the POST_NOTIFICATIONS dialog.
  private var notificationPermissionContinuation: kotlin.coroutines.Continuation<Boolean>? = null
  private val notificationPermissionLauncher =
    registerForActivityResult(
      ActivityResultContracts.RequestPermission(),
    ) { granted ->
      notificationPermissionContinuation?.resume(granted)
      notificationPermissionContinuation = null
    }

  private val appUpdateLauncher =
    registerForActivityResult(
      ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
      val outcome =
        when (result.resultCode) {
          Activity.RESULT_OK -> AppUpdateFlowOutcome.Accepted
          Activity.RESULT_CANCELED -> AppUpdateFlowOutcome.Rejected
          else -> AppUpdateFlowOutcome.Failed
        }
      platformBindings.reportAppUpdateFlowResult(outcome)
    }

  /** Tracks whether the Activity has been stopped at least once, so we only
   *  force-refresh station data (including location) when returning from background,
   *  not on the initial launch where BiziMobileApp already bootstraps everything. */
  private var hasBeenStopped = false

  private var launchRequest by mutableStateOf<MobileLaunchRequest?>(null)
  private var assistantLaunchRequest by mutableStateOf<AssistantLaunchRequest?>(null)
  private var startupReady by mutableStateOf(false)

  /** Coroutine scope used to observe monitoring and surface snapshots. */
  private var appSurfaceScope: CoroutineScope? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    installSplashScreen().setKeepOnScreenCondition { !startupReady }
    super.onCreate(savedInstanceState)
    platformBindings.appUpdateLauncher = appUpdateLauncher

    platformBindings.bindLocationPermissionRequester {
      if (hasLocationPermission()) {
        return@bindLocationPermissionRequester true
      }
      suspendCoroutine { cont ->
        locationPermissionContinuation = cont
        locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      platformBindings.bindNotificationPermissionRequester {
        if (ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
          ) == PackageManager.PERMISSION_GRANTED
        ) {
          return@bindNotificationPermissionRequester true
        }
        suspendCoroutine { cont ->
          notificationPermissionContinuation = cont
          notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
      }
    }

    // Complete an Auth0 WebAuth redirect that started before process death.
    // Only VIEW intents with data can carry an authorization callback; skipping the call on
    // normal launcher starts avoids loading the Auth0 SDK on the cold-start path.
    if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
      runCatching { WebAuthProvider.resume(intent) }
    }

    applyLaunchPayload(intent)
    reportShortcutUsedDeferred(intent)

    setContent {
      LaunchedEffect(Unit) {
        withFrameNanos { }
        // Widget reconciliation and scheduling used to run synchronously in Application.onCreate.
        withContext(Dispatchers.IO) {
          runCatching {
            WidgetRefreshWorker.reconcile(applicationContext)
            WidgetRefreshWorker.scheduleImmediate(applicationContext)
          }
        }
      }
      val stationMapRenderer = remember { loadAndroidStationMapRenderer() }
      CompositionLocalProvider(
        LocalAndroidStationMapRenderer provides stationMapRenderer,
      ) {
        BiziMobileApp(
          platformBindings = platformBindings,
          graph = graph,
          launchRequest = launchRequest,
          assistantLaunchRequest = assistantLaunchRequest,
          onSurfaceMonitoringRepositoryReady = { wireMonitoringService() },
          onSurfaceSnapshotRepositoryReady = { wireWidgets() },
          onStartupReadyChanged = { ready -> startupReady = ready },
          useInAppStartupSplash = false,
        )
      }
    }
  }

  override fun onStart() {
    super.onStart()
    platformBindings.attachExperienceActivity(this)
    if (hasBeenStopped) {
      lifecycleScope.launch {
        runCatching { graph.refreshStationDataIfNeeded.execute(forceRefresh = true) }
          .onFailure { if (it is CancellationException) throw it }
      }
    }
  }

  override fun onStop() {
    hasBeenStopped = true
    platformBindings.attachExperienceActivity(null)
    super.onStop()
  }

  override fun onDestroy() {
    platformBindings.clearAppUpdateLauncher(appUpdateLauncher)
    appSurfaceScope?.cancel()
    appSurfaceScope = null
    super.onDestroy()
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    if (intent.action == Intent.ACTION_VIEW && intent.data != null) {
      runCatching { WebAuthProvider.resume(intent) }
    }
    applyLaunchPayload(intent)
    reportShortcutUsedDeferred(intent)
  }

  /**
   * Conecta el servicio de monitorización usando el singleton del grafo.
   * Ya no necesita pasar dependencias - el Service las obtiene de BiziAppGraph.
   */
  private fun wireMonitoringService() {
    appSurfaceScope?.cancel()
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    appSurfaceScope = scope
    var serviceRunning = false

    graph.observeSurfaceMonitoring.state
      .onEach { sessions ->
        val shouldRun = sessions.values.any { it.isActive }
        if (shouldRun && !serviceRunning) {
          TripMonitorService.start(applicationContext)
          serviceRunning = true
        } else if (!shouldRun && serviceRunning) {
          TripMonitorService.stop(applicationContext)
          serviceRunning = false
        }
      }.launchIn(scope)
  }

  private fun wireWidgets() {
    val scope =
      appSurfaceScope ?: CoroutineScope(SupervisorJob() + Dispatchers.Main).also {
        appSurfaceScope = it
      }
    var hasObservedBundle = false
    graph.observeSurfaceSnapshot.bundle
      .onEach { snapshot ->
        val shouldUpdateWidgets = snapshot != null || hasObservedBundle
        hasObservedBundle = true
        // Keep Glance updates and shortcut publishing off the main thread. The collector is
        // suspended during IO work, so StateFlow conflates any intermediate emissions.
        withContext(Dispatchers.IO) {
          if (shouldUpdateWidgets && WidgetRefreshWorker.hasAnyWidgets(applicationContext)) {
            runCatching { WidgetRefreshWorker.updateAllWidgets(applicationContext) }
              .onFailure { if (it is CancellationException) throw it }
          }
          runCatching { AndroidDynamicShortcuts.publish(applicationContext, snapshot) }
        }
      }.launchIn(scope)
  }

  private fun reportShortcutUsedDeferred(intent: Intent) {
    val request = launchRequest
    val assistantRequest = assistantLaunchRequest
    val shortcutId = intent.getStringExtra(AndroidAssistantShortcuts.EXTRA_SHORTCUT_ID)
    lifecycleScope.launch(Dispatchers.IO) {
      runCatching {
        AndroidAssistantShortcuts.reportUsed(
          applicationContext,
          request,
          assistantRequest,
          shortcutId,
        )
      }
    }
  }

  private fun hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(
      this,
      Manifest.permission.ACCESS_COARSE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

  private fun applyLaunchPayload(intent: Intent) {
    val payload = intent.toLaunchPayload()
    launchRequest = payload?.launchRequest
    assistantLaunchRequest = payload?.assistantLaunchRequest
  }
}
