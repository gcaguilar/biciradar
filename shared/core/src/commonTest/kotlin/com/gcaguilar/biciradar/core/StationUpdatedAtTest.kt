package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.local.StationEntity
import com.gcaguilar.biciradar.core.local.toDomain
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StationUpdatedAtTest {
  @Test
  fun `station json without updatedAtEpoch keeps backward compatibility`() {
    val station =
      Json { ignoreUnknownKeys = true }
        .decodeFromString<Station>(
          """
          {
            "id":"1406",
            "name":"Plaza",
            "address":"Centro",
            "location":{"latitude":41.65,"longitude":-0.88},
            "bikesAvailable":4,
            "slotsFree":6,
            "distanceMeters":120
          }
          """.trimIndent(),
        )

    assertNull(station.updatedAtEpoch)
  }

  @Test
  fun `station entity preserves its updated timestamp in domain mapping`() {
    val station =
      StationEntity(
        id = "1406",
        name = "Plaza",
        address = "Centro",
        latitude = 41.65,
        longitude = -0.88,
        bikesAvailable = 4,
        slotsFree = 6,
        ebikesAvailable = 1,
        regularBikesAvailable = 3,
        updatedAt = 1_234_567L,
      ).toDomain(origin = GeoPoint(41.65, -0.88))

    assertEquals(1_234_567L, station.updatedAtEpoch)
  }
}
