package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyLocationPermissionAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyLocationPermissionCompactBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyLocationPermissionSettingsAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyLocationPermissionTitle
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NearbyLocationBanner(
  denied: Boolean,
  onAllowLocation: () -> Unit,
  onOpenLocationSettings: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  BiziCard(
    modifier =
      modifier
        .fillMaxWidth()
        .testTag(BiziTestTags.NearbyLocationBanner),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = BiziSpacing.cardPadding, vertical = BiziSpacing.contentGap),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.extraExtraSmall)) {
        Text(
          text = stringResource(Res.string.nearbyLocationPermissionTitle),
          style = MaterialTheme.typography.titleSmall,
          color = colors.ink,
        )
        Text(
          text = stringResource(Res.string.nearbyLocationPermissionCompactBody),
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = onAllowLocation,
          modifier =
            (if (denied) Modifier.weight(1f) else Modifier)
              .testTag(BiziTestTags.NearbyLocationBannerAllow),
          contentPadding = PaddingValues(horizontal = BiziSpacing.medium, vertical = BiziSpacing.small),
          colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.red),
        ) {
          Text(stringResource(Res.string.nearbyLocationPermissionAction))
        }
        if (denied) {
          TextButton(
            onClick = onOpenLocationSettings,
            modifier =
              Modifier
                .weight(1f)
                .testTag(BiziTestTags.NearbyLocationBannerSettings),
            contentPadding = PaddingValues(horizontal = BiziSpacing.medium, vertical = BiziSpacing.small),
          ) {
            Text(stringResource(Res.string.nearbyLocationPermissionSettingsAction))
          }
        }
      }
    }
  }
}
