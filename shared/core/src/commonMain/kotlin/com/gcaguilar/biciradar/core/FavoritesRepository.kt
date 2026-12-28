package com.gcaguilar.biciradar.core

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import dev.zacsweers.metro.binding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath

private const val WATCH_SYNC_TIMEOUT_MILLIS = 2_000L
private const val FAVORITES_SYNC_META_FILE_NAME = "favorites-sync-meta.json"

/**
 * Estado de sincronización LWW persistido junto a `favorites.json`.
 *
 * No se guarda en SQLDelight para no requerir una migración de esquema.
 */
@Serializable
private data class FavoritesSyncMeta(
  val localUpdatedAt: Long = 0,
  val lastPushedUpdatedAt: Long = 0,
)

private data class LoadedFavorites(
  val snapshot: FavoritesSyncSnapshot,
  val pendingLegacy: FavoritesSyncSnapshot?,
)

private data class FavoritesPushRequest(
  val snapshot: FavoritesSyncSnapshot,
  val revision: Long,
)

class FavoritesPersistenceException(
  message: String,
  cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Contrato base de favoritos.
 *
 * Cubre las operaciones de lectura y mutación fundamentales que todas las
 * implementaciones deben proveer: estado reactivo de favoritos, home/work,
 * toggle y limpieza.
 *
 * Las capacidades opcionales se declaran en interfaces hermanas:
 * - [FavoritesCategorizationCapability] — gestión de categorías personalizadas
 * - [FavoritesPeerSyncCapability]       — sincronización con el reloj (WatchConnectivity)
 *
 * **Identidad de flows**: todas las propiedades `StateFlow` deben ser referencias
 * estables (el mismo objeto en cada acceso). Los getters que creaban un nuevo
 * `MutableStateFlow` por acceso han sido eliminados del interfaz base.
 */
interface FavoritesRepository {
  val favoriteIds: StateFlow<Set<String>>
  val homeStationId: StateFlow<String?>
  val workStationId: StateFlow<String?>

  suspend fun bootstrap()

  suspend fun toggle(stationId: String)

  suspend fun setHomeStationId(stationId: String?)

  suspend fun setWorkStationId(stationId: String?)

  suspend fun clearAll()

  suspend fun clearForPeerCity() = clearAll()

  suspend fun publishCityReset() = Unit

  fun isFavorite(stationId: String): Boolean

  fun currentHomeStationId(): String?

  fun currentWorkStationId(): String?
}

/**
 * Capacidad opcional de sincronización con el reloj.
 *
 * Implementada por plataformas con WatchConnectivity (iOS, Android).
 * En watchOS y desktop se usa una implementación no-op explícita.
 */
interface FavoritesPeerSyncCapability {
  /** Sincroniza el estado de favoritos con el dispositivo emparejado. */
  suspend fun syncFromPeer()
}

/**
 * Capacidad opcional de categorización de estaciones favoritas.
 *
 * Las implementaciones que no soporten categorías no deben extender este
 * interface; los consumidores deben hacer cast explícito o usar inyección
 * tipada para acceder a esta funcionalidad.
 *
 * **Identidad de flows**: [categories] y [stationCategory] deben ser
 * referencias estables entre accesos.
 */
interface FavoritesCategorizationCapability {
  val categories: StateFlow<List<FavoriteCategory>>
  val stationCategory: StateFlow<Map<String, String>>

  fun currentCategories(): List<FavoriteCategory> = categories.value

  fun currentStationCategory(stationId: String): String? = stationCategory.value[stationId]

  suspend fun upsertCategory(
    id: String,
    label: String,
    isSystem: Boolean = false,
  )

  suspend fun removeCategory(categoryId: String)

  suspend fun assignStationToCategory(
    stationId: String,
    categoryId: String?,
  )
}

/**
 * Implementación de FavoritesRepository.
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 *
 * Implementa las tres interfaces de favoritos:
 * - [FavoritesRepository]               — contrato base
 * - [FavoritesPeerSyncCapability]        — sincronización con reloj
 * - [FavoritesCategorizationCapability] — categorías personalizadas
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class, binding = binding<FavoritesRepository>())
@ContributesBinding(AppScope::class, binding = binding<FavoritesPeerSyncCapability>())
@ContributesBinding(AppScope::class, binding = binding<FavoritesCategorizationCapability>())
@Inject
class FavoritesRepositoryImpl(
  private val fileSystem: FileSystem,
  private val json: Json,
  private val storageDirectoryProvider: StorageDirectoryProvider,
  private val watchSyncBridge: WatchSyncBridge,
  private val scope: CoroutineScope,
  private val database: BiciRadarDatabase? = null,
  private val settingsRepository: SettingsRepository? = null,
) : FavoritesRepository,
  FavoritesPeerSyncCapability,
  FavoritesCategorizationCapability {
  private val mutableFavoriteIds = MutableStateFlow(emptySet<String>())
  private val mutableHomeStationId = MutableStateFlow<String?>(null)
  private val mutableWorkStationId = MutableStateFlow<String?>(null)
  private val mutableCategories = MutableStateFlow(systemCategories())
  private val mutableStationCategory = MutableStateFlow<Map<String, String>>(emptyMap())

  @kotlin.concurrent.Volatile private var bootstrapped = false

  /** Serializes the one-time local restore. */
  private val bootstrapMutex = Mutex()

  /** Serializes all local state mutations, persistence, and peer merges. */
  private val stateMutex = Mutex()

  /** Serializes watch pushes outside [stateMutex] so bridge I/O never blocks local edits. */
  private val pushMutex = Mutex()

  /** Serializes peer syncs so startup and remote-change listeners cannot overlap. */
  private val peerSyncMutex = Mutex()
  private var clearedCityId: String? = null

  /** Makes the first peer sync after start behave like the old bootstrap push. */
  private var peerSyncCompleted = false

  /**
   * Timestamp (millis) of the last local mutation whose snapshot was persisted.
   * Drives last-writer-wins merges with the paired device.
   */
  @kotlin.concurrent.Volatile private var localUpdatedAt: Long = 0

  /** Timestamp of the last snapshot already sent to the peer (anti ping-pong). */
  @kotlin.concurrent.Volatile private var lastPushedUpdatedAt: Long = 0

  /** Monotonic local commit revision used to order pushes even within one millisecond. */
  private var localRevision: Long = 0

  /** Highest local revision successfully pushed to the peer. */
  private var lastPushedRevision: Long = 0

  /** Legacy snapshot loaded in memory whose DB migration failed and must be retried. */
  private var pendingLegacySnapshot: FavoritesSyncSnapshot? = null

  private val legacyMigrator =
    FavoritesLegacyMigrator(
      fileSystem = fileSystem,
      json = json,
      storageDirectoryProvider = storageDirectoryProvider,
      persistToDatabase = { snapshot -> writeSnapshotToDatabase(snapshot).isSuccess },
    )

  init {
    database?.let { db ->
      scope.launch {
        combine(
          db.biciradarQueries
            .getAllFavoriteCategories()
            .asFlow()
            .mapToList(Dispatchers.Default),
          db.biciradarQueries
            .getAllFavoriteStationCategories()
            .asFlow()
            .mapToList(Dispatchers.Default),
          db.biciradarQueries
            .getAllFavoriteIds()
            .asFlow()
            .mapToList(Dispatchers.Default),
          db.biciradarQueries
            .getFavoriteRoles()
            .asFlow()
            .mapToOneOrNull(Dispatchers.Default),
        ) { categoryRows, stationRows, favoriteIdStrings, roles ->
          val categories =
            categoryRows.map {
              FavoriteCategory(
                id = it.id,
                label = it.label,
                isSystem = it.is_system != 0L,
              )
            }
          val stationCategory = stationRows.associate { row -> row.station_id to row.category_id }
          val ids = favoriteIdStrings.toSet()
          FavoritesSyncSnapshot(
            categories = categories,
            stationCategory = stationCategory,
            favoriteIds = ids,
            homeStationId = roles?.home_station_id,
            workStationId = roles?.work_station_id,
          ).normalized()
        }.collect {
          stateMutex.withLock {
            // Re-read the latest DB snapshot under the lock so a stale emission
            // cannot overwrite a newer local mutation.
            val latest = withContext(Dispatchers.Default) { readDatabaseSnapshot().getOrNull() } ?: return@withLock
            val pendingLegacy = pendingLegacySnapshot
            if (pendingLegacy != null) {
              // Legacy data is live in memory but DB migration failed. Retry it
              // instead of applying an empty DB emission and wiping legacy state.
              val target =
                if (latest.hasLegacyData()) {
                  mergeLegacyPendingWithDatabase(pendingLegacy, latest)
                } else {
                  pendingLegacy
                }
              val migrated =
                withContext(Dispatchers.Default + NonCancellable) {
                  writeSnapshotToDatabase(target).isSuccess
                }
              if (!migrated) {
                pendingLegacySnapshot = target
                return@withLock
              }
              withContext(Dispatchers.Default + NonCancellable) {
                legacyMigrator.deleteLegacyFile()
              }
              pendingLegacySnapshot = null
              applySnapshot(target)
            } else {
              applySnapshot(latest)
            }
          }
        }
      }
    }
  }

  override val favoriteIds: StateFlow<Set<String>> = mutableFavoriteIds.asStateFlow()
  override val homeStationId: StateFlow<String?> = mutableHomeStationId.asStateFlow()
  override val workStationId: StateFlow<String?> = mutableWorkStationId.asStateFlow()
  override val categories: StateFlow<List<FavoriteCategory>> = mutableCategories.asStateFlow()
  override val stationCategory: StateFlow<Map<String, String>> = mutableStationCategory.asStateFlow()

  /**
   * Restores the persisted favorites locally without touching the watch bridge.
   * Peer synchronization is a separate, background step ([syncFromPeer]) so local
   * data is available immediately even when the wearable bridge is slow.
   */
  override suspend fun bootstrap() {
    if (bootstrapped) return
    bootstrapMutex.withLock {
      if (bootstrapped) return
      stateMutex.withLock {
        if (bootstrapped) return@withLock
        val meta = withContext(Dispatchers.Default) { readSyncMeta() }
        localUpdatedAt = meta.localUpdatedAt
        lastPushedUpdatedAt = meta.lastPushedUpdatedAt
        val loaded = withContext(Dispatchers.Default) { loadPersistedSnapshot() }
        // Tolerate a missing/corrupt meta file: recover the timestamp stored in the
        // snapshot file itself so LWW does not silently degrade to legacy merging.
        if (loaded.snapshot.updatedAt > localUpdatedAt) {
          localUpdatedAt = loaded.snapshot.updatedAt
          persistSyncMeta()
        }
        val localSnapshot = loaded.snapshot.normalized().copy(updatedAt = localUpdatedAt)
        if (loaded.pendingLegacy != null) {
          pendingLegacySnapshot = localSnapshot
          localRevision += 1
          applySnapshot(localSnapshot)
        } else {
          pendingLegacySnapshot = null
          persistIfNeededLocked(localSnapshot)
        }
        bootstrapped = true
      }
    }
  }

  private suspend fun ensureBootstrapped() {
    if (!bootstrapped) bootstrap()
  }

  override suspend fun syncFromPeer() {
    if (!bootstrapped) bootstrap()
    peerSyncMutex.withLock {
      settingsRepository?.bootstrap()
      val baseline =
        stateMutex.withLock {
          currentSnapshot().normalized().copy(updatedAt = localUpdatedAt)
        }
      val remoteSnapshot =
        withTimeoutOrNull(WATCH_SYNC_TIMEOUT_MILLIS) {
          watchSyncBridge.latestFavorites()
        }
      val isFirstSync = !peerSyncCompleted
      val pushRequest =
        stateMutex.withLock {
          val cityId = settingsRepository?.currentSelectedCity()?.id
          // A listener can run between the local clear and the settings commit.
          if (cityId != null && cityId == clearedCityId) return
          if (remoteSnapshot != null && remoteSnapshot.cityId != cityId) return
          clearedCityId = null
          val local = currentSnapshot().normalized().copy(updatedAt = localUpdatedAt)
          val localChangedDuringFetch = !local.sameContentAs(baseline)
          val request =
            mergeFetchedRemoteLocked(
              baseline = baseline,
              local = local,
              remoteSnapshot = remoteSnapshot,
              localChangedDuringFetch = localChangedDuringFetch,
              pushIfChanged = isFirstSync,
            )
          peerSyncCompleted = true
          request
        }
      pushRequest?.let { request -> pushSnapshot(request.snapshot, request.revision) }
    }
  }

  override suspend fun toggle(stationId: String) {
    ensureBootstrapped()
    commitAndPush {
      val updatedAssignments = mutableStationCategory.value.toMutableMap()
      if (updatedAssignments[stationId] == FavoriteCategoryIds.FAVORITE) {
        updatedAssignments.remove(stationId)
      } else {
        updatedAssignments[stationId] = FavoriteCategoryIds.FAVORITE
      }
      snapshotFromStationCategory(updatedAssignments)
        .normalized()
        .copy(updatedAt = epochMillisForUi())
    }
  }

  override suspend fun setHomeStationId(stationId: String?) {
    ensureBootstrapped()
    commitAndPush {
      val updatedAssignments = mutableStationCategory.value.toMutableMap()
      updatedAssignments.entries.removeAll { it.value == FavoriteCategoryIds.HOME }
      stationId?.takeIf(String::isNotBlank)?.let { updatedAssignments[it] = FavoriteCategoryIds.HOME }
      snapshotFromStationCategory(updatedAssignments)
        .normalized()
        .copy(updatedAt = epochMillisForUi())
    }
  }

  override suspend fun setWorkStationId(stationId: String?) {
    ensureBootstrapped()
    commitAndPush {
      val updatedAssignments = mutableStationCategory.value.toMutableMap()
      updatedAssignments.entries.removeAll { it.value == FavoriteCategoryIds.WORK }
      stationId?.takeIf(String::isNotBlank)?.let { candidateWorkId ->
        val currentHomeId = mutableHomeStationId.value
        if (candidateWorkId != currentHomeId) {
          updatedAssignments[candidateWorkId] = FavoriteCategoryIds.WORK
        }
      }
      snapshotFromStationCategory(updatedAssignments)
        .normalized()
        .copy(updatedAt = epochMillisForUi())
    }
  }

  override suspend fun clearForPeerCity() {
    ensureBootstrapped()
    // Publish only after the phone has committed the new city.
    peerSyncMutex.withLock {
      stateMutex.withLock {
        persistLocked(FavoritesSyncSnapshot(), resetClock = true)
        clearedCityId = settingsRepository?.currentSelectedCity()?.id
        peerSyncCompleted = false
      }
    }
  }

  override suspend fun publishCityReset() {
    ensureBootstrapped()
    commitAndPush { currentSnapshot().copy(updatedAt = epochMillisForUi()) }
  }

  override suspend fun clearAll() {
    ensureBootstrapped()
    commitAndPush {
      FavoritesSyncSnapshot(updatedAt = epochMillisForUi())
    }
  }

  override suspend fun upsertCategory(
    id: String,
    label: String,
    isSystem: Boolean,
  ) {
    ensureBootstrapped()
    commitAndPush {
      val normalizedId = id.trim()
      val normalizedLabel = label.trim()
      if (normalizedId.isBlank() || normalizedLabel.isBlank()) return@commitAndPush null
      val existing = mutableCategories.value.associateBy { it.id }.toMutableMap()
      val previous = existing[normalizedId]
      existing[normalizedId] =
        FavoriteCategory(
          id = normalizedId,
          label = normalizedLabel,
          isSystem = previous?.isSystem ?: isSystem,
        )
      currentSnapshot()
        .copy(categories = existing.values.sortedBy { it.label.lowercase() })
        .normalized()
        .copy(updatedAt = epochMillisForUi())
    }
  }

  override suspend fun removeCategory(categoryId: String) {
    ensureBootstrapped()
    commitAndPush {
      val target = mutableCategories.value.firstOrNull { it.id == categoryId } ?: return@commitAndPush null
      if (target.isSystem) return@commitAndPush null
      val updatedCategories = mutableCategories.value.filterNot { it.id == categoryId }
      val updatedAssignments = mutableStationCategory.value.filterValues { it != categoryId }
      snapshotFromStationCategory(updatedAssignments)
        .copy(categories = updatedCategories)
        .normalized()
        .copy(updatedAt = epochMillisForUi())
    }
  }

  override suspend fun assignStationToCategory(
    stationId: String,
    categoryId: String?,
  ) {
    ensureBootstrapped()
    commitAndPush {
      val normalizedStationId = stationId.trim()
      if (normalizedStationId.isBlank()) return@commitAndPush null
      val updatedAssignments = mutableStationCategory.value.toMutableMap()
      if (categoryId.isNullOrBlank()) {
        updatedAssignments.remove(normalizedStationId)
      } else {
        val exists = mutableCategories.value.any { it.id == categoryId }
        if (!exists) return@commitAndPush null
        if (categoryId == FavoriteCategoryIds.HOME || categoryId == FavoriteCategoryIds.WORK) {
          // Replacing a pinned place should not delete the previous station.
          updatedAssignments.entries.firstOrNull { it.value == categoryId }?.setValue(FavoriteCategoryIds.FAVORITE)
        } else if (categoryId != FavoriteCategoryIds.FAVORITE) {
          updatedAssignments.entries.removeAll { it.value == categoryId }
        }
        updatedAssignments[normalizedStationId] = categoryId
      }
      snapshotFromStationCategory(updatedAssignments)
        .normalized()
        .copy(updatedAt = epochMillisForUi())
    }
  }

  override fun isFavorite(stationId: String): Boolean = mutableFavoriteIds.value.contains(stationId)

  override fun currentHomeStationId(): String? = mutableHomeStationId.value

  override fun currentWorkStationId(): String? = mutableWorkStationId.value

  private suspend fun commitAndPush(compute: () -> FavoritesSyncSnapshot?) {
    val request =
      stateMutex.withLock {
        val snapshot = compute() ?: return@withLock null
        val normalized = snapshot.normalized()
        val revision = persistLocked(normalized)
        FavoritesPushRequest(normalized, revision)
      } ?: return
    pushSnapshot(request.snapshot, request.revision)
  }

  private fun loadPersistedSnapshot(): LoadedFavorites {
    if (database == null) {
      return LoadedFavorites(snapshot = legacyMigrator.readLegacySnapshot(), pendingLegacy = null)
    }
    val normalizedDb =
      readDatabaseSnapshot().getOrElse {
        throw FavoritesPersistenceException("Failed to read favorites", it)
      }
    val legacySnapshot = legacyMigrator.readLegacySnapshot()
    val dbHasData = normalizedDb.hasLegacyData()
    val legacyHasData = legacySnapshot.hasLegacyData()
    if (!legacyHasData) return LoadedFavorites(normalizedDb, pendingLegacy = null)
    if (dbHasData) {
      if (normalizedDb == legacySnapshot) {
        legacyMigrator.deleteLegacyFile()
      }
      return LoadedFavorites(normalizedDb, pendingLegacy = null)
    }
    val migrated = writeSnapshotToDatabase(legacySnapshot).isSuccess
    return if (migrated) {
      legacyMigrator.deleteLegacyFile()
      LoadedFavorites(legacySnapshot, pendingLegacy = null)
    } else {
      LoadedFavorites(legacySnapshot, pendingLegacy = legacySnapshot)
    }
  }

  private fun currentSnapshot(): FavoritesSyncSnapshot =
    FavoritesSyncSnapshot(
      categories = mutableCategories.value,
      stationCategory = mutableStationCategory.value,
      favoriteIds = mutableFavoriteIds.value,
      homeStationId = mutableHomeStationId.value,
      workStationId = mutableWorkStationId.value,
      updatedAt = localUpdatedAt,
    )

  /**
   * Construye un snapshot cuyos campos legacy (favoriteIds/home/work) se derivan
   * SIEMPRE del propio [stationCategory] recién calculado, nunca del estado en
   * memoria previo. Esto evita que `normalized()` "resucite" una asignación que
   * acabamos de borrar: si se usara `currentSnapshot().copy(stationCategory = ...)`,
   * los campos legacy quedarían con los valores ANTIGUOS y, en el caso en que el
   * mapa resultante quede vacío, la rama de migración de `normalized()` los
   * reinsertaría como si fueran datos legacy sin migrar.
   */
  private fun snapshotFromStationCategory(stationCategory: Map<String, String>): FavoritesSyncSnapshot =
    FavoritesSyncSnapshot(
      categories = mutableCategories.value,
      stationCategory = stationCategory,
      favoriteIds = stationCategory.filterValues { it == FavoriteCategoryIds.FAVORITE }.keys,
      homeStationId = stationCategory.entries.firstOrNull { it.value == FavoriteCategoryIds.HOME }?.key,
      workStationId = stationCategory.entries.firstOrNull { it.value == FavoriteCategoryIds.WORK }?.key,
    )

  /**
   * Merge the remote snapshot fetched without holding [stateMutex] against the
   * fresh local state captured under the lock.
   *
   * When both sides carry a timestamp the most recent writer wins as a whole
   * snapshot, so removals (and home/work changes) propagate instead of being
   * resurrected by a union. If a local edit happened while the peer fetch was
   * in flight, that edit is replayed on top of the winning snapshot so it is
   * never overwritten. Legacy peers (timestamp `0`) keep the historical union
   * merge so iOS/watchOS, which do not seal timestamps, keep working.
   */
  private suspend fun mergeFetchedRemoteLocked(
    baseline: FavoritesSyncSnapshot,
    local: FavoritesSyncSnapshot,
    remoteSnapshot: FavoritesSyncSnapshot?,
    localChangedDuringFetch: Boolean,
    pushIfChanged: Boolean,
  ): FavoritesPushRequest? {
    if (remoteSnapshot == null) {
      // No peer data: only bootstrap pushes, and only when there is something
      // to share (same as the historical behaviour).
      val revision = persistIfNeededLocked(local)
      return if (local.hasLegacyData() && pushIfChanged) {
        FavoritesPushRequest(local, revision)
      } else {
        null
      }
    }

    val remote = remoteSnapshot.normalized()
    // After a city reset the first stamped snapshot establishes the LWW clock,
    // including an empty snapshot. A legacy union would lose that timestamp.
    if (remote.updatedAt > 0 && (local.updatedAt > 0 || !baseline.hasLegacyData())) {
      if (localChangedDuringFetch) {
        if (remote.updatedAt > baseline.updatedAt) {
          val merged = mergeLocalEditsOntoRemote(baseline, local, remote)
          val revision = persistLocked(merged)
          return if (merged.updatedAt > lastPushedUpdatedAt || revision > lastPushedRevision) {
            FavoritesPushRequest(merged, revision)
          } else {
            null
          }
        }
        val revision = persistIfNeededLocked(local)
        return if (local.updatedAt > lastPushedUpdatedAt || revision > lastPushedRevision) {
          FavoritesPushRequest(local, revision)
        } else {
          null
        }
      }
      return when {
        remote.updatedAt > local.updatedAt -> {
          // The peer is newer: apply it verbatim (removals and home/work too).
          persistLocked(remote)
          lastPushedUpdatedAt = maxOf(lastPushedUpdatedAt, remote.updatedAt)
          persistSyncMeta()
          null
        }

        local.updatedAt > remote.updatedAt -> {
          // Local is newer: ignore the obsolete remote, and only push when the
          // peer has not already received this revision.
          val revision = persistIfNeededLocked(local)
          if (local.updatedAt > lastPushedUpdatedAt) {
            FavoritesPushRequest(local, revision)
          } else {
            null
          }
        }

        else -> {
          // Same revision on both sides: nothing to merge or push.
          persistIfNeededLocked(local)
          null
        }
      }
    }

    // Legacy merge (either side without timestamp): keep the historical union
    // so no data is lost when talking to old builds or Apple bridges.
    val mergedSnapshot =
      FavoritesSyncSnapshot(
        categories = mergeCategories(local.categories, remote.categories),
        stationCategory = local.stationCategory + remote.stationCategory,
        favoriteIds = local.favoriteIds + remote.favoriteIds,
        homeStationId = local.homeStationId ?: remote.homeStationId,
        workStationId = local.workStationId ?: remote.workStationId,
        updatedAt = localUpdatedAt,
      ).normalized()
    val hasChanged = !mergedSnapshot.sameContentAs(currentSnapshot())
    val revision =
      if (hasChanged || (!bootstrapped && mergedSnapshot.hasLegacyData())) {
        persistLocked(mergedSnapshot)
      } else {
        localRevision
      }
    return if (mergedSnapshot.hasLegacyData() && (hasChanged || !bootstrapped || pushIfChanged)) {
      FavoritesPushRequest(mergedSnapshot, revision)
    } else {
      null
    }
  }

  private fun mergeLocalEditsOntoRemote(
    baseline: FavoritesSyncSnapshot,
    local: FavoritesSyncSnapshot,
    remote: FavoritesSyncSnapshot,
  ): FavoritesSyncSnapshot {
    val baselineCategories = baseline.categories.associateBy { it.id }
    val localCategories = local.categories.associateBy { it.id }
    val mergedCategories = remote.categories.associateBy { it.id }.toMutableMap()
    (baselineCategories.keys + localCategories.keys).forEach { id ->
      val before = baselineCategories[id]
      val after = localCategories[id]
      when {
        after == null && before != null -> mergedCategories.remove(id)
        after != null && after != before -> mergedCategories[id] = after
      }
    }
    val mergedStationCategory = remote.stationCategory.toMutableMap()
    (baseline.stationCategory.keys + local.stationCategory.keys).forEach { stationId ->
      val before = baseline.stationCategory[stationId]
      val after = local.stationCategory[stationId]
      when {
        after == null && before != null -> {
          mergedStationCategory.remove(stationId)
        }

        after != null && after != before -> {
          if (after != FavoriteCategoryIds.FAVORITE) {
            mergedStationCategory.entries.removeAll { it.value == after }
          }
          mergedStationCategory[stationId] = after
        }
      }
    }
    return FavoritesSyncSnapshot(
      categories = mergedCategories.values.toList(),
      stationCategory = mergedStationCategory,
      updatedAt = maxOf(local.updatedAt, remote.updatedAt),
    ).normalized()
  }

  private fun mergeLegacyPendingWithDatabase(
    pending: FavoritesSyncSnapshot,
    database: FavoritesSyncSnapshot,
  ): FavoritesSyncSnapshot =
    FavoritesSyncSnapshot(
      categories = mergeCategories(pending.categories, database.categories),
      stationCategory = pending.stationCategory + database.stationCategory,
      favoriteIds = pending.favoriteIds + database.favoriteIds,
      homeStationId = database.homeStationId ?: pending.homeStationId,
      workStationId = database.workStationId ?: pending.workStationId,
      updatedAt = maxOf(pending.updatedAt, localUpdatedAt),
    ).normalized()

  /** Persists [snapshot] only when in-memory state does not match its content. */
  private suspend fun persistIfNeededLocked(snapshot: FavoritesSyncSnapshot): Long {
    val hasChanged = !snapshot.sameContentAs(currentSnapshot())
    return if (hasChanged || (!bootstrapped && snapshot.hasLegacyData())) {
      persistLocked(snapshot)
    } else {
      localRevision
    }
  }

  private suspend fun pushSnapshot(
    snapshot: FavoritesSyncSnapshot,
    revision: Long,
  ) {
    settingsRepository?.bootstrap()
    pushMutex.withLock {
      val outgoing =
        stateMutex.withLock {
          if (revision < localRevision || revision <= lastPushedRevision) return
          val cityId = settingsRepository?.currentSelectedCity()?.id
          if (cityId != null && cityId == clearedCityId) return
          snapshot.copy(cityId = cityId)
        }
      val result =
        try {
          withTimeoutOrNull(WATCH_SYNC_TIMEOUT_MILLIS) {
            watchSyncBridge.pushFavorites(outgoing)
          }
        } catch (error: CancellationException) {
          throw error
        } catch (_: Exception) {
          null
        }
      if (result != null) {
        stateMutex.withLock {
          if (snapshot.updatedAt > lastPushedUpdatedAt) {
            lastPushedUpdatedAt = snapshot.updatedAt
          }
          if (revision > lastPushedRevision) {
            lastPushedRevision = revision
          }
          persistSyncMeta()
        }
      }
    }
  }

  private fun readSyncMeta(): FavoritesSyncMeta {
    val path = syncMetaPath()
    if (!fileSystem.exists(path)) return FavoritesSyncMeta()
    return runCatching {
      json.decodeFromString<FavoritesSyncMeta>(fileSystem.read(path) { readUtf8() })
    }.getOrDefault(FavoritesSyncMeta())
  }

  private suspend fun persistSyncMeta() {
    withContext(Dispatchers.Default + NonCancellable) {
      persistSyncMetaBlocking()
    }
  }

  private fun persistSyncMetaBlocking() {
    runCatching {
      val path = syncMetaPath()
      val dir = path.parent ?: return
      fileSystem.createDirectories(dir)
      fileSystem.write(path) {
        writeUtf8(
          json.encodeToString(
            FavoritesSyncMeta(
              localUpdatedAt = localUpdatedAt,
              lastPushedUpdatedAt = lastPushedUpdatedAt,
            ),
          ),
        )
      }
    }
  }

  private fun syncMetaPath() = "${storageDirectoryProvider.rootPath}/$FAVORITES_SYNC_META_FILE_NAME".toPath()

  private fun applySnapshot(snapshot: FavoritesSyncSnapshot) {
    val normalized = snapshot.normalized()
    mutableCategories.value = normalized.categories
    mutableStationCategory.value = normalized.stationCategory
    // Una estación marcada como Casa o Trabajo también debe verse como favorita
    // (corazón relleno) en Cerca/Detalle: para el usuario es una estación guardada,
    // no solo una "favorita" en sentido estricto de la categoría FAVORITE.
    mutableFavoriteIds.value =
      normalized.stationCategory
        .filterValues {
          it == FavoriteCategoryIds.FAVORITE || it == FavoriteCategoryIds.HOME || it == FavoriteCategoryIds.WORK
        }.keys
    mutableHomeStationId.value =
      normalized.stationCategory.entries
        .firstOrNull { it.value == FavoriteCategoryIds.HOME }
        ?.key
    mutableWorkStationId.value =
      normalized.stationCategory.entries
        .firstOrNull { it.value == FavoriteCategoryIds.WORK }
        ?.key
  }

  private suspend fun persistLocked(
    snapshot: FavoritesSyncSnapshot,
    resetClock: Boolean = false,
  ): Long =
    withContext(Dispatchers.Default + NonCancellable) {
      val result =
        if (database != null) {
          writeSnapshotToDatabase(snapshot)
        } else {
          runCatchingCancellable { persistToLocalFile(snapshot) }
        }
      result.exceptionOrNull()?.let { throw FavoritesPersistenceException("Failed to persist favorites", it) }
      if (resetClock) lastPushedUpdatedAt = 0
      localUpdatedAt = if (resetClock) snapshot.updatedAt else maxOf(localUpdatedAt, snapshot.updatedAt)
      localRevision += 1
      pendingLegacySnapshot = null
      persistSyncMetaBlocking()
      applySnapshot(snapshot)
      if (database != null) legacyMigrator.deleteLegacyFile()
      localRevision
    }

  private fun readDatabaseSnapshot(): Result<FavoritesSyncSnapshot> =
    runCatchingCancellable {
      val db = requireNotNull(database)
      val categories =
        db.biciradarQueries.getAllFavoriteCategories().executeAsList().map {
          FavoriteCategory(
            id = it.id,
            label = it.label,
            isSystem = it.is_system != 0L,
          )
        }
      val stationCategory =
        db.biciradarQueries
          .getAllFavoriteStationCategories()
          .executeAsList()
          .associate { it.station_id to it.category_id }
      val ids =
        db.biciradarQueries
          .getAllFavoriteIds()
          .executeAsList()
          .toSet()
      val roles = db.biciradarQueries.getFavoriteRoles().executeAsOneOrNull()
      FavoritesSyncSnapshot(
        categories = categories,
        stationCategory = stationCategory,
        favoriteIds = ids,
        homeStationId = roles?.home_station_id,
        workStationId = roles?.work_station_id,
      ).normalized()
    }

  private fun writeSnapshotToDatabase(snapshot: FavoritesSyncSnapshot): Result<Unit> =
    runCatchingCancellable { writeSnapshotToDatabaseOrThrow(snapshot) }

  private fun writeSnapshotToDatabaseOrThrow(snapshot: FavoritesSyncSnapshot) {
    val db = database ?: error("Database is not configured")
    db.transaction {
      db.biciradarQueries.deleteAllFavoriteCategories()
      snapshot.categories.forEach { category ->
        db.biciradarQueries.insertFavoriteCategory(
          id = category.id,
          label = category.label,
          isSystem = if (category.isSystem) 1L else 0L,
        )
      }
      db.biciradarQueries.deleteAllFavoriteStationCategories()
      snapshot.stationCategory.forEach { (stationId, categoryId) ->
        db.biciradarQueries.insertFavoriteStationCategory(stationId, categoryId)
      }
      db.biciradarQueries.deleteAllFavoriteIds()
      val legacyFavoriteIds =
        snapshot.stationCategory
          .filterValues { it == FavoriteCategoryIds.FAVORITE }
          .keys
      legacyFavoriteIds.forEach { stationId ->
        db.biciradarQueries.insertFavoriteId(stationId)
      }
      val legacyHomeId =
        snapshot.stationCategory.entries
          .firstOrNull { it.value == FavoriteCategoryIds.HOME }
          ?.key
      val legacyWorkId =
        snapshot.stationCategory.entries
          .firstOrNull { it.value == FavoriteCategoryIds.WORK }
          ?.key
      if (legacyHomeId == null && legacyWorkId == null) {
        db.biciradarQueries.clearFavoriteRoles()
      } else {
        db.biciradarQueries.upsertFavoriteRoles(legacyHomeId, legacyWorkId)
      }
    }
  }

  private fun persistToLocalFile(snapshot: FavoritesSyncSnapshot) {
    val path = "${storageDirectoryProvider.rootPath}/favorites.json".toPath()
    val dir = path.parent ?: return
    fileSystem.createDirectories(dir)
    fileSystem.write(path) {
      writeUtf8(json.encodeToString(snapshot))
    }
  }
}

