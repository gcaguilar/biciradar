package com.gcaguilar.biciradar.mobileui.components.buttons

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.refreshStations
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

/**
 * Botón de refresco con cuenta regresiva.
 * Muestra el tiempo restante para la próxima actualización.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RefreshButtonWithCountdown(
  countdown: Int,
  loading: Boolean,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    FilledTonalIconButton(
      onClick = onRefresh,
      enabled = !loading,
      colors =
        IconButtonDefaults.filledTonalIconButtonColors(
          containerColor = LocalBiziColors.current.surface,
          contentColor = LocalBiziColors.current.red,
          disabledContainerColor = LocalBiziColors.current.surface,
        ),
    ) {
      if (loading) {
        // Same 24dp slot as the icon, so the countdown below doesn't jump.
        LoadingIndicator(modifier = Modifier.size(BiziIconSize.large))
      } else {
        Icon(Icons.Rounded.Sync, contentDescription = stringResource(Res.string.refreshStations))
      }
    }
    if (countdown > 0 && !loading) {
      val minutes = countdown / 60
      val seconds = countdown % 60
      Text(
        text = if (minutes > 0) "${minutes}m ${seconds}s" else "${seconds}s",
        style = MaterialTheme.typography.labelSmall,
        color = LocalBiziColors.current.muted,
      )
    }
  }
}
