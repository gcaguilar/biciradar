package com.gcaguilar.biciradar.core.suggestions

import com.gcaguilar.biciradar.core.Station

/** Role the app can suggest for a station that the user opens often. */
enum class SuggestedRole(
  val storageKey: String,
) {
  Home("home"),
  Work("work"),
  ;

  companion object {
    fun fromStorageKey(key: String): SuggestedRole? = entries.firstOrNull { it.storageKey == key }
  }
}

/** Coarse time-of-day band in which a station was opened. */
enum class UsageTimeBand(
  val storageKey: String,
) {
  /** 00:00-05:59, any day. */
  Night("night"),

  /** 06:00-11:59, Monday to Friday. */
  WeekdayMorning("weekday_morning"),

  /** 12:00-19:59, Monday to Friday. */
  WeekdayAfternoon("weekday_afternoon"),

  /** 20:00-23:59, any day. */
  Evening("evening"),

  /** 06:00-19:59, Saturday and Sunday. */
  WeekendDay("weekend_day"),
  ;

  companion object {
    fun fromStorageKey(key: String): UsageTimeBand? = entries.firstOrNull { it.storageKey == key }

    fun of(
      hour: Int,
      isWeekend: Boolean,
    ): UsageTimeBand =
      when {
        hour !in 0..23 -> Night
        hour < NIGHT_END_HOUR -> Night
        hour >= EVENING_START_HOUR -> Evening
        isWeekend -> WeekendDay
        hour < AFTERNOON_START_HOUR -> WeekdayMorning
        else -> WeekdayAfternoon
      }

    private const val NIGHT_END_HOUR = 6
    private const val AFTERNOON_START_HOUR = 12
    private const val EVENING_START_HOUR = 20
  }
}

/** Named thresholds of the Casa/Trabajo suggestion. All of them are covered by unit tests. */
object HomeWorkSuggestionThresholds {
  /** Distinct days a station must be opened in the matching bands before it is suggested. */
  const val MIN_DISTINCT_DAYS: Int = 3

  /**
   * Distinct days in the opposite bands tolerated for a candidate. Beyond this the
   * pattern is ambiguous (for example a station next to home used on the way out
   * in the morning and back in the evening) and nothing is suggested.
   */
  const val MAX_CONTRARY_DAYS: Int = 1

  /** Views older than this many days are ignored and deleted. */
  const val EXPIRY_DAYS: Int = 30

  /** Maximum number of stations whose usage is kept; the least recently seen are dropped. */
  const val MAX_TRACKED_STATIONS: Int = 20
}

/** One day in which a station was opened inside a time band. [dayKey] is days since the epoch. */
data class StationUsageView(
  val cityId: String,
  val stationId: String,
  val band: UsageTimeBand,
  val dayKey: Long,
)

/** A station the user opens habitually, proposed as Casa or Trabajo. */
data class HomeWorkSuggestion(
  val stationId: String,
  val role: SuggestedRole,
)

/** A station/role pair whose suggestion the user dismissed. */
data class DismissedSuggestion(
  val stationId: String,
  val role: SuggestedRole,
)

/** Whether a station can reasonably be offered as Casa/Trabajo: published and not out of service. */
fun Station.isSuggestable(): Boolean = bikesAvailable >= 0 && !(bikesAvailable == 0 && slotsFree == 0)

/**
 * Pure, conservative heuristic. It suggests nothing unless the data clearly points
 * to a single station for a role:
 * - Casa: opened on at least [HomeWorkSuggestionThresholds.MIN_DISTINCT_DAYS] distinct days in the
 *   evening/night bands and (almost) never on weekday daytime.
 * - Trabajo: opened on at least that many distinct weekday-daytime days and (almost) never in the
 *   evening/night nor on weekends.
 * - Ties between stations for the same role, or a station matching both roles, give no suggestion.
 */
object HomeWorkSuggestionPolicy {
  private val homeBands = setOf(UsageTimeBand.Evening, UsageTimeBand.Night)
  private val workBands = setOf(UsageTimeBand.WeekdayMorning, UsageTimeBand.WeekdayAfternoon)

  @Suppress("LongParameterList")
  fun suggest(
    views: List<StationUsageView>,
    cityId: String,
    todayKey: Long,
    homeStationId: String?,
    workStationId: String?,
    dismissed: Set<DismissedSuggestion>,
    isEligible: (stationId: String) -> Boolean,
  ): HomeWorkSuggestion? {
    val minKey = todayKey - HomeWorkSuggestionThresholds.EXPIRY_DAYS
    val byStation =
      views
        .filter { it.cityId == cityId && it.dayKey > minKey && it.dayKey <= todayKey }
        .groupBy { it.stationId }
        .filterKeys(isEligible)

    val homeCandidates = mutableMapOf<String, Int>()
    val workCandidates = mutableMapOf<String, Int>()
    for ((stationId, stationViews) in byStation) {
      val homeDays = stationViews.distinctDays(homeBands)
      val workDays = stationViews.distinctDays(workBands)
      val weekendDays = stationViews.distinctDays(setOf(UsageTimeBand.WeekendDay))
      val min = HomeWorkSuggestionThresholds.MIN_DISTINCT_DAYS
      val max = HomeWorkSuggestionThresholds.MAX_CONTRARY_DAYS
      val isHome = homeDays >= min && workDays <= max
      val isWork = workDays >= min && homeDays <= max && weekendDays <= max
      if (isHome) homeCandidates[stationId] = homeDays
      if (isWork) workCandidates[stationId] = workDays
    }

    val home =
      if (homeStationId == null) {
        homeCandidates.clearWinner(SuggestedRole.Home, dismissed, exclude = workStationId)
      } else {
        null
      }
    val work =
      if (workStationId == null) {
        workCandidates.clearWinner(SuggestedRole.Work, dismissed, exclude = homeStationId)
      } else {
        null
      }
    return when {
      home == null -> work?.first
      work == null -> home.first
      work.second > home.second -> work.first
      else -> home.first
    }
  }

  private fun List<StationUsageView>.distinctDays(bands: Set<UsageTimeBand>): Int =
    filter { it.band in bands }.map { it.dayKey }.distinct().size

  /**
   * Winner of a role together with its days, or `null` when there is none or the
   * top candidate does not beat the runner-up (ambiguous).
   */
  private fun Map<String, Int>.clearWinner(
    role: SuggestedRole,
    dismissed: Set<DismissedSuggestion>,
    exclude: String?,
  ): Pair<HomeWorkSuggestion, Int>? {
    val ranked =
      filterKeys { it != exclude }
        .filterKeys { DismissedSuggestion(it, role) !in dismissed }
        .entries
        .sortedByDescending { it.value }
    val top = ranked.firstOrNull() ?: return null
    if (ranked.size > 1 && ranked[1].value == top.value) return null
    return HomeWorkSuggestion(top.key, role) to top.value
  }
}
