package com.gcaguilar.biciradar.mobileui

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.TripMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MapFiltersTest {
  @Test
  fun `chip layout keeps has bikes and has slots fixed and moves the rest to the sheet`() {
    val layout =
      mapFilterChipLayout(TripMode.Pedestrian, emptySet(), MapFilter.entries.toSet())

    assertEquals(listOf(MapFilter.HAS_BIKES, MapFilter.HAS_SLOTS), layout.fixed)
    assertEquals(
      setOf(
        MapFilter.BIKES_AND_SLOTS,
        MapFilter.ONLY_BIKES,
        MapFilter.ONLY_SLOTS,
        MapFilter.ONLY_EBIKES,
        MapFilter.ONLY_REGULAR_BIKES,
      ),
      layout.sheetOptions.toSet(),
    )
    assertTrue(layout.activeExtras.isEmpty())
  }

  @Test
  fun `activating and removing an extra filter shows and hides its chip`() {
    val available = MapFilter.entries.toSet()
    val active = toggleMapFilterSelection(emptySet(), MapFilter.ONLY_EBIKES)

    assertEquals(
      listOf(MapFilter.ONLY_EBIKES),
      mapFilterChipLayout(TripMode.Pedestrian, active, available).activeExtras,
    )

    val cleared = toggleMapFilterSelection(active, MapFilter.ONLY_EBIKES)
    assertTrue(mapFilterChipLayout(TripMode.Pedestrian, cleared, available).activeExtras.isEmpty())
  }

  @Test
  fun `chip layout omits unavailable extras and the sheet when none remain`() {
    val available = setOf(MapFilter.HAS_BIKES, MapFilter.HAS_SLOTS)
    val layout = mapFilterChipLayout(TripMode.Cyclist, setOf(MapFilter.HAS_SLOTS), available)

    assertEquals(listOf(MapFilter.HAS_SLOTS, MapFilter.HAS_BIKES), layout.fixed)
    assertTrue(layout.sheetOptions.isEmpty())
    assertTrue(layout.activeExtras.isEmpty())
  }

  @Test
  fun `available filters hide regular bikes when city has only ebikes`() {
    val stations =
      listOf(
        station(
          id = "ebike-only-1",
          bikes = 4,
          slots = 2,
          ebikes = 4,
          regularBikes = 0,
        ),
        station(
          id = "ebike-only-2",
          bikes = 1,
          slots = 6,
          ebikes = 1,
          regularBikes = 0,
        ),
      )

    val available = availableMapFilters(stations)

    assertTrue(MapFilter.ONLY_EBIKES in available)
    assertFalse(MapFilter.ONLY_REGULAR_BIKES in available)
  }

  @Test
  fun `sanitize active filters removes unavailable filters after city change`() {
    val active = setOf(MapFilter.ONLY_REGULAR_BIKES, MapFilter.ONLY_BIKES)
    val available = setOf(MapFilter.BIKES_AND_SLOTS, MapFilter.ONLY_BIKES)

    val sanitized = sanitizeActiveMapFilters(active, available)

    assertEquals(setOf(MapFilter.ONLY_BIKES), sanitized)
  }

  @Test
  fun `trip mode recommends the matching availability filter`() {
    assertEquals(MapFilter.HAS_BIKES, defaultAvailabilityMapFilterForTripMode(TripMode.Pedestrian))
    assertEquals(MapFilter.HAS_SLOTS, defaultAvailabilityMapFilterForTripMode(TripMode.Cyclist))
  }

  @Test
  fun `trip mode orders the recommended filter first and its counterpart last`() {
    val available = setOf(MapFilter.HAS_BIKES, MapFilter.HAS_SLOTS, MapFilter.ONLY_BIKES)

    val pedestrian = orderedMapFiltersForTripMode(TripMode.Pedestrian, available)
    assertEquals(
      listOf(MapFilter.HAS_BIKES, MapFilter.ONLY_BIKES, MapFilter.HAS_SLOTS),
      pedestrian,
    )

    val cyclist = orderedMapFiltersForTripMode(TripMode.Cyclist, available)
    assertEquals(
      listOf(MapFilter.HAS_SLOTS, MapFilter.ONLY_BIKES, MapFilter.HAS_BIKES),
      cyclist,
    )
  }

  @Test
  fun `ordered filters include every filter for every trip mode`() {
    val available = MapFilter.entries.toSet()

    listOf(TripMode.Pedestrian, TripMode.Cyclist).forEach { mode ->
      assertEquals(available, orderedMapFiltersForTripMode(mode, available).toSet())
    }
  }

  @Test
  fun `has bikes filter keeps every station with bikes regardless of slots`() {
    val stations =
      listOf(
        station(id = "mixed", bikes = 2, slots = 3),
        station(id = "only-slots", bikes = 0, slots = 5),
        station(id = "empty", bikes = 0, slots = 0),
      )

    assertEquals(
      listOf("mixed"),
      applyMapFilters(stations, setOf(MapFilter.HAS_BIKES)).map { it.id },
    )
  }

  @Test
  fun `has slots filter keeps every station with free slots regardless of bikes`() {
    val stations =
      listOf(
        station(id = "mixed", bikes = 2, slots = 3),
        station(id = "only-slots", bikes = 0, slots = 5),
        station(id = "empty", bikes = 0, slots = 0),
      )

    assertEquals(
      listOf("mixed", "only-slots"),
      applyMapFilters(stations, setOf(MapFilter.HAS_SLOTS)).map { it.id },
    )
  }
}

private fun station(
  id: String,
  bikes: Int,
  slots: Int,
  ebikes: Int = bikes,
  regularBikes: Int = bikes,
): Station =
  Station(
    id = id,
    name = id,
    address = "address-$id",
    location = GeoPoint(41.65, -0.88),
    bikesAvailable = bikes,
    slotsFree = slots,
    distanceMeters = 100,
    ebikesAvailable = ebikes,
    regularBikesAvailable = regularBikes,
  )
