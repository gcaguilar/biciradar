package com.gcaguilar.biciradar.mobileui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.navigation.NavHostController
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationsState
import com.gcaguilar.biciradar.mobileui.navigation.AssistantLaunchRequest
import com.gcaguilar.biciradar.mobileui.navigation.LaunchRouter
import com.gcaguilar.biciradar.mobileui.navigation.MobileLaunchRequest
import com.gcaguilar.biciradar.mobileui.state.AppState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transformWhile

@Composable
private fun rememberLaunchRouter(
  navController: NavHostController,
  appState: AppState,
  launchCoordinator: LaunchCoordinator,
): LaunchRouter =
  remember(navController, appState, launchCoordinator) {
    LaunchRouter(navController, appState, launchCoordinator)
  }

@Composable
internal fun BiziLaunchEffects(
  startupLaunchReady: Boolean,
  appState: AppState,
  launchRequest: MobileLaunchRequest?,
  assistantLaunchRequest: AssistantLaunchRequest?,
  stationsState: StationsState,
  searchRadiusMeters: Int,
  launchCoordinator: LaunchCoordinator,
  navController: NavHostController,
) {
  val launchRouter = rememberLaunchRouter(navController, appState, launchCoordinator)
  val latestStationsState by rememberUpdatedState(stationsState)
  val latestSearchRadiusMeters by rememberUpdatedState(searchRadiusMeters)

  LaunchedEffect(launchRequest) {
    appState.pendingLaunchRequest = launchRequest
  }

  LaunchedEffect(assistantLaunchRequest) {
    appState.pendingAssistantLaunchRequest = assistantLaunchRequest
  }

  // Only restart when readiness or the pending request changes. Station updates are observed
  // inside the effect so resolving a launch (which may have side effects) is never cancelled or
  // replayed just because the station list emits again.
  LaunchedEffect(startupLaunchReady, appState.pendingLaunchRequest) {
    if (!startupLaunchReady) return@LaunchedEffect
    val request = appState.pendingLaunchRequest ?: return@LaunchedEffect
    val resolution =
      resolveMobileLaunchWhenAvailable(
        stationSnapshots = snapshotFlow { latestStationsState.stations to latestSearchRadiusMeters },
      ) { stations, searchRadius ->
        launchCoordinator.resolveMobileLaunch(
          request = request,
          stations = stations,
          searchRadiusMeters = searchRadius,
        )
      }
    launchRouter.applyResolution(resolution)
    if (appState.pendingLaunchRequest == request) {
      appState.pendingLaunchRequest = null
    }
  }

  LaunchedEffect(startupLaunchReady, appState.pendingAssistantLaunchRequest) {
    if (!startupLaunchReady) return@LaunchedEffect
    val request = appState.pendingAssistantLaunchRequest ?: return@LaunchedEffect
    val resolution =
      launchCoordinator.resolveAssistantLaunch(
        request = request,
        stations = latestStationsState.stations,
      )
    launchRouter.applyResolution(resolution)
    if (appState.pendingAssistantLaunchRequest == request) {
      appState.pendingAssistantLaunchRequest = null
    }
  }
}

/**
 * Retries [resolve] as station snapshots arrive until it returns a resolution, then stops
 * collecting so a resolved launch cannot run its side effects more than once.
 */
internal suspend fun resolveMobileLaunchWhenAvailable(
  stationSnapshots: Flow<Pair<List<Station>, Int>>,
  resolve: suspend (stations: List<Station>, searchRadiusMeters: Int) -> LaunchResolution?,
): LaunchResolution =
  stationSnapshots
    .transformWhile { (stations, searchRadiusMeters) ->
      val resolution = resolve(stations, searchRadiusMeters)
      if (resolution != null) {
        emit(resolution)
        false
      } else {
        true
      }
    }.first()
