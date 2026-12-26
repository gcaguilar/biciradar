package com.gcaguilar.biciradar.wear

import com.gcaguilar.biciradar.core.WatchMonitoringCommandResult
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

internal class WearMonitoringCommands(
  private val isActive: (String) -> Boolean,
  private val sendStart: suspend (String, String) -> Unit,
  private val sendStop: suspend (String?) -> Unit,
) {
  private val mutex = Mutex()
  private val pendingIds = mutableMapOf<String, String>()

  suspend fun start(stationId: String) {
    mutex.withLock {
      if (!isActive(stationId)) startLocked(stationId)
    }
  }

  suspend fun toggle(stationId: String) {
    mutex.withLock {
      if (isActive(stationId)) {
        stopLocked(stationId)
      } else {
        startLocked(stationId)
      }
    }
  }

  suspend fun stop() {
    mutex.withLock { stopLocked(null) }
  }

  private suspend fun stopLocked(stationId: String?) {
    if (stationId == null) pendingIds.clear() else pendingIds.remove(stationId)
    sendStop(stationId)
  }

  private suspend fun startLocked(stationId: String) {
    val id = UUID.randomUUID().toString()
    sendStart(stationId, id)
    pendingIds[stationId] = id
  }

  suspend fun onResult(
    result: WatchMonitoringCommandResult,
    onFailure: suspend (String) -> Unit,
  ) {
    mutex.withLock {
      val station = result.stationId ?: return
      val id = pendingIds[station] ?: return
      if (result.requestId != id) return
      pendingIds.remove(station)
      if (!result.success && isActive(station)) onFailure(station)
    }
  }
}
