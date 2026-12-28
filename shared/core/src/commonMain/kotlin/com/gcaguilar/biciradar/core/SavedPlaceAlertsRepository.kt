package com.gcaguilar.biciradar.core

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.gcaguilar.biciradar.core.geo.currentTimeMs
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import kotlin.random.Random

private const val ALERT_COOLDOWN_MILLIS = 60L * 60L * 1000L

private val defaultSavedPlaceAlertsMutationMutex = Mutex()

private data class LoadedAlertRules(
  val rules: List<SavedPlaceAlertRule>,
  val pendingLegacy: List<SavedPlaceAlertRule>?,
)

class SavedPlaceAlertsPersistenceException(
  message: String,
  cause: Throwable? = null,
) : Exception(message, cause)

interface SavedPlaceAlertsRepository {
  val rules: StateFlow<List<SavedPlaceAlertRule>>

  suspend fun bootstrap()

  fun currentRules(): List<SavedPlaceAlertRule>

  fun ruleForTarget(target: SavedPlaceAlertTarget): SavedPlaceAlertRule?

  suspend fun upsertRule(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
    enabled: Boolean = true,
  )

  suspend fun removeRule(ruleId: String)

  suspend fun removeRuleForTarget(target: SavedPlaceAlertTarget)

  suspend fun removeRulesForCity(cityId: String)

  suspend fun setRuleEnabled(
    ruleId: String,
    enabled: Boolean,
  )

  suspend fun replaceAll(rules: List<SavedPlaceAlertRule>)

  /** All alerts on a station, whatever target type they were created with. */
  fun rulesForStation(
    stationId: String,
    cityId: String,
  ): List<SavedPlaceAlertRule> =
    currentRules().filter { it.target.stationId == stationId && it.target.cityId == cityId }

  /**
   * Adds an alert with its own id. Several alerts may coexist on one station;
   * only an exact duplicate (same station and condition) is rejected.
   */
  suspend fun createRule(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
    enabled: Boolean = true,
  ): CreateAlertResult =
    defaultSavedPlaceAlertsMutationMutex.withLock {
      rulesForStation(target.stationId, target.cityId)
        .firstOrNull { it.condition == condition }
        ?.let { return@withLock CreateAlertResult.Duplicate(it) }
      val rule =
        SavedPlaceAlertRule(
          id = newSavedPlaceAlertRuleId(),
          target = target,
          condition = condition,
          isEnabled = enabled,
        )
      replaceAll(currentRules() + rule)
      CreateAlertResult.Created(rule)
    }

  /** Changes the condition of one alert, keeping its id. Rejects exact duplicates. */
  suspend fun updateRuleCondition(
    ruleId: String,
    condition: SavedPlaceAlertCondition,
  ): CreateAlertResult? =
    defaultSavedPlaceAlertsMutationMutex.withLock {
      val current = currentRules()
      val rule = current.firstOrNull { it.id == ruleId } ?: return@withLock null
      current
        .firstOrNull {
          it.id != ruleId &&
            it.target.stationId == rule.target.stationId &&
            it.target.cityId == rule.target.cityId &&
            it.condition == condition
        }?.let { return@withLock CreateAlertResult.Duplicate(it) }
      val updated = rule.copy(condition = condition, lastConditionMatched = false)
      replaceAll(current.map { if (it.id == ruleId) updated else it })
      CreateAlertResult.Created(updated)
    }

  /**
   * Reads the current rules, evaluates them, and persists the updated result.
   *
   * Default implementations serialize the whole read-evaluate-write cycle with
   * a shared mutex; persistent repositories override this with their own lock.
   */
  suspend fun evaluateAndReplace(
    evaluate: (List<SavedPlaceAlertRule>) -> SavedPlaceAlertEvaluation,
  ): SavedPlaceAlertEvaluation =
    defaultSavedPlaceAlertsMutationMutex.withLock {
      bootstrap()
      val rules = currentRules()
      if (rules.isEmpty()) {
        return@withLock SavedPlaceAlertEvaluation(updatedRules = emptyList(), triggers = emptyList())
      }
      val evaluation = evaluate(rules)
      replaceAll(evaluation.updatedRules)
      evaluation
    }
}

