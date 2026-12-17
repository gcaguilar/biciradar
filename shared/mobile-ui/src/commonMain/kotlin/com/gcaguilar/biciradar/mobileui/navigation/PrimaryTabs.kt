package com.gcaguilar.biciradar.mobileui.navigation

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import com.gcaguilar.biciradar.mobile_ui.generated.resources.Res
import com.gcaguilar.biciradar.mobile_ui.generated.resources.favorites
import com.gcaguilar.biciradar.mobile_ui.generated.resources.map
import com.gcaguilar.biciradar.mobile_ui.generated.resources.nearby
import com.gcaguilar.biciradar.mobile_ui.generated.resources.settings
import com.gcaguilar.biciradar.mobile_ui.generated.resources.trip
import com.gcaguilar.biciradar.mobileui.BiziTestTags
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Primary destinations shown by the Compose-drawn bottom bar and navigation rail.
 * Each tab carries a filled icon for the selected state and an outlined one for the
 * rest, as Material 3 recommends for navigation components.
 */
internal enum class PrimaryTab(
  val labelKey: StringResource,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  Cerca(
    Res.string.nearby,
    Icons.AutoMirrored.Filled.DirectionsBike,
    Icons.AutoMirrored.Outlined.DirectionsBike,
    BiziTestTags.TabNearby,
  ),
  Mapa(Res.string.map, Icons.Filled.Map, Icons.Outlined.Map, BiziTestTags.TabMap),
  Favoritos(Res.string.favorites, Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder, BiziTestTags.TabFavorites),
  Viaje(Res.string.trip, Icons.Filled.Directions, Icons.Outlined.Directions, BiziTestTags.TabTrip),
  Perfil(Res.string.settings, Icons.Filled.Tune, Icons.Outlined.Tune, BiziTestTags.TabSettings),
  ;

  fun screen(): Screen =
    when (this) {
      Cerca -> Screen.Nearby
      Mapa -> Screen.Map
      Favoritos -> Screen.Favorites
      Viaje -> Screen.Trip()
      Perfil -> Screen.Profile
    }

  fun isSelected(destination: NavDestination?): Boolean =
    destination?.route?.contains(screen()::class.qualifiedName.orEmpty()) == true
}

@Composable
internal fun PrimaryTabIcon(
  tab: PrimaryTab,
  selected: Boolean,
) {
  val scale by animateFloatAsState(
    targetValue = if (selected) 1.12f else 1f,
    animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    label = "primary-tab-icon-scale",
  )
  Crossfade(
    targetState = selected,
    animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
    modifier =
      Modifier.graphicsLayer {
        scaleX = scale
        scaleY = scale
      },
    label = "primary-tab-icon",
  ) { isSelected ->
    Icon(
      imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
      contentDescription = stringResource(tab.labelKey),
    )
  }
}
