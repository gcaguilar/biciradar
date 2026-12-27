package com.gcaguilar.biciradar.core.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.os.Looper
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gcaguilar.biciradar.core.AppConfiguration
import com.gcaguilar.biciradar.core.AppUpdateEvent
import com.gcaguilar.biciradar.core.AppUpdateFlowOutcome
import com.gcaguilar.biciradar.core.AppUpdatePrompter
import com.gcaguilar.biciradar.core.AssistantIntentResolver
import com.gcaguilar.biciradar.core.BiziHttpClientFactory
import com.gcaguilar.biciradar.core.CrashlyticsReporter
import com.gcaguilar.biciradar.core.DatabaseFactory
import com.gcaguilar.biciradar.core.DefaultAssistantIntentResolver
import com.gcaguilar.biciradar.core.EmbeddedMapProvider
import com.gcaguilar.biciradar.core.ExternalLinks
import com.gcaguilar.biciradar.core.FavoritesSyncSnapshot
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.LocalNotifier
import com.gcaguilar.biciradar.core.LocationProvider
import com.gcaguilar.biciradar.core.LogLevel
import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.MapSupport
import com.gcaguilar.biciradar.core.MapSupportStatus
import com.gcaguilar.biciradar.core.NoOpCrashlyticsReporter
import com.gcaguilar.biciradar.core.NoOpRemoteConfigProvider
import com.gcaguilar.biciradar.core.NoOpWatchMonitoringBridge
import com.gcaguilar.biciradar.core.PermissionPrompter
import com.gcaguilar.biciradar.core.PlatformBindings
import com.gcaguilar.biciradar.core.RemoteConfigProvider
import com.gcaguilar.biciradar.core.ReviewPrompter
import com.gcaguilar.biciradar.core.RouteLauncher
import com.gcaguilar.biciradar.core.SharedGraph
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StorageDirectoryProvider
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.WatchMonitoringBridge
import com.gcaguilar.biciradar.core.WatchMonitoringCommandResult
import com.gcaguilar.biciradar.core.WatchSyncBridge
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.NoOpAuthProvider
import com.gcaguilar.biciradar.core.crypto.SecureKeyStore
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.local.LegacyBlobToRelationalMigration
import com.gcaguilar.biciradar.core.local.createAndroidDriver
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.core.push.NoOpDeviceTokenProvider
import com.gcaguilar.biciradar.core.retainVisibleMonitoringSessions
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okio.FileSystem
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

private const val REQUEST_TIMEOUT_MILLIS = 15_000L
private const val CONNECT_TIMEOUT_MILLIS = 10_000L
private val OPTIONAL_SERVICE_FACTORY_CLASSES =
  listOf(
    "com.gcaguilar.biciradar.AndroidOptionalServicesFactory",
    "com.gcaguilar.biciradar.wear.AndroidOptionalServicesFactory",
  )

/** Android-only hook so the Play update prompter can react to the Activity result immediately. */
interface AppUpdateFlowResultListener {
  fun onAppUpdateFlowResult(result: AppUpdateFlowOutcome)
}

interface AndroidOptionalServices {
  val crashlyticsReporter: CrashlyticsReporter?
  val remoteConfigProvider: RemoteConfigProvider?

  fun createReviewPrompter(activityProvider: () -> Activity?): ReviewPrompter?

  fun createAppUpdatePrompter(
    activityProvider: () -> Activity?,
    launcherProvider: () -> ActivityResultLauncher<IntentSenderRequest>?,
  ): AppUpdatePrompter?

  fun createWatchSyncBridge(): WatchSyncBridge?

  /** Monitorización delegada al teléfono; solo la implementa el reloj y el teléfono. */
  fun createWatchMonitoringBridge(): WatchMonitoringBridge? = null

  /** FCM-backed token source; only the Play Store flavor implements this. */
  fun createDeviceTokenProvider(): DeviceTokenProvider? = null
}