sealed interface CreateAlertResult {
  data class Created(
    val rule: SavedPlaceAlertRule,
  ) : CreateAlertResult

  data class Duplicate(
    val existing: SavedPlaceAlertRule,
  ) : CreateAlertResult
}

internal fun newSavedPlaceAlertRuleId(): String = "alert:${currentTimeMs()}-${Random.nextLong().toULong().toString(36)}"

/**
 * Implementación de SavedPlaceAlertsRepository.
 * Registrado automáticamente en el grafo vía @ContributesBinding.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class SavedPlaceAlertsRepositoryImpl(
  private val fileSystem: FileSystem,
  private val json: Json,
  private val storageDirectoryProvider: StorageDirectoryProvider,
  private val scope: CoroutineScope,
  private val database: BiciRadarDatabase? = null,
) : SavedPlaceAlertsRepository {
  private val mutableRules = MutableStateFlow<List<SavedPlaceAlertRule>>(emptyList())

  /** Serializes all read-modify-write mutations and persistence. */
  private val mutex = Mutex()

  @kotlin.concurrent.Volatile private var bootstrapped = false

  /** Legacy rules loaded in memory whose DB migration failed and must be retried. */
  private var pendingLegacyMigration: List<SavedPlaceAlertRule>? = null

  override val rules: StateFlow<List<SavedPlaceAlertRule>> = mutableRules.asStateFlow()

  init {
    database?.let { db ->
      scope.launch {
        db.biciradarQueries
          .getAllSavedPlaceAlertRules()
          .asFlow()
          .mapToList(Dispatchers.Default)
          .collect {
            mutex.withLock {
              // An emission can carry rows read before a local write completed.
              // Re-read the latest DB state under the mutation lock so stale
              // flow emissions never overwrite newer in-memory rules.
              val latest = withContext(Dispatchers.Default) { readFromDatabase().getOrNull() } ?: return@withLock
              val pendingLegacy = pendingLegacyMigration
              if (pendingLegacy != null) {
                // Legacy rules live in memory but DB migration failed. Retry it
                // instead of letting an empty DB emission wipe the in-memory rules.
                val target =
                  if (latest.isNotEmpty()) {
                    mergePendingLegacyWithDatabase(pendingLegacy, latest)
                  } else {
                    pendingLegacy
                  }
                val migrated =
                  withContext(Dispatchers.Default + NonCancellable) {
                    runCatchingCancellable {
                      writeRulesToDatabase(target)
                      deleteLegacyFile()
                    }.isSuccess
                  }
                if (!migrated) {
                  pendingLegacyMigration = target
                  return@withLock
                }
                pendingLegacyMigration = null
                mutableRules.value = target.sortedBy { it.id }
              } else {
                mutableRules.value = latest.sortedBy { it.id }
              }
            }
          }
      }
    }
  }

  override suspend fun bootstrap() {
    if (bootstrapped) return
    mutex.withLock { ensureBootstrappedLocked() }
  }

  private suspend fun ensureBootstrappedLocked() {
    if (bootstrapped) return
    val loaded = withContext(Dispatchers.Default) { loadPersistedRules() }
    pendingLegacyMigration = loaded.pendingLegacy
    mutableRules.value = loaded.rules.sortedBy { it.id }
    bootstrapped = true
  }

  override fun currentRules(): List<SavedPlaceAlertRule> = mutableRules.value

  override fun ruleForTarget(target: SavedPlaceAlertTarget): SavedPlaceAlertRule? =
    findSavedPlaceAlertRule(mutableRules.value, target)

  override suspend fun upsertRule(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
    enabled: Boolean,
  ) {
    mutex.withLock {
      ensureBootstrappedLocked()
      val updated =
        mutableRules.value.filterNot { it.target.identityKey() == target.identityKey() } +
          SavedPlaceAlertRule(
            id = target.identityKey(),
            target = target,
            condition = condition,
            isEnabled = enabled,
          )
      persistLocked(updated)
    }
  }

  override suspend fun removeRule(ruleId: String) {
    mutex.withLock {
      ensureBootstrappedLocked()
      persistLocked(mutableRules.value.filterNot { it.id == ruleId })
    }
  }

  override suspend fun removeRuleForTarget(target: SavedPlaceAlertTarget) {
    mutex.withLock {
      ensureBootstrappedLocked()
      persistLocked(mutableRules.value.filterNot { it.id == target.identityKey() })
    }
  }

  override suspend fun removeRulesForCity(cityId: String) {
    mutex.withLock {
      ensureBootstrappedLocked()
      persistLocked(mutableRules.value.filterNot { rule -> rule.target.cityId == cityId })
    }
  }

  override suspend fun setRuleEnabled(
    ruleId: String,
    enabled: Boolean,
  ) {
    mutex.withLock {
      ensureBootstrappedLocked()
      persistLocked(
        mutableRules.value.map { rule ->
          if (rule.id == ruleId) rule.copy(isEnabled = enabled) else rule
        },
      )
    }
  }

  override suspend fun replaceAll(rules: List<SavedPlaceAlertRule>) {
    mutex.withLock {
      ensureBootstrappedLocked()
      persistLocked(rules)
    }
  }

  override suspend fun createRule(
    target: SavedPlaceAlertTarget,
    condition: SavedPlaceAlertCondition,
    enabled: Boolean,
  ): CreateAlertResult =
    mutex.withLock {
      ensureBootstrappedLocked()
      val current = mutableRules.value
      current
        .firstOrNull {
          it.target.stationId == target.stationId &&
            it.target.cityId == target.cityId &&
            it.condition == condition
        }?.let { return@withLock CreateAlertResult.Duplicate(it) }
      val rule =
        SavedPlaceAlertRule(
          id = newSavedPlaceAlertRuleId(),
          target = target,
          condition = condition,
          isEnabled = enabled,
        )
      persistLocked(current + rule)
      CreateAlertResult.Created(rule)
    }

  override suspend fun updateRuleCondition(
    ruleId: String,
    condition: SavedPlaceAlertCondition,
  ): CreateAlertResult? =
    mutex.withLock {
      ensureBootstrappedLocked()
      val current = mutableRules.value
      val rule = current.firstOrNull { it.id == ruleId } ?: return@withLock null
      current
        .firstOrNull {
          it.id != ruleId &&
            it.target.stationId == rule.target.stationId &&
            it.target.cityId == rule.target.cityId &&
            it.condition == condition
        }?.let { return@withLock CreateAlertResult.Duplicate(it) }
      val updated = rule.copy(condition = condition, lastConditionMatched = false)
      persistLocked(current.map { if (it.id == ruleId) updated else it })
      CreateAlertResult.Created(updated)
    }

  override suspend fun evaluateAndReplace(
    evaluate: (List<SavedPlaceAlertRule>) -> SavedPlaceAlertEvaluation,
  ): SavedPlaceAlertEvaluation =
    mutex.withLock {
      ensureBootstrappedLocked()
      val current = mutableRules.value
      if (current.isEmpty()) {
        return@withLock SavedPlaceAlertEvaluation(updatedRules = emptyList(), triggers = emptyList())
      }
      val evaluation = evaluate(current)
      persistLocked(evaluation.updatedRules)
      evaluation
    }

  private fun alertsPath() = "${storageDirectoryProvider.rootPath}/saved_place_alerts.json".toPath()

  private suspend fun persistLocked(rules: List<SavedPlaceAlertRule>) {
    val sorted = rules.sortedBy { it.id }
    withContext(Dispatchers.Default + NonCancellable) {
      if (database != null) {
        try {
          writeRulesToDatabase(sorted)
        } catch (error: CancellationException) {
          throw error
        } catch (error: Exception) {
          throw SavedPlaceAlertsPersistenceException(
            "Failed to persist saved place alerts to database",
            error,
          )
        }
        deleteLegacyFile()
      } else {
        try {
          persistToFile(sorted)
        } catch (error: CancellationException) {
          throw error
        } catch (error: Exception) {
          throw SavedPlaceAlertsPersistenceException(
            "Failed to persist saved place alerts file",
            error,
          )
        }
      }
      pendingLegacyMigration = null
      mutableRules.value = sorted
    }
  }

  private fun loadPersistedRules(): LoadedAlertRules {
    if (database == null) return LoadedAlertRules(readFromFile(), pendingLegacy = null)
    val dbRules =
      readFromDatabase().getOrElse {
        throw SavedPlaceAlertsPersistenceException("Failed to read saved place alerts", it)
      }
    val legacyRules = readFromFile()
    val dbHasData = dbRules.isNotEmpty()
    val legacyHasData = legacyRules.isNotEmpty()

    if (!legacyHasData) return LoadedAlertRules(dbRules, pendingLegacy = null)
    if (dbHasData) {
      if (dbRules == legacyRules) {
        deleteLegacyFile()
      }
      return LoadedAlertRules(dbRules, pendingLegacy = null)
    }

    // One-time migration: legacy JSON -> DB. Delete legacy only after successful write.
    val migrated = runCatchingCancellable { writeRulesToDatabase(legacyRules) }.isSuccess
    return if (migrated) {
      deleteLegacyFile()
      LoadedAlertRules(legacyRules, pendingLegacy = null)
    } else {
      LoadedAlertRules(legacyRules, pendingLegacy = legacyRules)
    }
  }

  private fun mergePendingLegacyWithDatabase(
    pending: List<SavedPlaceAlertRule>,
    database: List<SavedPlaceAlertRule>,
  ): List<SavedPlaceAlertRule> {
    val byId = linkedMapOf<String, SavedPlaceAlertRule>()
    database.forEach { rule -> byId[rule.id] = rule }
    pending.forEach { rule ->
      if (!byId.containsKey(rule.id)) byId[rule.id] = rule
    }
    return byId.values.sortedBy { it.id }
  }

  private fun readFromFile(): List<SavedPlaceAlertRule> {
    val path = alertsPath()
    return if (fileSystem.exists(path)) {
      runCatching {
        json.decodeFromString<SavedPlaceAlertsSnapshot>(fileSystem.read(path) { readUtf8() }).rules
      }.getOrDefault(emptyList())
    } else {
      emptyList()
    }
  }

  private fun readFromDatabase(): Result<List<SavedPlaceAlertRule>> =
    runCatchingCancellable {
      val db = requireNotNull(database)
      db.biciradarQueries
        .getAllSavedPlaceAlertRules()
        .executeAsList()
        .mapNotNull { it.toRule() }
    }

  private fun writeRulesToDatabase(rules: List<SavedPlaceAlertRule>) {
    val db = database ?: error("Database is not configured")
    db.transaction {
      db.biciradarQueries.deleteAllSavedPlaceAlertRules()
      rules.forEach { rule ->
        val params = rule.toRelationalRow()
        db.biciradarQueries.upsertSavedPlaceAlertRule(
          id = params.id,
          targetKind = params.targetKind,
          targetStationId = params.targetStationId,
          targetCityId = params.targetCityId,
          targetStationName = params.targetStationName,
          targetCategoryId = params.targetCategoryId,
          targetCategoryLabel = params.targetCategoryLabel,
          conditionKind = params.conditionKind,
          conditionThreshold = params.conditionThreshold,
          isEnabled = if (rule.isEnabled) 1L else 0L,
          lastTriggeredEpoch = rule.lastTriggeredEpoch,
          lastConditionMatched = if (rule.lastConditionMatched) 1L else 0L,
          lastObservedValue = rule.lastObservedValue?.toLong(),
        )
      }
    }
  }

  private fun persistToFile(rules: List<SavedPlaceAlertRule>) {
    val path = alertsPath()
    val dir = path.parent ?: return
    fileSystem.createDirectories(dir)
    fileSystem.write(path) {
      writeUtf8(json.encodeToString(SavedPlaceAlertsSnapshot(rules = rules)))
    }
  }

  private fun deleteLegacyFile() {
    val path = alertsPath()
    if (fileSystem.exists(path)) {
      runCatching { fileSystem.delete(path) }
    }
  }
}

