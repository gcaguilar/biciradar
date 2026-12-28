package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.gcaguilar.biciradar.core.DEFAULT_LOW_AVAILABILITY_THRESHOLD
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.core.formatDistance
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.bikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.distance
import com.gcaguilar.biciradar.mobile_ui.generated.resources.slots
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StationMetrics(
  station: Station,
  mode: TripMode,
  distanceMeters: Int? = station.distanceMeters,
) {
  val colors = LocalBiziColors.current
  val error = MaterialTheme.colorScheme.error
  val bikeTint = MaterialTheme.colorScheme.primary
  Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap)) {
    StationMetric(
      modifier = Modifier.weight(1f),
      label = stringResource(Res.string.bikes),
      value = station.bikesAvailable.takeIf { it >= 0 }?.toString() ?: "—",
      tint = if (station.bikesAvailable in 0..DEFAULT_LOW_AVAILABILITY_THRESHOLD) error else bikeTint,
      highlighted = mode == TripMode.Pedestrian,
    )
    StationMetric(
      modifier = Modifier.weight(1f),
      label = stringResource(Res.string.slots),
      value = station.slotsFree.takeIf { it >= 0 }?.toString() ?: "—",
      tint = if (station.slotsFree in 0..DEFAULT_LOW_AVAILABILITY_THRESHOLD) error else colors.blue,
      highlighted = mode == TripMode.Cyclist,
    )
    if (distanceMeters != null) {
      StationMetric(
        modifier = Modifier.weight(1f),
        label = stringResource(Res.string.distance),
        value = formatDistance(distanceMeters),
        tint = colors.green,
      )
    }
  }
}

@Composable
private fun StationMetric(
  label: String,
  value: String,
  tint: Color,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
) {
  Column(
    modifier =
      modifier
        .background(
          tint.copy(alpha = if (highlighted) BiziAlpha.tintMedium else BiziAlpha.tintSubtle),
          MaterialTheme.shapes.medium,
        ).padding(horizontal = BiziSpacing.extraSmall, vertical = BiziSpacing.small),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(
      text = value,
      style = MaterialTheme.typography.titleLarge,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
  }
}
