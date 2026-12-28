package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.gcaguilar.biciradar.core.Routine
import com.gcaguilar.biciradar.core.RoutineDay
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.formatRoutineTime
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertsSectionOthers
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertsSectionStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.cancel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.delete
import com.gcaguilar.biciradar.mobile_ui.generated.resources.edit
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineAccountLocalOnly
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineAccountLogin
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineAccountLogout
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineAccountSynced
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineCreateTitle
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
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDeleteConfirmMessage
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDeleteConfirmTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineEmptyDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineEmptyTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineMonitoringNote
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineStepsCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routinesLocalUnavailable
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routinesTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsNone
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.PlatformBackHandler
import com.gcaguilar.biciradar.mobileui.components.BiziSwitch
import com.gcaguilar.biciradar.mobileui.components.EmptyStatePlaceholder
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertConditionLabel
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertPausedLabel
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertTargetLabel
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import com.gcaguilar.biciradar.mobileui.viewmodel.RoutineListUiState
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutineListScreen(
  state: RoutineListUiState,
  alertRules: List<SavedPlaceAlertRule>,
  alertsAccess: SavedPlaceAlertsAccess,
  /** When set, this station's alerts are listed first, under their own heading. */
  stationId: String?,
  mobilePlatform: MobileUiPlatform,
  paddingValues: PaddingValues,
  onBack: () -> Unit,
  onCreate: () -> Unit,
  onEditRoutine: (String) -> Unit,
  onEditAlert: (SavedPlaceAlertRule) -> Unit,
  onToggleEnabled: (String, Boolean) -> Unit,
  onToggleAlertEnabled: (String, Boolean) -> Unit,
  onDeleteRoutine: (String) -> Unit,
  onDeleteAlert: (String) -> Unit,
) {
  PlatformBackHandler(enabled = true, onBack = onBack)
  // Coming from a station's bell, that station's alerts go first; the rest stay one scroll away.
  val (stationAlerts, otherAlerts) =
    remember(alertRules, stationId) { alertRules.partition { stationId != null && it.target.stationId == stationId } }
  val (stationRoutines, otherRoutines) =
    remember(state.routines, stationId) {
      state.routines.partition { routine -> stationId != null && routine.steps.any { it.stationId == stationId } }
    }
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
            text = stringResource(Res.string.routinesTitle),
            style = MaterialTheme.typography.titleLarge,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(Res.string.cancel),
            )
          }
        },
      )
    },
    floatingActionButton = {
      if (alertRules.isNotEmpty() || state.routines.isNotEmpty()) {
        ExtendedFloatingActionButton(
          onClick = onCreate,
          shape = MaterialTheme.shapes.largeIncreased,
          icon = { Icon(imageVector = Icons.Rounded.Add, contentDescription = null) },
          text = { Text(stringResource(Res.string.routineCreateTitle)) },
        )
      }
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
        if (!state.isBackendConfigured) {
          item {
            BiziCard(modifier = Modifier.fillMaxWidth()) {
              Text(
                text = stringResource(Res.string.routinesLocalUnavailable),
                style = MaterialTheme.typography.bodyMedium,
                color = LocalBiziColors.current.muted,
                modifier = Modifier.padding(BiziSpacing.cardPadding),
              )
            }
          }
        }
        if (alertRules.isEmpty() && state.routines.isEmpty()) {
          item {
            EmptyStatePlaceholder(
              title = stringResource(Res.string.routineEmptyTitle),
              description = stringResource(Res.string.routineEmptyDescription),
            )
          }
          item {
            Button(
              onClick = onCreate,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(stringResource(Res.string.routineCreateTitle))
            }
          }
        } else {
          if (stationId != null) {
            item("header-station") { SectionHeader(stringResource(Res.string.alertsSectionStation)) }
            if (stationAlerts.isEmpty() && stationRoutines.isEmpty()) {
              item("station-none") {
                Text(
                  text = stringResource(Res.string.stationAlertsNone),
                  style = MaterialTheme.typography.bodyMedium,
                  color = LocalBiziColors.current.muted,
                )
              }
            }
            alertItems(stationAlerts, alertsAccess, onEditAlert, onToggleAlertEnabled, onDeleteAlert)
            routineItems(stationRoutines, onEditRoutine, onToggleEnabled, onDeleteRoutine)
            if (otherAlerts.isNotEmpty() || otherRoutines.isNotEmpty()) {
              item("header-others") { SectionHeader(stringResource(Res.string.alertsSectionOthers)) }
            }
          }
          alertItems(otherAlerts, alertsAccess, onEditAlert, onToggleAlertEnabled, onDeleteAlert)
          routineItems(otherRoutines, onEditRoutine, onToggleEnabled, onDeleteRoutine)
        }
      }
    }
  }
}

@Composable
private fun SectionHeader(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = LocalBiziColors.current.muted,
  )
}

private fun LazyListScope.alertItems(
  rules: List<SavedPlaceAlertRule>,
  access: SavedPlaceAlertsAccess,
  onEdit: (SavedPlaceAlertRule) -> Unit,
  onToggleEnabled: (String, Boolean) -> Unit,
  onDelete: (String) -> Unit,
) {
  items(rules, key = { "alert-${it.id}" }) { rule ->
    SwipeToDelete(modifier = Modifier.animateItem(), name = savedPlaceAlertTargetLabel(rule.target), onDelete = {
      onDelete(rule.id)
    }) {
      AlertRuleCard(
        rule = rule,
        access = access,
        onEdit = { onEdit(rule) },
        onToggleEnabled = { enabled -> onToggleEnabled(rule.id, enabled) },
      )
    }
  }
}