@Inject
class SavedPlaceAlertsEvaluator {
  fun evaluate(
    rules: List<SavedPlaceAlertRule>,
    stationsState: StationsState,
    nowEpoch: Long = currentTimeMs(),
  ): SavedPlaceAlertEvaluation {
    if (rules.isEmpty()) return SavedPlaceAlertEvaluation(updatedRules = rules, triggers = emptyList())

    val stationsById = stationsState.stations.associateBy { it.id }
    val updatedRules = mutableListOf<SavedPlaceAlertRule>()
    val triggers = mutableListOf<SavedPlaceAlertTrigger>()

    rules.forEach { rule ->
      if (!rule.isEnabled) {
        updatedRules += rule.copy(lastConditionMatched = false)
        return@forEach
      }
      val station = stationsById[rule.target.stationId]
      if (station == null) {
        updatedRules += rule
        return@forEach
      }
      val matches = rule.matches(station)
      val cooldownSatisfied = rule.lastTriggeredEpoch?.let { nowEpoch - it >= ALERT_COOLDOWN_MILLIS } ?: true
      val shouldTrigger = matches && !rule.lastConditionMatched && cooldownSatisfied

      if (shouldTrigger) {
        triggers +=
          SavedPlaceAlertTrigger(
            ruleId = rule.id,
            target = rule.target,
            stationId = station.id,
            stationName = station.name,
            cityId = rule.target.cityId,
            condition = rule.condition,
            triggeredAtEpoch = nowEpoch,
            bikesAvailable = station.bikesAvailable,
            docksAvailable = station.slotsFree,
          )
      }

      updatedRules +=
        rule.copy(
          lastObservedValue = rule.metricValue(station),
          lastTriggeredEpoch = if (shouldTrigger) nowEpoch else rule.lastTriggeredEpoch,
          lastConditionMatched = matches,
        )
    }

    return SavedPlaceAlertEvaluation(
      updatedRules = updatedRules,
      triggers = triggers,
    )
  }
}

