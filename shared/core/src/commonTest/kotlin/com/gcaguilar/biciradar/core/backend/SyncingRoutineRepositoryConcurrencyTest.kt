package com.gcaguilar.biciradar.core.backend

import app.cash.sqldelight.Transacter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlCursor
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.db.SqlPreparedStatement
import com.gcaguilar.biciradar.core.LocalRoutineRepository
import com.gcaguilar.biciradar.core.NoOpLogger
import com.gcaguilar.biciradar.core.Routine
import com.gcaguilar.biciradar.core.auth.AuthProvider
import com.gcaguilar.biciradar.core.auth.AuthState
import com.gcaguilar.biciradar.core.local.BiciRadarDatabase
import com.gcaguilar.biciradar.testutils.FakeSettingsRepository
import com.gcaguilar.biciradar.testutils.FakeStationsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncingRoutineRepositoryConcurrencyTest {
  @Test
  fun `concurrent bootstrap restores local data and starts collectors once`() =
    runTest {
      val bootstrapEntered = CompletableDeferred<Unit>()
      val releaseBootstrap = CompletableDeferred<Unit>()
      val local =
        FakeLocalRoutineRepository(
          onBootstrap = {
            bootstrapEntered.complete(Unit)
            releaseBootstrap.await()
          },
        )
      val backend = FakeRoutineBackendApi()
      val repository = repository(local, backend, backgroundScope)

      val first = async(start = CoroutineStart.UNDISPATCHED) { repository.bootstrap() }
      bootstrapEntered.await()
      val second = async(start = CoroutineStart.UNDISPATCHED) { repository.bootstrap() }
      releaseBootstrap.complete(Unit)
      first.await()
      second.await()

      runCurrent()
      assertEquals(1, local.bootstrapCount)
      assertEquals(1, backend.listCalls)
    }

  @Test
  fun `edit during suspended upsert keeps dirty and pushes latest version`() =
    runTest {
      val firstUpsertEntered = CompletableDeferred<Unit>()
      val releaseFirstUpsert = CompletableDeferred<Unit>()
      val secondUpsertCompleted = CompletableDeferred<Unit>()
      lateinit var backend: FakeRoutineBackendApi
      backend =
        FakeRoutineBackendApi(
          onListRoutines = { backend.routines.values.map { it.toRoutineDto() } },
          onUpsertRoutine = { _, call ->
            when (call) {
              1 -> {
                firstUpsertEntered.complete(Unit)
                releaseFirstUpsert.await()
              }

              2 -> {
                secondUpsertCompleted.complete(Unit)
              }
            }
          },
        )
      val local = FakeLocalRoutineRepository()
      val syncStore = routineSyncStore()
      val repository = repository(local, backend, backgroundScope, syncStore)

      repository.upsertRoutine(routine("r-1").copy(name = "v1"))
      runCurrent()
      firstUpsertEntered.await()

      repository.upsertRoutine(routine("r-1").copy(name = "v2"))
      releaseFirstUpsert.complete(Unit)
      secondUpsertCompleted.await()
      advanceUntilIdle()

      assertEquals(listOf("v1", "v2"), backend.upsertedNames)
      assertEquals("v2", local.routineById("r-1")?.name)
      assertEquals("v2", backend.routines["r-1"]?.name)
      assertTrue(syncStore.dirtyIds().isEmpty())
    }

  @Test
  fun `local edit during reconcile delete is not overwritten by stale server snapshot`() =
    runTest {
      val deleteEntered = CompletableDeferred<Unit>()
      val releaseDelete = CompletableDeferred<Unit>()
      val local =
        FakeLocalRoutineRepository(
          onDeleteRoutine = { id ->
            if (id == "r-deleted") {
              deleteEntered.complete(Unit)
              releaseDelete.await()
            }
          },
        )
      val localEditPushed = CompletableDeferred<Unit>()
      lateinit var backend: FakeRoutineBackendApi
      backend =
        FakeRoutineBackendApi(
          onListRoutines = { backend.routines.values.map { it.toRoutineDto() } },
          onUpsertRoutine = { routine, _ ->
            if (routine.id == "r-edit" && routine.name == "local-new") {
              localEditPushed.complete(Unit)
            }
          },
        )
      backend.routines["r-deleted"] = routine("r-deleted")
      backend.routines["r-edit"] = routine("r-edit").copy(name = "old")
      local.seed(routine("r-deleted"), routine("r-edit").copy(name = "old"))
      val syncStore = routineSyncStore()
      val repository = repository(local, backend, backgroundScope, syncStore)
      repository.syncNow()
      assertTrue(syncStore.dirtyIds().isEmpty())

      backend.routines.remove("r-deleted")
      val sync = async { repository.syncNow() }
      deleteEntered.await()
      val edit =
        async(start = CoroutineStart.UNDISPATCHED) {
          repository.upsertRoutine(routine("r-edit").copy(name = "local-new"))
        }
      releaseDelete.complete(Unit)
      sync.await()
      edit.await()
      localEditPushed.await()
      advanceUntilIdle()

      assertEquals("local-new", local.routineById("r-edit")?.name)
      assertEquals("local-new", backend.routines["r-edit"]?.name)
      assertNull(local.routineById("r-deleted"))
    }

  @Test
  fun `worker continues after an inner operation cancellation`() =
    runTest {
      val secondListEntered = CompletableDeferred<Unit>()
      val backend =
        FakeRoutineBackendApi(
          onListRoutines = { call ->
            if (call == 1) throw CancellationException("inner operation cancelled")
            secondListEntered.complete(Unit)
            emptyList()
          },
        )
      val local = FakeLocalRoutineRepository()
      val syncStore = routineSyncStore()
      val repository = repository(local, backend, backgroundScope, syncStore)

      repository.upsertRoutine(routine("r-1"))
      runCurrent()
      assertEquals(1, backend.listCalls)

      repository.upsertRoutine(routine("r-2"))
      secondListEntered.await()
      advanceUntilIdle()

      assertEquals(2, backend.listCalls)
    }

  @Test
  fun `rapid mutations coalesce to one follow-up sync`() =
    runTest {
      val firstListEntered = CompletableDeferred<Unit>()
      val releaseFirstList = CompletableDeferred<Unit>()
      val secondListEntered = CompletableDeferred<Unit>()
      val backend =
        FakeRoutineBackendApi(
          onListRoutines = { callIndex ->
            when (callIndex) {
              1 -> {
                firstListEntered.complete(Unit)
                releaseFirstList.await()
              }

              2 -> {
                secondListEntered.complete(Unit)
              }
            }
            emptyList()
          },
        )
      val local = FakeLocalRoutineRepository()
      val repository = repository(local, backend, backgroundScope)

      repository.upsertRoutine(routine("r-1"))
      runCurrent()
      firstListEntered.await()

      repeat(5) { index ->
        repository.upsertRoutine(routine("r-${index + 2}"))
      }
      repeat(5) { repository.deleteRoutine("missing-$it") }

      releaseFirstList.complete(Unit)
      secondListEntered.await()
      advanceUntilIdle()

      assertEquals(2, backend.listCalls)
    }

  private fun repository(
    local: LocalRoutineRepository,
    backend: RoutineBackendApi,
    scope: kotlinx.coroutines.CoroutineScope,
    syncStore: RoutineSyncStore = RoutineSyncStore(null),
  ): SyncingRoutineRepository =
    SyncingRoutineRepository(
      local = local,
      apiClient = backend,
      authProvider = FakeRoutineAuthProvider(),
      syncStore = syncStore,
      settingsRepository = FakeSettingsRepository(),
      stationsRepository = FakeStationsRepository(),
      logger = NoOpLogger,
      scope = scope,
    )

  private fun routineSyncStore(): RoutineSyncStore = RoutineSyncStore(BiciRadarDatabase(InMemoryRoutineSyncDriver()))

  private fun routine(id: String): Routine =
    Routine(
      id = id,
      name = "Routine $id",
      daysOfWeek = emptySet(),
      hour = 8,
      minute = 0,
      isEnabled = true,
      steps = emptyList(),
    )

  private class FakeLocalRoutineRepository(
    private val onBootstrap: suspend () -> Unit = {},
    private val onDeleteRoutine: suspend (String) -> Unit = {},
  ) : LocalRoutineRepository {
    private val mutableState = MutableStateFlow<List<Routine>>(emptyList())
    override val state: StateFlow<List<Routine>> = mutableState
    var bootstrapCount = 0

    fun seed(vararg routines: Routine) {
      mutableState.value = routines.sortedBy { it.id }
    }

    override suspend fun bootstrap() {
      bootstrapCount++
      onBootstrap()
    }

    override fun routineById(id: String): Routine? = mutableState.value.firstOrNull { it.id == id }

    override suspend fun upsertRoutine(routine: Routine) {
      mutableState.value = (mutableState.value.filterNot { it.id == routine.id } + routine).sortedBy { it.id }
    }

    override suspend fun deleteRoutine(id: String) {
      mutableState.value = mutableState.value.filterNot { it.id == id }
      onDeleteRoutine(id)
    }

    override suspend fun setEnabled(
      id: String,
      enabled: Boolean,
    ) {
      val routine = routineById(id) ?: return
      upsertRoutine(routine.copy(isEnabled = enabled))
    }
  }

  private class FakeRoutineBackendApi(
    private val onListRoutines: suspend (Int) -> List<RoutineDto> = { emptyList() },
    private val onUpsertRoutine: suspend (Routine, Int) -> Unit = { _, _ -> },
  ) : RoutineBackendApi {
    override val isConfigured: Boolean = true
    val routines = linkedMapOf<String, Routine>()
    val upsertedNames = mutableListOf<String>()
    var listCalls = 0
      private set
    private var upsertCalls = 0

    override suspend fun listRoutines(): List<RoutineDto> {
      listCalls++
      return onListRoutines(listCalls)
    }

    override suspend fun upsertRoutine(routine: Routine): RoutineDto {
      upsertCalls++
      val call = upsertCalls
      upsertedNames += routine.name
      onUpsertRoutine(routine, call)
      routines[routine.id] = routine
      return routine.toRoutineDto()
    }

    override suspend fun deleteRoutine(id: String) {
      routines.remove(id)
    }
  }

  private class FakeRoutineAuthProvider : AuthProvider {
    override val credentialsState: MutableStateFlow<AuthState> = MutableStateFlow(AuthState.Authenticated)

    override suspend fun login(): Boolean = true

    override suspend fun logout() = Unit

    override suspend fun accessToken(): String? = "token"
  }
}

