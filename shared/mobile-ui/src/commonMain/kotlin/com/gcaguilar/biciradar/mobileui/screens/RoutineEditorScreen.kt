package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.gcaguilar.biciradar.core.MONITORING_DURATION_OPTIONS_SECONDS
import com.gcaguilar.biciradar.core.RoutineDay
import com.gcaguilar.biciradar.core.RoutineStep
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorChangeStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorEditTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorModeAtLeast
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorModeZero
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorNewTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWatchLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWhenAlways
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWhenLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWhenSchedule
import com.gcaguilar.biciradar.mobile_ui.generated.resources.back
import com.gcaguilar.biciradar.mobile_ui.generated.resources.bikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineAddStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayFri
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayFriFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayMon
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayMonFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDaySat
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDaySatFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDaySun
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDaySunFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayThu
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayThuFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayTue
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayTueFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayWed
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDayWedFull
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDaysLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDurationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDurationMinutes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineKindBikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineKindDocks
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineKindLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineMonitoringNote
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineNameLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineRemoveStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineSave
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineStationsLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineTimeLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsConditionTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsRemove
import com.gcaguilar.biciradar.mobile_ui.generated.resources.slots
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.ChoiceGroup
import com.gcaguilar.biciradar.mobileui.EditorSection
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.PlatformBackHandler
import com.gcaguilar.biciradar.mobileui.SavedPlaceAlertAccessBanner
import com.gcaguilar.biciradar.mobileui.SavedPlaceAlertThresholdKind
import com.gcaguilar.biciradar.mobileui.SavedPlaceAlertThresholdState
import com.gcaguilar.biciradar.mobileui.ThresholdStepper
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineEditorUiState
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineStationPickerMode
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RoutineEditorScreen(
  state: RoutineEditorUiState,
  mobilePlatform: MobileUiPlatform,
  isMapReady: Boolean,
  paddingValues: PaddingValues,
  onBack: () -> Unit,
  onNameChange: (String) -> Unit,
  onDayToggle: (RoutineDay) -> Unit,
  onTimeChanged: (Int, Int) -> Unit,
  onAddStation: () -> Unit,
  onRemoveStep: (String) -> Unit,
  onStepDurationSelected: (String, Int) -> Unit,
  onStepKindSelected: (String, SurfaceMonitoringKind) -> Unit,
  onSave: () -> Unit,
  onAlwaysChanged: (Boolean) -> Unit,
  onAlertAtLeastChanged: (Boolean) -> Unit,
  onAlertThresholdChanged: (Int) -> Unit,
  onSignIn: () -> Unit,
  onSignInDismissed: () -> Unit,
  onDeleteAlert: () -> Unit,
  onExitPicker: () -> Unit,
  onPickerModeChange: (RoutineStationPickerMode) -> Unit,
  onPickerQueryChange: (String) -> Unit,
  onStationPicked: (com.gcaguilar.biciradar.core.Station) -> Unit,
) {
  if (state.pickerMode != null) {
    PlatformBackHandler(enabled = true, onBack = onExitPicker)
    RoutineStationPickerScreen(
      state = state,
      mobilePlatform = mobilePlatform,
      isMapReady = isMapReady,
      paddingValues = paddingValues,
      onBack = onExitPicker,
      onModeChange = onPickerModeChange,
      onQueryChange = onPickerQueryChange,
      onStationPicked = onStationPicked,
    )
    return
  }

  PlatformBackHandler(enabled = true, onBack = onBack)
  val topBarScroll = TopAppBarDefaults.pinnedScrollBehavior()
  Scaffold(
    modifier =
      Modifier
        .nestedScroll(topBarScroll.nestedScrollConnection)
        .fillMaxSize()
        .padding(paddingValues),
    topBar = {
      TopAppBar(
        colors = biziTopAppBarColors(mobilePlatform),
        scrollBehavior = topBarScroll,
        title = {
          Text(
            text =
              stringResource(
                if (state.routineId == null && state.alertRuleId == null) {
                  Res.string.alertEditorNewTitle
                } else {
                  Res.string.alertEditorEditTitle
                },
              ),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(Res.string.back),
            )
          }
        },
      )
    },
    containerColor = pageBackgroundColor(mobilePlatform),
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .imePadding(),
      contentAlignment = Alignment.TopCenter,
    ) {
      LazyColumn(
        modifier =
          Modifier
            .fillMaxSize()
            .responsivePageWidth(),
        contentPadding = PaddingValues(BiziSpacing.screenPadding),
        verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
      ) {
        if (state.access != SavedPlaceAlertsAccess.Available) {
          item("access") {
            SavedPlaceAlertAccessBanner(
              access = state.access,
              onSignIn = onSignIn,
              loginState = state.loginState,
              onSignInDismissed = onSignInDismissed,
            )
          }
        }

        if (state.canChooseWhen) {
          item("when") {
            EditorSection(stringResource(Res.string.alertEditorWhenLabel)) {
              ChoiceGroup(
                options =
                  listOf(
                    stringResource(Res.string.alertEditorWhenAlways),
                    stringResource(Res.string.alertEditorWhenSchedule),
                  ),
                selectedIndex = if (state.isAlways) 0 else 1,
                onSelect = { onAlwaysChanged(it == 0) },
                testTags = listOf(BiziTestTags.AlertWhenAlways, BiziTestTags.AlertWhenSchedule),
              )
            }
          }
        }

        if (state.isAlways) {
          alwaysItems(
            state = state,
            onAddStation = onAddStation,
            onStepKindSelected = onStepKindSelected,
            onAlertAtLeastChanged = onAlertAtLeastChanged,
            onAlertThresholdChanged = onAlertThresholdChanged,
          )
        } else {
          scheduleItems(
            state = state,
            onNameChange = onNameChange,
            onDayToggle = onDayToggle,
            onTimeChanged = onTimeChanged,
            onAddStation = onAddStation,
            onRemoveStep = onRemoveStep,
            onStepDurationSelected = onStepDurationSelected,
            onStepKindSelected = onStepKindSelected,
          )
        }

        item("save") {
          Button(
            onClick = onSave,
            enabled = state.canSave,
            modifier =
              Modifier
                .fillMaxWidth()
                .testTag(if (state.isAlways) BiziTestTags.AlertEditorSave else BiziTestTags.RoutineSaveBottom),
          ) {
            Text(stringResource(Res.string.routineSave))
          }
        }

        if (state.alertRuleId != null) {
          item("delete") {
            TextButton(
              onClick = onDeleteAlert,
              modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.AlertEditorRemove),
            ) {
              Text(
                stringResource(Res.string.savedPlaceAlertsRemove),
                color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }
      }
    }
  }
}

