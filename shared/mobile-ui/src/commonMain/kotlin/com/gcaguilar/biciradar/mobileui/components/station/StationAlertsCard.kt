package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsAdd
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsCountMany
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsCountOne
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsNone
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationAlertsTitle
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.components.BiziSwitch
import com.gcaguilar.biciradar.mobileui.components.cards.BiziSectionCard
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertConditionLabel
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsAccess
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import org.jetbrains.compose.resources.stringResource

/** "1 alerta" / "N alertas" for the number of alerts on a station. */
@Composable
internal fun stationAlertCountLabel(count: Int): String =
  if (count == 1) {
    stringResource(Res.string.stationAlertsCountOne)
  } else {
    stringResource(Res.string.stationAlertsCountMany, count)
  }

/**
 * Every alert on one station, whatever it was created from. Several may coexist; each row
 * opens the editor and carries its own on/off switch.
 */
@Composable
internal fun StationAlertsCard(
  rules: List<SavedPlaceAlertRule>,
  access: SavedPlaceAlertsAccess,
  pausedLabel: String?,
  onAdd: () -> Unit,
  onEdit: (SavedPlaceAlertRule) -> Unit,
  onSetEnabled: (String, Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  BiziSectionCard(
    title = stringResource(Res.string.stationAlertsTitle),
    description = stringResource(Res.string.stationAlertsHint),
    modifier = modifier.testTag(BiziTestTags.StationAlertsCard),
  ) {
    if (rules.isEmpty()) {
      Text(
        stringResource(Res.string.stationAlertsNone),
        style = MaterialTheme.typography.bodyMedium,
        color = LocalBiziColors.current.muted,
      )
    }
    Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall)) {
      rules.forEach { rule ->
        val label = savedPlaceAlertConditionLabel(rule.condition)
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .clickable { onEdit(rule) }
              .padding(vertical = BiziSpacing.rowGap)
              .testTag(BiziTestTags.stationAlertRow(rule.id)),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall)
            if (pausedLabel != null && isSavedPlaceAlertPaused(rule, access)) {
              Text(
                pausedLabel,
                style = MaterialTheme.typography.labelMedium,
                color = LocalBiziColors.current.red,
                modifier = Modifier.testTag(BiziTestTags.AlertPausedLabel),
              )
            }
          }
          BiziSwitch(
            checked = rule.isEnabled,
            onCheckedChange = { onSetEnabled(rule.id, it) },
            label = label,
          )
        }
      }
    }
    TextButton(onClick = onAdd, modifier = Modifier.testTag(BiziTestTags.StationAlertAdd)) {
      Icon(Icons.Rounded.Add, contentDescription = null)
      Text(stringResource(Res.string.stationAlertsAdd), modifier = Modifier.padding(start = BiziSpacing.inlineGap))
    }
  }
}
