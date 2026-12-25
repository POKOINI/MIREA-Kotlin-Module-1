package ru.mirea.kotlin.module1

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.zip.CRC32

// Ограничение относится к снимку всего плана, а не только одной записи.
const val MAX_STORAGE_BYTES = 400_000

data class PlanSnapshot(val tasks: List<StudyTask>, val filter: TaskFilter) {
    fun nextTaskId(): Int? {
        val maximum = tasks.maxOfOrNull(StudyTask::id) ?: 0
        return if (tasks.size < MAX_TASKS && maximum in 0 until Int.MAX_VALUE - 1) maximum + 1 else null
    }
}

/**
 * Простой версионированный локальный снимок без Android-зависимостей.
 * CRC32 обнаруживает случайное повреждение, но не служит криптографической защитой.
 */
object PlanCodec {
    private const val MAGIC = 0x4D315350 // M1SP
    private const val VERSION = 1

    private fun validate(snapshot: PlanSnapshot) {
        require(snapshot.tasks.size <= MAX_TASKS)
        require(snapshot.tasks.map { it.id }.toSet().size == snapshot.tasks.size)
        snapshot.tasks.forEach { task ->
            require(task.id in 1 until Int.MAX_VALUE)
            val draft = draftTask(task.id, task.title, task.minutes.toString(), task.note.orEmpty(), task.priority)
            require(draft is TaskDraft.Accepted && draft.task.copy(completed = task.completed) == task)
        }
    }

    private fun checksum(bytes: ByteArray, length: Int): Int =
        CRC32().apply { update(bytes, 0, length) }.value.toInt()

    fun encode(snapshot: PlanSnapshot): ByteArray {
        validate(snapshot)
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { output ->
            output.writeInt(MAGIC)
            output.writeInt(VERSION)
            output.writeUTF(snapshot.filter.name)
            output.writeInt(snapshot.tasks.size)
            snapshot.tasks.forEach { task ->
                output.writeInt(task.id)
                output.writeUTF(task.title)
                output.writeInt(task.minutes)
                output.writeUTF(task.priority.name)
                output.writeBoolean(task.note != null)
                task.note?.let(output::writeUTF)
                output.writeBoolean(task.completed)
            }
            val payload = buffer.toByteArray()
            output.writeInt(checksum(payload, payload.size))
        }
        return buffer.toByteArray().also { require(it.size <= MAX_STORAGE_BYTES) }
    }

    private fun readFlag(input: DataInputStream): Boolean = when (input.readUnsignedByte()) {
        0 -> false
        1 -> true
        else -> throw IllegalArgumentException("Invalid flag")
    }

    fun decode(bytes: ByteArray): PlanSnapshot {
        try {
            require(bytes.size in 16..MAX_STORAGE_BYTES)
            val payloadSize = bytes.size - 4
            val stored = DataInputStream(ByteArrayInputStream(bytes, payloadSize, 4)).readInt()
            require(checksum(bytes, payloadSize) == stored)
            val snapshot = DataInputStream(ByteArrayInputStream(bytes, 0, payloadSize)).use { input ->
                require(input.readInt() == MAGIC && input.readInt() == VERSION)
                val filter = TaskFilter.valueOf(input.readUTF())
                val count = input.readInt()
                require(count in 0..MAX_TASKS)
                val tasks = List(count) {
                    StudyTask(
                        id = input.readInt(),
                        title = input.readUTF(),
                        minutes = input.readInt(),
                        priority = Priority.valueOf(input.readUTF()),
                        note = if (readFlag(input)) input.readUTF() else null,
                        completed = readFlag(input),
                    )
                }
                require(input.read() == -1)
                PlanSnapshot(tasks, filter)
            }
            validate(snapshot)
            // Каноническая форма исключает неоднозначные флаги и кодировки.
            require(encode(snapshot).contentEquals(bytes))
            return snapshot
        } catch (_: IOException) {
            throw IllegalArgumentException("Некорректный снимок учебного плана")
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Некорректный снимок учебного плана")
        }
    }
}

interface PlanStorage {
    fun read(): ByteArray?
    fun write(value: ByteArray)
    // Реализация Android использует общий монитор для всех экземпляров.
    fun <T> transaction(operation: () -> T): T = synchronized(this, operation)
}

class PlanConflictException : IllegalStateException("Plan changed before save")

enum class RecoveryOutcome { COMMITTED, NOT_COMMITTED, CHANGED_ELSEWHERE }

data class PendingPlanChange(val before: PlanSnapshot, val candidate: PlanSnapshot, val clearForm: Boolean) {
    fun reconcile(actual: PlanSnapshot): RecoveryOutcome = when (actual) {
        candidate -> RecoveryOutcome.COMMITTED
        before -> RecoveryOutcome.NOT_COMMITTED
        else -> RecoveryOutcome.CHANGED_ELSEWHERE
    }
}

/** Отсутствие файла и повреждение — разные состояния; только первое даёт демо. */
class PlanRepository(private val storage: PlanStorage) {
    private fun readCurrent(): PlanSnapshot = storage.read()?.let(PlanCodec::decode)
        ?: PlanSnapshot(demoTasks(), TaskFilter.ALL)

    fun load(): PlanSnapshot = storage.transaction { readCurrent() }

    // Сравнение и запись выполняются внутри одной транзакции. Старый экран,
    // сохранивший другую версию плана, не перезаписывает её незаметно.
    fun save(expected: PlanSnapshot, snapshot: PlanSnapshot) {
        val encoded = PlanCodec.encode(snapshot)
        storage.transaction {
            if (readCurrent() != expected) throw PlanConflictException()
            storage.write(encoded)
        }
    }
}
