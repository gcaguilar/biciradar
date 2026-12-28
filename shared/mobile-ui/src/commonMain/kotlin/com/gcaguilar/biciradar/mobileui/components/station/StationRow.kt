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
import androidx.compose.ui.text.style.TextOverflow
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.route
import com.gcaguilar.biciradar.mobile_ui.generated.resources.saved
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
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
          .padding(horizontal = BiziSpacing.cardPadding, vertical = BiziSpacing.contentGap),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              station.name,
              modifier = Modifier.weight(1f, fill = false),
              style = MaterialTheme.typography.titleMedium,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            if (categoryMenu != null) {
              categoryMenu()
            } else if (isFavorite) {
              Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = stringResource(Res.string.saved),
                modifier = Modifier.size(BiziIconSize.medium),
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
        Spacer(Modifier.width(BiziSpacing.medium))
        Row(
          horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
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
