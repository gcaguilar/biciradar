package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.local.StationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

/**
 * Intervalo de refresco del caché de estaciones (1 minuto).
 */
const val STATION_CACHE_REFRESH_INTERVAL_MS = 60 * 1000L // 1 minute

internal fun BiciRadarDatabase.stationEntities() =
  biciradarQueries.getAllStations { id, name, address, latitude, longitude, bikes, slots, ebikes, regular, updated ->
    StationEntity(
      id = id,
      name = name,
      address = address.orEmpty(),
      latitude = latitude,
      longitude = longitude,
      bikesAvailable = bikes.toInt(),
      slotsFree = slots.toInt(),
      ebikesAvailable = ebikes.toInt(),
      regularBikesAvailable = regular.toInt(),
      updatedAt = updated,
    )
  }

class StationCacheStore(
  private val database: BiciRadarDatabase,
) : StationCacheStorage {
  override fun loadStations(cityId: String): List<StationEntity>? =
    try {
      database.transactionWithResult {
        val metadata = database.biciradarQueries.getCacheMetadata().executeAsOneOrNull()
        if (metadata?.city_id == cityId) {
          database.stationEntities().executeAsList().takeIf { it.isNotEmpty() }
        } else {
          null
        }
      }
    } catch (_: Exception) {
      null
    }

  override fun isFresh(cityId: String): Boolean =
    try {
      database.transactionWithResult {
        val metadata = database.biciradarQueries.getCacheMetadata().executeAsOneOrNull()
        if (metadata?.city_id == cityId) {
          val elapsed = currentTimeMs() - metadata.last_updated
          elapsed in 0 until STATION_CACHE_REFRESH_INTERVAL_MS && hasStations()
        } else {
          false
        }
      }
    } catch (_: Exception) {
      false
    }

  private fun hasStations(): Boolean =
    try {
      database.biciradarQueries.countStations().executeAsOne() > 0
    } catch (_: Exception) {
      false
    }

  override fun lastUpdated(cityId: String): Long? =
    try {
      database.transactionWithResult {
        database.biciradarQueries
          .getCacheMetadata()
          .executeAsOneOrNull()
          ?.takeIf { it.city_id == cityId && hasStations() }
          ?.last_updated
      }
    } catch (_: Exception) {
      null
    }

  @OptIn(ExperimentalObjCRefinement::class)
  @HiddenFromObjC
  override suspend fun updateAvailability(
    availability: Map<String, Pair<Int, Int>>,
    refreshedAt: Long,
  ) {
    if (availability.isEmpty()) return
    withContext(Dispatchers.Default) {
      try {
        database.transaction {
          availability.forEach { (stationId, counts) ->
            database.biciradarQueries.updateStationBikeDockCounts(
              bikesAvailable = counts.first.toLong(),
              slotsFree = counts.second.toLong(),
              updatedAt = refreshedAt,
              id = stationId,
            )
          }
        }
      } catch (_: Exception) {
        // Silently fail - cache is optional
      }
    }
  }

  override suspend fun save(
    cityId: String,
    stations: List<Station>,
  ) {
    withContext(Dispatchers.Default) {
      try {
        val now = currentTimeMs()
        val uniqueStations = stations.distinctBy { station -> station.id }
        database.transaction {
          database.biciradarQueries.deleteAllStations()
          database.biciradarQueries.deleteAllCacheMetadata()
          if (uniqueStations.isNotEmpty()) {
            uniqueStations.forEach { station ->
              database.biciradarQueries.insertStation(
                id = station.id,
                name = station.name,
                address = station.address,
                latitude = station.location.latitude,
                longitude = station.location.longitude,
                bikesAvailable = station.bikesAvailable.toLong(),
                slotsFree = station.slotsFree.toLong(),
                ebikesAvailable = station.ebikesAvailable.toLong(),
                regularBikesAvailable = station.regularBikesAvailable.toLong(),
                updatedAt = station.updatedAtEpoch?.takeIf { it > 0L } ?: now,
              )
            }
            database.biciradarQueries.upsertCacheMetadata(
              cityId = cityId,
              lastUpdated = now,
            )
          }
        }
      } catch (_: Exception) {
        // Silently fail - cache is optional
      }
    }
  }

  override suspend fun clear() {
    withContext(Dispatchers.Default) {
      try {
        database.transaction {
          database.biciradarQueries.deleteAllStations()
          database.biciradarQueries.deleteAllCacheMetadata()
        }
      } catch (_: Exception) {
        // Silently fail
      }
    }
  }

  companion object {
    fun clearCacheForCityChange(
      database: BiciRadarDatabase,
      newCityId: String,
    ) {
      try {
        database.transaction {
          val metadata = database.biciradarQueries.getCacheMetadata().executeAsOneOrNull()
          if (metadata?.city_id != newCityId) {
            database.biciradarQueries.deleteAllStations()
            database.biciradarQueries.deleteAllCacheMetadata()
          }
        }
      } catch (_: Exception) {
        // Silently fail
      }
    }
  }
}
