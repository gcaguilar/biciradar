package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.core.filterStationsByQuery
import com.gcaguilar.biciradar.mobile_ui.generated.resources.*
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.components.BiziLoadingIndicator
import com.gcaguilar.biciradar.mobileui.components.inputs.StationSearchField
import com.gcaguilar.biciradar.mobileui.components.inputs.SuggestionRow
import com.gcaguilar.biciradar.mobileui.components.station.StationRow
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.viewmodel.TripMapPickerMode
import com.gcaguilar.biciradar.mobileui.viewmodel.TripUiState
import org.jetbrains.compose.resources.stringResource

private fun tripDestinationSecondaryText(
  name: String,
  address: String,
): String? {
  val trimmedAddress = address.trim()
  if (trimmedAddress.isBlank()) return null
  if (trimmedAddress.equals(name.trim(), ignoreCase = true)) return null
  return trimmedAddress
}

@Composable
internal fun TripDestinationList(
  state: TripUiState,
  mobilePlatform: MobileUiPlatform,
  onQueryChange: (String) -> Unit,
  onSuggestionSelected: (com.gcaguilar.biciradar.core.geo.GeoResult) -> Unit,
  onStationSelected: (Station) -> Unit,
) {
  val colors = LocalBiziColors.current
  val favorites =
    remember(state.favoriteStations, state.query) {
      if (state.query.isBlank()) state.favoriteStations else filterStationsByQuery(state.favoriteStations, state.query)
    }
  val stations =
    remember(state.stations, state.stationSearchResults, favorites, state.query) {
      val ids = favorites.mapTo(mutableSetOf()) { it.id }
      val matches = if (state.query.isBlank()) state.stations else state.stationSearchResults
      matches.filterNot { it.id in ids }.sortedBy { it.distanceMeters }
    }
  Column(
    modifier = Modifier.fillMaxSize().padding(BiziSpacing.screenPadding),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
  ) {
    StationSearchField(
      mobilePlatform = mobilePlatform,
      value = state.query,
      onValueChange = onQueryChange,
      label =
        stringResource(
          if (state.mapPickerMode == TripMapPickerMode.Station) {
            Res.string.tripSearchStation
          } else {
            Res.string.destinationPlaceholder
          },
        ),
    )
    LazyColumn(
      modifier = Modifier.responsivePageWidth(),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.rowGap),
    ) {
      if (favorites.isNotEmpty()) {
        item("favorites") { Text(stringResource(Res.string.favorites), style = MaterialTheme.typography.titleMedium) }
        items(favorites, key = { "favorite-${it.id}" }) { station ->
          StationRow(
            station = station,
            mode = TripMode.Cyclist,
            isFavorite = true,
            testTag = BiziTestTags.stationSearchResult(station.id),
            onClick = { onStationSelected(station) },
          )
        }
      }

      when {
        state.suggestions.isNotEmpty() -> {
          item {
            Text(
              text = stringResource(Res.string.suggestions),
              style = MaterialTheme.typography.labelMedium,
              color = colors.muted,
            )
          }

          items(state.suggestions) { prediction ->
            SuggestionRow(
              title = prediction.name,
              secondaryText = tripDestinationSecondaryText(prediction.name, prediction.address),
              onClick = {
                onSuggestionSelected(prediction)
              },
            )
          }
        }

        state.isLoadingSuggestions -> {
          item {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.Center,
            ) {
              BiziLoadingIndicator(
                modifier = Modifier.size(BiziIconSize.large),
                color = colors.red,
              )
            }
          }
        }

        state.suggestionsError != null -> {
          item {
            Text(
              text = state.suggestionsError,
              style = MaterialTheme.typography.bodySmall,
              color = colors.red,
            )
          }
        }
      }

      if (stations.isNotEmpty()) {
        item("stations") { Text(stringResource(Res.string.tripStations), style = MaterialTheme.typography.titleMedium) }
        items(stations, key = { "station-${it.id}" }) { station ->
          StationRow(
            station = station,
            mode = TripMode.Cyclist,
            isFavorite = false,
            testTag = BiziTestTags.stationSearchResult(station.id),
            onClick = { onStationSelected(station) },
          )
        }
      } else if (favorites.isEmpty() && state.suggestions.isEmpty() && !state.isLoadingSuggestions) {
        item {
          if (state.stationsLoading) {
            BiziLoadingIndicator(modifier = Modifier.size(BiziIconSize.extraLarge), color = colors.red)
          } else {
            Text(stringResource(Res.string.nearbySearchNoResultsTitle), color = colors.muted)
          }
        }
      }
    }
  }
}