private fun LazyListScope.routineItems(
  routines: List<Routine>,
  onEdit: (String) -> Unit,
  onToggleEnabled: (String, Boolean) -> Unit,
  onDelete: (String) -> Unit,
) {
  items(routines, key = { "routine-${it.id}" }) { routine ->
    SwipeToDelete(modifier = Modifier.animateItem(), name = routine.displayName, onDelete = { onDelete(routine.id) }) {
      RoutineListCard(
        routine = routine,
        onEdit = { onEdit(routine.id) },
        onToggleEnabled = { enabled -> onToggleEnabled(routine.id, enabled) },
      )
    }
  }
}

/** Swipe a card to the left to delete it; a confirmation avoids losing one by accident. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeToDelete(
  modifier: Modifier = Modifier,
  name: String,
  onDelete: () -> Unit,
  content: @Composable () -> Unit,
) {
  var askDelete by remember { mutableStateOf(false) }
  val dismissState =
    rememberSwipeToDismissBoxState(
      confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) askDelete = true
        // Never settle on "dismissed": the card springs back until the user confirms.
        false
      },
    )
  SwipeToDismissBox(
    modifier = modifier,
    state = dismissState,
    enableDismissFromStartToEnd = false,
    backgroundContent = {
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(horizontal = BiziSpacing.extraLarge),
        contentAlignment = Alignment.CenterEnd,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
        ) {
          Icon(
            imageVector = Icons.Rounded.Delete,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onErrorContainer,
          )
          Text(
            text = stringResource(Res.string.delete),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onErrorContainer,
          )
        }
      }
    },
  ) {
    content()
  }
  if (askDelete) {
    AlertDialog(
      onDismissRequest = { askDelete = false },
      title = { Text(stringResource(Res.string.routineDeleteConfirmTitle)) },
      text = { Text(stringResource(Res.string.routineDeleteConfirmMessage, name)) },
      confirmButton = {
        TextButton(
          onClick = {
            askDelete = false
            onDelete()
          },
          colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) {
          Text(stringResource(Res.string.delete))
        }
      },
      dismissButton = {
        TextButton(onClick = { askDelete = false }) {
          Text(stringResource(Res.string.cancel))
        }
      },
    )
  }
}

/** A station alert ("always on"): tap to edit it, the switch pauses or resumes it. */
@Composable
private fun AlertRuleCard(
  rule: SavedPlaceAlertRule,
  access: SavedPlaceAlertsAccess,
  onEdit: () -> Unit,
  onToggleEnabled: (Boolean) -> Unit,
) {
  val colors = LocalBiziColors.current
  val title = savedPlaceAlertTargetLabel(rule.target)
  BiziCard(
    onClick = onEdit,
    modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.stationAlertRow(rule.id)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(BiziSpacing.cardPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
        )
        Text(
          text = savedPlaceAlertConditionLabel(rule.condition),
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
        )
        if (isSavedPlaceAlertPaused(rule, access)) {
          Text(
            text = savedPlaceAlertPausedLabel(access).orEmpty(),
            style = MaterialTheme.typography.labelMedium,
            color = colors.red,
            modifier = Modifier.testTag(BiziTestTags.AlertPausedLabel),
          )
        }
      }
      BiziSwitch(
        checked = rule.isEnabled,
        onCheckedChange = onToggleEnabled,
        label = title,
      )
    }
  }
}

@Composable
private fun RoutineListCard(
  routine: Routine,
  onEdit: () -> Unit,
  onToggleEnabled: (Boolean) -> Unit,
) {
  val colors = LocalBiziColors.current
  BiziCard(
    onClick = onEdit,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
        ) {
          Text(
            text = routine.displayName,
            style = MaterialTheme.typography.titleMedium,
          )
          val scheduleDescription = routineScheduleLabel(routine, fullDayNames = true)
          Text(
            text = routineScheduleLabel(routine),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            modifier = Modifier.semantics { contentDescription = scheduleDescription },
          )
          Text(
            text =
              stringResource(
                Res.string.routineStepsCount,
                routine.steps.size,
              ),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
          )
        }
        BiziSwitch(
          checked = routine.isEnabled,
          onCheckedChange = onToggleEnabled,
          label = routine.displayName,
        )
      }
      Text(
        text = stringResource(Res.string.routineMonitoringNote),
        style = MaterialTheme.typography.bodySmall,
        color = colors.muted,
      )
    }
  }
}

@Composable
private fun routineScheduleLabel(
  routine: Routine,
  fullDayNames: Boolean = false,
): String {
  val dayLabels =
    mapOf(
      RoutineDay.MONDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDayMonFull)
        } else {
          stringResource(Res.string.routineDayMon)
        },
      RoutineDay.TUESDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDayTueFull)
        } else {
          stringResource(Res.string.routineDayTue)
        },
      RoutineDay.WEDNESDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDayWedFull)
        } else {
          stringResource(Res.string.routineDayWed)
        },
      RoutineDay.THURSDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDayThuFull)
        } else {
          stringResource(Res.string.routineDayThu)
        },
      RoutineDay.FRIDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDayFriFull)
        } else {
          stringResource(Res.string.routineDayFri)
        },
      RoutineDay.SATURDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDaySatFull)
        } else {
          stringResource(Res.string.routineDaySat)
        },
      RoutineDay.SUNDAY to
        if (fullDayNames) {
          stringResource(Res.string.routineDaySunFull)
        } else {
          stringResource(Res.string.routineDaySun)
        },
    )
  val days =
    routine.daysOfWeek.sortedBy { it.isoValue }.joinToString(if (fullDayNames) ", " else " ") {
      dayLabels[it]
        ?: ""
    }
  return "$days · ${formatRoutineTime(routine.hour, routine.minute)}"
}
