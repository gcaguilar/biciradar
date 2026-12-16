package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.DataFreshness
import com.gcaguilar.biciradar.core.FavoriteCategoryIds
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.findSavedPlaceAlertRule
import com.gcaguilar.biciradar.core.formatDistance
import com.gcaguilar.biciradar.core.geo.currentLocalTimeSnapshot
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.assignSearchResult
import com.gcaguilar.biciradar.mobile_ui.generated.resources.bikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.create
import com.gcaguilar.biciradar.mobile_ui.generated.resources.currentSearchAssignmentHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.delete
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favorite
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favorites
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertActive
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesAlertInactive
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesCustomCategoriesTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesCustomCategoryPlaceholder
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesDistanceFromYou
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesEmptyDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesEmptyTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesManyFavoritesCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesManyStationsCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesNoFavoritesCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesNoStationsCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesOneFavoriteCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesOneStationCount
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesOtherSection
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesPinnedSection
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesQuickAccessTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSubtitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.home
import com.gcaguilar.biciradar.mobile_ui.generated.resources.myStations
import com.gcaguilar.biciradar.mobile_ui.generated.resources.remove
import com.gcaguilar.biciradar.mobile_ui.generated.resources.route
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsBellFor
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceNotSet
import com.gcaguilar.biciradar.mobile_ui.generated.resources.slots
import com.gcaguilar.biciradar.mobile_ui.generated.resources.useSearchToAssignStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.work
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.DataFreshnessBanner
import com.gcaguilar.biciradar.mobileui.LocalBiziCardShape
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.SavedPlaceAlertEditorSheet
import com.gcaguilar.biciradar.mobileui.StationExpectation
import com.gcaguilar.biciradar.mobileui.biziCardBorder
import com.gcaguilar.biciradar.mobileui.biziCardColors
import com.gcaguilar.biciradar.mobileui.biziCardElevation
import com.gcaguilar.biciradar.mobileui.components.EmptyStatePlaceholder
import com.gcaguilar.biciradar.mobileui.components.cards.BiziSectionCard
import com.gcaguilar.biciradar.mobileui.components.favorites.AvailabilityStatCell
import com.gcaguilar.biciradar.mobileui.components.favorites.FavoriteDismissBackground
import com.gcaguilar.biciradar.mobileui.components.favorites.HomeWorkSuggestionCard
import com.gcaguilar.biciradar.mobileui.components.favorites.LiveStatusDot
import com.gcaguilar.biciradar.mobileui.components.favorites.SectionHeader
import com.gcaguilar.biciradar.mobileui.components.favorites.SectionPill
import com.gcaguilar.biciradar.mobileui.components.favorites.StatusPill
import com.gcaguilar.biciradar.mobileui.components.station.OutlineActionPill
import com.gcaguilar.biciradar.mobileui.components.station.StationExpectationLine
import com.gcaguilar.biciradar.mobileui.components.station.StationRow
import com.gcaguilar.biciradar.mobileui.favoriteCategoryLabel
import com.gcaguilar.biciradar.mobileui.layout.BiziStationGridMinCellWidth
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.routeIcon
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertConditionLabel
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertPausedLabel
import com.gcaguilar.biciradar.mobileui.stationExpectation
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.usecases.isSavedPlaceAlertPaused
import com.gcaguilar.biciradar.mobileui.viewmodel.FavoritesUiState
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FavoritesScreen(
  state: FavoritesUiState,
  mobilePlatform: MobileUiPlatform,
  onOpenAssistant: () -> Unit,
  onSearchQueryChange: (String) -> Unit,
  onStationSelected: (Station) -> Unit,
  onAssignHomeStation: (Station) -> Unit,
  onAssignWorkStation: (Station) -> Unit,
  onClearHomeStation: () -> Unit,
  onClearWorkStation: () -> Unit,
  onRemoveFavorite: (Station) -> Unit,
  onQuickRoute: (Station) -> Unit,
  onRefreshStations: () -> Unit,
  onOpenSavedPlaceAlerts: () -> Unit,
  onOpenSearch: () -> Unit,
  paddingValues: PaddingValues,
  onCreateCustomCategory: (String) -> Unit,
  onNewCategoryNameChange: (String) -> Unit,
  onAssignCandidateToCategory: (String) -> Unit,
  onRemoveCustomCategory: (String) -> Unit,
  onClearCategoryAssignment: (String) -> Unit,
  onUpsertSavedPlaceAlert: ((SavedPlaceAlertTarget, SavedPlaceAlertCondition) -> Unit)?,
  onRemoveSavedPlaceAlertForTarget: ((SavedPlaceAlertTarget) -> Unit)?,
  onSignIn: () -> Unit,
  alertsLoginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
  onSignInDismissed: () -> Unit = {},
  onAcceptHomeWorkSuggestion: () -> Unit = {},
  onDismissHomeWorkSuggestion: () -> Unit = {},
) {
  val allStations = state.allStations
  val stations = state.favoriteStations
  val homeStation = state.homeStation
  val workStation = state.workStation
  val searchQuery = state.searchQuery
  val assignmentCandidate = state.assignmentCandidate
  val dataFreshness = state.dataFreshness
  val lastUpdatedEpoch = state.lastUpdatedEpoch
  val stationsLoading = state.stationsLoading
  val savedPlaceAlertsCityId = state.savedPlaceAlertsCityId
  val savedPlaceAlertRules = state.savedPlaceAlertRules
  val categories = state.categories
  val stationCategory = state.stationCategory
  val routeIcon = state.tripMode.routeIcon()
  var alertEditor by remember { mutableStateOf<Pair<SavedPlaceAlertTarget, SavedPlaceAlertRule?>?>(null) }
  val newCategoryName = state.newCategoryName
  val colors = LocalBiziColors.current
  val customCategories =
    remember(categories) {
      categories.filterNot {
        it.id in
          setOf(FavoriteCategoryIds.FAVORITE, FavoriteCategoryIds.HOME, FavoriteCategoryIds.WORK)
      }
    }
  val assignedCustomStations =
    remember(customCategories, stationCategory, allStations) {
      customCategories.mapNotNull { category ->
        val assignedStationId = stationCategory.entries.firstOrNull { it.value == category.id }?.key
        allStations.find { it.id == assignedStationId }
      }
    }
  val pinnedCount = listOfNotNull(homeStation, workStation).size + assignedCustomStations.size
  val alertsAccess = state.savedPlaceAlertsAccess
  val alertsPausedLabel = savedPlaceAlertPausedLabel(alertsAccess)
  // Paused alerts are not delivered, so they do not count as active in the badge.
  val activeAlertCount = savedPlaceAlertRules.count { it.isEnabled && !isSavedPlaceAlertPaused(it, alertsAccess) }
  val homeLabel = stringResource(Res.string.home)
  val workLabel = stringResource(Res.string.work)
  val favoriteLabel = stringResource(Res.string.favorite)
  val pageTitle =
    if (mobilePlatform == MobileUiPlatform.IOS) {
      stringResource(Res.string.favorites)
    } else {
      stringResource(Res.string.myStations)
    }
  val currentAlertEditor = alertEditor
  if (onUpsertSavedPlaceAlert != null && onRemoveSavedPlaceAlertForTarget != null && currentAlertEditor != null) {
    val (target, rule) = currentAlertEditor
    SavedPlaceAlertEditorSheet(
      target = target,
      existingRule = rule,
      access = alertsAccess,
      onSignIn = onSignIn,
      loginState = alertsLoginState,
      onSignInDismissed = onSignInDismissed,
      onDismiss = { alertEditor = null },
      onSave = { cond ->
        onUpsertSavedPlaceAlert(target, cond)
        alertEditor = null
      },
      onRemove = {
        onRemoveSavedPlaceAlertForTarget(target)
        alertEditor = null
      },
    )
  }
  Box(
    modifier =
      Modifier
        .fillMaxSize()
        .padding(paddingValues)
        .background(pageBackgroundColor(mobilePlatform)),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyVerticalGrid(
      columns = GridCells.Adaptive(minSize = BiziStationGridMinCellWidth),
      modifier =
        if (mobilePlatform ==
          MobileUiPlatform.Desktop
        ) {
          Modifier.fillMaxWidth()
        } else {
          Modifier.responsivePageWidth()
        },
      contentPadding = PaddingValues(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item(span = { GridItemSpan(maxLineSpan) }) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top,
        ) {
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(
              text = stringResource(Res.string.favoritesQuickAccessTitle),
              style = MaterialTheme.typography.bodySmall,
              color = colors.muted,
            )
            Text(
              text = pageTitle,
              style = MaterialTheme.typography.headlineSmall,
              fontWeight = FontWeight.Bold,
            )
            Text(
              text = stringResource(Res.string.favoritesSubtitle),
              style = MaterialTheme.typography.bodyMedium,
              color = colors.muted,
            )
          }
          Spacer(Modifier.width(12.dp))
          BadgedBox(
            badge = {
              if (activeAlertCount > 0) {
                Badge(containerColor = colors.red, contentColor = colors.onAccent) {
                  Text(activeAlertCount.toString())
                }
              }
            },
          ) {
            Surface(
              onClick = onOpenSavedPlaceAlerts,
              modifier = Modifier.testTag(BiziTestTags.FavoritesAlertsButton),
              shape = MaterialTheme.shapes.large,
              color = colors.surface,
              border = if (mobilePlatform == MobileUiPlatform.IOS) BorderStroke(1.dp, colors.panel) else null,
            ) {
              Icon(
                imageVector = Icons.Filled.Notifications,
                contentDescription = stringResource(Res.string.savedPlaceAlertsTitle),
                tint = colors.red,
                modifier = Modifier.padding(12.dp),
              )
            }
          }
        }
      }
      state.homeWorkSuggestion?.let { suggestion ->
        item(span = { GridItemSpan(maxLineSpan) }, key = "home_work_suggestion") {
          HomeWorkSuggestionCard(
            suggestion = suggestion,
            onAccept = onAcceptHomeWorkSuggestion,
            onDismiss = onDismissHomeWorkSuggestion,
          )
        }
      }
      item(span = { GridItemSpan(maxLineSpan) }) {
        FavoritesSearchLauncher(
          mobilePlatform = mobilePlatform,
          value = searchQuery,
          label = stringResource(Res.string.favoritesSearchStation),
          onClick = onOpenSearch,
        )
      }
      item(span = { GridItemSpan(maxLineSpan) }) {
        DataFreshnessBanner(
          freshness = dataFreshness,
          lastUpdatedEpoch = lastUpdatedEpoch,
          loading = stationsLoading,
          onRefresh = onRefreshStations,
        )
      }
      item(span = { GridItemSpan(maxLineSpan) }) {
        SectionHeader(
          title = stringResource(Res.string.favoritesPinnedSection),
          countLabel = countLabelForPinned(pinnedCount),
        )
      }
      item(span = { GridItemSpan(maxLineSpan) }) {
        val rule =
          homeStation?.let { station ->
            findSavedPlaceAlertRule(
              savedPlaceAlertRules,
              SavedPlaceAlertTarget.CategoryStation(
                stationId = station.id,
                cityId = savedPlaceAlertsCityId,
                stationName = station.name,
                categoryId = FavoriteCategoryIds.HOME,
                categoryLabel = homeLabel,
              ),
            )
          }
        val homeSavedPlaceAlertLabel = rule?.let { savedPlaceAlertConditionLabel(it.condition) }
        val workRule =
          workStation?.let { station ->
            findSavedPlaceAlertRule(
              savedPlaceAlertRules,
              SavedPlaceAlertTarget.CategoryStation(
                stationId = station.id,
                cityId = savedPlaceAlertsCityId,
                stationName = station.name,
                categoryId = FavoriteCategoryIds.WORK,
                categoryLabel = workLabel,
              ),
            )
          }
        val workSavedPlaceAlertLabel = workRule?.let { savedPlaceAlertConditionLabel(it.condition) }

        // Only with live data: an expectation next to stale numbers would look like current availability.
        val now = currentLocalTimeSnapshot()
        val showExpectation = state.supportsUsagePatterns && dataFreshness == DataFreshness.Fresh && !stationsLoading
        val homeExpectation =
          homeStation
            ?.takeIf { showExpectation }
            ?.let { s -> state.patterns[s.id]?.let { stationExpectation(s, it, now.hour, now.isWeekend) } }
        val workExpectation =
          workStation
            ?.takeIf { showExpectation }
            ?.let { s -> state.patterns[s.id]?.let { stationExpectation(s, it, now.hour, now.isWeekend) } }

        // Tarjetas fijadas (Casa, Trabajo y categorías custom) en una grilla de dos columnas.
        val pinnedCards: List<@Composable () -> Unit> =
          buildList {
            add {
              SavedPlaceCard(
                mobilePlatform = mobilePlatform,
                title = stringResource(Res.string.home),
                testTagKey = BiziTestTags.SavedPlaceHomeCard,
                station = homeStation,
                expectation = homeExpectation,
                assignmentCandidate = assignmentCandidate,
                onAssignCandidate = onAssignHomeStation,
                onClear = onClearHomeStation,
                onOpenStationDetails = onStationSelected,
                onQuickRoute = onQuickRoute,
                routeIcon = routeIcon,
                onSavedPlaceAlertClick =
                  run {
                    val s = homeStation
                    if (s != null && onUpsertSavedPlaceAlert != null) {
                      {
                        val t =
                          SavedPlaceAlertTarget.CategoryStation(
                            stationId = s.id,
                            cityId = savedPlaceAlertsCityId,
                            stationName = s.name,
                            categoryId = FavoriteCategoryIds.HOME,
                            categoryLabel = homeLabel,
                          )
                        alertEditor = t to findSavedPlaceAlertRule(savedPlaceAlertRules, t)
                      }
                    } else {
                      null
                    }
                  },
                savedPlaceAlertLabel = homeSavedPlaceAlertLabel,
                savedPlaceAlertPausedLabel = alertsPausedLabel,
                savedPlaceAlertActive =
                  homeStation?.let { s ->
                    findSavedPlaceAlertRule(
                      savedPlaceAlertRules,
                      SavedPlaceAlertTarget.CategoryStation(
                        stationId = s.id,
                        cityId = savedPlaceAlertsCityId,
                        stationName = s.name,
                        categoryId = FavoriteCategoryIds.HOME,
                        categoryLabel = homeLabel,
                      ),
                    ) != null
                  } == true,
              )
            }
            add {
              SavedPlaceCard(
                mobilePlatform = mobilePlatform,
                title = stringResource(Res.string.work),
                testTagKey = BiziTestTags.SavedPlaceWorkCard,
                station = workStation,
                expectation = workExpectation,
                assignmentCandidate = assignmentCandidate,
                onAssignCandidate = onAssignWorkStation,
                onClear = onClearWorkStation,
                onOpenStationDetails = onStationSelected,
                onQuickRoute = onQuickRoute,
                routeIcon = routeIcon,
                onSavedPlaceAlertClick =
                  run {
                    val s = workStation
                    if (s != null && onUpsertSavedPlaceAlert != null) {
                      {
                        val t =
                          SavedPlaceAlertTarget.CategoryStation(
                            stationId = s.id,
                            cityId = savedPlaceAlertsCityId,
                            stationName = s.name,
                            categoryId = FavoriteCategoryIds.WORK,
                            categoryLabel = workLabel,
                          )
                        alertEditor = t to findSavedPlaceAlertRule(savedPlaceAlertRules, t)
                      }
                    } else {
                      null
                    }
                  },
                savedPlaceAlertLabel = workSavedPlaceAlertLabel,
                savedPlaceAlertPausedLabel = alertsPausedLabel,
                savedPlaceAlertActive =
                  workStation?.let { s ->
                    findSavedPlaceAlertRule(
                      savedPlaceAlertRules,
                      SavedPlaceAlertTarget.CategoryStation(
                        stationId = s.id,
                        cityId = savedPlaceAlertsCityId,
                        stationName = s.name,
                        categoryId = FavoriteCategoryIds.WORK,
                        categoryLabel = workLabel,
                      ),
                    ) != null
                  } == true,
              )
            }
            customCategories.forEach { category ->
              val assignedStationId = stationCategory.entries.firstOrNull { it.value == category.id }?.key
              val assignedStation = allStations.find { it.id == assignedStationId }
              val categoryRule =
                assignedStation?.let { station ->
                  findSavedPlaceAlertRule(
                    savedPlaceAlertRules,
                    SavedPlaceAlertTarget.CategoryStation(
                      stationId = station.id,
                      cityId = savedPlaceAlertsCityId,
                      stationName = station.name,
                      categoryId = category.id,
                      categoryLabel = favoriteCategoryLabel(category, homeLabel, workLabel, favoriteLabel),
                    ),
                  )
                }
              val categorySavedPlaceAlertLabel = categoryRule?.let { savedPlaceAlertConditionLabel(it.condition) }
              add {
                SavedPlaceCard(
                  mobilePlatform = mobilePlatform,
                  title = favoriteCategoryLabel(category, homeLabel, workLabel, favoriteLabel),
                  testTagKey = "custom_${category.id}",
                  station = assignedStation,
                  assignmentCandidate = assignmentCandidate,
                  onAssignCandidate = { onAssignCandidateToCategory(category.id) },
                  onClear = { onClearCategoryAssignment(category.id) },
                  onOpenStationDetails = onStationSelected,
                  onQuickRoute = onQuickRoute,
                  routeIcon = routeIcon,
                  onSavedPlaceAlertClick =
                    run {
                      val s = assignedStation
                      if (s != null && onUpsertSavedPlaceAlert != null) {
                        {
                          val t =
                            SavedPlaceAlertTarget.CategoryStation(
                              stationId = s.id,
                              cityId = savedPlaceAlertsCityId,
                              stationName = s.name,
                              categoryId = category.id,
                              categoryLabel = favoriteCategoryLabel(category, homeLabel, workLabel, favoriteLabel),
                            )
                          alertEditor = t to findSavedPlaceAlertRule(savedPlaceAlertRules, t)
                        }
                      } else {
                        null
                      }
                    },
                  savedPlaceAlertLabel = categorySavedPlaceAlertLabel,
                  savedPlaceAlertPausedLabel = alertsPausedLabel,
                  savedPlaceAlertActive =
                    assignedStation?.let { s ->
                      findSavedPlaceAlertRule(
                        savedPlaceAlertRules,
                        SavedPlaceAlertTarget.CategoryStation(
                          stationId = s.id,
                          cityId = savedPlaceAlertsCityId,
                          stationName = s.name,
                          categoryId = category.id,
                          categoryLabel = favoriteCategoryLabel(category, homeLabel, workLabel, favoriteLabel),
                        ),
                      ) != null
                    } == true,
                )
              }
            }
          }

        Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium)) {
          pinnedCards.chunked(2).forEach { rowCards ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
            ) {
              rowCards.forEach { card ->
                Box(modifier = Modifier.weight(1f)) { card() }
              }
              if (rowCards.size == 1) {
                Spacer(modifier = Modifier.weight(1f))
              }
            }
          }
        }
      }
      if (customCategories.isNotEmpty() || assignmentCandidate != null) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          BiziSectionCard(
            title = stringResource(Res.string.favoritesCustomCategoriesTitle),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              androidx.compose.material3.OutlinedTextField(
                value = newCategoryName,
                onValueChange = { onNewCategoryNameChange(it) },
                modifier = Modifier.weight(1f),
                singleLine = true,
                label = { Text(stringResource(Res.string.favoritesCustomCategoryPlaceholder)) },
              )
              TextButton(onClick = {
                val label = newCategoryName.trim()
                if (label.isNotBlank()) {
                  onCreateCustomCategory(label)
                  onNewCategoryNameChange("")
                }
              }) { Text(stringResource(Res.string.create)) }
            }
            customCategories.forEach { category ->
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  favoriteCategoryLabel(category, homeLabel, workLabel, favoriteLabel),
                  style = MaterialTheme.typography.bodyMedium,
                  fontWeight = FontWeight.Medium,
                )
                Row(
                  horizontalArrangement = Arrangement.spacedBy(BiziSpacing.small),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  if (assignmentCandidate != null) {
                    TextButton(onClick = {
                      onAssignCandidateToCategory(category.id)
                    }) { Text(stringResource(Res.string.assignSearchResult)) }
                  }
                  TextButton(
                    onClick = { onRemoveCustomCategory(category.id) },
                  ) { Text(stringResource(Res.string.delete)) }
                }
              }
            }
          }
        }
      }
      item(span = { GridItemSpan(maxLineSpan) }) {
        AnimatedVisibility(
          visible = stations.isEmpty() && homeStation == null && workStation == null,
          enter = fadeIn(animationSpec = tween(180)) + expandVertically(animationSpec = tween(180)),
          exit = fadeOut(animationSpec = tween(120)) + shrinkVertically(animationSpec = tween(120)),
          label = "favorites-empty",
        ) {
          EmptyStatePlaceholder(
            title = stringResource(Res.string.favoritesEmptyTitle),
            description = stringResource(Res.string.favoritesEmptyDescription),
          )
        }
      }
      if (stations.isNotEmpty()) {
        item(span = { GridItemSpan(maxLineSpan) }) {
          SectionHeader(
            title = stringResource(Res.string.favoritesOtherSection),
            countLabel = countLabelForFavorites(stations.distinctBy { it.id }.size),
          )
        }
        items(stations.distinctBy { it.id }, key = { it.id }) { station ->
          DismissibleFavoriteStationRow(
            mobilePlatform = mobilePlatform,
            station = station,
            canAssignHome = homeStation == null,
            canAssignWork = workStation == null,
            onClick = { onStationSelected(station) },
            onAssignHome = { onAssignHomeStation(station) },
            onAssignWork = { onAssignWorkStation(station) },
            onQuickRoute = { onQuickRoute(station) },
            routeIcon = routeIcon,
            onRemoveFavorite = { onRemoveFavorite(station) },
            onSavedPlaceAlertClick =
              if (onUpsertSavedPlaceAlert != null) {
                {
                  val t =
                    SavedPlaceAlertTarget.CategoryStation(
                      stationId = station.id,
                      cityId = savedPlaceAlertsCityId,
                      stationName = station.name,
                      categoryId = FavoriteCategoryIds.FAVORITE,
                      categoryLabel = favoriteLabel,
                    )
                  alertEditor = t to findSavedPlaceAlertRule(savedPlaceAlertRules, t)
                }
              } else {
                null
              },
            savedPlaceAlertPausedLabel = alertsPausedLabel,
            savedPlaceAlertActive =
              findSavedPlaceAlertRule(
                savedPlaceAlertRules,
                SavedPlaceAlertTarget.CategoryStation(
                  stationId = station.id,
                  cityId = savedPlaceAlertsCityId,
                  stationName = station.name,
                  categoryId = FavoriteCategoryIds.FAVORITE,
                  categoryLabel = favoriteLabel,
                ),
              ) != null,
          )
        }
      }
    }
  }
}

