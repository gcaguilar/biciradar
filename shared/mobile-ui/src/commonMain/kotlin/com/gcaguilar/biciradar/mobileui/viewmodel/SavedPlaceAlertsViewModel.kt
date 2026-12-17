package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.SavedPlaceAlertsRepository
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.savedPlaceAlertsAccess
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SavedPlaceAlertsUiState(
  val rules: List<SavedPlaceAlertRule> = emptyList(),
  /** Whether alerts can be delivered; anything but Available means existing alerts are paused. */
  val access: SavedPlaceAlertsAccess = SavedPlaceAlertsAccess.Available,
)

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class)
class SavedPlaceAlertsViewModel(
  private val savedPlaceAlertsRepository: SavedPlaceAlertsRepository,
  private val savedPlaceAlertsAccessUseCase: SavedPlaceAlertsAccessUseCase,
) : ViewModel() {
  val uiState: StateFlow<SavedPlaceAlertsUiState> =
    combine(
      savedPlaceAlertsRepository.rules,
      savedPlaceAlertsAccessUseCase.authState,
    ) { rules, authState ->
      SavedPlaceAlertsUiState(
        rules = rules,
        access = savedPlaceAlertsAccess(authState, savedPlaceAlertsAccessUseCase.isBackendConfigured),
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.Eagerly,
      initialValue =
        SavedPlaceAlertsUiState(
          rules = savedPlaceAlertsRepository.rules.value,
          access = savedPlaceAlertsAccessUseCase.currentAccess(),
        ),
    )

  init {
    viewModelScope.launch {
      savedPlaceAlertsRepository.bootstrap()
    }
  }

  fun onSetEnabled(
    ruleId: String,
    enabled: Boolean,
  ) {
    viewModelScope.launch {
      savedPlaceAlertsRepository.setRuleEnabled(ruleId, enabled)
    }
  }

  fun onUpsert(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
  ) {
    // Without an account the backend never delivers the alert: do not store it as if it were active.
    if (savedPlaceAlertsAccessUseCase.currentAccess() != SavedPlaceAlertsAccess.Available) return
    viewModelScope.launch {
      savedPlaceAlertsRepository.upsertRule(target, condition)
      savedPlaceAlertsAccessUseCase.requestNotificationPermission()
    }
  }

  val alertsLoginState: StateFlow<SavedPlaceAlertsLoginState> get() = savedPlaceAlertsAccessUseCase.loginState

  fun onSignInDismissed() = savedPlaceAlertsAccessUseCase.clearLoginError()

  fun onSignIn() {
    viewModelScope.launch { savedPlaceAlertsAccessUseCase.login() }
  }

  fun onRemoveRule(ruleId: String) {
    viewModelScope.launch {
      savedPlaceAlertsRepository.removeRule(ruleId)
    }
  }
}
