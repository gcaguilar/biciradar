package com.gcaguilar.biciradar.core.geo

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.geo.InstallationIdentityRepository.Companion.BASE_URL
import com.gcaguilar.biciradar.core.logHttpFailure
import com.gcaguilar.biciradar.core.logNetworkFailure
import com.gcaguilar.biciradar.core.runCatchingCancellable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.headers
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

/**
 * Low-level geo API client for datosbizi.com.
 *
 * Handles:
 * - Attaching `Authorization: Bearer <token>` and `X-Installation-Id` headers.
 * - One automatic retry on HTTP 401 (force-refreshes the token).
 */
interface GeoApi {
  /**
   * Searches for geographic locations matching [query].
   */
  suspend fun search(query: String): List<GeoResult>

  /** Reverse-geocodes a coordinate to a human-readable address. */
  suspend fun reverseGeocode(location: GeoPoint): GeoResult?
}

/**
 * Implementación de GeoApi.
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class GeoApiImpl(
  private val httpClient: HttpClient,
  private val json: Json,
  private val tokenManager: TokenManager,
  private val identityRepo: InstallationIdentityRepository,
  private val requestSigner: RequestSigner,
  private val logger: Logger = com.gcaguilar.biciradar.core.NoOpLogger,
) : GeoApi {
  override suspend fun search(query: String): List<GeoResult> {
    val requestBody =
      json.encodeToString(
        GeoSearchRequest(query = query),
      )
    return executeSearchRequest(
      path = "/geo/search",
      bodyJson = requestBody,
    )
  }

  override suspend fun reverseGeocode(location: GeoPoint): GeoResult? {
    val requestBody =
      json.encodeToString(
        ReverseGeocodeRequest(
          lat = location.latitude,
          lon = location.longitude,
        ),
      )
    logger.debug("GeoApi", ">>> /geo/reverse body=$requestBody")

    val token = tokenManager.getValidToken()
    val signedRequest = requestSigner.signedBody(requestBody)
    logger.debug("GeoApi", "using installationId=${signedRequest.installationId}")

    val response =
      try {
        httpClient.post("$BASE_URL/geo/reverse") {
          expectSuccess = false
          contentType(ContentType.Application.Json)
          setBody(signedRequest.bodyJson)
          headers {
            append("Authorization", "Bearer ${token.token}")
            append("X-Installation-Id", signedRequest.installationId)
          }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (ex: Throwable) {
        logger.logNetworkFailure("GeoApi", "NETWORK ERROR /geo/reverse: ${ex::class.simpleName} — ${ex.message}", ex)
        throw GeoError.Network(ex)
      }

    logger.debug("GeoApi", "<<< /geo/reverse status=${response.status.value}")

    if (response.status == HttpStatusCode.Unauthorized) {
      logger.warn("GeoApi", "401 on /geo/reverse — retrying with fresh token")
      return reverseGeocodeWithToken(requestBody, failedToken = token.token)
    }
    if (!response.status.isSuccess()) {
      val errorBody = response.safeBodyAsText()
      val error = GeoError.Server(response.status.value, errorBody ?: response.status.description)
      logger.logHttpFailure(
        "GeoApi",
        "SERVER ERROR /geo/reverse: ${response.status.value} ${response.status.description} body=$errorBody",
        response.status.value,
        error,
      )
      throw error
    }

    val reverseResponse =
      runCatchingCancellable { response.body<ReverseGeocodeResponse>() }
        .getOrElse { ex ->
          logger.error("GeoApi", "PARSE ERROR /geo/reverse: ${ex::class.simpleName} — ${ex.message}", ex)
          throw GeoError.Unknown(ex)
        }
    logger.debug("GeoApi", "/geo/reverse OK address=${reverseResponse.address}")
    return reverseResponse.toDomain()
  }

  // ------------------------------------------------------------------

  private suspend fun executeSearchRequest(
    path: String,
    bodyJson: String,
    failedToken: String? = null,
  ): List<GeoResult> {
    val isRetry = failedToken != null
    logger.debug("GeoApi", ">>> $path retry=$isRetry body=$bodyJson")

    val token = if (failedToken != null) tokenManager.forceRefresh(failedToken) else tokenManager.getValidToken()
    logger.debug("GeoApi", "token acquired (expires=${token.expiresAtEpochMs})")

    val signedRequest = requestSigner.signedBody(bodyJson)
    logger.debug("GeoApi", "using installationId=${signedRequest.installationId}")

    val response =
      try {
        httpClient.post("$BASE_URL$path") {
          expectSuccess = false
          contentType(ContentType.Application.Json)
          setBody(signedRequest.bodyJson)
          headers {
            append("Authorization", "Bearer ${token.token}")
            append("X-Installation-Id", signedRequest.installationId)
          }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (ex: Throwable) {
        logger.logNetworkFailure("GeoApi", "NETWORK ERROR $path: ${ex::class.simpleName} — ${ex.message}", ex)
        throw GeoError.Network(ex)
      }

    logger.debug("GeoApi", "<<< $path status=${response.status.value}")

    if (response.status == HttpStatusCode.Unauthorized && !isRetry) {
      logger.warn("GeoApi", "401 on $path — retrying with fresh token")
      return executeSearchRequest(path = path, bodyJson = bodyJson, failedToken = token.token)
    }
    if (!response.status.isSuccess()) {
      val errorBody = response.safeBodyAsText()
      val error = GeoError.Server(response.status.value, errorBody ?: response.status.description)
      logger.logHttpFailure(
        "GeoApi",
        "SERVER ERROR $path: ${response.status.value} ${response.status.description} body=$errorBody",
        response.status.value,
        error,
      )
      throw error
    }

    val apiResponse =
      runCatchingCancellable { response.body<GeoApiResponse>() }
        .getOrElse { ex ->
          logger.error("GeoApi", "PARSE ERROR $path: ${ex::class.simpleName} — ${ex.message}", ex)
          throw GeoError.Unknown(ex)
        }
    logger.debug("GeoApi", "$path OK — ${apiResponse.results.size} results")
    return apiResponse.results.map { it.toDomain() }
  }

  private suspend fun reverseGeocodeWithToken(
    bodyJson: String,
    failedToken: String?,
  ): GeoResult? {
    val token =
      if (failedToken != null) tokenManager.forceRefresh(failedToken) else tokenManager.getValidToken()
    val signedRequest = requestSigner.signedBody(bodyJson)

    val response =
      try {
        httpClient.post("$BASE_URL/geo/reverse") {
          expectSuccess = false
          contentType(ContentType.Application.Json)
          setBody(signedRequest.bodyJson)
          headers {
            append("Authorization", "Bearer ${token.token}")
            append("X-Installation-Id", signedRequest.installationId)
          }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (ex: Throwable) {
        logger.logNetworkFailure(
          "GeoApi",
          "NETWORK ERROR /geo/reverse (retry): ${ex::class.simpleName} — ${ex.message}",
          ex,
        )
        throw GeoError.Network(ex)
      }

    if (!response.status.isSuccess()) {
      val errorBody = response.safeBodyAsText()
      val error = GeoError.Server(response.status.value, errorBody ?: response.status.description)
      logger.logHttpFailure(
        "GeoApi",
        "SERVER ERROR /geo/reverse (retry): ${response.status.value} ${response.status.description} body=$errorBody",
        response.status.value,
        error,
      )
      throw error
    }

    val reverseResponse =
      runCatchingCancellable { response.body<ReverseGeocodeResponse>() }
        .getOrElse { ex ->
          logger.error("GeoApi", "PARSE ERROR /geo/reverse (retry): ${ex::class.simpleName} — ${ex.message}", ex)
          throw GeoError.Unknown(ex)
        }
    return reverseResponse.toDomain()
  }
}

private suspend fun HttpResponse.safeBodyAsText(): String? =
  runCatchingCancellable {
    bodyAsText().takeIf { it.isNotBlank() }
  }.getOrNull()
