package com.gcaguilar.biciradar.mobileui.components.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapMyLocation
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

/**
 * Controles flotantes del mapa (zoom y localización).
 *
 * @param enabled Si el botón de recentrar está habilitado
 * @param onRecenterClick Callback al presionar recentrar
 */
@Composable
internal fun MapControls(
  enabled: Boolean,
  onRecenterClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(BiziSpacing.small),
  ) {
    MapRecenterButton(
      enabled = enabled,
      onClick = onRecenterClick,
    )
  }
}

@Composable
private fun MapRecenterButton(
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val c = LocalBiziColors.current
  FilledTonalIconButton(
    onClick = onClick,
    modifier = Modifier.testTag(BiziTestTags.MapRecenter),
    enabled = enabled,
    shape = CircleShape,
    colors =
      IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = c.surface,
        contentColor = c.green,
        disabledContainerColor = c.surface.copy(alpha = 0.88f),
        disabledContentColor = c.muted,
      ),
  ) {
    Icon(
      imageVector = Icons.Rounded.MyLocation,
      contentDescription = stringResource(Res.string.mapMyLocation),
    )
  }
}
