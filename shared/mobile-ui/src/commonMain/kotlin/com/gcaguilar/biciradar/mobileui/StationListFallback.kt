package com.gcaguilar.biciradar.mobileui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.desktopMapCurrentLocation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.desktopMapPickerHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.desktopMapPlaceholderBody
import com.gcaguilar.biciradar.mobile_ui.generated.resources.desktopMapPlaceholderTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.desktopMapSelectedLocation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNoStations
import org.jetbrains.compose.resources.stringResource

/**
 * Fallback UI compartido para cuando no hay un renderer de mapa disponible.
 *
 * Usado por los Adapters de Android (fallback cuando no hay EmbeddedMapProvider)
 * y JVM/desktop (sin mapa embebido).
 */
@Composable
internal fun StationListFallback(
  stations: List<Station>,
  highlightedStationId: String?,
  onStationSelected: (Station) -> Unit,
  onMapClick: ((GeoPoint) -> Unit)?,
  pinLocation: GeoPoint?,
  userLocation: GeoPoint?,
  stationSnippet: (Station) -> String,
  colors: BiziColors = LocalBiziColors.current,
) {
  Surface(
    modifier = Modifier.fillMaxSize(),
    color = colors.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .background(colors.surface)
          .padding(BiziSpacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = CircleShape,
          color = colors.red.copy(alpha = BiziAlpha.tint),
        ) {
          Icon(
            imageVector = Icons.Rounded.Map,
            contentDescription = null,
            tint = colors.red,
            modifier = Modifier.padding(BiziSpacing.medium),
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap)) {
          Text(
            text = stringResource(Res.string.desktopMapPlaceholderTitle),
            style = MaterialTheme.typography.titleMedium,
            color = colors.ink,
          )
          Text(
            text =
              if (onMapClick == null) {
                stringResource(Res.string.desktopMapPlaceholderBody)
              } else {
                stringResource(Res.string.desktopMapPickerHint)
              },
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
          )
        }
      }

      pinLocation?.let { location ->
        Text(
          text =
            stringResource(
              Res.string.desktopMapSelectedLocation,
              location.latitude,
              location.longitude,
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colors.red,
        )
      }

      userLocation?.let { location ->
        Text(
          text =
            stringResource(
              Res.string.desktopMapCurrentLocation,
              location.latitude,
              location.longitude,
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
        )
      }

      if (stations.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(Res.string.mapNoStations),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
          )
        }
      } else {
        LazyColumn(
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
        ) {
          items(
            items = stations,
            key = { it.id },
          ) { station ->
            val highlighted = station.id == highlightedStationId
            StationListItem(
              modifier = Modifier.animateItem(),
              station = station,
              highlighted = highlighted,
              stationSnippet = stationSnippet,
              onStationSelected = onStationSelected,
              colors = colors,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun StationListItem(
  station: Station,
  highlighted: Boolean,
  stationSnippet: (Station) -> String,
  onStationSelected: (Station) -> Unit,
  colors: BiziColors,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = { onStationSelected(station) },
    modifier = modifier.fillMaxWidth().testTag(BiziTestTags.stationRow(station.id)),
    shape = LocalBiziCardShape.current,
    color = if (highlighted) colors.red.copy(alpha = BiziAlpha.tintSubtle) else colors.surface,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (highlighted) colors.red.copy(alpha = BiziAlpha.strongSelectedBorder) else colors.panel,
      ),
    tonalElevation = if (highlighted) 2.dp else 0.dp,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = BiziSpacing.cardPadding, vertical = BiziSpacing.contentGap),
      horizontalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
      ) {
        Text(
          text = station.name,
          style = MaterialTheme.typography.titleMedium,
          color = colors.ink,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = stationSnippet(station),
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      if (highlighted) {
        Icon(
          imageVector = Icons.Rounded.LocationOn,
          contentDescription = null,
          tint = colors.red,
        )
      }
    }
  }
}
