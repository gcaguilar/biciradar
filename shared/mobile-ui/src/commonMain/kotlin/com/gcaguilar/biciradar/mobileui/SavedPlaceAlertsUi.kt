package com.gcaguilar.biciradar.mobileui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.MONITORING_DURATION_OPTIONS_SECONDS
import com.gcaguilar.biciradar.core.RoutineDay
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorModeAtLeast
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorModeZero
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorNewTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorScheduleSummary
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWatchLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWhenAlways
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWhenLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertEditorWhenSchedule
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertPresetBikesAtLeast1
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertPresetBikesAtLeastCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertPresetBikesZero
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertPresetDocksAtLeast1
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertPresetDocksAtLeastCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertPresetDocksZero
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertThresholdDecrease
import com.gcaguilar.biciradar.mobile_ui.generated.resources.alertThresholdIncrease
import com.gcaguilar.biciradar.mobile_ui.generated.resources.back
import com.gcaguilar.biciradar.mobile_ui.generated.resources.bikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertConditionBikesPlural
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertConditionBikesSingular
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertConditionNoBikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertConditionNoSlots
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertConditionSlotsPlural
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertConditionSlotsSingular
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDaysLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDurationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineDurationMinutes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineMonitoringNote
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineSave
import com.gcaguilar.biciradar.mobile_ui.generated.resources.routineTimeLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsAccountBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsAccountTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsConditionTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsEmpty
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsLocalBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsLocalTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsNotNow
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsPausedChip
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsPausedLocalChip
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsRemove
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsSave
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTargetFavorite
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTargetHome
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTargetWork
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.slots
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripAccountAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripAccountError
import com.gcaguilar.biciradar.mobileui.biziCardBorder
import com.gcaguilar.biciradar.mobileui.biziCardColors
import com.gcaguilar.biciradar.mobileui.biziCardElevation
import com.gcaguilar.biciradar.mobileui.components.BiziBottomSheet
import com.gcaguilar.biciradar.mobileui.components.BiziLoadingIndicator
import com.gcaguilar.biciradar.mobileui.components.BiziSwitch
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.screens.TimeDropdown
import com.gcaguilar.biciradar.mobileui.screens.routineDayFullLabel
import com.gcaguilar.biciradar.mobileui.screens.routineDayLabel
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun savedPlaceAlertTargetLabel(target: SavedPlaceAlertTarget): String =
  when (target) {
    is SavedPlaceAlertTarget.Station -> {
      target.stationName ?: target.stationId
    }

    is SavedPlaceAlertTarget.Home -> {
      stringResource(Res.string.savedPlaceAlertsTargetHome)
    }

    is SavedPlaceAlertTarget.Work -> {
      stringResource(Res.string.savedPlaceAlertsTargetWork)
    }

    is SavedPlaceAlertTarget.FavoriteStation -> {
      stringResource(Res.string.savedPlaceAlertsTargetFavorite, target.stationName ?: target.stationId)
    }

    is SavedPlaceAlertTarget.CategoryStation -> {
      target.categoryLabel ?: target.categoryId
    }
  }

internal const val SAVED_PLACE_ALERT_THRESHOLD_MIN = 1
internal const val SAVED_PLACE_ALERT_THRESHOLD_MAX = 20

internal enum class SavedPlaceAlertThresholdKind {
  Bikes,
  Docks,
}

internal data class SavedPlaceAlertThresholdState(
  val kind: SavedPlaceAlertThresholdKind,
  val count: Int,
) {
  init {
    require(count in SAVED_PLACE_ALERT_THRESHOLD_MIN..SAVED_PLACE_ALERT_THRESHOLD_MAX) {
      "Alert threshold must be between $SAVED_PLACE_ALERT_THRESHOLD_MIN and $SAVED_PLACE_ALERT_THRESHOLD_MAX, was $count"
    }
  }

  fun decrease(): SavedPlaceAlertThresholdState =
    copy(count = (count - 1).coerceAtLeast(SAVED_PLACE_ALERT_THRESHOLD_MIN))

  fun increase(): SavedPlaceAlertThresholdState =
    copy(count = (count + 1).coerceAtMost(SAVED_PLACE_ALERT_THRESHOLD_MAX))

  fun toCondition(): SavedPlaceAlertCondition =
    when (kind) {
      SavedPlaceAlertThresholdKind.Bikes -> SavedPlaceAlertCondition.BikesAtLeast(count)
      SavedPlaceAlertThresholdKind.Docks -> SavedPlaceAlertCondition.DocksAtLeast(count)
    }
}

