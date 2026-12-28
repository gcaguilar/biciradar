package com.gcaguilar.biciradar.mobileui.experience

import com.gcaguilar.biciradar.core.compareAppVersionStrings
import com.gcaguilar.biciradar.core.normalizeAppVersionForCatalog
import com.gcaguilar.biciradar.mobile_ui.generated.resources.*
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import org.jetbrains.compose.resources.StringResource

data class ChangelogCatalogEntry(
  val titleKey: StringResource,
  val descriptionKey: StringResource,
)

data class ChangelogVersionSection(
  val versionName: String,
  val entries: List<ChangelogCatalogEntry>,
)

/**
 * Local catalog keyed by [com.gcaguilar.biciradar.core.PlatformBindings.appVersion] strings.
 * Add a block per shipped release that should show the "What's new" dialog once.
 */
object ChangelogCatalog {
  private val entriesByVersion: Map<String, List<ChangelogCatalogEntry>> =
    mapOf(
      "0.26.1" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogExpressiveDesignTitle,
            Res.string.changelogExpressiveDesignDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogMapFavoritesTitle,
            Res.string.changelogMapFavoritesDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogCitySyncFixTitle,
            Res.string.changelogCitySyncFixDescription,
          ),
        ),
      "0.26.0" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogPushSurfacesTitle,
            Res.string.changelogPushSurfacesDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogStartupRefreshTitle,
            Res.string.changelogStartupRefreshDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogWearReliabilityTitle,
            Res.string.changelogWearReliabilityDescription,
          ),
        ),
      "0.25.2" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogCityFeedsFixTitle,
            Res.string.changelogCityFeedsFixDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogQuietOnboardingTitle,
            Res.string.changelogQuietOnboardingDescription,
          ),
        ),
      "0.25.1" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogDesignRefreshTitle,
            Res.string.changelogDesignRefreshDescription,
          ),
        ),
      "0.25.0" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogAlertsUnifiedTitle,
            Res.string.changelogAlertsUnifiedDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogMapOtherFiltersTitle,
            Res.string.changelogMapOtherFiltersDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogNotificationsContextTitle,
            Res.string.changelogNotificationsContextDescription,
          ),
        ),
      "0.24.0" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogHourlyUsualTitle,
            Res.string.changelogHourlyUsualDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogAlertsHomeTitle,
            Res.string.changelogAlertsHomeDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogTripNoAccountTitle,
            Res.string.changelogTripNoAccountDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogAssistantTitle,
            Res.string.changelogAssistantDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogCleanupTitle,
            Res.string.changelogCleanupDescription,
          ),
        ),
      "0.23.4" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogWatchWidgetsTitle,
            Res.string.changelogWatchWidgetsDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogWatchRoutesTitle,
            Res.string.changelogWatchRoutesDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogMapFilterContrastTitle,
            Res.string.changelogMapFilterContrastDescription,
          ),
        ),
      "0.23.3" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogWatchMonitoringTitle,
            Res.string.changelogWatchMonitoringDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogMonitoringReliabilityTitle,
            Res.string.changelogMonitoringReliabilityDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogWatchRouteTitle,
            Res.string.changelogWatchRouteDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogFavoritesSyncTitle,
            Res.string.changelogFavoritesSyncDescription,
          ),
        ),
      "0.23.1" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogAccountDeletionTitle,
            Res.string.changelogAccountDeletionDescription,
          ),
        ),
      "0.23.0" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogTripFlowTitle,
            Res.string.changelogTripFlowDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogRoutinesMonitoringTitle,
            Res.string.changelogRoutinesMonitoringDescription,
          ),
        ),
      "0.22.21" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogAccountLoginFixTitle,
            Res.string.changelogAccountLoginFixDescription,
          ),
        ),
      "0.22.20" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogAccountLoginFixTitle,
            Res.string.changelogAccountLoginFixDescription,
          ),
        ),
      "0.22.19" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogAccountRoutinesTitle,
            Res.string.changelogAccountRoutinesDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogPushAlertsTitle,
            Res.string.changelogPushAlertsDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogTripDestinationsTitle,
            Res.string.changelogTripDestinationsDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogPlatformUpdateTitle,
            Res.string.changelogPlatformUpdateDescription,
          ),
        ),
      "0.22.18" to
        listOf(
          ChangelogCatalogEntry(Res.string.changelogNearbyFiltersTitle, Res.string.changelogNearbyFiltersDescription),
          ChangelogCatalogEntry(Res.string.changelogTripModeTitle, Res.string.changelogTripModeDescription),
          ChangelogCatalogEntry(
            Res.string.changelogHomeQuickActionsTitle,
            Res.string.changelogHomeQuickActionsDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogReliabilityPolishTitle,
            Res.string.changelogReliabilityPolishDescription,
          ),
        ),
      "0.18.1" to
        listOf(
          ChangelogCatalogEntry(Res.string.changelogUiImprovementsTitle, Res.string.changelogUiImprovementsDescription),
          ChangelogCatalogEntry(
            Res.string.changelogPerformanceImprovementsTitle,
            Res.string.changelogPerformanceImprovementsDescription,
          ),
          ChangelogCatalogEntry(Res.string.changelogLocalCacheTitle, Res.string.changelogLocalCacheDescription),
          ChangelogCatalogEntry(Res.string.changelogDataSourcesTitle, Res.string.changelogDataSourcesDescription),
        ),
      "0.19.0" to
        listOf(
          ChangelogCatalogEntry(Res.string.changelogUiImprovementsTitle, Res.string.changelogUiImprovementsDescription),
          ChangelogCatalogEntry(
            Res.string.changelogPerformanceImprovementsTitle,
            Res.string.changelogPerformanceImprovementsDescription,
          ),
          ChangelogCatalogEntry(Res.string.changelogLocalCacheTitle, Res.string.changelogLocalCacheDescription),
          ChangelogCatalogEntry(Res.string.changelogDataSourcesTitle, Res.string.changelogDataSourcesDescription),
          ChangelogCatalogEntry(
            Res.string.changelogSavedPlaceAlertsTitle,
            Res.string.changelogSavedPlaceAlertsDescription,
          ),
        ),
      "0.21.0" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogSavedPlaceAlertsTitle,
            Res.string.changelogSavedPlaceAlertsDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogEnvironmentalLayersTitle,
            Res.string.changelogEnvironmentalLayersDescription,
          ),
          ChangelogCatalogEntry(Res.string.changelogDistanceKmTitle, Res.string.changelogDistanceKmDescription),
        ),
      "0.21.1" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogOnboardingAccessTitle,
            Res.string.changelogOnboardingAccessDescription,
          ),
          ChangelogCatalogEntry(Res.string.changelogCitySearchTitle, Res.string.changelogCitySearchDescription),
          ChangelogCatalogEntry(Res.string.changelogAndroidReviewTitle, Res.string.changelogAndroidReviewDescription),
        ),
      "0.22.2" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogFavoritesRedesignTitle,
            Res.string.changelogFavoritesRedesignDescription,
          ),
          ChangelogCatalogEntry(Res.string.changelogStabilityFixesTitle, Res.string.changelogStabilityFixesDescription),
        ),
      "0.22.9" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogNearbyScrollTitle,
            Res.string.changelogNearbyScrollDescription,
          ),
          ChangelogCatalogEntry(
            Res.string.changelogFeedbackFavoritesTitle,
            Res.string.changelogFeedbackFavoritesDescription,
          ),
        ),
      "0.22.17" to
        listOf(
          ChangelogCatalogEntry(
            Res.string.changelogPerformanceReliabilityTitle,
            Res.string.changelogPerformanceReliabilityDescription,
          ),
        ),
    )

  fun catalogVersionSet(): Set<String> = entriesByVersion.keys

  fun entriesFor(versionName: String): List<ChangelogCatalogEntry> = entriesByVersion[versionName].orEmpty()

  fun latestVersionAtOrBefore(versionName: String): String? {
    val normalizedVersion = normalizeAppVersionForCatalog(versionName) ?: return null
    return entriesByVersion.keys
      .filter { compareAppVersionStrings(it, normalizedVersion) <= 0 }
      .maxWithOrNull { a, b -> compareAppVersionStrings(a, b) }
  }

  fun history(): List<ChangelogVersionSection> =
    entriesByVersion.keys
      .sortedWith { a, b -> compareAppVersionStrings(b, a) }
      .map { versionName ->
        ChangelogVersionSection(
          versionName = versionName,
          entries = entriesFor(versionName),
        )
      }
}
