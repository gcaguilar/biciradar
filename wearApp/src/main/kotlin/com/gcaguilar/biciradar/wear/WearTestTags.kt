@file:Suppress("ktlint:standard:property-naming")

package com.gcaguilar.biciradar.wear

/**
 * Stable resource-id tags for the Wear OS Maestro smoke flow.
 *
 * They are intentionally independent from the UI language so the same flow runs on
 * every locale. The Wear root exposes them as Android resource ids through
 * `semantics { testTagsAsResourceId = true }`.
 */
internal object WearTestTags {
  const val Root = "wear_root"
  const val Dashboard = "wear_dashboard"
  const val Loading = "wear_loading"
  const val Error = "wear_error"
  const val Retry = "wear_retry"
  const val Refresh = "wear_refresh"
  const val FavoriteCard = "wear_favorite_card"
  const val MonitoringCard = "wear_monitoring_card"
  const val MonitorFavorite = "wear_monitor_favorite"
  const val StopMonitoring = "wear_stop_monitoring"
  const val TabNearby = "wear_tab_nearby"
  const val TabFavorites = "wear_tab_favorites"
  const val StationDetail = "wear_station_detail"
  const val StationName = "wear_station_name"
  const val StatBikes = "wear_stat_bikes"
  const val StatDocks = "wear_stat_docks"
  const val RouteOnWatch = "wear_route_on_watch"
  const val RouteOnPhone = "wear_route_on_phone"
  const val MonitorStation = "wear_monitor_station"
  const val FavoriteToggle = "wear_favorite_toggle"
  const val Back = "wear_back"

  fun stationRow(stationId: String): String = "wear_station_row_$stationId"

  fun savedPlace(stationId: String): String = "wear_saved_place_$stationId"
}
