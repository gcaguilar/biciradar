package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripModeCyclist
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripModePedestrian
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Selector global de modo "a pie / en bici" con botones Expressive que cambian de forma
 * al seleccionarse. El modo se persiste y gobierna la lista y los filtros del mapa.
 */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun TripModeSelector(
  selectedMode: TripMode,
  onModeSelected: (TripMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    TripMode.entries.forEachIndexed { index, mode ->
      val selected = mode == selectedMode
      ToggleButton(
        checked = selected,
        onCheckedChange = { checked -> if (checked) onModeSelected(mode) },
        modifier = Modifier.weight(1f),
        shapes =
          when (index) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            TripMode.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
          },
      ) {
        Icon(imageVector = mode.icon(), contentDescription = null)
        Spacer(Modifier.width(BiziSpacing.inlineGap))
        Text(stringResource(mode.labelResource()))
      }
    }
  }
}

private fun TripMode.icon(): ImageVector =
  when (this) {
    TripMode.Pedestrian -> Icons.AutoMirrored.Rounded.DirectionsWalk
    TripMode.Cyclist -> Icons.AutoMirrored.Rounded.DirectionsBike
  }

private fun TripMode.labelResource(): StringResource =
  when (this) {
    TripMode.Pedestrian -> Res.string.tripModePedestrian
    TripMode.Cyclist -> Res.string.tripModeCyclist
  }