data class SavedPlaceAlertEvaluation(
  val updatedRules: List<SavedPlaceAlertRule>,
  val triggers: List<SavedPlaceAlertTrigger>,
)

fun SavedPlaceAlertCondition.displayTitle(): String =
  when (this) {
    is SavedPlaceAlertCondition.BikesAtLeast -> "Bicis disponibles"
    is SavedPlaceAlertCondition.DocksAtLeast -> "Huecos disponibles"
    SavedPlaceAlertCondition.BikesEqualsZero -> "Sin bicis"
    SavedPlaceAlertCondition.DocksEqualsZero -> "Sin huecos"
  }

fun SavedPlaceAlertCondition.displayDescription(): String =
  when (this) {
    is SavedPlaceAlertCondition.BikesAtLeast -> "Avisar cuando haya al menos $count bicis"
    is SavedPlaceAlertCondition.DocksAtLeast -> "Avisar cuando haya al menos $count huecos"
    SavedPlaceAlertCondition.BikesEqualsZero -> "Avisar cuando se quede sin bicis"
    SavedPlaceAlertCondition.DocksEqualsZero -> "Avisar cuando se quede sin huecos"
  }

fun SavedPlaceAlertTrigger.notificationTitle(): String =
  when (condition) {
    is SavedPlaceAlertCondition.BikesAtLeast -> "$stationName ya tiene bicis"
    is SavedPlaceAlertCondition.DocksAtLeast -> "$stationName ya tiene huecos"
    SavedPlaceAlertCondition.BikesEqualsZero -> "$stationName se ha quedado sin bicis"
    SavedPlaceAlertCondition.DocksEqualsZero -> "$stationName se ha quedado sin huecos"
  }

