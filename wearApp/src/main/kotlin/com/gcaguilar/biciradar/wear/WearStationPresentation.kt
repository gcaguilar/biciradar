package com.gcaguilar.biciradar.wear

import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.SurfaceMonitoringSession
import com.gcaguilar.biciradar.core.SurfaceSnapshotBundle
import com.gcaguilar.biciradar.core.SurfaceStationSnapshot
import com.gcaguilar.biciradar.core.SurfaceStatusLevel
import com.gcaguilar.biciradar.core.formatDistance
import com.gcaguilar.biciradar.core.formatMonitoringCountdown
import com.gcaguilar.biciradar.core.surfaceStatusLevel

internal fun sortWearFavoriteStations(
  stations: List<Station>,
  homeStationId: String?,
  workStationId: String?,
): List<Station> =
  stations.sortedWith(
    compareByDescending<Station> { it.id == homeStationId }
      .thenByDescending { it.id == workStationId }
      .thenBy { it.distanceMeters }
      .thenBy { it.name },
  )

internal fun wearSavedPlaceLabel(
  text: WearText,
  stationId: String,
  homeStationId: String?,
  workStationId: String?,
): String? =
  when (stationId) {
    homeStationId -> text.get(R.string.wear_place_home)
    workStationId -> text.get(R.string.wear_place_work)
    else -> null
  }

internal enum class WearFavoriteSurfaceKind {
  Favorite,
  ConfigureFavorite,
  OpenAppToRefresh,
  DataUnavailable,
}

internal data class WearFavoriteSurfaceState(
  val kind: WearFavoriteSurfaceKind,
  val title: String,
  val supportingText: String,
  val stationId: String? = null,
  val statusText: String? = null,
  val statusLevel: SurfaceStatusLevel? = null,
  val updatedText: String? = null,
  val bikesAvailable: Int = 0,
  val docksAvailable: Int = 0,
)

internal data class WearFavoriteTileState(
  val title: String,
  val body: String,
  val label: String? = null,
  val updatedText: String? = null,
  val stationId: String? = null,
  /** True when tapping the tile can recover the state by itself (forced data refresh). */
  val refreshable: Boolean = false,
)

internal data class WearMonitoringSurfaceState(
  val stationId: String,
  val title: String,
  val statusText: String,
  val statusLevel: SurfaceStatusLevel,
  val countdownText: String,
  val bikesAvailable: Int,
  val docksAvailable: Int,
  val alternativeText: String? = null,
)

internal data class WearSavedPlaceSurfaceState(
  val stationId: String,
  val label: String,
  val title: String,
  val statusText: String,
  val statusLevel: SurfaceStatusLevel,
  val bikesAvailable: Int,
  val docksAvailable: Int,
)

/**
 * [fallbackStation] se usa cuando el usuario aún no tiene favorita (p. ej. un reloj sin
 * móvil emparejado): así tiles y complications muestran datos reales de la estación
 * más cercana en lugar de un estado vacío.
 */
internal fun wearFavoriteSurfaceState(
  text: WearText,
  snapshot: SurfaceSnapshotBundle?,
  nowEpoch: Long = System.currentTimeMillis(),
  fallbackStation: SurfaceStationSnapshot? = null,
): WearFavoriteSurfaceState {
  val favorite = snapshot?.favoriteStation ?: fallbackStation
  if (favorite != null) {
    return WearFavoriteSurfaceState(
      kind = WearFavoriteSurfaceKind.Favorite,
      title = favorite.nameShort,
      supportingText = favorite.nameFull,
      stationId = favorite.id,
      statusText = text.statusLabel(favorite.statusLevel),
      statusLevel = favorite.statusLevel,
      updatedText = text.relativeMinutes(favorite.lastUpdatedEpoch, nowEpoch),
      bikesAvailable = favorite.bikesAvailable,
      docksAvailable = favorite.docksAvailable,
    )
  }
  return when {
    snapshot?.state?.hasFavoriteStation == false -> {
      WearFavoriteSurfaceState(
        kind = WearFavoriteSurfaceKind.ConfigureFavorite,
        title = text.get(R.string.wear_no_favorite_title),
        supportingText = text.get(R.string.wear_no_favorite_hint),
      )
    }

    snapshot?.state?.isDataFresh == false -> {
      WearFavoriteSurfaceState(
        kind = WearFavoriteSurfaceKind.OpenAppToRefresh,
        title = text.get(R.string.wear_refresh_title),
        supportingText = text.get(R.string.wear_refresh_hint),
      )
    }

    else -> {
      WearFavoriteSurfaceState(
        kind = WearFavoriteSurfaceKind.DataUnavailable,
        title = text.get(R.string.wear_data_unavailable),
        supportingText = snapshot?.state?.cityName ?: "BiciRadar",
      )
    }
  }
}

