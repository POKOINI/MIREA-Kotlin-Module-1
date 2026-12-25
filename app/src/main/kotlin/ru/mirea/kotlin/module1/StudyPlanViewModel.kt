package ru.mirea.kotlin.module1

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class PlanForm(val title: String = "", val minutes: String = "", val note: String = "", val high: Boolean = false) {
    fun draft(id: Int) = draftTask(id, title, minutes, note, if (high) Priority.HIGH else Priority.NORMAL)
}

class StudyPlanViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = PlanRepository(AndroidPlanStorage(File(application.filesDir, "study-plan-v1.bin")))
    private var pending: PendingPlanChange? = null

    var snapshot by mutableStateOf<PlanSnapshot?>(null)
        private set
    var form by mutableStateOf(PlanForm())
        private set
    var expanded by mutableStateOf(false)
        private set
    var showValidation by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    val editable: Boolean get() = snapshot != null && !busy && problem == null

    init { reload() }

    // Вся работа с диском выполняется вне UI-потока. ViewModel переживает поворот экрана.
    fun reload() {
        if (busy) return
        busy = true
        problem = null
        notice = null
        viewModelScope.launch {
            try {
                val restored = withContext(Dispatchers.IO) { repository.load() }
                pending?.let { change ->
                    when (change.reconcile(restored)) {
                        RecoveryOutcome.COMMITTED -> {
                            if (change.clearForm) resetForm()
                            notice = "Предыдущая запись подтверждена."
                        }
                        RecoveryOutcome.NOT_COMMITTED -> notice = "Предыдущее изменение не сохранено."
                        RecoveryOutcome.CHANGED_ELSEWHERE -> notice = "Загружена актуальная версия плана. Черновик не добавлен."
                    }
                }
                snapshot = restored
                pending = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                problem = "Не удалось прочитать учебный план. Данные не перезаписывались."
            } finally {
                busy = false
            }
        }
    }

    fun toggleForm() {
        if (editable) expanded = !expanded
    }

    fun editForm(value: PlanForm) {
        if (editable) form = value
    }

    fun submit() {
        val current = snapshot ?: return
        if (!editable) return
        val id = current.nextTaskId() ?: return
        when (val draft = form.draft(id)) {
            is TaskDraft.Invalid -> showValidation = true
            is TaskDraft.Accepted -> persist(current.copy(tasks = current.tasks + draft.task, filter = TaskFilter.ALL), true)
        }
    }

    fun selectFilter(filter: TaskFilter) {
        val current = snapshot ?: return
        if (editable && current.filter != filter) persist(current.copy(filter = filter))
    }

    fun toggle(id: Int) {
        val current = snapshot ?: return
        if (editable && current.tasks.any { it.id == id }) {
            persist(current.copy(tasks = toggleTask(current.tasks, id)))
        }
    }

    private fun resetForm() {
        form = PlanForm()
        expanded = false
        showValidation = false
    }

    private fun persist(candidate: PlanSnapshot, clearForm: Boolean = false) {
        if (!editable) return
        val before = snapshot ?: return
        busy = true
        notice = null
        pending = PendingPlanChange(before, candidate, clearForm)
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { repository.save(before, candidate) }
                snapshot = candidate
                if (clearForm) resetForm()
                pending = null
                notice = "Сохранено на устройстве."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Не утверждаем, что запись не произошла: её состояние нужно
                // перечитать. До этого блокируем новые изменения и сохраняем черновик.
                problem = "Не удалось подтвердить сохранение. Перечитайте план перед новыми изменениями."
            } finally {
                busy = false
            }
        }
    }
}
