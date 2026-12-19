package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.backend.BackendException
import com.gcaguilar.biciradar.core.geo.GeoError
import kotlinx.coroutines.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkFailureReportingTest {
  @Test
  fun `server and unexpected failures are reported`() {
    assertTrue(shouldReportFailure(BackendException("server error", status = 500)))
    assertTrue(shouldReportFailure(BackendException("gateway timeout", status = 503)))
    assertTrue(shouldReportFailure(IllegalStateException("parse or programming bug")))
    assertTrue(shouldReportFailure(GeoError.Server(500, "server error")))
    assertTrue(shouldReportFailure(BackendException("unknown transport error", IllegalArgumentException("bad"))))
  }

  @Test
  fun `expected offline client and cancellation failures are not reported`() {
    assertFalse(shouldReportFailure(BackendException("bad request", status = 400)))
    assertFalse(shouldReportFailure(BackendException("not found", status = 404)))
    assertFalse(shouldReportFailure(BackendException("rate limited", status = 429)))
    assertFalse(shouldReportFailure(GeoError.Server(404, "not found")))
    assertFalse(shouldReportFailure(UnknownHostException()))
    assertFalse(shouldReportFailure(ConnectException()))
    assertFalse(shouldReportFailure(BackendException("offline", ConnectException())))
    assertFalse(shouldReportFailure(CancellationException("cancelled")))
  }

  @Test
  fun `logger reports non-fatals only for unexpected failures`() {
    val logger = RecordingLogger()
    logger.logNetworkFailure("Test", "offline", ConnectException())
    logger.logNetworkFailure("Test", "server", BackendException("server", status = 500))

    assertEquals(
      listOf(LogLevel.Warning, LogLevel.Error),
      logger.levels,
    )
  }

  @Test
  fun `http failures report server errors but not client errors`() {
    val logger = RecordingLogger()
    logger.logHttpFailure("Test", "client", 404)
    logger.logHttpFailure("Test", "server", 500)

    assertEquals(
      listOf(LogLevel.Warning, LogLevel.Error),
      logger.levels,
    )
  }
}

private class RecordingLogger : Logger {
  val levels = mutableListOf<LogLevel>()

  override fun log(
    level: LogLevel,
    tag: String,
    message: String,
    throwable: Throwable?,
  ) {
    levels += level
  }
}

private class UnknownHostException : Exception()

private class ConnectException : Exception()
