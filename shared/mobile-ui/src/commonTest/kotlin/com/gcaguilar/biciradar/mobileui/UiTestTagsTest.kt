package com.gcaguilar.biciradar.mobileui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UiTestTagsTest {
  @Test
  fun `onboarding and shell tags remain stable snake case`() {
    assertEquals("onboarding_skip", BiziTestTags.OnboardingSkip)
    assertEquals("onboarding_continue", BiziTestTags.OnboardingContinue)
    assertEquals("onboarding_allow", BiziTestTags.OnboardingAllow)
    assertEquals("onboarding_later", BiziTestTags.OnboardingLater)
    assertEquals("onboarding_finish", BiziTestTags.OnboardingFinish)
    assertEquals("favorites_alerts_button", BiziTestTags.FavoritesAlertsButton)
    assertEquals("alert_threshold_decrease", BiziTestTags.AlertThresholdDecrease)
    assertEquals("alert_threshold_increase", BiziTestTags.AlertThresholdIncrease)
    assertEquals("alert_threshold_value", BiziTestTags.AlertThresholdValue)
    assertEquals("alert_editor_save", BiziTestTags.AlertEditorSave)
    assertEquals("map_recenter", BiziTestTags.MapRecenter)
    assertEquals("map_environmental_details", BiziTestTags.MapEnvironmentalDetails)
    assertEquals("nearby_location_banner", BiziTestTags.NearbyLocationBanner)
    assertEquals("nearby_location_banner_allow", BiziTestTags.NearbyLocationBannerAllow)
    assertEquals("nearby_location_banner_settings", BiziTestTags.NearbyLocationBannerSettings)
  }

  @Test
  fun `profile account tags remain stable snake case`() {
    assertEquals("profile_account_section", BiziTestTags.ProfileAccountSection)
    assertEquals("profile_account_sign_in", BiziTestTags.ProfileAccountSignIn)
    assertEquals("profile_account_sign_out", BiziTestTags.ProfileAccountSignOut)
    assertEquals("profile_account_delete", BiziTestTags.ProfileAccountDelete)
    assertEquals("profile_permissions_section", BiziTestTags.ProfilePermissionsSection)
    assertEquals("profile_permission_location_status", BiziTestTags.ProfileLocationPermissionStatus)
    assertEquals(
      "profile_permission_notifications_status",
      BiziTestTags.ProfileNotificationsPermissionStatus,
    )
    assertEquals("profile_open_settings", BiziTestTags.ProfileOpenSettings)
    assertEquals("profile_about_section", BiziTestTags.ProfileAboutSection)
    assertEquals("profile_app_version", BiziTestTags.ProfileAppVersion)
    assertEquals("profile_account_mode", BiziTestTags.ProfileAccountMode)
  }

  @Test
  fun `tab tags match the native iOS accessibility identifiers`() {
    assertEquals(
      listOf("tab_nearby", "tab_map", "tab_favorites", "tab_trip", "tab_settings"),
      listOf(
        BiziTestTags.TabNearby,
        BiziTestTags.TabMap,
        BiziTestTags.TabFavorites,
        BiziTestTags.TabTrip,
        BiziTestTags.TabSettings,
      ),
    )
  }

  @Test
  fun `station tags include the station identifier`() {
    assertEquals("station_row_48", BiziTestTags.stationRow("48"))
    assertEquals("station_route_48", BiziTestTags.stationRoute("48"))
    assertEquals("station_favorite_48", BiziTestTags.stationFavorite("48"))
    assertEquals("station_alert_bell_48", BiziTestTags.stationAlertBell("48"))
    assertEquals("station_alert_home", BiziTestTags.stationAlert("home"))
    assertEquals("station_assign_home_48", BiziTestTags.stationAssignRole("48", "home"))
    assertEquals("station_search_result_48", BiziTestTags.stationSearchResult("48"))
  }

  @Test
  fun `filter and routine tags are unique and stable`() {
    assertEquals("map_filter_BIKES_AND_SLOTS", BiziTestTags.mapFilter(MapFilter.BIKES_AND_SLOTS.name))
    assertEquals("routine_day_monday", BiziTestTags.routineDay("MONDAY"))
    assertEquals("routine_remove_step_step-1", BiziTestTags.routineRemoveStep("step-1"))
    assertEquals("saved_place_home_route", BiziTestTags.savedPlaceAction("home", "route"))
  }

  @Test
  fun `generated tags do not contain whitespace`() {
    val tags =
      listOf(
        BiziTestTags.stationRow("station-1"),
        BiziTestTags.mapFilter(MapFilter.AIR_QUALITY.name),
        BiziTestTags.routineDay("MONDAY"),
        BiziTestTags.savedPlaceAction("custom-category", "clear"),
      )

    assertTrue(tags.all { it.isNotBlank() && !it.contains(Regex("\\s")) })
  }
}
