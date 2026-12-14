package com.blackv5.catstore.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 故障日志的级别。刻意保持四档：排查问题时真正有用的是「这条路径试过但失败了」，
 * 所以 [WARN] 承担了大部分「自动降级」的叙述，[ERROR] 只留给用户可见的失败。
 */
enum class LogLevel { DEBUG, INFO, WARN, ERROR }

@Serializable
data class LogEntry(
    val at: Long,
    val level: LogLevel,
    val tag: String,
    val message: String,
    val detail: String? = null,
    /** 单调递增序号：列表 key 用它，避免同一毫秒内的同等条目撞 key。旧日志没有该字段，回读为 0。 */
    val seq: Long = 0L,
)

/**
 * 本地故障日志。
 *
 * 设计取舍：
 * - **内存环形缓冲**负责界面展示（本次会话最近的 [CAPACITY] 条），读取不加锁、不碰磁盘；
 * - **JSONL 文件**负责跨重启留存。用户遇到问题时通常已经杀过进程，只靠内存等于什么都没留下；
 * - 写盘走单线程队列，调用方（多是协程与主线程）不会被磁盘 IO 卡住；
 * - 单文件超过 1 MB 就滚动一次，只保留尾部若干行，避免无限增长。
 *
 * 这里刻意不依赖 data / domain 层，任何模块都能直接调用，不会形成反向依赖。
 */
