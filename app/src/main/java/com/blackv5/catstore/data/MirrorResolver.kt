package com.blackv5.catstore.data

import com.blackv5.catstore.domain.MirrorCandidate
import com.blackv5.catstore.domain.MirrorSetting

object MirrorResolver {
    const val TEST_URL = "https://github.com/octocat/Hello-World/archive/refs/heads/master.zip"

    fun candidates(
        assetUrl: String,
        owner: String,
        repo: String,
        tag: String,
        assetName: String,
        mirrors: List<MirrorSetting>,
    ): List<MirrorCandidate> {
        val result = mutableListOf<MirrorCandidate>()
        if (isGithubAsset(assetUrl)) {
            mirrors.filter { it.enabled }.forEach { mirror ->
                apply(mirror.template, assetUrl, owner, repo, tag, assetName)?.let { resolved ->
                    result += MirrorCandidate(label = "镜像 · ${mirror.name}", url = resolved, mirrorId = mirror.id)
                }
            }
        }
        result += MirrorCandidate(label = "直连 GitHub", url = assetUrl, mirrorId = null)
        return result
    }

    fun apply(
        template: String,
        url: String,
        owner: String,
        repo: String,
        tag: String,
        assetName: String,
    ): String? {
        val trimmed = template.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val usesFullUrl = "{url}" in trimmed
        val usesParts = "{owner}" in trimmed && "{repo}" in trimmed && "{asset}" in trimmed
        if (!usesFullUrl && !usesParts) return null

        val resolved = trimmed
            .replace("{url}", url)
            .replace("{owner}", owner)
            .replace("{repo}", repo)
            .replace("{tag}", tag)
            .replace("{asset}", assetName)

        if (!resolved.startsWith("https://", ignoreCase = true)) return null
        if (resolved.contains('{') || resolved.contains('}')) return null
        return resolved
    }

    /**
     * Candidates for a GitHub API call. Only mirrors explicitly marked for API use are tried, and
     * only `{url}` templates can wrap an API URL — the `{owner}/{repo}/{asset}` form describes a
     * release download path and cannot address the API. Direct access is always last.
     */
    fun apiCandidates(apiUrl: String, mirrors: List<MirrorSetting>): List<MirrorCandidate> {
        val result = mutableListOf<MirrorCandidate>()
        mirrors.filter { it.enabled && it.apiEnabled }.forEach { mirror ->
            applyApi(mirror.template, apiUrl)?.let { resolved ->
                result += MirrorCandidate(label = "数据镜像 · ${mirror.name}", url = resolved, mirrorId = mirror.id)
            }
        }
        result += MirrorCandidate(label = "直连 GitHub", url = apiUrl, mirrorId = null)
        return result
    }

    fun applyApi(template: String, url: String): String? {
        val trimmed = template.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        if ("{url}" !in trimmed) return null
        val resolved = trimmed.replace("{url}", url)
        if (!resolved.startsWith("https://", ignoreCase = true)) return null
        if (resolved.contains('{') || resolved.contains('}')) return null
        return resolved
    }

    /** API mirroring needs the full-URL form; surface that before saving. */
    fun validateApiTemplate(template: String): String? {
        if ("{url}" !in template) return "代理 GitHub API 的镜像必须使用 {url} 形式"
        return validateTemplate(template)
    }

    fun validateTemplate(template: String): String? {
        val trimmed = template.trim()
        if (trimmed.isEmpty()) return "镜像地址不能为空"
        if (!trimmed.startsWith("https://", ignoreCase = true)) return "镜像必须使用 https（应用禁用了明文流量）"
        if (!trimmed.contains("{url}") && !(trimmed.contains("{owner}") && trimmed.contains("{repo}") && trimmed.contains("{asset}"))) {
            return "模板需包含 {url}，或同时包含 {owner}、{repo}、{asset}"
        }
        return null
    }

    fun isGithubAsset(url: String): Boolean = runCatching {
        val host = url.toHttpHost()
        host == "github.com" ||
            host == "objects.githubusercontent.com" ||
            host == "raw.githubusercontent.com" ||
            host == "api.github.com"
    }.getOrDefault(false)

    private fun String.toHttpHost(): String {
        val withoutScheme = substringAfter("://", "")
        return withoutScheme.substringBefore('/').substringBefore(':').lowercase()
    }
}
