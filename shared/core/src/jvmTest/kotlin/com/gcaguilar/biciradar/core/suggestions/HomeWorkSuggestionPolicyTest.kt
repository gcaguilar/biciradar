package com.gcaguilar.biciradar.core.suggestions

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.local.LegacyBlobToRelationalMigration
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HomeWorkSuggestionPolicyTest {
  private val city = "zaragoza"
  private val today = 20_000L

  private fun view(
    station: String,
    band: UsageTimeBand,
    daysAgo: Long,
    cityId: String = city,
  ) = StationUsageView(cityId, station, band, today - daysAgo)

  private fun days(
    station: String,
    band: UsageTimeBand,
    vararg daysAgo: Long,
  ) = daysAgo.map { view(station, band, it) }

  private fun suggest(
    views: List<StationUsageView>,
    home: String? = null,
    work: String? = null,
    dismissed: Set<DismissedSuggestion> = emptySet(),
    eligible: (String) -> Boolean = { true },
  ) = HomeWorkSuggestionPolicy.suggest(views, city, today, home, work, dismissed, eligible)

  @Test
  fun `insufficient data suggests nothing`() {
    assertNull(suggest(days("a", UsageTimeBand.Evening, 0, 1)))
    assertNull(suggest(days("a", UsageTimeBand.WeekdayMorning, 0, 1)))
    // The same day opened several times in different bands does not add signal.
    assertNull(suggest(days("a", UsageTimeBand.Evening, 0, 0, 1) + days("a", UsageTimeBand.Night, 0, 1)))
  }

  @Test
  fun `clear evening pattern suggests Casa`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1) + days("a", UsageTimeBand.Night, 2)
    assertEquals(HomeWorkSuggestion("a", SuggestedRole.Home), suggest(views))
  }

  @Test
  fun `weekday daytime pattern suggests Trabajo`() {
    val views = days("a", UsageTimeBand.WeekdayMorning, 0, 1) + days("a", UsageTimeBand.WeekdayAfternoon, 2)
    assertEquals(HomeWorkSuggestion("a", SuggestedRole.Work), suggest(views))
  }

  @Test
  fun `weekend daytime views alone never suggest anything`() {
    assertNull(suggest(days("a", UsageTimeBand.WeekendDay, 0, 1, 2, 3)))
  }

  @Test
  fun `a station used both in the evening and on weekday daytime is ambiguous`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1, 2) + days("a", UsageTimeBand.WeekdayMorning, 3, 4, 5)
    assertNull(suggest(views))
  }

  @Test
  fun `trabajo is ambiguous when also used in the evening or heavily on weekends`() {
    val morning = days("a", UsageTimeBand.WeekdayMorning, 0, 1, 2)
    assertNull(suggest(morning + days("a", UsageTimeBand.Evening, 3, 4)))
    assertNull(suggest(morning + days("a", UsageTimeBand.WeekendDay, 3, 4)))
    // One contrary day is tolerated.
    assertEquals(
      HomeWorkSuggestion("a", SuggestedRole.Work),
      suggest(morning + days("a", UsageTimeBand.Evening, 3)),
    )
  }

  @Test
  fun `a tie between two stations for the same role suggests nothing`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1, 2) + days("b", UsageTimeBand.Evening, 0, 1, 2)
    assertNull(suggest(views))
    val withLeader = views + days("a", UsageTimeBand.Night, 3)
    assertEquals(HomeWorkSuggestion("a", SuggestedRole.Home), suggest(withLeader))
  }

  @Test
  fun `dismissed station and role is never suggested again`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1, 2)
    assertNull(suggest(views, dismissed = setOf(DismissedSuggestion("a", SuggestedRole.Home))))
    // A dismissal for the other role does not block it.
    assertEquals(
      HomeWorkSuggestion("a", SuggestedRole.Home),
      suggest(views, dismissed = setOf(DismissedSuggestion("a", SuggestedRole.Work))),
    )
  }

  @Test
  fun `role already set suggests nothing for that role`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1, 2) + days("w", UsageTimeBand.WeekdayMorning, 0, 1, 2)
    assertEquals(HomeWorkSuggestion("w", SuggestedRole.Work), suggest(views, home = "x"))
    assertEquals(HomeWorkSuggestion("a", SuggestedRole.Home), suggest(views, work = "x"))
    assertNull(suggest(views, home = "x", work = "y"))
  }

  @Test
  fun `a station already used as the other role is not offered`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1, 2)
    assertNull(suggest(views, work = "a"))
  }

  @Test
  fun `ineligible stations are skipped`() {
    val views = days("a", UsageTimeBand.Evening, 0, 1, 2)
    assertNull(suggest(views, eligible = { false }))
  }

  @Test
  fun `views older than the expiry window and other cities are ignored`() {
    val expiry = HomeWorkSuggestionThresholds.EXPIRY_DAYS.toLong()
    val old = days("a", UsageTimeBand.Evening, expiry, expiry + 1, expiry + 2)
    assertNull(suggest(old))
    val justInside = days("a", UsageTimeBand.Evening, expiry - 1, expiry - 2, expiry - 3)
    assertEquals(HomeWorkSuggestion("a", SuggestedRole.Home), suggest(justInside))
    val otherCity = listOf(0L, 1L, 2L).map { view("a", UsageTimeBand.Evening, it, cityId = "madrid") }
    assertNull(suggest(otherCity))
  }

  @Test
  fun `the stronger role wins and a tie prefers Casa`() {
    val home = days("h", UsageTimeBand.Evening, 0, 1, 2, 3)
    val work = days("w", UsageTimeBand.WeekdayMorning, 0, 1, 2)
    assertEquals(HomeWorkSuggestion("h", SuggestedRole.Home), suggest(home + work))
    val strongerWork = days("w", UsageTimeBand.WeekdayMorning, 0, 1, 2, 3, 4)
    assertEquals(HomeWorkSuggestion("w", SuggestedRole.Work), suggest(home + strongerWork))
    assertEquals(HomeWorkSuggestion("h", SuggestedRole.Home), suggest(days("h", UsageTimeBand.Evening, 0, 1, 2) + work))
  }

  @Test
  fun `time bands follow the documented hours`() {
    assertEquals(UsageTimeBand.Night, UsageTimeBand.of(0, false))
    assertEquals(UsageTimeBand.Night, UsageTimeBand.of(5, true))
    assertEquals(UsageTimeBand.WeekdayMorning, UsageTimeBand.of(6, false))
    assertEquals(UsageTimeBand.WeekdayMorning, UsageTimeBand.of(11, false))
    assertEquals(UsageTimeBand.WeekdayAfternoon, UsageTimeBand.of(12, false))
    assertEquals(UsageTimeBand.WeekdayAfternoon, UsageTimeBand.of(19, false))
    assertEquals(UsageTimeBand.Evening, UsageTimeBand.of(20, false))
    assertEquals(UsageTimeBand.Evening, UsageTimeBand.of(23, true))
    assertEquals(UsageTimeBand.WeekendDay, UsageTimeBand.of(10, true))
  }

  @Test
  fun `thresholds keep their documented values`() {
    assertEquals(3, HomeWorkSuggestionThresholds.MIN_DISTINCT_DAYS)
    assertEquals(1, HomeWorkSuggestionThresholds.MAX_CONTRARY_DAYS)
    assertEquals(30, HomeWorkSuggestionThresholds.EXPIRY_DAYS)
    assertEquals(20, HomeWorkSuggestionThresholds.MAX_TRACKED_STATIONS)
  }

  @Test
  fun `sql store persists dedupes caps prunes and clears`() =
    runTest {
      val path = "${File(System.getProperty("java.io.tmpdir")).absolutePath}/biciradar-usage-${Random.nextInt()}.db"
      File(path).delete()
      val driver = JdbcSqliteDriver(url = "jdbc:sqlite:$path")
      val database = BiciRadarDatabase(driver)
      LegacyBlobToRelationalMigration.ensure(driver, database, Json)
      val store = SqlStationUsageStore(database)

      store.recordView(city, "a", UsageTimeBand.Evening, 10)
      store.recordView(city, "a", UsageTimeBand.Evening, 10)
      store.recordView(city, "a", UsageTimeBand.Night, 11)
      assertEquals(2, store.views().size)

      store.pruneBefore(11)
      assertEquals(listOf(StationUsageView(city, "a", UsageTimeBand.Night, 11)), store.views())

      repeat(HomeWorkSuggestionThresholds.MAX_TRACKED_STATIONS + 5) { i ->
        store.recordView(city, "s$i", UsageTimeBand.Evening, 100L + i)
      }
      val stations = store.views().map { it.stationId }.toSet()
      assertEquals(HomeWorkSuggestionThresholds.MAX_TRACKED_STATIONS, stations.size)
      assertEquals(false, "a" in stations)
      assertEquals(true, "s${HomeWorkSuggestionThresholds.MAX_TRACKED_STATIONS + 4}" in stations)

      store.dismiss(city, DismissedSuggestion("s24", SuggestedRole.Home))
      assertEquals(setOf(DismissedSuggestion("s24", SuggestedRole.Home)), store.dismissals(city))
      assertEquals(emptySet(), store.dismissals("madrid"))

      store.clear()
      assertEquals(emptyList(), store.views())
      assertEquals(emptySet(), store.dismissals(city))
    }
}
