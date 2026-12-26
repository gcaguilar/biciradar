package com.gcaguilar.biciradar.mobileui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.MONITORING_DURATION_OPTIONS_SECONDS
import com.gcaguilar.biciradar.core.Routine
import com.gcaguilar.biciradar.core.RoutineDay
import com.gcaguilar.biciradar.core.RoutineStep
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.filterStationsByQuery
import com.gcaguilar.biciradar.mobileui.usecases.FavoritesManagementUseCase
import com.gcaguilar.biciradar.mobileui.usecases.RoutineManagementUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsUseCase
import com.gcaguilar.biciradar.mobileui.usecases.savedPlaceAlertsAccess
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class RoutineStationPickerMode {
  Favorites,
  Search,
  Map,
}

data class RoutineEditorUiState(
  val routineId: String? = null,
  val name: String = "",
  val selectedDays: Set<RoutineDay> = emptySet(),
  val hour: Int = 8,
  val minute: Int = 0,
  val steps: List<RoutineStep> = emptyList(),
  val canSave: Boolean = false,
  val isSaving: Boolean = false,
  val saveError: String? = null,
  val pickerMode: RoutineStationPickerMode? = null,
  val pickerQuery: String = "",
  val filteredStations: List<Station> = emptyList(),
  val loadingSearch: Boolean = false,
  val allStations: List<Station> = emptyList(),
  val favoriteStations: List<Station> = emptyList(),
  val homeStationId: String? = null,
  val workStationId: String? = null,
  val userLocation: GeoPoint? = null,
  val stationsLoading: Boolean = false,
  /** "Always" creates a single-station alert; otherwise the editor builds a scheduled routine. */
  val isAlways: Boolean = false,
  /** New aviso: the user can still pick between "Always" and "On a schedule". */
  val canChooseWhen: Boolean = true,
  /** Set while editing an existing alert (never together with [routineId]). */
  val alertRuleId: String? = null,
  /** Alert condition: "at least N" instead of "runs out". */
  val alertAtLeast: Boolean = false,
  val alertThreshold: Int = ALERT_THRESHOLD_MIN,
  val access: SavedPlaceAlertsAccess = SavedPlaceAlertsAccess.Available,
  val loginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
)

const val ALERT_THRESHOLD_MIN = 1
const val ALERT_THRESHOLD_MAX = 20

sealed class RoutineEditorEvent {
  data object Saved : RoutineEditorEvent()
}

private data class RoutineEditorTransient(
  val name: String = "",
  val selectedDays: Set<RoutineDay> = emptySet(),
  val hour: Int = 8,
  val minute: Int = 0,
  val steps: List<RoutineStep> = emptyList(),
  val isSaving: Boolean = false,
  val saveError: String? = null,
  val pickerMode: RoutineStationPickerMode? = null,
  val pickerQuery: String = "",
  val filteredStations: List<Station> = emptyList(),
  val loadingSearch: Boolean = false,
  val isAlways: Boolean = false,
  val alertAtLeast: Boolean = false,
  val alertThreshold: Int = ALERT_THRESHOLD_MIN,
)

