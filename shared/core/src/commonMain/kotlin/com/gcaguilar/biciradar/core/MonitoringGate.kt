package com.gcaguilar.biciradar.core

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Only adjacent identical starts share the first caller's result, including failure or cancellation. */
internal class MonitoringGate<K, R> {
  private class Request<K, R>(
    val key: K?,
    val result: CompletableDeferred<R> = CompletableDeferred(),
  )

  private val tail = MutableStateFlow<Request<K, R>?>(null)
  private val mutex = Mutex()

  suspend fun withLock(
    key: K?,
    action: suspend () -> R,
  ): R {
    val request = Request<K, R>(key)
    while (true) {
      val previous = tail.value
      if (key != null && previous != null && previous.key == key && !previous.result.isCompleted) {
        return previous.result.await()
      }
      if (tail.compareAndSet(previous, request)) break
    }
    try {
      return mutex.withLock { action() }.also { request.result.complete(it) }
    } catch (failure: Throwable) {
      request.result.completeExceptionally(failure)
      throw failure
    } finally {
      tail.compareAndSet(request, null)
    }
  }
}