private fun LazyListScope.alwaysItems(
  state: RoutineEditorUiState,
  onAddStation: () -> Unit,
  onStepKindSelected: (String, SurfaceMonitoringKind) -> Unit,
  onAlertAtLeastChanged: (Boolean) -> Unit,
  onAlertThresholdChanged: (Int) -> Unit,
) {
  val step = state.steps.firstOrNull()
  item("always-station") {
    BiziCard(modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(
              start = BiziSpacing.cardPadding,
              top = BiziSpacing.rowGap,
              bottom = BiziSpacing.rowGap,
              end = BiziSpacing.rowGap,
            ),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = step?.stationName ?: stringResource(Res.string.routineStationsLabel),
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f),
        )
        // An existing alert keeps its station: changing it would be a different alert.
        if (state.alertRuleId == null) {
          TextButton(
            onClick = onAddStation,
            modifier = Modifier.testTag(BiziTestTags.RoutineAddStation),
          ) {
            Text(
              stringResource(
                if (step == null) Res.string.routineAddStation else Res.string.alertEditorChangeStation,
              ),
            )
          }
        }
      }
    }
  }
  if (step == null) return
  item("always-watch") {
    EditorSection(stringResource(Res.string.alertEditorWatchLabel)) {
      ChoiceGroup(
        options = listOf(stringResource(Res.string.bikes), stringResource(Res.string.slots)),
        selectedIndex = if (step.kind == SurfaceMonitoringKind.Bikes) 0 else 1,
        onSelect = {
          onStepKindSelected(step.id, if (it == 0) SurfaceMonitoringKind.Bikes else SurfaceMonitoringKind.Docks)
        },
        testTags = listOf(BiziTestTags.AlertKindBikes, BiziTestTags.AlertKindDocks),
      )
    }
  }
  item("always-condition") {
    EditorSection(stringResource(Res.string.savedPlaceAlertsConditionTitle)) {
      ChoiceGroup(
        options =
          listOf(
            stringResource(Res.string.alertEditorModeZero),
            stringResource(Res.string.alertEditorModeAtLeast),
          ),
        selectedIndex = if (state.alertAtLeast) 1 else 0,
        onSelect = { onAlertAtLeastChanged(it == 1) },
        testTags = listOf(BiziTestTags.AlertModeZero, BiziTestTags.AlertModeAtLeast),
      )
      if (state.alertAtLeast) {
        ThresholdStepper(
          state =
            SavedPlaceAlertThresholdState(
              kind =
                if (step.kind == SurfaceMonitoringKind.Bikes) {
                  SavedPlaceAlertThresholdKind.Bikes
                } else {
                  SavedPlaceAlertThresholdKind.Docks
                },
              count = state.alertThreshold,
            ),
          onChange = { onAlertThresholdChanged(it.count) },
        )
      }
    }
  }
}

