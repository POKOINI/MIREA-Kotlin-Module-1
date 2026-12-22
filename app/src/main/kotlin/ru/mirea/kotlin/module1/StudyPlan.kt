package ru.mirea.kotlin.module1

enum class Priority(val title: String, val rank: Int) {
    NORMAL("Обычный", 0), HIGH("Высокий", 1)
}

enum class TaskFilter(val title: String) {
    ALL("Все"), OPEN("Открытые"), DONE("Готовые")
}

data class StudyTask(
    val id: Int,
    val title: String,
    val minutes: Int,
    val priority: Priority,
    val note: String?,
    val completed: Boolean = false,
)

sealed interface TaskDraft {
    data class Accepted(val task: StudyTask) : TaskDraft
    data class Invalid(val titleError: String?, val minutesError: String?) : TaskDraft
}

fun draftTask(id: Int, title: String, minutes: String, note: String, priority: Priority): TaskDraft {
    val titleClean = title.trim()
    val duration = minutes.trim().toIntOrNull()
    val titleError = when {
        titleClean.isEmpty() -> "Введите название"
        titleClean.length > 60 -> "Название не длиннее 60 символов"
        else -> null
    }
    val minutesError = if (duration == null || duration !in 1..240) "Укажите число от 1 до 240" else null
    if (titleError != null || minutesError != null) return TaskDraft.Invalid(titleError, minutesError)
    return TaskDraft.Accepted(StudyTask(id, titleClean, requireNotNull(duration), priority, note.trim().ifEmpty { null }))
}

fun toggleTask(tasks: List<StudyTask>, id: Int): List<StudyTask> =
    tasks.map { if (it.id == id) it.copy(completed = !it.completed) else it }

fun visibleTasks(tasks: List<StudyTask>, filter: TaskFilter): List<StudyTask> =
    tasks.asSequence().filter {
        when (filter) {
            TaskFilter.ALL -> true
            TaskFilter.OPEN -> !it.completed
            TaskFilter.DONE -> it.completed
        }
    }.sortedWith(compareByDescending<StudyTask> { it.priority.rank }.thenBy { it.id }).toList()

data class PlanTotals(val count: Int, val finished: Int, val minutes: Int, val remainingMinutes: Int) {
    val percent: Int get() = if (count == 0) 0 else finished * 100 / count
}

fun totals(tasks: List<StudyTask>): PlanTotals = PlanTotals(
    count = tasks.size,
    finished = tasks.count { it.completed },
    minutes = tasks.sumOf(StudyTask::minutes),
    remainingMinutes = tasks.filterNot(StudyTask::completed).sumOf(StudyTask::minutes),
)

fun demoTasks() = listOf(
    StudyTask(1, "Повторить nullable-типы", 20, Priority.HIGH, "Проверить ?: и ?. на примерах"),
    StudyTask(2, "Разобрать коллекции", 30, Priority.NORMAL, null),
    StudyTask(3, "Прочитать вводную лекцию", 15, Priority.NORMAL, null, completed = true),
)