@AssistedInject
class RoutineEditorViewModel(
  private val routineManagementUseCase: RoutineManagementUseCase,
  private val favoritesManagementUseCase: FavoritesManagementUseCase,
  private val savedPlaceAlertsUseCase: SavedPlaceAlertsUseCase,
  private val savedPlaceAlertsAccessUseCase: SavedPlaceAlertsAccessUseCase,
  @Assisted private val routineId: String?,
  @Assisted private val prefillStationId: String?,
  @Assisted private val prefillStationName: String?,
  @Assisted private val alertRuleId: String?,
  @Assisted private val startAlways: Boolean,
) : ViewModel() {
  @AssistedFactory
  @ManualViewModelAssistedFactoryKey
  @ContributesIntoMap(AppScope::class)
  interface Factory : ManualViewModelAssistedFactory {
    fun create(
      routineId: String?,
      prefillStationId: String? = null,
      prefillStationName: String? = null,
      alertRuleId: String? = null,
      startAlways: Boolean = false,
    ): RoutineEditorViewModel
  }

  private val transient =
    MutableStateFlow(RoutineEditorTransient(isAlways = alertRuleId != null || (startAlways && routineId == null)))
  private val eventsFlow = MutableSharedFlow<RoutineEditorEvent>(extraBufferCapacity = 1)
  val events: SharedFlow<RoutineEditorEvent> = eventsFlow

  private val stationsState: StateFlow<StationsState> = favoritesManagementUseCase.stationsState

  init {
    viewModelScope.launch {
      routineManagementUseCase.bootstrap()
      when {
        alertRuleId != null -> {
          savedPlaceAlertsUseCase.rules.value.firstOrNull { it.id == alertRuleId }?.let { rule ->
            val condition = rule.condition
            val isBikes =
              condition is SavedPlaceAlertCondition.BikesEqualsZero ||
                condition is SavedPlaceAlertCondition.BikesAtLeast
            transient.value =
              transient.value.copy(
                isAlways = true,
                alertAtLeast =
                  condition is SavedPlaceAlertCondition.BikesAtLeast ||
                    condition is SavedPlaceAlertCondition.DocksAtLeast,
                alertThreshold =
                  when (condition) {
                    is SavedPlaceAlertCondition.BikesAtLeast -> condition.count
                    is SavedPlaceAlertCondition.DocksAtLeast -> condition.count
                    else -> ALERT_THRESHOLD_MIN
                  }.coerceIn(ALERT_THRESHOLD_MIN, ALERT_THRESHOLD_MAX),
                steps =
                  listOf(
                    RoutineStep(
                      id = "step-${Random.nextLong().toString(36)}",
                      stationId = rule.target.stationId,
                      stationName = rule.target.stationName.orEmpty(),
                      cityId = rule.target.cityId,
                      durationSeconds = MONITORING_DURATION_OPTIONS_SECONDS.firstOrNull() ?: 600,
                      kind = if (isBikes) SurfaceMonitoringKind.Bikes else SurfaceMonitoringKind.Docks,
                    ),
                  ),
              )
          }
        }

        routineId != null -> {
          routineManagementUseCase.routineById(routineId)?.let { routine ->
            transient.value =
              transient.value.copy(
                name = routine.name,
                selectedDays = routine.daysOfWeek,
                hour = routine.hour,
                minute = routine.minute,
                steps = routine.steps,
              )
          }
        }

        prefillStationId != null -> {
          transient.value =
            transient.value.copy(
              steps =
                listOf(
                  RoutineStep(
                    id = "step-${Random.nextLong().toString(36)}",
                    stationId = prefillStationId,
                    stationName = prefillStationName.orEmpty(),
                    cityId = routineManagementUseCase.currentCityId,
                    durationSeconds = MONITORING_DURATION_OPTIONS_SECONDS.firstOrNull() ?: 600,
                    // A trip arrival watches free docks; an alert from a station defaults to bikes.
                    kind = if (startAlways) SurfaceMonitoringKind.Bikes else SurfaceMonitoringKind.Docks,
                  ),
                ),
            )
        }
      }
    }
  }

  private val baseState: Flow<RoutineEditorUiState> =
    combine(
      transient,
      stationsState,
      favoritesManagementUseCase.favoriteIds,
      favoritesManagementUseCase.homeStationId,
      favoritesManagementUseCase.workStationId,
    ) { t, stations, favoriteIds, homeId, workId ->
      val favoriteStations =
        stations.stations
          .filter { it.id in favoriteIds || it.id == homeId || it.id == workId }
          .sortedWith(
            compareBy<Station> { it.id != homeId }
              .thenBy { it.id != workId }
              .thenBy { it.name },
          )
      val filtered =
        if (t.pickerQuery.isBlank()) {
          emptyList()
        } else {
          filterStationsByQuery(stations.stations, t.pickerQuery)
        }
      RoutineEditorUiState(
        routineId = routineId,
        name = t.name,
        selectedDays = t.selectedDays,
        hour = t.hour,
        minute = t.minute,
        steps = t.steps,
        canSave =
          if (t.isAlways) {
            t.steps.size == 1 && !t.isSaving
          } else {
            t.selectedDays.isNotEmpty() && t.steps.isNotEmpty() && !t.isSaving
          },
        isSaving = t.isSaving,
        saveError = t.saveError,
        pickerMode = t.pickerMode,
        pickerQuery = t.pickerQuery,
        filteredStations = filtered,
        loadingSearch = t.loadingSearch,
        allStations = stations.stations,
        favoriteStations = favoriteStations,
        homeStationId = homeId,
        workStationId = workId,
        userLocation = stations.userLocation,
        stationsLoading = stations.isLoading,
        isAlways = t.isAlways,
        canChooseWhen = routineId == null && alertRuleId == null,
        alertRuleId = alertRuleId,
        alertAtLeast = t.alertAtLeast,
        alertThreshold = t.alertThreshold,
      )
    }

  val uiState: StateFlow<RoutineEditorUiState> =
    combine(
      baseState,
      savedPlaceAlertsAccessUseCase.authState,
      savedPlaceAlertsAccessUseCase.loginState,
    ) { state, authState, loginState ->
      val access = savedPlaceAlertsAccess(authState, savedPlaceAlertsAccessUseCase.isBackendConfigured)
      state.copy(
        access = access,
        loginState = loginState,
        // Alerts are only delivered with an account; schedules keep their previous behaviour.
        canSave = state.canSave && (!state.isAlways || access == SavedPlaceAlertsAccess.Available),
      )
    }.stateIn(
      viewModelScope,
      SharingStarted.Eagerly,
      RoutineEditorUiState(),
    )

  fun onNameChange(name: String) {
    transient.update { it.copy(name = name) }
  }

  fun onDayToggle(day: RoutineDay) {
    transient.update {
      val days =
        if (day in it.selectedDays) {
          it.selectedDays - day
        } else {
          it.selectedDays + day
        }
      it.copy(selectedDays = days)
    }
  }

  fun onTimeChanged(
    hour: Int,
    minute: Int,
  ) {
    transient.update { it.copy(hour = hour, minute = minute) }
  }

  fun onAddStep(station: Station) {
    val step =
      RoutineStep(
        id = "step-${Random.nextLong().toString(36)}",
        stationId = station.id,
        stationName = station.name,
        cityId = routineManagementUseCase.currentCityId,
        durationSeconds = MONITORING_DURATION_OPTIONS_SECONDS.firstOrNull() ?: 600,
        kind = SurfaceMonitoringKind.Bikes,
      )
    transient.update { it.copy(steps = if (it.isAlways) listOf(step) else it.steps + step) }
  }

  fun onAlwaysChanged(always: Boolean) {
    // Alerts watch one station: keep the first when switching from a multi-station schedule.
    transient.update { it.copy(isAlways = always, steps = if (always) it.steps.take(1) else it.steps) }
  }

  fun onAlertAtLeastChanged(atLeast: Boolean) {
    transient.update { it.copy(alertAtLeast = atLeast) }
  }

  fun onAlertThresholdChanged(count: Int) {
    transient.update { it.copy(alertThreshold = count.coerceIn(ALERT_THRESHOLD_MIN, ALERT_THRESHOLD_MAX)) }
  }

  fun onSignIn() {
    viewModelScope.launch { savedPlaceAlertsAccessUseCase.login() }
  }

  fun onSignInDismissed() = savedPlaceAlertsAccessUseCase.clearLoginError()

  fun onDeleteAlert() {
    val id = alertRuleId ?: return
    viewModelScope.launch {
      savedPlaceAlertsUseCase.removeRule(id)
      eventsFlow.emit(RoutineEditorEvent.Saved)
    }
  }

  fun onRemoveStep(stepId: String) {
    transient.update { it.copy(steps = it.steps.filterNot { s -> s.id == stepId }) }
  }

  fun onStepDurationSelected(
    stepId: String,
    durationSeconds: Int,
  ) {
    transient.update {
      it.copy(
        steps =
          it.steps.map { step -> if (step.id == stepId) step.copy(durationSeconds = durationSeconds) else step },
      )
    }
  }

  fun onStepKindSelected(
    stepId: String,
    kind: SurfaceMonitoringKind,
  ) {
    transient.update {
      it.copy(
        steps =
          it.steps.map { step -> if (step.id == stepId) step.copy(kind = kind) else step },
      )
    }
  }

  fun onEnterPicker(mode: RoutineStationPickerMode) {
    transient.update {
      it.copy(
        pickerMode = mode,
        pickerQuery = "",
        filteredStations = emptyList(),
      )
    }
  }

  fun onExitPicker() {
    transient.update { it.copy(pickerMode = null, pickerQuery = "", filteredStations = emptyList()) }
  }

  fun onPickerQueryChange(query: String) {
    transient.update { it.copy(pickerQuery = query, loadingSearch = query.isNotBlank()) }
  }

  fun onSavedNavigatedAway() {
    onExitPicker()
  }

  fun onSave() {
    val t = transient.value
    if (t.isAlways) {
      saveAlert(t)
      return
    }
    if (t.selectedDays.isEmpty() || t.steps.isEmpty() || t.isSaving) return
    transient.update { it.copy(isSaving = true, saveError = null) }
    viewModelScope.launch {
      val routine =
        Routine(
          id = routineId ?: "r-${Random.nextLong().toString(36)}",
          name = t.name.trim(),
          daysOfWeek = t.selectedDays,
          hour = t.hour,
          minute = t.minute,
          isEnabled = true,
          steps = t.steps,
        )
      runCatching { routineManagementUseCase.upsert(routine) }
        .onSuccess {
          // Asked here, not at onboarding: the routine only works with push notifications.
          routineManagementUseCase.requestNotificationPermission()
          eventsFlow.emit(RoutineEditorEvent.Saved)
        }.onFailure { error ->
          if (error is CancellationException) throw error
          transient.update { state ->
            state.copy(isSaving = false, saveError = error.message ?: "Error al guardar la rutina")
          }
        }
    }
  }

  private fun saveAlert(t: RoutineEditorTransient) {
    val step = t.steps.singleOrNull() ?: return
    if (t.isSaving || savedPlaceAlertsAccessUseCase.currentAccess() != SavedPlaceAlertsAccess.Available) return
    transient.update { it.copy(isSaving = true, saveError = null) }
    val bikes = step.kind == SurfaceMonitoringKind.Bikes
    val condition =
      when {
        t.alertAtLeast && bikes -> SavedPlaceAlertCondition.BikesAtLeast(t.alertThreshold)
        t.alertAtLeast -> SavedPlaceAlertCondition.DocksAtLeast(t.alertThreshold)
        bikes -> SavedPlaceAlertCondition.BikesEqualsZero
        else -> SavedPlaceAlertCondition.DocksEqualsZero
      }
    viewModelScope.launch {
      runCatching {
        if (alertRuleId != null) {
          savedPlaceAlertsUseCase.updateRule(alertRuleId, condition)
        } else {
          savedPlaceAlertsUseCase.createRule(
            SavedPlaceAlertTarget.Station(step.stationId, step.cityId, step.stationName),
            condition,
          )
        }
      }.onSuccess {
        // Asked here, not at onboarding: alerts only reach the user as push notifications.
        savedPlaceAlertsAccessUseCase.requestNotificationPermission()
        eventsFlow.emit(RoutineEditorEvent.Saved)
      }.onFailure { error ->
        if (error is CancellationException) throw error
        transient.update { it.copy(isSaving = false, saveError = error.message) }
      }
    }
  }
}
