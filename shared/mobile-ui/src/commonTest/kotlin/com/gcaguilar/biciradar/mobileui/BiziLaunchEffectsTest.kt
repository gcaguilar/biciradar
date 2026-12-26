package com.gcaguilar.biciradar.mobileui

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.mobileui.navigation.Screen
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class BiziLaunchEffectsTest {
  @Test
  fun `mobile launch retries until stations arrive and resolves once`() =
    runTest {
      val station =
        Station(
          id = "station-1",
          name = "Plaza Espana",
          address = "Centro",
          location = GeoPoint(41.65, -0.88),
          bikesAvailable = 4,
          slotsFree = 6,
          distanceMeters = 120,
        )
      var resolveAttempts = 0
      val snapshots =
        flow {
          emit(emptyList<Station>() to 500)
          emit(listOf(station) to 500)
          emit(listOf(station) to 700)
        }

      val resolution =
        resolveMobileLaunchWhenAvailable(snapshots) { stations, _ ->
          resolveAttempts++
          stations.firstOrNull()?.let { resolved -> LaunchResolution(screen = Screen.StationDetail(resolved.id)) }
        }

      assertEquals(2, resolveAttempts)
      assertEquals(Screen.StationDetail(station.id), resolution.screen)
    }
}
