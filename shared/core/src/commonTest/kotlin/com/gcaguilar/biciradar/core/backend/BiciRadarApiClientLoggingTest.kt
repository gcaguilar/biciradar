package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.LogLevel
import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.auth.AuthTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BiciRadarApiClientLoggingTest {
  @Test
  fun `redaction removes sensitive token fields and preserves diagnostics`() {
    val body =
      """
      {
        "platform": "ios",
        "appId": "com.example.app",
        "token": "fcm-secret-value",
        "fid": "fid-secret-value",
        "widgetPushToken": "widget-secret-value",
        "nested": {
          "pushToken": "activity-secret-value",
          "name": "Plaza España"
        },
        "list": [
          {"pushToken": "nested-secret-value"}
        ]
      }
      """.trimIndent()

    val redacted = redactSensitiveJsonFields(body)

    val secrets =
      listOf(
        "fcm-secret-value",
        "fid-secret-value",
        "widget-secret-value",
        "activity-secret-value",
        "nested-secret-value",
      )
    for (secret in secrets) {
      assertFalse(redacted.contains(secret), "secret leaked: $secret")
    }
    assertTrue(redacted.contains("\"platform\":\"ios\""))
    assertTrue(redacted.contains("\"appId\":\"com.example.app\""))
    assertTrue(redacted.contains("\"name\":\"Plaza España\""))
    assertTrue(redacted.contains("\"token\":\"***\""))
    assertTrue(redacted.contains("\"fid\":\"***\""))
    assertTrue(redacted.contains("\"widgetPushToken\":\"***\""))
    assertTrue(redacted.contains("\"pushToken\":\"***\""))
  }

  @Test
  fun `non json body is never logged raw`() {
    val body = "token=fcm-secret-value&fid=fid-secret-value"

    val redacted = redactSensitiveJsonFields(body)

    assertEquals("<redacted>", redacted)
    assertFalse(redacted.contains("secret"))
  }

  @Test
  fun `device registration logs keep method and path but redact every token`() =
    runTest {
      val logger = RecordingLogger()
      val client =
        BiciRadarApiClient(
          httpClient = HttpClient(MockEngine { respond(content = "{}", status = HttpStatusCode.OK) }),
          json = Json,
          config = BackendConfig("https://api.example.com"),
          tokenProvider = AuthTokenProvider { "bearer-secret-token" },
          logger = logger,
        )

      client.registerDevice(
        RegisterDeviceRequest(
          token = "fcm-secret-token",
          fid = "fid-secret-token",
          platform = "android",
          appId = "com.example.app",
          locale = "es",
          pushEnvironment = "production",
          widgetPushToken = "widget-secret-token",
        ),
      )

      val allLogs = logger.messages.joinToString("\n")
      for (secret in listOf("fcm-secret-token", "fid-secret-token", "widget-secret-token", "bearer-secret-token")) {
        assertFalse(allLogs.contains(secret), "secret leaked: $secret")
      }
      assertTrue(allLogs.contains("POST https://api.example.com/v1/devices"))
      assertTrue(allLogs.contains("(bearer=yes)"))
      assertTrue(allLogs.contains("\"platform\":\"android\""))
      assertTrue(allLogs.contains("\"appId\":\"com.example.app\""))
      assertTrue(allLogs.contains("\"token\":\"***\""))
      assertTrue(allLogs.contains("\"fid\":\"***\""))
      assertTrue(allLogs.contains("\"widgetPushToken\":\"***\""))
    }

  @Test
  fun `live activity token registration logs redact pushToken and keep window path`() =
    runTest {
      val logger = RecordingLogger()
      val client =
        BiciRadarApiClient(
          httpClient = HttpClient(MockEngine { respond(content = "{}", status = HttpStatusCode.OK) }),
          json = Json,
          config = BackendConfig("https://api.example.com"),
          tokenProvider = AuthTokenProvider { null },
          logger = logger,
        )

      client.registerLiveActivityToken(
        windowId = "window-42",
        request =
          LiveActivityPushTokenRequest(
            pushToken = "activity-secret-token",
            pushEnvironment = "sandbox",
            locale = "es",
          ),
      )

      val allLogs = logger.messages.joinToString("\n")
      assertFalse(allLogs.contains("activity-secret-token"))
      assertTrue(allLogs.contains("PUT https://api.example.com/v1/monitoring-windows/window-42/live-activity-token"))
      assertTrue(allLogs.contains("\"pushToken\":\"***\""))
      assertTrue(allLogs.contains("\"pushEnvironment\":\"sandbox\""))
      assertTrue(allLogs.contains("\"locale\":\"es\""))
      assertEquals(1, logger.messages.count { it.contains("body=") })
    }
}

private class RecordingLogger : Logger {
  val messages = mutableListOf<String>()

  override fun log(
    level: LogLevel,
    tag: String,
    message: String,
    throwable: Throwable?,
  ) {
    messages += message
  }
}
