package com.blackv5.catstore.data

import com.blackv5.catstore.domain.AppSettings
import com.blackv5.catstore.domain.DefaultMirrors
import com.blackv5.catstore.domain.MirrorSetting
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File

class SettingsStore(
    private val file: File,
    private val json: Json,
) {
    private val mutex = Mutex()
    private val _settings = MutableStateFlow(AppSettings(mirrors = DefaultMirrors.list))
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings get() = _settings.value

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = if (file.exists()) {
                runCatching { json.decodeFromString<AppSettings>(file.readText()) }.getOrNull()
            } else {
                null
            }
            val normalized = (loaded ?: AppSettings()).let { settings ->
                // Presets are owned by the app: drop retired ones, keep the user's enable state for
                // the ones that survived, and append everything the user added by hand.
                val kept = settings.mirrors.filterNot { it.id in DefaultMirrors.legacyIds }
                val storedById = kept.associateBy { it.id }
                val presets = DefaultMirrors.list.map { preset -> storedById[preset.id] ?: preset }
                val custom = kept.filterNot { it.id in DefaultMirrors.presetIds }
                settings.copy(mirrors = presets + custom)
            }
            _settings.value = normalized
        }
    }

    suspend fun setIncludePrerelease(enabled: Boolean) = update { it.copy(includePrerelease = enabled) }

    suspend fun setAutoCheckOnLaunch(enabled: Boolean) = update { it.copy(autoCheckOnLaunch = enabled) }

    suspend fun setMirrorEnabled(id: String, enabled: Boolean) = update { current ->
        current.copy(mirrors = current.mirrors.map { if (it.id == id) it.copy(enabled = enabled) else it })
    }

    suspend fun upsertMirror(mirror: MirrorSetting) = update { current ->
        val existing = current.mirrors.indexOfFirst { it.id == mirror.id }
        val mirrors = current.mirrors.toMutableList()
        if (existing >= 0) mirrors[existing] = mirror else mirrors += mirror
        current.copy(mirrors = mirrors)
    }

    suspend fun deleteMirror(id: String) = update { current ->
        current.copy(mirrors = current.mirrors.filterNot { it.id == id })
    }

    suspend fun moveMirror(id: String, delta: Int) = update { current ->
        val mirrors = current.mirrors.toMutableList()
        val index = mirrors.indexOfFirst { it.id == id }
        if (index < 0) return@update current
        val target = (index + delta).coerceIn(0, mirrors.lastIndex)
        if (target == index) return@update current
        val item = mirrors.removeAt(index)
        mirrors.add(target, item)
        current.copy(mirrors = mirrors)
    }

    private suspend fun update(transform: (AppSettings) -> AppSettings) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val next = transform(_settings.value)
            _settings.value = next
            runCatching {
                AtomicFiles.write(file, json.encodeToString(AppSettings.serializer(), next))
            }
        }
    }
}
