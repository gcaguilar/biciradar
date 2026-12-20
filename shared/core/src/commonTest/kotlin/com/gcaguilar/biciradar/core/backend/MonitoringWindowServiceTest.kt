package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.NoOpLogger
import com.gcaguilar.biciradar.core.SurfaceMonitoringKind
import com.gcaguilar.biciradar.core.TripMonitoringFailure
import com.gcaguilar.biciradar.core.auth.AuthTokenProvider
import com.gcaguilar.biciradar.core.auth.NoOpAuthProvider
import com.gcaguilar.biciradar.core.push.DeviceTokenProvider
import com.gcaguilar.biciradar.core.push.NoOpDeviceTokenProvider
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.expectSuccess
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MonitoringWindowServiceTest {
  @Test
  fun `classification maps permanent statuses and retryable failures`() {
    for (status in listOf(400, 401, 403, 404, 409, 410)) {
      assertEquals(
        LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE,
        classifyLiveActivityRegistrationFailure(BackendException("failed", status = status)),
        "status=$status",
      )
    }
    for (status in listOf(408, 425, 429, 500, 502, 503, 504, 418)) {
      assertEquals(
        LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
        classifyLiveActivityRegistrationFailure(BackendException("failed", status = status)),
        "status=$status",
      )
    }
    assertEquals(
      LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
      classifyLiveActivityRegistrationFailure(BackendException("offline", status = null)),
    )
    assertEquals(
      LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
      classifyLiveActivityRegistrationFailure(IllegalStateException("unexpected")),
    )
    assertFailsWith<CancellationException> {
      classifyLiveActivityRegistrationFailure(CancellationException("cancelled"))
    }
  }

  @Test
  fun `register token returns registered code on success`() =
    runTest {
      val code = service().registerLiveActivityToken("window-1", "token-1")

      assertEquals(LIVE_ACTIVITY_TOKEN_REGISTERED, code)
    }

  @Test
  fun `register token sends push environment and locale from device provider`() =
    runTest {
      val captured = mutableListOf<String>()
      val httpClient =
        HttpClient(
          MockEngine { request ->
            captured += request.body.toByteArray().decodeToString()
            respond(content = "{}", status = HttpStatusCode.OK)
          },
        ) { expectSuccess = true }

      val code =
        serviceWithClient(
          httpClient = httpClient,
          configured = true,
          deviceTokenProvider = fixedDeviceTokenProvider(locale = "ca", pushEnvironment = "sandbox"),
        ).registerLiveActivityToken("window-1", "token-1")

      assertEquals(LIVE_ACTIVITY_TOKEN_REGISTERED, code)
      assertEquals(1, captured.size)
      val body = Json.parseToJsonElement(captured.single()).jsonObject
      assertEquals("token-1", body.getValue("pushToken").jsonPrimitive.content)
      assertEquals("sandbox", body.getValue("pushEnvironment").jsonPrimitive.content)
      assertEquals("ca", body.getValue("locale").jsonPrimitive.content)
    }

  @Test
  fun `register token omits invalid context while still registering`() =
    runTest {
      val captured = mutableListOf<String>()
      val httpClient =
        HttpClient(
          MockEngine { request ->
            captured += request.body.toByteArray().decodeToString()
            respond(content = "{}", status = HttpStatusCode.OK)
          },
        ) { expectSuccess = true }

      val cases =
        listOf(
          fixedDeviceTokenProvider(locale = "es", pushEnvironment = "staging"),
          fixedDeviceTokenProvider(locale = "   ", pushEnvironment = "production"),
          fixedDeviceTokenProvider(locale = "x".repeat(65), pushEnvironment = "production"),
          fixedDeviceTokenProvider(locale = null, pushEnvironment = "production"),
        )

      for (provider in cases) {
        val code =
          serviceWithClient(
            httpClient = httpClient,
            configured = true,
            deviceTokenProvider = provider,
          ).registerLiveActivityToken("window-1", "token-1")
        assertEquals(LIVE_ACTIVITY_TOKEN_REGISTERED, code)
      }

      assertEquals(4, captured.size)
      val bodies = captured.map { Json.parseToJsonElement(it).jsonObject }
      assertFalse(bodies[0].containsKey("pushEnvironment"))
      assertEquals("es", bodies[0].getValue("locale").jsonPrimitive.content)
      assertEquals("production", bodies[1].getValue("pushEnvironment").jsonPrimitive.content)
      assertFalse(bodies[1].containsKey("locale"))
      assertEquals("production", bodies[2].getValue("pushEnvironment").jsonPrimitive.content)
      assertFalse(bodies[2].containsKey("locale"))
      assertEquals("production", bodies[3].getValue("pushEnvironment").jsonPrimitive.content)
      assertFalse(bodies[3].containsKey("locale"))
      assertTrue(bodies.all { it.getValue("pushToken").jsonPrimitive.content == "token-1" })
    }

  @Test
  fun `permanent http statuses return permanent code`() =
    runTest {
      for (status in listOf(400, 401, 403, 404, 409, 410)) {
        val code =
          service(httpStatus = HttpStatusCode.fromValue(status))
            .registerLiveActivityToken("window-1", "token-1")

        assertEquals(LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE, code, "status=$status")
      }
    }

  @Test
  fun `rate limit server and network failures return retryable code`() =
    runTest {
      assertEquals(
        LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
        service(httpStatus = HttpStatusCode.TooManyRequests).registerLiveActivityToken("window-1", "token-1"),
      )
      assertEquals(
        LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
        service(httpStatus = HttpStatusCode.InternalServerError).registerLiveActivityToken("window-1", "token-1"),
      )

      val networkService =
        serviceWithClient(
          HttpClient(MockEngine { throw IllegalStateException("offline") }) { expectSuccess = true },
          configured = true,
        )
      assertEquals(
        LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
        networkService.registerLiveActivityToken("window-1", "token-1"),
      )
    }

  @Test
  fun `unconfigured backend and blank inputs return documented codes`() =
    runTest {
      var requests = 0
      val unconfigured =
        serviceWithClient(
          HttpClient(
            MockEngine {
              requests += 1
              respond("{}", HttpStatusCode.OK)
            },
          ) { expectSuccess = true },
          configured = false,
        )

      assertEquals(
        LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE,
        unconfigured.registerLiveActivityToken("window-1", "token-1"),
      )
      assertEquals(0, requests)

      val configured = service()
      assertEquals(
        LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE,
        configured.registerLiveActivityToken("window-1", "   "),
      )
      assertEquals(
        LIVE_ACTIVITY_TOKEN_PERMANENT_FAILURE,
        configured.registerLiveActivityToken("   ", "token-1"),
      )
    }

  @Test
  fun `cancellation is rethrown by register token`() =
    runTest {
      val cancelling =
        serviceWithClient(
          HttpClient(MockEngine { throw CancellationException("cancelled") }) { expectSuccess = true },
          configured = true,
        )

      assertFailsWith<CancellationException> {
        cancelling.registerLiveActivityToken("window-1", "token-1")
      }
    }

  @Test
  fun `default interface implementation stays retryable for fakes`() =
    runTest {
      val fake =
        object : MonitoringWindowService {
          override suspend fun start(
            stationId: String,
            durationSeconds: Int,
            kind: SurfaceMonitoringKind,
            threshold: Int?,
          ): MonitoringWindowStart = MonitoringWindowStart.Failed(TripMonitoringFailure.BackendUnavailable)

          override suspend fun cancel(windowId: String) = Unit
        }

      assertEquals(LIVE_ACTIVITY_TOKEN_RETRYABLE_FAILURE, fake.registerLiveActivityToken("window-1", "token-1"))
    }

  private fun service(httpStatus: HttpStatusCode = HttpStatusCode.OK): MonitoringWindowServiceImpl =
    serviceWithClient(
      HttpClient(MockEngine { respond(content = "{}", status = httpStatus) }) { expectSuccess = true },
      configured = true,
    )

  private fun serviceWithClient(
    httpClient: HttpClient,
    configured: Boolean,
    deviceTokenProvider: DeviceTokenProvider = NoOpDeviceTokenProvider,
  ): MonitoringWindowServiceImpl =
    MonitoringWindowServiceImpl(
      apiClient =
        BiciRadarApiClient(
          httpClient = httpClient,
          json = Json,
          config = BackendConfig("https://api.example.com".takeIf { configured }),
          tokenProvider = AuthTokenProvider { null },
          logger = NoOpLogger,
        ),
      authProvider = NoOpAuthProvider,
      settingsRepository = FakeSettingsRepository(),
      deviceTokenProvider = deviceTokenProvider,
    )

  private fun fixedDeviceTokenProvider(
    locale: String?,
    pushEnvironment: String,
  ): DeviceTokenProvider =
    object : DeviceTokenProvider {
      override val platform: String = "ios"
      override val appId: String? = "com.gcaguilar.biciradar.ios"
      override val locale: String? = locale
      override val pushEnvironment: String = pushEnvironment
      override val identifierIsFid: Boolean = true

      override suspend fun currentToken(): String = "fid-1"
    }
}
