package com.gcaguilar.biciradar.mobileui.components.station

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.route
import com.gcaguilar.biciradar.mobile_ui.generated.resources.saved
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun StationRow(
  modifier: Modifier = Modifier,
  mode: TripMode,
  station: Station,
  isFavorite: Boolean,
  onClick: () -> Unit,
  testTag: String = BiziTestTags.stationRow(station.id),
  onQuickRoute: (() -> Unit)? = null,
  routeIcon: ImageVector = Icons.AutoMirrored.Rounded.DirectionsBike,
  savedPlaceAlertSlot: @Composable (() -> Unit)? = null,
  categoryMenu: @Composable (() -> Unit)? = null,
) {
  BiziCard(
    modifier =
      modifier
        .fillMaxWidth()
        .testTag(testTag)
        .animateContentSize(
          animationSpec =
            androidx.compose.animation.core
              .spring(dampingRatio = 0.9f, stiffness = 520f),
        ),
    shape = LocalBiziCardShape.current,
    onClick = onClick,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              station.name,
              modifier = Modifier.weight(1f, fill = false),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            if (categoryMenu != null) {
              categoryMenu()
            } else if (isFavorite) {
              Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = stringResource(Res.string.saved),
                modifier = Modifier.padding(start = 6.dp).size(18.dp),
                tint = MaterialTheme.colorScheme.primary,
              )
            }
          }
          station.addressSubtitleOrNull()?.let { address ->
            Text(
              address,
              style = MaterialTheme.typography.bodySmall,
              color = LocalBiziColors.current.muted,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        Spacer(Modifier.width(12.dp))
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          onQuickRoute?.let { quickRoute ->
            RoutePill(
              label = stringResource(Res.string.route),
              onClick = quickRoute,
              modifier = Modifier.testTag(BiziTestTags.stationRoute(station.id)),
              icon = routeIcon,
            )
          }
          savedPlaceAlertSlot?.invoke()
        }
      }
      StationMetrics(station, mode)
    }
  }
}

/**
 * Address line for a station card, or null when it would just repeat the title
 * (several feeds fall back to the station name when no address is available).
 */
internal fun Station.addressSubtitleOrNull(): String? =
  address.trim().takeIf { it.isNotEmpty() && !it.equals(name.trim(), ignoreCase = true) }
