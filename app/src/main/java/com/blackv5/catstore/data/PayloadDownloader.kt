package com.blackv5.catstore.data

import android.content.Context
import com.blackv5.catstore.domain.DownloadProgress
import com.blackv5.catstore.domain.DownloadedPayload
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.ReleaseAsset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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
 */
class PayloadDownloader(private val context: Context) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val directory: File
        get() = File(context.filesDir, "payloads").apply { mkdirs() }

    suspend fun download(
        asset: ReleaseAsset,
        owner: String,
        repo: String,
        tag: String,
        mirrors: List<MirrorSetting>,
        onProgress: (DownloadProgress) -> Unit,
    ): DownloadedPayload = withContext(Dispatchers.IO) {
        val candidates = MirrorResolver.candidates(
            assetUrl = asset.downloadUrl,
            owner = owner,
            repo = repo,
            tag = tag,
            assetName = asset.name,
            mirrors = mirrors,
        )
        if (candidates.isEmpty()) throw DownloadException("没有可用的下载地址")

        val errors = mutableListOf<String>()
        for (candidate in candidates) {
            try {
                onProgress(DownloadProgress(0L, asset.size.takeIf { it > 0L }, candidate.label))
                val file = fetch(candidate.url, candidate.label, asset.size, onProgress)
                val hash = sha256(file)
                val expected = asset.digest?.removePrefix("sha256:")?.lowercase()
                if (expected != null && expected != hash) {
                    file.delete()
                    throw IOException("SHA-256 校验失败")
                }
                val finalFile = File(directory, finalName(owner, repo, asset.name))
                if (finalFile.exists()) finalFile.delete()
                if (!file.renameTo(finalFile)) {
                    file.copyTo(finalFile, overwrite = true)
                    file.delete()
                }
                return@withContext DownloadedPayload(finalFile, hash, candidate.label)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                errors += "${candidate.label}：${t.message ?: t.javaClass.simpleName}"
            }
        }

        throw DownloadException(
            "下载失败，所有来源均不可用。\n" + errors.joinToString("\n"),
        )
    }

    fun cleanupStaging(maxAgeMs: Long = 24L * 60 * 60 * 1000) {
        val cutoff = System.currentTimeMillis() - maxAgeMs
        runCatching {
            directory.listFiles()?.forEach { file ->
                if (file.lastModified() < cutoff) file.delete()
            }
        }
    }

    private suspend fun fetch(
        url: String,
        sourceLabel: String,
        expectedSize: Long,
        onProgress: (DownloadProgress) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        val destination = File.createTempFile("cat-", ".bin", directory)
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

    private fun finalName(owner: String, repo: String, assetName: String): String {
        val base = assetName.substringBeforeLast('.').ifBlank { assetName }
        return "${safe(owner)}_${safe(repo)}_${safe(base)}_${System.currentTimeMillis()}.bin"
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
    }
}
