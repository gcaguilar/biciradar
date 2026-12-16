package com.gcaguilar.biciradar.core.suggestions

import com.gcaguilar.biciradar.core.FavoritesRepository
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.geo.currentLocalTimeSnapshot
import com.gcaguilar.biciradar.core.geo.currentTimeMs
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withContext

/** The moment a station was opened: day number, local hour and weekday/weekend. */
data class UsageMoment(
  val dayKey: Long,
  val hour: Int,
  val isWeekend: Boolean,
)

/** Clock abstraction so the heuristic and the repository are deterministic in tests. */
interface UsageClock {
  fun now(): UsageMoment
}

/** Default clock: epoch day of the system clock plus the local hour and day type. */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class SystemUsageClock : UsageClock {
  override fun now(): UsageMoment {
    val local = currentLocalTimeSnapshot()
    return UsageMoment(
      dayKey = currentTimeMs() / MILLIS_PER_DAY,
      hour = local.hour,
      isWeekend = local.isWeekend,
    )
  }

  private companion object {
    const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
  }
}

/**
 * Learns, only on this device, which stations the user opens and at what time of
 * day, and proposes Casa/Trabajo from that. It uses no location, no background
 * work and no network: it only counts opens made by the user themselves.
 */
interface HomeWorkSuggestionRepository {
  /** Emits the current suggestion, or `null` when there is no clear one. */
  fun observeSuggestion(): Flow<HomeWorkSuggestion?>

  /** Registers that the user opened or routed to [stationId] right now. */
  suspend fun recordStationOpened(stationId: String)

  /** Never suggest [suggestion] again; persisted. */
  suspend fun dismiss(suggestion: HomeWorkSuggestion)

  /** Deletes all learned usage and dismissals. */
  suspend fun clear()
}

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class HomeWorkSuggestionRepositoryImpl(
  private val store: StationUsageStore,
  private val clock: UsageClock,
  private val stationsRepository: StationsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val settingsRepository: SettingsRepository,
) : HomeWorkSuggestionRepository {
  private val revision = MutableStateFlow(0)

  @OptIn(ExperimentalCoroutinesApi::class)
  override fun observeSuggestion(): Flow<HomeWorkSuggestion?> =
    combine(
      stationsRepository.state,
      favoritesRepository.homeStationId,
      favoritesRepository.workStationId,
      settingsRepository.selectedCity,
      revision,
    ) { stations, homeId, workId, city, _ -> Inputs(stations.stations, homeId, workId, city.id) }
      .mapLatest { inputs -> compute(inputs) }
      .distinctUntilChanged()

  private suspend fun compute(inputs: Inputs): HomeWorkSuggestion? =
    runCatchingNonCancellation {
      withContext(Dispatchers.Default) {
        val today = clock.now().dayKey
        val eligible = inputs.stations.filter { it.isSuggestable() }.mapTo(mutableSetOf()) { it.id }
        HomeWorkSuggestionPolicy.suggest(
          views = store.views(),
          cityId = inputs.cityId,
          todayKey = today,
          homeStationId = inputs.homeId,
          workStationId = inputs.workId,
          dismissed = store.dismissals(inputs.cityId),
          isEligible = { it in eligible },
        )
      }
    }

  override suspend fun recordStationOpened(stationId: String) {
    runCatchingNonCancellation {
      withContext(Dispatchers.Default) {
        val moment = clock.now()
        store.pruneBefore(moment.dayKey - HomeWorkSuggestionThresholds.EXPIRY_DAYS)
        store.recordView(
          cityId = settingsRepository.selectedCity.value.id,
          stationId = stationId,
          band = UsageTimeBand.of(moment.hour, moment.isWeekend),
          dayKey = moment.dayKey,
        )
      }
      revision.value++
    }
  }

  override suspend fun dismiss(suggestion: HomeWorkSuggestion) {
    runCatchingNonCancellation {
      withContext(Dispatchers.Default) {
        store.dismiss(
          settingsRepository.selectedCity.value.id,
          DismissedSuggestion(suggestion.stationId, suggestion.role),
        )
      }
      revision.value++
    }
  }

  override suspend fun clear() {
    runCatchingNonCancellation { withContext(Dispatchers.Default) { store.clear() } }
    revision.value++
  }

  private data class Inputs(
    val stations: List<com.gcaguilar.biciradar.core.Station>,
    val homeId: String?,
    val workId: String?,
    val cityId: String,
  )
}

/** Suggestion bookkeeping is best effort: a storage failure must never break the screen. */
private suspend fun <T> runCatchingNonCancellation(block: suspend () -> T): T? =
  try {
    block()
  } catch (cancelled: CancellationException) {
    throw cancelled
  } catch (_: Exception) {
    null
  }
