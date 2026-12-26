package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.NoOpAuthProvider
import com.gcaguilar.biciradar.core.crypto.SecureKeyStore
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.core.push.NoOpDeviceTokenProvider
import io.ktor.client.HttpClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.Json
import okio.FileSystem

// ============================================================================
// EXISTING PLATFORM-LEVEL INTERFACES (kept for backward compatibility)
// ============================================================================

interface BiziHttpClientFactory {
  fun create(json: Json): HttpClient
}

interface StorageDirectoryProvider {
  val rootPath: String
}

interface LocationProvider {
  suspend fun currentLocation(): GeoPoint?
}

interface RouteLauncher {
  fun launch(station: Station)

  /** Launch walking directions to [destination] (from the user's current location or a given origin). */
  fun launchWalkToLocation(destination: GeoPoint)

  /** Launch cycling directions to [destination]. Falls back to walking when a platform does not override it. */
  fun launchBikeToLocation(destination: GeoPoint) {
    launchWalkToLocation(destination)
  }
}

/**
 * Launches directions to [station] honoring the user's [tripMode]: walking while on foot
 * and cycling directions while riding. Single source of truth for every route action
 * (home, map and station detail) so none of them silently ignores the mode.
 */
fun RouteLauncher.launchForTripMode(
  station: Station,
  tripMode: TripMode,
) {
  when (tripMode) {
    TripMode.Pedestrian -> launch(station)
    TripMode.Cyclist -> launchBikeToLocation(station.location)
  }
}

interface AssistantIntentResolver {
  suspend fun resolve(
    action: AssistantAction,
    stationsState: StationsState,
    favoriteIds: Set<String>,
    searchRadiusMeters: Int,
  ): AssistantResolution
}

interface WatchSyncBridge {
  fun bindOnRemoteFavoritesChanged(listener: suspend () -> Unit) = Unit

  suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot)

  suspend fun latestFavorites(): FavoritesSyncSnapshot?

  /**
   * Teléfono: publica la ciudad seleccionada. La ciudad sólo se configura en el
   * teléfono; el reloj la adopta para que sus estaciones y favoritas coincidan.
   */
  suspend fun pushSelectedCity(cityId: String) = Unit

  /** Reloj: última ciudad publicada por el teléfono, o `null` si no hay ninguna. */
  suspend fun latestSelectedCityId(): String? = null
}

/**
 * Resultado que el teléfono devuelve al reloj tras un comando de monitorización.
 *
 * [phoneUnreachable] lo emite el propio reloj cuando no hay ningún teléfono
 * emparejado al que entregar el comando (p. ej. reloj sin móvil).
 */
data class WatchMonitoringCommandResult(
  val stationId: String?,
  val success: Boolean,
  val failure: TripMonitoringFailure? = null,
  val phoneUnreachable: Boolean = false,
  val requestId: String? = null,
)

/**
 * Puente de monitorización entre el reloj y el teléfono.
 *
 * El reloj no tiene sesión Auth0 ni token push propios, así que delega la
 * vigilancia real en el teléfono. Este puente transporta la petición y el
 * resultado; la sesión local del reloj es solo la representación visual.
 */
interface WatchMonitoringBridge {
  /** Resultado del último comando, para avisar si el teléfono no pudo vigilar. */
  val commandResults: Flow<WatchMonitoringCommandResult> get() = emptyFlow()

  /** Reloj: pide al teléfono que empiece a vigilar [stationId]. */
  suspend fun requestStart(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    requestId: String? = null,
  ) = Unit

  /** Reloj: pide al teléfono que deje de vigilar [stationId], o todas si es `null`. */
  suspend fun requestStop(stationId: String?) = Unit

  /** Teléfono: responde al reloj tras ejecutar un comando. */
  suspend fun sendResult(result: WatchMonitoringCommandResult) = Unit

  /** Teléfono: publica las sesiones activas para que el reloj las espeje. */
  suspend fun publishSessions(sessions: List<SurfaceMonitoringSession>) = Unit

