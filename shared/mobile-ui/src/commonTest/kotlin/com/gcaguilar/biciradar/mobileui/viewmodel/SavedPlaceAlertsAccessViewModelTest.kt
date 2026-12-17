package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.City
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import com.gcaguilar.biciradar.mobileui.usecases.savedPlaceAlertsAccess
import com.gcaguilar.biciradar.testutils.FakeSavedPlaceAlertsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SavedPlaceAlertsAccessViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private class RecordingAlertsRepository : FakeSavedPlaceAlertsRepository() {
    val upserts = mutableListOf<Pair<SavedPlaceAlertTarget, SavedPlaceAlertCondition>>()

    override suspend fun upsertRule(
      target: SavedPlaceAlertTarget,
      condition: SavedPlaceAlertCondition,
      enabled: Boolean,
    ) {
      upserts += target to condition
    }
  }

  private val target =
    SavedPlaceAlertTarget.FavoriteStation(
      stationId = "station-1",
      cityId = City.ZARAGOZA.id,
      stationName = "Universidad",
    )

  private fun rule(enabled: Boolean = true) =
    SavedPlaceAlertRule(
      id = "rule-1",
      target = target,
      condition = SavedPlaceAlertCondition.BikesAtLeast(2),
      isEnabled = enabled,
    )

  @Test
  fun `access depends on backend configuration and session`() {
    assertEquals(SavedPlaceAlertsAccess.Available, savedPlaceAlertsAccess(AuthState.Authenticated, true))
    assertEquals(SavedPlaceAlertsAccess.SignInRequired, savedPlaceAlertsAccess(AuthState.Anonymous, true))
    assertEquals(SavedPlaceAlertsAccess.BackendUnavailable, savedPlaceAlertsAccess(AuthState.Anonymous, false))
    assertEquals(SavedPlaceAlertsAccess.BackendUnavailable, savedPlaceAlertsAccess(AuthState.Authenticated, false))
  }

  @Test
  fun `enabled alerts are paused only when access is not available`() {
    assertFalse(isSavedPlaceAlertPaused(rule(), SavedPlaceAlertsAccess.Available))
    assertTrue(isSavedPlaceAlertPaused(rule(), SavedPlaceAlertsAccess.SignInRequired))
    assertTrue(isSavedPlaceAlertPaused(rule(), SavedPlaceAlertsAccess.BackendUnavailable))
    assertFalse(isSavedPlaceAlertPaused(rule(enabled = false), SavedPlaceAlertsAccess.SignInRequired))
  }

  @Test
  fun `signed out creating an alert is blocked and sign in is required`() =
    runTest(dispatcher) {
      val repository = RecordingAlertsRepository()
      val viewModel = SavedPlaceAlertsViewModel(repository, alertsAccess(AlertsTestAuthProvider(AuthState.Anonymous)))
      advanceUntilIdle()

      viewModel.onUpsert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()

      assertEquals(SavedPlaceAlertsAccess.SignInRequired, viewModel.uiState.value.access)
      assertTrue(repository.upserts.isEmpty())
    }

  @Test
  fun `local only mode blocks alerts without offering sign in`() =
    runTest(dispatcher) {
      val repository = RecordingAlertsRepository()
      val viewModel =
        SavedPlaceAlertsViewModel(
          repository,
          alertsAccess(AlertsTestAuthProvider(AuthState.Anonymous), backendConfigured = false),
        )
      advanceUntilIdle()

      viewModel.onUpsert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()

      assertEquals(SavedPlaceAlertsAccess.BackendUnavailable, viewModel.uiState.value.access)
      assertTrue(repository.upserts.isEmpty())
    }

  @Test
  fun `saving an alert asks for the notification permission only when it can be delivered`() =
    runTest(dispatcher) {
      val signedInNotifier = TestLocalNotifier(notificationGranted = false)
      val signedIn =
        SavedPlaceAlertsViewModel(
          RecordingAlertsRepository(),
          alertsAccess(AlertsTestAuthProvider(AuthState.Authenticated), localNotifier = signedInNotifier),
        )
      val signedOutNotifier = TestLocalNotifier(notificationGranted = false)
      val signedOut =
        SavedPlaceAlertsViewModel(
          RecordingAlertsRepository(),
          alertsAccess(AlertsTestAuthProvider(AuthState.Anonymous), localNotifier = signedOutNotifier),
        )
      advanceUntilIdle()

      signedIn.onUpsert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      signedOut.onUpsert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()

      assertEquals(1, signedInNotifier.requestPermissionCalls)
      assertEquals(0, signedOutNotifier.requestPermissionCalls)
    }

  @Test
  fun `signed in alert is saved as before`() =
    runTest(dispatcher) {
      val repository = RecordingAlertsRepository()
      val access = alertsAccess(AlertsTestAuthProvider(AuthState.Authenticated))
      val viewModel = SavedPlaceAlertsViewModel(repository, access)
      advanceUntilIdle()

      viewModel.onUpsert(target, SavedPlaceAlertCondition.BikesAtLeast(3))
      advanceUntilIdle()

      assertEquals(SavedPlaceAlertsAccess.Available, viewModel.uiState.value.access)
      assertEquals(
        listOf<Pair<SavedPlaceAlertTarget, SavedPlaceAlertCondition>>(
          target to SavedPlaceAlertCondition.BikesAtLeast(3),
        ),
        repository.upserts.toList(),
      )
    }

  @Test
  fun `existing alerts are kept and reported paused while signed out then resume after sign in`() =
    runTest(dispatcher) {
      val repository = RecordingAlertsRepository().apply { rules.value = listOf(rule()) }
      val auth = AlertsTestAuthProvider(AuthState.Anonymous, loginResult = true)
      val viewModel = SavedPlaceAlertsViewModel(repository, alertsAccess(auth))
      advanceUntilIdle()

      val signedOut = viewModel.uiState.value
      assertEquals(1, signedOut.rules.size)
      assertTrue(isSavedPlaceAlertPaused(signedOut.rules.single(), signedOut.access))

      viewModel.onSignIn()
      advanceUntilIdle()

      assertEquals(1, auth.loginCalls)
      val signedIn = viewModel.uiState.value
      assertEquals(1, signedIn.rules.size)
      assertEquals(SavedPlaceAlertsAccess.Available, signedIn.access)
      assertFalse(isSavedPlaceAlertPaused(signedIn.rules.single(), signedIn.access))
    }

  @Test
  fun `sign in exposes progress and ignores a second tap while running`() =
    runTest(dispatcher) {
      val auth = AlertsTestAuthProvider(AuthState.Anonymous, loginResult = true)
      val gate = CompletableDeferred<Unit>()
      auth.loginGate = gate
      val viewModel = SavedPlaceAlertsViewModel(RecordingAlertsRepository(), alertsAccess(auth))
      advanceUntilIdle()

      viewModel.onSignIn()
      advanceUntilIdle()
      assertTrue(viewModel.alertsLoginState.value.inProgress)

      viewModel.onSignIn()
      advanceUntilIdle()
      assertEquals(1, auth.loginCalls)

      gate.complete(Unit)
      advanceUntilIdle()
      assertEquals(SavedPlaceAlertsLoginState(), viewModel.alertsLoginState.value)
      assertEquals(SavedPlaceAlertsAccess.Available, viewModel.uiState.value.access)
    }

  @Test
  fun `failed sign in exposes error and keeps prompt until retry succeeds`() =
    runTest(dispatcher) {
      val auth = AlertsTestAuthProvider(AuthState.Anonymous, loginResult = false)
      val viewModel = SavedPlaceAlertsViewModel(RecordingAlertsRepository(), alertsAccess(auth))
      advanceUntilIdle()

      viewModel.onSignIn()
      advanceUntilIdle()
      assertEquals(SavedPlaceAlertsLoginState(inProgress = false, error = true), viewModel.alertsLoginState.value)
      assertEquals(SavedPlaceAlertsAccess.SignInRequired, viewModel.uiState.value.access)

      val gate = CompletableDeferred<Unit>()
      auth.loginGate = gate
      auth.loginResult = true
      viewModel.onSignIn()
      advanceUntilIdle()
      assertEquals(SavedPlaceAlertsLoginState(inProgress = true, error = false), viewModel.alertsLoginState.value)

      gate.complete(Unit)
      advanceUntilIdle()
      assertEquals(SavedPlaceAlertsLoginState(), viewModel.alertsLoginState.value)
      assertEquals(SavedPlaceAlertsAccess.Available, viewModel.uiState.value.access)
    }

  @Test
  fun `dismissing the prompt clears a sign in error`() =
    runTest(dispatcher) {
      val auth = AlertsTestAuthProvider(AuthState.Anonymous, loginResult = false)
      val viewModel = SavedPlaceAlertsViewModel(RecordingAlertsRepository(), alertsAccess(auth))
      advanceUntilIdle()
      viewModel.onSignIn()
      advanceUntilIdle()
      assertTrue(viewModel.alertsLoginState.value.error)

      viewModel.onSignInDismissed()

      assertEquals(SavedPlaceAlertsLoginState(), viewModel.alertsLoginState.value)
    }
}
