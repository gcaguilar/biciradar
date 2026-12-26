package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.distanceBetween
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

interface BiziApi {
  suspend fun fetchStations(origin: GeoPoint): List<Station>

  suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability>
}

interface DatosBiziApi {
  /** Whether hourly usage patterns are available for [cityId]. */
  fun supports(cityId: String): Boolean

  suspend fun fetchPatterns(
    cityId: String,
    stationId: String,
  ): List<StationHourlyPattern>
}

/**
 * Zaragoza provider: datosbizi.com is the only source of usage patterns for
 * that city. Every other city is served by the BiciRadar backend (see
 * `RoutingDatosBiziApi`).
 */
class DatosBiziApiImpl(
  private val httpClient: HttpClient,
) : DatosBiziApi {
  override fun supports(cityId: String): Boolean = cityId == City.ZARAGOZA.id

  override suspend fun fetchPatterns(
    cityId: String,
    stationId: String,
  ): List<StationHourlyPattern> {
    if (!supports(cityId)) return emptyList()
    return httpClient
      .get(
        "https://datosbizi.com/api/patterns?stationId=${stationId.trimStart('0').ifEmpty { "0" }}",
      ).body()
  }
}

data class StationAvailability(
  val bikesAvailable: Int,
  val slotsFree: Int,
  val ebikesAvailable: Int = 0,
  val regularBikesAvailable: Int = 0,
)

