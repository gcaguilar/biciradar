package com.gcaguilar.biciradar.core

/**
 * Live availability of one station plus how trustworthy the data is.
 *
 * Nullable primitives are avoided on purpose (Swift export friendliness): [ageKnown] tells
 * whether [ageMinutes] carries a real value.
 */
data class AssistantAvailability(
  val stationId: String,
  val stationName: String,
  val bikesAvailable: Int,
  val slotsFree: Int,
  val distanceMeters: Int,
  /** The latest refresh failed: the data comes from a previous successful update. */
  val isOffline: Boolean,
  /** The data is old enough that it must not be presented as live. */
  val isStale: Boolean,
  val ageKnown: Boolean,
  val ageMinutes: Int,
)

/** Language-neutral outcome of an assistant request. Platforms turn it into localised text. */
sealed interface AssistantAnswer {
  data class Status(
    val availability: AssistantAvailability,
  ) : AssistantAnswer

  data class Bikes(
    val availability: AssistantAvailability,
  ) : AssistantAnswer

  data class Slots(
    val availability: AssistantAvailability,
  ) : AssistantAnswer

  /**
   * Nearest station for a request. [requiresBikes] / [requiresSlots] say which criterion was used
   * and [outsideRadius] whether the station lies beyond [radiusMeters].
   */
  data class Nearest(
    val availability: AssistantAvailability,
    val requiresBikes: Boolean,
    val requiresSlots: Boolean,
    val outsideRadius: Boolean,
    val radiusMeters: Int,
  ) : AssistantAnswer

  data class NoNearest(
    val requiresBikes: Boolean,
    val requiresSlots: Boolean,
  ) : AssistantAnswer

  data class RouteOpening(
    val stationName: String,
  ) : AssistantAnswer

  /** [totalCount] favorites in total; [names] lists up to three of them, nearest first. */
  data class Favorites(
    val totalCount: Int,
    val names: List<String>,
  ) : AssistantAnswer

  data object NoFavorites : AssistantAnswer

  data object NoLocation : AssistantAnswer

  data object StationNotFound : AssistantAnswer

  /** There are no stations to answer from (offline without cache, or nothing loaded). */
  data object DataUnavailable : AssistantAnswer
}

/** Station data older than this is not presented as live. */
const val ASSISTANT_STALE_AFTER_MS: Long = 10 * 60 * 1000L

private const val MILLIS_PER_MINUTE = 60_000L

fun assistantAvailabilityOf(
  station: Station,
  stationsState: StationsState,
  nowEpochMs: Long,
): AssistantAvailability {
  val updatedAt = station.updatedAtEpoch ?: stationsState.lastUpdatedEpoch
  val ageMs = updatedAt?.let { (nowEpochMs - it).coerceAtLeast(0L) }
  val offline =
    stationsState.lastRefreshFailureEpoch != null ||
      stationsState.dataSource == StationDataSource.Unavailable
  val stale =
    !offline &&
      (
        (ageMs != null && ageMs >= ASSISTANT_STALE_AFTER_MS) ||
          stationsState.freshness == DataFreshness.Expired
      )
  return AssistantAvailability(
    stationId = station.id,
    stationName = station.name,
    bikesAvailable = station.bikesAvailable,
    slotsFree = station.slotsFree,
    distanceMeters = station.distanceMeters,
    isOffline = offline,
    isStale = stale,
    ageKnown = ageMs != null,
    ageMinutes = ageMs?.let { (it / MILLIS_PER_MINUTE).toInt() } ?: 0,
  )
}

/** Rounds a distance to tens of metres for speech (never below 10). */
fun spokenMetersRoundedToTens(meters: Int): Int = (((meters + 5) / 10) * 10).coerceAtLeast(10)

/** Distance in tenths of a kilometre (1200 m -> 12), for speech of distances of 1 km or more. */
fun spokenKilometerTenths(meters: Int): Int = (meters + 50) / 100
