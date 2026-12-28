package com.gcaguilar.biciradar.mobileui.components.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.deleteFavorite
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import org.jetbrains.compose.resources.stringResource

/**
 * Background del swipe-to-dismiss para favoritos.
 *
 * Muestra un indicador visual rojo cuando el usuario hace swipe para eliminar.
 *
 * @param progressProvider Provee el progreso del swipe (0f a 1f) en la fase de dibujo.
 */
@Composable
internal fun FavoriteDismissBackground(progressProvider: () -> Float) {
  // Destructive action: Material error roles, not the brand primary.
  val container = MaterialTheme.colorScheme.errorContainer
  val content = MaterialTheme.colorScheme.onErrorContainer
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .clip(LocalBiziCardShape.current)
        .drawBehind {
          val clampedProgress = progressProvider().coerceIn(0f, 1f)
          drawRect(container.copy(alpha = 0.45f + (0.55f * clampedProgress)))
        }.padding(horizontal = BiziSpacing.extraLarge, vertical = BiziSpacing.medium),
    contentAlignment = Alignment.CenterEnd,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      Icon(
        imageVector = Icons.Rounded.Delete,
        contentDescription = null,
        tint = content,
        modifier = Modifier.size(BiziIconSize.large),
      )
      Spacer(modifier = Modifier.width(BiziSpacing.extraSmall))
      Text(
        text = stringResource(Res.string.deleteFavorite),
        style = MaterialTheme.typography.labelLarge,
        color = content,
      )
    }
  }
}