fun SavedPlaceAlertTrigger.notificationBody(): String =
  when (condition) {
    is SavedPlaceAlertCondition.BikesAtLeast -> "$bikesAvailable bicis · $docksAvailable huecos"
    is SavedPlaceAlertCondition.DocksAtLeast -> "$bikesAvailable bicis · $docksAvailable huecos"
    SavedPlaceAlertCondition.BikesEqualsZero -> "$docksAvailable huecos libres"
    SavedPlaceAlertCondition.DocksEqualsZero -> "$bikesAvailable bicis disponibles"
  }

@Serializable
private data class SavedPlaceAlertsSnapshot(
  val rules: List<SavedPlaceAlertRule> = emptyList(),
)

private data class RelationalAlertRow(
  val id: String,
  val targetKind: String,
  val targetStationId: String,
  val targetCityId: String,
  val targetStationName: String?,
  val targetCategoryId: String?,
  val targetCategoryLabel: String?,
  val conditionKind: String,
  val conditionThreshold: Long?,
)

private fun SavedPlaceAlertRule.toRelationalRow(): RelationalAlertRow {
  val cat = target as? SavedPlaceAlertTarget.CategoryStation
  return RelationalAlertRow(
    id = id,
    targetKind = target.kind.name,
    targetStationId = target.stationId,
    targetCityId = target.cityId,
    targetStationName = target.stationName,
    targetCategoryId = cat?.categoryId,
    targetCategoryLabel = cat?.categoryLabel,
    conditionKind = condition.toKindString(),
    conditionThreshold = condition.thresholdOrNull(),
  )
}