internal fun initialSavedPlaceAlertThresholdState(existingRule: SavedPlaceAlertRule?): SavedPlaceAlertThresholdState =
  when (val condition = existingRule?.condition) {
    is SavedPlaceAlertCondition.BikesAtLeast -> {
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Bikes,
        count = condition.count.coerceIn(SAVED_PLACE_ALERT_THRESHOLD_MIN, SAVED_PLACE_ALERT_THRESHOLD_MAX),
      )
    }

    is SavedPlaceAlertCondition.DocksAtLeast -> {
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Docks,
        count = condition.count.coerceIn(SAVED_PLACE_ALERT_THRESHOLD_MIN, SAVED_PLACE_ALERT_THRESHOLD_MAX),
      )
    }

    else -> {
      SavedPlaceAlertThresholdState(
        kind = SavedPlaceAlertThresholdKind.Bikes,
        count = SAVED_PLACE_ALERT_THRESHOLD_MIN,
      )
    }
  }

internal sealed interface SavedPlaceAlertConditionLabelSpec {
  data object BikesSingular : SavedPlaceAlertConditionLabelSpec

  data class BikesPlural(
    val count: Int,
  ) : SavedPlaceAlertConditionLabelSpec

  data object DocksSingular : SavedPlaceAlertConditionLabelSpec

  data class DocksPlural(
    val count: Int,
  ) : SavedPlaceAlertConditionLabelSpec

  data object BikesZero : SavedPlaceAlertConditionLabelSpec

  data object DocksZero : SavedPlaceAlertConditionLabelSpec
}

internal fun savedPlaceAlertConditionLabelSpec(
  condition: SavedPlaceAlertCondition,
): SavedPlaceAlertConditionLabelSpec =
  when (condition) {
    is SavedPlaceAlertCondition.BikesAtLeast -> {
      if (condition.count == 1) {
        SavedPlaceAlertConditionLabelSpec.BikesSingular
      } else {
        SavedPlaceAlertConditionLabelSpec.BikesPlural(condition.count)
      }
    }

    is SavedPlaceAlertCondition.DocksAtLeast -> {
      if (condition.count == 1) {
        SavedPlaceAlertConditionLabelSpec.DocksSingular
      } else {
        SavedPlaceAlertConditionLabelSpec.DocksPlural(condition.count)
      }
    }

    SavedPlaceAlertCondition.BikesEqualsZero -> {
      SavedPlaceAlertConditionLabelSpec.BikesZero
    }

    SavedPlaceAlertCondition.DocksEqualsZero -> {
      SavedPlaceAlertConditionLabelSpec.DocksZero
    }
  }

@Composable
internal fun savedPlaceAlertConditionLabel(condition: SavedPlaceAlertCondition): String =
  when (val spec = savedPlaceAlertConditionLabelSpec(condition)) {
    SavedPlaceAlertConditionLabelSpec.BikesSingular -> {
      stringResource(Res.string.favoritesAlertConditionBikesSingular)
    }

    is SavedPlaceAlertConditionLabelSpec.BikesPlural -> {
      stringResource(Res.string.favoritesAlertConditionBikesPlural, spec.count)
    }

    SavedPlaceAlertConditionLabelSpec.DocksSingular -> {
      stringResource(Res.string.favoritesAlertConditionSlotsSingular)
    }

    is SavedPlaceAlertConditionLabelSpec.DocksPlural -> {
      stringResource(Res.string.favoritesAlertConditionSlotsPlural, spec.count)
    }

    SavedPlaceAlertConditionLabelSpec.BikesZero -> {
      stringResource(Res.string.favoritesAlertConditionNoBikes)
    }

    SavedPlaceAlertConditionLabelSpec.DocksZero -> {
      stringResource(Res.string.favoritesAlertConditionNoSlots)
    }
  }

@Composable
private fun savedPlaceAlertThresholdLabel(state: SavedPlaceAlertThresholdState): String =
  when (state.kind) {
    SavedPlaceAlertThresholdKind.Bikes -> {
      if (state.count == 1) {
        stringResource(Res.string.alertPresetBikesAtLeast1)
      } else {
        stringResource(Res.string.alertPresetBikesAtLeastCount, state.count)
      }
    }

    SavedPlaceAlertThresholdKind.Docks -> {
      if (state.count == 1) {
        stringResource(Res.string.alertPresetDocksAtLeast1)
      } else {
        stringResource(Res.string.alertPresetDocksAtLeastCount, state.count)
      }
    }
  }

