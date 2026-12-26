package com.gcaguilar.biciradar.core.backend

import com.gcaguilar.biciradar.core.LocalRoutineRepository
import com.gcaguilar.biciradar.core.Logger
import com.gcaguilar.biciradar.core.Routine
import com.gcaguilar.biciradar.core.RoutineRepository
import com.gcaguilar.biciradar.core.SettingsRepository
import com.gcaguilar.biciradar.core.StationsRepository
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.runCatchingCancellable
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Local-first [RoutineRepository].
 *
 * Every mutation is persisted on device first (offline-first, as before) and
 * queued for the backend. On startup/login the queue is flushed and the user's
 * routines are reconciled with `GET /v1/routines`. Conflict resolution is by
 * the app-generated stable `id`: a local edit wins until it is pushed; after a
 * successful first reconcile the server is the source of truth.
 *
 * When the backend is not configured or the user is anonymous, this decorator
 * is a transparent pass-through to [LocalRoutineRepository].
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class SyncingRoutineRepository(
  private val local: LocalRoutineRepository,
  private val apiClient: RoutineBackendApi,
  private val authProvider: AuthProvider,
  private val syncStore: RoutineSyncStore,
  private val settingsRepository: SettingsRepository,
  private val stationsRepository: StationsRepository,
  private val logger: Logger,
  private val scope: CoroutineScope,
) : RoutineRepository {
  override val state: StateFlow<List<Routine>> = local.state

  private val syncMutex = Mutex()
  private val bootstrapMutex = Mutex()
  private val scheduleMutex = Mutex()
  private val localMutex = Mutex()
  private val syncRequests = Channel<Unit>(Channel.CONFLATED)
  private var syncWorkerStarted = false

  @kotlin.concurrent.Volatile private var bootstrapped = false

  override suspend fun bootstrap() {
    val shouldSync =
      bootstrapMutex.withLock {
        if (bootstrapped) return@withLock false
        local.bootstrap()
        bootstrapped = true
        logger.debug(TAG, "bootstrap: syncable=${isSyncable()} backend=${apiClient.isConfigured}")
        val initial = authProvider.credentialsState.value
        scope.launch {
          authProvider.credentialsState.dropWhile { it == initial }.collect { state ->
            logger.debug(TAG, "auth state=$state")
            if (state == AuthState.Authenticated) runCatchingCancellable { sync() }
          }
        }
        apiClient.isConfigured && initial == AuthState.Authenticated
      }
    if (shouldSync) runCatchingCancellable { sync() }
  }

  override fun routineById(id: String): Routine? = local.routineById(id)

  override suspend fun upsertRoutine(routine: Routine) {
    val normalized =
      localMutex.withLock {
        val normalized = routine.withCity(settingsRepository.currentSelectedCity().id)
        local.upsertAndQueue(normalized) { syncStore.markDirty(normalized.id) }
        normalized
      }
    logQueued(normalized)
    scheduleSync()
  }

  override suspend fun deleteRoutine(id: String) {
    localMutex.withLock {
      local.deleteAndQueue(id) { syncStore.markPendingDelete(id) }
    }
    logger.info(TAG, "routine $id deleted locally, queued for backend")
    scheduleSync()
  }

  override suspend fun setEnabled(
    id: String,
    enabled: Boolean,
  ) {
    val normalized =
      localMutex.withLock {
        val routine = local.routineById(id) ?: return@withLock null
        val updated =
          routine
            .copy(isEnabled = enabled)
            .withCity(settingsRepository.currentSelectedCity().id)
        local.upsertAndQueue(updated) { syncStore.markDirty(updated.id) }
        updated
      } ?: return
    logQueued(normalized)
    scheduleSync()
  }

  private fun logQueued(routine: Routine) {
    logger.info(
      TAG,
      "routine ${routine.id} saved locally, queued for backend (backend=${apiClient.isConfigured} auth=${authProvider.credentialsState.value})",
    )
  }

  private fun isSyncable(): Boolean =
    apiClient.isConfigured && authProvider.credentialsState.value == AuthState.Authenticated

  private suspend fun scheduleSync() {
    if (!apiClient.isConfigured) {
      logger.debug(TAG, "sync not scheduled: backend is not configured")
      return
    }
    withContext(NonCancellable) {
      scheduleMutex.withLock {
        if (!syncWorkerStarted) {
          syncWorkerStarted = true
          scope.launch { runSyncWorker() }
        }
      }
      syncRequests.trySend(Unit)
    }
  }

  private suspend fun runSyncWorker() {
    try {
      for (ignored in syncRequests) {
        try {
          sync()
        } catch (cancelled: CancellationException) {
          // Only a real cancellation of the worker should stop it. A cancelled
          // inner operation must not silently kill the sync loop.
          currentCoroutineContext().ensureActive()
          logger.debug(TAG, "sync pass cancelled by an inner operation; continuing")
        } catch (failure: Throwable) {
          logger.warn(TAG, "sync pass failed", failure)
        }
      }
    } finally {
      withContext(NonCancellable) {
        scheduleMutex.withLock { syncWorkerStarted = false }
      }
    }
  }

  /** Runs one synchronisation pass. Exposed for tests and explicit retries. */
  internal suspend fun syncNow() {
    sync()
  }

  private suspend fun sync() {
    if (!isSyncable()) {
      logger.debug(
        TAG,
        "sync skipped: backend=${apiClient.isConfigured} auth=${authProvider.credentialsState.value}",
      )
      return
    }
    syncMutex.withLock {
      if (!isSyncable()) {
        logger.debug(
          TAG,
          "sync skipped after waiting: backend=${apiClient.isConfigured} auth=${authProvider.credentialsState.value}",
        )
        return@withLock
      }
      val firstSync = !syncStore.hasSynced()
      logger.debug(TAG, "sync started (first=$firstSync)")
      if (firstSync) {
        localMutex.withLock {
          local.state.value.forEach { syncStore.markDirty(it.id) }
        }
      }
      pushPendingDeletes()
      pushDirtyRoutines()
      reconcile(firstSync)
      syncStore.markSynced()
      logger.debug(TAG, "sync finished")
    }
  }

  private suspend fun pushPendingDeletes() {
    syncStore.pendingDeletes().forEach { id ->
      val failure = runCatchingCancellable { apiClient.deleteRoutine(id) }.exceptionOrNull()
      // 404 means another device already deleted it: the intent is satisfied.
      val satisfied = failure == null || (failure as? BackendException)?.status == 404
      if (!satisfied) {
        logger.warn(TAG, "delete routine $id failed", failure)
      }
      if (satisfied) syncStore.clearPendingDelete(id)
    }
  }

  private suspend fun pushDirtyRoutines() {
    syncStore.dirtyIds().forEach { id ->
      val routine = localMutex.withLock { local.routineById(id) }
      if (routine == null) {
        localMutex.withLock {
          if (local.routineById(id) == null) syncStore.clearDirty(id)
        }
        return@forEach
      }
      val normalized = routine.withCity(settingsRepository.currentSelectedCity().id)
      val result = runCatchingCancellable { apiClient.upsertRoutine(normalized) }
      result.exceptionOrNull()?.let { logger.warn(TAG, "push routine $id failed", it) }
      if (result.isSuccess) {
        localMutex.withLock {
          // Only clear dirty if the local routine is still the version we pushed;
          // an edit made while the upsert was in flight must be pushed next.
          if (local.routineById(id) == routine) {
            syncStore.clearDirty(id)
          }
        }
      }
    }
  }

  private suspend fun reconcile(firstSync: Boolean) {
    val serverRoutines =
      runCatchingCancellable { apiClient.listRoutines() }.getOrElse { error ->
        logger.warn(TAG, "reconcile failed: could not list routines", error)
        return
      }
    val serverIds = serverRoutines.mapTo(mutableSetOf()) { it.id }
    localMutex.withLock {
      val protectedIds = syncStore.dirtyIds() + syncStore.pendingDeletes()
      if (!firstSync) {
        local.state.value
          .filter { it.id !in serverIds && it.id !in protectedIds }
          .forEach { local.deleteRoutine(it.id) }
      }

      val stationNames = stationNameIndex()
      serverRoutines
        .filter { it.id !in protectedIds }
        .forEach { dto -> local.upsertRoutine(dto.toRoutine(stationNames)) }
    }
  }

  private fun stationNameIndex(): Map<String, String> =
    buildMap {
      stationsRepository.state.value.stations
        .forEach { put(it.id, it.name) }
      local.state.value.forEach { routine ->
        routine.steps.forEach { step ->
          if (step.stationName.isNotBlank()) put(step.stationId, step.stationName)
        }
      }
    }

  private fun Routine.withCity(cityId: String): Routine {
    if (cityId.isBlank() || steps.none { it.cityId.isBlank() }) return this
    return copy(steps = steps.map { step -> if (step.cityId.isBlank()) step.copy(cityId = cityId) else step })
  }
}

/** Log tag for routine local-first sync decisions and failures. */
private const val TAG = "RoutineSync"
