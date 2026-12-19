package com.gcaguilar.biciradar.mobileui.initialization

import com.gcaguilar.biciradar.core.SessionBootstrap
import com.gcaguilar.biciradar.mobileui.usecases.StartupUseCase
import com.gcaguilar.biciradar.testutils.FakeFavoritesRepository
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import com.gcaguilar.biciradar.testutils.FakeSurfaceSnapshotRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class AppInitializerTest {
  @Test
  fun `bootstrap delegates local restores to session bootstrap once`() =
    runTest {
      val settingsRepository =
        object : FakeSettingsRepository() {
          var bootstrapCount = 0

          override suspend fun bootstrap() {
            bootstrapCount++
          }
        }
      val favoritesRepository =
        object : FakeFavoritesRepository() {
          var bootstrapCount = 0

          override suspend fun bootstrap() {
            bootstrapCount++
          }
        }
      val surfaceRepository = FakeSurfaceSnapshotRepository()
      val events = mutableListOf<String>()
      var sessionExecuteCount = 0
      val sessionBootstrap =
        object : SessionBootstrap {
          override suspend fun execute() {
            sessionExecuteCount++
            settingsRepository.bootstrap()
            favoritesRepository.bootstrap()
            surfaceRepository.bootstrap()
            events += "session"
          }
        }
      val initializer =
        AppInitializer(
          startupUseCase =
            StartupUseCase(
              settingsRepository = settingsRepository,
              favoritesRepository = favoritesRepository,
              favoritesPeerSync = favoritesRepository,
              stationsRepository = FakeStationsRepository(),
            ),
          surfaceSnapshotRepository = surfaceRepository,
          sessionBootstrap = sessionBootstrap,
        )

      initializer.bootstrap(
        onSettingsBootstrapped = { events += "settings" },
        onFavoritesBootstrapped = { events += "favorites" },
        updatePendingChangelog = { events += "changelog" },
      )

      assertEquals(1, sessionExecuteCount)
      assertEquals(1, settingsRepository.bootstrapCount)
      assertEquals(1, favoritesRepository.bootstrapCount)
      assertEquals(1, surfaceRepository.bootstrapCount)
      assertEquals(0, favoritesRepository.syncCount)
      assertEquals(listOf("session", "settings", "changelog", "favorites"), events)

      initializer.refreshSurfaceSnapshot()
      assertEquals(1, surfaceRepository.refreshCount)
    }
}
