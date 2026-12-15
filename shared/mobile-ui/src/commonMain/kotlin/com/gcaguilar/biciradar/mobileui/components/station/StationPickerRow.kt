package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.bikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.slots
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.biziCardBorder
import com.gcaguilar.biciradar.mobileui.biziCardColors
import com.gcaguilar.biciradar.mobileui.biziCardElevation
import org.jetbrains.compose.resources.stringResource

/**
 * Fila reutilizable para elegir una estación desde buscadores y pickers.
 * Muestra nombre, dirección y disponibilidad; [actionLabel] permite añadir una
 * acción textual visible (p. ej. en el picker de rutinas).
 */
@Composable
internal fun StationPickerRow(
  station: Station,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  actionLabel: String? = null,
) {
  val colors = LocalBiziColors.current
  Card(
    onClick = onClick,
    modifier = modifier.fillMaxWidth().testTag(BiziTestTags.stationSearchResult(station.id)),
    shape = LocalBiziCardShape.current,
    colors = biziCardColors(),
    border =
      if (selected) {
        BorderStroke(1.dp, colors.red)
      } else {
        biziCardBorder()
      },
    elevation = biziCardElevation(),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = station.name,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        station.addressSubtitleOrNull()?.let { address ->
          Text(
            text = address,
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Text(
          text =
            "${stringResource(Res.string.bikes)}: ${station.bikesAvailable} · " +
              "${stringResource(Res.string.slots)}: ${station.slotsFree}",
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
        )
      }
      if (actionLabel != null) {
        TextButton(onClick = onClick) {
          Text(actionLabel)
        }
      }
    }
  }
}
