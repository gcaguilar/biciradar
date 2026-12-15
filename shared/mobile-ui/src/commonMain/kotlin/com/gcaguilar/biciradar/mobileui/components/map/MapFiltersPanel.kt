package com.gcaguilar.biciradar.mobileui.components.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MapFilter
import com.gcaguilar.biciradar.mobileui.components.BiziSelectableChip
import com.gcaguilar.biciradar.mobileui.orderedMapFiltersForTripMode
import org.jetbrains.compose.resources.stringResource

/**
 * Panel de filtros del mapa con chips seleccionables.
 *
 * @param tripMode Modo global que ordena los chips y decide el filtro recomendado
 * @param activeFilters Conjunto de filtros actualmente activos
 * @param onToggleFilter Callback cuando se alterna un filtro
 */
@Composable
internal fun MapFiltersPanel(
  tripMode: TripMode,
  activeFilters: Set<MapFilter>,
  availableFilters: Set<MapFilter>,
  onToggleFilter: (MapFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    orderedMapFiltersForTripMode(tripMode, availableFilters).forEach { filter ->
      MapFilterChip(
        filter = filter,
        label = stringResource(filter.labelKey),
        selected = filter in activeFilters,
        onClick = { onToggleFilter(filter) },
        modifier = Modifier.testTag(BiziTestTags.mapFilter(filter.name)),
      )
    }
  }
}

@Composable
private fun MapFilterChip(
  filter: MapFilter,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val c = LocalBiziColors.current
  val accent =
    when (filter) {
      MapFilter.HAS_BIKES -> c.blue
      MapFilter.HAS_SLOTS -> c.red
      MapFilter.BIKES_AND_SLOTS -> c.green
      MapFilter.ONLY_BIKES -> c.blue
      MapFilter.ONLY_SLOTS -> c.red
      MapFilter.ONLY_EBIKES -> c.orange
      MapFilter.ONLY_REGULAR_BIKES -> c.purple
      MapFilter.AIR_QUALITY -> c.green
      MapFilter.POLLEN -> c.orange
    }
  // The chips float over the map, so the selected state must be opaque: a translucent tint
  // lets the map bleed through, and accent-colored text (green/orange) on that tint has poor
  // contrast. Composite the tint over the chip surface and keep the label in the ink color;
  // the accent stays on the dot and the border.
  BiziSelectableChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier,
    tint = accent,
    selectedContainerColor =
      accent.copy(alpha = BiziAlpha.mapFilterSelectedTint).compositeOver(c.surface),
    selectedBorderColor = accent.copy(alpha = BiziAlpha.mapFilterSelectedBorder),
    selectedContentColor = c.ink,
  ) { contentColor ->
    MapColorDot(color = accent)
    Text(
      text = label,
      color = contentColor,
      style = MaterialTheme.typography.bodySmall,
      fontWeight = FontWeight.SemiBold,
    )
  }
}

@Composable
private fun MapColorDot(
  color: Color,
  modifier: Modifier = Modifier,
) {
  Box(
    modifier =
      modifier
        .size(10.dp)
        .clip(CircleShape)
        .background(color),
  )
}
