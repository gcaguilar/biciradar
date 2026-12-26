package com.gcaguilar.biciradar.core.geo

import com.gcaguilar.biciradar.core.GoogleMapsApiKey
import com.gcaguilar.biciradar.core.GooglePlacesApi
import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.logNetworkFailure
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
 * Executes a geographic place search against datosbizi.com.
 *
 * Deduplication: if a search for the exact same (normalized) query is
 * already in-flight, the second caller waits and reuses the result.
 * This is enforced via a single-flight per-key map (one slot — not a full cache).
 */
@SingleIn(AppScope::class)
@Inject
class GeoSearchUseCase(
  private val geoApi: GeoApi,
  private val googlePlacesApi: GooglePlacesApi,
  @param:GoogleMapsApiKey private val googleMapsApiKey: String?,
  private val logger: Logger = com.gcaguilar.biciradar.core.NoOpLogger,
) {
  private data class SearchCache(
    val key: String,
    val result: List<GeoResult>,
  )

  private val lock = Mutex()
  private val inFlight = mutableMapOf<String, CompletableDeferred<List<GeoResult>>>()
  private var cache: SearchCache? = null

  /**
   * @param query Raw user input (will be trimmed + lowercased for dedup purposes).
   */
  suspend fun execute(query: String): List<GeoResult> {
    val normalizedQuery = normalizeSearchKey(query)
    val dedupKey = normalizedQuery.lowercase()
    if (dedupKey.isBlank()) return emptyList()

    while (true) {
      val outcome =
        lock.withLock {
          cache?.takeIf { it.key == dedupKey }?.let { return@withLock Outcome.Cached(it.result) }
          inFlight[dedupKey]?.let { return@withLock Outcome.Wait(it) }
          val owned = CompletableDeferred<List<GeoResult>>()
          inFlight[dedupKey] = owned
          Outcome.Owned(owned)
        }

      when (outcome) {
        is Outcome.Cached -> {
          return outcome.result
        }

        is Outcome.Owned -> {
          return runOwned(dedupKey, normalizedQuery, outcome.deferred)
        }

        is Outcome.Wait -> {
          try {
            return outcome.deferred.await()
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
    cacheKey: String,
    query: String,
    deferred: CompletableDeferred<List<GeoResult>>,
  ): List<GeoResult> =
    try {
      val result = fetch(query)
      withContext(NonCancellable) {
        lock.withLock {
          cache = SearchCache(cacheKey, result)
          if (inFlight[cacheKey] === deferred) inFlight.remove(cacheKey)
        }
      }
      deferred.complete(result)
      result
    } catch (cancelled: CancellationException) {
      clearInFlight(cacheKey, deferred)
      deferred.completeExceptionally(cancelled)
      throw cancelled
    } catch (error: Throwable) {
      clearInFlight(cacheKey, deferred)
      deferred.completeExceptionally(error)
      throw error
    }

  private suspend fun clearInFlight(
    key: String,
    deferred: CompletableDeferred<List<GeoResult>>,
  ) {
    withContext(NonCancellable) {
      lock.withLock {
        if (inFlight[key] === deferred) inFlight.remove(key)
      }
    }
  }

  private sealed interface Outcome {
    data class Cached(
      val result: List<GeoResult>,
    ) : Outcome

    data class Owned(
      val deferred: CompletableDeferred<List<GeoResult>>,
    ) : Outcome

    data class Wait(
      val deferred: CompletableDeferred<List<GeoResult>>,
    ) : Outcome
  }

  private suspend fun fetch(key: String): List<GeoResult> {
    val candidateQueries = buildCandidateQueries(key)
    var lastError: Throwable? = null

    for (candidateQuery in candidateQueries) {
      val result =
        try {
          geoApi.search(candidateQuery)
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (error: Throwable) {
          lastError = error
          logger.warn(
            "GeoSearch",
            "datosbizi search failed for '$candidateQuery': ${error::class.simpleName} ${error.message}",
            error,
          )
          continue
        }

      if (result.isNotEmpty()) {
        return deduplicateResults(result)
      }
    }

    val fallbackQuery = candidateQueries.firstOrNull().orEmpty()
    val fallback =
      fallbackToGooglePlaces(
        query = fallbackQuery,
        originalError = lastError ?: GeoError.Server(404, "No search results"),
      )
    if (fallback != null) {
      return deduplicateResults(fallback)
    }

    if (lastError != null) throw lastError
    return emptyList()
  }

  private suspend fun fallbackToGooglePlaces(
    query: String,
    originalError: Throwable,
  ): List<GeoResult>? {
    val apiKey = googleMapsApiKey?.takeIf { it.isNotBlank() } ?: return null
    logger.logNetworkFailure(
      "GeoSearch",
      "Falling back to Google Places for '$query' after ${originalError::class.simpleName}: ${originalError.message}",
      originalError,
    )

    val predictions =
      googlePlacesApi
        .autocomplete(query, biasLocation = null, apiKey = apiKey)
        .take(FALLBACK_RESULT_LIMIT)
    if (predictions.isEmpty()) return emptyList()

    return predictions.mapNotNull { prediction ->
      val details = googlePlacesApi.placeDetails(prediction.placeId, apiKey) ?: return@mapNotNull null
      GeoResult(
        id = details.placeId,
        name =
          details.name.ifBlank {
            prediction.description
              .substringBefore(',')
              .trim()
              .ifBlank { prediction.description }
          },
        address = prediction.description,
        latitude = details.location.latitude,
        longitude = details.location.longitude,
      )
    }
  }

  private companion object {
    const val FALLBACK_RESULT_LIMIT = 5
  }
}

private fun deduplicateResults(results: List<GeoResult>): List<GeoResult> =
  results.distinctBy { geoResult ->
    geoResult.name.trim().lowercase() to geoResult.address.trim().lowercase()
  }

private fun normalizeSearchKey(query: String): String =
  query
    .replace(Regex("\\s+"), " ")
    .replace(Regex("\\s*,\\s*"), ", ")
    .trim()

private fun buildCandidateQueries(query: String): List<String> {
  val normalized = collapseDuplicateAddressParts(normalizeSearchKey(query))
  val canonical = applyZaragozaCanonicalTerms(normalized)
  val canonicalWithCity = ensureZaragozaContext(canonical)
  val normalizedWithCity = ensureZaragozaContext(normalized)

  return listOf(
    canonicalWithCity,
    normalizedWithCity,
    canonical,
    normalized,
  ).map { it.trim().trim(',').trim() }
    .filter { it.isNotBlank() }
    .distinctBy { it.lowercase() }
}

private fun collapseDuplicateAddressParts(query: String): String {
  val parts =
    query
      .split(',')
      .map { it.trim() }
      .filter { it.isNotBlank() }

  if (parts.isEmpty()) return query.trim()

  return parts
    .fold(mutableListOf<String>()) { acc, part ->
      if (acc.none { it.equals(part, ignoreCase = true) }) {
        acc += part
      }
      acc
    }.joinToString(", ")
}

private fun applyZaragozaCanonicalTerms(query: String): String =
  query.replace(
    Regex("\\bplaza\\s+(de\\s+)?espa(?:ñ|n)a\\b", RegexOption.IGNORE_CASE),
    "Plaza de España",
  )

private fun ensureZaragozaContext(query: String): String {
  if (query.contains("zaragoza", ignoreCase = true)) return query
  return "$query, Zaragoza"
}
