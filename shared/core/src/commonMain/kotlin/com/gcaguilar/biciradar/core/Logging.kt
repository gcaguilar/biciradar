package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.backend.BackendException
import com.gcaguilar.biciradar.core.geo.GeoError
import io.ktor.client.plugins.ResponseException
import kotlinx.coroutines.CancellationException

enum class LogLevel {
  Debug,
  Info,
  Warning,
  Error,
}

/**
 * Platform-specific crashlytics reporter.
 *
 * On Android: sends non-fatals to Firebase Crashlytics.
 * On iOS: delegates to a Swift bridge that calls Crashlytics SDK.
 * On Desktop/JVM: no-op (no crashlytics SDK available).
 */
interface CrashlyticsReporter {
  fun reportNonFatal(throwable: Throwable)
}

object NoOpCrashlyticsReporter : CrashlyticsReporter {
  override fun reportNonFatal(throwable: Throwable) = Unit
}

interface Logger {
  fun log(
    level: LogLevel,
    tag: String,
    message: String,
    throwable: Throwable? = null,
  )

  fun debug(
    tag: String,
    message: String,
  ) = log(LogLevel.Debug, tag, message)

  fun info(
    tag: String,
    message: String,
  ) = log(LogLevel.Info, tag, message)

  fun warn(
    tag: String,
    message: String,
    throwable: Throwable? = null,
  ) = log(LogLevel.Warning, tag, message, throwable)

  fun error(
    tag: String,
    message: String,
    throwable: Throwable? = null,
  ) = log(LogLevel.Error, tag, message, throwable)
}

object NoOpLogger : Logger {
  override fun log(
    level: LogLevel,
    tag: String,
    message: String,
    throwable: Throwable?,
  ) = Unit
}

/** Network/transport exceptions that are expected when offline or slow and should not page Crashlytics. */
private val expectedNetworkFailureNames =
  setOf(
    "IOException",
    "SocketException",
    "ConnectException",
    "UnknownHostException",
    "NoRouteToHostException",
    "SocketTimeoutException",
    "ConnectTimeoutException",
    "HttpRequestTimeoutException",
    "TimeoutCancellationException",
    "UnresolvedAddressException",
  )

/** 4xx responses are client/API outcomes; 5xx and unexpected statuses deserve a non-fatal report. */
internal fun isExpectedHttpFailureStatus(status: Int): Boolean = status in 400..499

/**
 * Returns false for expected failures (cancellation, offline/timeout transport errors and 4xx
 * responses). Everything else — server errors, parse/programming failures and unknown errors —
 * should be surfaced as a Crashlytics non-fatal.
 */
internal fun shouldReportFailure(throwable: Throwable): Boolean {
  var current: Throwable? = throwable
  while (current != null) {
    if (current is CancellationException) return false
    if (current is ResponseException && isExpectedHttpFailureStatus(current.response.status.value)) {
      return false
    }
    if (current is BackendException && current.status?.let(::isExpectedHttpFailureStatus) == true) {
      return false
    }
    if (current is GeoError.Server && isExpectedHttpFailureStatus(current.statusCode)) return false
    if (current::class.simpleName in expectedNetworkFailureNames) return false
    current = current.cause
  }
  return true
}

/**
 * Routes expected failures to WARNING (logcat only) and unexpected/server failures to ERROR
 * (which Android maps to Crashlytics non-fatals).
 */
internal fun Logger.logNetworkFailure(
  tag: String,
  message: String,
  throwable: Throwable,
) {
  if (shouldReportFailure(throwable)) {
    error(tag, message, throwable)
  } else {
    warn(tag, message, throwable)
  }
}

/**
 * HTTP response counterpart of [logNetworkFailure] when only the status code is available.
 */
internal fun Logger.logHttpFailure(
  tag: String,
  message: String,
  statusCode: Int,
  throwable: Throwable? = null,
) {
  if (isExpectedHttpFailureStatus(statusCode)) {
    warn(tag, message, throwable)
  } else {
    error(tag, message, throwable)
  }
}
