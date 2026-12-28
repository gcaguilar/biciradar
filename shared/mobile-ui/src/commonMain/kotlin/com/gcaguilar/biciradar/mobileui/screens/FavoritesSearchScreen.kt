package com.gcaguilar.biciradar.mobileui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.gcaguilar.biciradar.core.FavoriteCategory
import com.gcaguilar.biciradar.core.FavoriteCategoryIds
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import com.gcaguilar.biciradar.core.filterStationsByQuery
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.back
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favorite
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchNoMatchesTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchSelectCategory
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchStartTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchSubtitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favoritesSearchTitle
import com.gcaguilar.biciradar.mobile_ui.generated.resources.home
import com.gcaguilar.biciradar.mobile_ui.generated.resources.mapTryAnotherQuery
import com.gcaguilar.biciradar.mobile_ui.generated.resources.removeFromFavorites
import com.gcaguilar.biciradar.mobile_ui.generated.resources.useSearchToAssignStation
import com.gcaguilar.biciradar.mobile_ui.generated.resources.work
import com.gcaguilar.biciradar.mobileui.BiziCard
import com.gcaguilar.biciradar.mobileui.BiziIconSize
import com.gcaguilar.biciradar.mobileui.BiziSize
import com.gcaguilar.biciradar.mobileui.BiziSpacing
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import com.gcaguilar.biciradar.mobileui.LocalBiziColors
import com.gcaguilar.biciradar.mobileui.MobileUiPlatform
import com.gcaguilar.biciradar.mobileui.PlatformBackHandler
import com.gcaguilar.biciradar.mobileui.components.EmptyStatePlaceholder
import com.gcaguilar.biciradar.mobileui.components.biziTopAppBarColors
import com.gcaguilar.biciradar.mobileui.components.inputs.StationSearchField
import com.gcaguilar.biciradar.mobileui.components.station.StationMetrics
import com.gcaguilar.biciradar.mobileui.favoriteCategoryLabel
import com.gcaguilar.biciradar.mobileui.pageBackgroundColor
import com.gcaguilar.biciradar.mobileui.responsivePageWidth
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FavoritesSearchScreen(
  mobilePlatform: MobileUiPlatform,
  mode: TripMode,
  allStations: List<Station>,
  favoriteStationIds: Set<String>,
  homeStationId: String?,
  workStationId: String?,
  categories: List<FavoriteCategory>,
  stationCategory: Map<String, String>,
  searchQuery: String,
  newCategoryName: String,
  onSearchQueryChange: (String) -> Unit,
  onNewCategoryNameChange: (String) -> Unit,
  onBack: () -> Unit,
  onOpenStationDetails: (Station) -> Unit,
  onClearAssignment: (Station, String) -> Unit,
  onAssignStationToCategory: (Station, String) -> Unit,
  onCreateCustomCategory: () -> Unit,
) {
  PlatformBackHandler(enabled = true, onBack = onBack)
  val searchResults =
    remember(allStations, searchQuery) {
      if (searchQuery.isBlank()) {
        emptyList()
      } else {
        filterStationsByQuery(allStations, searchQuery).take(12)
      }
    }
  val topBarScroll = TopAppBarDefaults.pinnedScrollBehavior()
  Scaffold(
    modifier = Modifier.nestedScroll(topBarScroll.nestedScrollConnection).fillMaxSize(),
    topBar = {
      TopAppBar(
        colors = biziTopAppBarColors(mobilePlatform),
        scrollBehavior = topBarScroll,
        title = {
          Text(
            text = stringResource(Res.string.favoritesSearchTitle),
            style = MaterialTheme.typography.headlineSmall,
          )
        },
        navigationIcon = {
          IconButton(onClick = onBack) {
            Icon(
              imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
              contentDescription = stringResource(Res.string.back),
            )
          }
        },
      )
    },
    containerColor = pageBackgroundColor(mobilePlatform),
  ) { innerPadding ->
    LazyColumn(
      modifier =
        Modifier
          .fillMaxSize()
          .responsivePageWidth()
          .imePadding(),
      contentPadding =
        PaddingValues(
          start = BiziSpacing.screenPadding,
          end = BiziSpacing.screenPadding,
          top = innerPadding.calculateTopPadding() + BiziSpacing.screenPadding,
          bottom = innerPadding.calculateBottomPadding() + BiziSpacing.screenPadding,
        ),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.sectionGap),
    ) {
      item {
        Text(
          text = stringResource(Res.string.favoritesSearchSubtitle),
          style = MaterialTheme.typography.bodySmall,
          color = LocalBiziColors.current.muted,
        )
      }
      item {
        StationSearchField(
          mobilePlatform = mobilePlatform,
          value = searchQuery,
          onValueChange = onSearchQueryChange,
          label = stringResource(Res.string.favoritesSearchStation),
        )
      }
      if (searchQuery.isBlank()) {
        item {
          EmptyStatePlaceholder(
            title = stringResource(Res.string.favoritesSearchStartTitle),
            description = stringResource(Res.string.useSearchToAssignStation),
          )
        }
      } else if (searchResults.isEmpty()) {
        item {
          EmptyStatePlaceholder(
            title = stringResource(Res.string.favoritesSearchNoMatchesTitle),
            description = stringResource(Res.string.mapTryAnotherQuery),
          )
        }
      } else {
        items(searchResults, key = { it.id }) { station ->
          SearchResultCard(
            modifier = Modifier.animateItem(),
            mode = mode,
            station = station,
            categories = categories,
            currentCategoryId =
              stationCategory[station.id] ?: when {
                station.id == homeStationId -> FavoriteCategoryIds.HOME
                station.id == workStationId -> FavoriteCategoryIds.WORK
                station.id in favoriteStationIds -> FavoriteCategoryIds.FAVORITE
                else -> null
              },
            onOpenStationDetails = { onOpenStationDetails(station) },
            onAssignCategory = { onAssignStationToCategory(station, it) },
            onClearAssignment = { categoryId ->
              onClearAssignment(station, categoryId)
            },
          )
        }
      }
    }
  }
}