class AndroidPlatformBindings(
  private val context: Context,
  override val appConfiguration: AppConfiguration = AppConfiguration(),
) : PlatformBindings {
  /** Scope del proceso para puentes de plataforma (publicación al reloj, etc.). */
  private val platformScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

  /** Activity used for in-app review / flexible updates; set from [attachExperienceActivity]. */
  var experienceActivity: Activity? = null

  /** Injected by [MainActivity] after registering its [ActivityResultLauncher]. */
  @Volatile var appUpdateLauncher: ActivityResultLauncher<IntentSenderRequest>? = null

  /**
   * Platform OIDC session, set by the app shell when Auth0 is configured.
   * Defaults to anonymous so unconfigured builds stay local-only.
   */
  var authProviderOverride: AuthProvider? = null

  override val authProvider: AuthProvider get() = authProviderOverride ?: NoOpAuthProvider

  /**
   * Loaded via reflection only when a platform service is actually requested. This keeps
   * Play Store service discovery (and GMS/Wearable class loading) off the cold-start
   * critical path when no such service is used yet.
   */
  private val optionalServices: AndroidOptionalServices? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    loadOptionalServices(context)
  }

  private val packageMetadata: AndroidPackageMetadata by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
    readPackageMetadata(context)
  }

  @Volatile private var notificationPermissionRequester: (suspend () -> Boolean)? = null

  override val deviceTokenProvider: DeviceTokenProvider =
    LazyDeviceTokenProvider {
      optionalServices?.createDeviceTokenProvider() ?: NoOpDeviceTokenProvider
    }

  private val permissionPrompterDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidPermissionPrompter(context)
  }

  private val externalLinksDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidExternalLinks(context, appConfiguration)
  }

  override val reviewPrompter: ReviewPrompter =
    LazyReviewPrompter {
      optionalServices?.createReviewPrompter { experienceActivity }
        ?: AndroidReviewPrompter(context)
    }

  private val appUpdatePrompterDelegate: LazyAppUpdatePrompter =
    LazyAppUpdatePrompter {
      optionalServices?.createAppUpdatePrompter(
        { experienceActivity },
        { appUpdateLauncher },
      ) ?: AndroidAppUpdatePrompter(context) { experienceActivity }
    }
  override val appUpdatePrompter: AppUpdatePrompter get() = appUpdatePrompterDelegate

  override val permissionPrompter: PermissionPrompter get() = permissionPrompterDelegate
  override val externalLinks: ExternalLinks get() = externalLinksDelegate

  override val crashlyticsReporter: CrashlyticsReporter =
    LazyCrashlyticsReporter {
      optionalServices?.crashlyticsReporter ?: NoOpCrashlyticsReporter
    }

  override val logger: Logger = AndroidLogger { crashlyticsReporter }

  override val remoteConfigProvider: RemoteConfigProvider =
    LazyRemoteConfigProvider {
      optionalServices?.remoteConfigProvider ?: NoOpRemoteConfigProvider
    }

  override val assistantIntentResolver: AssistantIntentResolver = DefaultAssistantIntentResolver()
  override val databaseFactory: DatabaseFactory =
    object : DatabaseFactory {
      private var database: BiciRadarDatabase? = null

      @Synchronized override fun create(json: Json): BiciRadarDatabase? {
        if (database == null) {
          val driver = createAndroidDriver(context)
          val db = BiciRadarDatabase(driver)
          LegacyBlobToRelationalMigration.ensure(driver, db, json)
          database = db
        }
        return database
      }
    }
  override val fileSystem: FileSystem = FileSystem.SYSTEM
  override val googleMapsApiKey: String? get() = packageMetadata.mapsApiKey
  private val httpClientFactoryDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidHttpClientFactory()
  }
  override val httpClientFactory: BiziHttpClientFactory get() = httpClientFactoryDelegate

  override val localNotifier: LocalNotifier =
    LazyLocalNotifier {
      AndroidLocalNotifier(context) { notificationPermissionRequester }
    }

  override val watchSyncBridge: WatchSyncBridge =
    LazyWatchSyncBridge {
      optionalServices?.createWatchSyncBridge() ?: AndroidWatchSyncBridge(context)
    }

  override val watchMonitoringBridge: WatchMonitoringBridge =
    LazyWatchMonitoringBridge {
      optionalServices?.createWatchMonitoringBridge() ?: NoOpWatchMonitoringBridge
    }

  private val locationProviderDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidLocationProvider(context)
  }
  override val locationProvider: LocationProvider get() = locationProviderDelegate

  private val mapSupportDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidMapSupport { packageMetadata.mapsApiKey }
  }
  override val mapSupport: MapSupport get() = mapSupportDelegate

  override val platform: String = "android"
  override val osVersion: String = "Android ${android.os.Build.VERSION.RELEASE}"

  private val routeLauncherDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidRouteLauncher(context)
  }
  override val routeLauncher: RouteLauncher get() = routeLauncherDelegate

  private val storageDirectoryProviderDelegate by lazy(LazyThreadSafetyMode.NONE) {
    AndroidStorageDirectoryProvider(context)
  }
  override val storageDirectoryProvider: StorageDirectoryProvider
    get() = storageDirectoryProviderDelegate

  private val secureKeyStoreDelegate by lazy(LazyThreadSafetyMode.NONE) {
    SecureKeyStore(storageDirectoryProvider)
  }
  override val secureKeyStore: SecureKeyStore get() = secureKeyStoreDelegate

  override val appVersion: String get() = packageMetadata.versionName

  /** Provide an Activity-backed requester so [AndroidLocalNotifier] can actually trigger the
   *  POST_NOTIFICATIONS runtime-permission dialog on Android 13+. Call this from
   *  [androidx.activity.ComponentActivity] after registering your [ActivityResultLauncher]. */
  fun bindNotificationPermissionRequester(requester: suspend () -> Boolean) {
    notificationPermissionRequester = requester
  }

  fun bindLocationPermissionRequester(requester: suspend () -> Boolean) {
    permissionPrompterDelegate.locationPermissionRequester = requester
  }

  fun attachExperienceActivity(activity: Activity?) {
    experienceActivity = activity
  }

  fun reportAppUpdateFlowResult(result: AppUpdateFlowOutcome) {
    appUpdatePrompterDelegate.onAppUpdateFlowResult(result)
    if (result == AppUpdateFlowOutcome.Failed) {
      appUpdatePrompterDelegate.openStoreListing()
    }
  }

  fun clearAppUpdateLauncher(launcher: ActivityResultLauncher<IntentSenderRequest>) {
    if (appUpdateLauncher === launcher) {
      appUpdateLauncher = null
    }
  }

  private val graphCreated = AtomicBoolean(false)

  override fun onGraphCreated(graph: SharedGraph) {
    if (!graphCreated.compareAndSet(false, true)) return
    platformScope.launch {
      // Listener registration talks to Google Play services (Wearable), so keep it off the
      // main thread during Application startup.
      runCatching {
        watchSyncBridge.bindOnRemoteFavoritesChanged {
          graph.syncFavoritesFromPeer.execute()
        }
      }
    }
    // El reloj no puede vigilar por su cuenta: publica las sesiones visibles
    // (activas y terminales recientes) para que las espeje y pare su cuenta
    // atrás cuando terminan.
    platformScope.launch {
      graph.observeSurfaceMonitoring.state.collect { sessions ->
        watchMonitoringBridge.publishSessions(
          retainVisibleMonitoringSessions(sessions.values.toList()),
        )
      }
    }
    // La ciudad sólo se configura en el teléfono: la publica para que el reloj
    // muestre las mismas estaciones (no-op en el puente del reloj).
    platformScope.launch {
      graph.settingsRepository.selectedCity.collect { city ->
        watchSyncBridge.pushSelectedCity(city.id)
      }
    }
  }
}

