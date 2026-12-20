package com.gcaguilar.biciradar.wear

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.gcaguilar.biciradar.core.City
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

/**
 * Debug-only helper for Wear OS device smoke tests.
 *
 * The watch normally follows the city chosen on the paired phone. Maestro runs on an
 * unpaired emulator, so the runner broadcasts [ACTION_SET_CITY] before launching the app
 * to seed a deterministic city (for example a GBFS 3.0 city such as Madrid).
 */
class WearDebugTestReceiver : BroadcastReceiver() {
  override fun onReceive(
    context: Context,
    intent: Intent,
  ) {
    if (intent.action != ACTION_SET_CITY) return
    val city = intent.getStringExtra(EXTRA_CITY_ID)?.let(City::fromId) ?: return
    val application = context.applicationContext as? Application ?: return
    runBlocking {
      withContext(Dispatchers.IO) {
        if (!WearAppGraph.isInitialized()) {
          WearAppGraph.initialize(application)
        }
        val graph = WearAppGraph.graph
        graph.bootstrapSession.bootstrapLocalData()
        graph.settingsRepository.setSelectedCity(city)
      }
    }
  }

  companion object {
    const val ACTION_SET_CITY = "com.gcaguilar.biciradar.wear.debug.SET_CITY"
    const val EXTRA_CITY_ID = "city_id"
  }
}
