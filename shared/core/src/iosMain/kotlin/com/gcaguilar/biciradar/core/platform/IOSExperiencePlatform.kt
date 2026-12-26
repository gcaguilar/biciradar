package com.gcaguilar.biciradar.core.platform

import com.gcaguilar.biciradar.core.AppConfiguration
import com.gcaguilar.biciradar.core.AppUpdatePrompter
import com.gcaguilar.biciradar.core.ExternalLinks
import com.gcaguilar.biciradar.core.PermissionPrompter
import com.gcaguilar.biciradar.core.ReviewPrompter
import com.gcaguilar.biciradar.core.UpdateAvailabilityState
import com.gcaguilar.biciradar.core.compareAppVersionStrings
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.Foundation.NSURL
import platform.StoreKit.SKStoreReviewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIWindowScene
import platform.darwin.NSObject
import kotlin.coroutines.resume

@Serializable
private data class ItunesLookupResponse(
  val results: List<ItunesLookupResult> = emptyList(),
)

@Serializable
private data class ItunesLookupResult(
  val version: String? = null,
)

internal class IOSExternalLinksImpl(
  private val appConfiguration: AppConfiguration,
) : ExternalLinks {
  override fun openFeedbackForm() {
    val url = NSURL.URLWithString(appConfiguration.feedbackFormUrl) ?: return
    UIApplication.sharedApplication.openURL(
      url = url,
      options = emptyMap<Any?, Any>(),
      completionHandler = null,
    )
  }
}

@OptIn(ExperimentalForeignApi::class)
internal class IOSPermissionPrompterImpl : PermissionPrompter {
  private val locationManager = CLLocationManager()
  private val delegate = AuthorizationDelegate(this)
  private val requestMutex = Mutex()
  private var pendingContinuation: CancellableContinuation<Boolean>? = null

  init {
    locationManager.delegate = delegate
  }

  override suspend fun hasLocationPermission(): Boolean =
    when (locationManager.authorizationStatus) {
      kCLAuthorizationStatusAuthorizedWhenInUse,
      kCLAuthorizationStatusAuthorizedAlways,
      -> true

      else -> false
    }

  override suspend fun requestLocationPermission(): Boolean =
    withContext(Dispatchers.Main.immediate) {
      requestMutex.withLock {
        when (locationManager.authorizationStatus) {
          kCLAuthorizationStatusAuthorizedWhenInUse,
          kCLAuthorizationStatusAuthorizedAlways,
          -> true

          kCLAuthorizationStatusDenied,
          kCLAuthorizationStatusRestricted,
          -> false

          kCLAuthorizationStatusNotDetermined -> awaitAuthorizationChange()

          else -> awaitAuthorizationChange()
        }
      }
    }

  private suspend fun awaitAuthorizationChange(): Boolean =
    withTimeoutOrNull(AUTHORIZATION_TIMEOUT_MILLIS) {
      suspendCancellableCoroutine<Boolean> { continuation ->
        pendingContinuation?.let { previous ->
          if (previous.isActive) previous.resume(false)
        }
        pendingContinuation = continuation
        continuation.invokeOnCancellation {
          if (pendingContinuation === continuation) {
            pendingContinuation = null
          }
        }
        locationManager.requestWhenInUseAuthorization()
      }
    } ?: hasLocationPermission()

  private fun onAuthorizationChanged(manager: CLLocationManager) {
    when (manager.authorizationStatus) {
      kCLAuthorizationStatusAuthorizedWhenInUse,
      kCLAuthorizationStatusAuthorizedAlways,
      -> finishAuthorizationRequest(true)

      kCLAuthorizationStatusDenied,
      kCLAuthorizationStatusRestricted,
      -> finishAuthorizationRequest(false)

      else -> Unit
    }
  }

  private fun finishAuthorizationRequest(granted: Boolean) {
    val continuation = pendingContinuation ?: return
    pendingContinuation = null
    if (continuation.isActive) {
      continuation.resume(granted)
    }
  }