private data class AndroidPackageMetadata(
  val versionName: String,
  val mapsApiKey: String?,
)

private fun readPackageMetadata(context: Context): AndroidPackageMetadata =
  runCatching {
    val packageManager = context.packageManager
    val packageInfo =
      packageManager.getPackageInfo(
        context.packageName,
        PackageManager.GET_META_DATA,
      )
    val mapsApiKey =
      packageInfo.applicationInfo
        ?.metaData
        ?.getString(MAPS_API_KEY_META_DATA)
        ?.trim()
        ?.takeIf { it.isNotBlank() }
    AndroidPackageMetadata(
      versionName = packageInfo.versionName ?: "unknown",
      mapsApiKey = mapsApiKey,
    )
  }.getOrElse {
    AndroidPackageMetadata(versionName = "unknown", mapsApiKey = null)
  }

private const val MAPS_API_KEY_META_DATA = "com.google.android.geo.API_KEY"

/**
 * Small lazy proxies so constructing the dependency graph or view models does not resolve
 * Play Store/Firebase/Wearable services until a member is actually used.
 */
private class LazyDeviceTokenProvider(
  private val provider: () -> DeviceTokenProvider,
) : DeviceTokenProvider {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override val platform: String get() = delegate.platform
  override val appId: String? get() = delegate.appId
  override val locale: String? get() = delegate.locale
  override val pushEnvironment: String get() = delegate.pushEnvironment
  override val identifierIsFid: Boolean get() = delegate.identifierIsFid

  override suspend fun currentToken(): String? = delegate.currentToken()
}

