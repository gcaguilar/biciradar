package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.local.StationEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class StationProjectionTest {
  @Test
  fun reusesStationsOnlyWhileRowsAndLocationRemainValid() {
    val projection = StationProjection()
    val city = City.ZARAGOZA
    val metadata = CacheMetadata(city.id, 100L)
    val row = StationEntity("1", "Centro", "", 41.6, -0.8, 3, 5, 1, 2, 100L)
    val rows = listOf(row)
    val session = StationsSession()
    val initial = projection.merge(rows, metadata, city, session)
    val loading = projection.merge(rows, metadata.copy(lastUpdated = 200L), city, session.copy(isLoading = true))
    assertSame(initial.stations, loading.stations)
    assertTrue(loading.isLoading)
    assertEquals(200L, loading.lastUpdatedEpoch)
    assertTrue(initial.stations.single().distanceMeters > 0)
    val moved = session.copy(userLocation = GeoPoint(row.latitude, row.longitude))
    val relocated = projection.merge(rows, metadata, city, moved)
    assertEquals(0, relocated.stations.single().distanceMeters)
    val changed = listOf(row.copy(bikesAvailable = 0))
    val updated = projection.merge(changed, metadata, city, moved)
    assertEquals(0, updated.stations.single().bikesAvailable)
    val mismatch = projection.merge(changed, metadata.copy(cityId = "other"), city, moved)
    assertTrue(mismatch.stations.isEmpty())
    val recovered = projection.merge(rows, metadata, city, session)
    assertEquals(1, recovered.stations.size)
    val failed = projection.merge(rows, metadata, city, session.copy(hardFailure = true))
    assertTrue(failed.stations.isEmpty())
  }
}
