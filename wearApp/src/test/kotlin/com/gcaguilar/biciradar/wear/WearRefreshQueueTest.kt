package com.gcaguilar.biciradar.wear

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WearRefreshQueueTest {
  @Test
  fun coalescesPendingRequestsAndPreservesForce() =
    runTest {
      val calls = mutableListOf<Boolean>()
      val release = CompletableDeferred<Unit>()
      val queue =
        WearRefreshQueue {
          calls += it
          release.await()
        }
      launch { queue.refresh() }
      launch { queue.refresh() }
      launch { queue.refresh(force = true) }
      runCurrent()
      assertEquals(listOf(false), calls)
      release.complete(Unit)
      runCurrent()
      assertEquals(listOf(false, true), calls)
    }

  @Test
  fun cancelledPendingRequestDoesNotForceAnotherRefresh() =
    runTest {
      val calls = mutableListOf<Boolean>()
      val release = CompletableDeferred<Unit>()
      val queue =
        WearRefreshQueue {
          calls += it
          release.await()
        }
      launch { queue.refresh() }
      val cancelled = launch { queue.refresh(force = true) }
      launch { queue.refresh() }
      runCurrent()
      cancelled.cancelAndJoin()
      release.complete(Unit)
      runCurrent()
      assertEquals(listOf(false, false), calls)
    }

  @Test
  fun cancellingPeriodicOwnerStopsWorkAndTransfersRemainingBatch() =
    runTest {
      val calls = mutableListOf<Boolean>()
      var stopped = false
      val queue =
        WearRefreshQueue { force ->
          calls += force
          if (calls.size == 1) {
            try {
              awaitCancellation()
            } finally {
              stopped = true
            }
          }
        }
      val periodic = launch { queue.refresh() }
      launch { queue.refresh(force = true) }
      runCurrent()
      periodic.cancelAndJoin()
      runCurrent()
      assertTrue(stopped)
      assertEquals(listOf(false, true), calls)
    }
}
