package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.back
import com.gcaguilar.biciradar.mobile_ui.generated.resources.map
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapSelectedStationLabel
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tapMapToPickDestination
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tapMapToPickStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.trip
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripConfirmDestination
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripConfirmStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripList
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMapDestinationTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripMapStationTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tripSelectedPoint
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.DataFreshnessBanner
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.PlatformBackHandler
import com.gcaguilar.biciradar.mobileui.PlatformStationMap
import com.gcaguilar.biciradar.mobileui.biziCardBorder
import com.gcaguilar.biciradar.mobileui.biziCardColors
import com.gcaguilar.biciradar.mobileui.biziCardElevation
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.components.map.StationDetailCard
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsiveContentWidth
import com.gcaguilar.biciradar.mobileui.viewmodel.TripMapPickerMode
import com.gcaguilar.biciradar.mobileui.viewmodel.TripUiState
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun TripMapPickerScreen(
  state: TripUiState,
  mobilePlatform: MobileUiPlatform,
  pickerMode: TripMapPickerMode,
  isMapReady: Boolean,
  paddingValues: PaddingValues,
  onBack: (() -> Unit)?,
  onRefresh: () -> Unit,
  onCancelMapPicker: () -> Unit,
  onEnterMapPicker: (TripMapPickerMode) -> Unit,
  onStationSelected: (Station) -> Unit,
  onStationPickedFromMap: (Station) -> Unit,
  onLocationPicked: (GeoPoint) -> Unit,
  onQueryChange: (String) -> Unit,
  onSuggestionSelected: (com.gcaguilar.biciradar.core.geo.GeoResult) -> Unit,
  onConfirmMapSelection: () -> Unit,
) {
  val c = LocalBiziColors.current
  var showMap by remember(pickerMode) { mutableStateOf(pickerMode == TripMapPickerMode.Station) }
  LaunchedEffect(pickerMode) {
    if (state.mapPickerMode != pickerMode) onEnterMapPicker(pickerMode)
  }

  if (onBack == null) {
    PlatformBackHandler(enabled = showMap, onBack = { showMap = false })
  } else {
    var hasActivatedPicker by remember { mutableStateOf(false) }
    PlatformBackHandler(enabled = true, onBack = onCancelMapPicker)
    LaunchedEffect(state.mapPickerMode) {
      if (state.mapPickerMode == pickerMode) {
        hasActivatedPicker = true
      } else if (hasActivatedPicker && !state.isReverseGeocoding) {
        onBack()
      }
    }
  }

  val titleText =
    when {
      onBack == null -> stringResource(Res.string.trip)
      pickerMode == TripMapPickerMode.Destination -> stringResource(Res.string.tripMapDestinationTitle)
      else -> stringResource(Res.string.tripMapStationTitle)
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
        actions = {
          TextButton(onClick = { showMap = !showMap }) {
            Icon(if (showMap) Icons.AutoMirrored.Rounded.List else Icons.Rounded.Map, null)
            Text(
              stringResource(if (showMap) Res.string.tripList else Res.string.map),
              modifier = Modifier.padding(start = 6.dp),
            )
          }
        },
        navigationIcon = {
          if (onBack != null) {
            IconButton(onClick = onCancelMapPicker) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = stringResource(Res.string.back),
              )
            }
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
      if (!showMap) {
        Column {
          if (state.dataFreshness != DataFreshness.Fresh) {
            DataFreshnessBanner(
              freshness = state.dataFreshness,
              lastUpdatedEpoch = state.lastUpdatedEpoch,
              loading = state.stationsLoading,
              onRefresh = onRefresh,
            )
          }
          TripDestinationList(
            state = state,
            mobilePlatform = mobilePlatform,
            onQueryChange = onQueryChange,
            onSuggestionSelected = onSuggestionSelected,
            onStationSelected = onStationSelected,
          )
        }
        return@Box
      }
      PlatformStationMap(
        modifier = Modifier.fillMaxSize(),
        stations = state.stations,
        userLocation = state.userLocation,
        highlightedStationId = state.selectedMapStation?.id,
        isMapReady = isMapReady,
        onStationSelected = onStationPickedFromMap,
        onMapClick =
          if (pickerMode == TripMapPickerMode.Destination) {
            { tappedLocation -> onLocationPicked(tappedLocation) }
          } else {
            null
          },
        pinLocation = state.pickedLocation,
      )

      Text(
        modifier =
          Modifier
            .align(Alignment.TopCenter)
            .padding(16.dp)
            .background(c.background, LocalBiziCardShape.current)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        text =
          if (pickerMode == TripMapPickerMode.Destination) {
            stringResource(Res.string.tapMapToPickDestination)
          } else {
            stringResource(Res.string.tapMapToPickStation)
          },
        style = MaterialTheme.typography.bodySmall,
        color = c.muted,
      )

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
        if (state.selectedMapStation != null) {
          state.selectedMapStation.let { selectedStation ->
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
                    state.selectedMapLocationLabel?.takeIf { it.isNotBlank() }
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