private class LazyReviewPrompter(
  private val provider: () -> ReviewPrompter,
) : ReviewPrompter {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override suspend fun requestInAppReview(): Boolean = delegate.requestInAppReview()

  override fun openStoreWriteReview() = delegate.openStoreWriteReview()

  override suspend fun requestInAppReviewOrStoreFallback() = delegate.requestInAppReviewOrStoreFallback()
}

private class LazyAppUpdatePrompter(
  private val provider: () -> AppUpdatePrompter,
) : AppUpdatePrompter {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override val events: Flow<AppUpdateEvent> get() = delegate.events

  override suspend fun checkForUpdate(): com.gcaguilar.biciradar.core.UpdateAvailabilityState =
    delegate.checkForUpdate()

  override suspend fun startFlexibleUpdate(): Boolean = delegate.startFlexibleUpdate()

  override suspend fun completeFlexibleUpdateIfReady(): Boolean = delegate.completeFlexibleUpdateIfReady()

  override fun openStoreListing() = delegate.openStoreListing()

  fun onAppUpdateFlowResult(result: AppUpdateFlowOutcome) {
    (delegate as? AppUpdateFlowResultListener)?.onAppUpdateFlowResult(result)
  }
}

private class LazyRemoteConfigProvider(
  private val provider: () -> RemoteConfigProvider,
) : RemoteConfigProvider {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override suspend fun getString(key: String): String? = delegate.getString(key)
}

private class LazyCrashlyticsReporter(
  private val provider: () -> CrashlyticsReporter,
) : CrashlyticsReporter {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override fun reportNonFatal(throwable: Throwable) = delegate.reportNonFatal(throwable)
}

private class LazyLocalNotifier(
  private val provider: () -> LocalNotifier,
) : LocalNotifier {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override suspend fun hasPermission(): Boolean = delegate.hasPermission()

  override suspend fun requestPermission(): Boolean = delegate.requestPermission()

  override suspend fun notify(
    title: String,
    body: String,
  ) = delegate.notify(title, body)
}

private class LazyWatchSyncBridge(
  private val provider: () -> WatchSyncBridge,
) : WatchSyncBridge {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override fun bindOnRemoteFavoritesChanged(listener: suspend () -> Unit) =
    delegate.bindOnRemoteFavoritesChanged(listener)

  override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = delegate.pushFavorites(snapshot)

  override suspend fun latestFavorites(): FavoritesSyncSnapshot? = delegate.latestFavorites()

  override suspend fun pushSelectedCity(cityId: String) = delegate.pushSelectedCity(cityId)

  override suspend fun latestSelectedCityId(): String? = delegate.latestSelectedCityId()
}

private class LazyWatchMonitoringBridge(
  private val provider: () -> WatchMonitoringBridge,
) : WatchMonitoringBridge {
  private val delegate by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { provider() }

  override val commandResults: Flow<WatchMonitoringCommandResult> get() = delegate.commandResults

  override suspend fun requestStart(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    requestId: String?,
  ) = delegate.requestStart(stationId, durationSeconds, kind, requestId)

  override suspend fun requestStop(stationId: String?) = delegate.requestStop(stationId)

  override suspend fun sendResult(result: WatchMonitoringCommandResult) = delegate.sendResult(result)

  override suspend fun publishSessions(sessions: List<SurfaceMonitoringSession>) = delegate.publishSessions(sessions)

  override suspend fun latestSessions(): List<SurfaceMonitoringSession>? = delegate.latestSessions()
}

private fun loadOptionalServices(context: Context): AndroidOptionalServices? {
  OPTIONAL_SERVICE_FACTORY_CLASSES.forEach { className ->
    val factoryClass =
      runCatching { Class.forName(className) }
        .getOrNull()
        ?: return@forEach
    val instance =
      runCatching {
        factoryClass
          .getMethod("create", Context::class.java)
          .invoke(null, context.applicationContext) as? AndroidOptionalServices
      }.getOrNull()
    if (instance != null) return instance
  }
  return null
}