  override fun openAppSettings() {
    val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
    UIApplication.sharedApplication.openURL(
      url = url,
      options = emptyMap<Any?, Any>(),
      completionHandler = null,
    )
  }

  @OptIn(ExperimentalForeignApi::class)
  private class AuthorizationDelegate(
    private val prompter: IOSPermissionPrompterImpl,
  ) : NSObject(),
    CLLocationManagerDelegateProtocol {
    override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
      prompter.onAuthorizationChanged(manager)
    }
  }

  private companion object {
    const val AUTHORIZATION_TIMEOUT_MILLIS = 60_000L
  }
}

internal class IOSReviewPrompterImpl(
  private val appConfiguration: AppConfiguration,
) : ReviewPrompter {
  override suspend fun requestInAppReview(): Boolean {
    // `requestReviewInScene` requires a foreground-active scene; without one we report
    // that the call was never made so the caller can fall back to the store listing.
    val scene = foregroundActiveWindowScene() ?: return false
    return runCatching {
      // Scene-based API (iOS 14+); this is what actually triggers StoreKit's prompt.
      SKStoreReviewController.requestReviewInScene(scene)
      true
    }.getOrDefault(false)
  }

  private fun foregroundActiveWindowScene(): UIWindowScene? =
    UIApplication.sharedApplication.connectedScenes
      .filterIsInstance<UIWindowScene>()
      .firstOrNull { it.activationState == UISceneActivationStateForegroundActive }

  override fun openStoreWriteReview() {
    val urlString = appConfiguration.iosAppStoreUrl ?: return
    NSURL.URLWithString(urlString)?.let { url ->
      UIApplication.sharedApplication.openURL(
        url = url,
        options = emptyMap<Any?, Any>(),
        completionHandler = null,
      )
    }
  }
}

internal class IOSAppUpdatePrompterImpl(
  private val appConfiguration: AppConfiguration,
  private val httpClient: HttpClient,
  private val json: Json,
  private val currentAppVersion: String,
) : AppUpdatePrompter {
  override suspend fun checkForUpdate(): UpdateAvailabilityState {
    val bundleId = appConfiguration.iosAppBundleId.trim()
    if (bundleId.isBlank() || appConfiguration.iosAppStoreId.isBlank()) {
      return UpdateAvailabilityState.Unavailable
    }
    val url = "https://itunes.apple.com/lookup?bundleId=$bundleId"
    return runCatching {
      val body = httpClient.get(url).body<String>()
      val response = json.decodeFromString<ItunesLookupResponse>(body)
      val remoteVersion =
        response.results
          .firstOrNull()
          ?.version
          ?.trim()
          ?.takeIf { it.isNotBlank() }
          ?: return@runCatching UpdateAvailabilityState.Unavailable
      if (compareAppVersionStrings(remoteVersion, currentAppVersion) > 0) {
        val storeUrl =
          appConfiguration.iosAppStoreUrl
            ?: "https://apps.apple.com/app/id${appConfiguration.iosAppStoreId}"
        UpdateAvailabilityState.Available(
          versionName = remoteVersion,
          storeUrl = storeUrl,
          isFlexibleAllowed = false,
        )
      } else {
        UpdateAvailabilityState.Unavailable
      }
    }.getOrElse { UpdateAvailabilityState.Unknown }
  }

  override suspend fun startFlexibleUpdate(): Boolean = false

  override suspend fun completeFlexibleUpdateIfReady(): Boolean = false

  override fun openStoreListing() {
    val url =
      appConfiguration.iosAppStoreUrl
        ?: "https://apps.apple.com/app/id${appConfiguration.iosAppStoreId}"
    NSURL.URLWithString(url)?.let { storeUrl ->
      UIApplication.sharedApplication.openURL(
        url = storeUrl,
        options = emptyMap<Any?, Any>(),
        completionHandler = null,
      )
    }
  }
}
