package com.gcaguilar.biciradar.mobileui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.loadStations
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapLocationFallbackDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNoStations
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNoStationsOnScreen
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapTryAnotherQuery
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapUpdateFailed
import com.gcaguilar.biciradar.mobile_ui.generated.resources.retry
import com.gcaguilar.biciradar.mobileui.components.BiziBottomSheet
import com.gcaguilar.biciradar.mobileui.components.EmptyStatePlaceholder
import com.gcaguilar.biciradar.mobileui.components.map.MapControls
import com.gcaguilar.biciradar.mobileui.components.map.MapFiltersPanel
import com.gcaguilar.biciradar.mobileui.components.map.MapSearchBar
import com.gcaguilar.biciradar.mobileui.components.map.StationDetailBottomSheet
import com.gcaguilar.biciradar.mobileui.viewmodel.MapUiState
import org.jetbrains.compose.resources.stringResource

@Composable
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
internal fun MapScreen(
  state: MapUiState,
  mobilePlatform: MobileUiPlatform,
  onRefreshStations: () -> Unit,
  isMapReady: Boolean,
  onSearchQueryChange: (String) -> Unit,
  onStationSelected: (Station) -> Unit,
  onRetry: () -> Unit,
  onFavoriteToggle: (Station) -> Unit,
  onQuickRoute: (Station) -> Unit,
  onStationSelectedOnMap: (String) -> Unit,
  onStationCardDismissed: () -> Unit,
  onRecenterRequested: () -> Unit,
  onToggleFilter: (MapFilter, Set<MapFilter>) -> Unit,
  paddingValues: PaddingValues,
) {
  val motion = MaterialTheme.motionScheme
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .background(pageBackgroundColor(mobilePlatform)),
  ) {
    PlatformStationMap(
      modifier = Modifier.fillMaxSize(),
      stations = state.stations,
      userLocation = state.userLocation,
      highlightedStationId = state.selectedMapStation?.id,
      isMapReady = isMapReady,
      onStationSelected = { station ->
        onStationSelectedOnMap(station.id)
      },
      recenterRequestToken = state.recenterRequestToken,
    )

    // Panel superior con búsqueda y filtros
    Column(
      modifier =
        Modifier
          .align(Alignment.TopCenter)
          .fillMaxWidth()
          .padding(horizontal = BiziSpacing.screenPadding, vertical = BiziSpacing.screenPadding)
          .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      MapSearchBar(
        searchQuery = state.searchQuery,
        onSearchQueryChange = onSearchQueryChange,
        mobilePlatform = mobilePlatform,
      )
      if (mobilePlatform != MobileUiPlatform.Desktop) {
        MapFiltersPanel(
          tripMode = state.tripMode,
          activeFilters = state.activeFilters,
          availableFilters = state.availableFilters,
          onToggleFilter = { filter -> onToggleFilter(filter, state.availableFilters) },
        )
      }
      // Over the map only a problem is worth the space: "updated X min ago" is noise when fresh.
      AnimatedVisibility(
        visible = state.dataFreshness != DataFreshness.Fresh && !state.loading,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
      ) {
        DataFreshnessBanner(
          freshness = state.dataFreshness,
          lastUpdatedEpoch = state.lastUpdatedEpoch,
          loading = state.loading,
          onRefresh = onRefreshStations,
          modifier = Modifier.padding(bottom = BiziSpacing.rowGap),
        )
      }
    }

    // Mensajes de error o estado vacío
    AnimatedVisibility(
      modifier =
        Modifier
          .align(Alignment.Center)
          .padding(horizontal = BiziSpacing.screenPadding),
      visible = state.errorMessage != null || (!state.loading && state.stations.isEmpty()),
      enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
      exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
      label = "map-centered-feedback",
    ) {
      AnimatedContent(
        targetState = state.errorMessage,
        transitionSpec = {
          fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec())
        },
        label = "map-feedback-content",
      ) { errorMessage ->
        if (errorMessage != null) {
          EmptyStatePlaceholder(
            title = stringResource(Res.string.mapUpdateFailed),
            description = errorMessage,
            primaryAction = stringResource(Res.string.retry),
            onPrimaryAction = onRetry,
          )
        } else {
          EmptyStatePlaceholder(
            title =
              if (state.searchQuery.isBlank()) {
                stringResource(Res.string.mapNoStationsOnScreen)
              } else {
                stringResource(Res.string.mapNoStations)
              },
            description =
              if (state.searchQuery.isBlank()) {
                stringResource(Res.string.mapLocationFallbackDescription)
              } else {
                stringResource(Res.string.mapTryAnotherQuery)
              },
            primaryAction = stringResource(Res.string.loadStations),
            onPrimaryAction = onRetry,
          )
        }
      }
    }

    // Panel inferior con tarjeta de estación y controles
    Column(
      modifier =
        Modifier
          .align(Alignment.BottomCenter)
          .fillMaxWidth()
          .padding(horizontal = BiziSpacing.screenPadding, vertical = BiziSpacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
        verticalAlignment = Alignment.Bottom,
      ) {
        AnimatedVisibility(
          visible = state.selectedMapStation != null && !state.isCardDismissed,
          modifier = Modifier.weight(1f),
          enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
          exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.fastSpatialSpec()),
          label = "map-selected-station-overlay",
        ) {
          state.selectedMapStation?.let { station ->
            StationDetailBottomSheet(
              modifier = Modifier.fillMaxWidth(),
              station = station,
              isFavorite = station.id in state.favoriteIds,
              isShowingNearestSelection = state.isShowingNearestSelection,
              isFallbackSelection = state.isShowingNearestFallback,
              searchRadiusMeters = state.searchRadiusMeters,
              mobilePlatform = mobilePlatform,
              routeIcon = state.tripMode.routeIcon(),
              onFavoriteToggle = { onFavoriteToggle(station) },
              onOpenStationDetails = { onStationSelected(station) },
              onQuickRoute = { onQuickRoute(station) },
              onDismiss = onStationCardDismissed,
              alertCount = state.alertCountByStationId[station.id] ?: 0,
            )
          }
        }
        if (mobilePlatform != MobileUiPlatform.Desktop) {
          MapControls(
            enabled = state.userLocation != null || state.stations.isNotEmpty(),
            onRecenterClick = onRecenterRequested,
          )
        }
      }
    }
  }
}
