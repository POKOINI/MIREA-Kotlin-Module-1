package ru.mirea.kotlin.module1

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = ViewModelProvider(this)[StudyPlanViewModel::class.java]
        setContent { StudyPlanTheme { StudyPlanScreen(model) } }
    }
}

private val LightPalette = lightColorScheme(
    primary = Color(0xFF125B61), onPrimary = Color.White,
    primaryContainer = Color(0xFFC5EFEA), onPrimaryContainer = Color(0xFF07373B),
    secondary = Color(0xFF435F5F), onSecondary = Color.White,
    secondaryContainer = Color(0xFFD8EAE7), onSecondaryContainer = Color(0xFF173B39),
    background = Color(0xFFF7FAF9), onBackground = Color(0xFF172321),
    surface = Color(0xFFF7FAF9), onSurface = Color(0xFF172321),
    surfaceVariant = Color(0xFFE0EAE7), onSurfaceVariant = Color(0xFF41524F),
    outline = Color(0xFF6D807A), outlineVariant = Color(0xFFC0D0CB),
)
private val DarkPalette = darkColorScheme(
    primary = Color(0xFF8DD6D0), onPrimary = Color(0xFF003737),
    primaryContainer = Color(0xFF184D4C), onPrimaryContainer = Color(0xFFC5EFEA),
    secondary = Color(0xFFB4CCC7), onSecondary = Color(0xFF213632),
    secondaryContainer = Color(0xFF344C48), onSecondaryContainer = Color(0xFFD8EAE7),
    background = Color(0xFF101B19), onBackground = Color(0xFFDFEAE6),
    surface = Color(0xFF101B19), onSurface = Color(0xFFDFEAE6),
    surfaceVariant = Color(0xFF243633), onSurfaceVariant = Color(0xFFBDCEC8),
    outline = Color(0xFF8DA49C), outlineVariant = Color(0xFF42564F),
)

