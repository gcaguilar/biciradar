package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.back
import com.gcaguilar.biciradar.mobile_ui.generated.resources.clearSearch
import com.gcaguilar.biciradar.mobile_ui.generated.resources.destinationPlaceholder
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapSelectedStationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapTryAnotherQuery
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearbySearchNoResultsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.suggestions
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tapMapToPickDestination
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tapMapToPickStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripConfirmDestination
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripConfirmStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMapDestinationTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMapStationTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripSearchStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripSelectedPoint
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.PlatformBackHandler
import com.gcaguilar.biciradar.mobileui.PlatformStationMap
import com.gcaguilar.biciradar.mobileui.biziCardBorder
import com.gcaguilar.biciradar.mobileui.biziCardColors
import com.gcaguilar.biciradar.mobileui.biziCardElevation
import com.gcaguilar.biciradar.mobileui.components.EmptyStatePlaceholder
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.components.inputs.StationSearchField
import com.gcaguilar.biciradar.mobileui.components.inputs.SuggestionRow
import com.gcaguilar.biciradar.mobileui.components.map.StationDetailCard
import com.gcaguilar.biciradar.mobileui.components.station.StationPickerRow
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsiveContentWidth
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.viewmodel.TripMapPickerMode
import com.gcaguilar.biciradar.mobileui.viewmodel.TripUiState
import org.jetbrains.compose.resources.stringResource