private class AndroidLogger(
  private val crashlyticsReporterProvider: () -> CrashlyticsReporter,
) : Logger {
  override fun log(
    level: LogLevel,
    tag: String,
    message: String,
    throwable: Throwable?,
  ) {
    when (level) {
      LogLevel.Debug -> {
        android.util.Log.d(tag, message, throwable)
      }

      LogLevel.Info -> {
        android.util.Log.i(tag, message, throwable)
      }

      LogLevel.Warning -> {
        android.util.Log.w(tag, message, throwable)
      }

      LogLevel.Error -> {
        android.util.Log.e(tag, message, throwable)
        throwable?.let { crashlyticsReporterProvider().reportNonFatal(it) }
      }
    }
  }
}

private class AndroidHttpClientFactory : BiziHttpClientFactory {
  override fun create(json: Json): HttpClient =
    HttpClient(OkHttp) {
      expectSuccess = true
      install(HttpTimeout) {
        requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS
        connectTimeoutMillis = CONNECT_TIMEOUT_MILLIS
        socketTimeoutMillis = REQUEST_TIMEOUT_MILLIS
      }
      install(ContentNegotiation) {
        json(json)
      }
    }
}

private class AndroidStorageDirectoryProvider(
  context: Context,
) : StorageDirectoryProvider {
  override val rootPath: String = "${context.filesDir.absolutePath}/bizi"
}

private class AndroidRouteLauncher(
  private val context: Context,
) : RouteLauncher {
  override fun launch(station: Station) {
    launchGoogleMapsRoute(
      destination = station.location,
      mode = "w",
      fallbackUri =
        Uri.parse(
          "geo:${station.location.latitude},${station.location.longitude}?q=${Uri.encode(station.name)}",
        ),
    )
  }

  override fun launchWalkToLocation(destination: GeoPoint) {
    launchGoogleMapsRoute(
      destination = destination,
      mode = "w",
      fallbackUri = Uri.parse("geo:${destination.latitude},${destination.longitude}"),
    )
  }

  override fun launchBikeToLocation(destination: GeoPoint) {
    launchGoogleMapsRoute(
      destination = destination,
      mode = "b",
      fallbackUri = Uri.parse("geo:${destination.latitude},${destination.longitude}"),
    )
  }

  private fun launchGoogleMapsRoute(
    destination: GeoPoint,
    mode: String,
    fallbackUri: Uri,
  ) {
    val navigationUri =
      Uri.parse(
        "google.navigation:q=${destination.latitude},${destination.longitude}&mode=$mode",
      )
    val intent =
      Intent(Intent.ACTION_VIEW, navigationUri).apply {
        setPackage("com.google.android.apps.maps")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val fallbackIntent =
      Intent(Intent.ACTION_VIEW, fallbackUri).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
    val hasGoogleMaps = intent.resolveActivity(context.packageManager) != null
    val hasFallback = fallbackIntent.resolveActivity(context.packageManager) != null

    when {
      hasGoogleMaps -> context.startActivity(intent)
      hasFallback -> context.startActivity(fallbackIntent)
    }
  }
}

private class AndroidMapSupport(
  private val apiKeyProvider: () -> String?,
) : MapSupport {
  override fun currentStatus(): MapSupportStatus =
    MapSupportStatus(
      embeddedProvider = EmbeddedMapProvider.GoogleMaps,
      googleMapsSdkLinked = true,
      googleMapsApiKeyConfigured = !apiKeyProvider().isNullOrBlank(),
    )
}

private class AndroidLocationProvider(
  private val context: Context,
) : LocationProvider {
  private val locationManager by lazy(LazyThreadSafetyMode.NONE) {
    context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
  }

  @SuppressLint("MissingPermission")
  override suspend fun currentLocation(): GeoPoint? {
    if (!hasLocationPermission()) return null

    // 1. Try an active one-shot location request for a fresh fix.
    val fresh = requestFreshLocation()
    if (fresh != null) return fresh.toGeoPoint()

    // 2. Fall back to best cached location from any provider.
    return bestCachedLocation()?.toGeoPoint()
  }

  @SuppressLint("MissingPermission")
  private suspend fun requestFreshLocation(): Location? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
      getCurrentLocationApi30()
    } else {
      requestSingleUpdate()
    }

  /** API 30+: uses [LocationManager.getCurrentLocation] — a true one-shot request. */
  @SuppressLint("MissingPermission")
  private suspend fun getCurrentLocationApi30(): Location? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
    val provider = bestAvailableProvider() ?: return null
    return suspendCancellableCoroutine { continuation ->
      val signal = CancellationSignal()
      continuation.invokeOnCancellation { signal.cancel() }
      locationManager.getCurrentLocation(
        provider,
        signal,
        context.mainExecutor,
      ) { location: Location? ->
        if (continuation.isActive) continuation.resume(location)
      }
    }
  }

  /** Pre-API 30: uses the deprecated but still functional [LocationManager.requestSingleUpdate]. */
  @Suppress("DEPRECATION")
  @SuppressLint("MissingPermission")
  private suspend fun requestSingleUpdate(): Location? {
    val provider = bestAvailableProvider() ?: return null
    return suspendCancellableCoroutine { continuation ->
      val listener =
        object : LocationListener {
          override fun onLocationChanged(location: Location) {
            if (continuation.isActive) continuation.resume(location)
          }

          override fun onProviderDisabled(provider: String) {
            if (continuation.isActive) continuation.resume(null)
          }

          override fun onProviderEnabled(provider: String) = Unit

          @Deprecated("Deprecated")
          override fun onStatusChanged(
            provider: String?,
            status: Int,
            extras: android.os.Bundle?,
          ) = Unit
        }
      continuation.invokeOnCancellation { locationManager.removeUpdates(listener) }
      locationManager.requestSingleUpdate(provider, listener, Looper.getMainLooper())
    }
  }

  /**
   * Providers this app may query. GPS and passive need ACCESS_FINE_LOCATION, which the phone app
   * no longer declares (approximate location only); querying them without it throws.
   */
  private fun usableProviders(): List<String> {
    val hasFine = hasFineLocationPermission()
    return locationManager.getProviders(true).filter { provider ->
      hasFine || (provider != LocationManager.GPS_PROVIDER && provider != LocationManager.PASSIVE_PROVIDER)
    }
  }

  private fun bestAvailableProvider(): String? {
    val providers = usableProviders()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
      providers.contains(LocationManager.FUSED_PROVIDER)
    ) {
      return LocationManager.FUSED_PROVIDER
    }
    if (providers.contains(LocationManager.GPS_PROVIDER)) return LocationManager.GPS_PROVIDER
    if (providers.contains(LocationManager.NETWORK_PROVIDER)) return LocationManager.NETWORK_PROVIDER
    return providers.firstOrNull()
  }

  @SuppressLint("MissingPermission")
  private fun bestCachedLocation(): Location? =
    usableProviders()
      .asSequence()
      .mapNotNull { provider -> runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull() }
      .maxByOrNull { it.time }

  private fun hasFineLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

  private fun hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(
      context,
      Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED ||
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      ) == PackageManager.PERMISSION_GRANTED

  private fun Location.toGeoPoint(): GeoPoint = GeoPoint(latitude = latitude, longitude = longitude)
}

