package com.gcaguilar.biciradar.mobileui.usecases

import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.backend.BackendConfig
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.StateFlow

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

/** Exposes the account state that gates saved-place alerts and the sign-in action. */
@Inject
class SavedPlaceAlertsAccessUseCase(
  private val authProvider: AuthProvider,
  private val backendConfig: BackendConfig,
) {
  val authState: StateFlow<AuthState> = authProvider.credentialsState

  val isBackendConfigured: Boolean get() = backendConfig.isConfigured

  fun currentAccess(): SavedPlaceAlertsAccess = savedPlaceAlertsAccess(authState.value, isBackendConfigured)

  suspend fun login(): Boolean = authProvider.login()
}
