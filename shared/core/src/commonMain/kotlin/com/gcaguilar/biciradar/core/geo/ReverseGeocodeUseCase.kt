package com.gcaguilar.biciradar.core.geo

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.GoogleMapsApiKey
import com.gcaguilar.biciradar.core.GooglePlacesApi
import com.gcaguilar.biciradar.core.Logger
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Wraps [GeoApi.reverseGeocode] with a simple position-change guard.
 *
 * Reverse geocoding is only repeated if the user has moved more than
 * [MIN_DISTANCE_METERS] from the last successfully reverse-geocoded position,
 * preventing a flood of requests when the device is slowly drifting.
 */
@SingleIn(AppScope::class)
@Inject
class ReverseGeocodeUseCase(
  private val geoApi: GeoApi,
  private val googlePlacesApi: GooglePlacesApi,
  @param:GoogleMapsApiKey private val googleMapsApiKey: String?,
  private val logger: Logger = com.gcaguilar.biciradar.core.NoOpLogger,
) {
  private data class CachedResult(
    val location: GeoPoint,
    val result: GeoResult,
  )

  private class InFlightRequest(
    val location: GeoPoint,
  ) {
    val deferred = CompletableDeferred<GeoResult?>()
  }

  private sealed interface Outcome {
    data class Cached(
      val result: GeoResult,
    ) : Outcome

    data class Owned(
      val request: InFlightRequest,
    ) : Outcome

    data class Wait(
      val request: InFlightRequest,
    ) : Outcome
  }

  private val lock = Mutex()
  private var lastResult: CachedResult? = null
  private val inFlight = mutableListOf<InFlightRequest>()

  /**
   * Returns the best [GeoResult] for [location], reusing the previous result
   * if the user hasn't moved more than [MIN_DISTANCE_METERS] from the last position.
   *
   * Uses [distanceBetween] from the geo package to avoid duplicating the Haversine formula.
   */
  suspend fun execute(location: GeoPoint): GeoResult? {
    while (true) {
      val outcome =
        lock.withLock {
          lastResult
            ?.takeIf { distanceBetween(it.location, location) < MIN_DISTANCE_METERS }
            ?.let { return@withLock Outcome.Cached(it.result) }
          val existing =
            inFlight.firstOrNull { distanceBetween(it.location, location) < MIN_DISTANCE_METERS }
          if (existing != null) {
            return@withLock Outcome.Wait(existing)
          }
          val owned = InFlightRequest(location)
          inFlight += owned
          Outcome.Owned(owned)
        }

      when (outcome) {
        is Outcome.Cached -> {
          return outcome.result
        }

        is Outcome.Owned -> {
          return runOwned(location, outcome.request)
        }

        is Outcome.Wait -> {
          try {
            return outcome.request.deferred.await()
          } catch (cancelled: CancellationException) {
            // Our own cancellation must propagate; an owner cancellation is retried.
            currentCoroutineContext().ensureActive()
            continue
          }
        }
      }
    }
  }

  private suspend fun runOwned(
    location: GeoPoint,
    request: InFlightRequest,
  ): GeoResult? =
    try {
      val result = fetch(location)
      withContext(NonCancellable) {
        lock.withLock {
          if (inFlight.any { it === request }) inFlight.remove(request)
          if (result != null) lastResult = CachedResult(location, result)
        }
      }
      request.deferred.complete(result)
      result
    } catch (cancelled: CancellationException) {
      clearInFlight(request)
      request.deferred.completeExceptionally(cancelled)
      throw cancelled
    } catch (error: Throwable) {
      clearInFlight(request)
      request.deferred.completeExceptionally(error)
      throw error
    }

  private suspend fun clearInFlight(request: InFlightRequest) {
    withContext(NonCancellable) {
      lock.withLock {
        if (inFlight.any { it === request }) inFlight.remove(request)
      }
    }
  }

  private suspend fun fetch(location: GeoPoint): GeoResult? =
    try {
      geoApi.reverseGeocode(location)
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Throwable) {
      fallbackToGoogleReverseGeocode(location, error)
    }

  private suspend fun fallbackToGoogleReverseGeocode(
    location: GeoPoint,
    originalError: Throwable,
  ): GeoResult? {
    val apiKey = googleMapsApiKey?.takeIf { it.isNotBlank() }
    if (apiKey == null) {
      logger.warn(
        "GeoReverse",
        "datosbizi reverse geocode failed without Google fallback: ${originalError::class.simpleName} ${originalError.message}",
        originalError,
      )
      return null
    }

    logger.warn(
      "GeoReverse",
      "Falling back to Google reverse geocode after ${originalError::class.simpleName}: ${originalError.message}",
      originalError,
    )
    val formattedAddress = googlePlacesApi.reverseGeocode(location, apiKey) ?: return null
    val primaryLabel = formattedAddress.substringBefore(',').trim().ifBlank { formattedAddress }
    return GeoResult(
      id = "${location.latitude},${location.longitude}",
      name = primaryLabel,
      address = formattedAddress,
      latitude = location.latitude,
      longitude = location.longitude,
    )
  }

  companion object {
    private const val MIN_DISTANCE_METERS = 50
  }
}
