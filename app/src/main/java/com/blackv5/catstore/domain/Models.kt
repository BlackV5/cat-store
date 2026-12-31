package com.blackv5.catstore.domain

import kotlinx.serialization.Serializable

/**
 * 用户锁定的那个文件。
 *
 * 匹配靠 [VariantIdentity] 的四层指纹（词元集 / glob / 变体串 / stableKey），[stableKey] 只作为
 * 旧版本数据的兜底：早期版本只存了「数字抹成 #」的 key，读回来后仍能参与比对。
 * [pickedIndex] + [siblingCount] 是第三层兜底，同批文件数量没变时按下标取同一位置。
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
    /** 架构 / 渠道词，例如 ["arm64-v8a"]，要求集合完全相等。 */
    val tokens: List<String> = emptyList(),
    /** 版本号被抹成 `*` 的文件名形态，例如 `app-*-arm64-v8a.apk`。 */
    val glob: String? = null,
    /** 版本号之后的变体串，例如 `arm64-v8a-foss`。 */
    val variant: String? = null,
    /** 选中时的下标与同批文件数，用于位置回退。 */
    val pickedIndex: Int? = null,
    val siblingCount: Int? = null,
) {
    fun effectiveKey(): String = stableKey.ifBlank { AssetIdentity.stableKey(assetName) }

    /** 是否带上了新版的指纹字段；老数据只有 stableKey。 */
    val hasFingerprint: Boolean
        get() = tokens.isNotEmpty() || !glob.isNullOrBlank() || !variant.isNullOrBlank()
}

/**
 * 锁定状态。由解析结果直接得出，界面上要能区分：
 * - [MATCHED] 在最新版里找到同一个变体；
 * - [STALE] 变体已经下线，自动兜底选了别的文件（Komi 的 `variantWasLost`）；
 * - [INCOMPATIBLE] 变体还在发布，但当前设备架构装不了它（换过设备 / 模拟器架构不同）；
 * - [MISSING] 整个候选窗口里都找不到锁定的文件。
 */
@Serializable
enum class PinState { NONE, MATCHED, STALE, INCOMPATIBLE, MISSING }

/** 主题色风格（对齐 FlClash `ColorStyle`）：鲜艳保持种子色本身，柔和走 TonalSpot，单色只有明暗。 */
@Serializable
enum class CatColorStyle { VIVID, TINTED, SOFT, MONOCHROME }

/** 液态玻璃档位（对齐 FlClash `LiquidGlassMode`）：关闭 / 标准 / 极致。 */
@Serializable
enum class LiquidGlassMode { NONE, STANDARD, ULTRA }

/** 主题色「跟随系统」的哨兵值；默认主色是 FlClash 的 iOS 蓝 #007AFF。 */
const val FOLLOW_SYSTEM_COLOR: Long = 0L
const val DEFAULT_PRIMARY_COLOR: Long = 0xFF007AFFL