  /** Reloj: último estado publicado por el teléfono, si lo hay. */
  suspend fun latestSessions(): List<SurfaceMonitoringSession>? = null
}

object NoOpWatchMonitoringBridge : WatchMonitoringBridge

interface LocalNotifier {
  suspend fun hasPermission(): Boolean = true

  suspend fun requestPermission(): Boolean

  suspend fun notify(
    title: String,
    body: String,
  )
}

interface DatabaseProvider {
  fun provideDatabase(): BiciRadarDatabase?
}

interface DatabaseFactory {
  fun create(json: Json = Json { ignoreUnknownKeys = true }): BiciRadarDatabase?
}

// ============================================================================
// DEEP PLATFORM INTERFACES (granular composition)
// ============================================================================

/**
 * Deep interface for network platform services.
 */
interface NetworkPlatform {
  val httpClientFactory: BiziHttpClientFactory
  val remoteConfigProvider: RemoteConfigProvider get() = NoOpRemoteConfigProvider
}

/**
 * Deep interface for location platform services.
 */
interface LocationPlatform {
  val locationProvider: LocationProvider
  val mapSupport: MapSupport
}

/**
 * Deep interface for navigation platform services.
 */
interface NavigationPlatform {
  val routeLauncher: RouteLauncher
}

/**
 * Deep interface for crypto platform services.
 */
interface CryptoPlatform {
  val secureKeyStore: SecureKeyStore
}

/**
 * Deep interface for notification platform services.
 */
interface NotificationPlatform {
  val localNotifier: LocalNotifier
}

/**
 * Deep interface for experience platform services.
 */
interface ExperiencePlatform {
  val permissionPrompter: PermissionPrompter get() = NoOpPermissionPrompter
  val externalLinks: ExternalLinks get() = NoOpExternalLinks
  val reviewPrompter: ReviewPrompter get() = NoOpReviewPrompter
  val appUpdatePrompter: AppUpdatePrompter get() = NoOpAppUpdatePrompter
}

/**
 * Deep interface for sync platform services.
 */
interface SyncPlatform {
  val watchSyncBridge: WatchSyncBridge

  /**
   * Delegación de la monitorización del reloj al teléfono. Los shells que no
   * tienen reloj (iOS, desktop, tests) usan el no-op por defecto.
   */
  val watchMonitoringBridge: WatchMonitoringBridge get() = NoOpWatchMonitoringBridge
}

/**
 * Deep interface for database platform services.
 */
interface DatabasePlatform {
  val databaseFactory: DatabaseFactory?
}

/**
 * Deep interface for storage platform services.
 */
interface StoragePlatform {
  val fileSystem: FileSystem
  val storageDirectoryProvider: StorageDirectoryProvider
}

// ============================================================================
// COMPOSITION ROOT
// ============================================================================

/**
 * Composition root for all platform services.
 *
 * PlatformBindings extends all focused platform interfaces to provide
 * a single access point.
 */
interface PlatformBindings :
  NetworkPlatform,
  LocationPlatform,
  NavigationPlatform,
  CryptoPlatform,
  NotificationPlatform,
  ExperiencePlatform,
  SyncPlatform,
  DatabasePlatform,
  StoragePlatform {
  val appConfiguration: AppConfiguration

  /**
   * Platform OIDC session. Defaults to anonymous so desktop/wear/tests and
   * unconfigured builds keep working locally.
   */
  val authProvider: AuthProvider get() = NoOpAuthProvider

  /** Push token source. Defaults to a no-op provider on platforms without push. */
  val deviceTokenProvider: DeviceTokenProvider get() = NoOpDeviceTokenProvider

  @AppVersion val appVersion: String
  val assistantIntentResolver: AssistantIntentResolver
  val crashlyticsReporter: CrashlyticsReporter get() = NoOpCrashlyticsReporter
  val logger: Logger get() = NoOpLogger

  @GoogleMapsApiKey val googleMapsApiKey: String?

  @OsVersion val osVersion: String

  @Platform val platform: String

  /** Called once after the [SharedGraph] has been created. */
  fun onGraphCreated(graph: SharedGraph) {}
}
