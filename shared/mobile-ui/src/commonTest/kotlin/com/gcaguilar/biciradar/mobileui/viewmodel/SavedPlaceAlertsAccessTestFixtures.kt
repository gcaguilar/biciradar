package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.backend.BackendConfig
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import kotlinx.coroutines.flow.MutableStateFlow

internal class AlertsTestAuthProvider(
  initialState: AuthState,
  private val loginResult: Boolean = initialState == AuthState.Authenticated,
) : AuthProvider {
  override val credentialsState = MutableStateFlow(initialState)
  var loginCalls = 0

  override suspend fun login(): Boolean {
    loginCalls++
    if (loginResult) credentialsState.value = AuthState.Authenticated
    return loginResult
  }

  override suspend fun logout() {
    credentialsState.value = AuthState.Anonymous
  }

  override suspend fun accessToken(): String? = null
}

internal const val ALERTS_TEST_BACKEND_URL = "https://backend.test"

internal fun alertsAccess(
  authProvider: AuthProvider,
  backendConfigured: Boolean = true,
): SavedPlaceAlertsAccessUseCase =
  SavedPlaceAlertsAccessUseCase(
    authProvider = authProvider,
    backendConfig = BackendConfig(if (backendConfigured) ALERTS_TEST_BACKEND_URL else null),
  )

internal fun signedInAlertsAccess(): SavedPlaceAlertsAccessUseCase =
  alertsAccess(AlertsTestAuthProvider(AuthState.Authenticated))