@Composable
internal fun DismissibleFavoriteStationRow(
  mobilePlatform: MobileUiPlatform,
  station: Station,
  canAssignHome: Boolean,
  canAssignWork: Boolean,
  onClick: () -> Unit,
  onAssignHome: () -> Unit,
  onAssignWork: () -> Unit,
  onQuickRoute: () -> Unit,
  routeIcon: ImageVector,
  onRemoveFavorite: () -> Unit,
  onSavedPlaceAlertClick: (() -> Unit)?,
  savedPlaceAlertActive: Boolean,
  savedPlaceAlertPausedLabel: String?,
) {
  val dismissState = rememberSwipeToDismissBoxState()
  val alertDeliverable = savedPlaceAlertActive && savedPlaceAlertPausedLabel == null
  LaunchedEffect(dismissState.currentValue) {
    if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
      onRemoveFavorite()
      dismissState.snapTo(SwipeToDismissBoxValue.Settled)
    }
  }
  SwipeToDismissBox(
    state = dismissState,
    enableDismissFromStartToEnd = false,
    backgroundContent = {
      FavoriteDismissBackground(
        progressProvider = { dismissState.progress },
      )
    },
    content = {
      StationRow(
        mobilePlatform = mobilePlatform,
        station = station,
        isFavorite = true,
        onClick = onClick,
        onFavoriteToggle = onRemoveFavorite,
        onQuickRoute = onQuickRoute,
        routeIcon = routeIcon,
        savedPlaceAlertSlot =
          if (onSavedPlaceAlertClick != null) {
            {
              IconButton(
                onClick = onSavedPlaceAlertClick,
                modifier =
                  Modifier
                    .size(40.dp)
                    .testTag(BiziTestTags.stationAlertBell(station.id)),
              ) {
                Icon(
                  imageVector = if (alertDeliverable) Icons.Filled.Notifications else Icons.Outlined.Notifications,
                  contentDescription =
                    stringResource(
                      Res.string.savedPlaceAlertsBellFor,
                      stringResource(Res.string.favorite),
                    ),
                  tint = if (alertDeliverable) LocalBiziColors.current.blue else LocalBiziColors.current.muted,
                )
              }
            }
          } else {
            null
          },
        extraActions = {
          if (canAssignHome) {
            SavedPlaceQuickAction(
              label = stringResource(Res.string.home),
              tint = LocalBiziColors.current.green,
              onClick = onAssignHome,
              modifier = Modifier.testTag(BiziTestTags.stationAssignRole(station.id, "home")),
            )
          }
          if (canAssignWork) {
            SavedPlaceQuickAction(
              label = stringResource(Res.string.work),
              tint = LocalBiziColors.current.blue,
              onClick = onAssignWork,
              modifier = Modifier.testTag(BiziTestTags.stationAssignRole(station.id, "work")),
            )
          }
        },
        showFavoriteCta = false,
      )
    },
  )
}

