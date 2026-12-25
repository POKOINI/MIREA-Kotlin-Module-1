package ru.mirea.kotlin.module1

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AndroidPlanStorageTest {
    @Test fun actualPrivateAtomicFileCanBeReadByFreshRepository() {
        val folder = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("m1-plan-test-", ".bin", folder)
        try {
            assertTrue(file.delete())
            val before = PlanRepository(AndroidPlanStorage(file)).load()
            val after = before.copy(tasks = toggleTask(before.tasks, 1), filter = TaskFilter.DONE)
            PlanRepository(AndroidPlanStorage(file)).save(before, after)
            assertEquals(after, PlanRepository(AndroidPlanStorage(file)).load())
            assertArrayEquals(PlanCodec.encode(after), file.readBytes())
        } finally {
            android.util.AtomicFile(file).delete()
        }
    }

    @Test fun twoRepositoryWritersDoNotOverwriteNewerSnapshot() {
        val folder = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("m1-concurrent-test-", ".bin", folder)
        val workers = java.util.concurrent.Executors.newFixedThreadPool(2)
        try {
            assertTrue(file.delete())
            val before = PlanRepository(AndroidPlanStorage(file)).load()
            val changes = listOf(before.copy(filter = TaskFilter.OPEN), before.copy(filter = TaskFilter.DONE))
            val ready = java.util.concurrent.CountDownLatch(2)
            val go = java.util.concurrent.CountDownLatch(1)
            val results = changes.map { candidate ->
                workers.submit(java.util.concurrent.Callable {
                    val repository = PlanRepository(AndroidPlanStorage(file))
                    ready.countDown()
                    check(go.await(10, java.util.concurrent.TimeUnit.SECONDS))
                    try {
                        repository.save(before, candidate)
                        candidate
                    } catch (_: PlanConflictException) {
                        null
                    }
                })
            }
            assertTrue(ready.await(10, java.util.concurrent.TimeUnit.SECONDS))
            go.countDown()
            val winners = results.map { it.get(10, java.util.concurrent.TimeUnit.SECONDS) }.filterNotNull()
            assertEquals(1, winners.size)
            assertEquals(winners.single(), PlanRepository(AndroidPlanStorage(file)).load())
        } finally {
            workers.shutdownNow()
            workers.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)
            android.util.AtomicFile(file).delete()
        }
    }

    @Test fun corruptPrivateAtomicFileIsRefusedAndPreserved() {
        val folder = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        val file = File.createTempFile("m1-corrupt-test-", ".bin", folder)
        val marker = byteArrayOf(1, 2, 3, 4)
        try {
            file.writeBytes(marker)
            assertThrows(IllegalArgumentException::class.java) { PlanRepository(AndroidPlanStorage(file)).load() }
            assertArrayEquals(marker, file.readBytes())
        } finally {
            android.util.AtomicFile(file).delete()
        }
    }
}
