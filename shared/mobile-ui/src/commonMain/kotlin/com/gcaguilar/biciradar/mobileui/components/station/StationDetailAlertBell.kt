package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsBellFor
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StationDetailAlertBell(
  label: String,
  active: Boolean,
  /** Non-null when the alert exists but cannot be delivered (no account); shown under the label. */
  pausedLabel: String? = null,
  onClick: () -> Unit,
  testTag: String = BiziTestTags.StationAlertBell,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
  ) {
    IconButton(
      onClick = onClick,
      modifier = Modifier.testTag(testTag),
    ) {
      Icon(
        imageVector = if (active && pausedLabel == null) Icons.Rounded.Notifications else Icons.Outlined.Notifications,
        contentDescription = stringResource(Res.string.savedPlaceAlertsBellFor, label),
        tint = if (active && pausedLabel == null) LocalBiziColors.current.blue else LocalBiziColors.current.muted,
      )
    }
    Text(
      label,
      style = MaterialTheme.typography.labelSmall,
      color = LocalBiziColors.current.muted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (active && pausedLabel != null) {
      Text(
        text = pausedLabel,
        style = MaterialTheme.typography.labelSmall,
        color = LocalBiziColors.current.red,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.testTag(BiziTestTags.AlertPausedLabel),
      )
    }
  }
}
