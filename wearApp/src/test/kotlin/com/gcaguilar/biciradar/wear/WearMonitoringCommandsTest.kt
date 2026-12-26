package com.gcaguilar.biciradar.wear

import com.gcaguilar.biciradar.core.WatchMonitoringCommandResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WearMonitoringCommandsTest {
  @Test
  fun concurrentFavoriteTapsSendOneStart() =
    runTest {
      val release = CompletableDeferred<Unit>()
      var starts = 0
      var active = false
      val commands =
        WearMonitoringCommands(
          isActive = { active },
          sendStart = { _, _ ->
            starts++
            release.await()
            active = true
          },
          sendStop = {},
        )
      repeat(2) { launch { commands.start("A") } }
      runCurrent()
      release.complete(Unit)
      runCurrent()
      assertEquals(1, starts)
    }

  @Test
  fun failuresOnlyClearTheMatchingAttemptOnce() =
    runTest {
      val active = mutableMapOf<String, String>()
      val commands =
        WearMonitoringCommands(
          isActive = active::containsKey,
          sendStart = { station, id -> active[station] = id },
          sendStop = { active.clear() },
        )
      commands.start("A")
      val old = WatchMonitoringCommandResult("A", false, requestId = active.getValue("A"))
      commands.stop()
      commands.start("A")
      commands.start("B")
      commands.onResult(old) { error("stale response") }
      val current = old.copy(requestId = active.getValue("A"))
      commands.onResult(current) { active.remove(it) }
      assertEquals(setOf("B"), active.keys)
      commands.onResult(current) { error("duplicate response") }
    }
}