private fun FavoritesSyncSnapshot.normalized(): FavoritesSyncSnapshot {
  val baseCategories = mergeCategories(systemCategories(), categories)
  val normalizedMap =
    when {
      stationCategory.isNotEmpty() -> {
        stationCategory.toMutableMap()
      }

      else -> {
        val migrated = mutableMapOf<String, String>()
        favoriteIds.forEach { migrated[it] = FavoriteCategoryIds.FAVORITE }
        homeStationId?.let { migrated[it] = FavoriteCategoryIds.HOME }
        workStationId?.let { migrated[it] = FavoriteCategoryIds.WORK }
        migrated
      }
    }
  normalizedMap.entries.removeAll { (_, categoryId) -> baseCategories.none { it.id == categoryId } }
  val legacyFavoriteIds = normalizedMap.filterValues { it == FavoriteCategoryIds.FAVORITE }.keys
  val legacyHomeId = normalizedMap.entries.firstOrNull { it.value == FavoriteCategoryIds.HOME }?.key
  val legacyWorkId = normalizedMap.entries.firstOrNull { it.value == FavoriteCategoryIds.WORK }?.key
  return copy(
    categories = baseCategories,
    stationCategory = normalizedMap,
    favoriteIds = legacyFavoriteIds,
    homeStationId = legacyHomeId,
    workStationId = legacyWorkId,
  )
}

