package com.gcaguilar.biciradar.mobileui.components.trip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clear
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripChosenStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripSuggestedStation
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.components.station.StationMetrics
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun TripStationCard(
  station: Station,
  distanceMeters: Int?,
  isSuggested: Boolean = true,
  onClear: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val c = LocalBiziColors.current
  BiziCard(modifier = modifier) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
      ) {
        Icon(
          Icons.AutoMirrored.Rounded.DirectionsBike,
          contentDescription = null,
          tint = c.red,
        )
        Text(
          stringResource(if (isSuggested) Res.string.tripSuggestedStation else Res.string.tripChosenStation),
          style = MaterialTheme.typography.titleSmall,
          color = c.muted,
        )
        if (onClear != null) {
          Spacer(Modifier.weight(1f))
          // Default IconButton keeps the 48dp touch target.
          IconButton(onClick = onClear) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(Res.string.clear),
              tint = c.muted,
              modifier = Modifier.size(BiziIconSize.medium),
            )
          }
        }
      }
      Text(
        station.name,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      StationMetrics(station, TripMode.Cyclist, distanceMeters)
    }
  }
}
