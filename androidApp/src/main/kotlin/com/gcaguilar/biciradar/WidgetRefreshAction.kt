package com.gcaguilar.biciradar

import android.app.Application
import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Tap-to-refresh for widgets that show a stale or empty state. This is user initiated, so unlike
 * the scheduled [WidgetRefreshWorker] it may hit the network. On failure the cached snapshot is
 * re-rendered, which keeps the explicit stale/empty state instead of inventing fresh numbers.
 */
class RefreshWidgetsCallback : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    try {
      if (!BiziAppGraph.isInitialized()) {
        BiziAppGraph.initialize(context.applicationContext as Application)
      }
      withTimeoutOrNull(REFRESH_TIMEOUT_MS) {
        BiziAppGraph.graph.refreshStationDataIfNeeded.execute(forceRefresh = true)
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      // Fall through: re-render whatever snapshot is cached.
    }
    WidgetRefreshWorker.updateAllWidgets(context)
  }

  private companion object {
    const val REFRESH_TIMEOUT_MS = 8_000L
  }
}

internal fun refreshWidgetsAction(): Action = actionRunCallback<RefreshWidgetsCallback>()