internal fun FavoritesSyncSnapshot.hasLegacyData(): Boolean =
  stationCategory.isNotEmpty() ||
    favoriteIds.isNotEmpty() ||
    homeStationId != null ||
    workStationId != null

/** Compares sync content while ignoring the LWW timestamp. */
internal fun FavoritesSyncSnapshot.sameContentAs(other: FavoritesSyncSnapshot): Boolean =
  copy(updatedAt = 0) == other.copy(updatedAt = 0)

private fun systemCategories(): List<FavoriteCategory> =
  listOf(
    FavoriteCategory(FavoriteCategoryIds.FAVORITE, systemCategoryLabel(FavoriteCategoryIds.FAVORITE), isSystem = true),
    FavoriteCategory(FavoriteCategoryIds.HOME, systemCategoryLabel(FavoriteCategoryIds.HOME), isSystem = true),
    FavoriteCategory(FavoriteCategoryIds.WORK, systemCategoryLabel(FavoriteCategoryIds.WORK), isSystem = true),
  )

private fun mergeCategories(
  first: List<FavoriteCategory>,
  second: List<FavoriteCategory>,
): List<FavoriteCategory> {
  val merged = linkedMapOf<String, FavoriteCategory>()
  (first + second).forEach { category ->
    val existing = merged[category.id]
    merged[category.id] =
      if (existing == null) {
        category
      } else {
        category.copy(isSystem = existing.isSystem || category.isSystem)
      }
  }
  return merged.values.toList()
}
