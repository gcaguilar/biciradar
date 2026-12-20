package com.gcaguilar.biciradar.core.push

import com.gcaguilar.biciradar.core.backend.RegisterDeviceRequest
import kotlinx.coroutines.CancellationException

/**
 * Platform source of the current push registration token. Implemented on
 * Android (FCM) and iOS (APNs via FCM); defaults to a no-op on wearable/desktop.
 */
interface DeviceTokenProvider {
  val platform: String
  val appId: String?
  val locale: String?

  /** `sandbox` for development builds, `production` for TestFlight/App Store. */
  val pushEnvironment: String

  /**
   * `true` when [currentToken] returns a Firebase Installation ID (iOS) instead
   * of an FCM registration token. The backend takes it in a separate `fid` field.
   */
  val identifierIsFid: Boolean

  suspend fun currentToken(): String?

  /**
   * Token for WidgetKit push notifications (iOS 26+), or `null` when the
   * platform has no separate widget push channel. Android widgets are refreshed
   * by FCM/WorkManager and don't need an extra token.
   */
  suspend fun widgetPushToken(): String? = null
}

/** Builds the device registration body, putting [identifier] in `fid` or `token`. */
fun DeviceTokenProvider.registrationRequest(
  identifier: String,
  widgetPushToken: String? = null,
): RegisterDeviceRequest =
  RegisterDeviceRequest(
    token = identifier.takeUnless { identifierIsFid },
    fid = identifier.takeIf { identifierIsFid },
    platform = platform,
    appId = appId,
    locale = locale,
    pushEnvironment = pushEnvironment,
    widgetPushToken = widgetPushToken?.takeIf { it.isNotBlank() },
  )

/**
 * Builds the registration body and includes the optional WidgetKit push token.
 * A failure reading the widget token never blocks normal device registration.
 */
suspend fun DeviceTokenProvider.deviceRegistrationRequest(identifier: String): RegisterDeviceRequest {
  val widgetToken =
    try {
      widgetPushToken()?.takeIf { it.isNotBlank() }
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (_: Throwable) {
      null
    }
  return registrationRequest(identifier, widgetToken)
}

object NoOpDeviceTokenProvider : DeviceTokenProvider {
  override val platform: String = "unknown"
  override val appId: String? = null
  override val locale: String? = null
  override val pushEnvironment: String = "production"
  override val identifierIsFid: Boolean = false

  override suspend fun currentToken(): String? = null
}
