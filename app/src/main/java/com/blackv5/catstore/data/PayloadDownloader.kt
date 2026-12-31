package com.blackv5.catstore.data

import android.content.Context
import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.domain.DownloadProgress
import com.blackv5.catstore.domain.DownloadedPayload
import com.blackv5.catstore.domain.MAX_DOWNLOAD_CONCURRENCY
import com.blackv5.catstore.domain.MIN_DOWNLOAD_CONCURRENCY
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.ReleaseAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

class DownloadException(message: String) : Exception(message)

/**
 * Downloads a release asset into a neutral `.bin` staging file. The app never creates an `.apk`
 * file on disk; PackageInstaller consumes the bytes directly, so environments that transform
 * files by extension cannot corrupt the payload.
 *
 * 缓存：同一个 asset 只保留一份文件（文件名里带 digest 前 12 位），下载前先查本地。
 * 这样「下载完没装成」「装完又卸载了」都能直接复用，不用重新下一遍几十兆。
 */
class PayloadDownloader(
    private val context: Context,
    private val probe: MirrorProbe = MirrorProbe(),
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val directory: File
        get() = File(context.filesDir, "payloads").apply { mkdirs() }

    /**
     * 同时下载的安装包数量上限（可在设置里调整，1..6）。
     *
     * 以前是「点几个下几个」：几个大包一起挤同一条代理链路，谁都慢，失败率也高，
     * 而且缓存回收会在别人还在写文件时把条目算进去。改成受控并发后仍然能并行，
     * 但排队的那几个会明确显示「排队等待其他下载」，不会看起来像卡住。
     *
     * 不用固定的 Semaphore：上限要能在下载中途改（设置页改完，排队中的下载按新上限立刻放行/继续排队），
     * 这里用「当前进行数」+「上限」两个 StateFlow 自己控制名额，释放和收紧都不依赖初始许可数。
     */
    private val running = MutableStateFlow(0)
    private val limit = MutableStateFlow(MAX_PARALLEL_DOWNLOADS)

    /** 设置页修改并发数后调用；对正在进行的下载立即生效。 */
    fun setConcurrency(value: Int) {
        limit.value = value.coerceIn(MIN_DOWNLOAD_CONCURRENCY, MAX_DOWNLOAD_CONCURRENCY)
    }

    private fun tryAcquireSlot(): Boolean {
        while (true) {
            val current = running.value
            if (current >= limit.value) return false
            if (running.compareAndSet(current, current + 1)) return true
        }
    }

    /** 拿不到名额就挂起，直到有人释放或上限被调大（两者都通过 StateFlow 唤醒）。 */
    private suspend fun acquireSlot() {
        while (!tryAcquireSlot()) {
            combine(running, limit) { active, max -> active < max }.first { it }
        }
    }

    private fun releaseSlot() {
        running.update { (it - 1).coerceAtLeast(0) }
    }

    /** 已下载且大小对得上的安装包；不存在或大小不符时返回 null。 */
    fun cached(asset: ReleaseAsset, owner: String, repo: String): File? {
        val file = cacheTarget(asset, owner, repo)
        if (!file.isFile) return null
        if (asset.size > 0L && file.length() != asset.size) {
            runCatching { file.delete() }
            return null
        }
        touch(file)
        return file
    }

    /**
     * 该仓库已经下载好的安装包，按最近使用排序（不需要 Release 元数据）。
     *
     * 一个仓库可能同时发布多个包（手机版 / TV 版、不同渠道），所以返回的是一组：
     * 调用方按包名挑出真正要装的那一个，避免「同名仓库里装错应用」。
     */
    fun cachedFor(owner: String, repo: String): List<File> {
        val prefix = "${safe(owner)}_${safe(repo)}_"
        return directory.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".bin") && it.name.startsWith(prefix) && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            ?.onEach { touch(it) }
            .orEmpty()
    }

    suspend fun download(
        asset: ReleaseAsset,
        owner: String,
        repo: String,
        tag: String,
        mirrors: List<MirrorSetting>,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadedPayload = withContext(Dispatchers.IO) {
        val cachedFile = cached(asset, owner, repo)
        if (cachedFile != null) {
            val total = asset.size.takeIf { it > 0L }
            onProgress(DownloadProgress(total ?: cachedFile.length(), total, "本地已有安装包"))
            Diagnostics.info(
                "DL",
                "复用本地缓存 · ${asset.name} · ${formatSize(cachedFile.length())}",
                "路径 ${cachedFile.name}",
            )
            return@withContext DownloadedPayload(cachedFile, digestHex(asset), "本地缓存")
        }

        if (!tryAcquireSlot()) {
            // 探测前就得给出反馈：排队时界面上的文案要说明「在等别人」，而不是停在「准备下载」。
            onProgress(DownloadProgress(0L, asset.size.takeIf { it > 0L }, "排队等待其他下载"))
            acquireSlot()
        }
        try {
            fetchFromSources(asset, owner, repo, tag, mirrors, onProgress)
        } finally {
            releaseSlot()
        }
    }

    private suspend fun fetchFromSources(
        asset: ReleaseAsset,
        owner: String,
        repo: String,
        tag: String,
        mirrors: List<MirrorSetting>,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadedPayload {
        // 探测期间也得有反馈，否则「准备下载」会在这一屏停住好几秒，看起来像卡死。
        val rawCandidates = MirrorResolver.candidates(
            assetUrl = asset.downloadUrl,
            owner = owner,
            repo = repo,
            tag = tag,
            assetName = asset.name,
            mirrors = mirrors,
        )
        if (rawCandidates.size > 1) {
            onProgress(DownloadProgress(0L, asset.size.takeIf { it > 0L }, "正在选择下载源"))
        }
        val candidates = probe.order(rawCandidates, asset.name)
        if (candidates.isEmpty()) throw DownloadException("没有可用的下载地址")

        val startedAt = System.currentTimeMillis()
        val errors = mutableListOf<String>()
        for (candidate in candidates) {
            try {
                onProgress(DownloadProgress(0L, asset.size.takeIf { it > 0L }, candidate.label))
                val file = fetch(candidate.url, candidate.label, asset.size, onProgress)
                val hash = sha256(file)
                val expected = digestHex(asset)
                if (expected != null && !expected.equals(hash, ignoreCase = true)) {
                    file.delete()
                    throw IOException("SHA-256 校验失败")
                }
                val finalFile = cacheTarget(asset, owner, repo)
                if (finalFile.exists()) finalFile.delete()
                if (!file.renameTo(finalFile)) {
                    file.copyTo(finalFile, overwrite = true)
                    file.delete()
                }
                touch(finalFile)
                pruneCache(keep = finalFile)
                Diagnostics.info(
                    "DL",
                    "下载完成 · ${asset.name} · ${formatSize(finalFile.length())} · " +
                        "耗时 ${System.currentTimeMillis() - startedAt} ms · 来源 ${candidate.label}",
                    "SHA-256 ${hash.take(16)}…\n期望 ${expected?.take(16) ?: "（GitHub 未提供 digest，跳过校验）"}",
                )
                return DownloadedPayload(finalFile, hash, candidate.label)
            } catch (e: CancellationException) {
                Diagnostics.warn("DL", "下载被取消 · ${asset.name}")
                throw e
            } catch (t: Throwable) {
                errors += "${candidate.label}：${t.message ?: t.javaClass.simpleName}"
                Diagnostics.warn(
                    "DL",
                    "${candidate.label} 下载失败 · ${asset.name}",
                    "${t.message ?: t.javaClass.simpleName}\n地址 ${candidate.url}",
                )
            }
        }

        Diagnostics.errorDetail(
            "DL",
            "所有来源都下载失败 · ${asset.name}",
            errors.joinToString("\n"),
        )
        throw DownloadException(
            "下载失败，所有来源均不可用。\n" + errors.joinToString("\n"),
        )
    }

    private fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
        bytes >= 1024L -> "${bytes / 1024} KB"
        else -> "$bytes B"
    }

    /**
     * 启动时的清理：只丢暂存文件（`.tmp` / `.part`），不碰已经下好的安装包。
     *
     * 之前这里按「24 小时」扫整个目录，把已经完成的安装包也删了——于是「下好没装成」
     * 隔天再点更新又要重新下一遍几十兆。缓存的有效期由 [pruneCache] 按份数和 14 天管理。
     */
    fun cleanupStaging(maxAgeMs: Long = 24L * 60 * 60 * 1000) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        runCatching {
            directory.listFiles()?.forEach { file ->
                val staging = file.name.endsWith(".tmp") || file.name.endsWith(".part")
                val expiredCache = file.name.endsWith(".bin") &&
                    file.lastModified() < System.currentTimeMillis() - CACHE_MAX_AGE_MS
                if ((staging && file.lastModified() < cutoff) || expiredCache) file.delete()
            }
        }
    }

    /** 拿出来用过的文件刷新一次时间戳：缓存回收按「最近使用」而不是「最早下载」。 */
    private fun touch(file: File) {
        runCatching { file.setLastModified(System.currentTimeMillis()) }
    }

    private suspend fun fetch(
        url: String,
        sourceLabel: String,
        expectedSize: Long,
        onProgress: (DownloadProgress) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        // 暂存文件不能叫 .bin：缓存目录按 .bin 枚举回收条目，同名的临时文件会被当成
        // 「多余的一份缓存」删掉——同时下多个包时，这正是下载到一半报错的原因。
        val destination = File.createTempFile("cat-", ".tmp", directory)
        val part = File(destination.absolutePath + ".part")
        try {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "CatStore")
                .header("Accept", "application/octet-stream")
                .build()

            val call = client.newCall(request)
            val handle = currentCoroutineContext()[Job]?.invokeOnCompletion { cause ->
                if (cause is CancellationException) call.cancel()
            }
            var encoded = false

            try {
                call.execute().use { response ->
                    if (response.code !in 200..299) throw IOException("HTTP ${response.code}")
                    val contentType = response.header("Content-Type").orEmpty()
                    if (contentType.startsWith("text/html", ignoreCase = true)) {
                        throw IOException("下载源返回了网页而不是文件")
                    }

                    // A mirror may re-compress the body; in that case Content-Length describes the
                    // encoded bytes and cannot be compared with the asset size. SHA-256 still guards
                    // integrity, so only the hash is trusted for compressed responses.
                    encoded = !response.header("Content-Encoding").isNullOrEmpty()
                    val total = if (encoded) null else totalBytes(response)
                    if (!encoded && expectedSize > 0L && total != null && total != expectedSize) {
                        throw IOException("文件大小不符（$total / $expectedSize）")
                    }

                    val body = response.body ?: throw IOException("响应为空")
                    body.byteStream().use { input ->
                        FileOutputStream(part, false).buffered(BUFFER_SIZE).use { output ->
                            val buffer = ByteArray(BUFFER_SIZE)
                            var received = 0L
                            var lastEmit = 0L
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                received += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                                    lastEmit = now
                                    onProgress(DownloadProgress(received, total ?: expectedSize.takeIf { it > 0L }, sourceLabel))
                                }
                            }
                            onProgress(DownloadProgress(received, total ?: expectedSize.takeIf { it > 0L }, sourceLabel))
                        }
                    }
                }
            } finally {
                handle?.dispose()
            }

            if (!encoded && expectedSize > 0L && part.length() != expectedSize) {
                throw IOException("下载不完整（${part.length()} / $expectedSize）")
            }
            if (part.length() <= 0L) throw IOException("下载结果为空")
            if (destination.exists()) destination.delete()
            if (!part.renameTo(destination)) {
                part.copyTo(destination, overwrite = true)
                part.delete()
            }
            destination
        } catch (t: Throwable) {
            part.delete()
            destination.delete()
            throw t
        }
    }

    private fun totalBytes(response: okhttp3.Response): Long? {
        val contentRange = response.header("Content-Range")
        if (contentRange != null) {
            val total = contentRange.substringAfter('/', "").toLongOrNull()
            if (total != null && total > 0L) return total
        }
        val length = response.body?.contentLength() ?: -1L
        if (length > 0L) return length
        return null
    }

    /**
     * 缓存文件名固定包含 owner/repo/文件基名与版本标识，同一个 asset 每次都指向同一个文件，
     * 因此「已经下载过」可以直接判定，不需要再问用户。
     */
    private fun cacheTarget(asset: ReleaseAsset, owner: String, repo: String): File {
        val base = asset.name.substringBeforeLast('.').ifBlank { asset.name }
        val identity = digestHex(asset)?.take(12)
            ?: textHash("${asset.id}:${asset.size}:${asset.name}").take(10)
        return File(directory, "${safe(owner)}_${safe(repo)}_${safe(base)}_$identity.bin")
    }

    /** 没有 digest 的 asset 用 id/size/name 派生一个稳定的短标识，只用于命名，不做完整性校验。 */
    private fun textHash(value: String): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }

    private fun digestHex(asset: ReleaseAsset): String? =
        asset.digest?.removePrefix("sha256:")?.lowercase()?.takeIf { it.length >= 16 }

    /**
     * 回收旧安装包：最多留 [CACHE_KEEP] 份，超过 [CACHE_MAX_AGE_MS] 直接丢。
     *
     * [CACHE_GRACE_MS] 内的文件不动：刚下好、正交给安装器的包，哪怕刚好排在第七份，
     * 也不能被另一个并发下载的回收流程删掉。
     */
    private fun pruneCache(keep: File?) {
        runCatching {
            val now = System.currentTimeMillis()
            val files = directory.listFiles()?.filter { it.name.endsWith(".bin") } ?: return
            val cutoff = now - CACHE_MAX_AGE_MS
            files.filter { it.lastModified() < cutoff && it.name != keep?.name }
                .forEach { it.delete() }
            val remaining = directory.listFiles()?.filter { it.name.endsWith(".bin") }
                ?.sortedByDescending { it.lastModified() }
                ?: return
            remaining.drop(CACHE_KEEP)
                .filter { now - it.lastModified() > CACHE_GRACE_MS }
                .forEach { if (it.name != keep?.name) it.delete() }
        }
    }

    private fun safe(value: String): String =
        value.replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(48)

    private fun sha256(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte ->
            val value = byte.toInt() and 0xff
            "%02x".format(value)
        }
    }

    private companion object {
        const val BUFFER_SIZE = 64 * 1024
        const val PROGRESS_INTERVAL_MS = 120L

        /** 默认并发下载上限：留出并行度，又不至于把代理链路挤到集体超时。 */
        const val MAX_PARALLEL_DOWNLOADS = com.blackv5.catstore.domain.DEFAULT_DOWNLOAD_CONCURRENCY

        /** 缓存里最多留 6 份安装包，超过 14 天的直接回收。 */
        const val CACHE_KEEP = 6
        const val CACHE_MAX_AGE_MS = 14L * 24L * 60L * 60L * 1000L

        /** 刚下好的安装包在这段时间内绝不回收：它可能正交给安装器读取。 */
        const val CACHE_GRACE_MS = 10L * 60L * 1000L
    }
}
