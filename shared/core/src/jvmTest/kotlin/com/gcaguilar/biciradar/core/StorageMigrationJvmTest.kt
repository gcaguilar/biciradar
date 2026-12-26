package com.gcaguilar.biciradar.core

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okio.FileSystem
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class StorageMigrationJvmTest {
  @Test
  fun `failed reads leave legacy files untouched and bootstrap can retry`() =
    withStorage {
      seedLegacyFiles()
      database.biciradarQueries.insertFavoriteId("newer")
      val favorites = favorites(database)
      val alerts = alerts(database)
      sql("ALTER TABLE favorite_ids RENAME TO unavailable_ids")
      sql("ALTER TABLE saved_place_alert_rules RENAME TO unavailable_rules")
      assertFailsWith<FavoritesPersistenceException> { favorites.bootstrap() }
      assertFailsWith<SavedPlaceAlertsPersistenceException> { alerts.bootstrap() }
      assertTrue(favoritesFile.exists())
      assertTrue(alertsFile.exists())
      sql("ALTER TABLE unavailable_ids RENAME TO favorite_ids")
      sql("ALTER TABLE unavailable_rules RENAME TO saved_place_alert_rules")
      favorites.bootstrap()
      alerts.bootstrap()
      assertEquals(setOf("newer"), favorites.favoriteIds.value)
      assertEquals(
        "legacy",
        alerts
          .currentRules()
          .single()
          .target.stationId,
      )
    }

  @Test
  fun `aborted SQL migrations retain legacy data until a successful retry`() =
    withStorage {
      seedLegacyFiles()
      rejectInserts("favorite_ids")
      rejectInserts("saved_place_alert_rules")
      val favorites = favorites(database)
      val alerts = alerts(database)
      favorites.bootstrap()
      alerts.bootstrap()
      assertEquals(setOf("legacy"), favorites.favoriteIds.value)
      assertEquals(
        "legacy",
        alerts
          .currentRules()
          .single()
          .target.stationId,
      )
      assertTrue(favoritesFile.exists())
      assertTrue(alertsFile.exists())
      assertTrue(
        database.biciradarQueries
          .getAllFavoriteCategories()
          .executeAsList()
          .isEmpty(),
      )
      assertTrue(
        database.biciradarQueries
          .getAllSavedPlaceAlertRules()
          .executeAsList()
          .isEmpty(),
      )
      sql("DROP TRIGGER reject_favorite_ids")
      sql("DROP TRIGGER reject_saved_place_alert_rules")
      favorites.toggle("second")
      alerts.createRule(target, SavedPlaceAlertCondition.DocksEqualsZero)
      assertFalse(favoritesFile.exists())
      assertFalse(alertsFile.exists())
      assertEquals(
        setOf("legacy", "second"),
        database.biciradarQueries
          .getAllFavoriteIds()
          .executeAsList()
          .toSet(),
      )
      assertEquals(
        2,
        database.biciradarQueries
          .getAllSavedPlaceAlertRules()
          .executeAsList()
          .size,
      )
    }

  @Test
  fun `snapshot SQL failure reaches caller without publishing`() =
    withStorage {
      val repo =
        SurfaceSnapshotRepositoryImpl(
          fileSystem = FileSystem.SYSTEM,
          json = Json,
          localNotifier =
            object : LocalNotifier {
              override suspend fun hasPermission(): Boolean = false

              override suspend fun requestPermission(): Boolean = false

              override suspend fun notify(
                title: String,
                body: String,
              ) = Unit
            },
          permissionPrompter =
            object : PermissionPrompter {
              override suspend fun hasLocationPermission(): Boolean = true

              override suspend fun requestLocationPermission(): Boolean = false
            },
          storageDirectoryProvider = this,
          settingsRepository = FakeSettingsRepository(),
          favoritesRepository = FakeFavoritesRepository().apply { homeStationId.value = "station-1" },
          stationsRepository = FakeStationsRepository(),
          scope = scope,
          database = database,
        )
      repo.refreshSnapshot()
      val previous = assertNotNull(repo.currentBundle())
      val queries = database.biciradarQueries
      val rows = queries.getAllSurfaceStationRows().executeAsList()
      assertTrue(rows.isNotEmpty())
      rejectInserts("surface_header")
      assertFailsWith<java.sql.SQLException> { repo.saveMonitoringSessions(emptyList()) }
      assertEquals(previous, repo.currentBundle())
      assertEquals(rows, queries.getAllSurfaceStationRows().executeAsList())
    }

  private fun withStorage(block: suspend Storage.() -> Unit) =
    runTest {
      val root = Files.createTempDirectory("storage-test").toFile()
      val driver = JdbcSqliteDriver("jdbc:sqlite:${File(root, "test.db").absolutePath}")
      try {
        BiciRadarDatabase.Schema.create(driver)
        Storage(root, driver).block()
      } finally {
        driver.close()
        root.deleteRecursively()
      }
    }

  private class Storage(
    root: File,
    private val driver: JdbcSqliteDriver,
  ) : StorageDirectoryProvider {
    override val rootPath = root.absolutePath
    val favoritesFile = File(root, "favorites.json")
    val alertsFile = File(root, "saved_place_alerts.json")
    val database = BiciRadarDatabase(driver)
    val target = SavedPlaceAlertTarget.Station("legacy", "zaragoza", "Uno")

    // Disable observers so only explicit bootstrap and mutation calls can retry migration.
    val scope = CoroutineScope(Job().apply { cancel() })

    fun sql(statement: String) {
      driver.execute(null, statement, 0)
    }

    fun rejectInserts(table: String) {
      sql("CREATE TRIGGER reject_$table BEFORE INSERT ON $table BEGIN SELECT RAISE(ABORT, 'blocked'); END")
    }

    suspend fun seedLegacyFiles() {
      favorites(null).toggle("legacy")
      alerts(null).createRule(target, SavedPlaceAlertCondition.BikesEqualsZero)
    }

    fun favorites(db: BiciRadarDatabase?) =
      FavoritesRepositoryImpl(
        FileSystem.SYSTEM,
        Json,
        this,
        object : WatchSyncBridge {
          override suspend fun pushFavorites(snapshot: FavoritesSyncSnapshot) = Unit

          override suspend fun latestFavorites(): FavoritesSyncSnapshot? = null
        },
        scope,
        db,
      )

    fun alerts(db: BiciRadarDatabase?) = SavedPlaceAlertsRepositoryImpl(FileSystem.SYSTEM, Json, this, scope, db)
  }
}
