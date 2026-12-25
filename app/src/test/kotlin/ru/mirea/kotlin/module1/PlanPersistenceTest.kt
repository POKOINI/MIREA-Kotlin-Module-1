package ru.mirea.kotlin.module1

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class PlanPersistenceTest {
    private class MemoryStorage(var bytes: ByteArray? = null) : PlanStorage {
        var failWrite = false
        var writes = 0
        override fun read(): ByteArray? = bytes?.copyOf()
        override fun write(value: ByteArray) {
            if (failWrite) throw IOException("synthetic write failure")
            bytes = value.copyOf()
            writes++
        }
    }

    @Test fun missingStorageUsesDemoWithoutWriting() {
        val storage = MemoryStorage()
        assertEquals(PlanSnapshot(demoTasks(), TaskFilter.ALL), PlanRepository(storage).load())
        assertEquals(0, storage.writes)
    }

    @Test fun roundTripPreservesAllFieldsRussianUnicodeAndFilter() {
        val snapshot = PlanSnapshot(
            listOf(StudyTask(7, "Кotlin 🎓", 240, Priority.HIGH, "Строка\nпроверки", true),
                StudyTask(8, "Минимум", 1, Priority.NORMAL, null)), TaskFilter.DONE)
        val bytes = PlanCodec.encode(snapshot)
        assertEquals(snapshot, PlanCodec.decode(bytes))
        assertArrayEquals(bytes, PlanCodec.encode(PlanCodec.decode(bytes)))
    }

    @Test fun emptyPlanRoundTripKeepsMeaningfulEmptyState() {
        val snapshot = PlanSnapshot(emptyList(), TaskFilter.OPEN)
        assertEquals(snapshot, PlanCodec.decode(PlanCodec.encode(snapshot)))
    }

    @Test fun damagedTruncatedAndTrailingPayloadsRefused() {
        val bytes = PlanCodec.encode(PlanSnapshot(demoTasks(), TaskFilter.OPEN))
        val damaged = bytes.copyOf().apply { this[10] = (this[10].toInt() xor 1).toByte() }
        for (invalid in listOf(damaged, bytes.copyOf(bytes.size - 1), bytes + byteArrayOf(0), ByteArray(MAX_STORAGE_BYTES + 1))) {
            assertThrows(IllegalArgumentException::class.java) { PlanCodec.decode(invalid) }
        }
    }

    @Test fun validChecksumDoesNotAuthorizeUnknownVersionOrDuplicateRecords() {
        // Создаём неправильный, но корректно хэшированный снимок независимо от encoder.
        fun packet(version: Int, ids: List<Int>, flag: Int = 0): ByteArray {
            val stream = java.io.ByteArrayOutputStream()
            java.io.DataOutputStream(stream).use { out ->
                out.writeInt(0x4D315350)
                out.writeInt(version)
                out.writeUTF("ALL")
                out.writeInt(ids.size)
                ids.forEach { id ->
                    out.writeInt(id)
                    out.writeUTF("Задача")
                    out.writeInt(15)
                    out.writeUTF("NORMAL")
                    out.writeByte(flag)
                    out.writeByte(0)
                }
                val bytes = stream.toByteArray()
                val crc = java.util.zip.CRC32().apply { update(bytes) }.value.toInt()
                out.writeInt(crc)
            }
            return stream.toByteArray()
        }
        assertEquals(1, PlanCodec.decode(packet(1, listOf(1))).tasks.single().id)
        for (invalid in listOf(packet(2, listOf(1)), packet(1, listOf(1, 1)), packet(1, listOf(1), 2))) {
            assertThrows(IllegalArgumentException::class.java) { PlanCodec.decode(invalid) }
        }
    }

    @Test fun maxPlanWithThreeByteCharactersRemainsWithinPersistentBudget() {
        val tasks = (1..MAX_TASKS).map { id ->
            StudyTask(id, "学".repeat(60), 240, Priority.HIGH, "学".repeat(MAX_NOTE_LENGTH))
        }
        val snapshot = PlanSnapshot(tasks, TaskFilter.ALL)
        val encoded = PlanCodec.encode(snapshot)
        assertTrue(encoded.size <= MAX_STORAGE_BYTES)
        assertEquals(snapshot, PlanCodec.decode(encoded))
        assertEquals(MAX_TASKS * 240, totals(tasks).minutes)
    }

    @Test fun invalidModelCannotBeWritten() {
        val seed = demoTasks().first()
        for (tasks in listOf(listOf(seed, seed), listOf(seed.copy(id = 0)), listOf(seed.copy(id = Int.MAX_VALUE)),
            listOf(seed.copy(minutes = 241)), listOf(seed.copy(title = " ")), listOf(seed.copy(note = "a".repeat(MAX_NOTE_LENGTH + 1))),
            (1..MAX_TASKS + 1).map { seed.copy(id = it) })) {
            assertThrows(IllegalArgumentException::class.java) { PlanCodec.encode(PlanSnapshot(tasks, TaskFilter.ALL)) }
        }
    }

    @Test fun savedSnapshotLoadedByFreshRepositoryAndNoImplicitWrite() {
        val storage = MemoryStorage()
        val before = PlanRepository(storage).load()
        val changed = before.copy(tasks = toggleTask(before.tasks, 1), filter = TaskFilter.DONE)
        PlanRepository(storage).save(before, changed)
        assertEquals(changed, PlanRepository(storage).load())
        assertEquals(1, storage.writes)
    }

    @Test fun corruptStorageDoesNotOverwriteWithDemo() {
        val original = byteArrayOf(1,2,3)
        val storage = MemoryStorage(original.copyOf())
        assertThrows(IllegalArgumentException::class.java) { PlanRepository(storage).load() }
        assertArrayEquals(original, storage.bytes)
        assertEquals(0, storage.writes)
    }

    @Test fun staleExpectedSnapshotCannotOverwriteNewerPlan() {
        val storage = MemoryStorage()
        val first = PlanRepository(storage)
        val second = PlanRepository(storage)
        val before = first.load()
        val changed = before.copy(filter = TaskFilter.OPEN)
        first.save(before, changed)
        val staleCandidate = before.copy(tasks = toggleTask(before.tasks, 1))
        assertThrows(PlanConflictException::class.java) { second.save(before, staleCandidate) }
        assertEquals(changed, second.load())
        assertEquals(1, storage.writes)
    }

    @Test fun recoveryDistinguishesConfirmedFailedAndOtherSnapshotWithoutDuplicateDraft() {
        val before = PlanSnapshot(demoTasks(), TaskFilter.ALL)
        val candidate = before.copy(tasks = before.tasks + StudyTask(4, "Новая", 10, Priority.NORMAL, null))
        val pending = PendingPlanChange(before, candidate, clearForm = true)
        assertEquals(RecoveryOutcome.COMMITTED, pending.reconcile(candidate))
        assertEquals(RecoveryOutcome.NOT_COMMITTED, pending.reconcile(before))
        assertEquals(RecoveryOutcome.CHANGED_ELSEWHERE, pending.reconcile(before.copy(filter = TaskFilter.DONE)))
    }

    @Test fun failedWritePropagatesAndPreviousSnapshotRemains() {
        val storage = MemoryStorage()
        val repository = PlanRepository(storage)
        val before = repository.load()
        repository.save(before, before)
        storage.failWrite = true
        assertThrows(IOException::class.java) { repository.save(before, before.copy(filter = TaskFilter.DONE)) }
        assertEquals(before, repository.load())
        assertEquals(1, storage.writes)
    }

    @Test fun combinedLimitsAndIdGenerationAreSafe() {
        val seed = demoTasks().first()
        val full = PlanSnapshot((1..MAX_TASKS).map { seed.copy(id = it) }, TaskFilter.ALL)
        assertNull(full.nextTaskId())
        assertNull(PlanSnapshot(listOf(seed.copy(id = Int.MAX_VALUE - 1)), TaskFilter.OPEN).nextTaskId())
        assertEquals(1, PlanSnapshot(emptyList(), TaskFilter.ALL).nextTaskId())
        assertEquals(10, PlanSnapshot(listOf(seed.copy(id = 9), seed.copy(id = 2)), TaskFilter.ALL).nextTaskId())
    }

    @Test fun noteBoundaryAndSimultaneousValidation() {
        assertTrue(draftTask(1, "Название", "1", "x".repeat(MAX_NOTE_LENGTH), Priority.NORMAL) is TaskDraft.Accepted)
        val invalid = draftTask(1, "", "0", "x".repeat(MAX_NOTE_LENGTH + 1), Priority.NORMAL) as TaskDraft.Invalid
        assertNotNull(invalid.titleError)
        assertNotNull(invalid.minutesError)
        assertNotNull(invalid.noteError)
    }
}