@Composable
internal fun SavedPlaceCard(
  mobilePlatform: MobileUiPlatform,
  title: String,
  station: Station?,
  assignmentCandidate: Station?,
  onAssignCandidate: (Station) -> Unit,
  onClear: () -> Unit,
  onOpenStationDetails: (Station) -> Unit,
  onQuickRoute: (Station) -> Unit,
  routeIcon: ImageVector,
  testTagKey: String = "",
  onSavedPlaceAlertClick: (() -> Unit)? = null,
  savedPlaceAlertLabel: String? = null,
  savedPlaceAlertActive: Boolean = false,
  savedPlaceAlertPausedLabel: String? = null,
  expectation: StationExpectation? = null,
) {
  val colors = LocalBiziColors.current
  val tagKey = testTagKey.ifBlank { "saved_place" }
  val assignableCandidate = assignmentCandidate?.takeIf { it.id != station?.id }
  val homeLabel = stringResource(Res.string.home)
  val workLabel = stringResource(Res.string.work)
  // Nota: en este design system `colors.red` es el azul primario de marca (#1D74BD) y
  // `colors.blue` es el tono neutro/tinta oscura — mismos roles que usan StationRow/TripStationCard
  // para las píldoras de "bicis" (colors.red) y "huecos" (colors.blue).
  val categoryTint =
    when (title) {
      homeLabel -> colors.red
      workLabel -> colors.orange
      else -> colors.muted
    }
  val hasGoodAvailability = station != null && station.bikesAvailable > 0
  Card(
    modifier =
      Modifier
        .fillMaxWidth()
        .testTag(BiziTestTags.savedPlaceAction(tagKey, "card"))
        .animateContentSize(animationSpec = spring(dampingRatio = 0.88f, stiffness = 500f)),
    shape = LocalBiziCardShape.current,
    border = biziCardBorder(),
    colors = biziCardColors(),
    elevation = biziCardElevation(),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SectionPill(label = title.uppercase(), tint = categoryTint)
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          LiveStatusDot(isLive = hasGoodAvailability)
          if (station != null) {
            IconButton(
              onClick = onClear,
              modifier =
                Modifier
                  .size(28.dp)
                  .testTag(BiziTestTags.savedPlaceAction(tagKey, "clear")),
            ) {
              Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = stringResource(Res.string.remove),
                tint = colors.muted,
                modifier = Modifier.size(14.dp),
              )
            }
          }
        }
      }
      if (station != null) {
        Column(
          modifier =
            Modifier
              .testTag(BiziTestTags.savedPlaceAction(tagKey, "station"))
              .clickable { onOpenStationDetails(station) },
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = station.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(Res.string.favoritesDistanceFromYou, formatDistance(station.distanceMeters)),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AvailabilityStatCell(
            modifier = Modifier.weight(1f),
            value = station.bikesAvailable.toString(),
            caption = stringResource(Res.string.bikes).lowercase(),
            tint = colors.red,
          )
          AvailabilityStatCell(
            modifier = Modifier.weight(1f),
            value = station.slotsFree.toString(),
            caption = stringResource(Res.string.slots).lowercase(),
            tint = colors.blue,
          )
        }
        if (expectation != null) {
          StationExpectationLine(expectation)
        }
        if (onSavedPlaceAlertClick != null) {
          val pausedLabel = if (savedPlaceAlertActive) savedPlaceAlertPausedLabel else null
          StatusPill(
            label =
              pausedLabel
                ?: savedPlaceAlertLabel
                ?: stringResource(
                  if (savedPlaceAlertActive) Res.string.favoritesAlertActive else Res.string.favoritesAlertInactive,
                ),
            active = savedPlaceAlertActive && pausedLabel == null,
            onClick = onSavedPlaceAlertClick,
          )
        }
        if (hasGoodAvailability) {
          Button(
            onClick = { onQuickRoute(station) },
            modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.savedPlaceAction(tagKey, "route")),
            colors = ButtonDefaults.buttonColors(containerColor = colors.red, contentColor = colors.onAccent),
          ) {
            Icon(routeIcon, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.route))
          }
        } else {
          OutlinedButton(
            onClick = { onQuickRoute(station) },
            modifier = Modifier.fillMaxWidth().testTag(BiziTestTags.savedPlaceAction(tagKey, "route")),
          ) {
            Icon(routeIcon, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.route))
          }
        }
        if (assignableCandidate != null) {
          OutlineActionPill(
            label = stringResource(Res.string.assignSearchResult),
            tint = colors.blue,
            borderTint = colors.blue.copy(alpha = 0.16f),
            onClick = { onAssignCandidate(assignableCandidate) },
            modifier = Modifier.testTag(BiziTestTags.savedPlaceAction(tagKey, "assign")),
          )
          Text(
            text = stringResource(Res.string.currentSearchAssignmentHint, assignableCandidate.name, title),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
          )
        }
      } else {
        Text(
          text = stringResource(Res.string.savedPlaceNotSet, title),
          style = MaterialTheme.typography.bodySmall,
          color = colors.muted,
        )
        if (assignableCandidate != null) {
          OutlineActionPill(
            label = stringResource(Res.string.assignSearchResult),
            tint = colors.blue,
            borderTint = colors.blue.copy(alpha = 0.16f),
            onClick = { onAssignCandidate(assignableCandidate) },
            modifier = Modifier.testTag(BiziTestTags.savedPlaceAction(tagKey, "assign")),
          )
          Text(
            text = stringResource(Res.string.currentSearchAssignmentHint, assignableCandidate.name, title),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
          )
        } else {
          Text(
            text = stringResource(Res.string.useSearchToAssignStation),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
          )
        }
      }
    }
  }
}

