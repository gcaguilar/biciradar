package com.gcaguilar.biciradar.core

import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.core.local.createJdbcDriver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StationCacheConsistencyJvmTest {
  private fun station(
    id: String,
    bikes: Int = 3,
    slots: Int = 5,
    updatedAtEpoch: Long? = null,
  ) = Station(
    id = id,
    name = "Station $id",
    address = "Street",
    location = GeoPoint(City.ZARAGOZA.defaultLatitude, City.ZARAGOZA.defaultLongitude),
    bikesAvailable = bikes,
    slotsFree = slots,
    distanceMeters = 0,
    updatedAtEpoch = updatedAtEpoch,
  )

  @Test
  fun `saving an empty station list clears stations and metadata completely`() =
    runTest {
      withTestDatabase("cache") { database ->
        val store = StationCacheStore(database)
        val manager = StationsCacheManagerImpl(database, store)
        store.save(City.ZARAGOZA.id, listOf(station("s1")))
        assertNotNull(store.loadStations(City.ZARAGOZA.id))

        store.save(City.ZARAGOZA.id, emptyList())

        assertNull(store.loadStations(City.ZARAGOZA.id))
        assertNull(store.lastUpdated(City.ZARAGOZA.id))
        assertFalse(store.isFresh(City.ZARAGOZA.id))
        assertNull(database.biciradarQueries.getCacheMetadata().executeAsOneOrNull())
        assertEquals(0L, database.biciradarQueries.countStations().executeAsOne())
        assertTrue(manager.stationsFlow!!.first().isEmpty())
        assertNull(manager.metadataFlow!!.first())
      }
    }

  @Test
  fun `partial availability update preserves global timestamp and updates one station`() =
    runTest {
      withTestDatabase("cache") { database ->
        val store = StationCacheStore(database)
        val manager = StationsCacheManagerImpl(database, store)
        store.save(
          City.ZARAGOZA.id,
          listOf(
            station("s1", bikes = 3, slots = 5, updatedAtEpoch = 100L),
            station("s2", bikes = 4, slots = 6, updatedAtEpoch = 100L),
          ),
        )
        val globalUpdatedAt = assertNotNull(store.lastUpdated(City.ZARAGOZA.id))
        val refreshedAt = globalUpdatedAt + 5_000L
        store.updateAvailability(
          availability = mapOf("s1" to (1 to 9), "missing" to (7 to 2)),
          refreshedAt = refreshedAt,
        )

        val loaded = assertNotNull(store.loadStations(City.ZARAGOZA.id))
        val byId = loaded.associateBy { it.id }
        assertEquals(1, byId.getValue("s1").bikesAvailable)
        assertEquals(9, byId.getValue("s1").slotsFree)
        assertEquals(refreshedAt, byId.getValue("s1").updatedAt)
        assertEquals(4, byId.getValue("s2").bikesAvailable)
        assertEquals(100L, byId.getValue("s2").updatedAt)
        assertEquals(2, loaded.size)
        assertEquals(globalUpdatedAt, store.lastUpdated(City.ZARAGOZA.id))
        assertEquals(
          CacheMetadata(City.ZARAGOZA.id, globalUpdatedAt),
          manager.metadataFlow!!.first(),
        )

        store.updateAvailability(
          availability = mapOf("missing" to (7 to 2)),
          refreshedAt = refreshedAt + STATION_CACHE_REFRESH_INTERVAL_MS,
        )
        assertEquals(globalUpdatedAt, store.lastUpdated(City.ZARAGOZA.id))
      }
    }

  @Test
  fun `cache snapshot flow reads rows and metadata atomically on both table invalidations`() =
    runTest {
      withTestDatabase("cache") { database ->
        val store = StationCacheStore(database)
        val manager = StationsCacheManagerImpl(database, store)
        manager.cacheSnapshotFlow.test {
          awaitMatch { it.stations.isEmpty() && it.metadata == null }

          store.save(City.ZARAGOZA.id, listOf(station("s1", bikes = 3, updatedAtEpoch = 100L)))
          val saved =
            awaitMatch { snapshot ->
              snapshot.metadata?.cityId == City.ZARAGOZA.id &&
                snapshot.stations.map { it.id } == listOf("s1")
            }
          val globalUpdatedAt = assertNotNull(saved.metadata).lastUpdated

          store.updateAvailability(
            availability = mapOf("s1" to (1 to 9)),
            refreshedAt = globalUpdatedAt + 5_000L,
          )
          val partiallyUpdated = awaitMatch { it.stations.singleOrNull()?.bikesAvailable == 1 }
          assertEquals(globalUpdatedAt, partiallyUpdated.metadata?.lastUpdated)

          store.save(City.MADRID.id, listOf(station("m1")))
          val switched = awaitMatch { it.metadata?.cityId == City.MADRID.id }
          assertEquals(listOf("m1"), switched.stations.map { it.id })

          store.clear()
          awaitMatch { it.stations.isEmpty() && it.metadata == null }
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `availability update does not create metadata for an empty cache`() =
    runTest {
      withTestDatabase("cache") { database ->
        val store = StationCacheStore(database)
        val refreshedAt = currentTimeMs()

        store.updateAvailability(
          availability = mapOf("s1" to (1 to 9)),
          refreshedAt = refreshedAt,
        )

        assertNull(store.loadStations(City.ZARAGOZA.id))
        assertNull(store.lastUpdated(City.ZARAGOZA.id))
        assertNull(database.biciradarQueries.getCacheMetadata().executeAsOneOrNull())
      }
    }

  @Test
  fun `save and city change reset keep the cache limited to one city`() =
    runTest {
      withTestDatabase("cache") { database ->
        val store = StationCacheStore(database)
        store.save(City.ZARAGOZA.id, listOf(station("zaragoza")))
        store.save(City.MADRID.id, listOf(station("madrid")))

        assertNull(store.loadStations(City.ZARAGOZA.id))
        assertNull(store.lastUpdated(City.ZARAGOZA.id))
        val madrid = assertNotNull(store.loadStations(City.MADRID.id))
        assertEquals(listOf("madrid"), madrid.map { it.id })
        assertNotNull(store.lastUpdated(City.MADRID.id))

        StationCacheStore.clearCacheForCityChange(database, City.MADRID.id)
        assertEquals(listOf("madrid"), store.loadStations(City.MADRID.id)?.map { it.id })

        StationCacheStore.clearCacheForCityChange(database, City.BARCELONA.id)
        assertNull(store.loadStations(City.MADRID.id))
        assertNull(store.lastUpdated(City.MADRID.id))
        assertNull(database.biciradarQueries.getCacheMetadata().executeAsOneOrNull())
        assertEquals(0L, database.biciradarQueries.countStations().executeAsOne())
      }
    }

  @Test
  fun `orphan metadata and future timestamps are not reported as fresh cache`() =
    runTest {
      withTestDatabase("cache") { database ->
        val store = StationCacheStore(database)
        store.save(City.ZARAGOZA.id, listOf(station("s1")))

        database.biciradarQueries.upsertCacheMetadata(
          cityId = City.ZARAGOZA.id,
          lastUpdated = currentTimeMs() + STATION_CACHE_REFRESH_INTERVAL_MS * 2,
        )
        assertFalse(store.isFresh(City.ZARAGOZA.id))

        database.biciradarQueries.deleteAllStations()
        assertNull(store.loadStations(City.ZARAGOZA.id))
        assertNull(store.lastUpdated(City.ZARAGOZA.id))
        assertFalse(store.isFresh(City.ZARAGOZA.id))
      }
    }
}

private suspend fun <T> ReceiveTurbine<T>.awaitMatch(predicate: (T) -> Boolean): T {
  repeat(30) {
    val item = awaitItem()
    if (predicate(item)) return item
  }
  val fallback = awaitItem()
  assertTrue(predicate(fallback))
  return fallback
}

internal suspend fun <T> withTestDatabase(
  prefix: String,
  block: suspend (BiciRadarDatabase) -> T,
): T {
  val dir = createTempDirectory("biciradar-$prefix-").toFile()
  return try {
    createJdbcDriver(dir.resolve("test.db").absolutePath).use { driver ->
      block(BiciRadarDatabase(driver))
    }
  } finally {
    dir.deleteRecursively()
  }
}
