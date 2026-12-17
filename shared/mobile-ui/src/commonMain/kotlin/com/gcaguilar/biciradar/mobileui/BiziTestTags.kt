@file:Suppress("ktlint:standard:property-naming")

package com.gcaguilar.biciradar.mobileui

/**
 * Stable snake_case test tags shared by Compose UI tests, Maestro flows and the
 * Swift native tab bar. Keep values ASCII and stable across locales.
 */
internal object BiziTestTags {
  const val OnboardingSkip = "onboarding_skip"
  const val OnboardingContinue = "onboarding_continue"
  const val OnboardingAllow = "onboarding_allow"
  const val OnboardingLater = "onboarding_later"
  const val OnboardingFinish = "onboarding_finish"

  const val FavoritesAlertsButton = "favorites_alerts_button"
  const val NearbyAlertsBell = "nearby_alerts_bell"
  const val HomeWorkSuggestionCard = "home_work_suggestion_card"
  const val HomeWorkSuggestionAccept = "home_work_suggestion_accept"
  const val HomeWorkSuggestionDismiss = "home_work_suggestion_dismiss"
  const val StationSaveToggle = "station_save_toggle"
  const val StationAlertBell = "station_alert_bell"
  const val StationAlertsCard = "station_alerts_card"
  const val StationAlertAdd = "station_alert_add"
  const val AlertKindBikes = "alert_kind_bikes"
  const val AlertKindDocks = "alert_kind_docks"
  const val AlertWhenAlways = "alert_when_always"
  const val AlertWhenSchedule = "alert_when_schedule"
  const val AlertModeZero = "alert_mode_zero"
  const val AlertModeAtLeast = "alert_mode_at_least"
  const val AlertScheduleSummary = "alert_schedule_summary"
  const val StationAlertsMarker = "station_alerts_marker"
  const val AlertThresholdDecrease = "alert_threshold_decrease"
  const val AlertThresholdIncrease = "alert_threshold_increase"
  const val AlertThresholdValue = "alert_threshold_value"
  const val AlertEditorSave = "alert_editor_save"
  const val AlertEditorRemove = "alert_editor_remove"
  const val AlertAccessPrompt = "alert_access_prompt"
  const val AlertAccessSignIn = "alert_access_sign_in"
  const val AlertPausedLabel = "alert_paused_label"

  const val NearbyLocationBanner = "nearby_location_banner"
  const val NearbyLocationBannerAllow = "nearby_location_banner_allow"
  const val NearbyLocationBannerSettings = "nearby_location_banner_settings"

  const val MapRecenter = "map_recenter"

  const val TabNearby = "tab_nearby"
  const val TabMap = "tab_map"
  const val TabFavorites = "tab_favorites"
  const val TabTrip = "tab_trip"
  const val TabSettings = "tab_settings"

  const val StationHomeToggle = "station_home_toggle"
  const val StationWorkToggle = "station_work_toggle"

  const val StationSheetRoute = "station_sheet_route"
  const val StationSheetSave = "station_sheet_save"
  const val StationSheetDetails = "station_sheet_details"

  const val SavedPlaceHomeCard = "saved_place_home"
  const val SavedPlaceWorkCard = "saved_place_work"

  const val ProfileAccountSection = "profile_account_section"
  const val ProfileAccountSignIn = "profile_account_sign_in"
  const val ProfileAccountSignOut = "profile_account_sign_out"
  const val ProfileAccountDelete = "profile_account_delete"
  const val ProfilePermissionsSection = "profile_permissions_section"
  const val ProfileLocationPermissionStatus = "profile_permission_location_status"
  const val ProfileNotificationsPermissionStatus = "profile_permission_notifications_status"
  const val ProfileOpenSettings = "profile_open_settings"
  const val ProfileAboutSection = "profile_about_section"
  const val ProfileAppVersion = "profile_app_version"
  const val ProfileAccountMode = "profile_account_mode"
  const val ProfileShortcutsAction = "profile_shortcuts_action"
  const val ProfileRoutinesAction = "profile_routines_action"
  const val ProfileAlertsAction = "profile_alerts_action"
  const val ProfileAlertsRoutinesSection = "profile_alerts_routines_section"
  const val ProfileClearUsageData = "profile_clear_usage_data"
  const val ProfileClearUsageConfirm = "profile_clear_usage_confirm"
  const val ProfileChangelogAction = "profile_changelog_action"
  const val ProfileDataSourceCard = "profile_data_source_card"

  const val RoutineAddStation = "routine_add_station"
  const val RoutineSaveTop = "routine_save_top"
  const val RoutineSaveBottom = "routine_save_bottom"
  const val MapFilterOthers = "map_filter_others"
  const val MapFilterOthersSheet = "map_filter_others_sheet"

  fun stationRow(stationId: String): String = "station_row_$stationId"

  fun stationAlert(role: String): String = "station_alert_$role"

  fun stationAlertRow(ruleId: String): String = "station_alert_row_$ruleId"

  fun stationAlertBell(stationId: String): String = "${StationAlertBell}_$stationId"

  fun mapFilter(filterName: String): String = "map_filter_$filterName"

  fun mapFilterSheetOption(filterName: String): String = "map_filter_sheet_$filterName"

  fun stationRoute(stationId: String): String = "station_route_$stationId"

  fun stationFavorite(stationId: String): String = "station_favorite_$stationId"

  fun stationAssignRole(
    stationId: String,
    role: String,
  ): String = "station_assign_${role}_$stationId"

  fun stationSearchResult(stationId: String): String = "station_search_result_$stationId"

  fun stationSearchCategory(stationId: String): String = "station_search_category_$stationId"

  fun savedPlaceAction(
    key: String,
    action: String,
  ): String = "saved_place_${key}_$action"

  fun routineDay(dayName: String): String = "routine_day_${dayName.lowercase()}"

  fun routineStepDuration(stepId: String): String = "routine_step_duration_$stepId"

  fun routineStepKind(stepId: String): String = "routine_step_kind_$stepId"

  fun routineRemoveStep(stepId: String): String = "routine_remove_step_$stepId"
}
