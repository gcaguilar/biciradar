package com.gcaguilar.biciradar.mobileui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFilterFavoritesOnly
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersBikeTypeTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersButton
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersFavoritesTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersMaxDistanceHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersMaxDistanceTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersReset
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersSortTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersTitle
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.ChoiceGroup
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.NearbyBikeType
import com.gcaguilar.biciradar.mobileui.NearbyFilters
import com.gcaguilar.biciradar.mobileui.NearbyMaxDistance
import com.gcaguilar.biciradar.mobileui.NearbySort
import org.jetbrains.compose.resources.stringResource

/** Botón que abre el panel de filtros y orden, con contador de filtros activos. */
@Composable
internal fun NearbyFiltersButton(
  activeCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedButton(onClick = onClick, modifier = modifier) {
    if (activeCount > 0) {
      BadgedBox(
        badge = {
          Badge {
            Text(activeCount.toString())
          }
        },
      ) {
        Icon(Icons.Rounded.Tune, contentDescription = null)
      }
    } else {
      Icon(Icons.Rounded.Tune, contentDescription = null)
    }
    Spacer(Modifier.width(BiziSpacing.inlineGap))
    Text(stringResource(Res.string.nearbyFiltersButton))
  }
}

/**
 * Panel inferior con los filtros de la pantalla de Cerca: tipo de bicicleta,
 * distancia máxima, favoritas y criterio de orden. Usa componentes Material 3
 * Expressive (ToggleButton conectados, ListItem, Switch y transiciones del
 * MotionScheme) para que cada cambio tenga respuesta animada.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NearbyFiltersSheet(
  filters: NearbyFilters,
  showBikeTypeFilter: Boolean,
  onBikeTypeSelected: (NearbyBikeType) -> Unit,
  onMaxDistanceSelected: (NearbyMaxDistance) -> Unit,
  onFavoritesOnlyToggled: () -> Unit,
  onSortSelected: (NearbySort) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = LocalBiziColors.current
  val motion = MaterialTheme.motionScheme
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
  val favoritesOnlyLabel = stringResource(Res.string.nearbyFilterFavoritesOnly)
  BiziBottomSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    sheetState = sheetState,
    containerColor = colors.surface,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = BiziSpacing.sheetPadding)
          .padding(top = BiziSpacing.rowGap, bottom = BiziSpacing.sheetPadding)
          .navigationBarsPadding()
          .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
    ) {
      Text(
        text = stringResource(Res.string.nearbyFiltersTitle),
        style = MaterialTheme.typography.headlineSmall,
      )

      if (showBikeTypeFilter) {
        FilterSection(title = stringResource(Res.string.nearbyFiltersBikeTypeTitle)) {
          ChoiceGroup(
            options = NearbyBikeType.entries.map { stringResource(it.labelKey) },
            selectedIndex = NearbyBikeType.entries.indexOf(filters.bikeType),
            onSelect = { index -> onBikeTypeSelected(NearbyBikeType.entries[index]) },
          )
        }
      }

      FilterSection(title = stringResource(Res.string.nearbyFiltersMaxDistanceTitle)) {
        ChoiceGroup(
          options = NearbyMaxDistance.entries.map { stringResource(it.labelKey) },
          selectedIndex = NearbyMaxDistance.entries.indexOf(filters.maxDistance),
          onSelect = { index -> onMaxDistanceSelected(NearbyMaxDistance.entries[index]) },
        )
        Text(
          text = stringResource(Res.string.nearbyFiltersMaxDistanceHint),
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
        )
      }

      FilterSection(title = stringResource(Res.string.nearbyFiltersFavoritesTitle)) {
        ListItem(
          modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
          colors = ListItemDefaults.colors(containerColor = Color.Transparent),
          trailingContent = {
            BiziSwitch(
              checked = filters.favoritesOnly,
              onCheckedChange = { onFavoritesOnlyToggled() },
              label = favoritesOnlyLabel,
            )
          },
          content = {
            Text(
              text = favoritesOnlyLabel,
              style = MaterialTheme.typography.bodyLarge,
            )
          },
        )
      }

      FilterSection(title = stringResource(Res.string.nearbyFiltersSortTitle)) {
        Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall)) {
          NearbySort.entries.forEach { option ->
            SortOptionRow(
              label = stringResource(option.labelKey),
              selected = option == filters.sort,
              onClick = { onSortSelected(option) },
            )
          }
        }
      }

      AnimatedVisibility(
        visible = !filters.isDefault,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
      ) {
        FilledTonalButton(
          onClick = onReset,
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(Icons.Rounded.RestartAlt, contentDescription = null)
          Spacer(Modifier.width(BiziSpacing.inlineGap))
          Text(stringResource(Res.string.nearbyFiltersReset))
        }
      }
    }
  }
}

@Composable
internal fun FilterSection(
  title: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
  ) {
    Column(
      modifier = Modifier.padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      title?.let {
        Text(
          text = it,
          style = MaterialTheme.typography.titleSmall,
          color = LocalBiziColors.current.muted,
        )
      }
      content()
    }
  }
}

@Composable
private fun SortOptionRow(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val colors = LocalBiziColors.current
  val motion = MaterialTheme.motionScheme
  val containerColor by
    animateColorAsState(
      targetValue = if (selected) colors.red.copy(alpha = BiziAlpha.selectedTint) else Color.Transparent,
      animationSpec = motion.fastEffectsSpec(),
      label = "sort-option-container",
    )
  val contentColor by
    animateColorAsState(
      targetValue = if (selected) colors.red else colors.ink,
      animationSpec = motion.fastEffectsSpec(),
      label = "sort-option-content",
    )
  ListItem(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.medium)
        // One focusable radio row: the RadioButton itself has no click handler, so
        // TalkBack doesn't announce the option twice.
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    colors =
      ListItemDefaults.colors(
        containerColor = containerColor,
        contentColor = contentColor,
        leadingContentColor = contentColor,
      ),
    leadingContent = {
      RadioButton(selected = selected, onClick = null)
    },
    content = {
      Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
      )
    },
  )
}
