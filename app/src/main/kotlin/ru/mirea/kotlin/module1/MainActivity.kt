package ru.mirea.kotlin.module1

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Color(0xFF125B61),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC5EFEA),
                onPrimaryContainer = Color(0xFF07373B),
                surface = Color(0xFFF7FAF9),
                surfaceVariant = Color(0xFFE7EEEC),
            )) { StudyPlanScreen() }
        }
    }
}

// Saveable получает обычную строку в Bundle, а не Android-зависимый тип модели.
private val StudyListSaver = Saver<List<StudyTask>, String>(
    save = { tasks -> JSONArray().apply {
        tasks.forEach { task ->
            put(JSONObject()
                .put("id", task.id)
                .put("title", task.title)
                .put("minutes", task.minutes)
                .put("priority", task.priority.name)
                .put("note", task.note ?: JSONObject.NULL)
                .put("completed", task.completed))
        }
    }.toString() },
    restore = { value -> JSONArray(value).let { array ->
        (0 until array.length()).map { position -> array.getJSONObject(position).let { record ->
            StudyTask(record.getInt("id"), record.getString("title"), record.getInt("minutes"),
                Priority.valueOf(record.getString("priority")),
                if (record.isNull("note")) null else record.getString("note"),
                record.getBoolean("completed"))
        } }
    } },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyPlanScreen() {
    var tasks by rememberSaveable(stateSaver = StudyListSaver) { mutableStateOf(demoTasks()) }
    var filterName by rememberSaveable { mutableStateOf(TaskFilter.ALL.name) }
    var addExpanded by rememberSaveable { mutableStateOf(false) }
    var title by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var highPriority by rememberSaveable { mutableStateOf(false) }
    var showValidation by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val currentFilter = TaskFilter.valueOf(filterName)
    val draft = draftTask((tasks.maxOfOrNull(StudyTask::id) ?: 0) + 1, title, minutes, note,
        if (highPriority) Priority.HIGH else Priority.NORMAL)
    val errors = if (showValidation) draft as? TaskDraft.Invalid else null
    val view = visibleTasks(tasks, currentFilter)

    Scaffold(
        topBar = { TopAppBar(
            title = { Text("Учебный план", fontWeight = FontWeight.SemiBold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
        ) },
    ) { inset ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inset).imePadding()
                .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("KOTLIN · МОДУЛЬ 1", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge)
            Overview(totals(tasks))
            Button(
                onClick = { addExpanded = !addExpanded; if (!addExpanded) focus.clearFocus() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (addExpanded) "Свернуть форму" else "Новая задача") }
            if (addExpanded) {
                Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Добавление задачи", style = MaterialTheme.typography.titleMedium)
                        OutlinedTextField(
                            value = title, onValueChange = { title = it },
                            modifier = Modifier.fillMaxWidth().testTag("task-title"), label = { Text("Название") }, singleLine = true,
                            isError = errors?.titleError != null,
                            supportingText = { errors?.titleError?.let { Text(it) } },
                        )
                        OutlinedTextField(
                            value = minutes, onValueChange = { minutes = it },
                            modifier = Modifier.fillMaxWidth().testTag("task-minutes"), label = { Text("Минуты") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            isError = errors?.minutesError != null,
                            supportingText = { errors?.minutesError?.let { Text(it) } },
                        )
                        OutlinedTextField(
                            value = note, onValueChange = { note = it },
                            modifier = Modifier.fillMaxWidth(), label = { Text("Заметка (необязательно)") },
                            maxLines = 2,
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically) {
                            Text("Высокий приоритет")
                            Switch(checked = highPriority, onCheckedChange = { highPriority = it },
                                modifier = Modifier.semantics { contentDescription = "Переключить приоритет" })
                        }
                        Button(onClick = {
                            focus.clearFocus()
                            when (draft) {
                                is TaskDraft.Invalid -> showValidation = true
                                is TaskDraft.Accepted -> {
                                    tasks = tasks + draft.task
                                    title = ""; minutes = ""; note = ""; highPriority = false
                                    showValidation = false; addExpanded = false
                                    filterName = TaskFilter.ALL.name
                                }
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("Добавить") }
                    }
                }
            }

            Text("Задачи", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskFilter.entries.forEach { option ->
                    FilterChip(selected = option == currentFilter, onClick = { filterName = option.name },
                        label = { Text(option.title) })
                }
            }
            if (view.isEmpty()) Text("В этом списке пока нет задач")
            view.forEach { task ->
                key(task.id) { TaskRow(task) { tasks = toggleTask(tasks, task.id) } }
            }
        }
    }
}

@Composable
private fun Overview(data: PlanTotals) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Прогресс", style = MaterialTheme.typography.labelLarge)
            Text("Выполнено ${data.finished} из ${data.count}", style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(
                progress = { data.percent / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("План: ${data.minutes} мин · Осталось: ${data.remainingMinutes} мин",
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TaskRow(task: StudyTask, onToggle: () -> Unit) {
    ElevatedCard(colors = CardDefaults.elevatedCardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = task.completed, onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = "Статус: ${task.title}" })
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text("${task.minutes} мин · ${task.priority.title} приоритет",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                task.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
