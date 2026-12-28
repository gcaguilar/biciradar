package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.home
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.components.BiziSelectableChip
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SavedPlacePill(
  active: Boolean,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tint =
    if (label ==
      stringResource(Res.string.home)
    ) {
      LocalBiziColors.current.green
    } else {
      LocalBiziColors.current.blue
    }
  BiziSelectableChip(
    selected = active,
    onClick = onClick,
    modifier = modifier,
    tint = tint,
    selectedContainerColor = tint.copy(alpha = BiziAlpha.selectedTint),
    selectedBorderColor = tint.copy(alpha = BiziAlpha.selectedBorder),
    unselectedBorderColor = LocalBiziColors.current.panel,
    selectedContentColor = tint,
    unselectedContentColor = tint,
    toggleable = true,
  ) {
    Text(
      text = label,
      color = tint,
      style = MaterialTheme.typography.labelMedium,
    )
  }
}
