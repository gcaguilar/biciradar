package com.gcaguilar.biciradar.wear

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Each batch runs in its first live caller. Other callers can take over if it leaves. */
internal class WearRefreshQueue(
  private val perform: suspend (Boolean) -> Unit,
) {
  private class Request(
    val force: Boolean,
    val owner: Job,
    var result: Result<Unit>? = null,
  )

  private val worker = Mutex()
  private val pending = mutableSetOf<Request>()

  suspend fun refresh(force: Boolean = false) {
    val request = Request(force, currentCoroutineContext().job)
    synchronized(pending) { pending.add(request) }
    try {
      worker.withLock {
        currentCoroutineContext().ensureActive()
        if (request.result == null) {
          val batch = synchronized(pending) { pending.filter { it.owner.isActive } }
          val result =
            try {
              perform(batch.any { it.force })
              Result.success(Unit)
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (failure: Exception) {
              Result.failure<Unit>(failure)
            }
          synchronized(pending) { pending.removeAll(batch.toSet()) }
          batch.forEach { it.result = result }
        }
        checkNotNull(request.result).getOrThrow()
      }
    } finally {
      synchronized(pending) { pending.remove(request) }
    }
  }
}