@Composable
private fun StudyPlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkPalette else LightPalette, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudyPlanScreen(model: StudyPlanViewModel) {
    val snapshot = model.snapshot
    val enabled = model.editable
    val form = model.form
    val canAdd = snapshot?.nextTaskId() != null
    val errors = if (model.showValidation) form.draft(snapshot?.nextTaskId() ?: 1) as? TaskDraft.Invalid else null
    val visible = remember(snapshot) { snapshot?.let { visibleTasks(it.tasks, it.filter) }.orEmpty() }
    val overview = remember(snapshot?.tasks) { snapshot?.tasks?.let(::totals) }
    val focus = LocalFocusManager.current

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Учебный план", fontWeight = FontWeight.SemiBold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { inset ->
        Box(Modifier.fillMaxSize().padding(inset).imePadding(), contentAlignment = Alignment.TopCenter) {
            // Одна прокручиваемая область; большие списки не создают все карточки сразу.
            LazyColumn(
                modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight().testTag("study-list"),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(key = "caption", contentType = "caption") {
                    Text("KOTLIN · МОДУЛЬ 1", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge)
                }
                if (overview != null) {
                    item(key = "overview", contentType = "overview") { Overview(overview) }
                }
                if (model.busy) {
                    item(key = "busy", contentType = "status") {
                        Text(if (snapshot == null) "Чтение учебного плана…" else "Сохранение или чтение плана…",
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium)
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                }
                if (!model.busy) model.notice?.let { message ->
                    item(key = "notice", contentType = "status") {
                        Text(message, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                model.problem?.let { message ->
                    item(key = "problem", contentType = "status") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(message, color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
                                OutlinedButton(onClick = model::reload, enabled = !model.busy, modifier = Modifier.fillMaxWidth()) {
                                    Text("Перечитать план")
                                }
                            }
                        }
                    }
                }
                if (snapshot != null) {
                    item(key = "add-action", contentType = "action") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { model.toggleForm(); if (!model.expanded) focus.clearFocus() },
                                enabled = enabled && (canAdd || model.expanded),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) { Text(if (model.expanded) "Свернуть форму" else "Новая задача") }
                            if (!canAdd) {
                                Text("Достигнут лимит плана: $MAX_TASKS задач или исчерпан диапазон идентификаторов.",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (model.expanded) {
                        item(key = "form", contentType = "form") {
                            TaskEditor(form, errors, enabled && canAdd, onChange = model::editForm,
                                onSubmit = { focus.clearFocus(); model.submit() })
                        }
                    }
                    item(key = "filters", contentType = "filters") {
                        Filters(snapshot, enabled, model::selectFilter)
                    }
                    if (visible.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("В этом списке пока нет задач", style = MaterialTheme.typography.titleMedium)
                                    Text("Выберите другой фильтр или добавьте задачу.",
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    items(visible, key = { "task-${it.id}" }, contentType = { "task" }) { task ->
                        TaskRow(task, enabled) { model.toggle(task.id) }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(snapshot: PlanSnapshot, enabled: Boolean, onFilter: (TaskFilter) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Задачи", modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        // FlowRow переносит фильтры на следующую строку при узком экране или крупном шрифте.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TaskFilter.entries.forEach { option ->
                FilterChip(selected = option == snapshot.filter, enabled = enabled,
                    onClick = { onFilter(option) }, label = { Text(option.title) })
            }
        }
    }
}

@Composable
private fun TaskEditor(form: PlanForm, errors: TaskDraft.Invalid?, enabled: Boolean,
                       onChange: (PlanForm) -> Unit, onSubmit: () -> Unit) {
    val focus = LocalFocusManager.current
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Добавление задачи", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = form.title, onValueChange = { onChange(form.copy(title = it.take(1024))) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("task-title"), label = { Text("Название") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) }),
                isError = errors?.titleError != null,
                supportingText = { Text(errors?.titleError ?: "До 60 символов") },
            )
            OutlinedTextField(
                value = form.minutes, onValueChange = { onChange(form.copy(minutes = it.take(32))) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("task-minutes"), label = { Text("Минуты") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) }),
                isError = errors?.minutesError != null,
                supportingText = { Text(errors?.minutesError ?: "От 1 до 240 минут") },
            )
            OutlinedTextField(
                value = form.note, onValueChange = { onChange(form.copy(note = it.take(4096))) }, enabled = enabled,
                modifier = Modifier.fillMaxWidth().testTag("task-note"), label = { Text("Заметка (необязательно)") },
                maxLines = 4,
                isError = errors?.noteError != null,
                supportingText = { Text(errors?.noteError ?: "${form.note.trim().length}/$MAX_NOTE_LENGTH") },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("Высокий приоритет", modifier = Modifier.weight(1f))
                Switch(checked = form.high, enabled = enabled, onCheckedChange = { onChange(form.copy(high = it)) },
                    modifier = Modifier.semantics { contentDescription = "Переключить приоритет" })
            }
            Button(onClick = onSubmit, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Добавить")
            }
        }
    }
}

@Composable
private fun Overview(data: PlanTotals) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Прогресс", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.labelLarge)
            Text("Выполнено ${data.finished} из ${data.count}", style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold)
            LinearProgressIndicator(progress = { data.percent / 100f }, modifier = Modifier.fillMaxWidth())
            Text("${data.percent}% задач", style = MaterialTheme.typography.labelLarge)
            HorizontalDivider(color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.18f))
            Text("План: ${data.minutes} мин · Осталось: ${data.remainingMinutes} мин", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun TaskRow(task: StudyTask, enabled: Boolean, onToggle: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth(), colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
            Checkbox(checked = task.completed, enabled = enabled, onCheckedChange = { onToggle() },
                modifier = Modifier.semantics { contentDescription = "Статус: ${task.title}" })
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${task.minutes} мин · ${task.priority.title} приоритет",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(if (task.completed) "Выполнено" else "Открыта",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                task.note?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}
