package com.blackv5.catstore.data

import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.MirrorTestResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class MirrorTester {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun test(mirror: MirrorSetting): MirrorTestResult = withContext(Dispatchers.IO) {
        val resolved = MirrorResolver.apply(
            template = mirror.template,
            url = MirrorResolver.TEST_URL,
            owner = "octocat",
            repo = "Hello-World",
            tag = "master",
            assetName = "Hello-World-master.zip",
        ) ?: return@withContext MirrorTestResult(
            mirrorId = mirror.id,
            ok = false,
            latencyMs = 0L,
            message = "模板无效",
        )

        val started = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url(resolved)
                .header("User-Agent", "CatStore")
                .header("Range", "bytes=0-0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body?.close()
            }
            val elapsed = System.currentTimeMillis() - started
            MirrorTestResult(mirror.id, true, elapsed, "可用 · ${elapsed}ms")
        } catch (e: Exception) {
            MirrorTestResult(
                mirrorId = mirror.id,
                ok = false,
                latencyMs = System.currentTimeMillis() - started,
                message = e.message?.takeIf { it.isNotBlank() } ?: "不可用",
            )
        }
    }
}
