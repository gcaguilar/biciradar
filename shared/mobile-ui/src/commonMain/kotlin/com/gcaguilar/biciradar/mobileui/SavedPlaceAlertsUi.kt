package com.gcaguilar.biciradar.mobileui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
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
import com.gcaguilar.biciradar.mobileui.components.BiziSwitch
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun savedPlaceAlertTargetLabel(target: SavedPlaceAlertTarget): String =
  when (target) {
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
 * Shown instead of the alert editor when alerts cannot be delivered: alerts are pushed by the
 * backend with the app closed, so they need an account (or a backend, in local-only builds).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedPlaceAlertAccessSheet(
  target: SavedPlaceAlertTarget,
  access: SavedPlaceAlertsAccess,
  hasExistingRule: Boolean,
  onDismiss: () -> Unit,
  onSignIn: () -> Unit,
  onRemove: () -> Unit,
  loginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
  onSignInDismissed: () -> Unit = {},
) {
  DisposableEffect(Unit) { onDispose(onSignInDismissed) }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val signInRequired = access == SavedPlaceAlertsAccess.SignInRequired
  BiziBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 8.dp)
        .navigationBarsPadding()
        .testTag(BiziTestTags.AlertAccessPrompt),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        savedPlaceAlertTargetLabel(target),
        style = MaterialTheme.typography.labelLarge,
        color = LocalBiziColors.current.muted,
      )
      Text(
        stringResource(
          if (signInRequired) Res.string.savedPlaceAlertsAccountTitle else Res.string.savedPlaceAlertsLocalTitle,
        ),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        stringResource(
          if (signInRequired) Res.string.savedPlaceAlertsAccountBody else Res.string.savedPlaceAlertsLocalBody,
        ),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            CircularProgressIndicator(
              modifier = Modifier.size(18.dp).padding(end = 8.dp),
              strokeWidth = 2.dp,
            )
          }
          Text(stringResource(Res.string.tripAccountAction))
        }
      }
      TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(Res.string.savedPlaceAlertsNotNow), modifier = Modifier.fillMaxWidth())
      }
      if (hasExistingRule) {
        TextButton(
          onClick = {
            onRemove()
            onDismiss()
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            stringResource(Res.string.savedPlaceAlertsRemove),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
      Spacer(Modifier.padding(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedPlaceAlertEditorSheet(
  target: SavedPlaceAlertTarget,
  existingRule: SavedPlaceAlertRule?,
  access: SavedPlaceAlertsAccess,
  onSignIn: () -> Unit,
  onDismiss: () -> Unit,
  onSave: (SavedPlaceAlertCondition) -> Unit,
  onRemove: () -> Unit,
  loginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
  onSignInDismissed: () -> Unit = {},
) {
  if (access != SavedPlaceAlertsAccess.Available) {
    SavedPlaceAlertAccessSheet(
      target = target,
      access = access,
      hasExistingRule = existingRule != null,
      onDismiss = onDismiss,
      onSignIn = onSignIn,
      onRemove = onRemove,
      loginState = loginState,
      onSignInDismissed = onSignInDismissed,
    )
    return
  }
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val colors = LocalBiziColors.current
  var thresholdState by remember(existingRule) {
    mutableStateOf(initialSavedPlaceAlertThresholdState(existingRule))
  }
  val saveAndDismiss: (SavedPlaceAlertCondition) -> Unit = { condition ->
    onSave(condition)
    onDismiss()
  }
  BiziBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
  ) {
    Column(
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 8.dp)
        .navigationBarsPadding(),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        savedPlaceAlertTargetLabel(target),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        stringResource(Res.string.savedPlaceAlertsConditionTitle),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.padding(8.dp))
      val presets: List<Pair<String, SavedPlaceAlertCondition>> =
        listOf(
          stringResource(Res.string.alertPresetBikesZero) to SavedPlaceAlertCondition.BikesEqualsZero,
          stringResource(Res.string.alertPresetDocksZero) to SavedPlaceAlertCondition.DocksEqualsZero,
        )
      presets.forEach { (label, cond) ->
        TextButton(
          onClick = { saveAndDismiss(cond) },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(label, modifier = Modifier.fillMaxWidth())
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        FilterChip(
          selected = thresholdState.kind == SavedPlaceAlertThresholdKind.Bikes,
          onClick = {
            thresholdState = thresholdState.copy(kind = SavedPlaceAlertThresholdKind.Bikes)
          },
          label = { Text(stringResource(Res.string.bikes)) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = colors.red,
              selectedLabelColor = colors.onAccent,
            ),
        )
        FilterChip(
          selected = thresholdState.kind == SavedPlaceAlertThresholdKind.Docks,
          onClick = {
            thresholdState = thresholdState.copy(kind = SavedPlaceAlertThresholdKind.Docks)
          },
          label = { Text(stringResource(Res.string.slots)) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = colors.red,
              selectedLabelColor = colors.onAccent,
            ),
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        IconButton(
          onClick = { thresholdState = thresholdState.decrease() },
          enabled = thresholdState.count > SAVED_PLACE_ALERT_THRESHOLD_MIN,
          modifier = Modifier.testTag(BiziTestTags.AlertThresholdDecrease),
        ) {
          Icon(
            imageVector = Icons.Filled.Remove,
            contentDescription = stringResource(Res.string.alertThresholdDecrease),
          )
        }
        Text(
          text = savedPlaceAlertThresholdLabel(thresholdState),
          style = MaterialTheme.typography.titleMedium,
          textAlign = TextAlign.Center,
          modifier =
            Modifier
              .weight(1f)
              .testTag(BiziTestTags.AlertThresholdValue),
        )
        IconButton(
          onClick = { thresholdState = thresholdState.increase() },
          enabled = thresholdState.count < SAVED_PLACE_ALERT_THRESHOLD_MAX,
          modifier = Modifier.testTag(BiziTestTags.AlertThresholdIncrease),
        ) {
          Icon(
            imageVector = Icons.Filled.Add,
            contentDescription = stringResource(Res.string.alertThresholdIncrease),
          )
        }
      }
      Button(
        onClick = { saveAndDismiss(thresholdState.toCondition()) },
        modifier =
          Modifier
            .fillMaxWidth()
            .testTag(BiziTestTags.AlertEditorSave),
      ) {
        Text(stringResource(Res.string.savedPlaceAlertsSave))
      }
      if (existingRule != null) {
        TextButton(
          onClick = {
            onRemove()
            onDismiss()
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Text(
            stringResource(Res.string.savedPlaceAlertsRemove),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
      Spacer(Modifier.padding(16.dp))
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SavedPlaceAlertsListScreen(
  mobilePlatform: MobileUiPlatform,
  rules: List<SavedPlaceAlertRule>,
  access: SavedPlaceAlertsAccess,
  paddingValues: PaddingValues,
  onBack: () -> Unit,
  onSignIn: () -> Unit,
  onSetEnabled: (String, Boolean) -> Unit,
  onUpsert: (SavedPlaceAlertTarget, SavedPlaceAlertCondition) -> Unit,
  onRemoveRule: (String) -> Unit,
  loginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
  onSignInDismissed: () -> Unit = {},
) {
  PlatformBackHandler(enabled = true, onBack = onBack)
  var editor: Pair<SavedPlaceAlertTarget, SavedPlaceAlertRule?>? by remember { mutableStateOf(null) }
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
          if (mobilePlatform == MobileUiPlatform.IOS) {
            Text("")
          } else {
            Text(stringResource(Res.string.savedPlaceAlertsTitle))
          }
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
          }
        },
      )
    },
    containerColor = pageBackgroundColor(mobilePlatform),
  ) { inner ->
    Column(
      Modifier
        .fillMaxSize()
        .padding(inner),
    ) {
      if (mobilePlatform == MobileUiPlatform.IOS) {
        Text(
          stringResource(Res.string.savedPlaceAlertsTitle),
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.Bold,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
      if (rules.isEmpty()) {
        Text(
          stringResource(Res.string.savedPlaceAlertsEmpty),
          style = MaterialTheme.typography.bodyMedium,
          color = LocalBiziColors.current.muted,
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
        )
      } else {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(rules, key = { it.id }) { rule ->
            Card(
              onClick = { editor = rule.target to rule },
              colors = biziCardColors(),
              border = biziCardBorder(),
              elevation = biziCardElevation(),
            ) {
              Row(
                Modifier
                  .fillMaxWidth()
                  .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(Modifier.weight(1f)) {
                  Text(
                    savedPlaceAlertTargetLabel(rule.target),
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    savedPlaceAlertConditionLabel(rule.condition),
                    style = MaterialTheme.typography.bodySmall,
                    color = LocalBiziColors.current.muted,
                  )
                  if (isSavedPlaceAlertPaused(rule, access)) {
                    Text(
                      savedPlaceAlertPausedLabel(access).orEmpty(),
                      style = MaterialTheme.typography.labelMedium,
                      color = LocalBiziColors.current.red,
                      modifier = Modifier.testTag(BiziTestTags.AlertPausedLabel),
                    )
                  }
                }
                BiziSwitch(
                  checked = rule.isEnabled,
                  onCheckedChange = { onSetEnabled(rule.id, it) },
                  label = savedPlaceAlertTargetLabel(rule.target),
                )
              }
            }
          }
        }
      }
    }
  }
  editor?.let { (target, rule) ->
    SavedPlaceAlertEditorSheet(
      target = target,
      existingRule = rule,
      access = access,
      onSignIn = onSignIn,
      loginState = loginState,
      onSignInDismissed = onSignInDismissed,
      onDismiss = { editor = null },
      onSave = { cond ->
        onUpsert(target, cond)
        editor = null
      },
      onRemove = {
        val id = rule?.id ?: return@SavedPlaceAlertEditorSheet
        onRemoveRule(id)
        editor = null
      },
    )
  }
}
