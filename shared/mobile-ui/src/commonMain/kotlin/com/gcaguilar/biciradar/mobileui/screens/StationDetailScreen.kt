package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalParking
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.gcaguilar.biciradar.core.FavoriteCategoryIds
import com.gcaguilar.biciradar.core.SavedPlaceAlertCondition
import com.gcaguilar.biciradar.core.SavedPlaceAlertRule
import com.gcaguilar.biciradar.core.SavedPlaceAlertTarget
import com.gcaguilar.biciradar.core.epochMillisForUi
import com.gcaguilar.biciradar.core.findSavedPlaceAlertRule
import com.gcaguilar.biciradar.core.geo.currentLocalTimeSnapshot
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.back
import com.gcaguilar.biciradar.mobile_ui.generated.resources.bikes
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favorite
import com.gcaguilar.biciradar.mobile_ui.generated.resources.home
import com.gcaguilar.biciradar.mobile_ui.generated.resources.openRoute
import com.gcaguilar.biciradar.mobile_ui.generated.resources.save
import com.gcaguilar.biciradar.mobile_ui.generated.resources.saveThisStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.saveThisStationDescription
import com.gcaguilar.biciradar.mobile_ui.generated.resources.saved
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsStationDetailHint
import com.gcaguilar.biciradar.mobile_ui.generated.resources.savedPlaceAlertsTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.slots
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationMarkedHome
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationMarkedHomeAndWork
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationMarkedWork
import com.gcaguilar.biciradar.mobile_ui.generated.resources.stationUpdatedAt
import com.gcaguilar.biciradar.mobile_ui.generated.resources.tapHomeOrWorkToAssign
import com.gcaguilar.biciradar.mobile_ui.generated.resources.work
import com.gcaguilar.biciradar.mobileui.BiziAlpha
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.DataFreshnessBanner
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.PlatformBackHandler
import com.gcaguilar.biciradar.mobileui.PlatformStationMap
import com.gcaguilar.biciradar.mobileui.SavedPlaceAlertEditorSheet
import com.gcaguilar.biciradar.mobileui.biziCardBorder
import com.gcaguilar.biciradar.mobileui.biziCardColors
import com.gcaguilar.biciradar.mobileui.biziCardElevation
import com.gcaguilar.biciradar.mobileui.components.SavedPlacePill
import com.gcaguilar.biciradar.mobileui.components.cards.BiziSectionCard
import com.gcaguilar.biciradar.mobileui.components.station.FavoritePill
import com.gcaguilar.biciradar.mobileui.components.station.StationDetailAlertBell
import com.gcaguilar.biciradar.mobileui.components.station.StationExpectationLine
import com.gcaguilar.biciradar.mobileui.components.station.StationPatternCard
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import com.gcaguilar.biciradar.mobileui.savedPlaceAlertPausedLabel
import com.gcaguilar.biciradar.mobileui.stationExpectation
import com.gcaguilar.biciradar.mobileui.usecases.SavedPlaceAlertsLoginState
import com.gcaguilar.biciradar.mobileui.viewmodel.StationDetailUiState
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationDetailScreen(
  state: StationDetailUiState,
  mobilePlatform: MobileUiPlatform,
  isMapReady: Boolean,
  onBack: () -> Unit,
  onToggleFavorite: () -> Unit,
  onToggleHome: () -> Unit,
  onToggleWork: () -> Unit,
  onRoute: () -> Unit,
  onUpsertSavedPlaceAlert: (SavedPlaceAlertTarget, SavedPlaceAlertCondition) -> Unit,
  onSignIn: () -> Unit,
  alertsLoginState: SavedPlaceAlertsLoginState = SavedPlaceAlertsLoginState(),
  onSignInDismissed: () -> Unit = {},
  onRemoveSavedPlaceAlertForTarget: (SavedPlaceAlertTarget) -> Unit,
  onRefresh: () -> Unit = {},
  /**
   * Whether the top bar renders the back arrow. Two-pane list-detail layouts hide it
   * because the list pane is still visible, but the system back gesture keeps working.
   */
  showBackButton: Boolean = true,
) {
  val station = state.station ?: return
  val isFavorite = state.isFavorite
  val isHomeStation = state.isHomeStation
  val isWorkStation = state.isWorkStation
  val userLocation = state.userLocation
  val supportsUsagePatterns = state.supportsUsagePatterns
  val savedPlaceAlertsCityId = state.savedPlaceAlertsCityId
  val savedPlaceAlertRules = state.savedPlaceAlertRules
  val patterns = state.patterns
  val patternsLoading = state.patternsLoading
  val patternsError = state.patternsError
  val stationUpdatedAtEpoch = state.stationUpdatedAtEpoch
  PlatformBackHandler(enabled = true, onBack = onBack)
  var alertEditor by remember { mutableStateOf<Pair<SavedPlaceAlertTarget, SavedPlaceAlertRule?>?>(null) }
  var showWeekend by rememberSaveable { mutableStateOf(false) }
  val mapStations = remember(station) { listOf(station) }
  Box(Modifier.fillMaxSize()) {
    Scaffold(
      modifier = Modifier.fillMaxSize(),
      topBar = {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .background(LocalBiziColors.current.surface)
              .windowInsetsPadding(WindowInsets.statusBars)
              .height(48.dp)
              .padding(end = 4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (showBackButton) {
            IconButton(onClick = onBack) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.back))
            }
          }
          Text(
            text = station.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          IconButton(onClick = onRoute) {
            Icon(
              Icons.Filled.Directions,
              contentDescription = stringResource(Res.string.openRoute),
            )
          }
        }
      },
    ) { innerPadding ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .background(pageBackgroundColor(mobilePlatform)),
        contentAlignment = Alignment.TopCenter,
      ) {
        LazyColumn(
          modifier = Modifier.responsivePageWidth(),
          contentPadding =
            PaddingValues(
              start = BiziSpacing.screenPadding,
              end = BiziSpacing.screenPadding,
              top = innerPadding.calculateTopPadding() + BiziSpacing.screenPadding,
              bottom = BiziSpacing.screenPadding,
            ),
          verticalArrangement = Arrangement.spacedBy(BiziSpacing.screenPadding),
        ) {
          item {
            Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.xLarge)) {
              AvailabilityCard(
                modifier = Modifier.weight(1f),
                label = stringResource(Res.string.slots),
                value = station.slotsFree.toString(),
                icon = Icons.Filled.LocalParking,
                tint = LocalBiziColors.current.blue,
                mobilePlatform = mobilePlatform,
              )
              AvailabilityCard(
                modifier = Modifier.weight(1f),
                label = stringResource(Res.string.bikes),
                value = station.bikesAvailable.toString(),
                icon = Icons.AutoMirrored.Filled.DirectionsBike,
                tint = LocalBiziColors.current.red,
                mobilePlatform = mobilePlatform,
              )
            }
          }
          if (supportsUsagePatterns) {
            item("station-expectation") {
              val expectation =
                remember(station, patterns) {
                  val now = currentLocalTimeSnapshot()
                  stationExpectation(station, patterns, now.hour, now.isWeekend)
                }
              if (expectation != null) {
                StationExpectationLine(expectation)
              }
            }
          }
          item("station-updated-at") {
            if (stationUpdatedAtEpoch != null) {
              StationUpdatedAtLine(updatedAtEpoch = stationUpdatedAtEpoch)
            } else {
              DataFreshnessBanner(
                freshness = state.dataFreshness,
                lastUpdatedEpoch = state.lastUpdatedEpoch,
                loading = state.stationsLoading,
                onRefresh = onRefresh,
              )
            }
          }
          if (!isFavorite) {
            item {
              BiziSectionCard(
                title = stringResource(Res.string.saveThisStation),
                description = stringResource(Res.string.saveThisStationDescription),
                contentSpacing = BiziSpacing.xLarge,
              ) {
                Row(horizontalArrangement = Arrangement.spacedBy(BiziSpacing.medium)) {
                  FavoritePill(
                    active = isFavorite,
                    onClick = onToggleFavorite,
                    label = if (isFavorite) stringResource(Res.string.favorite) else stringResource(Res.string.save),
                    modifier = Modifier.testTag(BiziTestTags.StationSaveToggle),
                  )
                  SavedPlacePill(
                    active = isHomeStation,
                    label = stringResource(Res.string.home),
                    onClick = onToggleHome,
                    modifier = Modifier.testTag(BiziTestTags.StationHomeToggle),
                  )
                  SavedPlacePill(
                    active = isWorkStation,
                    label = stringResource(Res.string.work),
                    onClick = onToggleWork,
                    modifier = Modifier.testTag(BiziTestTags.StationWorkToggle),
                  )
                }
                Text(
                  when {
                    isHomeStation && isWorkStation -> stringResource(Res.string.stationMarkedHomeAndWork)
                    isHomeStation -> stringResource(Res.string.stationMarkedHome)
                    isWorkStation -> stringResource(Res.string.stationMarkedWork)
                    else -> stringResource(Res.string.tapHomeOrWorkToAssign)
                  },
                  style = MaterialTheme.typography.bodySmall,
                  color = LocalBiziColors.current.muted,
                )
              }
            }
          }
          if (isFavorite || isHomeStation || isWorkStation) {
            item {
              val homeTarget =
                SavedPlaceAlertTarget.CategoryStation(
                  stationId = station.id,
                  cityId = savedPlaceAlertsCityId,
                  stationName = station.name,
                  categoryId = FavoriteCategoryIds.HOME,
                  categoryLabel = stringResource(Res.string.home),
                )
              val workTarget =
                SavedPlaceAlertTarget.CategoryStation(
                  stationId = station.id,
                  cityId = savedPlaceAlertsCityId,
                  stationName = station.name,
                  categoryId = FavoriteCategoryIds.WORK,
                  categoryLabel = stringResource(Res.string.work),
                )
              val favoriteTarget =
                SavedPlaceAlertTarget.CategoryStation(
                  stationId = station.id,
                  cityId = savedPlaceAlertsCityId,
                  stationName = station.name,
                  categoryId = FavoriteCategoryIds.FAVORITE,
                  categoryLabel = stringResource(Res.string.favorite),
                )
              val pausedLabel = savedPlaceAlertPausedLabel(state.savedPlaceAlertsAccess)
              BiziSectionCard(
                title = stringResource(Res.string.savedPlaceAlertsTitle),
                description = stringResource(Res.string.savedPlaceAlertsStationDetailHint),
                contentSpacing = BiziSpacing.xLarge,
              ) {
                Row(
                  horizontalArrangement = Arrangement.spacedBy(BiziSpacing.xLarge),
                  verticalAlignment = Alignment.Top,
                ) {
                  if (isHomeStation) {
                    StationDetailAlertBell(
                      label = stringResource(Res.string.home),
                      active = findSavedPlaceAlertRule(savedPlaceAlertRules, homeTarget) != null,
                      pausedLabel = pausedLabel,
                      onClick = {
                        alertEditor = homeTarget to findSavedPlaceAlertRule(savedPlaceAlertRules, homeTarget)
                      },
                      testTag = BiziTestTags.stationAlert("home"),
                    )
                  }
                  if (isWorkStation) {
                    StationDetailAlertBell(
                      label = stringResource(Res.string.work),
                      active = findSavedPlaceAlertRule(savedPlaceAlertRules, workTarget) != null,
                      pausedLabel = pausedLabel,
                      onClick = {
                        alertEditor = workTarget to findSavedPlaceAlertRule(savedPlaceAlertRules, workTarget)
                      },
                      testTag = BiziTestTags.stationAlert("work"),
                    )
                  }
                  if (isFavorite) {
                    StationDetailAlertBell(
                      label = stringResource(Res.string.favorite),
                      active = findSavedPlaceAlertRule(savedPlaceAlertRules, favoriteTarget) != null,
                      pausedLabel = pausedLabel,
                      onClick = {
                        alertEditor = favoriteTarget to findSavedPlaceAlertRule(savedPlaceAlertRules, favoriteTarget)
                      },
                      testTag = BiziTestTags.stationAlert("favorite"),
                    )
                  }
                }
              }
            }
          }
          item {
            Card(
              shape = MaterialTheme.shapes.extraLarge,
              colors = biziCardColors(),
              border = biziCardBorder(),
              elevation = biziCardElevation(),
            ) {
              PlatformStationMap(
                modifier = Modifier.fillMaxWidth().height(200.dp),
                stations = mapStations,
                userLocation = userLocation,
                highlightedStationId = station.id,
                isMapReady = isMapReady,
                onStationSelected = {},
              )
            }
          }
          if (supportsUsagePatterns) {
            item {
              StationPatternCard(
                patterns = patterns,
                isLoading = patternsLoading,
                isError = patternsError,
                showWeekend = showWeekend,
                onToggleDayType = { showWeekend = !showWeekend },
              )
            }
          }
        }
      }
    }
    if (isFavorite || isHomeStation || isWorkStation) {
      alertEditor?.let { (target, rule) ->
        SavedPlaceAlertEditorSheet(
          target = target,
          existingRule = rule,
          access = state.savedPlaceAlertsAccess,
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
    }
  }
}

