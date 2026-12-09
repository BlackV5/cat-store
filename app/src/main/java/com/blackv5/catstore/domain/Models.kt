package com.blackv5.catstore.domain

import kotlinx.serialization.Serializable

/**
 * The asset a user explicitly locked. [stableKey] is derived from [assetName] with version
 * numbers removed, so the same file can be found in later releases even when the file name
 * embeds the version. [assetName] is kept for display and as a tie-breaker.
 */
@Serializable
data class AssetPin(
    val assetName: String,
    val stableKey: String = "",
    val assetId: Long? = null,
    val releaseTag: String? = null,
    val digest: String? = null,
    val sizeBytes: Long = 0L,
    val abi: String? = null,
) {
    fun effectiveKey(): String = stableKey.ifBlank { AssetIdentity.stableKey(assetName) }
}

@Serializable
data class TrackedApp(
    val packageName: String,
    val owner: String,
    val repo: String,
    val displayName: String,
    val iconUrl: String? = null,
    val installedVersionName: String? = null,
    val installedVersionCode: Long = 0L,
    val installedTag: String? = null,
    val installedPublishedAt: Long? = null,
    val installedDigest: String? = null,
    val signatureSha256: String? = null,
    val pin: AssetPin? = null,
    val includePrerelease: Boolean = false,
    val latestTag: String? = null,
    val latestAssetName: String? = null,
    val latestPublishedAt: Long? = null,
    /**
     * 最新版本的显示值。下载过 APK 之后这里存的是文件里真实的 versionName，
     * 只有还没下载过才退回 tag / 文件名的推断值。
     */
    val latestVersionName: String? = null,
    val updateAvailable: Boolean = false,
    val pinMissing: Boolean = false,
    val lastError: String? = null,
    val lastCheckedAt: Long = 0L,
) {
    /** Empty when the entry was imported without a repository and still waits to be linked. */
    val repoFullName: String get() = if (hasRepo) "$owner/$repo" else ""
    val hasRepo: Boolean get() = owner.isNotBlank() && repo.isNotBlank()
    val isInstalled: Boolean get() = installedVersionCode > 0L

    /** Best known version of the installed build, for display and comparison. */
    val currentVersion: String?
        get() = installedVersionName?.takeIf { it.isNotBlank() } ?: installedTag

    /** Best known version of the newest release: real APK version first, inferred value second. */
    val latestVersion: String?
        get() = latestVersionName?.takeIf { it.isNotBlank() }
            ?: VersionMath.pickVersion(latestTag, latestAssetName)

    /**
     * Adopts what the package manager reports. The library stores the tag we installed from, which
     * goes stale as soon as the app is updated outside Cat Store; in that case the device version
     * becomes the current version and the previously recorded digest no longer describes it.
     */
    fun reconcileInstalled(local: InstalledAppInfo): TrackedApp {
        val versionChanged =
            (local.versionName != null && !VersionMath.tagsEqual(installedVersionName, local.versionName)) ||
                (installedVersionCode != local.versionCode)
        return if (versionChanged) {
            copy(
                installedVersionName = local.versionName,
                installedVersionCode = local.versionCode,
                installedTag = local.versionName,
                installedPublishedAt = null,
                installedDigest = null,
                signatureSha256 = local.signatureSha256 ?: signatureSha256,
            )
        } else {
            copy(
                installedVersionName = local.versionName ?: installedVersionName,
                installedVersionCode = local.versionCode,
                signatureSha256 = local.signatureSha256 ?: signatureSha256,
            )
        }
    }
}

data class RepoSummary(
    val owner: String,
    val name: String,
    val fullName: String,
    val description: String?,
    val stars: Int,
    val language: String?,
    val avatarUrl: String?,
    val htmlUrl: String,
)

data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val downloadUrl: String,
    val digest: String?,
)

data class ReleaseInfo(
    val id: Long,
    val tag: String,
    val title: String,
    val notes: String,
    val draft: Boolean,
    val prerelease: Boolean,
    val publishedAt: Long?,
    val assets: List<ReleaseAsset>,
    val htmlUrl: String? = null,
)

data class ApkInfo(
    val packageName: String,
    val versionName: String?,
    val versionCode: Long,
    val label: String,
    val signatureSha256: String?,
    val file: java.io.File,
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val signatureSha256: String?,
)

