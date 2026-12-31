package com.blackv5.catstore.data

import com.blackv5.catstore.domain.AppSettings
import com.blackv5.catstore.domain.CatColorStyle
import com.blackv5.catstore.domain.DEFAULT_PRIMARY_COLOR
import com.blackv5.catstore.domain.FOLLOW_SYSTEM_COLOR
import com.blackv5.catstore.domain.LiquidGlassMode
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.domain.DefaultMirrors
import com.blackv5.catstore.domain.MAX_DOWNLOAD_CONCURRENCY
import com.blackv5.catstore.domain.MIN_DOWNLOAD_CONCURRENCY
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.ThemeMode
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

    /**
     * 首帧同步读一次已落盘的设置。
     *
     * 主题是「第一帧就要对」的东西：等 [load] 的协程跑完再套深色，用户会先看到一帧浅色再跳黑。
     * 只读、不写盘、不做镜像规范化 —— 那一步留给 [load]，这里只关心启动时就能决定的外观字段。
     */
    fun peekSync(): AppSettings {
        val text = runCatching { if (file.exists()) file.readText() else null }.getOrNull()
            ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(text) }.getOrDefault(AppSettings())
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val loaded = if (file.exists()) {
                runCatching { json.decodeFromString<AppSettings>(file.readText()) }.getOrNull()
            } else {
                null
            }
            val normalized = normalize(loaded ?: AppSettings())
            _settings.value = normalized
            // 把规范化结果写回一次：老版本数据没有 knownMirrorIds，靠这一步补上，
            // 否则下次启动又会把用户删掉的预设当成「新增预设」补回来。
            runCatching {
                AtomicFiles.write(file, json.encodeToString(AppSettings.serializer(), normalized))
            }
        }
    }

    /**
     * 只做三件事：丢掉已下线的预设、保留用户的顺序、补上本次版本真正新增的预设。
     *
     * 之前的实现按 [DefaultMirrors.list] 的顺序重排整份列表，于是用户长按拖动排好的镜像
     * 一关 App 就回到默认顺序——排在前面的镜像对下载体验影响很大，这个顺序必须持久。
     * 已删除的预设则通过 [AppSettings.knownMirrorIds] 区分「用户删了」与「新版本才加进来」。
     */
    private fun normalize(settings: AppSettings): AppSettings {
        val kept = settings.mirrors.filterNot { it.id in DefaultMirrors.legacyIds }
        val known = settings.knownMirrorIds.toSet()
        val presentIds = kept.map { it.id }.toSet()
        val additions = DefaultMirrors.list.filter { it.id !in known && it.id !in presentIds }
        return settings.copy(
            mirrors = kept + additions,
            knownMirrorIds = (known + DefaultMirrors.presetIds).toList(),
            downloadConcurrency = settings.downloadConcurrency.coerceIn(
                MIN_DOWNLOAD_CONCURRENCY,
                MAX_DOWNLOAD_CONCURRENCY,
            ),
        )
    }

    suspend fun setIncludePrerelease(enabled: Boolean) = update { it.copy(includePrerelease = enabled) }

    suspend fun setAutoCheckOnLaunch(enabled: Boolean) = update { it.copy(autoCheckOnLaunch = enabled) }

    suspend fun setDownloadConcurrency(value: Int) = update {
        it.copy(
            downloadConcurrency = value.coerceIn(MIN_DOWNLOAD_CONCURRENCY, MAX_DOWNLOAD_CONCURRENCY),
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) = update { it.copy(themeMode = mode) }

    suspend fun setDarkStyle(style: DarkStyle) = update { it.copy(darkStyle = style) }

    /** 起止时间用「当天第几分钟」保存，跨零点（22:00 → 07:00）本来就是一个更大的 start。 */
    suspend fun setNightWindow(startMinute: Int, endMinute: Int) = update {
        it.copy(
            darkStartMinute = startMinute.coerceIn(0, MINUTES_PER_DAY - 1),
            darkEndMinute = endMinute.coerceIn(0, MINUTES_PER_DAY - 1),
        )
    }

    suspend fun setFloatingBottomBar(enabled: Boolean) = update { it.copy(floatingBottomBar = enabled) }

    suspend fun setLiquidGlassMode(mode: LiquidGlassMode) = update { it.copy(liquidGlassMode = mode) }

    suspend fun setPrimaryColor(color: Long) = update {
        it.copy(primaryColor = if (color == FOLLOW_SYSTEM_COLOR) FOLLOW_SYSTEM_COLOR else color or 0xFF000000L)
    }

    suspend fun addCustomColor(color: Long) = update { current ->
        val normalized = color or 0xFF000000L
        if (normalized in current.customColors) current.copy(primaryColor = normalized)
        else current.copy(customColors = current.customColors + normalized, primaryColor = normalized)
    }

    suspend fun removeCustomColor(color: Long) = update { current ->
        val remaining = current.customColors.filterNot { it == color }
        val primary = if (current.primaryColor == color) DEFAULT_PRIMARY_COLOR else current.primaryColor
        current.copy(customColors = remaining, primaryColor = primary)
    }

    suspend fun setColorStyle(style: CatColorStyle) = update { it.copy(colorStyle = style) }

    /** 清单导入时整体恢复下载镜像（顺序与启用状态都按清单来）。 */
    suspend fun replaceMirrors(mirrors: List<MirrorSetting>) = update { current ->
        if (mirrors.isEmpty()) current else current.copy(mirrors = mirrors)
    }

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
            val next = transform(_settings.value).let { changed ->
                // 写入时一直记住「下发过哪些预设」，这样删掉预设之后不会被下一次读盘补回来。
                val known = (changed.knownMirrorIds + DefaultMirrors.presetIds).distinct()
                changed.copy(knownMirrorIds = known)
            }
            _settings.value = next
            runCatching {
                AtomicFiles.write(file, json.encodeToString(AppSettings.serializer(), next))
            }
        }
    }

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}
