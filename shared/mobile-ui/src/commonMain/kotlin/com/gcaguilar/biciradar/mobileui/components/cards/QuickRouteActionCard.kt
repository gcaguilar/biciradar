package com.gcaguilar.biciradar.mobileui.components.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.NearbyStationSelection
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.formatDistance
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.openRoute
import com.gcaguilar.biciradar.mobile_ui.generated.resources.quickRouteDistanceSummary
import com.gcaguilar.biciradar.mobile_ui.generated.resources.quickRouteFallbackSummary
import com.gcaguilar.biciradar.mobile_ui.generated.resources.refreshStationsToOpenRoute
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

/**
 * Tarjeta de acción rápida de ruta.
 * Muestra la estación más cercana con bicicletas o slots disponibles.
 */
@Composable
internal fun QuickRouteActionCard(
  modifier: Modifier,
  title: String,
  emptyTitle: String,
  selection: NearbyStationSelection,
  icon: ImageVector,
  tint: Color,
  shape: Shape,
  onRoute: (Station) -> Unit,
) {
  val station = selection.highlightedStation
  BiziCard(
    modifier = modifier,
    shape = shape,
    onClick = { station?.let(onRoute) },
    enabled = station != null,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(tint.copy(alpha = if (station == null) 0.02f else 0.08f))
          .padding(14.dp)
          .animateContentSize(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          icon,
          contentDescription = null,
          tint = tint,
          modifier = Modifier.background(tint.copy(alpha = 0.16f), CircleShape).padding(7.dp).size(20.dp),
        )
        Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
      }
      if (station == null) {
        Text(
          emptyTitle,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = tint,
        )
        Text(
          stringResource(Res.string.refreshStationsToOpenRoute),
          style = MaterialTheme.typography.bodySmall,
          color = LocalBiziColors.current.muted,
        )
      } else {
        Text(
          station.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          color = tint,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          if (selection.usesFallback) {
            stringResource(
              Res.string.quickRouteFallbackSummary,
              formatDistance(selection.radiusMeters),
              formatDistance(station.distanceMeters),
            )
          } else {
            stringResource(
              Res.string.quickRouteDistanceSummary,
              formatDistance(station.distanceMeters),
              station.bikesAvailable,
              station.slotsFree,
            )
          },
          style = MaterialTheme.typography.bodySmall,
          color = LocalBiziColors.current.muted,
        )
        Spacer(Modifier.weight(1f))
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            stringResource(Res.string.openRoute),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
          )
          Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(16.dp), tint = tint)
        }
      }
    }
  }
}
