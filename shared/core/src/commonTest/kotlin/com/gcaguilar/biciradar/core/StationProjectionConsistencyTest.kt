package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.local.StationEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StationProjectionConsistencyTest {
  private val cityA = City.ZARAGOZA
  private val cityB = City.MADRID
  private val session = StationsSession()

  private fun row(
    id: String,
    updatedAt: Long = 100L,
  ) = StationEntity(
    id = id,
    name = "Station $id",
    address = "Street",
    latitude = cityA.defaultLatitude,
    longitude = cityA.defaultLongitude,
    bikesAvailable = 3,
    slotsFree = 5,
    ebikesAvailable = 1,
    regularBikesAvailable = 2,
    updatedAt = updatedAt,
  )

  @Test
  fun `projection hides rows when metadata belongs to another city and recovers for the new city`() {
    val projection = StationProjection()
    val oldRows = listOf(row("old"))
    val oldMetadata = CacheMetadata(cityA.id, 100L)
    assertEquals(
      listOf("old"),
      projection.merge(oldRows, oldMetadata, cityA, session).stations.map { it.id },
    )

    val mismatch = projection.merge(oldRows, oldMetadata, cityB, session)
    assertTrue(mismatch.stations.isEmpty())

    val newRows = listOf(row("new", updatedAt = 200L))
    val settled = projection.merge(newRows, CacheMetadata(cityB.id, 200L), cityB, session)
    assertEquals(listOf("new"), settled.stations.map { it.id })
    assertEquals(200L, settled.lastUpdatedEpoch)
  }

  @Test
  fun `partial availability row update preserves global freshness timestamp`() {
    val projection = StationProjection()
    val metadata = CacheMetadata(cityA.id, 100L)
    val rows = listOf(row("s1"), row("s2"))
    val initial = projection.merge(rows, metadata, cityA, session)
    assertEquals(listOf("s1", "s2"), initial.stations.map { it.id })
    assertEquals(100L, initial.lastUpdatedEpoch)

    val partiallyUpdatedRows = listOf(row("s1", updatedAt = 200L).copy(bikesAvailable = 1), row("s2"))
    val updated = projection.merge(partiallyUpdatedRows, metadata, cityA, session)
    assertEquals(1, updated.stations.first { it.id == "s1" }.bikesAvailable)
    assertEquals(3, updated.stations.first { it.id == "s2" }.bikesAvailable)
    assertEquals(100L, updated.lastUpdatedEpoch)
  }

  @Test
  fun `invalidated projection resets fully and recovers after failure`() {
    val projection = StationProjection()
    val rows = listOf(row("old"))
    val metadata = CacheMetadata(cityA.id, 100L)
    val initial = projection.merge(rows, metadata, cityA, session)
    assertEquals(1, initial.stations.size)

    val cleared = projection.merge(emptyList(), null, cityA, session)
    assertTrue(cleared.stations.isEmpty())

    val recovered = projection.merge(rows, metadata, cityA, session)
    assertEquals(listOf("old"), recovered.stations.map { it.id })

    val failed = projection.merge(rows, metadata, cityA, session.copy(hardFailure = true))
    assertTrue(failed.stations.isEmpty())
    val recoveredAfterFailure = projection.merge(rows, metadata, cityA, session)
    assertEquals(listOf("old"), recoveredAfterFailure.stations.map { it.id })
  }
}
