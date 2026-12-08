package dev.catstore.data

import dev.catstore.domain.MirrorCandidate
import dev.catstore.domain.MirrorSetting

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
