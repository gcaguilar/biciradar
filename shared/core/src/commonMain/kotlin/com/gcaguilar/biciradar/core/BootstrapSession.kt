package com.gcaguilar.biciradar.core

import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.backend.SubscriptionSyncService
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException

/**
 * Contrato del bootstrap que hay que ejecutar al arrancar la aplicación.
 *
 * Restaura las credenciales persistidas (Auth0) y arranca los servicios que
 * dependen de la sesión. Existe como interfaz para que el arranque de UI pueda
 * depender de él sin acoplarse a [BootstrapSession] y sustituirlo en tests.
 */
interface SessionBootstrap {
  /** Idempotente: seguro llamarlo en cada arranque. */
  suspend fun execute()
}

/**
 * Bootstraps all persistent repositories that require an explicit init step.
 *
 * Call once at app startup before any data access. Idempotent — safe to call
 * multiple times (each repository guards against double-bootstrap internally).
 *
 * Only local restores run here; peer/watch synchronization is started separately
 * so a slow wearable bridge cannot hold the splash or local data.
 *
 * iOS-only repositories (surface snapshot / monitoring) are bootstrapped here
 * too; on watchOS they are no-ops since the underlying data sources are empty.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class BootstrapSession(
  private val settingsRepository: SettingsRepository,
  private val favoritesRepository: FavoritesRepository,
  private val savedPlaceAlertsRepository: SavedPlaceAlertsRepository,
  private val surfaceSnapshotRepository: SurfaceSnapshotRepository,
  private val surfaceMonitoringRepository: SurfaceMonitoringRepository,
  private val routineRepository: RoutineRepository,
  private val subscriptionSyncService: SubscriptionSyncService,
  private val authProvider: AuthProvider,
) : SessionBootstrap {
  private val localBootstrapMutex = Mutex()
  private val executeMutex = Mutex()

  @kotlin.concurrent.Volatile private var localBootstrapped = false

  @kotlin.concurrent.Volatile private var authBootstrapped = false

  @kotlin.concurrent.Volatile private var subscriptionSyncStarted = false

  override suspend fun execute() {
    executeMutex.withLock {
      if (localBootstrapped && authBootstrapped && subscriptionSyncStarted) return@withLock
      coroutineScope {
        val authBootstrap =
          if (authBootstrapped) {
            null
          } else {
            async(Dispatchers.Default) {
              try {
                authProvider.bootstrap()
                authBootstrapped = true
                true
              } catch (cancellation: CancellationException) {
                throw cancellation
              } catch (_: Throwable) {
                // Auth restore is best effort; local data and anonymous mode still work.
                false
              }
            }
          }
        var localFailure: Throwable? = null
        try {
          bootstrapLocalData()
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (failure: Throwable) {
          localFailure = failure
        }
        // Wait for auth restore before propagating a local failure so a
        // successful auth bootstrap stays marked done for the next execute.
        authBootstrap?.await()
        localFailure?.let { throw it }
        if (!subscriptionSyncStarted) {
          val started = runCatchingCancellable { subscriptionSyncService.start() }
          if (started.isSuccess) {
            subscriptionSyncStarted = true
          }
        }
      }
    }
  }

  /**
   * Opens/migrates the local database and bootstraps persisted repositories without
   * touching the network or requiring an authenticated session.
   *
   * Shells can run this off the UI thread while showing the startup splash. The work
   * is idempotent: the later [execute] call only skips already-bootstrapped repositories.
   */
  suspend fun bootstrapLocalData() {
    localBootstrapMutex.withLock {
      if (localBootstrapped) return@withLock
      val allSucceeded =
        coroutineScope {
          // Settings is the critical local bootstrap: favorites and the optional
          // repositories must not prevent recovering from a settings failure.
          val settingsBootstrap = async(Dispatchers.Default) { settingsRepository.bootstrap() }
          val favoritesBootstrap =
            async(Dispatchers.Default) { ignoreFailures { favoritesRepository.bootstrap() } }
          val alertsBootstrap =
            async(Dispatchers.Default) { ignoreFailures { savedPlaceAlertsRepository.bootstrap() } }
          val surfaceSnapshotBootstrap =
            async(Dispatchers.Default) {
              ignoreFailures { surfaceSnapshotRepository.bootstrap() }
            }
          val routinesBootstrap =
            async(Dispatchers.Default) { ignoreFailures { routineRepository.bootstrap() } }

          // Surface monitoring restores sessions from the snapshot restored above.
          val snapshotSucceeded = surfaceSnapshotBootstrap.await()
          val monitoringBootstrap =
            async(Dispatchers.Default) {
              ignoreFailures { surfaceMonitoringRepository.bootstrap() }
            }

          settingsBootstrap.await()
          val favoritesSucceeded = favoritesBootstrap.await()
          val alertsSucceeded = alertsBootstrap.await()
          val routinesSucceeded = routinesBootstrap.await()
          val monitoringSucceeded = monitoringBootstrap.await()
          favoritesSucceeded && alertsSucceeded && snapshotSucceeded && routinesSucceeded && monitoringSucceeded
        }
      if (allSucceeded) {
        localBootstrapped = true
      }
    }
  }
}

private suspend fun ignoreFailures(block: suspend () -> Unit): Boolean =
  try {
    block()
    true
  } catch (cancellation: CancellationException) {
    throw cancellation
  } catch (_: Throwable) {
    // Non-critical local restore; the app can keep working with the defaults.
    false
  }
