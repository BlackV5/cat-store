package com.blackv5.catstore.data

import com.blackv5.catstore.domain.TrackedApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class LibraryFile(
    val schema: Int = 1,
    val apps: List<TrackedApp> = emptyList(),
)

class LibraryStore(
    private val file: File,
    private val json: Json,
) {
    private val mutex = Mutex()
    private val _apps = MutableStateFlow<List<TrackedApp>>(emptyList())
    val apps: StateFlow<List<TrackedApp>> = _apps.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = readFile()
            _apps.value = loaded.apps.distinctBy { it.packageName }
        }
    }

    suspend fun upsert(app: TrackedApp) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _apps.value.toMutableList()
            val index = current.indexOfFirst { it.packageName == app.packageName }
            if (index >= 0) current[index] = app else current += app
            persist(current)
        }
    }

    suspend fun update(packageName: String, transform: (TrackedApp) -> TrackedApp) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = _apps.value.toMutableList()
            val index = current.indexOfFirst { it.packageName == packageName }
            if (index >= 0) {
                current[index] = transform(current[index])
                persist(current)
            }
        }
    }

    suspend fun remove(packageName: String) = withContext(Dispatchers.IO) {
        mutex.withLock {
            persist(_apps.value.filterNot { it.packageName == packageName })
        }
    }

    /** 批量移除：一次写盘，避免逐个 remove 触发多次 JSON 序列化与列表闪烁。 */
    suspend fun removeAll(packageNames: Collection<String>): Int = withContext(Dispatchers.IO) {
        if (packageNames.isEmpty()) return@withContext 0
        mutex.withLock {
            val targets = packageNames.toSet()
            val kept = _apps.value.filterNot { it.packageName in targets }
            val removed = _apps.value.size - kept.size
            if (removed > 0) persist(kept)
            removed
        }
    }

    suspend fun addMissing(apps: List<TrackedApp>): Int = withContext(Dispatchers.IO) {
        mutex.withLock {
            val existing = _apps.value.associateBy { it.packageName }.toMutableMap()
            var added = 0
            apps.forEach { app ->
                if (app.packageName !in existing) {
                    existing[app.packageName] = app
                    added++
                }
            }
            if (added > 0) persist(existing.values.toList())
            added
        }
    }

    suspend fun replaceAll(apps: List<TrackedApp>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            persist(apps.distinctBy { it.packageName })
        }
    }

    private fun readFile(): LibraryFile {
        if (!file.exists()) return LibraryFile()
        return try {
            json.decodeFromString<LibraryFile>(file.readText())
        } catch (e: Exception) {
            val broken = File(file.parentFile, "${file.name}.broken")
            runCatching {
                if (broken.exists()) broken.delete()
                file.renameTo(broken)
            }
            LibraryFile()
        }
    }

    private fun persist(list: List<TrackedApp>) {
        val sorted = list.sortedBy { it.displayName.lowercase() }
        _apps.value = sorted
        runCatching {
            AtomicFiles.write(file, json.encodeToString(LibraryFile.serializer(), LibraryFile(apps = sorted)))
        }
    }
}
