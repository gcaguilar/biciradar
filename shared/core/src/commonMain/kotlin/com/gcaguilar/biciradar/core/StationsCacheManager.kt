package com.gcaguilar.biciradar.core

import app.cash.sqldelight.coroutines.asFlow
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.local.StationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.experimental.ExperimentalObjCRefinement
import kotlin.native.HiddenFromObjC

/**
 * Metadatos del caché de estaciones.
 */
data class CacheMetadata(
  val cityId: String,
  val lastUpdated: Long,
)

internal data class StationsCacheSnapshot(
  val stations: List<StationEntity>,
  val metadata: CacheMetadata?,
)

/**
 * Abstracción para la gestión de caché de estaciones.
 *
 * Sigue SRP: Solo se encarga de almacenar y recuperar estaciones del caché.
 */
interface StationsCacheManager {
  /**
   * Flow reactivo de estaciones desde la base de datos.
   * Null si no hay base de datos disponible.
   */
  val stationsFlow: Flow<List<StationEntity>>?

  /**
   * Flow reactivo de metadatos del caché.
   * Null si no hay base de datos disponible.
   */
  val metadataFlow: Flow<CacheMetadata?>?

  /**
   * Verifica si el caché es fresco para una ciudad.
   *
   * @param cityId ID de la ciudad
   * @return true si el caché es válido y fresco
   */
  fun isFresh(cityId: String): Boolean

  /**
   * Obtiene la última fecha de actualización del caché.
   *
   * @param cityId ID de la ciudad
   * @return Timestamp de la última actualización o null
   */
  fun lastUpdated(cityId: String): Long?

  /**
   * Guarda estaciones en el caché.
   *
   * @param cityId ID de la ciudad
   * @param stations Lista de estaciones a guardar
   */
  suspend fun save(
    cityId: String,
    stations: List<Station>,
  )

  /**
   * Actualiza la disponibilidad de estaciones en el caché.
   *
   * @param availability Mapa de ID de estación a par (bikesAvailable, slotsFree)
   * @param refreshedAt Timestamp de la actualización
   */
  @OptIn(ExperimentalObjCRefinement::class)
  @HiddenFromObjC
  suspend fun updateAvailability(
    availability: Map<String, Pair<Int, Int>>,
    refreshedAt: Long,
  )

  /**
   * Limpia el caché.
   */
  suspend fun clear()
}

/**
 * Implementación del gestor de caché usando SQLDelight.
 */
class StationsCacheManagerImpl(
  private val database: BiciRadarDatabase,
  private val cacheStore: StationCacheStore,
) : StationsCacheManager {
  private val cacheInvalidations: Flow<Unit> =
    combine(
      database.stationEntities().asFlow(),
      database.biciradarQueries.getCacheMetadata().asFlow(),
    ) { _, _ -> Unit }

  internal val cacheSnapshotFlow: Flow<StationsCacheSnapshot> =
    cacheInvalidations
      .conflate()
      .map { readSnapshotBlocking() }
      .flowOn(Dispatchers.Default)

  override val stationsFlow: Flow<List<StationEntity>>? =
    cacheSnapshotFlow.map { snapshot -> snapshot.stations }

  override val metadataFlow: Flow<CacheMetadata?>? =
    cacheSnapshotFlow.map { snapshot -> snapshot.metadata }

  internal suspend fun readSnapshot(): StationsCacheSnapshot =
    withContext(Dispatchers.Default) {
      readSnapshotBlocking()
    }

  private fun readSnapshotBlocking(): StationsCacheSnapshot =
    database.transactionWithResult {
      val metadata =
        database.biciradarQueries
          .getCacheMetadata()
          .executeAsOneOrNull()
          ?.let {
            CacheMetadata(
              cityId = it.city_id,
              lastUpdated = it.last_updated,
            )
          }
      val stations = database.stationEntities().executeAsList()
      StationsCacheSnapshot(stations = stations, metadata = metadata)
    }

  override fun isFresh(cityId: String): Boolean = cacheStore.isFresh(cityId)

  override fun lastUpdated(cityId: String): Long? = cacheStore.lastUpdated(cityId)

  override suspend fun save(
    cityId: String,
    stations: List<Station>,
  ) {
    cacheStore.save(cityId, stations)
  }

  @OptIn(ExperimentalObjCRefinement::class)
  @HiddenFromObjC
  override suspend fun updateAvailability(
    availability: Map<String, Pair<Int, Int>>,
    refreshedAt: Long,
  ) {
    cacheStore.updateAvailability(availability, refreshedAt)
  }

  override suspend fun clear() {
    cacheStore.clear()
  }
}

/**
 * Implementación no-op del gestor de caché para cuando no hay base de datos.
 */
class NoOpStationsCacheManager : StationsCacheManager {
  override val stationsFlow: Flow<List<StationEntity>>? = null
  override val metadataFlow: Flow<CacheMetadata?>? = null

  override fun isFresh(cityId: String): Boolean = false

  override fun lastUpdated(cityId: String): Long? = null

  override suspend fun save(
    cityId: String,
    stations: List<Station>,
  ) {}

  @OptIn(ExperimentalObjCRefinement::class)
  @HiddenFromObjC
  override suspend fun updateAvailability(
    availability: Map<String, Pair<Int, Int>>,
    refreshedAt: Long,
  ) {}

  override suspend fun clear() {}
}
