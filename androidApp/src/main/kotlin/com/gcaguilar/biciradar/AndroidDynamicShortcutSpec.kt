package com.gcaguilar.biciradar

import androidx.annotation.StringRes
import com.gcaguilar.biciradar.core.SurfaceSnapshotBundle

internal data class AndroidDynamicShortcutSpec(
  val id: String,
  @StringRes val shortLabelRes: Int,
  @StringRes val longLabelRes: Int,
  /** Optional `%1$s` argument for [longLabelRes] (a station name). */
  val longLabelArg: String?,
  val iconRes: Int,
  val uri: String,
  val rank: Int,
)

internal const val DEFAULT_MAX_DYNAMIC_SHORTCUTS = 5

internal fun dynamicShortcutSpecs(
  snapshot: SurfaceSnapshotBundle?,
  maxShortcutCount: Int = DEFAULT_MAX_DYNAMIC_SHORTCUTS,
): List<AndroidDynamicShortcutSpec> {
  val favorite = snapshot?.favoriteStation
  val home = snapshot?.homeStation
  val work = snapshot?.workStation
  val prioritized =
    buildList {
      val seenStationUris = mutableSetOf<String>()

      fun addShortcut(
        id: String,
        @StringRes shortLabelRes: Int,
        @StringRes longLabelRes: Int,
        longLabelArg: String?,
        iconRes: Int,
        uri: String,
      ) {
        add(
          AndroidDynamicShortcutSpec(
            id = id,
            shortLabelRes = shortLabelRes,
            longLabelRes = longLabelRes,
            longLabelArg = longLabelArg,
            iconRes = iconRes,
            uri = uri,
            rank = size,
          ),
        )
      }

      fun addStationShortcut(
        id: String,
        @StringRes shortLabelRes: Int,
        @StringRes longLabelRes: Int,
        longLabelArg: String?,
        iconRes: Int,
        stationId: String?,
      ) {
        val resolvedStationId = stationId ?: return
        val uri = "biciradar://station/$resolvedStationId"
        if (!seenStationUris.add(uri)) return
        addShortcut(
          id = id,
          shortLabelRes = shortLabelRes,
          longLabelRes = longLabelRes,
          longLabelArg = longLabelArg,
          iconRes = iconRes,
          uri = uri,
        )
      }

      addShortcut(
        id = "surface_nearby",
        shortLabelRes = R.string.shortcut_dynamic_nearby_short,
        longLabelRes = R.string.shortcut_dynamic_nearby_long,
        longLabelArg = null,
        iconRes = android.R.drawable.ic_menu_mylocation,
        uri = "biciradar://home",
      )
      addStationShortcut(
        id = "surface_home_station",
        shortLabelRes = R.string.shortcut_dynamic_home_short,
        longLabelRes = R.string.shortcut_dynamic_home_long,
        longLabelArg = home?.nameFull,
        iconRes = android.R.drawable.ic_menu_myplaces,
        stationId = home?.id,
      )
      addStationShortcut(
        id = "surface_work_station",
        shortLabelRes = R.string.shortcut_dynamic_work_short,
        longLabelRes = R.string.shortcut_dynamic_work_long,
        longLabelArg = work?.nameFull,
        iconRes = android.R.drawable.ic_menu_manage,
        stationId = work?.id,
      )
      addStationShortcut(
        id = "surface_favorite_station",
        shortLabelRes = R.string.shortcut_dynamic_favorite_short,
        longLabelRes = R.string.shortcut_dynamic_favorite_long,
        longLabelArg = favorite?.nameFull,
        iconRes = android.R.drawable.ic_menu_compass,
        stationId = favorite?.id,
      )
      if (favorite != null) {
        addShortcut(
          id = "surface_monitor_favorite",
          shortLabelRes = R.string.shortcut_dynamic_monitor_short,
          longLabelRes = R.string.shortcut_dynamic_monitor_long,
          longLabelArg = favorite.nameShort,
          iconRes = android.R.drawable.ic_menu_recent_history,
          uri = "biciradar://monitor/${favorite.id}",
        )
      }
      addShortcut(
        id = "surface_favorites",
        shortLabelRes = R.string.shortcut_dynamic_favorites_short,
        longLabelRes = R.string.shortcut_dynamic_favorites_long,
        longLabelArg = null,
        iconRes = android.R.drawable.ic_menu_agenda,
        uri = "biciradar://favorites",
      )
    }
  return prioritized.take(maxShortcutCount.coerceAtLeast(0)).mapIndexed { index, spec ->
    spec.copy(rank = index)
  }
}
