package ru.mirea.kotlin.module1

import org.junit.Assert.*
import org.junit.Test

class StudyPlanTest {
    @Test fun normalizesWhitespaceAndUsesNullableNote() {
        val result = draftTask(7, "  Повторить Kotlin  ", " 15 ", "  ", Priority.HIGH) as TaskDraft.Accepted
        assertEquals(StudyTask(7, "Повторить Kotlin", 15, Priority.HIGH, null), result.task)
    }

    @Test fun acceptsBothDurationBoundaries() {
        assertTrue(draftTask(1, "Минимум", "1", "", Priority.NORMAL) is TaskDraft.Accepted)
        assertTrue(draftTask(2, "Максимум", "240", "", Priority.NORMAL) is TaskDraft.Accepted)
    }

    @Test fun rejectsNonNumberAndOutsideDurationBoundaries() {
        for (invalid in listOf("0", "241", "a", "", "2.5", "999999999999")) {
            val result = draftTask(7, "Название", invalid, "", Priority.NORMAL) as TaskDraft.Invalid
            assertNotNull(invalid, result.minutesError)
            assertNull(result.titleError)
        }
    }

    @Test fun rejectsEmptyOrLongTitle() {
        for (invalid in listOf("   ", "a".repeat(61))) {
            val result = draftTask(7, invalid, "10", "", Priority.NORMAL) as TaskDraft.Invalid
            assertNotNull(result.titleError)
        }
    }

    @Test fun togglesOnlyRequestedTaskUsingCopy() {
        val original = demoTasks()
        val updated = toggleTask(original, 2)
        assertFalse(original[1].completed)
        assertEquals(original[1].copy(completed = true), updated[1])
        assertEquals(original[0], updated[0])
        assertEquals(original, toggleTask(updated, 2))
    }

    @Test fun filtersAndSortsByPriorityThenId() {
        val result = demoTasks() + StudyTask(4, "Готовая важная", 5, Priority.HIGH, null, true)
        assertEquals(listOf(1, 4, 2, 3), visibleTasks(result, TaskFilter.ALL).map { it.id })
        assertEquals(listOf(1, 2), visibleTasks(result, TaskFilter.OPEN).map { it.id })
        assertEquals(listOf(4, 3), visibleTasks(result, TaskFilter.DONE).map { it.id })
    }

    @Test fun computesTotalsAcrossAllTasks() {
        val result = totals(demoTasks())
        assertEquals(PlanTotals(3, 1, 65, 50), result)
        assertEquals(33, result.percent)
    }

    @Test fun emptyPlanDoesNotDivideByZero() {
        assertEquals(PlanTotals(0, 0, 0, 0), totals(emptyList()))
        assertEquals(0, totals(emptyList()).percent)
    }
}
