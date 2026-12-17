package com.gcaguilar.biciradar.core

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class ZaragozaBiziApiTest {
  private val origin = GeoPoint(41.6488, -0.8751)

  private class FakeFallback(
    private val stations: List<Station>,
  ) : BiziApi {
    override suspend fun fetchStations(origin: GeoPoint): List<Station> = stations

    override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> = emptyMap()
  }

  @Test
  fun `falls back to the GBFS provider when the official API fails`() =
    runTest {
      val gbfsStation =
        Station(
          id = "279",
          name = "193- Pza. La Ermita",
          address = "193- Pza. La Ermita",
          location = origin,
          bikesAvailable = 3,
          slotsFree = 9,
          distanceMeters = 0,
          sourceLabel = "GBFS",
        )
      val client =
        HttpClient(MockEngine { respond(content = "", status = HttpStatusCode.InternalServerError) }) {
          install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
      val api = ZaragozaBiziApi(client, AppConfiguration(city = City.ZARAGOZA), FakeFallback(listOf(gbfsStation)))

      assertEquals(listOf("279"), api.fetchStations(origin).map { it.id })
    }

  @Test
  fun `remote catalogs still decode the legacy CityBikes strategy name`() {
    val entry =
      Json.decodeFromString<CityCatalogEntry>(
        """{"id":"zaragoza","displayName":"Zaragoza","gbfsDiscoveryUrl":"u","defaultLatitude":1.0,
          "defaultLongitude":1.0,"supportsUsagePatterns":true,"supportsEbikes":true,"apiStrategy":"CityBikes"}""",
      )

    assertEquals(BiziApiStrategy.Official, entry.apiStrategy)
  }
}
