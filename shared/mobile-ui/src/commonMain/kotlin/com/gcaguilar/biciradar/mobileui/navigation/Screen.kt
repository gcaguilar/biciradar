package com.gcaguilar.biciradar.mobileui.navigation

import kotlinx.serialization.Serializable

sealed class Screen {
  /**
   * Human-readable title for this route. Used by native iOS navigation (SwiftUI
   * NavigationStack/TabView) to render nav bar titles and tab labels without calling
   * back into Kotlin. Purely additive: unused on Android and on the current
   * fully-Compose-driven iOS navigation shell.
   */
  open val title: String? get() = null

  open val subtitle: String? get() = null

  @Serializable
  data object Nearby : Screen()

  @Serializable
  data object Map : Screen()

  @Serializable
  data object Favorites : Screen()

  @Serializable
  data object FavoritesSearch : Screen()

  @Serializable
  data class Trip(
    val prefilledQuery: String? = null,
  ) : Screen()

  @Serializable
  data object TripDestinationSearch : Screen()

  @Serializable
  data class TripMapPicker(
    val mode: String,
  ) : Screen()

  /** The alerts list (alerts and routines). With [stationId] that station's alerts are listed first. */
  @Serializable
  data class Routines(
    val stationId: String? = null,
    val stationName: String? = null,
  ) : Screen()

  @Serializable
  data class RoutineEditor(
    val routineId: String? = null,
    /** When set (and [routineId] is null), pre-fills a new routine with this station as an ARRIVAL step. */
    val prefillStationId: String? = null,
    val prefillStationName: String? = null,
    /** Edits this existing alert instead of a routine (the editor then starts in "Always"). */
    val alertRuleId: String? = null,
    /** A new aviso opened from a station starts in "Always" (an alert) instead of a schedule. */
    val startAlways: Boolean = false,
  ) : Screen()

  @Serializable
  data object Profile : Screen()

  @Serializable
  data object Shortcuts : Screen()

  @Serializable
  data object SavedPlaceAlerts : Screen()

  @Serializable
  data class StationDetail(
    val stationId: String,
  ) : Screen()

  @Serializable
  data object CitySelection : Screen()
}

/** Opens the unified aviso editor for a station: a new alert, or [ruleId] to edit one. */
internal fun alertEditorScreen(
  stationId: String,
  stationName: String,
  ruleId: String?,
): Screen.RoutineEditor =
  Screen.RoutineEditor(
    prefillStationId = stationId.takeIf { ruleId == null },
    prefillStationName = stationName.takeIf { ruleId == null },
    alertRuleId = ruleId,
    startAlways = true,
  )

object DeepLinks {
  const val BASE_URI = "biciradar://"
  const val HOME_URI = "${BASE_URI}home"
  const val MAP_URI = "${BASE_URI}map"
  const val FAVORITES_URI = "${BASE_URI}favorites"
  const val SAVED_PLACE_ALERTS_URI = "${BASE_URI}alerts"

  fun stationDetail(stationId: String) = "${BASE_URI}station/$stationId"

  fun monitor(stationId: String) = "${BASE_URI}monitor/$stationId"

  fun city(cityId: String) = "${BASE_URI}city/$cityId"
}
