package com.gcaguilar.biciradar.mobileui.usecases

import com.gcaguilar.biciradar.core.LocalNotifier
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.backend.BackendConfig
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Whether saved-place alerts can actually be delivered. They are pushed by the
 * backend, so they need both a configured backend and a signed-in account.
 */
enum class SavedPlaceAlertsAccess {
  /** Signed in with a configured backend: alerts are synced and delivered. */
  Available,

  /** Backend configured but no session: alerts stay local and paused. */
  SignInRequired,

  /** No backend in this build (local-only mode): alerts cannot be delivered. */
  BackendUnavailable,
}

fun savedPlaceAlertsAccess(
  authState: AuthState,
  isBackendConfigured: Boolean,
): SavedPlaceAlertsAccess =
  when {
    !isBackendConfigured -> SavedPlaceAlertsAccess.BackendUnavailable
    authState == AuthState.Authenticated -> SavedPlaceAlertsAccess.Available
    else -> SavedPlaceAlertsAccess.SignInRequired
  }

/** An enabled rule that exists locally but cannot be delivered without access. */
fun isSavedPlaceAlertPaused(
  rule: SavedPlaceAlertRule,
  access: SavedPlaceAlertsAccess,
): Boolean = rule.isEnabled && access != SavedPlaceAlertsAccess.Available

/** Progress and outcome of the sign-in started from the saved-place alert prompt. */
data class SavedPlaceAlertsLoginState(
  val inProgress: Boolean = false,
  val error: Boolean = false,
)

/** Exposes the account state that gates saved-place alerts and the sign-in action. */
@Inject
class SavedPlaceAlertsAccessUseCase(
  private val authProvider: AuthProvider,
  private val backendConfig: BackendConfig,
  private val localNotifier: LocalNotifier,
) {
  val authState: StateFlow<AuthState> = authProvider.credentialsState

  val isBackendConfigured: Boolean get() = backendConfig.isConfigured

  /**
   * Asks for the notification permission at the moment an alert is saved, the first time it is
   * actually useful. The alert is kept even if the user declines: it stays paused on the device
   * and Profile shows the permission status with a shortcut to the system settings.
   */
  suspend fun requestNotificationPermission(): Boolean = localNotifier.requestPermission()

  fun currentAccess(): SavedPlaceAlertsAccess = savedPlaceAlertsAccess(authState.value, isBackendConfigured)

  private val _loginState = MutableStateFlow(SavedPlaceAlertsLoginState())
  val loginState: StateFlow<SavedPlaceAlertsLoginState> = _loginState.asStateFlow()

  /**
   * Signs in, exposing progress and failure through [loginState]. A call made while another
   * sign-in is running is ignored and returns false.
   */
  suspend fun login(): Boolean {
    var started = false
    _loginState.update { current ->
      if (current.inProgress) {
        current
      } else {
        started = true
        SavedPlaceAlertsLoginState(inProgress = true)
      }
    }
    if (!started) return false
    val success =
      try {
        authProvider.login()
      } catch (cancelled: CancellationException) {
        _loginState.value = SavedPlaceAlertsLoginState()
        throw cancelled
      } catch (_: Exception) {
        false
      }
    _loginState.value = SavedPlaceAlertsLoginState(error = !success)
    return success
  }

  /** Forgets a previous sign-in failure, e.g. when the prompt is dismissed. */
  fun clearLoginError() {
    _loginState.update { if (it.inProgress) it else SavedPlaceAlertsLoginState() }
  }
}