@Composable
private fun SearchResultCard(
  modifier: Modifier = Modifier,
  mode: TripMode,
  station: Station,
  categories: List<FavoriteCategory>,
  currentCategoryId: String?,
  onOpenStationDetails: () -> Unit,
  onAssignCategory: (String) -> Unit,
  onClearAssignment: (String) -> Unit,
) {
  BiziCard(
    onClick = onOpenStationDetails,
    modifier = modifier.fillMaxWidth().testTag(BiziTestTags.stationSearchResult(station.id)),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(BiziSpacing.cardPadding),
      verticalArrangement = Arrangement.spacedBy(BiziSpacing.contentGap),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(BiziSpacing.tightGap)) {
        Text(
          text = station.name,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = station.address,
          style = MaterialTheme.typography.bodySmall,
          color = LocalBiziColors.current.muted,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      StationMetrics(station, mode)
      StationCategoryMenu(station, categories, currentCategoryId, onAssignCategory, onClearAssignment)
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationCategoryMenu(
  station: Station,
  categories: List<FavoriteCategory>,
  currentCategoryId: String?,
  onAssignCategory: (String) -> Unit,
  onClearAssignment: (String) -> Unit,
) {
  val assignableCategories =
    remember(categories) {
      categories
        .ifEmpty {
          listOf(
            FavoriteCategory(FavoriteCategoryIds.HOME, FavoriteCategoryIds.HOME, isSystem = true),
            FavoriteCategory(FavoriteCategoryIds.WORK, FavoriteCategoryIds.WORK, isSystem = true),
            FavoriteCategory(FavoriteCategoryIds.FAVORITE, FavoriteCategoryIds.FAVORITE, isSystem = true),
          )
        }.distinctBy(FavoriteCategory::id)
        .sortedWith(compareBy<FavoriteCategory>({ categorySortOrder(it.id) }, { it.id.lowercase() }))
    }

  val colors = LocalBiziColors.current
  var categoryMenuExpanded by remember(station.id) { mutableStateOf(false) }
  val homeLabel = stringResource(Res.string.home)
  val workLabel = stringResource(Res.string.work)
  val favoriteLabel = stringResource(Res.string.favorite)
  val selectCategoryLabel = stringResource(Res.string.favoritesSearchSelectCategory)
  val currentCategoryLabel =
    currentCategoryId?.let { categoryId ->
      favoriteCategoryLabel(
        categoryId = categoryId,
        fallback = categories.firstOrNull { it.id == categoryId }?.label ?: categoryId,
        homeLabel = homeLabel,
        workLabel = workLabel,
        favoriteLabel = favoriteLabel,
      )
    } ?: selectCategoryLabel
  val openMenu = { categoryMenuExpanded = true }
  ExposedDropdownMenuBox(
    expanded = categoryMenuExpanded,
    onExpandedChange = { categoryMenuExpanded = it },
  ) {
    val tag =
      Modifier
        .testTag(BiziTestTags.stationSearchCategory(station.id))
        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
    when (currentCategoryId) {
      null -> {
        OutlinedButton(onClick = openMenu, modifier = tag) {
          Text(selectCategoryLabel)
          Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
        }
      }

      FavoriteCategoryIds.FAVORITE -> {
        TextButton(
          onClick = openMenu,
          modifier = tag.heightIn(min = BiziSize.touchTarget),
          contentPadding = PaddingValues(horizontal = BiziSpacing.rowGap, vertical = BiziSpacing.tightGap),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(BiziSpacing.extraSmall),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              Icons.Rounded.Favorite,
              contentDescription = favoriteLabel,
              modifier = Modifier.size(BiziIconSize.medium),
              tint = MaterialTheme.colorScheme.primary,
            )
            Icon(
              Icons.Rounded.ArrowDropDown,
              contentDescription = null,
              modifier = Modifier.size(BiziIconSize.small),
            )
          }
        }
      }

      else -> {
        TextButton(onClick = openMenu, modifier = tag) {
          Icon(
            categoryIcon(currentCategoryId),
            contentDescription = null,
            modifier = Modifier.size(BiziIconSize.medium),
          )
          Text(currentCategoryLabel, modifier = Modifier.padding(start = BiziSpacing.rowGap))
          Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
        }
      }
    }
    ExposedDropdownMenu(
      expanded = categoryMenuExpanded,
      onDismissRequest = { categoryMenuExpanded = false },
      matchAnchorWidth = false,
    ) {
      assignableCategories.forEach { category ->
        val selected = category.id == currentCategoryId
        DropdownMenuItem(
          modifier = Modifier.semantics { this.selected = selected },
          text = {
            Text(
              text =
                favoriteCategoryLabel(
                  categoryId = category.id,
                  fallback = category.label,
                  homeLabel = homeLabel,
                  workLabel = workLabel,
                  favoriteLabel = favoriteLabel,
                ),
            )
          },
          onClick = {
            categoryMenuExpanded = false
            if (!selected) onAssignCategory(category.id)
          },
          leadingIcon = { Icon(categoryIcon(category.id), contentDescription = null) },
          trailingIcon = {
            if (selected) {
              Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = colors.blue,
              )
            }
          },
        )
      }
      if (currentCategoryId != null) {
        DropdownMenuItem(
          text = { Text(stringResource(Res.string.removeFromFavorites)) },
          onClick = {
            categoryMenuExpanded = false
            onClearAssignment(currentCategoryId)
          },
        )
      }
    }
  }
}

private fun categoryIcon(categoryId: String): ImageVector =
  when (categoryId) {
    FavoriteCategoryIds.HOME -> Icons.Rounded.Home
    FavoriteCategoryIds.WORK -> Icons.Rounded.Work
    FavoriteCategoryIds.FAVORITE -> Icons.Rounded.Favorite
    else -> Icons.Rounded.Bookmark
  }

private fun categorySortOrder(categoryId: String): Int =
  when (categoryId) {
    FavoriteCategoryIds.HOME -> 0
    FavoriteCategoryIds.WORK -> 1
    FavoriteCategoryIds.FAVORITE -> 2
    else -> 3
  }