@Composable
internal fun SavedPlaceQuickAction(
  label: String,
  tint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlineActionPill(
    modifier = modifier,
    label = label,
    tint = tint,
    borderTint = tint.copy(alpha = 0.16f),
    onClick = onClick,
  )
}

@Composable
private fun FavoritesSearchLauncher(
  mobilePlatform: MobileUiPlatform,
  value: String,
  label: String,
  onClick: () -> Unit,
) {
  val colors = LocalBiziColors.current
  OutlinedButton(
    modifier = Modifier.fillMaxWidth(),
    onClick = onClick,
    shape = MaterialTheme.shapes.extraLarge,
    border =
      BorderStroke(
        1.dp,
        if (mobilePlatform == MobileUiPlatform.IOS) colors.panel else colors.muted.copy(alpha = 0.18f),
      ),
    colors =
      ButtonDefaults.outlinedButtonColors(
        containerColor =
          if (mobilePlatform ==
            MobileUiPlatform.IOS
          ) {
            colors.fieldSurfaceIos
          } else {
            colors.fieldSurfaceAndroid
          },
        contentColor = colors.ink,
      ),
  ) {
    Icon(
      imageVector = Icons.Filled.Search,
      contentDescription = null,
      tint = colors.muted,
      modifier = Modifier.size(18.dp),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = value.ifBlank { label },
      color = if (value.isBlank()) colors.muted else colors.ink,
      style = MaterialTheme.typography.bodyMedium,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun countLabelForPinned(count: Int): String =
  when (count) {
    0 -> stringResource(Res.string.favoritesNoStationsCount)
    1 -> stringResource(Res.string.favoritesOneStationCount)
    else -> stringResource(Res.string.favoritesManyStationsCount, count)
  }

@Composable
private fun countLabelForFavorites(count: Int): String =
  when (count) {
    0 -> stringResource(Res.string.favoritesNoFavoritesCount)
    1 -> stringResource(Res.string.favoritesOneFavoriteCount)
    else -> stringResource(Res.string.favoritesManyFavoritesCount, count)
  }