object Diagnostics {
    private const val CAPACITY = 600
    private const val MAX_FILE_BYTES = 1024L * 1024L
    private const val KEEP_AFTER_ROLL = 400
    private const val MAX_MESSAGE = 600
    private const val MAX_DETAIL = 4000
    private const val FILE_NAME = "diagnostics.jsonl"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val stampFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())
    private val fullFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS").withZone(ZoneId.systemDefault())

    private val lock = Any()

    private val sequence = java.util.concurrent.atomic.AtomicLong(0L)

    /** 文件读写单独一把锁：写盘在 IO 线程，和内存缓冲的锁不能互相阻塞。 */
    private val fileLock = Any()
    private val buffer = ArrayDeque<LogEntry>()
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "catstore-diag").apply { isDaemon = true }
    }

    @Volatile
    private var file: File? = null

    /** 设备与版本信息，导出时放在最前面，省得每次让用户手工补充环境。 */
    @Volatile
    private var environment: String = ""

    private var installed = false

    /**
     * 初始化：接上日志文件、回读上次会话、写入环境信息。
     *
     * 允许被调用多次（例如进程重建），重复调用只做增量。
     */
    fun install(directory: File, environment: String) {
        if (installed) return
        installed = true
        this.environment = environment
        val target = File(directory.apply { mkdirs() }, FILE_NAME)
        file = target
        loadHistory(target)
        info("APP", "日志开始记录")
    }

    fun debug(tag: String, message: String) = record(LogLevel.DEBUG, tag, message, null)

    fun info(tag: String, message: String, detail: String? = null) =
        record(LogLevel.INFO, tag, message, detail)

    fun warn(tag: String, message: String, detail: String? = null) =
        record(LogLevel.WARN, tag, message, detail)

    fun error(tag: String, message: String, throwable: Throwable? = null) =
        record(LogLevel.ERROR, tag, message, throwable?.let { describe(it) })

    fun errorDetail(tag: String, message: String, detail: String?) =
        record(LogLevel.ERROR, tag, message, detail)

    fun clear() {
        synchronized(lock) {
            buffer.clear()
        }
        publish()
        val target = file
        if (target != null) {
            writer.execute { runCatching { target.writeText("") } }
        }
        info("APP", "日志已清空")
    }

    /** 导出的纯文本：环境信息 + 内存里本次会话的全部条目。 */
    fun exportText(): String = buildString {
        appendLine("Cat Store 诊断日志")
        appendLine("导出时间 ${fullFormat.format(Instant.now())}")
        if (environment.isNotBlank()) appendLine(environment)
        appendLine("记录条数 ${synchronized(lock) { buffer.size }}")
        appendLine("—".repeat(28))
        synchronized(lock) { buffer.toList() }.forEach { entry ->
            appendLine(line(entry))
            entry.detail?.takeIf { it.isNotBlank() }?.lines()?.forEach { appendLine("    $it") }
        }
    }

    /** 文件里跨会话留存的行数，用于在界面上说明「导出包含历史」。 */
    fun persistedLineCount(): Int {
        val target = file ?: return 0
        return runCatching {
            target.useLines { lines -> lines.count { it.isNotBlank() } }
        }.getOrDefault(0)
    }

    fun fileSizeBytes(): Long = runCatching { file?.length() ?: 0L }.getOrDefault(0L)

    /** 崩溃兜底：把未捕获异常连同堆栈写进去，尽量在进程退出前刷盘。 */
    fun installCrashHandler(previous: Thread.UncaughtExceptionHandler?) {
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                error("CRASH", "未捕获异常 · 线程 ${thread.name}", error)
                writer.shutdown()
                writer.awaitTermination(1200, TimeUnit.MILLISECONDS)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun record(level: LogLevel, tag: String, message: String, detail: String?) {
        val entry = LogEntry(
            at = System.currentTimeMillis(),
            level = level,
            tag = tag.take(24),
            message = message.take(MAX_MESSAGE),
            detail = detail?.take(MAX_DETAIL),
            seq = sequence.incrementAndGet(),
        )
        synchronized(lock) {
            buffer.addLast(entry)
            while (buffer.size > CAPACITY) buffer.removeFirst()
        }
        publish()
        val target = file ?: return
        writer.execute { runCatching { append(target, entry) } }
    }

    private fun publish() {
        _entries.value = synchronized(lock) { buffer.toList() }
    }

    private fun append(target: File, entry: LogEntry) {
        synchronized(fileLock) {
            if (target.length() > MAX_FILE_BYTES) roll(target)
            target.appendText(json.encodeToString(LogEntry.serializer(), entry) + "\n")
        }
    }

    /** 只保留尾部若干行重建文件，滚一次的成本可以忽略，换来体积可控。 */
    private fun roll(target: File) {
        val tail = runCatching {
            target.readLines().filter { it.isNotBlank() }.takeLast(KEEP_AFTER_ROLL)
        }.getOrDefault(emptyList())
        target.writeText(tail.joinToString("\n", postfix = if (tail.isEmpty()) "" else "\n"))
    }

    private fun loadHistory(target: File) {
        if (!target.isFile) return
        val lines = runCatching { target.readLines().filter { it.isNotBlank() }.takeLast(CAPACITY) }
            .getOrDefault(emptyList())
        val restored = lines.mapNotNull { line ->
            runCatching { json.decodeFromString(LogEntry.serializer(), line) }.getOrNull()
        }
        if (restored.isEmpty()) return
        // 序号必须从历史的最大值接着往下发：AtomicLong 每个进程都从 0 起，
        // 回读之后新写的条目会和上一会话的条目撞序号，界面用序号当列表 key 会直接抛
        // 「Key was already used」，表现就是「一进故障日志就闪退」。
        // 旧版本落的行没有 seq（反序列化为 0），这里就地补一个，保证全局唯一。
        var next = restored.maxOf { it.seq }
        val normalized = restored.map { entry ->
            if (entry.seq > 0L) {
                entry
            } else {
                next += 1
                entry.copy(seq = next)
            }
        }
        sequence.set(next)
        synchronized(lock) {
            buffer.clear()
            buffer.addAll(normalized)
        }
        publish()
    }

    private fun line(entry: LogEntry): String {
        val letter = when (entry.level) {
            LogLevel.DEBUG -> "D"
            LogLevel.INFO -> "I"
            LogLevel.WARN -> "W"
            LogLevel.ERROR -> "E"
        }
        return "${stampFormat.format(Instant.ofEpochMilli(entry.at))} $letter/${entry.tag}  ${entry.message}"
    }

    private fun describe(error: Throwable): String = buildString {
        append(error.javaClass.simpleName)
        error.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
        error.stackTrace.take(12).forEach { frame ->
            append('\n').append("  at ").append(frame)
        }
        var cause = error.cause
        var depth = 0
        while (cause != null && depth < 3 && cause !== error) {
            append("\n由 ").append(cause.javaClass.simpleName)
            cause.message?.takeIf { it.isNotBlank() }?.let { append(": ").append(it) }
            cause = cause.cause
            depth++
        }
    }
}
