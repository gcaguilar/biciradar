package com.gcaguilar.biciradar.mobileui

import com.gcaguilar.biciradar.core.GeoPoint
import com.gcaguilar.biciradar.core.Station
import com.gcaguilar.biciradar.core.StationHourlyPattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StationExpectationTest {
  @Test
  fun `data for current hour and day type gives bikes and docks`() {
    val result = stationExpectation(station(slots = 4), listOf(pattern(8, 2.6, 5.4)), 8, false)
    assertEquals(StationExpectation(bikes = 3, docks = 5), result)
  }

  @Test
  fun `no patterns gives null`() {
    assertNull(stationExpectation(station(), emptyList(), 8, false))
  }

  @Test
  fun `other hour is not approximated`() {
    assertNull(stationExpectation(station(), listOf(pattern(9, 3.0, 3.0)), 8, false))
  }

  @Test
  fun `other day type gives null`() {
    assertNull(stationExpectation(station(), listOf(pattern(8, 3.0, 3.0, "WEEKEND")), 8, false))
  }

  @Test
  fun `weekend uses weekend pattern`() {
    val result = stationExpectation(station(), listOf(pattern(8, 1.0, 2.0, "WEEKEND")), 8, true)
    assertEquals(StationExpectation(1, 2), result)
  }

  @Test
  fun `unpublished docks only show bikes`() {
    assertEquals(
      StationExpectation(bikes = 3, docks = null),
      stationExpectation(station(slots = -1), listOf(pattern(8, 3.0, 4.0)), 8, false),
    )
    assertEquals(
      StationExpectation(bikes = 3, docks = null),
      stationExpectation(station(slots = 0), listOf(pattern(8, 3.0, 0.0)), 8, false),
    )
  }

  @Test
  fun `zero samples gives null`() {
    assertNull(stationExpectation(station(), listOf(pattern(8, 3.0, 3.0, samples = 0)), 8, false))
  }

  private fun pattern(
    hour: Int,
    bikes: Double,
    anchors: Double,
    dayType: String = "WEEKDAY",
    samples: Int = 10,
  ) = StationHourlyPattern("s", dayType, hour, bikes, anchors, 0.5, samples)

  private fun station(slots: Int = 4) =
    Station(
      id = "s",
      name = "S",
      address = "",
      location = GeoPoint(0.0, 0.0),
      bikesAvailable = 3,
      slotsFree = slots,
      distanceMeters = 100,
    )
}