private class InMemoryRoutineSyncDriver : SqlDriver {
  private var hasSynced: Long? = null
  private val dirty = linkedSetOf<String>()
  private val pendingDeletes = linkedSetOf<String>()
  private val binds = mutableListOf<Any?>()

  private val statement =
    object : SqlPreparedStatement {
      override fun bindBytes(
        index: Int,
        bytes: ByteArray?,
      ) {
        set(index, bytes)
      }

      override fun bindBoolean(
        index: Int,
        value: Boolean?,
      ) {
        set(index, value)
      }

      override fun bindDouble(
        index: Int,
        value: Double?,
      ) {
        set(index, value)
      }

      override fun bindLong(
        index: Int,
        value: Long?,
      ) {
        set(index, value)
      }

      override fun bindString(
        index: Int,
        value: String?,
      ) {
        set(index, value)
      }

      private fun set(
        index: Int,
        value: Any?,
      ) {
        while (binds.size <= index) binds += null
        binds[index] = value
      }
    }

  private fun resetBinds(parameters: Int) {
    binds.clear()
    repeat(parameters) { binds += null }
  }

  override fun <R> executeQuery(
    identifier: Int?,
    sql: String,
    mapper: (SqlCursor) -> QueryResult<R>,
    parameters: Int,
    binders: (SqlPreparedStatement.() -> Unit)?,
  ): QueryResult<R> {
    resetBinds(parameters)
    binders?.invoke(statement)
    val rows: List<List<Any?>> =
      when {
        sql.contains("FROM routine_sync_state") -> {
          hasSynced?.let { listOf(listOf(1L, it)) } ?: emptyList()
        }

        sql.contains("FROM routine_dirty_ids") -> {
          dirty.map { listOf<Any?>(it) }
        }

        sql.contains("FROM routine_pending_deletes") -> {
          pendingDeletes.map { listOf<Any?>(it) }
        }

        else -> {
          error("Unsupported query: $sql")
        }
      }
    var rowIndex = -1
    val cursor =
      object : SqlCursor {
        override fun next(): QueryResult<Boolean> {
          rowIndex += 1
          return QueryResult.Value(rowIndex < rows.size)
        }

        private fun value(column: Int): Any? = rows[rowIndex][column]

        override fun getString(index: Int): String? = value(index) as? String

        override fun getLong(index: Int): Long? = value(index) as? Long

        override fun getBytes(index: Int): ByteArray? = value(index) as? ByteArray

        override fun getDouble(index: Int): Double? = value(index) as? Double

        override fun getBoolean(index: Int): Boolean? = value(index) as? Boolean
      }
    return mapper(cursor)
  }

