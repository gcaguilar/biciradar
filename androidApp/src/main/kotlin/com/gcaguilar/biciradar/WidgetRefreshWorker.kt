package com.gcaguilar.biciradar

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class WidgetRefreshWorker(
  context: Context,
  params: WorkerParameters,
) : CoroutineWorker(context, params) {
  override suspend fun doWork(): Result {
    if (!hasAnyWidgets(applicationContext)) {
      cancel(applicationContext)
      return Result.success()
    }

    // Scheduled widget refreshes must not hit the network (plan §I): they render
    // the last persisted snapshot. Fresh data comes from the app foreground and
    // from pushes, which refresh the cache and then trigger this worker.
    return runCatching {
      updateAllWidgets(applicationContext)
      Result.success()
    }.getOrElse {
      if (it is CancellationException) throw it
      Result.retry()
    }
  }

  companion object {
    private const val UNIQUE_WORK_NAME = "widget-refresh-worker"
    private const val IMMEDIATE_WORK_NAME = "widget-refresh-immediate"
    private const val REPEAT_INTERVAL_MINUTES = 15L

    /**
     * Keep widget work scheduling out of widget update callbacks.
     *
     * WorkManager toggles its internal receivers when work is enqueued/cancelled, which can
     * trigger package-changed broadcasts and cause AppWidget update callbacks to fire again.
     * Scheduling from those callbacks previously created an infinite loop.
     */
    fun reconcile(context: Context) {
      if (!hasAnyWidgets(context)) {
        // Avoid initializing WorkManager just to cancel work when no widget is present.
        if (WorkManager.isInitialized()) cancel(context)
        return
      }
      schedule(context)
    }

    fun scheduleImmediate(context: Context) {
      if (!hasAnyWidgets(context)) {
        if (WorkManager.isInitialized()) cancel(context)
        return
      }

      val request =
        OneTimeWorkRequestBuilder<WidgetRefreshWorker>()
          .setConstraints(
            Constraints
              .Builder()
              .setRequiredNetworkType(NetworkType.CONNECTED)
              .build(),
          ).build()
      workManager(context)?.enqueueUniqueWork(
        IMMEDIATE_WORK_NAME,
        ExistingWorkPolicy.KEEP,
        request,
      )
    }

    private fun schedule(context: Context) {
      val request =
        PeriodicWorkRequestBuilder<WidgetRefreshWorker>(REPEAT_INTERVAL_MINUTES, TimeUnit.MINUTES)
          .setConstraints(
            Constraints
              .Builder()
              .setRequiredNetworkType(NetworkType.CONNECTED)
              .build(),
          ).build()
      workManager(context)?.enqueueUniquePeriodicWork(
        UNIQUE_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
      )
    }

    private fun cancel(context: Context) {
      val manager = workManager(context) ?: return
      manager.cancelUniqueWork(UNIQUE_WORK_NAME)
      manager.cancelUniqueWork(IMMEDIATE_WORK_NAME)
    }

    /**
     * Lazily obtains WorkManager via the on-demand [androidx.work.Configuration.Provider]
     * path and keeps the existing recovery for a corrupt WorkManager database.
     */
    private fun workManager(context: Context): WorkManager? =
      runCatching { WorkManager.getInstance(context) }.getOrElse {
        purgeWorkManagerDatabaseFiles(context)
        runCatching { WorkManager.getInstance(context) }.getOrNull()
      }

    private fun purgeWorkManagerDatabaseFiles(context: Context) {
      val baseName = "androidx.work.workdb"
      listOf(baseName, "$baseName-wal", "$baseName-shm").forEach { name ->
        context.deleteDatabase(name)
        context.getDatabasePath(name)?.delete()
      }
    }

    internal fun hasAnyWidgets(context: Context): Boolean {
      val manager = AppWidgetManager.getInstance(context)
      return providers.any { provider ->
        manager.getAppWidgetIds(ComponentName(context, provider)).isNotEmpty()
      }
    }

    internal suspend fun updateAllWidgets(context: Context) {
      if (!hasAnyWidgets(context)) return
      FavoriteStationWidget().updateAll(context)
      NearbyStationsWidget().updateAll(context)
      QuickActionsWidget().updateAll(context)
      CommuteWidget().updateAll(context)
      AllFavoritesWidget().updateAll(context)
    }

    private val providers =
      listOf(
        FavoriteStationWidgetReceiver::class.java,
        NearbyStationsWidgetReceiver::class.java,
        QuickActionsWidgetReceiver::class.java,
        CommuteWidgetReceiver::class.java,
        AllFavoritesWidgetReceiver::class.java,
      )
  }
}
