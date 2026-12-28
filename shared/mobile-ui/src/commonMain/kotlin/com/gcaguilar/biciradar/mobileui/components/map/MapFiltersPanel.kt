package com.gcaguilar.biciradar.mobileui.components.map

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.testTag
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapFilterOthers
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapFiltersMoreTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.remove
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MapFilter
import com.gcaguilar.biciradar.mobileui.components.BiziBottomSheet
import com.gcaguilar.biciradar.mobileui.components.BiziSelectableChip
import com.gcaguilar.biciradar.mobileui.components.FilterSection
import com.gcaguilar.biciradar.mobileui.mapFilterChipLayout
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
  val layout = mapFilterChipLayout(tripMode, activeFilters, availableFilters)
  var showMoreSheet by rememberSaveable { mutableStateOf(false) }
  val scrollState = rememberScrollState()
  // A newly applied extra filter lands past the right edge: bring it into view. Only when the
  // count grows, so restoring the screen with filters already on keeps the fixed chips visible.
  var lastExtrasCount by remember { mutableIntStateOf(layout.activeExtras.size) }
  LaunchedEffect(layout.activeExtras.size) {
    if (layout.activeExtras.size > lastExtrasCount) {
      withFrameNanos { }
      scrollState.animateScrollTo(scrollState.maxValue)
    }
    lastExtrasCount = layout.activeExtras.size
  }
  Row(
    modifier = modifier.fillMaxWidth().horizontalScroll(scrollState),
    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    layout.fixed.forEach { filter ->
      MapFilterChip(
        filter = filter,
        label = stringResource(filter.labelKey),
        selected = filter in activeFilters,
        onClick = { onToggleFilter(filter) },
        modifier = Modifier.testTag(BiziTestTags.mapFilter(filter.name)),
      )
    }
    if (layout.sheetOptions.isNotEmpty()) {
      MapMoreFiltersChip(
        onClick = { showMoreSheet = true },
        modifier = Modifier.testTag(BiziTestTags.MapFilterOthers),
      )
    }
    layout.activeExtras.forEach { filter ->
      MapFilterChip(
        filter = filter,
        label = stringResource(filter.labelKey),
        selected = true,
        onClick = { onToggleFilter(filter) },
        modifier = Modifier.testTag(BiziTestTags.mapFilter(filter.name)),
        removable = true,
      )
    }
  }
  if (showMoreSheet && layout.sheetOptions.isNotEmpty()) {
    MapMoreFiltersSheet(
      options = layout.sheetOptions,
      activeFilters = activeFilters,
      onToggleFilter = onToggleFilter,
      onDismiss = { showMoreSheet = false },
    )
  }
}

@Composable
private fun MapMoreFiltersChip(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val c = LocalBiziColors.current
  BiziSelectableChip(
    selected = false,
    onClick = onClick,
    modifier = modifier,
    tint = c.ink,
  ) { contentColor ->
    Icon(
      imageVector = Icons.Rounded.Tune,
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(BiziIconSize.small),
    )
    Text(
      text = stringResource(Res.string.mapFilterOthers),
      color = contentColor,
      style = MaterialTheme.typography.labelMedium,
    )
  }
}

@OptIn(
  ExperimentalLayoutApi::class,
  ExperimentalMaterial3Api::class,
  ExperimentalMaterial3ExpressiveApi::class,
)
@Composable
private fun MapMoreFiltersSheet(
  options: List<MapFilter>,
  activeFilters: Set<MapFilter>,
  onToggleFilter: (MapFilter) -> Unit,
  onDismiss: () -> Unit,
) {
  val motion = MaterialTheme.motionScheme
  BiziBottomSheet(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag(BiziTestTags.MapFilterOthersSheet),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = BiziSpacing.sheetPadding)
          .padding(top = BiziSpacing.rowGap, bottom = BiziSpacing.sheetPadding)
          .navigationBarsPadding()
          .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
    ) {
      Text(
        text = stringResource(Res.string.mapFiltersMoreTitle),
        style = MaterialTheme.typography.headlineSmall,
      )
      FilterSection {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
          verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
        ) {
          options.forEach { filter ->
            MapFilterChip(
              filter = filter,
              label = stringResource(filter.labelKey),
              selected = filter in activeFilters,
              onClick = { onToggleFilter(filter) },
              modifier = Modifier.testTag(BiziTestTags.mapFilterSheetOption(filter.name)),
            )
          }
        }
      }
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
  removable: Boolean = false,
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
    toggleable = true,
  ) { contentColor ->
    MapColorDot(color = accent)
    Text(
      text = label,
      color = contentColor,
      style = MaterialTheme.typography.labelMedium,
    )
    if (removable) {
      Icon(
        imageVector = Icons.Rounded.Close,
        contentDescription = stringResource(Res.string.remove),
        tint = contentColor,
        modifier = Modifier.size(BiziIconSize.small),
      )
    }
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
        .size(BiziSize.colorDot)
        .clip(CircleShape)
        .background(color),
  )
}