  override fun execute(
    identifier: Int?,
    sql: String,
    parameters: Int,
    binders: (SqlPreparedStatement.() -> Unit)?,
  ): QueryResult<Long> {
    resetBinds(parameters)
    binders?.invoke(statement)
    val changed =
      when {
        sql.contains("INSERT OR REPLACE INTO routine_sync_state") -> {
          hasSynced = binds[0] as Long
          1L
        }

        sql.contains("INSERT OR IGNORE INTO routine_dirty_ids") -> {
          dirty += binds[0] as String
          1L
        }

        sql.contains("DELETE FROM routine_dirty_ids WHERE routine_id = ?") -> {
          dirty.remove(binds[0] as String)
          1L
        }

        sql.contains("INSERT OR IGNORE INTO routine_pending_deletes") -> {
          pendingDeletes += binds[0] as String
          1L
        }

        sql.contains("DELETE FROM routine_pending_deletes WHERE routine_id = ?") -> {
          pendingDeletes.remove(binds[0] as String)
          1L
        }

        sql.contains("DELETE FROM routine_dirty_ids") -> {
          val count = dirty.size.toLong()
          dirty.clear()
          count
        }

        sql.contains("DELETE FROM routine_pending_deletes") -> {
          val count = pendingDeletes.size.toLong()
          pendingDeletes.clear()
          count
        }

        else -> {
          error("Unsupported statement: $sql")
        }
      }
    return QueryResult.Value(changed)
  }

  override fun newTransaction(): QueryResult<Transacter.Transaction> =
    error("Transactions are not supported by the test driver")

  override fun currentTransaction(): Transacter.Transaction? = null

  override fun addListener(
    vararg queryKeys: String,
    listener: app.cash.sqldelight.Query.Listener,
  ) = Unit

  override fun removeListener(
    vararg queryKeys: String,
    listener: app.cash.sqldelight.Query.Listener,
  ) = Unit

  override fun notifyListeners(vararg queryKeys: String) = Unit

  override fun close() = Unit
}
