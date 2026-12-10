package com.blackv5.catstore.data

import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.domain.MirrorCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * 下载前先摸一遍候选地址的连通性，再按「能通 → 配置顺序」排好给下载器。
 *
 * 之前的顺序是纯粹的配置顺序：第一个镜像死了也要先等它 connect timeout（20 秒）才轮到下一个，
 * 用户看到的就是「点了更新，进度条半天不动，然后才跳来源」。现在所有候选并行探测，
 * 每个最多 [PROBE_TIMEOUT_MS]，整体开销约等于最慢的那一个，而不是逐个累加。
 *
 * 排序规则刻意保持简单：**先按是否联通分组，组内仍按用户配置的排名**。
 * 不按延迟排序——镜像在配置里排前面通常是用户自己选定的偏好（自建、限速宽松），
 * 一次探测的几十毫秒差异不足以推翻这个偏好，反而会让每次下载的来源都跳来跳去。
 *
 * 探测失败不影响可用性：全部不通时退回原顺序，仍然逐个尝试。
 */
class MirrorProbe {
    private data class Probe(
        val reachable: Boolean,
        val latencyMs: Long,
        /** 连接层面的失败（超时 / 拒绝），可以按域名缓存；HTTP 状态码失败只对这个文件成立。 */
        val hostLevelFailure: Boolean = false,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .callTimeout(PROBE_TIMEOUT_MS * 2, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(false)
        .build()

    /** host → (过期时间, 结果)。同一域名在 [CACHE_TTL_MS] 内复用，连续更新多个应用不重复探测。 */
    private val cache = HashMap<String, Pair<Long, Probe>>()
    private val lock = Any()

    suspend fun order(candidates: List<MirrorCandidate>, assetName: String): List<MirrorCandidate> =
        coroutineScope {
            if (candidates.size <= 1) return@coroutineScope candidates

            val results = candidates
                .map { candidate -> async { candidate to probe(candidate.url) } }
                .awaitAll()

            val reachable = results.filter { it.second.reachable }
            val dead = results.filterNot { it.second.reachable }
            // 全军覆没时不要自作聪明：可能是探测本身被拦（代理、鉴权），按原顺序照常尝试。
            val ordered = if (reachable.isEmpty()) candidates else reachable.map { it.first } + dead.map { it.first }

            Diagnostics.info(
                "DL",
                "镜像探测 · $assetName · ${ordered.first().label} 优先",
                results.joinToString("\n") { (candidate, probe) ->
                    val state = if (probe.reachable) "${probe.latencyMs}ms" else "不通"
                    "${candidate.label} · $state · ${candidate.url}"
                },
            )
            ordered
        }

    private suspend fun probe(url: String): Probe = withContext(Dispatchers.IO) {
        val host = url.toHttpUrlOrNull()?.host ?: return@withContext Probe(false, 0L, hostLevelFailure = true)

        synchronized(lock) { cache[host]?.takeIf { it.first > System.currentTimeMillis() }?.second }?.let {
            return@withContext it
        }

        val started = System.currentTimeMillis()
        val result = try {
            val request = Request.Builder()
                .url(url)
                // 只要首字节：镜像可能不支持 Range，读到响应头就关掉，不落盘。
                .header("Range", "bytes=0-0")
                .header("User-Agent", "CatStore")
                .build()
            client.newCall(request).execute().use { response ->
                response.body?.close()
                Probe(
                    reachable = response.code in 200..399,
                    latencyMs = System.currentTimeMillis() - started,
                )
            }
        } catch (e: Exception) {
            Probe(
                reachable = false,
                latencyMs = System.currentTimeMillis() - started,
                hostLevelFailure = true,
            )
        }

        // 只有「域名级」的结论才缓存：某个文件 404 不代表这个镜像整体不可用。
        if (result.reachable || result.hostLevelFailure) {
            synchronized(lock) { cache[host] = (System.currentTimeMillis() + CACHE_TTL_MS) to result }
        }
        result
    }

    private companion object {
        const val PROBE_TIMEOUT_MS = 3_000L
        const val CACHE_TTL_MS = 3L * 60L * 1000L
    }
}
