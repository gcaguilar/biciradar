package com.gcaguilar.biciradar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobileui.AndroidStationMapRenderer

/**
 * Holds the Play Store renderer class reference in a separate object that is only
 * initialized when the map screen actually renders. Constructing the provider pulls in
 * Maps Compose classes, which are unnecessary for cold start when the initial destination
 * is not the map.
 */
private object LazyPlaystoreMapRenderer {
  val instance: AndroidStationMapRenderer by lazy(LazyThreadSafetyMode.NONE) {
    PlaystoreAndroidStationMapRendererProvider()
  }
}

private class LazyAndroidStationMapRenderer : AndroidStationMapRenderer {
  @Composable
  override fun Render(
    modifier: Modifier,
    stations: List<Station>,
    userLocation: GeoPoint?,
    highlightedStationId: String?,
    onStationSelected: (Station) -> Unit,
    onMapClick: ((GeoPoint) -> Unit)?,
    pinLocation: GeoPoint?,
    recenterRequestToken: Int,
    stationSnippet: (Station) -> String,
    pinTitle: String,
  ) {
    LazyPlaystoreMapRenderer.instance.Render(
      modifier = modifier,
      stations = stations,
      userLocation = userLocation,
      highlightedStationId = highlightedStationId,
      onStationSelected = onStationSelected,
      onMapClick = onMapClick,
      pinLocation = pinLocation,
      recenterRequestToken = recenterRequestToken,
      stationSnippet = stationSnippet,
      pinTitle = pinTitle,
    )
  }
}

fun loadAndroidStationMapRenderer(): AndroidStationMapRenderer = LazyAndroidStationMapRenderer()
