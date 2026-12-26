package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.Routine
import com.gcaguilar.biciradar.core.StationHourlyPattern
import com.gcaguilar.biciradar.core.auth.AuthTokenProvider
import com.gcaguilar.biciradar.core.logHttpFailure
import com.gcaguilar.biciradar.core.logNetworkFailure
import com.gcaguilar.biciradar.core.runCatchingCancellable
import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Raised for transport, protocol or error-status failures against `/v1`. */
class BackendException(
  message: String,
  cause: Throwable? = null,
  /** HTTP status when the failure came from an error response. */
  val status: Int? = null,
) : Exception(message, cause)

/**
 * Thin client for the BiciRadar `/v1` API. Reuses the shared [HttpClient] and
 * [Json]; the bearer token comes from [tokenProvider]. Every call is a no-op
 * guard when the backend is not configured.
 */
class BiciRadarApiClient(
  private val httpClient: HttpClient,
  private val json: Json,
  private val config: BackendConfig,
  private val tokenProvider: AuthTokenProvider,
  private val logger: Logger,
) : RoutineBackendApi,
  UsagePatternsBackendApi,
  AccountBackendApi {
  override val isConfigured: Boolean get() = config.isConfigured

  /** Keep a multi-request sync on the credentials that owned its snapshot. */
  internal fun forAccessToken(token: String?): BiciRadarApiClient =
    BiciRadarApiClient(httpClient, json, config, AuthTokenProvider { token }, logger)

  override suspend fun deleteAccount() {
    requireConfigured()
    execute(HttpMethod.Delete, "/v1/me", null)
  }

  override suspend fun listRoutines(): List<RoutineDto> {
    requireConfigured()
    val body = execute(HttpMethod.Get, "/v1/routines", null)
    return json.decodeFromString(RoutinesResponse.serializer(), body).routines
  }

  override suspend fun upsertRoutine(routine: Routine): RoutineDto {
    requireConfigured()
    val body =
      execute(HttpMethod.Post, "/v1/routines", json.encodeToString(RoutineDto.serializer(), routine.toRoutineDto()))
    return json.decodeFromString(RoutineDto.serializer(), body)
  }

  override suspend fun deleteRoutine(id: String) {
    requireConfigured()
    execute(HttpMethod.Delete, "/v1/routines/${encodePath(id)}", null)
  }

  suspend fun registerDevice(request: RegisterDeviceRequest) {
    requireConfigured()
    execute(
      HttpMethod.Post,
      "/v1/devices",
      json.encodeToString(RegisterDeviceRequest.serializer(), request),
    )
  }

  suspend fun putSubscriptions(subscriptions: List<SubscriptionDto>): List<SubscriptionDto> {
    requireConfigured()
    val body =
      execute(
        HttpMethod.Put,
        "/v1/subscriptions",
        json.encodeToString(ReplaceSubscriptionsRequest.serializer(), ReplaceSubscriptionsRequest(subscriptions)),
      )
    return json.decodeFromString(SubscriptionsResponse.serializer(), body).subscriptions
  }

  suspend fun startMonitoringWindow(request: StartMonitoringWindowRequest): String {
    requireConfigured()
    val body =
      execute(
        HttpMethod.Post,
        "/v1/monitoring-windows",
        json.encodeToString(StartMonitoringWindowRequest.serializer(), request),
      )
    return json.decodeFromString(MonitoringWindowResponse.serializer(), body).id
  }

  suspend fun cancelMonitoringWindow(id: String) {
    requireConfigured()
    execute(HttpMethod.Delete, "/v1/monitoring-windows/${encodePath(id)}", null)
  }

  /**
   * Binds the iOS Live Activity push token to an open monitoring window so the
   * backend can send the terminal ActivityKit update when the condition fires.
   */
  suspend fun registerLiveActivityToken(
    windowId: String,
    request: LiveActivityPushTokenRequest,
  ) {
    requireConfigured()
    execute(
      HttpMethod.Put,
      "/v1/monitoring-windows/${encodePath(windowId)}/live-activity-token",
      json.encodeToString(LiveActivityPushTokenRequest.serializer(), request),
    )
  }

  /**
   * Rolling 7-day hourly patterns for one station. The endpoint is public, so
   * no token is required (the shared [execute] still attaches one when signed
   * in, which the backend ignores).
   */
  override suspend fun fetchPatterns(
    cityId: String,
    stationId: String,
  ): List<StationHourlyPattern> {
    requireConfigured()
    val path = "/v1/cities/${encodePath(cityId)}/stations/${encodePath(stationId)}/patterns"
    val body =
      try {
        execute(HttpMethod.Get, path, null)
      } catch (failure: BackendException) {
        throw failure.toPatternsFailure(cityId)
      }
    return json
      .decodeFromString(ListSerializer(UsagePatternDto.serializer()), body)
      .map { it.toStationHourlyPattern() }
  }

  private fun requireConfigured() {
    if (!config.isConfigured) {
      logger.warn(TAG, "Backend is not configured: /v1 calls are disabled")
      throw BackendException("Backend is not configured")
    }
  }

  private suspend fun execute(
    method: HttpMethod,
    path: String,
    jsonBody: String?,
  ): String {
    val token = tokenProvider.accessToken()?.takeIf { it.isNotBlank() }
    val url = config.url(path)
    logger.debug(TAG, "-> ${method.value} $url (bearer=${if (token != null) "yes" else "no"})")
    jsonBody?.let { logger.debug(TAG, "   body=${redactSensitiveJsonFields(it, json)}") }
    return try {
      val response =
        httpClient.request(url) {
          this.method = method
          if (jsonBody != null) {
            contentType(ContentType.Application.Json)
            setBody(jsonBody)
          }
          token?.let { bearerAuth(it) }
        }
      val body = response.bodyAsText()
      logger.debug(TAG, "<- ${response.status.value} ${method.value} $path")
      body
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (responseError: ResponseException) {
      val message = errorMessage(responseError)
      val status = responseError.response.status.value
      logger.logHttpFailure(
        TAG,
        "<- $status ${method.value} $path: $message",
        status,
        responseError,
      )
      throw BackendException(message, responseError, status)
    } catch (error: Throwable) {
      logger.logNetworkFailure(
        TAG,
        "<- no response for ${method.value} $path: ${error::class.simpleName}: ${error.message}",
        error,
      )
      throw BackendException(error.message ?: "Backend request failed", error)
    }
  }

  private suspend fun errorMessage(exception: ResponseException): String {
    val body = runCatchingCancellable { exception.response.bodyAsText() }.getOrNull()
    val decoded =
      body
        ?.takeIf { it.isNotBlank() }
        ?.let { runCatching { json.decodeFromString(ErrorResponse.serializer(), it) }.getOrNull() }
    return decoded?.message ?: "Backend request failed (${exception.response.status.value})"
  }

  private fun encodePath(value: String): String =
    buildString {
      value.forEach { char ->
        if (char.isLetterOrDigit() || char in "-._~") {
          append(char)
        } else {
          append('%')
          append(
            char.code
              .toString(16)
              .uppercase()
              .padStart(2, '0'),
          )
        }
      }
    }
}

/** Log tag for every `/v1` request made from the app. */
private const val TAG = "BiciRadarApi"

private const val REDACTED_JSON_BODY = "<redacted>"

private val SENSITIVE_JSON_LOG_KEYS =
  setOf(
    "token",
    "pushtoken",
    "widgetpushtoken",
    "fid",
  )

/**
 * Redacta campos con tokens secretos (`token`, `pushToken`,
 * `widgetPushToken`, `fid`) antes de escribir un cuerpo JSON en logs de
 * diagnóstico. Los campos no sensibles se conservan para poder depurar la
 * petición; si el cuerpo no es JSON válido no se loguea en claro.
 */
internal fun redactSensitiveJsonFields(
  body: String,
  json: Json = Json,
): String =
  runCatching {
    val element = json.parseToJsonElement(body)
    when (element) {
      is JsonObject, is JsonArray -> {
        json.encodeToString(JsonElement.serializer(), element.redactSensitiveFields())
      }

      else -> {
        REDACTED_JSON_BODY
      }
    }
  }.getOrElse { REDACTED_JSON_BODY }

private fun JsonElement.redactSensitiveFields(): JsonElement =
  when (this) {
    is JsonObject -> {
      JsonObject(
        mapValues { (key, value) ->
          if (key.lowercase() in SENSITIVE_JSON_LOG_KEYS) {
            JsonPrimitive("***")
          } else {
            value.redactSensitiveFields()
          }
        },
      )
    }

    is JsonArray -> {
      JsonArray(map { it.redactSensitiveFields() })
    }

    else -> {
      this
    }
  }
