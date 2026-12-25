package ru.mirea.kotlin.module1

import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

/** Хранилище находится в приватном каталоге приложения; пути не вводятся пользователем. */
class AndroidPlanStorage(file: File) : PlanStorage {
    private val atomic = AtomicFile(file)

    private companion object {
        // AtomicFile обеспечивает замену файла, но не координирует разных
        // владельцев экземпляров. Все операции приложения сериализуются.
        val lock = Any()
    }

    override fun <T> transaction(operation: () -> T): T = synchronized(lock, operation)

    override fun read(): ByteArray? = transaction { readLocked() }

    private fun readLocked(): ByteArray? {
        val hadCandidate = atomic.baseFile.exists() || File(atomic.baseFile.path + ".bak").exists() ||
            File(atomic.baseFile.path + ".new").exists()
        val stream = try {
            atomic.openRead()
        } catch (error: FileNotFoundException) {
            // Отсутствующий файл является первым запуском; ошибка доступа — нет.
            val parent = atomic.baseFile.parentFile
            if (hadCandidate || atomic.baseFile.exists() || File(atomic.baseFile.path + ".bak").exists() ||
                parent == null || !parent.isDirectory || !parent.canRead() || !parent.canExecute()) throw error
            return null
        }
        return stream.use { input ->
            val bytes = input.readNBytesCompat(MAX_STORAGE_BYTES + 1)
            if (bytes.size > MAX_STORAGE_BYTES) throw IOException("Plan file exceeds limit")
            bytes
        }
    }

    override fun write(value: ByteArray) {
        transaction { writeLocked(value) }
    }

    private fun writeLocked(value: ByteArray) {
        require(value.size <= MAX_STORAGE_BYTES)
        val output = atomic.startWrite()
        try {
            output.write(value)
        } catch (error: IOException) {
            atomic.failWrite(output)
            throw error
        } catch (error: RuntimeException) {
            atomic.failWrite(output)
            throw error
        }
        atomic.finishWrite(output)
        // Подтверждаем запись фактическим повторным чтением, не только вызовом finishWrite.
        if (readLocked()?.contentEquals(value) != true) throw IOException("Plan verification failed")
    }
}

// InputStream.readNBytes появился позже минимальной версии Android.
// Простая ограниченная реализация совместима с API 23.
private fun java.io.InputStream.readNBytesCompat(limit: Int): ByteArray {
    val result = java.io.ByteArrayOutputStream()
    val block = ByteArray(4096)
    while (result.size() < limit) {
        val count = read(block, 0, minOf(block.size, limit - result.size()))
        if (count < 0) break
        if (count == 0) throw IOException("Plan read stalled")
        result.write(block, 0, count)
    }
    return result.toByteArray()
}
