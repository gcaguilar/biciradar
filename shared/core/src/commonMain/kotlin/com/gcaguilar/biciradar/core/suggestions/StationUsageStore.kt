package com.gcaguilar.biciradar.core.suggestions

import com.gcaguilar.biciradar.core.local.BiciRadarDatabase

/**
 * On-device persistence for the Casa/Trabajo suggestion. Nothing stored here is
 * synced, uploaded or shared with a widget, watch or backend.
 */
interface StationUsageStore {
  /** Records that [stationId] was opened in [band] on [dayKey] (idempotent per day) and enforces the cap. */
  suspend fun recordView(
    cityId: String,
    stationId: String,
    band: UsageTimeBand,
    dayKey: Long,
  )

  suspend fun views(): List<StationUsageView>

  /** Drops views older than [minDayKey]. */
  suspend fun pruneBefore(minDayKey: Long)

  suspend fun dismissals(cityId: String): Set<DismissedSuggestion>

  suspend fun dismiss(
    cityId: String,
    suggestion: DismissedSuggestion,
  )

  /** Deletes every recorded view and dismissal. */
  suspend fun clear()
}

/** SQLDelight-backed store; a no-op without database, like the other small stores. */
class SqlStationUsageStore(
  private val database: BiciRadarDatabase?,
) : StationUsageStore {
  override suspend fun recordView(
    cityId: String,
    stationId: String,
    band: UsageTimeBand,
    dayKey: Long,
  ) {
    val queries = database?.biciradarQueries ?: return
    queries.transaction {
      queries.insertStationUsageView(cityId, stationId, band.storageKey, dayKey)
      queries
        .getStationUsageLastSeen()
        .executeAsList()
        .drop(HomeWorkSuggestionThresholds.MAX_TRACKED_STATIONS)
        .forEach { queries.deleteStationUsageViewsForStation(it.city_id, it.station_id) }
    }
  }

  override suspend fun views(): List<StationUsageView> =
    database
      ?.biciradarQueries
      ?.getAllStationUsageViews()
      ?.executeAsList()
      .orEmpty()
      .mapNotNull { row ->
        UsageTimeBand.fromStorageKey(row.band)?.let {
          StationUsageView(row.city_id, row.station_id, it, row.day_key)
        }
      }

  override suspend fun pruneBefore(minDayKey: Long) {
    database?.biciradarQueries?.deleteStationUsageViewsOlderThan(minDayKey)
  }

  override suspend fun dismissals(cityId: String): Set<DismissedSuggestion> =
    database
      ?.biciradarQueries
      ?.getAllStationSuggestionDismissals()
      ?.executeAsList()
      .orEmpty()
      .filter { it.city_id == cityId }
      .mapNotNull { row ->
        SuggestedRole.fromStorageKey(row.role)?.let { DismissedSuggestion(row.station_id, it) }
      }.toSet()

  override suspend fun dismiss(
    cityId: String,
    suggestion: DismissedSuggestion,
  ) {
    database?.biciradarQueries?.insertStationSuggestionDismissal(
      cityId,
      suggestion.stationId,
      suggestion.role.storageKey,
    )
  }

  override suspend fun clear() {
    val queries = database?.biciradarQueries ?: return
    queries.transaction {
      queries.clearStationUsageViews()
      queries.clearStationSuggestionDismissals()
    }
  }
}

/** In-memory store for tests and for platforms without a database. */
class InMemoryStationUsageStore : StationUsageStore {
  private val storedViews = mutableSetOf<StationUsageView>()
  private val storedDismissals = mutableSetOf<Pair<String, DismissedSuggestion>>()

  override suspend fun recordView(
    cityId: String,
    stationId: String,
    band: UsageTimeBand,
    dayKey: Long,
  ) {
    storedViews += StationUsageView(cityId, stationId, band, dayKey)
    val keep =
      storedViews
        .groupBy { it.cityId to it.stationId }
        .map { (key, rows) -> Triple(key, rows.maxOf { it.dayKey }, key.second) }
        .sortedWith(compareByDescending<Triple<Pair<String, String>, Long, String>> { it.second }.thenBy { it.third })
        .take(HomeWorkSuggestionThresholds.MAX_TRACKED_STATIONS)
        .map { it.first }
        .toSet()
    storedViews.retainAll { (it.cityId to it.stationId) in keep }
  }

  override suspend fun views(): List<StationUsageView> = storedViews.toList()

  override suspend fun pruneBefore(minDayKey: Long) {
    storedViews.removeAll { it.dayKey < minDayKey }
  }

  override suspend fun dismissals(cityId: String): Set<DismissedSuggestion> =
    storedDismissals.filter { it.first == cityId }.map { it.second }.toSet()

  override suspend fun dismiss(
    cityId: String,
    suggestion: DismissedSuggestion,
  ) {
    storedDismissals += cityId to suggestion
  }

  override suspend fun clear() {
    storedViews.clear()
    storedDismissals.clear()
  }
}