@Composable
private fun StationUpdatedAtLine(
  updatedAtEpoch: Long,
  modifier: Modifier = Modifier,
) {
  var minuteTick by remember { mutableIntStateOf(0) }
  LaunchedEffect(updatedAtEpoch) { minuteTick++ }
  LaunchedEffect(Unit) {
    while (true) {
      delay(60_000)
      minuteTick++
    }
  }
  val minutes =
    remember(updatedAtEpoch, minuteTick) {
      ((epochMillisForUi() - updatedAtEpoch).coerceAtLeast(0L) / 60_000L).toInt().coerceAtLeast(1)
    }
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(BiziSpacing.small, Alignment.CenterHorizontally),
  ) {
    Box(
      modifier =
        Modifier
          .size(6.dp)
          .background(LocalBiziColors.current.green, CircleShape),
    )
    Text(
      text = stringResource(Res.string.stationUpdatedAt, minutes),
      style = MaterialTheme.typography.bodySmall,
      color = LocalBiziColors.current.muted,
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AvailabilityCard(
  modifier: Modifier,
  label: String,
  value: String,
  icon: ImageVector,
  tint: Color,
  mobilePlatform: MobileUiPlatform,
) {
  val motion = MaterialTheme.motionScheme
  Card(
    modifier = modifier,
    shape = MaterialTheme.shapes.extraLarge,
    border = if (mobilePlatform == MobileUiPlatform.IOS) BorderStroke(1.dp, tint.copy(alpha = 0.14f)) else null,
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (mobilePlatform == MobileUiPlatform.IOS) {
            LocalBiziColors.current.surface
          } else {
            tint.copy(alpha = BiziAlpha.subtleTint)
          },
      ),
  ) {
    Column(
      modifier =
        Modifier
          .padding(BiziSpacing.screenPadding)
          .animateContentSize(animationSpec = motion.defaultSpatialSpec()),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.medium),
    ) {
      Surface(
        shape = MaterialShapes.Cookie6Sided.toShape(),
        color = tint.copy(alpha = 0.16f),
      ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(8.dp).size(20.dp))
      }
      Text(label, style = MaterialTheme.typography.labelLarge, color = tint)
      // Live figure: rolls up/down when the feed refreshes so the change is noticed.
      AnimatedContent(
        targetState = value,
        transitionSpec = {
          val up = (targetState.toIntOrNull() ?: 0) >= (initialState.toIntOrNull() ?: 0)
          val enter =
            slideInVertically(motion.defaultSpatialSpec()) { height -> if (up) height else -height } +
              fadeIn(motion.defaultEffectsSpec())
          val exit =
            slideOutVertically(motion.defaultSpatialSpec()) { height -> if (up) -height else height } +
              fadeOut(motion.defaultEffectsSpec())
          enter togetherWith exit
        },
        label = "availability-value",
      ) { figure ->
        Text(figure, style = MaterialTheme.typography.displaySmallEmphasized)
      }
    }
  }
}
