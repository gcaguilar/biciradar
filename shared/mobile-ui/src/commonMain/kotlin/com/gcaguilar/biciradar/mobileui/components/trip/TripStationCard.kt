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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clear
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripChosenStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripSuggestedStation
import com.gcaguilar.biciradar.mobileui.BiziCard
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
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          Icons.AutoMirrored.Rounded.DirectionsBike,
          contentDescription = null,
          tint = c.red,
        )
        Text(
          stringResource(if (isSuggested) Res.string.tripSuggestedStation else Res.string.tripChosenStation),
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = c.muted,
        )
        if (onClear != null) {
          Spacer(Modifier.weight(1f))
          IconButton(
            onClick = onClear,
            modifier = Modifier.size(28.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = stringResource(Res.string.clear),
              tint = c.muted,
              modifier = Modifier.size(16.dp),
            )
          }
        }
      }
      Text(
        station.name,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
      )
      StationMetrics(station, TripMode.Cyclist, distanceMeters)
    }
  }
}
