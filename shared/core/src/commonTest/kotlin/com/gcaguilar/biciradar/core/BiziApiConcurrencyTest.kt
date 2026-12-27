package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class BiziApiConcurrencyTest {
  private val origin = GeoPoint(40.4168, -3.7038)
  private val discoveryUrl = City.MADRID.gbfsDiscoveryUrl
  private val infoUrl = "https://example.test/info.json"
  private val statusUrl = "https://example.test/status.json"
  private val vehicleTypesUrl = "https://example.test/vehicle_types.json"
  private val discovery =
    """
    {"data":{"feeds":[
      {"name":"station_information","url":"$infoUrl"},
      {"name":"station_status","url":"$statusUrl"},
      {"name":"vehicle_types","url":"$vehicleTypesUrl"}
    ]}}
    """.trimIndent()
  private val info =
    """
    {"data":{"stations":[
      {"station_id":"1406","name":"Plaza","lat":40.4168,"lon":-3.7038}
    ]}}
    """.trimIndent()
  private val status =
    """
    {"data":{"stations":[
      {"station_id":"1406","num_vehicles_available":4,"num_docks_available":6,
       "vehicle_types_available":[{"vehicle_type_id":"EFIT","count":2}]}
    ]}}
    """.trimIndent()
  private val vehicleTypes =
    """
    {"data":{"vehicle_types":[
      {"vehicle_type_id":"EFIT","propulsion_type":"electric"}
    ]}}
    """.trimIndent()

  @Test
  fun `late failure cannot evict replacement discovery or its vehicle types`() =
    runTest {
      val entered = CompletableDeferred<Unit>()
      val release = CompletableDeferred<Unit>()
      var discoveries = 0
      var types = 0
      var statuses = 0
      val api =
        gbfsApi { url ->
          when (url) {
            discoveryUrl -> {
              discovery.also { discoveries++ }
            }

            vehicleTypesUrl -> {
              vehicleTypes.also { types++ }
            }

            statusUrl -> {
              when (++statuses) {
                1 -> {
                  entered.complete(Unit)
                  release.await()
                  error("late failure")
                }

                2 -> {
                  error("invalidate first discovery")
                }

                else -> {
                  status
                }
              }
            }

            else -> {
              error(url)
            }
          }
        }
      val ids = listOf("1406")
      val late = async { api.fetchAvailability(ids) }
      entered.await()
      assertTrue(api.fetchAvailability(ids).isEmpty())
      assertTrue(api.fetchAvailability(ids).isNotEmpty())
      release.complete(Unit)
      assertTrue(late.await().isEmpty())
      assertTrue(api.fetchAvailability(ids).isNotEmpty())
      assertEquals(2, discoveries)
      assertEquals(2, types)
    }

  @Test
  fun `Zaragoza shares eight permits across batches and deduplicates ids`() =
    runTest {
      val release = CompletableDeferred<Unit>()
      var started = 0
      val gate =
        createClientPlugin("AvailabilityGate") {
          onRequest { _, _ ->
            started++
            release.await()
          }
        }
      val client = HttpClient(MockEngine { respond("{}") }) { install(gate) }
      val configuration = AppConfiguration(city = City.ZARAGOZA, stationsApiUrl = "https://example.test/zaragoza")
      val api = ZaragozaBiziApi(client, configuration, fallbackBiziApi)
      val first = async { api.fetchAvailability((1..8).map { it.toString() }) }
      val second = async { api.fetchAvailability(listOf("9", "9")) }
      runCurrent()
      assertEquals(8, started)
      release.complete(Unit)
      first.await()
      second.await()
      assertEquals(9, started)
    }

  @Test
  fun `fetchStations reuses the cached discovery shared with fetchAvailability`() =
    runTest {
      var discoveryRequests = 0
      var statusRequests = 0
      val api =
        gbfsApi { url ->
          when (url) {
            discoveryUrl -> {
              discoveryRequests++
              discovery
            }

            infoUrl -> {
              info
            }

            statusUrl -> {
              statusRequests++
              status
            }

            vehicleTypesUrl -> {
              vehicleTypes
            }

            else -> {
              error("Unexpected URL $url")
            }
          }
        }

      assertEquals(listOf("1406"), api.fetchStations(origin).map { it.id })
      assertEquals(listOf("1406"), api.fetchStations(origin).map { it.id })
      val availability = api.fetchAvailability(listOf("1406"))
      assertEquals(4, availability.getValue("1406").bikesAvailable)

      assertEquals(1, discoveryRequests)
      assertEquals(3, statusRequests)
    }

  @Test
  fun `concurrent discovery fetches are single-flight`() =
    runTest {
      val discoveryEntered = CompletableDeferred<Unit>()
      val releaseDiscovery = CompletableDeferred<Unit>()
      var discoveryRequests = 0
      val api =
        gbfsApi { url ->
          when (url) {
            discoveryUrl -> {
              discoveryRequests++
              discoveryEntered.complete(Unit)
              if (discoveryRequests == 1) releaseDiscovery.await()
              discovery
            }

            infoUrl -> {
              info
            }

            statusUrl -> {
              status
            }

            vehicleTypesUrl -> {
              vehicleTypes
            }

            else -> {
              error("Unexpected URL $url")
            }
          }
        }

      val first = async(start = CoroutineStart.UNDISPATCHED) { api.fetchStations(origin) }
      discoveryEntered.await()
      val second = async(start = CoroutineStart.UNDISPATCHED) { api.fetchStations(origin) }
      runCurrent()
      assertEquals(1, discoveryRequests)

      releaseDiscovery.complete(Unit)
      assertEquals(listOf("1406"), first.await().map { it.id })
      assertEquals(listOf("1406"), second.await().map { it.id })
      assertEquals(1, discoveryRequests)
    }

  @Test
  fun `concurrent vehicle type resolution is single-flight`() =
    runTest {
      val vehicleTypesEntered = CompletableDeferred<Unit>()
      val releaseVehicleTypes = CompletableDeferred<Unit>()
      var vehicleTypesRequests = 0
      val api =
        gbfsApi { url ->
          when (url) {
            discoveryUrl -> {
              discovery
            }

            infoUrl -> {
              info
            }

            statusUrl -> {
              status
            }

            vehicleTypesUrl -> {
              vehicleTypesRequests++
              vehicleTypesEntered.complete(Unit)
              if (vehicleTypesRequests == 1) releaseVehicleTypes.await()
              vehicleTypes
            }

            else -> {
              error("Unexpected URL $url")
            }
          }
        }

      val first = async(start = CoroutineStart.UNDISPATCHED) { api.fetchStations(origin) }
      vehicleTypesEntered.await()
      val second = async(start = CoroutineStart.UNDISPATCHED) { api.fetchStations(origin) }
      runCurrent()
      assertEquals(1, vehicleTypesRequests)

      releaseVehicleTypes.complete(Unit)
      assertEquals(2, first.await().single().ebikesAvailable)
      assertEquals(2, second.await().single().ebikesAvailable)
      assertEquals(1, vehicleTypesRequests)
    }

  @Test
  fun `Zaragoza availability runs concurrently preserves order and tolerates failures`() =
    runTest {
      val firstRequestStarted = CompletableDeferred<Unit>()
      val secondRequestStarted = CompletableDeferred<Unit>()
      val releaseFirstRequest = CompletableDeferred<Unit>()
      val requestMutex = Mutex()
      var requests = 0
      val configuration =
        AppConfiguration(
          city = City.ZARAGOZA,
          stationsApiUrl = "https://example.test/zaragoza",
        )
      val engine =
        MockEngine.create {
          dispatcher = StandardTestDispatcher(testScheduler)
          addHandler { request ->
            val id =
              request.url.encodedPath
                .substringAfterLast('/')
                .removeSuffix(".json")
            val callIndex =
              requestMutex.withLock {
                requests++
                requests
              }
            when (callIndex) {
              1 -> {
                firstRequestStarted.complete(Unit)
                releaseFirstRequest.await()
              }

              2 -> {
                secondRequestStarted.complete(Unit)
              }
            }
            if (id == "fail") {
              respond(content = "", status = HttpStatusCode.InternalServerError)
            } else {
              respond(
                content =
                  """
                  {"id":"$id","title":"Station $id","address":"","estado":"IN_SERVICE",
                   "bicisDisponibles":3,"anclajesDisponibles":4,
                   "geometry":{"coordinates":[-0.88,41.65]}}
                  """.trimIndent(),
                status = HttpStatusCode.OK,
                headers = jsonHeaders,
              )
            }
          }
        }
      val client =
        HttpClient(engine) {
          install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
      val api = ZaragozaBiziApi(client, configuration, fallbackBiziApi)

      val fetch = async { api.fetchAvailability(listOf("a", "fail", "b")) }
      firstRequestStarted.await()
      val secondObserved = withTimeoutOrNull(5_000) { secondRequestStarted.await() }
      releaseFirstRequest.complete(Unit)
      val result = fetch.await()

      assertTrue(secondObserved != null, "Zaragoza availability requests must run concurrently")
      assertEquals(listOf("a", "b"), result.keys.toList())
      assertEquals(3, result.getValue("a").bikesAvailable)
      assertEquals(4, result.getValue("b").slotsFree)
      assertEquals(3, requestMutex.withLock { requests })
    }

  @Test
  fun `failed fetchStations invalidates cached discovery so stale feeds recover`() =
    runTest {
      val staleInfoUrl = "https://example.test/stale-info.json"
      val freshInfoUrl = "https://example.test/fresh-info.json"
      var discoveryRequests = 0
      var staleInfoRequests = 0
      var freshInfoRequests = 0
      val api =
        gbfsApi { url ->
          when (url) {
            discoveryUrl -> {
              discoveryRequests++
              val infoUrl = if (discoveryRequests == 1) staleInfoUrl else freshInfoUrl
              """
              {"data":{"feeds":[
                {"name":"station_information","url":"$infoUrl"},
                {"name":"station_status","url":"$statusUrl"}
              ]}}
              """.trimIndent()
            }

            staleInfoUrl -> {
              staleInfoRequests++
              "not valid json"
            }

            freshInfoUrl -> {
              freshInfoRequests++
              info
            }

            statusUrl -> {
              status
            }

            vehicleTypesUrl -> {
              vehicleTypes
            }

            else -> {
              error("Unexpected URL $url")
            }
          }
        }

      assertFailsWith<Throwable> { api.fetchStations(origin) }
      assertEquals(listOf("1406"), api.fetchStations(origin).map { it.id })
      assertEquals(2, discoveryRequests)
      assertEquals(1, staleInfoRequests)
      assertEquals(1, freshInfoRequests)
    }

  @Test
  fun `city switch during discovery keeps cache key and discovery url matched`() =
    runTest {
      val madridDiscoveryEntered = CompletableDeferred<Unit>()
      val releaseMadridDiscovery = CompletableDeferred<Unit>()
      var madridDiscoveryRequests = 0
      var barcelonaDiscoveryRequests = 0
      val settings = FakeSettingsRepository(selectedCityValue = City.MADRID)
      val client =
        HttpClient(
          MockEngine { request ->
            val url = request.url.toString()
            when (url) {
              City.MADRID.gbfsDiscoveryUrl -> {
                madridDiscoveryRequests++
                if (madridDiscoveryRequests == 1) {
                  madridDiscoveryEntered.complete(Unit)
                  releaseMadridDiscovery.await()
                }
                respond(content = discovery, status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              City.BARCELONA.gbfsDiscoveryUrl -> {
                barcelonaDiscoveryRequests++
                respond(content = discovery, status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              infoUrl -> {
                respond(content = info, status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              statusUrl -> {
                respond(content = status, status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              vehicleTypesUrl -> {
                respond(content = vehicleTypes, status = HttpStatusCode.OK, headers = jsonHeaders)
              }

              else -> {
                error("Unexpected URL $url")
              }
            }
          },
        ) {
          install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
      val api =
        GbfsBiziApi(
          httpClient = client,
          configuration = AppConfiguration(city = City.MADRID),
          settingsRepository = settings,
        )

      val first = async(start = CoroutineStart.UNDISPATCHED) { api.fetchStations(origin) }
      madridDiscoveryEntered.await()
      settings.selectedCity.value = City.BARCELONA
      val second = async(start = CoroutineStart.UNDISPATCHED) { api.fetchStations(origin) }
      settings.selectedCity.value = City.MADRID
      releaseMadridDiscovery.complete(Unit)

      assertEquals(listOf("1406"), first.await().map { it.id })
      assertEquals(listOf("1406"), second.await().map { it.id })
      assertEquals(1, madridDiscoveryRequests)
      assertEquals(1, barcelonaDiscoveryRequests)
    }

  private fun gbfsApi(responder: suspend (String) -> String): GbfsBiziApi =
    GbfsBiziApi(
      httpClient =
        HttpClient(
          MockEngine { request ->
            val body = responder(request.url.toString())
            respond(
              content = body,
              status = HttpStatusCode.OK,
              headers = jsonHeaders,
            )
          },
        ) {
          install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        },
      configuration = AppConfiguration(city = City.MADRID),
    )

  private companion object {
    val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    val fallbackBiziApi =
      object : BiziApi {
        override suspend fun fetchStations(origin: GeoPoint): List<Station> = emptyList()

        override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> = emptyMap()
      }
  }
}