private fun tripGeoSuggestionSecondaryText(
  name: String,
  address: String,
): String? {
  val trimmedAddress = address.trim()
  if (trimmedAddress.isBlank()) return null
  if (trimmedAddress.equals(name.trim(), ignoreCase = true)) return null
  return trimmedAddress
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TripMapPickerScreen(
  state: TripUiState,
  mobilePlatform: MobileUiPlatform,
  pickerMode: TripMapPickerMode,
  isMapReady: Boolean,
  paddingValues: PaddingValues,
  onBack: () -> Unit,
  onCancelMapPicker: () -> Unit,
  onEnterMapPicker: (TripMapPickerMode) -> Unit,
  onStationPickedFromMap: (Station) -> Unit,
  onLocationPicked: (GeoPoint) -> Unit,
  onQueryChange: (String) -> Unit,
  onSuggestionSelected: (com.gcaguilar.biciradar.core.geo.GeoResult) -> Unit,
  onConfirmMapSelection: () -> Unit,
) {
  val c = LocalBiziColors.current
  var hasActivatedPicker by remember { mutableStateOf(false) }
  val requestClose: () -> Unit = {
    onCancelMapPicker()
    if (!hasActivatedPicker) {
      onBack()
    }
  }

  PlatformBackHandler(
    enabled = true,
    onBack = requestClose,
  )

  LaunchedEffect(pickerMode) {
    onEnterMapPicker(pickerMode)
  }

  LaunchedEffect(state.mapPickerMode) {
    if (state.mapPickerMode == pickerMode) {
      hasActivatedPicker = true
    } else if (hasActivatedPicker && !state.isReverseGeocoding) {
      onBack()
    }
  }

  val titleText =
    if (pickerMode == TripMapPickerMode.Destination) {
      stringResource(Res.string.tripMapDestinationTitle)
    } else {
      stringResource(Res.string.tripMapStationTitle)
    }

  val topBarScroll = TopAppBarDefaults.pinnedScrollBehavior()
  Scaffold(
    modifier =
      Modifier
        .nestedScroll(topBarScroll.nestedScrollConnection)
        .fillMaxSize()
        .padding(paddingValues),
    topBar = {
      TopAppBar(
        colors = biziTopAppBarColors(mobilePlatform),
        scrollBehavior = topBarScroll,
        title = {
          Text(
            text = titleText,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
          )
        },
        navigationIcon = {
          IconButton(onClick = requestClose) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(Res.string.back),
            )
          }
        },
      )
    },
    containerColor = pageBackgroundColor(mobilePlatform),
  ) { innerPadding ->
    Box(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .imePadding(),
    ) {
      PlatformStationMap(
        modifier = Modifier.fillMaxSize(),
        stations = state.stations,
        userLocation = state.userLocation,
        highlightedStationId = state.selectedMapStation?.id,
        isMapReady = isMapReady,
        onStationSelected = { station ->
          if (pickerMode == TripMapPickerMode.Station) {
            onStationPickedFromMap(station)
          }
        },
        onMapClick =
          if (pickerMode == TripMapPickerMode.Destination) {
            { tappedLocation -> onLocationPicked(tappedLocation) }
          } else {
            null
          },
        pinLocation = state.pickedLocation,
      )

      Column(
        modifier =
          Modifier
            .align(Alignment.TopCenter)
            .responsivePageWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text =
            if (pickerMode == TripMapPickerMode.Destination) {
              stringResource(Res.string.tapMapToPickDestination)
            } else {
              stringResource(Res.string.tapMapToPickStation)
            },
          style = MaterialTheme.typography.bodySmall,
          color = c.muted,
        )

        if (pickerMode == TripMapPickerMode.Destination) {
          Card(
            shape = LocalBiziCardShape.current,
            colors = biziCardColors(),
            border = biziCardBorder(),
            elevation = biziCardElevation(),
          ) {
            Column(
              modifier = Modifier.padding(BiziSpacing.xLarge),
              verticalArrangement = Arrangement.spacedBy(BiziSpacing.xLarge),
            ) {
              StationSearchField(
                mobilePlatform = mobilePlatform,
                value = state.query,
                onValueChange = onQueryChange,
                label = stringResource(Res.string.destinationPlaceholder),
              )
              when {
                state.suggestions.isNotEmpty() -> {
                  Text(
                    text = stringResource(Res.string.suggestions),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.muted,
                  )
                  Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
                  ) {
                    state.suggestions.take(5).forEach { prediction ->
                      SuggestionRow(
                        title = prediction.name,
                        secondaryText = tripGeoSuggestionSecondaryText(prediction.name, prediction.address),
                        onClick = { onSuggestionSelected(prediction) },
                      )
                    }
                  }
                }

                state.isLoadingSuggestions -> {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                  ) {
                    CircularProgressIndicator(
                      modifier = Modifier.size(22.dp),
                      strokeWidth = 2.dp,
                      color = c.red,
                    )
                  }
                }

                state.suggestionsError != null -> {
                  Text(
                    text = state.suggestionsError,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.red,
                  )
                }
              }
            }
          }
        }

        if (pickerMode == TripMapPickerMode.Station) {
          Card(
            shape = LocalBiziCardShape.current,
            colors = biziCardColors(),
            border = biziCardBorder(),
            elevation = biziCardElevation(),
          ) {
            Column(
              modifier = Modifier.padding(BiziSpacing.xLarge),
              verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
            ) {
              StationSearchField(
                mobilePlatform = mobilePlatform,
                value = state.query,
                onValueChange = onQueryChange,
                label = stringResource(Res.string.tripSearchStation),
              )
              if (state.query.isNotBlank()) {
                if (state.stationSearchResults.isEmpty()) {
                  EmptyStatePlaceholder(
                    title = stringResource(Res.string.nearbySearchNoResultsTitle),
                    description = stringResource(Res.string.mapTryAnotherQuery),
                    primaryAction = stringResource(Res.string.clearSearch),
                    onPrimaryAction = { onQueryChange("") },
                  )
                } else {
                  LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
                  ) {
                    items(state.stationSearchResults, key = { it.id }) { station ->
                      StationPickerRow(
                        station = station,
                        selected = station.id == state.selectedMapStation?.id,
                        onClick = { onStationPickedFromMap(station) },
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      if (state.isReverseGeocoding) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(c.background.copy(alpha = BiziAlpha.overlay)),
          contentAlignment = Alignment.Center,
        ) {
          ContainedLoadingIndicator()
        }
      }

      if (state.canConfirmMapSelection) {
        if (pickerMode == TripMapPickerMode.Station) {
          state.selectedMapStation?.let { selectedStation ->
            StationDetailCard(
              modifier =
                Modifier
                  .align(Alignment.BottomCenter)
                  .responsiveContentWidth()
                  .padding(16.dp),
              station = selectedStation,
              headerLabel = stringResource(Res.string.mapSelectedStationLabel),
              useFallbackSummary = false,
              mobilePlatform = mobilePlatform,
            ) {
              Button(
                onClick = onConfirmMapSelection,
                modifier = Modifier.fillMaxWidth(),
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = if (mobilePlatform == MobileUiPlatform.IOS) c.red else c.onAccent,
                    contentColor = if (mobilePlatform == MobileUiPlatform.IOS) c.onAccent else c.red,
                  ),
              ) {
                Text(stringResource(Res.string.tripConfirmStation))
              }
            }
          }
        } else {
          Card(
            modifier =
              Modifier
                .align(Alignment.BottomCenter)
                .responsiveContentWidth()
                .padding(16.dp),
            shape = LocalBiziCardShape.current,
            colors = biziCardColors(),
            border = biziCardBorder(),
            elevation = biziCardElevation(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                  text = stringResource(Res.string.tripSelectedPoint),
                  style = MaterialTheme.typography.bodyMedium,
                  color = c.muted,
                )
                Text(
                  text =
                    state.selectedMapLocationLabel
                      ?: state.pickedLocation?.let { "${it.latitude}, ${it.longitude}" }
                      ?: "",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.SemiBold,
                )
              }
              Button(
                onClick = onConfirmMapSelection,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = c.red),
              ) {
                Text(stringResource(Res.string.tripConfirmDestination))
              }
            }
          }
        }
      }
    }
  }
}
