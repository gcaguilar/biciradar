package com.gcaguilar.biciradar.mobileui.viewmodel

import com.gcaguilar.biciradar.core.FavoriteCategory
import com.gcaguilar.biciradar.core.FavoritesCategorizationCapability
import com.gcaguilar.biciradar.core.Routine
import com.gcaguilar.biciradar.core.RoutineDay
import com.gcaguilar.biciradar.core.RoutineRepository
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.auth.NoOpAuthProvider
import com.gcaguilar.biciradar.core.backend.BackendConfig
import com.gcaguilar.biciradar.mobileui.usecases.FavoritesManagementUseCase
import com.gcaguilar.biciradar.mobileui.usecases.RoutineManagementUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccessUseCase
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsUseCase
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSavedPlaceAlertsRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RoutineEditorViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun buildViewModel(
    routineId: String? = null,
    prefillStationId: String? = null,
    prefillStationName: String? = null,
    alertRuleId: String? = null,
    startAlways: Boolean = false,
    alertsRepo: RecordingAlertsRepository = RecordingAlertsRepository(),
    access: SavedPlaceAlertsAccessUseCase = signedInAlertsAccess(),
    localNotifier: TestLocalNotifier = TestLocalNotifier(notificationGranted = true),
  ): Triple<RoutineEditorViewModel, FakeRoutineRepository, FakeFavoriteRepository> {
    val stationsRepo = FakeStationsRepository()
    val favoritesRepo = FakeFavoriteRepository()
    val routineRepo = FakeRoutineRepository()
    val viewModel =
      RoutineEditorViewModel(
        routineManagementUseCase =
          RoutineManagementUseCase(
            routineRepo,
            stationsRepo,
            FakeSettingsRepository(),
            NoOpAuthProvider,
            BackendConfig(),
            localNotifier,
          ),
        favoritesManagementUseCase =
          FavoritesManagementUseCase(
            favoritesRepository = favoritesRepo,
            favoritesCategories = favoritesRepo,
            stationsRepository = stationsRepo,
            settingsRepository = FakeSettingsRepository(),
          ),
        savedPlaceAlertsUseCase = SavedPlaceAlertsUseCase(alertsRepo),
        savedPlaceAlertsAccessUseCase = access,
        routineId = routineId,
        prefillStationId = prefillStationId,
        prefillStationName = prefillStationName,
        alertRuleId = alertRuleId,
        startAlways = startAlways,
      )
    return Triple(viewModel, routineRepo, favoritesRepo)
  }

  @Test
  fun `can save only after days and at least one station are set`() =
    runTest(dispatcher) {
      val (viewModel, _, favoritesRepo) = buildViewModel()
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()

      assertTrue(!viewModel.uiState.value.canSave)
      viewModel.onDayToggle(RoutineDay.MONDAY)
      advanceUntilIdle()
      assertTrue(!viewModel.uiState.value.canSave)

      val station =
        viewModel.uiState.value.favoriteStations
          .single()
      viewModel.onAddStep(station)
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.canSave)
    }

  @Test
  fun `favorites appear in picker and add step uses bike kind by default`() =
    runTest(dispatcher) {
      val (viewModel, _, favoritesRepo) = buildViewModel()
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()

      assertEquals(
        "station-1",
        viewModel.uiState.value.favoriteStations
          .single()
          .id,
      )

      viewModel.onAddStep(
        viewModel.uiState.value.favoriteStations
          .single(),
      )
      advanceUntilIdle()
      val step =
        viewModel.uiState.value.steps
          .single()
      assertEquals("station-1", step.stationId)
      assertEquals(SurfaceMonitoringKind.Bikes, step.kind)
    }

  @Test
  fun `saving emits event and persists routine with schedule and steps`() =
    runTest(dispatcher) {
      val (viewModel, routineRepo, favoritesRepo) = buildViewModel()
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()

      viewModel.onNameChange("Gimnasio")
      viewModel.onDayToggle(RoutineDay.MONDAY)
      viewModel.onDayToggle(RoutineDay.WEDNESDAY)
      viewModel.onTimeChanged(7, 5)
      viewModel.onAddStep(
        viewModel.uiState.value.favoriteStations
          .single(),
      )
      advanceUntilIdle()
      val stepId =
        viewModel.uiState.value.steps
          .single()
          .id
      viewModel.onStepKindSelected(stepId, SurfaceMonitoringKind.Docks)
      viewModel.onRemoveStep("missing-step")

      var saved = false
      val collector =
        launch(dispatcher) {
          viewModel.events.collect { event ->
            if (event is RoutineEditorEvent.Saved) saved = true
          }
        }

      viewModel.onSave()
      advanceUntilIdle()
      collector.cancel()

      assertTrue(saved)
      val persisted = assertNotNull(routineRepo.lastSaved)
      assertEquals("Gimnasio", persisted.name)
      assertEquals(setOf(RoutineDay.MONDAY, RoutineDay.WEDNESDAY), persisted.daysOfWeek)
      assertEquals(7, persisted.hour)
      assertEquals(5, persisted.minute)
      assertEquals(1, persisted.steps.size)
      assertEquals(SurfaceMonitoringKind.Docks, persisted.steps.single().kind)
    }

  @Test
  fun `saving a routine asks for the notification permission in context`() =
    runTest(dispatcher) {
      val notifier = TestLocalNotifier(notificationGranted = false)
      val (viewModel, routineRepo, favoritesRepo) = buildViewModel(localNotifier = notifier)
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()
      viewModel.onDayToggle(RoutineDay.MONDAY)
      viewModel.onAddStep(
        viewModel.uiState.value.favoriteStations
          .single(),
      )
      advanceUntilIdle()
      assertEquals(0, notifier.requestPermissionCalls)

      viewModel.onSave()
      advanceUntilIdle()

      // The routine is kept even when the user declines the permission.
      assertNotNull(routineRepo.lastSaved)
      assertEquals(1, notifier.requestPermissionCalls)
    }

  @Test
  fun `prefills an arrival step from a station`() =
    runTest(dispatcher) {
      val (viewModel, _, _) =
        buildViewModel(
          prefillStationId = "station-1",
          prefillStationName = "Plaza Espana",
        )
      advanceUntilIdle()

      val state = viewModel.uiState.value
      val step = state.steps.single()
      assertEquals("station-1", step.stationId)
      assertEquals("Plaza Espana", step.stationName)
      assertEquals(SurfaceMonitoringKind.Docks, step.kind)
    }

  @Test
  fun `picker search filters local stations in search and map modes and clears on exit`() =
    runTest(dispatcher) {
      val (viewModel, _, _) = buildViewModel()
      advanceUntilIdle()

      viewModel.onEnterPicker(RoutineStationPickerMode.Map)
      viewModel.onPickerQueryChange("plaza")
      advanceUntilIdle()
      assertEquals(RoutineStationPickerMode.Map, viewModel.uiState.value.pickerMode)
      assertEquals(
        listOf("station-1"),
        viewModel.uiState.value.filteredStations
          .map { it.id },
      )

      viewModel.onPickerQueryChange("sin coincidencias")
      advanceUntilIdle()
      assertTrue(
        viewModel.uiState.value.filteredStations
          .isEmpty(),
      )

      viewModel.onExitPicker()
      advanceUntilIdle()
      val cleared = viewModel.uiState.value
      assertEquals(null, cleared.pickerMode)
      assertEquals("", cleared.pickerQuery)
      assertTrue(cleared.filteredStations.isEmpty())

      viewModel.onEnterPicker(RoutineStationPickerMode.Search)
      viewModel.onPickerQueryChange("plaza")
      advanceUntilIdle()
      assertEquals(
        listOf("station-1"),
        viewModel.uiState.value.filteredStations
          .map { it.id },
      )
    }

  /** Stores what the core defaults write through [replaceAll], so tests can read the alerts back. */
  class RecordingAlertsRepository : FakeSavedPlaceAlertsRepository() {
    override suspend fun replaceAll(rules: List<SavedPlaceAlertRule>) {
      this.rules.value = rules
    }

    override suspend fun removeRule(ruleId: String) {
      rules.value = rules.value.filterNot { it.id == ruleId }
    }
  }

  @Test
  fun `always mode saves a station alert instead of a routine`() =
    runTest(dispatcher) {
      val alerts = RecordingAlertsRepository()
      val (viewModel, routineRepo, favoritesRepo) = buildViewModel(startAlways = true, alertsRepo = alerts)
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.isAlways)
      assertTrue(viewModel.uiState.value.canChooseWhen)

      viewModel.onAddStep(
        viewModel.uiState.value.favoriteStations
          .single(),
      )
      advanceUntilIdle()
      viewModel.onStepKindSelected(
        viewModel.uiState.value.steps
          .single()
          .id,
        SurfaceMonitoringKind.Docks,
      )
      viewModel.onAlertAtLeastChanged(true)
      viewModel.onAlertThresholdChanged(3)
      advanceUntilIdle()
      assertTrue(viewModel.uiState.value.canSave)

      viewModel.onSave()
      advanceUntilIdle()

      val rule = alerts.rules.value.single()
      assertEquals(SavedPlaceAlertCondition.DocksAtLeast(3), rule.condition)
      assertEquals("station-1", rule.target.stationId)
      assertTrue(rule.target is SavedPlaceAlertTarget.Station)
      assertEquals(null, routineRepo.lastSaved)
    }

  @Test
  fun `always mode cannot be saved without an account`() =
    runTest(dispatcher) {
      val alerts = RecordingAlertsRepository()
      val signedOut = alertsAccess(AlertsTestAuthProvider(AuthState.Anonymous))
      val (viewModel, _, favoritesRepo) = buildViewModel(startAlways = true, alertsRepo = alerts, access = signedOut)
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()
      viewModel.onAddStep(
        viewModel.uiState.value.favoriteStations
          .single(),
      )
      advanceUntilIdle()

      assertEquals(SavedPlaceAlertsAccess.SignInRequired, viewModel.uiState.value.access)
      assertTrue(!viewModel.uiState.value.canSave)
      viewModel.onSave()
      advanceUntilIdle()
      assertTrue(alerts.rules.value.isEmpty())
    }

  @Test
  fun `switching to always keeps one station and picking replaces it`() =
    runTest(dispatcher) {
      val (viewModel, _, favoritesRepo) = buildViewModel()
      favoritesRepo.favoriteIds.value = setOf("station-1")
      advanceUntilIdle()
      val first =
        viewModel.uiState.value.favoriteStations
          .single()
      val second = first.copy(id = "station-2", name = "Otra")
      viewModel.onAddStep(first)
      viewModel.onAddStep(second)
      advanceUntilIdle()
      assertEquals(2, viewModel.uiState.value.steps.size)

      viewModel.onAlwaysChanged(true)
      advanceUntilIdle()
      assertEquals(
        listOf("station-1"),
        viewModel.uiState.value.steps
          .map { it.stationId },
      )

      viewModel.onAddStep(second)
      advanceUntilIdle()
      assertEquals(
        listOf("station-2"),
        viewModel.uiState.value.steps
          .map { it.stationId },
      )
    }

  @Test
  fun `editing an alert loads it and updates only that alert`() =
    runTest(dispatcher) {
      val alerts = RecordingAlertsRepository()
      val target = SavedPlaceAlertTarget.Station("station-1", "zaragoza", "Universidad")
      val first = SavedPlaceAlertRule("alert-a", target, SavedPlaceAlertCondition.BikesAtLeast(4))
      val second = SavedPlaceAlertRule("alert-b", target, SavedPlaceAlertCondition.DocksEqualsZero)
      alerts.rules.value = listOf(first, second)
      val (viewModel, _, _) = buildViewModel(alertRuleId = "alert-a", alertsRepo = alerts)
      advanceUntilIdle()

      val state = viewModel.uiState.value
      assertTrue(state.isAlways)
      assertTrue(!state.canChooseWhen)
      assertTrue(state.alertAtLeast)
      assertEquals(4, state.alertThreshold)
      assertEquals(SurfaceMonitoringKind.Bikes, state.steps.single().kind)
      assertEquals("Universidad", state.steps.single().stationName)

      viewModel.onAlertThresholdChanged(6)
      viewModel.onSave()
      advanceUntilIdle()

      assertEquals(
        SavedPlaceAlertCondition.BikesAtLeast(6),
        alerts.rules.value
          .first { it.id == "alert-a" }
          .condition,
      )
      assertEquals(
        SavedPlaceAlertCondition.DocksEqualsZero,
        alerts.rules.value
          .first { it.id == "alert-b" }
          .condition,
      )
    }

  @Test
  fun `deleting an alert removes only that one`() =
    runTest(dispatcher) {
      val alerts = RecordingAlertsRepository()
      val target = SavedPlaceAlertTarget.Station("station-1", "zaragoza", "Universidad")
      alerts.rules.value =
        listOf(
          SavedPlaceAlertRule("alert-a", target, SavedPlaceAlertCondition.BikesEqualsZero),
          SavedPlaceAlertRule("alert-b", target, SavedPlaceAlertCondition.DocksEqualsZero),
        )
      val (viewModel, _, _) = buildViewModel(alertRuleId = "alert-a", alertsRepo = alerts)
      advanceUntilIdle()

      viewModel.onDeleteAlert()
      advanceUntilIdle()

      assertEquals(listOf("alert-b"), alerts.rules.value.map { it.id })
    }
}