private fun LazyListScope.scheduleItems(
  state: RoutineEditorUiState,
  onNameChange: (String) -> Unit,
  onDayToggle: (RoutineDay) -> Unit,
  onTimeChanged: (Int, Int) -> Unit,
  onAddStation: () -> Unit,
  onRemoveStep: (String) -> Unit,
  onStepDurationSelected: (String, Int) -> Unit,
  onStepKindSelected: (String, SurfaceMonitoringKind) -> Unit,
) {
  item("name") {
    OutlinedTextField(
      value = state.name,
      onValueChange = onNameChange,
      modifier = Modifier.fillMaxWidth(),
      label = { Text(stringResource(Res.string.routineNameLabel)) },
      singleLine = true,
    )
  }

  item("days") {
    Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap)) {
      Text(
        text = stringResource(Res.string.routineDaysLabel),
        style = MaterialTheme.typography.labelLarge,
      )
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
      ) {
        RoutineDay.entries.forEach { day ->
          val fullDayName = routineDayFullLabel(day)
          FilterChip(
            selected = day in state.selectedDays,
            onClick = { onDayToggle(day) },
            label = { Text(routineDayLabel(day)) },
            modifier =
              Modifier
                .testTag(BiziTestTags.routineDay(day.name))
                .semantics { contentDescription = fullDayName },
            shapes = FilterChipDefaults.shapes(),
          )
        }
      }
    }
  }

  item("time") {
    Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap)) {
      Text(
        text = stringResource(Res.string.routineTimeLabel),
        style = MaterialTheme.typography.labelLarge,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap)) {
        TimeDropdown(
          label = state.hour.toString().padStart(2, '0'),
          options = (0..23).map { it.toString().padStart(2, '0') },
          onSelected = { onTimeChanged(it.toInt(), state.minute) },
          testTag = "routine_hour_dropdown",
        )
        TimeDropdown(
          label = state.minute.toString().padStart(2, '0'),
          options = (0..55 step 5).map { it.toString().padStart(2, '0') },
          onSelected = { onTimeChanged(state.hour, it.toInt()) },
          testTag = "routine_minute_dropdown",
        )
      }
      Text(
        text = stringResource(Res.string.routineMonitoringNote),
        style = MaterialTheme.typography.bodySmall,
        color = LocalBiziColors.current.muted,
      )
    }
  }

  item("stations-header") {
    Text(
      text = stringResource(Res.string.routineStationsLabel),
      style = MaterialTheme.typography.labelLarge,
    )
  }

  state.steps.forEach { step ->
    item("step-${step.id}") {
      RoutineStepCard(
        step = step,
        onRemove = { onRemoveStep(step.id) },
        onDurationSelected = { onStepDurationSelected(step.id, it) },
        onKindSelected = { onStepKindSelected(step.id, it) },
      )
    }
  }

  item("add-station") {
    OutlinedButton(
      onClick = onAddStation,
      modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.RoutineAddStation),
    ) {
      Icon(imageVector = Icons.Rounded.Add, contentDescription = null)
      Text(
        text = stringResource(Res.string.routineAddStation),
        modifier = Modifier.padding(start = BiziSpacing.inlineGap),
      )
    }
  }
}

