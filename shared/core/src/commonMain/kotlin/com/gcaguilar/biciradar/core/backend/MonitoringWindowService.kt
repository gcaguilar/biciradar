package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.TripMonitoringFailure
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.core.push.deviceRegistrationRequest
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Resultado de abrir una ventana de vigilancia en el backend. */
sealed interface MonitoringWindowStart {
  data class Started(
    val windowId: String,
  ) : MonitoringWindowStart

  data class Failed(
    val failure: TripMonitoringFailure,
  ) : MonitoringWindowStart
}

/**
 * Abre y cierra las ventanas de vigilancia del backend, que son las que hacen
 * llegar los avisos push.
 *
 * Agrupa la comprobación de sesión, el registro del dispositivo y la llamada a
 * `/v1/monitoring-windows` para que la pestaña Viaje, la monitorización de una
 * estación desde atajos, widgets o el reloj compartan el mismo camino.
 */
interface MonitoringWindowService {
  /**
   * Abre una ventana para [stationId]. Nunca lanza por fallos de red o de
   * configuración: los devuelve como [MonitoringWindowStart.Failed].
   */
  suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int? = null,
  ): MonitoringWindowStart

  /** Cancela una ventana ya abierta. Idempotente y silencioso ante fallos. */
  suspend fun cancel(windowId: String)

  /**
   * Liga el token push de una Live Activity iOS a la ventana abierta. El
   * backend lo usa para enviar el evento terminal (sin bicis/huecos, alternativa
   * o fin) por APNs sin sondeo continuo.
   *
   * @return código de resultado:
   * - `0`: token registrado correctamente.
   * - `1`: fallo reintentable (red/timeout, HTTP 429, 5xx o backend no configurado).
   * - `2`: fallo permanente (HTTP 400/401/403/404/409/410, ventana cerrada/inválida
   *   o token vacío).
   *
   * La implementación por defecto devuelve `1` (reintentable) para no romper fakes.
   */
  suspend fun registerLiveActivityToken(
    windowId: String,
    token: String,
  ): Int = LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE
}

/** `registerLiveActivityToken` registró el token en el backend. */
const val LIVE_ACTIVITY_TOKEN_REGISTERED: Int = 0

/** `registerLiveActivityToken` falló de forma reintentable. */
const val LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE: Int = 1

/** `registerLiveActivityToken` falló de forma permanente. */
const val LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE: Int = 2

private const val MAX_LIVE_ACTIVITY_LOCALE_LENGTH = 64

private data class RegisteredDevice(
  val request: RegisterDeviceRequest,
  val authSession: String?,
)

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class MonitoringWindowServiceImpl(
  private val apiClient: BiciRadarApiClient,
  private val authProvider: AuthProvider,
  private val settingsRepository: SettingsRepository,
  private val deviceTokenProvider: DeviceTokenProvider,
) : MonitoringWindowService {
  private val startMutex = Mutex()
  private var lastRegisteredDevice: RegisteredDevice? = null

  override suspend fun start(
    stationId: String,
    durationSeconds: Int,
    kind: SurfaceMonitoringKind,
    threshold: Int?,
  ): MonitoringWindowStart =
    startMutex.withLock {
      if (authProvider.credentialsState.value != AuthState.Authenticated) {
        lastRegisteredDevice = null
        return@withLock MonitoringWindowStart.Failed(TripMonitoringFailure.SignInRequired)
      }
      // The backend drops alerts for users without a registered device, so bind
      // this device right before opening the window instead of trusting that an
      // earlier subscription sync managed to do it. Repeated starts with the
      // same full registration body and auth session reuse the successful
      // registration while this service lives.
      val pushToken =
        deviceTokenProvider.currentToken()?.takeIf { it.isNotBlank() }
      if (pushToken == null) {
        lastRegisteredDevice = null
        return@withLock MonitoringWindowStart.Failed(TripMonitoringFailure.NotificationsUnavailable)
      }
      if (!apiClient.isConfigured) {
        lastRegisteredDevice = null
        return@withLock MonitoringWindowStart.Failed(TripMonitoringFailure.BackendUnavailable)
      }
      val registrationRequest = deviceTokenProvider.deviceRegistrationRequest(pushToken)
      val windowId =
        runCatching {
          val registered =
            RegisteredDevice(
              request = registrationRequest,
              authSession = authProvider.accessToken(),
            )
          if (lastRegisteredDevice != registered) {
            apiClient.registerDevice(registrationRequest)
            lastRegisteredDevice = registered
          }
          apiClient.startMonitoringWindow(
            StartMonitoringWindowRequest(
              cityId = settingsRepository.currentSelectedCity().id,
              stationId = stationId,
              kind = kind.toWireKind(),
              durationSeconds = durationSeconds,
              threshold = threshold,
            ),
          )
        }.onFailure { if (it is CancellationException) throw it }
          .getOrNull()
          ?: return@withLock MonitoringWindowStart.Failed(TripMonitoringFailure.BackendUnavailable)
      MonitoringWindowStart.Started(windowId)
    }

  override suspend fun cancel(windowId: String) {
    if (!apiClient.isConfigured) return
    runCatching { apiClient.cancelMonitoringWindow(windowId) }
      .onFailure { if (it is CancellationException) throw it }
  }

  override suspend fun registerLiveActivityToken(
    windowId: String,
    token: String,
  ): Int {
    if (windowId.isBlank() || token.isBlank()) return LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE
    if (!apiClient.isConfigured) return LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE
    return try {
      val request =
        LiveActivityPushTokenRequest(
          pushToken = token,
          pushEnvironment =
            deviceTokenProvider.pushEnvironment.takeIf { it == "sandbox" || it == "production" },
          locale =
            deviceTokenProvider.locale
              ?.takeIf { it.isNotBlank() && it.length <= MAX_LIVE_ACTIVITY_LOCALE_LENGTH },
        )
      apiClient.registerLiveActivityToken(windowId, request)
      LIVE_ACTIVITY_TOKEN_REGISTERED
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (failure: Throwable) {
      classifyLiveActivityRegistrationFailure(failure)
    }
  }
}

/**
 * Clasifica el fallo de registro del token de Live Activity:
 * - 400/401/403/404/409/410 -> permanente (`2`), p. ej. ventana cerrada o inválida.
 * - 429, 5xx, errores de red/sin status y cualquier otra excepción -> reintentable (`1`).
 * - [CancellationException] se relanza para preservar la cancelación.
 */
internal fun classifyLiveActivityRegistrationFailure(error: Throwable): Int =
  when (error) {
    is CancellationException -> {
      throw error
    }

    is BackendException -> {
      when (error.status) {
        400, 401, 403, 404, 409, 410 -> LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE
        else -> LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE
      }
    }

    else -> {
      LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE
    }
  }
