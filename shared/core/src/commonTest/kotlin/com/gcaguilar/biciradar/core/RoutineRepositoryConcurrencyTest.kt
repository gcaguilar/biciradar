package com.gcaguilar.biciradar.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class RoutineRepositoryConcurrencyTest {
  @Test
  fun `concurrent bootstrap and routine updates stay consistent`() =
    runTest {
      val repository = RoutineRepositoryImpl(scope = backgroundScope)
      val routines =
        List(24) { index ->
          Routine(
            id = "routine-$index",
            name = "Routine $index",
            daysOfWeek = setOf(RoutineDay.MONDAY),
            hour = 8,
            minute = index,
            isEnabled = true,
          )
        }

      coroutineScope {
        routines.forEach { routine ->
          launch(Dispatchers.Default) { repository.upsertRoutine(routine) }
        }
        repeat(12) {
          launch(Dispatchers.Default) { repository.bootstrap() }
        }
      }

      assertEquals(
        routines.map { it.id }.sorted(),
        repository.state.value.map { it.id },
      )
      assertEquals(routines.size, repository.state.value.size)

      coroutineScope {
        repeat(12) {
          launch(Dispatchers.Default) { repository.bootstrap() }
        }
      }

      // Repeated bootstraps are idempotent and never reset in-memory state.
      assertEquals(
        routines.map { it.id }.sorted(),
        repository.state.value.map { it.id },
      )
      assertEquals("Routine 0", repository.routineById("routine-0")?.name)
    }
}