class GbfsBiziApi(
  private val httpClient: HttpClient,
  private val configuration: AppConfiguration,
  private val settingsRepository: SettingsRepository? = null,
  private val logger: Logger = NoOpLogger,
) : BiziApi {
  private class DiscoveryEntry(
    val data: GbfsDiscoveryData,
  ) {
    val propulsionLock = Mutex()
    var propulsion: Map<String, String>? = null
  }

  private val discoveryCache = mutableMapOf<String, DiscoveryEntry>()
  private val discoveryCacheLock = Mutex()

  private data class GbfsTarget(
    val cacheKey: String,
    val discoveryUrl: String,
  )

  private fun currentTarget(): GbfsTarget {
    val city = settingsRepository?.currentSelectedCity()
    return GbfsTarget(
      cacheKey = city?.id ?: configuration.gbfsDiscoveryUrl,
      discoveryUrl = city?.gbfsDiscoveryUrl ?: configuration.gbfsDiscoveryUrl,
    )
  }

  override suspend fun fetchStations(origin: GeoPoint): List<Station> {
    val target = currentTarget()
    val discovery = discoveryFor(target) ?: error("No GBFS discovery feed found for ${target.cacheKey}")
    return try {
      val stationInfoUrl =
        discovery.data.feeds
          .firstOrNull { it.name == "station_information" }
          ?.url
          ?: error("No station_information feed found")
      val stationStatusUrl =
        discovery.data.feeds
          .firstOrNull { it.name == "station_status" }
          ?.url
          ?: error("No station_status feed found")

      val stationInfo = httpClient.get(stationInfoUrl).body<GbfsStationInfoEnvelope>()
      val stationStatus = httpClient.get(stationStatusUrl).body<GbfsStationStatusEnvelope>()
      val propulsion = resolveVehicleTypePropulsion(discovery, target)

      val statusById = stationStatus.data.stations.associateBy { it.stationId }

      stationInfo.data.stations
        .mapNotNull { info ->
          // Some feeds publish unplaced stations at (0, 0); they would distort the map.
          if (info.latitude == 0.0 && info.longitude == 0.0) return@mapNotNull null
          val status = statusById[info.stationId] ?: return@mapNotNull null
          val location = GeoPoint(info.latitude, info.longitude)
          val (ebikesCount, regularBikesCount) = status.bikeBreakdown(propulsion)

          Station(
            id = info.stationId,
            name = info.name,
            address = info.address ?: info.name,
            location = location,
            bikesAvailable = status.bikesAvailable,
            slotsFree = status.numDocksAvailable,
            distanceMeters = distanceBetween(origin, location),
            sourceLabel = "GBFS",
            ebikesAvailable = ebikesCount,
            regularBikesAvailable = regularBikesCount,
            updatedAtEpoch = gbfsTimestampToEpochMillis(status.lastReported),
          )
        }.sortedBy(Station::distanceMeters)
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (error: Throwable) {
      withContext(NonCancellable) { invalidateCaches(target, discovery) }
      throw error
    }
  }

  override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> {
    val target = currentTarget()
    val discovery = discoveryFor(target) ?: return emptyMap()
    return try {
      val stationStatusUrl =
        discovery.data.feeds
          .firstOrNull { it.name == "station_status" }
          ?.url ?: return emptyMap()
      val propulsion = resolveVehicleTypePropulsion(discovery, target)
      val stationStatus = httpClient.get(stationStatusUrl).body<GbfsStationStatusEnvelope>()
      val statusById = stationStatus.data.stations.associateBy { it.stationId }

      stationIds
        .mapNotNull { id ->
          val status = statusById[id] ?: return@mapNotNull null
          val (ebikesCount, regularBikesCount) = status.bikeBreakdown(propulsion)

          id to
            StationAvailability(
              bikesAvailable = status.bikesAvailable,
              slotsFree = status.numDocksAvailable,
              ebikesAvailable = ebikesCount,
              regularBikesAvailable = regularBikesCount,
            )
        }.toMap()
    } catch (cancelled: CancellationException) {
      throw cancelled
    } catch (e: Exception) {
      withContext(NonCancellable) { invalidateCaches(target, discovery) }
      logger.logNetworkFailure("GbfsBiziApi", "Failed to fetch availability for ${target.cacheKey}", e)
      emptyMap()
    }
  }

  /** Resolves and caches the discovery document; the feeds rarely change. */
  private suspend fun discoveryFor(target: GbfsTarget): DiscoveryEntry? =
    discoveryCacheLock.withLock {
      discoveryCache[target.cacheKey]?.let { return@withLock it }
      val discovery =
        runCatchingCancellable {
          httpClient.get(target.discoveryUrl).body<GbfsDiscoveryEnvelope>()
        }.onFailure { error ->
          logger.logNetworkFailure(
            "GbfsBiziApi",
            "Failed to resolve GBFS discovery for ${target.cacheKey}",
            error,
          )
        }.getOrNull() ?: return@withLock null
      DiscoveryEntry(discovery.data).also { discoveryCache[target.cacheKey] = it }
    }

  /**
   * Maps `vehicle_type_id` to its GBFS `propulsion_type`. Official feeds keep
   * operator ids (`FIT`, `EFIT`, `BOOST`, ...), so the country-agnostic id
   * heuristic alone is not enough to tell e-bikes apart.
   */
  private suspend fun resolveVehicleTypePropulsion(
    discovery: DiscoveryEntry,
    target: GbfsTarget,
  ): Map<String, String> =
    discovery.propulsionLock.withLock {
      discovery.propulsion?.let { return@withLock it }
      val vehicleTypesUrl =
        discovery.data.feeds
          .firstOrNull { it.name == "vehicle_types" }
          ?.url
      if (vehicleTypesUrl == null) {
        discovery.propulsion = emptyMap()
        return@withLock emptyMap()
      }
      val types =
        runCatchingCancellable {
          httpClient.get(vehicleTypesUrl).body<GbfsVehicleTypesEnvelope>()
        }.onFailure { error ->
          logger.logNetworkFailure(
            "GbfsBiziApi",
            "Failed to resolve vehicle types for ${target.cacheKey}",
            error,
          )
        }.getOrNull() ?: return@withLock emptyMap()
      val propulsion = types.data.vehicleTypes.associate { it.vehicleTypeId to it.propulsionType }
      discovery.propulsion = propulsion
      propulsion
    }

  private fun GbfsStationStatus.bikeBreakdown(propulsion: Map<String, String>): Pair<Int, Int> {
    val types = vehicleTypesAvailable ?: return 0 to 0
    if (types.isEmpty()) return 0 to 0
    val total = bikesAvailable.coerceAtLeast(0)
    val electric =
      types
        .filter { type ->
          propulsion[type.vehicleTypeId]?.contains("electric", ignoreCase = true)
            ?: type.vehicleTypeId.looksElectric()
        }.sumOf { it.count }
    // GBFS 3.0 counts can include overflow vehicles, so never exceed the total.
    val ebikes = electric.coerceAtMost(total)
    return ebikes to (total - ebikes)
  }

  private fun String.looksElectric(): Boolean =
    contains("ebike", ignoreCase = true) ||
      contains("e-bike", ignoreCase = true) ||
      contains("electric", ignoreCase = true) ||
      contains("efit", ignoreCase = true) ||
      contains("boost", ignoreCase = true)

  private suspend fun invalidateCaches(
    target: GbfsTarget,
    discovery: DiscoveryEntry,
  ) {
    discoveryCacheLock.withLock {
      if (discoveryCache[target.cacheKey] === discovery) discoveryCache.remove(target.cacheKey)
    }
  }
}

/**
 * Zaragoza provider: reads the city council's open-data API and falls back to the
 * operator's GBFS feed, which shares the same station ids.
 */
class ZaragozaBiziApi(
  private val httpClient: HttpClient,
  private val configuration: AppConfiguration,
  private val fallback: BiziApi,
) : BiziApi {
  override suspend fun fetchStations(origin: GeoPoint): List<Station> =
    runCatchingCancellable {
      fetchOfficialStations(origin)
    }.getOrElse {
      fallback.fetchStations(origin)
    }

  override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> =
    coroutineScope {
      stationIds
        .distinct()
        .map { id ->
          async {
            availabilityPermits.withPermit {
              runCatchingCancellable {
                val station =
                  httpClient
                    .get(configuration.stationAvailabilityUrl(id))
                    .body<ZaragozaStation>()
                id to
                  StationAvailability(
                    bikesAvailable = station.bikesAvailable,
                    slotsFree = station.slotsFree,
                  )
              }.getOrNull()
            }
          }
        }.awaitAll()
        .filterNotNull()
        .toMap()
    }

  private suspend fun fetchOfficialStations(origin: GeoPoint): List<Station> {
    val pageSize = 100
    val firstPage =
      httpClient
        .get(configuration.stationsApiUrl(start = 0, rows = pageSize))
        .body<ZaragozaStationsEnvelope>()
    val totalCount = firstPage.totalCount ?: firstPage.result.size
    val allRawStations = firstPage.result.toMutableList()

    var start = pageSize
    while (allRawStations.size < totalCount) {
      val page =
        httpClient
          .get(configuration.stationsApiUrl(start = start, rows = pageSize))
          .body<ZaragozaStationsEnvelope>()
      if (page.result.isEmpty()) break
      allRawStations += page.result
      start += pageSize
    }

    return allRawStations
      .asSequence()
      .filter { station ->
        station.geometry.coordinates.size >= 2 && station.status.equals("IN_SERVICE", ignoreCase = true)
      }.map { station ->
        val latitude = station.geometry.coordinates[1]
        val longitude = station.geometry.coordinates[0]
        val location = GeoPoint(latitude, longitude)
        Station(
          id = station.id,
          name = station.title,
          address = station.address.ifBlank { station.title },
          location = location,
          bikesAvailable = station.bikesAvailable,
          slotsFree = station.slotsFree,
          distanceMeters = distanceBetween(origin, location),
          sourceLabel = "Ayuntamiento de Zaragoza",
        )
      }.sortedBy(Station::distanceMeters)
      .toList()
      .takeIf { it.isNotEmpty() }
      ?: error("Official Zaragoza Bizi feed returned no stations.")
  }
}

class RoutingBiziApi(
  private val settingsRepository: SettingsRepository,
  private val cityRegistry: CityRegistry,
  private val gbfsBiziApi: GbfsBiziApi,
  private val zaragozaBiziApi: ZaragozaBiziApi,
) : BiziApi {
  override suspend fun fetchStations(origin: GeoPoint): List<Station> = delegate().fetchStations(origin)

  override suspend fun fetchAvailability(stationIds: List<String>): Map<String, StationAvailability> =
    delegate().fetchAvailability(stationIds)

  private suspend fun delegate(): BiziApi {
    val currentCity = settingsRepository.currentSelectedCity()
    val strategy = cityRegistry.cityById(currentCity.id)?.apiStrategy ?: currentCity.apiStrategy()
    return when (strategy) {
      BiziApiStrategy.Official -> zaragozaBiziApi
      BiziApiStrategy.Gbfs -> gbfsBiziApi
    }
  }
}

private const val MAX_CONCURRENT_AVAILABILITY_REQUESTS = 8
private val availabilityPermits = Semaphore(MAX_CONCURRENT_AVAILABILITY_REQUESTS)

@Serializable
private data class ZaragozaStationsEnvelope(
  val result: List<ZaragozaStation> = emptyList(),
  val totalCount: Int? = null,
)

@Serializable
private data class ZaragozaStation(
  val id: String,
  val title: String,
  val address: String,
  @SerialName("estado") val status: String,
  @SerialName("bicisDisponibles") val bikesAvailable: Int = 0,
  @SerialName("anclajesDisponibles") val slotsFree: Int = 0,
  val geometry: ZaragozaGeometry,
)

@Serializable
private data class ZaragozaGeometry(
  val coordinates: List<Double> = emptyList(),
)

@Serializable
private data class GbfsDiscoveryEnvelope(
  val data: GbfsDiscoveryData,
)

@Serializable(with = GbfsDiscoveryDataSerializer::class)
private data class GbfsDiscoveryData(
  val feeds: List<GbfsFeed> = emptyList(),
)

private object GbfsDiscoveryDataSerializer : KSerializer<GbfsDiscoveryData> {
  override val descriptor = buildClassSerialDescriptor("GbfsDiscoveryData")

  override fun deserialize(decoder: Decoder): GbfsDiscoveryData {
    // GBFS 3.0 keeps feeds at data.feeds; GBFS 2.x nests them per language
    // (data.es.feeds, data.en.feeds, ...).
    val map = decoder.decodeSerializableValue(MapSerializer(String.serializer(), JsonElement.serializer()))
    val direct = map["feeds"] as? JsonArray
    val nested =
      map.values
        .filterIsInstance<JsonObject>()
        .firstNotNullOfOrNull { it["feeds"] as? JsonArray }
    val elements = direct ?: nested ?: return GbfsDiscoveryData()
    val feeds =
      Json.decodeFromJsonElement(
        ListSerializer(GbfsFeed.serializer()),
        elements,
      )
    return GbfsDiscoveryData(feeds)
  }

  override fun serialize(
    encoder: Encoder,
    value: GbfsDiscoveryData,
  ) {
    encoder.encodeSerializableValue(
      MapSerializer(String.serializer(), GbfsDiscoveryLanguage.serializer()),
      mapOf("en" to GbfsDiscoveryLanguage(value.feeds)),
    )
  }
}

@Serializable
private data class GbfsDiscoveryLanguage(
  val feeds: List<GbfsFeed> = emptyList(),
)

@Serializable
private data class GbfsFeed(
  val name: String,
  val url: String,
)

@Serializable
private data class GbfsStationInfoEnvelope(
  val data: GbfsStationInfoData,
)

@Serializable
private data class GbfsStationInfoData(
  val stations: List<GbfsStationInfo> = emptyList(),
)

@Serializable
private data class GbfsStationInfo(
  @SerialName("station_id") val stationId: String,
  @Serializable(with = LocalizedTextSerializer::class) val name: String,
  @SerialName("lat") val latitude: Double,
  @SerialName("lon") val longitude: Double,
  @Serializable(with = LocalizedTextSerializer::class) val address: String? = null,
)

/**
 * GBFS 3.0 allows `name`/`address` to be a language list
 * (`[{"text": "...", "language": "es"}, ...]`) instead of a plain string.
 * Picks Spanish, then English, then the first entry.
 */
private object LocalizedTextSerializer : KSerializer<String> {
  override val descriptor = PrimitiveSerialDescriptor("LocalizedText", PrimitiveKind.STRING)

  override fun deserialize(decoder: Decoder): String {
    val jsonDecoder = decoder as? JsonDecoder ?: return decoder.decodeString()
    val element = jsonDecoder.decodeJsonElement()
    return when (element) {
      is JsonPrimitive -> element.content
      is JsonArray -> pick(element)
      is JsonObject -> (element["text"] as? JsonPrimitive)?.content ?: ""
    }
  }

  private fun pick(array: JsonArray): String {
    val entries = array.mapNotNull { entry -> (entry as? JsonObject)?.let { textEntry(it) } }
    val byLanguage = entries.associate { it.second to it.first }
    return byLanguage["es"] ?: byLanguage["en"] ?: entries.firstOrNull()?.first ?: ""
  }

  private fun textEntry(entry: JsonObject): Pair<String, String?>? {
    val text = (entry["text"] as? JsonPrimitive)?.content ?: return null
    return text to (entry["language"] as? JsonPrimitive)?.content
  }

  override fun serialize(
    encoder: Encoder,
    value: String,
  ) {
    encoder.encodeString(value)
  }
}

@Serializable
private data class GbfsStationStatusEnvelope(
  val data: GbfsStationStatusData,
)

@Serializable
private data class GbfsStationStatusData(
  val stations: List<GbfsStationStatus> = emptyList(),
)

@Serializable
private data class GbfsStationStatus(
  @SerialName("station_id") val stationId: String,
  @SerialName("num_bikes_available") val numBikesAvailable: Int? = null,
  @SerialName("num_vehicles_available") val numVehiclesAvailable: Int? = null,
  @SerialName("num_docks_available") val numDocksAvailable: Int,
  @SerialName("vehicle_types_available") val vehicleTypesAvailable: List<VehicleTypeAvailable>? = null,
  @SerialName("last_reported") val lastReported: JsonElement? = null,
) {
  /** GBFS 3.0 renamed `num_bikes_available` to `num_vehicles_available`. */
  val bikesAvailable: Int
    get() = numBikesAvailable ?: numVehiclesAvailable ?: 0
}

@Serializable
private data class VehicleTypeAvailable(
  @SerialName("vehicle_type_id") val vehicleTypeId: String,
  val count: Int,
)

@Serializable
private data class GbfsVehicleTypesEnvelope(
  val data: GbfsVehicleTypesData,
)

@Serializable
private data class GbfsVehicleTypesData(
  @SerialName("vehicle_types") val vehicleTypes: List<GbfsVehicleType> = emptyList(),
)

@Serializable
private data class GbfsVehicleType(
  @SerialName("vehicle_type_id") val vehicleTypeId: String,
  @SerialName("propulsion_type") val propulsionType: String = "",
)
