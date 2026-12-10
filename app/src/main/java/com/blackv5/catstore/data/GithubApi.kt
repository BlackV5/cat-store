package com.blackv5.catstore.data

import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.ReleaseAsset
import com.blackv5.catstore.domain.ReleaseInfo
import com.blackv5.catstore.domain.RepoSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.util.concurrent.TimeUnit

class ApiException(message: String) : Exception(message)

class GithubApi(
    private val json: Json,
    private val mirrors: () -> List<MirrorSetting> = { emptyList() },
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun searchRepositories(query: String, page: Int = 1): List<RepoSummary> {
        val url = "https://api.github.com/search/repositories".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("sort", "stars")
            .addQueryParameter("order", "desc")
            .addQueryParameter("per_page", "30")
            .addQueryParameter("page", page.toString())
            .build()
        return getJson<GhSearchResponse>(url).items.map { it.toSummary() }
    }

    suspend fun repository(owner: String, repo: String): RepoSummary =
        getJson<GhRepo>("https://api.github.com/repos/$owner/$repo".toHttpUrl()).toSummary()

    suspend fun releases(owner: String, repo: String): List<ReleaseInfo> {
        val url = "https://api.github.com/repos/$owner/$repo/releases".toHttpUrl().newBuilder()
            .addQueryParameter("per_page", "30")
            .build()
        return getJson<List<GhRelease>>(url).mapNotNull { it.toDomain() }
    }

    private suspend inline fun <reified T> getJson(url: HttpUrl): T = withContext(Dispatchers.IO) {
        var lastError: ApiException? = null
        // Mirrors marked for API use are tried first; a plain direct request is always the last
        // candidate, so a mirror that mangles the response can never become the final answer.
        // 每一次候选尝试都留痕：镜像问题的表现通常是「直连超时」，只记最终异常看不出是哪个环节。
        val candidates = MirrorResolver.apiCandidates(url.toString(), mirrors())
        for ((index, candidate) in candidates.withIndex()) {
            try {
                val value = fetch<T>(candidate.url)
                if (index > 0) Diagnostics.info("API", "改用 ${candidate.label} 成功 · ${apiPath(url)}")
                return@withContext value
            } catch (e: ApiException) {
                lastError = e
                Diagnostics.warn(
                    "API",
                    "${candidate.label} 失败：${e.message}",
                    "请求 ${apiPath(url)}\n地址 ${candidate.url}",
                )
            }
        }
        Diagnostics.errorDetail(
            "API",
            "所有候选地址都失败 · ${apiPath(url)}",
            "尝试 ${candidates.size} 个地址：${candidates.joinToString(" / ") { it.label }}",
        )
        throw lastError ?: ApiException("GitHub 请求失败")
    }

    /** 日志里只留路径，避免把完整 URL（含镜像域名）铺满每一行。 */
    private fun apiPath(url: HttpUrl): String = url.encodedPath + (url.query?.let { "?$it" } ?: "")

    private inline fun <reified T> fetch(url: String): T {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "CatStore")
            .build()

        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw ApiException(describeError(response.code, text, response.header("X-RateLimit-Remaining")))
            }
            return try {
                json.decodeFromString<T>(text)
            } catch (e: Exception) {
                Diagnostics.errorDetail(
                    "API",
                    "响应无法解析为预期结构",
                    "地址 $url\n长度 ${text.length}\n开头 ${text.take(180)}",
                )
                throw ApiException("GitHub 返回了无法解析的数据")
            }
        }
    }

    private fun describeError(code: Int, body: String, remaining: String?): String = when {
        code == 403 && (remaining == "0" || body.contains("rate limit", ignoreCase = true) || body.contains("API rate limit")) ->
            "GitHub 接口请求已达匿名上限，请稍后再试"
        code == 404 -> "仓库或版本不存在，或已被删除"
        code == 422 -> "搜索条件无效"
        code == 403 -> "GitHub 拒绝访问（403）"
        code == 451 -> "该仓库因法律原因不可访问"
        code >= 500 -> "GitHub 服务暂时不可用（HTTP $code）"
        else -> "GitHub 请求失败（HTTP $code）"
    }
}

@Serializable
private data class GhSearchResponse(
    @SerialName("items") val items: List<GhRepo> = emptyList(),
)

@Serializable
private data class GhRepo(
    @SerialName("name") val name: String = "",
    @SerialName("full_name") val fullName: String = "",
    @SerialName("description") val description: String? = null,
    @SerialName("stargazers_count") val stars: Int = 0,
    @SerialName("language") val language: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("owner") val owner: GhOwner? = null,
) {
    fun toSummary(): RepoSummary {
        val login = owner?.login ?: fullName.substringBefore('/')
        return RepoSummary(
            owner = login,
            name = name.ifBlank { fullName.substringAfter('/') },
            fullName = fullName.ifBlank { "$login/$name" },
            description = description,
            stars = stars,
            language = language,
            avatarUrl = owner?.avatarUrl,
            htmlUrl = htmlUrl,
        )
    }
}

@Serializable
private data class GhOwner(
    @SerialName("login") val login: String = "",
    @SerialName("avatar_url") val avatarUrl: String? = null,
)

@Serializable
private data class GhRelease(
    @SerialName("id") val id: Long = 0L,
    @SerialName("tag_name") val tagName: String = "",
    @SerialName("name") val name: String? = null,
    @SerialName("body") val body: String? = null,
    @SerialName("draft") val draft: Boolean = false,
    @SerialName("prerelease") val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    @SerialName("assets") val assets: List<GhAsset> = emptyList(),
) {
    fun toDomain(): ReleaseInfo? {
        if (tagName.isBlank()) return null
        return ReleaseInfo(
            id = id,
            tag = tagName,
            title = name?.takeIf { it.isNotBlank() } ?: tagName,
            notes = body.orEmpty(),
            draft = draft,
            prerelease = prerelease,
            publishedAt = publishedAt?.let { raw ->
                runCatching { Instant.parse(raw).toEpochMilli() }.getOrNull()
            },
            assets = assets.mapNotNull { it.toDomain() },
            htmlUrl = htmlUrl,
        )
    }
}

@Serializable
private data class GhAsset(
    @SerialName("id") val id: Long = 0L,
    @SerialName("name") val name: String = "",
    @SerialName("size") val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    @SerialName("digest") val digest: String? = null,
) {
    fun toDomain(): ReleaseAsset? {
        if (name.isBlank() || browserDownloadUrl.isBlank()) return null
        if (!browserDownloadUrl.startsWith("https://", ignoreCase = true)) return null
        return ReleaseAsset(
            id = id,
            name = name,
            size = size,
            downloadUrl = browserDownloadUrl,
            digest = digest?.takeIf { it.startsWith("sha256:") },
        )
    }
}