private fun SavedPlaceAlertCondition.toKindString(): String =
  when (this) {
    is SavedPlaceAlertCondition.BikesAtLeast -> "BikesAtLeast"
    is SavedPlaceAlertCondition.DocksAtLeast -> "DocksAtLeast"
    SavedPlaceAlertCondition.BikesEqualsZero -> "BikesEqualsZero"
    SavedPlaceAlertCondition.DocksEqualsZero -> "DocksEqualsZero"
  }

private fun SavedPlaceAlertCondition.thresholdOrNull(): Long? =
  when (this) {
    is SavedPlaceAlertCondition.BikesAtLeast -> count.toLong()
    is SavedPlaceAlertCondition.DocksAtLeast -> count.toLong()
    else -> null
  }

@Suppress("ComplexMethod")
private fun Saved_place_alert_rules.toRule(): SavedPlaceAlertRule? {
  val kind = runCatching { SavedPlaceKind.valueOf(target_kind) }.getOrNull() ?: return null
  val target: SavedPlaceAlertTarget =
    when (kind) {
      SavedPlaceKind.Station -> {
        SavedPlaceAlertTarget.Station(
          stationId = target_station_id,
          cityId = target_city_id,
          stationName = target_station_name,
        )
      }

      SavedPlaceKind.Favorite -> {
        SavedPlaceAlertTarget.FavoriteStation(
          stationId = target_station_id,
          cityId = target_city_id,
          stationName = target_station_name,
        )
      }

      SavedPlaceKind.Home -> {
        SavedPlaceAlertTarget.Home(
          stationId = target_station_id,
          cityId = target_city_id,
          stationName = target_station_name,
        )
      }

      SavedPlaceKind.Work -> {
        SavedPlaceAlertTarget.Work(
          stationId = target_station_id,
          cityId = target_city_id,
          stationName = target_station_name,
        )
      }

      SavedPlaceKind.Category -> {
        SavedPlaceAlertTarget.CategoryStation(
          stationId = target_station_id,
          cityId = target_city_id,
          stationName = target_station_name,
          categoryId = target_category_id ?: return null,
          categoryLabel = target_category_label,
        )
      }
    }
  val threshold =
    condition_threshold?.takeIf { it in 1L..Int.MAX_VALUE.toLong() }?.toInt()
  val condition =
    when (condition_kind) {
      "BikesAtLeast" -> SavedPlaceAlertCondition.BikesAtLeast(threshold ?: return null)
      "DocksAtLeast" -> SavedPlaceAlertCondition.DocksAtLeast(threshold ?: return null)
      "BikesEqualsZero" -> SavedPlaceAlertCondition.BikesEqualsZero
      "DocksEqualsZero" -> SavedPlaceAlertCondition.DocksEqualsZero
      else -> return null
    }
  return SavedPlaceAlertRule(
    id = id,
    target = target,
    condition = condition,
    isEnabled = is_enabled != 0L,
    lastTriggeredEpoch = last_triggered_epoch,
    lastObservedValue = last_observed_value?.toInt(),
    lastConditionMatched = last_condition_matched != 0L,
  )
}
