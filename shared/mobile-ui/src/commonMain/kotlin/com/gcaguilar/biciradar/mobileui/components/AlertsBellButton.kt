package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTitle
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.components.station.stationAlertCountLabel
import org.jetbrains.compose.resources.stringResource

/**
 * Bell that opens the alerts list, with a badge for the alerts that are active and deliverable.
 * It is always shown: with no active alerts it has no badge and leads to the empty state.
 */
@Composable
internal fun AlertsBellButton(
  activeCount: Int,
  onClick: () -> Unit,
  testTag: String,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  val title = stringResource(Res.string.savedPlaceAlertsTitle)
  val description = if (activeCount > 0) "$title, ${stationAlertCountLabel(activeCount)}" else title
  BadgedBox(
    modifier = modifier,
    badge = {
      if (activeCount > 0) {
        Badge(containerColor = colors.red, contentColor = colors.onAccent) {
          Text(activeCount.toString())
        }
      }
    },
  ) {
    FilledTonalIconButton(
      onClick = onClick,
      modifier = Modifier.testTag(testTag),
      colors =
        IconButtonDefaults.filledTonalIconButtonColors(
          containerColor = colors.surface,
          contentColor = colors.red,
        ),
    ) {
      Icon(imageVector = Icons.Rounded.Notifications, contentDescription = description)
    }
  }
}
