package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsBike
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearSearch
import com.gcaguilar.biciradar.mobile_ui.generated.resources.loadStations
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapLocationFallbackDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapNoStationsOnScreen
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapTryAnotherQuery
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearby
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyCardActionsHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersNoResultsAction
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersNoResultsDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyFiltersNoResultsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyNearYou
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyNearestWithBikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyNearestWithSlots
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyNoBikesNearby
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyNoSlotsNearby
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyQuickActionsDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyRadiusFallbackHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbySearchNoResultsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbySearchStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStations
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationsSortedByBikesDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationsSortedByNameDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationsSortedByPredictedDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationsSortedBySlotsDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyStationsSortedDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbyUpdatingStations
import com.gcaguilar.biciradar.mobile_ui.generated.resources.retry
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.DataFreshnessBanner
import com.gcaguilar.biciradar.mobileui.FeedbackBottomSheet
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.NearbyBikeType
import com.gcaguilar.biciradar.mobileui.NearbyMaxDistance
import com.gcaguilar.biciradar.mobileui.NearbySort
import com.gcaguilar.biciradar.mobileui.components.AlertsBellButton
import com.gcaguilar.biciradar.mobileui.components.EmptyStatePlaceholder
import com.gcaguilar.biciradar.mobileui.components.NearbyFiltersButton
import com.gcaguilar.biciradar.mobileui.components.NearbyFiltersSheet
import com.gcaguilar.biciradar.mobileui.components.NearbyLocationBanner
import com.gcaguilar.biciradar.mobileui.components.TripModeSelector
import com.gcaguilar.biciradar.mobileui.components.cards.QuickRouteActionCard
import com.gcaguilar.biciradar.mobileui.components.inputs.StationSearchField
import com.gcaguilar.biciradar.mobileui.components.station.StationRow
import com.gcaguilar.biciradar.mobileui.layout.BiziStationGridMinCellWidth
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.routeIcon
import com.gcaguilar.biciradar.mobileui.viewmodel.NearbyUiState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NearbyScreen(
  state: NearbyUiState,
  mobilePlatform: MobileUiPlatform,
  onStationSelected: (Station) -> Unit,
  onRetry: () -> Unit,
  onRefresh: () -> Unit,
  onFavoriteToggle: (Station) -> Unit,
  onQuickRoute: (Station) -> Unit,
  onRequestLocationPermission: () -> Unit,
  onOpenLocationSettings: () -> Unit,
  onTripModeSelected: (TripMode) -> Unit,
  onBikeTypeSelected: (NearbyBikeType) -> Unit,
  onMaxDistanceSelected: (NearbyMaxDistance) -> Unit,
  onFavoritesOnlyToggled: () -> Unit,
  onSortSelected: (NearbySort) -> Unit,
  onClearFilters: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onClearSearchQuery: () -> Unit,
  refreshControl: @Composable () -> Unit,
  onOpenAlerts: () -> Unit,
  showFeedbackBottomSheet: Boolean,
  onFeedbackDismiss: () -> Unit,
  onOpenFeedbackForm: () -> Unit,
  paddingValues: PaddingValues,
) {
  var showFiltersSheet by remember { mutableStateOf(false) }
  val markSeen = rememberMarkSwipeHintSeen()
  var hintPending by remember { mutableStateOf(markSeen != null) }
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .background(pageBackgroundColor(mobilePlatform)),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = BiziStationGridMinCellWidth),
      modifier = Modifier.responsivePageWidth(),
      contentPadding = PaddingValues(BiziSpacing.screenPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
      horizontalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
    ) {
      item("header", span = { GridItemSpan(maxLineSpan) }) {
        Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap)) {
          if (mobilePlatform == MobileUiPlatform.IOS) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
              ) {
                Text(
                  text = stringResource(Res.string.nearby),
                  style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                  text = stringResource(Res.string.nearbyQuickActionsDescription),
                  style = MaterialTheme.typography.bodyMedium,
                  color = LocalBiziColors.current.muted,
                )
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall),
                verticalAlignment = Alignment.Top,
              ) {
                AlertsBellButton(
                  activeCount = state.activeAlertCount,
                  onClick = onOpenAlerts,
                  testTag = BiziTestTags.NearbyAlertsBell,
                )
                refreshControl()
              }
            }
          } else {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.Top,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap),
              ) {
                Text(
                  text = stringResource(Res.string.nearbyNearYou),
                  style = MaterialTheme.typography.headlineMedium,
                  color = LocalBiziColors.current.red,
                )
                Text(
                  text = stringResource(state.filters.sort.descriptionResource()),
                  style = MaterialTheme.typography.bodyMedium,
                  color = LocalBiziColors.current.muted,
                )
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall),
                verticalAlignment = Alignment.Top,
              ) {
                AlertsBellButton(
                  activeCount = state.activeAlertCount,
                  onClick = onOpenAlerts,
                  testTag = BiziTestTags.NearbyAlertsBell,
                )
                refreshControl()
              }
            }
          }
          TripModeSelector(
            selectedMode = state.tripMode,
            onModeSelected = onTripModeSelected,
            modifier = Modifier.fillMaxWidth(),
          )
          Row(
            modifier =
              Modifier
                .height(IntrinsicSize.Min)
                .animateContentSize(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            horizontalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
          ) {
            QuickRouteActionCard(
              modifier = Modifier.weight(1f),
              title = stringResource(Res.string.nearbyNearestWithBikes),
              emptyTitle = stringResource(Res.string.nearbyNoBikesNearby),
              selection = state.nearestWithBikesSelection,
              icon = Icons.AutoMirrored.Rounded.DirectionsBike,
              tint = LocalBiziColors.current.red,
              shape = QuickRouteLeadingShape,
              onRoute = onQuickRoute,
            )
            QuickRouteActionCard(
              modifier = Modifier.weight(1f),
              title = stringResource(Res.string.nearbyNearestWithSlots),
              emptyTitle = stringResource(Res.string.nearbyNoSlotsNearby),
              selection = state.nearestWithSlotsSelection,
              icon = Icons.Rounded.LocalParking,
              tint = LocalBiziColors.current.blue,
              shape = QuickRouteTrailingShape,
              onRoute = onQuickRoute,
            )
          }
        }
      }

      // The refresh control up top already says the data is current; only a problem needs a banner.
      if (state.dataFreshness != DataFreshness.Fresh) {
        item("freshness", span = { GridItemSpan(maxLineSpan) }) {
          DataFreshnessBanner(
            freshness = state.dataFreshness,
            lastUpdatedEpoch = state.lastUpdatedEpoch,
            loading = state.isLoading,
            onRefresh = onRefresh,
          )
        }
      }

      if (!state.locationPermissionGranted) {
        item("location-permission", span = { GridItemSpan(maxLineSpan) }) {
          NearbyLocationBanner(
            denied = state.locationPermissionDenied,
            onAllowLocation = onRequestLocationPermission,
            onOpenLocationSettings = onOpenLocationSettings,
          )
        }
      }

      item("stations-header", span = { GridItemSpan(maxLineSpan) }) {
        Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                if (state.isLoading) {
                  stringResource(
                    Res.string.nearbyUpdatingStations,
                  )
                } else {
                  stringResource(Res.string.nearbyStations)
                },
              modifier = Modifier.weight(1f),
              style = MaterialTheme.typography.titleLarge,
            )
            Spacer(Modifier.width(BiziSpacing.medium))
            NearbyFiltersButton(
              activeCount = state.filters.activeCount,
              onClick = { showFiltersSheet = true },
            )
          }
          StationSearchField(
            mobilePlatform = mobilePlatform,
            value = state.searchQuery,
            onValueChange = onSearchQueryChange,
            label = stringResource(Res.string.nearbySearchStation),
          )
          if (state.nearestSelection.usesFallback || hintPending) {
            Text(
              text =
                if (state.nearestSelection.usesFallback) {
                  stringResource(Res.string.nearbyRadiusFallbackHint)
                } else {
                  stringResource(Res.string.nearbyCardActionsHint)
                },
              style = MaterialTheme.typography.bodySmall,
              color = LocalBiziColors.current.muted,
            )
          }
          AnimatedVisibility(
            visible = state.errorMessage != null,
            enter = fadeIn(animationSpec = tween(180)) + expandVertically(animationSpec = tween(180)),
            exit = fadeOut(animationSpec = tween(120)) + shrinkVertically(animationSpec = tween(120)),
            label = "nearby-error",
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap)) {
              Text(state.errorMessage.orEmpty(), color = LocalBiziColors.current.red)
              OutlinedButton(onClick = onRetry) {
                Icon(Icons.Rounded.Sync, contentDescription = null)
                Spacer(Modifier.width(BiziSpacing.inlineGap))
                Text(stringResource(Res.string.retry))
              }
            }
          }
        }
      }

      item("stations-empty", span = { GridItemSpan(maxLineSpan) }) {
        AnimatedVisibility(
          visible = !state.isLoading && state.stations.isEmpty(),
          enter = fadeIn(animationSpec = tween(200)) + expandVertically(animationSpec = tween(200)),
          exit = fadeOut(animationSpec = tween(120)) + shrinkVertically(animationSpec = tween(120)),
          label = "nearby-empty",
        ) {
          if (state.searchQuery.isNotBlank()) {
            EmptyStatePlaceholder(
              title = stringResource(Res.string.nearbySearchNoResultsTitle),
              description = stringResource(Res.string.mapTryAnotherQuery),
              primaryAction = stringResource(Res.string.clearSearch),
              onPrimaryAction = onClearSearchQuery,
            )
          } else if (state.filters.isDefault) {
            EmptyStatePlaceholder(
              title = stringResource(Res.string.mapNoStationsOnScreen),
              description = stringResource(Res.string.mapLocationFallbackDescription),
              primaryAction = stringResource(Res.string.loadStations),
              onPrimaryAction = onRetry,
            )
          } else {
            EmptyStatePlaceholder(
              title = stringResource(Res.string.nearbyFiltersNoResultsTitle),
              description = stringResource(Res.string.nearbyFiltersNoResultsDescription),
              primaryAction = stringResource(Res.string.nearbyFiltersNoResultsAction),
              onPrimaryAction = onClearFilters,
            )
          }
        }
      }

      items(state.stations, key = { it.id }) { station ->
        val favorite = station.id in state.favoriteIds
        val demonstrate =
          hintPending && !showFiltersSheet && !showFeedbackBottomSheet && station.id == state.stations.firstOrNull()?.id
        var visible by remember { mutableStateOf(false) }
        val visibility =
          if (demonstrate) {
            Modifier.onVisibilityChanged(minFractionVisible = 0.6f) { visible = it }
          } else {
            Modifier
          }
        NearbyFavoriteSwipe(
          modifier = Modifier.animateItem().then(visibility),
          favorite = favorite,
          showHint = demonstrate && visible,
          onHintSeen = {
            if (hintPending) {
              hintPending = false
              markSeen?.invoke()
            }
          },
          onToggle = { onFavoriteToggle(station) },
        ) { cardModifier ->
          StationRow(
            modifier = cardModifier,
            mode = state.tripMode,
            station = station,
            isFavorite = favorite,
            onClick = { onStationSelected(station) },
            onQuickRoute = { onQuickRoute(station) },
            routeIcon = state.tripMode.routeIcon(),
          )
        }
      }
    }
  }

  if (showFiltersSheet) {
    NearbyFiltersSheet(
      filters = state.filters,
      showBikeTypeFilter = state.supportsBikeTypeFilter,
      onBikeTypeSelected = onBikeTypeSelected,
      onMaxDistanceSelected = onMaxDistanceSelected,
      onFavoritesOnlyToggled = onFavoritesOnlyToggled,
      onSortSelected = onSortSelected,
      onReset = onClearFilters,
      onDismiss = { showFiltersSheet = false },
    )
  }

  if (showFeedbackBottomSheet) {
    FeedbackBottomSheet(
      onDismiss = onFeedbackDismiss,
      onOpenFeedbackForm = onOpenFeedbackForm,
    )
  }
}

// Asymmetric "open book" pair for the two quick-route cards: the outer corners use the
// Material 3 Expressive extraLarge radius and the inner corners the medium radius.
private val QuickRouteLeadingShape =
  RoundedCornerShape(
    topStart = 28.dp,
    topEnd = 12.dp,
    bottomEnd = 12.dp,
    bottomStart = 28.dp,
  )

private val QuickRouteTrailingShape =
  RoundedCornerShape(
    topStart = 12.dp,
    topEnd = 28.dp,
    bottomEnd = 28.dp,
    bottomStart = 12.dp,
  )

private fun NearbySort.descriptionResource(): StringResource =
  when (this) {
    NearbySort.NEAREST -> Res.string.nearbyStationsSortedDescription
    NearbySort.MOST_BIKES -> Res.string.nearbyStationsSortedByBikesDescription
    NearbySort.MOST_SLOTS -> Res.string.nearbyStationsSortedBySlotsDescription
    NearbySort.NAME -> Res.string.nearbyStationsSortedByNameDescription
    NearbySort.BEST_PREDICTED_AVAILABILITY -> Res.string.nearbyStationsSortedByPredictedDescription
  }
