package com.gcaguilar.biciradar

import android.app.Application
import androidx.work.Configuration

class BiciRadarApplication :
  Application(),
  Configuration.Provider {
  override fun onCreate() {
    super.onCreate()
    BiziAppGraph.initialize(this)
  }

  /**
   * WorkManager stays uninitialized until something actually needs it (widget scheduling,
   * FCM-triggered refreshes or a scheduled job waking the process). The previous eager
   * `WorkManager.initialize` + widget reconciliation ran the WorkManager database and class
   * verification synchronously on the cold-start critical path.
   */
  override val workManagerConfiguration: Configuration
    get() = Configuration.Builder().build()
}