@Composable
private fun RoutineStepCard(
  step: RoutineStep,
  onRemove: () -> Unit,
  onDurationSelected: (Int) -> Unit,
  onKindSelected: (SurfaceMonitoringKind) -> Unit,
) {
  BiziCard(modifier = Modifier.fillMaxWidth()) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = step.stationName,
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = onRemove,
          modifier = Modifier.testTag(BiziTestTags.routineRemoveStep(step.id)),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(Res.string.routineRemoveStation),
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap)) {
        LabeledDropdown(
          label = stringResource(Res.string.routineDurationLabel),
          value = stringResource(Res.string.routineDurationMinutes, step.durationSeconds / 60),
          options = MONITORING_DURATION_OPTIONS_SECONDS.map { "${it / 60}" },
          onSelected = { index -> onDurationSelected(MONITORING_DURATION_OPTIONS_SECONDS[index]) },
          testTag = BiziTestTags.routineStepDuration(step.id),
        )
        LabeledDropdown(
          label = stringResource(Res.string.routineKindLabel),
          value =
            when (step.kind) {
              SurfaceMonitoringKind.Bikes -> stringResource(Res.string.routineKindBikes)
              SurfaceMonitoringKind.Docks -> stringResource(Res.string.routineKindDocks)
            },
          options =
            listOf(
              stringResource(Res.string.routineKindBikes),
              stringResource(Res.string.routineKindDocks),
            ),
          onSelected = { index ->
            onKindSelected(
              if (index == 1) SurfaceMonitoringKind.Docks else SurfaceMonitoringKind.Bikes,
            )
          },
          testTag = BiziTestTags.routineStepKind(step.id),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LabeledDropdown(
  label: String,
  value: String,
  options: List<String>,
  onSelected: (Int) -> Unit,
  testTag: String,
) {
  var expanded by remember { mutableStateOf(false) }
  Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap)) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = LocalBiziColors.current.muted,
    )
    ExposedDropdownMenuBox(
      expanded = expanded,
      onExpandedChange = { expanded = it },
    ) {
      OutlinedButton(
        onClick = { expanded = true },
        modifier =
          Modifier
            .testTag(testTag)
            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
      ) {
        Text(value)
        Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = null)
      }
      ExposedDropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        matchAnchorWidth = false,
      ) {
        options.forEachIndexed { index, option ->
          DropdownMenuItem(
            text = { Text(option) },
            onClick = {
              expanded = false
              onSelected(index)
            },
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimeDropdown(
  label: String,
  options: List<String>,
  onSelected: (String) -> Unit,
  testTag: String,
) {
  var expanded by remember { mutableStateOf(false) }
  ExposedDropdownMenuBox(
    expanded = expanded,
    onExpandedChange = { expanded = it },
  ) {
    OutlinedButton(
      onClick = { expanded = true },
      modifier =
        Modifier
          .testTag(testTag)
          .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
    ) {
      Text(label, style = MaterialTheme.typography.titleMedium)
      Icon(imageVector = Icons.Rounded.ArrowDropDown, contentDescription = null)
    }
    ExposedDropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.padding(vertical = BiziSpacing.tightGap),
      matchAnchorWidth = false,
    ) {
      options.forEach { option ->
        DropdownMenuItem(
          text = { Text(option) },
          onClick = {
            expanded = false
            onSelected(option)
          },
        )
      }
    }
  }
}

@Composable
internal fun routineDayLabel(day: RoutineDay): String =
  when (day) {
    RoutineDay.MONDAY -> stringResource(Res.string.routineDayMon)
    RoutineDay.TUESDAY -> stringResource(Res.string.routineDayTue)
    RoutineDay.WEDNESDAY -> stringResource(Res.string.routineDayWed)
    RoutineDay.THURSDAY -> stringResource(Res.string.routineDayThu)
    RoutineDay.FRIDAY -> stringResource(Res.string.routineDayFri)
    RoutineDay.SATURDAY -> stringResource(Res.string.routineDaySat)
    RoutineDay.SUNDAY -> stringResource(Res.string.routineDaySun)
  }

@Composable
internal fun routineDayFullLabel(day: RoutineDay): String =
  when (day) {
    RoutineDay.MONDAY -> stringResource(Res.string.routineDayMonFull)
    RoutineDay.TUESDAY -> stringResource(Res.string.routineDayTueFull)
    RoutineDay.WEDNESDAY -> stringResource(Res.string.routineDayWedFull)
    RoutineDay.THURSDAY -> stringResource(Res.string.routineDayThuFull)
    RoutineDay.FRIDAY -> stringResource(Res.string.routineDayFriFull)
    RoutineDay.SATURDAY -> stringResource(Res.string.routineDaySatFull)
    RoutineDay.SUNDAY -> stringResource(Res.string.routineDaySunFull)
  }