/** Chip text for an alert that cannot be delivered right now; null while it is deliverable. */
@Composable
internal fun savedPlaceAlertPausedLabel(access: SavedPlaceAlertsAccess): String? =
  when (access) {
    SavedPlaceAlertsAccess.Available -> null
    SavedPlaceAlertsAccess.SignInRequired -> stringResource(Res.string.savedPlaceAlertsPausedChip)
    SavedPlaceAlertsAccess.BackendUnavailable -> stringResource(Res.string.savedPlaceAlertsPausedLocalChip)
  }

/**
 * Shown at the top of the aviso editor when alerts cannot be delivered: alerts are pushed by the
 * backend with the app closed, so they need an account (or a backend, in local-only builds).
 */
@Composable
internal fun SavedPlaceAlertAccessBanner(
  access: SavedPlaceAlertsAccess,
  onSignIn: () -> Unit,
  loginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
  onSignInDismissed: () -> Unit = {},
) {
  DisposableEffect(Unit) { onDispose(onSignInDismissed) }
  val signInRequired = access == SavedPlaceAlertsAccess.SignInRequired
  BiziCard(
    containerColor = MaterialTheme.colorScheme.secondaryContainer,
    modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.AlertAccessPrompt),
  ) {
    Column(
      Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      Text(
        stringResource(
          if (signInRequired) Res.string.savedPlaceAlertsAccountTitle else Res.string.savedPlaceAlertsLocalTitle,
        ),
        style = MaterialTheme.typography.titleMedium,
      )
      Text(
        stringResource(
          if (signInRequired) Res.string.savedPlaceAlertsAccountBody else Res.string.savedPlaceAlertsLocalBody,
        ),
        style = MaterialTheme.typography.bodyMedium,
      )
      if (signInRequired) {
        if (loginState.error) {
          Text(
            text = stringResource(Res.string.tripAccountError),
            style = MaterialTheme.typography.bodySmall,
            color = LocalBiziColors.current.red,
          )
        }
        Button(
          onClick = onSignIn,
          enabled = !loginState.inProgress,
          modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.AlertAccessSignIn),
        ) {
          if (loginState.inProgress) {
            BiziLoadingIndicator(
              modifier = Modifier.size(BiziIconSize.medium),
              color = LocalBiziColors.current.onAccent,
            )
            Spacer(Modifier.width(BiziSpacing.inlineGap))
          }
          Text(stringResource(Res.string.tripAccountAction))
        }
      }
    }
  }
}

@Composable
internal fun EditorSection(
  title: String,
  content: @Composable () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap)) {
    Text(
      title,
      style = MaterialTheme.typography.titleSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    content()
  }
}

/** Connected toggle-button group (Material 3 Expressive): one option selected at a time. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ChoiceGroup(
  options: List<String>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  testTags: List<String> = emptyList(),
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    options.forEachIndexed { index, label ->
      ToggleButton(
        checked = index == selectedIndex,
        onCheckedChange = { if (it) onSelect(index) },
        modifier =
          Modifier
            .weight(1f)
            .semantics { role = Role.RadioButton }
            .then(if (testTags.size == options.size) Modifier.testTag(testTags[index]) else Modifier),
        shapes =
          when (index) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
          },
        contentPadding =
          PaddingValues(
            horizontal = BiziSpacing.small,
            vertical = BiziSpacing.small,
          ),
      ) {
        Text(label, textAlign = TextAlign.Center)
      }
    }
  }
}

@Composable
internal fun ThresholdStepper(
  state: SavedPlaceAlertThresholdState,
  onChange: (SavedPlaceAlertThresholdState) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
  ) {
    FilledTonalIconButton(
      onClick = { onChange(state.decrease()) },
      enabled = state.count > SAVED_PLACE_ALERT_THRESHOLD_MIN,
      modifier = Modifier.testTag(BiziTestTags.AlertThresholdDecrease),
    ) {
      Icon(Icons.Rounded.Remove, contentDescription = stringResource(Res.string.alertThresholdDecrease))
    }
    Text(
      text = savedPlaceAlertThresholdLabel(state),
      style = MaterialTheme.typography.titleMedium,
      textAlign = TextAlign.Center,
      modifier =
        Modifier
          .weight(1f)
          .testTag(BiziTestTags.AlertThresholdValue),
    )
    FilledTonalIconButton(
      onClick = { onChange(state.increase()) },
      enabled = state.count < SAVED_PLACE_ALERT_THRESHOLD_MAX,
      modifier = Modifier.testTag(BiziTestTags.AlertThresholdIncrease),
    ) {
      Icon(Icons.Rounded.Add, contentDescription = stringResource(Res.string.alertThresholdIncrease))
    }
  }
}