private class FakeRoutineRepository : RoutineRepository {
  private val mutable = MutableStateFlow<List<Routine>>(emptyList())
  override val state: StateFlow<List<Routine>> = mutable
  var lastSaved: Routine? = null

  override suspend fun bootstrap() = Unit

  override fun routineById(id: String): Routine? = mutable.value.firstOrNull { it.id == id }

  override suspend fun upsertRoutine(routine: Routine) {
    lastSaved = routine
    mutable.value = (mutable.value.filterNot { it.id == routine.id } + routine)
  }

  override suspend fun deleteRoutine(id: String) {
    mutable.value = mutable.value.filterNot { it.id == id }
  }

  override suspend fun setEnabled(
    id: String,
    enabled: Boolean,
  ) {
    mutable.value = mutable.value.map { if (it.id == id) it.copy(isEnabled = enabled) else it }
  }
}

private class FakeFavoriteRepository :
  FakeFavoritesRepository(),
  FavoritesCategorizationCapability {
  override val categories: StateFlow<List<FavoriteCategory>> = MutableStateFlow(emptyList())
  override val stationCategory: StateFlow<Map<String, String>> = MutableStateFlow(emptyMap())

  override suspend fun upsertCategory(
    id: String,
    label: String,
    isSystem: Boolean,
  ) = Unit

  override suspend fun removeCategory(categoryId: String) = Unit

  override suspend fun assignStationToCategory(
    stationId: String,
    categoryId: String?,
  ) = Unit
}