data class ImportCandidate(
    val summary: RepoSummary,
    val tag: String,
    val publishedAt: Long?,
    val asset: ReleaseAsset,
    val pin: AssetPin,
)

/**
 * One row of the automatic import flow: an app waiting to be imported plus the repositories whose
 * name matched its display name. [chosen] indexes into [candidates], -1 means "do not link".
 */
data class AutoMatchItem(
    val packageName: String,
    val label: String,
    val versionName: String?,
    val versionCode: Long,
    val signatureSha256: String?,
    val candidates: List<RepoSummary> = emptyList(),
    val chosen: Int = 0,
    val error: String? = null,
    val installed: Boolean = true,
) {
    val chosenRepo: RepoSummary? get() = candidates.getOrNull(chosen)
}

/** Result of checking whether a newer Cat Store release exists on GitHub. */
data class SelfUpdate(
    val currentVersion: String,
    val checking: Boolean = false,
    val latestVersion: String? = null,
    val tag: String? = null,
    val publishedAt: Long? = null,
    val htmlUrl: String? = null,
    val newer: Boolean = false,
    val error: String? = null,
)

data class ImportReport(
    val imported: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val details: List<String> = emptyList(),
) {
    val total: Int get() = imported + skipped + failed
}

@Serializable
data class MirrorSetting(
    val id: String,
    val name: String,
    val template: String,
    val enabled: Boolean = false,
    /** Also proxy api.github.com requests (search, releases). Requires a `{url}` template. */
    val apiEnabled: Boolean = false,
)

@Serializable
data class AppSettings(
    val includePrerelease: Boolean = false,
    val autoCheckOnLaunch: Boolean = true,
    val mirrors: List<MirrorSetting> = emptyList(),
)

data class MirrorCandidate(
    val label: String,
    val url: String,
    val mirrorId: String?,
)

data class MirrorTestResult(
    val mirrorId: String,
    val ok: Boolean,
    val latencyMs: Long,
    val message: String,
)

data class DownloadProgress(
    val received: Long,
    val total: Long?,
    val source: String,
)

data class DownloadedPayload(
    val file: java.io.File,
    val sha256: String?,
    val source: String,
)

sealed interface UpdateResolution {
    data class Target(
        val tag: String,
        val publishedAt: Long?,
        val asset: ReleaseAsset,
        val isUpdate: Boolean,
        val prerelease: Boolean = false,
    ) : UpdateResolution

    data class PinMissing(val expectedName: String) : UpdateResolution

    data object NoRelease : UpdateResolution

    data object NoCompatibleAsset : UpdateResolution
}

sealed interface InstallOutcome {
    data object Success : InstallOutcome
    data class Failure(val message: String) : InstallOutcome
}

/**
 * Preset download mirrors. Only endpoints that actually answer a release download are kept:
 * every entry here was probed with a ranged request against a real GitHub asset. Hosts that
 * stopped resolving (HiWiki / GitMirror / LLKK) were removed instead of staying as dead options.
 *
 * All of them are plain URL-prefix proxies, so the same entry also works for API requests once
 * "代理 GitHub API" is switched on. They start disabled: the user enables what actually works on
 * their network. Anything else is added as a custom mirror.
 */
object DefaultMirrors {
    val list: List<MirrorSetting> = listOf(
        MirrorSetting(
            id = "ghfast",
            name = "GHFast",
            template = "https://ghfast.top/{url}",
            enabled = false,
        ),
        MirrorSetting(
            id = "gh-proxy",
            name = "GH-Proxy",
            template = "https://gh-proxy.com/{url}",
            enabled = false,
        ),
        MirrorSetting(
            id = "gh-proxy-org",
            name = "GH-Proxy.org",
            template = "https://gh-proxy.org/{url}",
            enabled = false,
        ),
        MirrorSetting(
            id = "ghproxy-net",
            name = "GHProxy.net",
            template = "https://ghproxy.net/{url}",
            enabled = false,
        ),
    )

    /** Presets that no longer resolve or no longer proxy downloads; dropped once on upgrade. */
    val legacyIds: Set<String> = setOf(
        "hiwiki",
        "gitmirror",
        "llkk",
        "moeyy",
        "gh-proxy-cn",
        "ghproxy-cc",
        "ghp-ci",
    )

    val presetIds: Set<String> = list.map { it.id }.toSet()
}
