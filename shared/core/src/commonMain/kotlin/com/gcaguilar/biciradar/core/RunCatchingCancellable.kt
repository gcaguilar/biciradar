package com.gcaguilar.biciradar.core

import kotlinx.coroutines.CancellationException

internal inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
  runCatching(block).onFailure { if (it is CancellationException) throw it }
