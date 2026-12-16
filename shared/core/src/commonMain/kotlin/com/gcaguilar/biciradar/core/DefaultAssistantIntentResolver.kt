package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs

/**
 * Resolves assistant actions into structured, language-neutral [AssistantAnswer]s.
 * Wording and localisation belong to each platform (Swift string tables, Compose resources).
 */
class DefaultAssistantIntentResolver internal constructor(
  private val nowEpochMs: () -> Long,
) : AssistantIntentResolver {
  constructor() : this({ currentTimeMs() })

  override suspend fun resolve(
    action: AssistantAction,
    stationsState: StationsState,
    favoriteIds: Set<String>,
    searchRadiusMeters: Int,
  ): AssistantResolution =
    when (action) {
      AssistantAction.FavoriteStations -> {
        favoritesResolution(stationsState, favoriteIds)
      }

      AssistantAction.NearestStation -> {
        nearestResolution(
          stationsState = stationsState,
          selection = selectNearbyStation(stationsState.stations, searchRadiusMeters),
          requiresBikes = false,
          requiresSlots = false,
        )
      }

      AssistantAction.NearestStationWithBikes -> {
        nearestResolution(
          stationsState = stationsState,
          selection = selectNearbyStationWithBikes(stationsState.stations, searchRadiusMeters),
          requiresBikes = true,
          requiresSlots = false,
        )
      }

      AssistantAction.NearestStationWithSlots -> {
        nearestResolution(
          stationsState = stationsState,
          selection = selectNearbyStationWithSlots(stationsState.stations, searchRadiusMeters),
          requiresBikes = false,
          requiresSlots = true,
        )
      }

      is AssistantAction.RouteToStation -> {
        stationResolution(stationsState, action.stationId) { station, _ ->
          AssistantAnswer.RouteOpening(station.name)
        }
      }

      is AssistantAction.StationBikeCount -> {
        stationResolution(stationsState, action.stationId) { _, availability ->
          AssistantAnswer.Bikes(availability)
        }
      }

      is AssistantAction.StationSlotCount -> {
        stationResolution(stationsState, action.stationId) { _, availability ->
          AssistantAnswer.Slots(availability)
        }
      }

      is AssistantAction.StationStatus -> {
        stationResolution(stationsState, action.stationId) { _, availability ->
          AssistantAnswer.Status(availability)
        }
      }
    }

  private fun favoritesResolution(
    stationsState: StationsState,
    favoriteIds: Set<String>,
  ): AssistantResolution {
    if (favoriteIds.isEmpty()) return AssistantResolution(AssistantAnswer.NoFavorites)
    val names =
      stationsState.stations
        .filter { it.id in favoriteIds }
        .take(MAX_SPOKEN_FAVORITES)
        .map { it.name }
    return AssistantResolution(
      AssistantAnswer.Favorites(totalCount = favoriteIds.size, names = names),
    )
  }

  private fun stationResolution(
    stationsState: StationsState,
    stationId: String,
    build: (Station, AssistantAvailability) -> AssistantAnswer,
  ): AssistantResolution {
    val station = stationsState.stations.firstOrNull { it.id == stationId }
    return when {
      station != null -> {
        AssistantResolution(
          answer = build(station, assistantAvailabilityOf(station, stationsState, nowEpochMs())),
          highlightedStationId = station.id,
        )
      }

      stationsState.stations.isEmpty() -> {
        AssistantResolution(AssistantAnswer.DataUnavailable)
      }

      else -> {
        AssistantResolution(AssistantAnswer.StationNotFound)
      }
    }
  }

  private fun nearestResolution(
    stationsState: StationsState,
    selection: NearbyStationSelection,
    requiresBikes: Boolean,
    requiresSlots: Boolean,
  ): AssistantResolution {
    if (stationsState.stations.isEmpty()) return AssistantResolution(AssistantAnswer.DataUnavailable)
    // Without a real location the distances are measured from the city centre: do not pass them
    // off as "nearest to you".
    if (stationsState.userLocation == null) return AssistantResolution(AssistantAnswer.NoLocation)
    val station = selection.highlightedStation
    if (station == null) {
      return AssistantResolution(AssistantAnswer.NoNearest(requiresBikes, requiresSlots))
    }
    return AssistantResolution(
      answer =
        AssistantAnswer.Nearest(
          availability = assistantAvailabilityOf(station, stationsState, nowEpochMs()),
          requiresBikes = requiresBikes,
          requiresSlots = requiresSlots,
          outsideRadius = selection.usesFallback,
          radiusMeters = selection.radiusMeters,
        ),
      highlightedStationId = station.id,
    )
  }

  private companion object {
    const val MAX_SPOKEN_FAVORITES = 3
  }
}
