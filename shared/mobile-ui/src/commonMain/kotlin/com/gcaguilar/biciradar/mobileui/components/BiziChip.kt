package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors

/**
 * Pill used for filters, toggles and inline actions.
 *
 * Delegates the control to Material 3 Expressive:
 * - [toggleable] chips are [FilterChip]s with the Expressive `FilterChipDefaults.shapes()`
 *   morph, native selected semantics and Material's 48dp touch target.
 * - one-shot actions are [AssistChip]s in the same pill shape.
 *
 * Colors and the 1dp border keep the BiciRadar palette; geometry, ripple and state
 * transitions belong to Material.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BiziSelectableChip(
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color,
  selectedContainerColor: Color = tint.copy(alpha = BiziAlpha.selectedTint),
  unselectedContainerColor: Color = LocalBiziColors.current.surface,
  selectedBorderColor: Color = tint.copy(alpha = BiziAlpha.selectedBorder),
  unselectedBorderColor: Color = LocalBiziColors.current.panel,
  selectedContentColor: Color = tint,
  unselectedContentColor: Color = LocalBiziColors.current.ink,
  /** True for on/off controls so Material renders a selectable chip and announces it. */
  toggleable: Boolean = false,
  content: @Composable RowScope.(Color) -> Unit,
) {
  if (toggleable) {
    val contentColor = if (selected) selectedContentColor else unselectedContentColor
    FilterChip(
      selected = selected,
      onClick = onClick,
      label = { ChipContent(contentColor, content) },
      modifier = modifier,
      shapes = FilterChipDefaults.shapes(),
      colors =
        FilterChipDefaults.filterChipColors(
          containerColor = unselectedContainerColor,
          labelColor = unselectedContentColor,
          iconColor = unselectedContentColor,
          disabledContainerColor = unselectedContainerColor,
          disabledLabelColor = unselectedContentColor,
          disabledLeadingIconColor = unselectedContentColor,
          disabledTrailingIconColor = unselectedContentColor,
          selectedContainerColor = selectedContainerColor,
          disabledSelectedContainerColor = selectedContainerColor,
          selectedLabelColor = selectedContentColor,
          selectedLeadingIconColor = selectedContentColor,
          selectedTrailingIconColor = selectedContentColor,
        ),
      border = BorderStroke(1.dp, if (selected) selectedBorderColor else unselectedBorderColor),
    )
  } else {
    AssistChip(
      onClick = onClick,
      label = { ChipContent(unselectedContentColor, content) },
      modifier = modifier,
      shape = CircleShape,
      colors =
        AssistChipDefaults.assistChipColors(
          containerColor = unselectedContainerColor,
          labelColor = unselectedContentColor,
          leadingIconContentColor = unselectedContentColor,
          trailingIconContentColor = unselectedContentColor,
        ),
      border = BorderStroke(1.dp, unselectedBorderColor),
    )
  }
}

@Composable
private fun ChipContent(
  contentColor: Color,
  content: @Composable RowScope.(Color) -> Unit,
) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.inlineGap),
  ) {
    content(contentColor)
  }
}