internal fun wearFavoriteTileState(
  text: WearText,
  snapshot: SurfaceSnapshotBundle?,
  nowEpoch: Long = System.currentTimeMillis(),
  fallbackStation: SurfaceStationSnapshot? = null,
): WearFavoriteTileState {
  val surface = wearFavoriteSurfaceState(text, snapshot, nowEpoch, fallbackStation)
  return when (surface.kind) {
    WearFavoriteSurfaceKind.Favorite -> {
      val favorite = snapshot?.favoriteStation ?: fallbackStation
      // Tiles are text-only (no vector icons in the card body), so emoji stay here.
      val metrics = "🚲 ${surface.bikesAvailable}  🅿 ${surface.docksAvailable}"
      val alternative =
        favorite?.alternativeStationName?.let { name ->
          text.alternativeLabel(name, favorite.alternativeDistanceMeters?.let(::formatDistance))
        }
      WearFavoriteTileState(
        title = surface.title,
        body = listOfNotNull(metrics.takeIf { it.isNotBlank() }, alternative).joinToString(" · "),
        label = surface.statusText,
        updatedText = surface.updatedText,
        stationId = surface.stationId,
      )
    }

    WearFavoriteSurfaceKind.OpenAppToRefresh -> {
      WearFavoriteTileState(
        title = surface.title,
        body = text.get(R.string.wear_tile_tap_to_refresh),
        label = snapshot?.state?.cityName,
        stationId = surface.stationId,
        refreshable = true,
      )
    }

    WearFavoriteSurfaceKind.ConfigureFavorite,
    WearFavoriteSurfaceKind.DataUnavailable,
    -> {
      WearFavoriteTileState(
        title = surface.title,
        body = surface.supportingText,
        label = snapshot?.state?.cityName,
        stationId = surface.stationId,
      )
    }
  }
}

internal fun wearMonitoringSurfaceState(
  text: WearText,
  session: SurfaceMonitoringSession,
  remainingSeconds: Int,
): WearMonitoringSurfaceState =
  WearMonitoringSurfaceState(
    stationId = session.stationId,
    title = session.stationName,
    statusText = text.monitoringStatusLabel(session.status, session.kind),
    statusLevel = session.statusLevel,
    countdownText = wearMonitoringCountdownText(remainingSeconds),
    bikesAvailable = session.bikesAvailable,
    docksAvailable = session.docksAvailable,
    alternativeText =
      session.alternativeStationName?.let { name ->
        text.alternativeLabel(name, session.alternativeDistanceMeters?.let(::formatDistance))
      },
  )

internal fun wearSavedPlaceSurfaceStates(
  text: WearText,
  stations: List<Station>,
  homeStationId: String?,
  workStationId: String?,
): List<WearSavedPlaceSurfaceState> =
  buildList {
    homeStationId
      ?.let { stationId -> stations.firstOrNull { it.id == stationId } }
      ?.let { station ->
        add(station.toWearSavedPlaceSurfaceState(text, label = text.get(R.string.wear_place_home)))
      }
    workStationId
      ?.takeIf { it != homeStationId }
      ?.let { stationId -> stations.firstOrNull { it.id == stationId } }
      ?.let { station ->
        add(station.toWearSavedPlaceSurfaceState(text, label = text.get(R.string.wear_place_work)))
      }
  }

private fun wearMonitoringCountdownText(remainingSeconds: Int): String = formatMonitoringCountdown(remainingSeconds)

private fun Station.toWearSavedPlaceSurfaceState(
  text: WearText,
  label: String,
): WearSavedPlaceSurfaceState =
  WearSavedPlaceSurfaceState(
    stationId = id,
    label = label,
    title = name,
    statusText = text.statusLabel(this),
    statusLevel = surfaceStatusLevel(),
    bikesAvailable = bikesAvailable,
    docksAvailable = slotsFree,
  )

/**
 * User-initiated refresh used by tile tap-to-refresh. Failures keep the cached snapshot, so
 * the tile still renders its explicit stale/empty state instead of fabricated availability.
 */
internal suspend fun refreshWearStationData(graph: com.gcaguilar.biciradar.core.SharedGraph) {
  try {
    kotlinx.coroutines.withTimeoutOrNull(TILE_REFRESH_TIMEOUT_MS) {
      graph.refreshStationDataIfNeeded.execute(forceRefresh = true)
    }
  } catch (cancellation: kotlinx.coroutines.CancellationException) {
    throw cancellation
  } catch (_: Exception) {
    // Keep the cached snapshot; the tile renders its explicit stale state.
  }
}

private const val TILE_REFRESH_TIMEOUT_MS = 8_000L
