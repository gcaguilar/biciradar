package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertsRepository
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.auth.DevAuthProvider
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.core.push.deviceRegistrationRequest
import com.gcaguilar.biciradar.core.runCatchingCancellable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Pushes the user's station interests to `PUT /v1/subscriptions` so the backend
 * can watch them and raise push alerts. Favourites become `FAVORITE`
 * subscriptions; saved-place alert rules become `ALERT` subscriptions.
 *
 * Local-first: the device keeps owning the data and the backend is reconciled
 * with the full desired set whenever it changes or the session becomes active.
 */
@SingleIn(AppScope::class)
@Inject
class SubscriptionSyncService(
  private val apiClient: BiciRadarApiClient,
  private val authProvider: AuthProvider,
  private val favoritesRepository: FavoritesRepository,
  private val savedPlaceAlertsRepository: SavedPlaceAlertsRepository,
  private val settingsRepository: SettingsRepository,
  private val deviceTokenProvider: DeviceTokenProvider,
  private val scope: CoroutineScope,
) {
  @kotlin.concurrent.Volatile private var started = false

  private val authGeneration = MutableStateFlow(0L)

  @kotlin.concurrent.Volatile private var lastRegisteredDevice: RegisteredDeviceKey? = null
  private val startMutex = Mutex()
  private val mutex = Mutex()

  /** Starts observing local changes. Idempotent and safe to call concurrently. */
  suspend fun start() {
    startMutex.withLock {
      if (started) return@withLock
      started = true
      scope.launch(Dispatchers.Unconfined) {
        var previousState: AuthState? = null
        authProvider.credentialsState.collect { state ->
          val changed = previousState != null && previousState != state
          if (changed) {
            // Auth transitions must invalidate the cached registration even when
            // the previous push is still in flight, so never block this collector.
            lastRegisteredDevice = null
            authGeneration.value += 1
          }
          previousState = state
        }
      }
      scope.launch {
        combine(
          favoritesRepository.favoriteIds,
          favoritesRepository.homeStationId,
          favoritesRepository.workStationId,
          savedPlaceAlertsRepository.rules,
          authGeneration,
        ) { _, _, _, _, generation ->
          generation
        }.collect { generation -> runCatchingCancellable { push(generation) } }
      }
    }
  }

  /** Pushes the current desired set once. Exposed for tests and explicit retries. */
  suspend fun syncNow() {
    push()
  }

  private fun currentSnapshot(): InterestSnapshot =
    InterestSnapshot(
      favoriteIds = favoritesRepository.favoriteIds.value,
      homeStationId = favoritesRepository.homeStationId.value,
      workStationId = favoritesRepository.workStationId.value,
      rules = savedPlaceAlertsRepository.rules.value,
    )

  private suspend fun push(generation: Long = authGeneration.value) {
    if (!apiClient.isConfigured) return
    mutex.withLock {
      if (authProvider.credentialsState.value != AuthState.Authenticated) {
        lastRegisteredDevice = null
        return@withLock
      }
      if (generation != authGeneration.value) return@withLock
      val token = authProvider.accessToken()
      if (token.isNullOrBlank() && authProvider !== DevAuthProvider) return@withLock
      val client = apiClient.forAccessToken(token)
      val cityId = settingsRepository.currentSelectedCity().id
      val subscriptions = buildSubscriptions(currentSnapshot(), cityId)
      registerDevice(client, generation, token)
      if (!isCurrent(generation, token)) return@withLock
      runCatchingCancellable { client.putSubscriptions(subscriptions) }
    }
  }

  private suspend fun isCurrent(
    generation: Long,
    token: String?,
  ): Boolean =
    authProvider.accessToken() == token &&
      authProvider.credentialsState.value == AuthState.Authenticated &&
      authGeneration.value == generation

  /** Registers/rotates the push token so the backend can deliver alerts. */
  private suspend fun registerDevice(
    client: BiciRadarApiClient,
    generation: Long,
    accessToken: String?,
  ) {
    val token = deviceTokenProvider.currentToken()?.takeIf { it.isNotBlank() } ?: return
    val request = deviceTokenProvider.deviceRegistrationRequest(token)
    val key =
      RegisteredDeviceKey(
        authGeneration = generation,
        accessToken = accessToken,
        request = request,
      )
    if (key == lastRegisteredDevice || !isCurrent(generation, accessToken)) return
    val result = runCatchingCancellable { client.registerDevice(request) }
    if (result.isSuccess) lastRegisteredDevice = key
  }
}

private data class RegisteredDeviceKey(
  val authGeneration: Long,
  val accessToken: String?,
  val request: RegisterDeviceRequest,
)

/** Snapshot of the local interests that map to backend subscriptions. */
internal data class InterestSnapshot(
  val favoriteIds: Set<String>,
  val homeStationId: String?,
  val workStationId: String?,
  val rules: List<SavedPlaceAlertRule>,
)

internal fun buildSubscriptions(
  snapshot: InterestSnapshot,
  cityId: String,
): List<SubscriptionDto> {
  val favoriteStationIds =
    buildSet {
      addAll(snapshot.favoriteIds)
      snapshot.homeStationId?.let(::add)
      snapshot.workStationId?.let(::add)
    }
  val favorites =
    favoriteStationIds.map { stationId ->
      SubscriptionDto(
        id = "favorite:$stationId",
        stationId = stationId,
        cityId = cityId,
        kind = "FAVORITE",
        enabled = true,
      )
    }
  val alerts =
    snapshot.rules.map { rule ->
      SubscriptionDto(
        id = rule.id,
        stationId = rule.target.stationId,
        cityId = rule.target.cityId,
        kind = "ALERT",
        condition = rule.condition.toWireCondition(),
        threshold = rule.condition.wireThreshold(),
        enabled = rule.isEnabled,
      )
    }
  return favorites + alerts
}

internal fun SavedPlaceAlertCondition.toWireCondition(): String =
  when (this) {
    is SavedPlaceAlertCondition.BikesAtLeast -> "BIKES_AT_LEAST"
    is SavedPlaceAlertCondition.DocksAtLeast -> "DOCKS_AT_LEAST"
    SavedPlaceAlertCondition.BikesEqualsZero -> "BIKES_EQUALS_ZERO"
    SavedPlaceAlertCondition.DocksEqualsZero -> "DOCKS_EQUALS_ZERO"
  }

internal fun SavedPlaceAlertCondition.wireThreshold(): Int? =
  when (this) {
    is SavedPlaceAlertCondition.BikesAtLeast -> count
    is SavedPlaceAlertCondition.DocksAtLeast -> count
    else -> null
  }