/** 同时下载安装包的数量：默认 2，允许用户在设置里 1..6 之间调整。 */
const val DEFAULT_DOWNLOAD_CONCURRENCY: Int = 2
const val MIN_DOWNLOAD_CONCURRENCY: Int = 1
const val MAX_DOWNLOAD_CONCURRENCY: Int = 6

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
    val pinState: PinState = PinState.NONE,
    val includePrerelease: Boolean = false,
    /**
     * 锁定的变体在最新版里找不到时，是否允许回退到旧 Release 继续用它。
     * 默认关：关闭时才会把「变体已下线」如实报出来，而不是悄悄停在一个旧版本上。
     */
    val fallbackToOlderReleases: Boolean = false,
    /** 用户主动跳过的版本 tag，命中时不再提示更新；出现更新的版本后自动失效。 */
    val skippedReleaseTag: String? = null,
    /**
     * 单独忽略这个应用的更新：检查时照常刷新最新版本信息，但不再提示「可更新」，
     * 也不会被整库检查扫到；只有用户手动恢复才解除。与「跳过某个版本」互不影响。
     */
    val ignoreUpdates: Boolean = false,
    val latestTag: String? = null,
    val latestAssetName: String? = null,
    val latestPublishedAt: Long? = null,
    /**
     * 最新版本的显示值。下载过 APK 之后这里存的是文件里真实的 versionName，
     * 只有还没下载过才退回 tag / 文件名的推断值。
     */
    val latestVersionName: String? = null,
    val updateAvailable: Boolean = false,
    val lastError: String? = null,
    val lastCheckedAt: Long = 0L,
) {
    /** Empty when the entry was imported without a repository and still waits to be linked. */
    val repoFullName: String get() = if (hasRepo) "$owner/$repo" else ""
    val hasRepo: Boolean get() = owner.isNotBlank() && repo.isNotBlank()
    val isInstalled: Boolean get() = installedVersionCode > 0L

    /**
     * 锁定行要显示的文件名。
     *
     * 锁定的文件名里带着版本号，直接展示 `pin.assetName` 会让这一行永远停在「装上去的那个版本」，
     * 看起来像库里不更新。匹配成功时用这次解析出来的文件（也就是点「更新」真正会装的包），
     * 只有变体丢失时才回退显示当初锁的文件名。
     */
    val pinLabel: String?
        get() = pin?.let { pinned ->
            if (pinState == PinState.MATCHED) {
                latestAssetName?.takeIf { it.isNotBlank() } ?: pinned.assetName
            } else {
                pinned.assetName
            }
        }

    /** Best known version of the installed build, for display and comparison. */
    val currentVersion: String?
        get() = installedVersionName?.takeIf { it.isNotBlank() } ?: installedTag

    /** Best known version of the newest release: real APK version first, inferred value second. */
    val latestVersion: String?
        get() = latestVersionName?.takeIf { it.isNotBlank() }
            ?: VersionMath.versionLabel(latestTag, latestAssetName)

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
 *
 * [ambiguous] 表示候选里有多个**同名仓库**（owner 不同），且头部候选没有明显优势。
 * 这种情况下排第一的那个没有任何理由更可信，静默取它等于替用户猜——猜错了会把版本一直跟到
 * 别人的仓库上（GitHub 上每个热门应用都有一堆同名 fork）。这类条目不带默认候选
 * （[chosen] = -1），也不会被自动入库，必须由 [AutoMatchItem.needsChoice] 走人工选择。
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
    val ambiguous: Boolean = false,
) {
    val chosenRepo: RepoSummary? get() = candidates.getOrNull(chosen)

    /** 歧义还在：既不能自动入库，也不该允许勾选后当成「待关联」草草入库。 */
    val needsChoice: Boolean get() = ambiguous && chosen < 0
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
enum class ThemeMode {
    /** 跟随系统的深色开关。 */
    SYSTEM,
    /** 始终浅色。 */
    LIGHT,
    /** 始终深色。 */
    DARK,
    /** 按用户设定的时间段深色，其余时间浅色。 */
    SCHEDULED,
}

@Serializable
enum class DarkStyle {
    /** 普通深色：深灰底，层级之间留一点亮度差。 */
    NORMAL,
    /** 纯黑：背景 #000000，OLED 省电且对比更强。 */
    PURE_BLACK,
}

@Serializable
data class AppSettings(
    val includePrerelease: Boolean = false,
    val autoCheckOnLaunch: Boolean = true,
    /** 同时下载安装包的数量上限（1..6）；超出上限的应用排队等待。 */
    val downloadConcurrency: Int = DEFAULT_DOWNLOAD_CONCURRENCY,
    /**
     * 用户看到的镜像顺序就是这一份，读盘时不再按默认列表重排。
     *
     * [knownMirrorIds] 记录「这个版本已经下发过的预设镜像」：只有真正新增的预设才会被补进列表，
     * 用户删掉的预设不会被读盘逻辑复活。
     */
    val mirrors: List<MirrorSetting> = emptyList(),
    val knownMirrorIds: List<String> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val darkStyle: DarkStyle = DarkStyle.NORMAL,
    /** 定时深色的起止时刻，单位是「当天第几分钟」（22*60 = 22:00）。支持跨零点。 */
    val darkStartMinute: Int = 22 * 60,
    val darkEndMinute: Int = 7 * 60,
    val floatingBottomBar: Boolean = true,
    /**
     * 主题色种子（ARGB，Long 避免 Int 符号问题）。[FOLLOW_SYSTEM_COLOR] 表示跟随系统壁纸取色，
     * 默认是 FlClash 的 iOS 蓝 #007AFF。
     */
    val primaryColor: Long = DEFAULT_PRIMARY_COLOR,
    /** 用户在主题色里自己添加的颜色，排在预设色之后；删除只能删这一批。 */
    val customColors: List<Long> = emptyList(),
    val colorStyle: CatColorStyle = CatColorStyle.VIVID,
    /**
     * 液态玻璃材质（Backdrop / AndroidLiquidGlass，对齐 FlClash / prism_ui `LiquidGlassStyle.pill`）：
     * 悬浮底栏采样页面内容做高斯模糊 + 圆角折射镜片 + 上下沿柔光 + 软投影；NONE 退化为实色胶囊，
     * ULTRA 对应 prism 的 haze 混合（更通透、轮廓更清楚，不做色散）。贴底栏不受影响。
     */
    val liquidGlassMode: LiquidGlassMode = LiquidGlassMode.STANDARD,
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
        /** 本次解析出的锁定状态，直接回填到 [TrackedApp.pinState]。 */
        val pinState: PinState = PinState.NONE,
        /**
         * 同一 Release 里与设备兼容的文件数 / 选中文件的下标。
         * 锁定指纹需要这两个值做「位置回退」，以前调用方写死 1，
         * 结果锁出来的 pin 没有指纹，后续只能靠 stableKey 猜。
         */
        val siblingCount: Int = 1,
        val pickedIndex: Int = 0,
        /** 更新判定的完整理由，仅用于故障日志里摊开「为什么判有 / 无更新」。 */
        val updateReason: String = "",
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