private class AndroidWatchSyncBridge(
  context: Context,
) : WatchSyncBridge {
  init {
    context.applicationContext
  }

  override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = Unit

  override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
}

private class AndroidLocalNotifier(
  private val context: Context,
  private val permissionRequesterProvider: () -> (suspend () -> Boolean)?,
) : LocalNotifier {
  private val channelId = "bizi_trip"
  private val notificationManager: NotificationManagerCompat = NotificationManagerCompat.from(context)

  override suspend fun hasPermission(): Boolean =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
      notificationManager.areNotificationsEnabled()
    } else {
      notificationManager.areNotificationsEnabled() &&
        ContextCompat.checkSelfPermission(
          context,
          Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

  override suspend fun requestPermission(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return hasPermission()
    // If an Activity-backed requester is available, use it to show the system dialog.
    permissionRequesterProvider()?.let { return it() }
    // Fallback: check current grant state without prompting.
    return hasPermission()
  }

  @SuppressLint("MissingPermission")
  override suspend fun notify(
    title: String,
    body: String,
  ) {
    if (!requestPermission()) return
    ensureChannel()
    val notification =
      NotificationCompat
        .Builder(context, channelId)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle(title)
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .build()
    notificationManager.notify(System.currentTimeMillis().toInt(), notification)
  }

  private fun ensureChannel() {
    val channel =
      NotificationChannel(
        channelId,
        "Bizi Viaje",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Notificaciones de monitorización de viaje en Bizi"
      }
    notificationManager.createNotificationChannel(channel)
  }
}
