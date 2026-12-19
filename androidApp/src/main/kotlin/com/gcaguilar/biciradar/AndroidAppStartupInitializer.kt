package com.gcaguilar.biciradar

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.startup.Initializer

class AndroidAppStartupInitializer : Initializer<Unit> {
  override fun create(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return

    val notificationManager = context.getSystemService(NotificationManager::class.java) ?: return
    // Channel the backend names in its FCM messages; without it Android falls
    // back to the generic "Miscellaneous" channel and loses the heads-up alert.
    // It must exist before an FCM alert is displayed, so keep this single channel
    // in the startup initializer. The trip channel is created lazily by
    // AndroidLocalNotifier before posting, and monitoring has its own service channel.
    val alertsChannel =
      NotificationChannel(
        BACKEND_ALERTS_CHANNEL_ID,
        "BiciRadar avisos",
        NotificationManager.IMPORTANCE_HIGH,
      ).apply {
        description = "Avisos de estaciones llenas o vacías enviados por el servidor"
      }
    notificationManager.createNotificationChannel(alertsChannel)
  }

  override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()

  private companion object {
    const val BACKEND_ALERTS_CHANNEL_ID = "biciradar_alerts"
  }
}
