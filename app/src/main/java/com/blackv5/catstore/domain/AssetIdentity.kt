package com.blackv5.catstore.domain

import com.blackv5.catstore.diagnostics.Diagnostics

/**
 * Asset identity that survives version bumps in the file name.
 *
 * A pinned name such as `catstore-1.4.2-arm64-v8a.apk` must still match
 * `catstore-1.5.0-arm64-v8a.apk` in the next release. Digits are therefore replaced by `#`,
 * but architecture tokens are masked first so `arm64-v8a` / `x86_64` stay intact.
 */
object AssetIdentity {
    private val ABI_TOKENS = listOf(
        "arm64-v8a",
        "armeabi-v7a",
        "aarch64",
        "arm64",
        "armeabi",
        "armv7",
        "x86_64",
        "x86-64",
        "amd64",
        "x64",
        "x86",
        "universal",
    )

    private val DIGITS = Regex("""\d+""")

    fun stableKey(name: String): String {
        var value = name.lowercase()
        val masked = mutableListOf<Pair<String, String>>()
        ABI_TOKENS.forEachIndexed { index, token ->
            if (value.contains(token)) {
                // 占位符里不能出现数字：下面的 DIGITS 会把数字一并换成 `#`，
                // 占位符就被改写、还原不回来，ABI 会悄悄丢掉（arm64 与 x86 撞成同一个 key）。
                // 用字母做占位符，`arm64-v8a` 与 `x86_64` 才能各自保留。
                val placeholder = "\u0001${('a' + index)}\u0002"
                value = value.replace(token, placeholder)
                masked += token to placeholder
            }
        }
        value = DIGITS.replace(value, "#")
        masked.forEach { (token, placeholder) -> value = value.replace(placeholder, token) }
        return value
    }

    /**
     * 文件 ABI。除 Android 常见写法（`arm64-v8a` / `x86_64`）外还要认桌面/跨平台构建里
     * 常见的 `amd64`（= x86_64）与 `armv7`（= armeabi-v7a）：FlClash 这类项目就用
     * `FlClash-0.9.6-pre.4-android-amd64.apk`，不认的话会被当成「无架构标记」按 universal
     * 处理 —— 模拟器上排不到最高优先级、列表里也不显示 ABI 标签，甚至和 armv7 包并列。
     */
    fun abiOf(name: String): String? {
        val value = name.lowercase()
        return when {
            "arm64-v8a" in value || "aarch64" in value || "arm64" in value -> "arm64"
            "armeabi-v7a" in value || "armeabi" in value || "armv7" in value -> "armv7"
            "x86_64" in value || "x86-64" in value || "amd64" in value || "x64" in value -> "x86_64"
            "x86" in value -> "x86"
            "universal" in value -> "universal"
            else -> null
        }
    }

    fun makePin(asset: ReleaseAsset, tag: String): AssetPin = AssetPin(
        assetName = asset.name,
        stableKey = stableKey(asset.name),
        assetId = asset.id,
        releaseTag = tag,
        digest = asset.digest,
        sizeBytes = asset.size,
        abi = abiOf(asset.name),
    )

    fun samePin(pin: AssetPin?, asset: ReleaseAsset): Boolean =
        pin != null && pin.effectiveKey() == stableKey(asset.name)
}

object AssetPicker {
    fun pick(assets: List<ReleaseAsset>, deviceAbis: List<String>): ReleaseAsset? {
        val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        if (apks.isEmpty()) return null
        return apks
            .filter { abiRank(it.name, deviceAbis) > 0 }
            .sortedWith(
                compareByDescending<ReleaseAsset> { abiRank(it.name, deviceAbis) }
                    // 同一 Release 里既有 `xxx-1.7.62-arm64-v8a.apk` 又有 `xxx_LATEST.apk` 时，
                    // 优先带版本号的那个：LATEST 这种名字没有版本信息，选它就只能退回 tag 猜版本。
                    .thenByDescending { VersionMath.hasVersionInName(it.name) }
                    .thenByDescending { flavorRank(it.name) }
                    .thenByDescending { it.size }
                    .thenBy { it.name.lowercase() },
            )
            .firstOrNull()
    }

    fun isCompatible(name: String, deviceAbis: List<String>): Boolean =
        name.endsWith(".apk", ignoreCase = true) && abiRank(name, deviceAbis) > 0

    fun abiRank(name: String, deviceAbis: List<String>): Int {
        val assetAbi = AssetIdentity.abiOf(name) ?: return 2
        if (assetAbi == "universal") return 2
        val devices = deviceAbis.mapNotNull(::canonicalDeviceAbi).toSet()
        if (devices.isEmpty()) return 2
        if (assetAbi in devices) return 3
        if (assetAbi == "armv7" && "arm64" in devices) return 1
        if (assetAbi == "x86" && "x86_64" in devices) return 1
        return 0
    }

    fun flavorRank(name: String): Int {
        val value = name.lowercase()
        return when {
            Regex("""(^|[^a-z0-9])debug([^a-z0-9]|$)""").containsMatchIn(value) -> 0
            Regex("""(^|[^a-z0-9])(nightly|snapshot|canary)([^a-z0-9]|$)""").containsMatchIn(value) -> 1
            Regex("""(^|[^a-z0-9])(alpha|beta|rc|preview)([^a-z0-9]|$)""").containsMatchIn(value) -> 2
            else -> 3
        }
    }

    fun canonicalDeviceAbi(raw: String): String? {
        val value = raw.lowercase()
        return when {
            value.contains("arm64") || value.contains("aarch64") -> "arm64"
            value.contains("armeabi") || value == "armv7" || value == "armv7a" -> "armv7"
            value.contains("x86_64") || value.contains("amd64") || value == "x64" || value == "x86-64" -> "x86_64"
            value.contains("x86") -> "x86"
            else -> null
        }
    }
}

object UpdateResolver {
    /**
     * 这个 Release 算不算预发布：GitHub 上勾了 `prerelease`，**或者** tag / 文件名带
     * `-pre`、`-beta`、`-rc`、`-alpha` 这类后缀。
     *
     * 只看 GitHub 勾选会漏掉一大类仓库：它们把预发布版当普通 Release 发，只在版本号上加
     * `-pre`（例如 `v2.4.0-pre`）。漏判的后果是关掉「包含预发布版本」也会把 pre 版推给用户。
     */
    fun isPrereleaseRelease(release: ReleaseInfo): Boolean {
        if (release.prerelease) return true
        if (VersionMath.isPrerelease(VersionMath.tagVersion(release.tag) ?: release.tag)) return true
        return release.assets.any { asset ->
            val version = VersionMath.versionFromName(asset.name) ?: return@any false
            VersionMath.isPrerelease(version)
        }
    }

    /**
     * Newest *version* first, publish time only as a tie-breaker. Sorting by `publishedAt` alone
     * breaks on backported patch releases: an older tag published later would win, and the app
     * would keep downloading the file the user already has.
     */
    private val NEWEST_FIRST = Comparator<ReleaseInfo> { left, right ->
        val leftVersion = VersionMath.tagVersion(left.tag)
        val rightVersion = VersionMath.tagVersion(right.tag)
        when {
            leftVersion != null && rightVersion != null -> {
                val byVersion = VersionMath.compare(rightVersion, leftVersion)
                if (byVersion != 0) byVersion else (right.publishedAt ?: 0L).compareTo(left.publishedAt ?: 0L)
            }

            leftVersion != null -> -1
            rightVersion != null -> 1
            else -> (right.publishedAt ?: 0L).compareTo(left.publishedAt ?: 0L)
        }
    }

    fun resolve(
        app: TrackedApp,
        releases: List<ReleaseInfo>,
        deviceAbis: List<String>,
        includePrerelease: Boolean,
    ): UpdateResolution {
        // 只在出口记一次：解析链有六种结局，逐处埋点容易漏，也可能为同一次解析写下
        // 互相矛盾的记录。日志里这条是排查「为什么提示更新 / 为什么说变体下线」的入口。
        val outcome = resolveOnce(app, releases, deviceAbis, includePrerelease)
        logResolution(app, outcome, releases, deviceAbis, includePrerelease)
        return outcome
    }

    private val STAMP: java.time.format.DateTimeFormatter = java.time.format.DateTimeFormatter
        .ofPattern("MM-dd HH:mm")
        .withZone(java.time.ZoneId.systemDefault())

    private fun stamp(at: Long?): String =
        if (at == null || at <= 0L) "—" else STAMP.format(java.time.Instant.ofEpochMilli(at))

    private fun shortDigest(digest: String?): String {
        val value = digest?.takeIf { it.isNotBlank() } ?: return "—"
        return if (value.length > 16) value.take(16) + "…" else value
    }

    private fun sizeText(bytes: Long): String = when {
        bytes <= 0L -> "—"
        bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
        bytes >= 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }

    private fun abiText(deviceAbis: List<String>): String {
        if (deviceAbis.isEmpty()) return "—"
        val canonical = deviceAbis.mapNotNull { AssetPicker.canonicalDeviceAbi(it) }.distinct()
        val suffix = if (canonical.isNotEmpty()) "（规范 ${canonical.joinToString("/")}）" else ""
        return deviceAbis.joinToString(", ") + suffix
    }

    private fun apkCount(release: ReleaseInfo): Int =
        release.assets.count { it.name.endsWith(".apk", ignoreCase = true) }

    private fun logResolution(
        app: TrackedApp,
        resolution: UpdateResolution,
        releases: List<ReleaseInfo>,
        deviceAbis: List<String>,
        includePrerelease: Boolean,
    ) {
        val who = "${app.displayName}(${app.packageName})"
        val env = "设备 ABI ${abiText(deviceAbis)} · 包含预发布 ${if (includePrerelease) "开" else "关"} · Release ${releases.size} 个"
        when (resolution) {
            is UpdateResolution.Target -> Diagnostics.info(
                "RESOLVE",
                "$who → ${resolution.tag} · ${resolution.asset.name} · " +
                    "${resolution.pinState} · ${if (resolution.isUpdate) "判定有更新" else "判定无需更新"}",
                buildString {
                    append(env)
                    append("\n已装 ${app.installedVersionName ?: "—"} (versionCode ${app.installedVersionCode})")
                    append("\n  来源 tag ${app.installedTag ?: "—"} · 发布时间 ${stamp(app.installedPublishedAt)} · digest ${shortDigest(app.installedDigest)}")
                    append("\n  忽略更新 ${if (app.ignoreUpdates) "是" else "否"} · 跳过 tag ${app.skippedReleaseTag ?: "—"}")
                    val pin = app.pin
                    if (pin != null) {
                        val fileAbi = AssetIdentity.abiOf(pin.assetName)
                        val effectiveAbi = pin.abi?.takeIf { it.isNotBlank() } ?: fileAbi
                        append("\n锁定 ${pin.assetName}")
                        append("\n  指纹 tokens=${pin.tokens} abi=${pin.abi ?: "—"}（文件名 ${fileAbi ?: "—"}，生效 ${effectiveAbi ?: "—"}） variant=${pin.variant ?: "—"} glob=${pin.glob ?: "—"}")
                        append("\n  位置 ${pin.pickedIndex ?: "—"}/${pin.siblingCount ?: "—"} · 回退旧版本 ${if (app.fallbackToOlderReleases) "开" else "关"}")
                    } else {
                        append("\n未锁定，按架构自动选择")
                    }
                    append("\n候选 ${resolution.tag} · ${resolution.asset.name} · ${resolution.pinState} · 选中 #${resolution.pickedIndex}/${resolution.siblingCount}")
                    append("\n  文件名版本 ${VersionMath.versionFromName(resolution.asset.name) ?: "—"} · tag 版本 ${VersionMath.tagVersion(resolution.tag) ?: "—"} · 基础版本 ${VersionMath.baseVersion(VersionMath.pickVersion(resolution.tag, resolution.asset.name)) ?: "—"}")
                    append("\n  发布 ${stamp(resolution.publishedAt)} · GitHub prerelease=${if (releaseIsPrerelease(releases, resolution.tag)) "是" else "否"} · 综合判定预发布=${if (resolution.prerelease) "是" else "否"}")
                    append("\n  digest ${shortDigest(resolution.asset.digest)} · 大小 ${sizeText(resolution.asset.size)}")
                    if (resolution.pinState == PinState.INCOMPATIBLE) {
                        append("\n  ⚠ 锁定变体仍存在，但本机装不了：文件 abi=${AssetIdentity.abiOf(resolution.asset.name) ?: "—"}，设备 ${abiText(deviceAbis)}")
                    }
                    append("\n更新判定 ${if (resolution.isUpdate) "有更新" else "无需更新"} · ${resolution.updateReason.ifBlank { "—" }}")
                    val release = releases.firstOrNull { VersionMath.tagsEqual(it.tag, resolution.tag) }
                    val apks = release?.assets?.filter { it.name.endsWith(".apk", ignoreCase = true) }.orEmpty()
                    if (apks.isNotEmpty()) {
                        append("\n本版 APK ${apks.size} 个（✓ 兼容本机 · ★ 选中）：")
                        apks.take(12).forEach { item ->
                            val fits = AssetPicker.isCompatible(item.name, deviceAbis)
                            val mark = if (item.name == resolution.asset.name) " ★选中" else ""
                            append("\n  ${if (fits) "✓" else "✗"} ${item.name} · abi=${AssetIdentity.abiOf(item.name) ?: "通用"} · ${sizeText(item.size)}$mark")
                        }
                    }
                    append("\n近期 Release：")
                    releases.filter { !it.draft }.sortedWith(NEWEST_FIRST).take(5).forEach { item ->
                        val isPre = isPrereleaseRelease(item)
                        val filtered = !includePrerelease && isPre
                        append("\n  ${item.tag} · 预发布 ${if (isPre) "是" else "否"}${if (item.prerelease) "(GitHub 勾选)" else ""} · ${stamp(item.publishedAt)} · APK ${apkCount(item)} 个${if (filtered) " · 已被预发布过滤" else ""}")
                    }
                },
            )

            is UpdateResolution.PinMissing -> Diagnostics.warn(
                "RESOLVE",
                "$who → 锁定文件在整个候选窗口里都找不到",
                buildString {
                    append(env)
                    append("\n锁定 ${resolution.expectedName}")
                    val pin = app.pin
                    if (pin != null) {
                        append("\n  指纹 tokens=${pin.tokens} abi=${pin.abi ?: "—"}（文件名 ${AssetIdentity.abiOf(pin.assetName) ?: "—"}） variant=${pin.variant ?: "—"} glob=${pin.glob ?: "—"}")
                        append("\n  位置 ${pin.pickedIndex ?: "—"}/${pin.siblingCount ?: "—"}")
                    }
                    append("\n已装 ${app.installedVersionName ?: "—"} (versionCode ${app.installedVersionCode}) · 来源 tag ${app.installedTag ?: "—"}")
                    append("\n回退旧版本 ${if (app.fallbackToOlderReleases) "开启" else "关闭"}")
                    append("\n近期 Release：")
                    releases.filter { !it.draft }.sortedWith(NEWEST_FIRST).take(4).forEach { item ->
                        append("\n  ${item.tag} · 预发布 ${if (isPrereleaseRelease(item)) "是" else "否"} · ${stamp(item.publishedAt)} · APK ${apkCount(item)} 个")
                        item.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }.take(8).forEach { asset ->
                            append("\n    ${asset.name} · abi=${AssetIdentity.abiOf(asset.name) ?: "通用"}")
                        }
                    }
                },
            )

            UpdateResolution.NoRelease -> Diagnostics.warn(
                "RESOLVE",
                "$who → 仓库没有可用 Release",
                buildString {
                    append(env)
                    append("\n草稿 ${releases.count { it.draft }} 个")
                    val pre = releases.count { !it.draft && isPrereleaseRelease(it) }
                    append("\n预发布 $pre 个" + if (!includePrerelease && pre > 0) "（包含预发布已关闭 → 全部被过滤）" else "")
                    val recent = releases.filter { !it.draft }.sortedWith(NEWEST_FIRST).take(5)
                    if (recent.isNotEmpty()) {
                        append("\n近期 Release：")
                        recent.forEach { item ->
                            append("\n  ${item.tag} · 预发布 ${if (isPrereleaseRelease(item)) "是" else "否"}（GitHub prerelease=${if (item.prerelease) "是" else "否"}） · ${stamp(item.publishedAt)} · APK ${apkCount(item)} 个")
                        }
                    }
                },
            )

            UpdateResolution.NoCompatibleAsset -> Diagnostics.warn(
                "RESOLVE",
                "$who → 最新版本里没有与本机架构兼容的 APK",
                buildString {
                    append(env)
                    append("\n设备 ABI 之外的候选都被架构过滤掉了；若锁定的是别的架构，这属于正常结果")
                    releases.filter { !it.draft }.sortedWith(NEWEST_FIRST).take(3).forEach { item ->
                        append("\n  ${item.tag}（预发布 ${if (isPrereleaseRelease(item)) "是" else "否"}）：")
                        val apks = item.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
                        if (apks.isEmpty()) append("\n    无 APK")
                        apks.take(8).forEach { asset ->
                            val fits = AssetPicker.isCompatible(asset.name, deviceAbis)
                            append("\n    ${asset.name} · abi=${AssetIdentity.abiOf(asset.name) ?: "通用"} · ${if (fits) "兼容" else "不兼容"}")
                        }
                    }
                },
            )
        }
    }

    private fun releaseIsPrerelease(releases: List<ReleaseInfo>, tag: String): Boolean =
        releases.firstOrNull { VersionMath.tagsEqual(it.tag, tag) }?.let { isPrereleaseRelease(it) } ?: false

    private fun resolveOnce(
        app: TrackedApp,
        releases: List<ReleaseInfo>,
        deviceAbis: List<String>,
        includePrerelease: Boolean,
    ): UpdateResolution {
        val usable = releases
            .asSequence()
            .filter { !it.draft }
            .filter { includePrerelease || !isPrereleaseRelease(it) }
            .sortedWith(NEWEST_FIRST)
            .toList()

        if (usable.isEmpty()) return UpdateResolution.NoRelease

        val pin = app.pin
        // 有锁定且没开「回退旧版本」时只看最新 Release：变体在新版里没了就要如实报出来，
        // 而不是悄悄退到还在提供它的那个老版本、让界面一直显示「已是最新」。
        val candidates = if (pin != null && !app.fallbackToOlderReleases) usable.take(1) else usable

        for (release in candidates) {
            // 「全部 APK」与「设备能装的 APK」必须分开看：锁定的变体可能仍在正常发布，
            // 只是当前设备装不了（换了设备、模拟器架构不同），那种情况不能报成「变体已下线」。
            val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            val compatible = apks.filter { AssetPicker.isCompatible(it.name, deviceAbis) }
            if (compatible.isEmpty()) continue

            val releasePre = isPrereleaseRelease(release)
            if (pin == null) {
                val asset = AssetPicker.pick(compatible, deviceAbis) ?: continue
                val decision = decideUpdate(app, release.tag, release.publishedAt, releasePre, asset)
                return UpdateResolution.Target(
                    tag = release.tag,
                    publishedAt = release.publishedAt,
                    prerelease = releasePre,
                    asset = asset,
                    isUpdate = decision.isUpdate,
                    pinState = PinState.NONE,
                    siblingCount = compatible.size,
                    pickedIndex = compatible.indexOf(asset),
                    updateReason = decision.reason,
                )
            }

            // 四层指纹：词元集 → glob → 变体串 → stableKey，都落空再退到位置 / 词干+架构 / 架构 / 词干回退。
            // 只有一个候选文件、且架构与锁定的一致时不存在歧义，直接认作同一个变体 ——
            // 否则「唯一文件」也会被报成「锁定变体已下线」，这正是用户看到的那条错误提示。
            // 架构都不一样（锁的是 armv7、新 Release 只剩 x86_64）时仍算变体丢失。
            val single = compatible.singleOrNull()
            val singleMatchesPin = single != null &&
                (pin.abi.isNullOrBlank() || AssetIdentity.abiOf(single.name) == pin.abi)
            val matched = if (singleMatchesPin) {
                single
            } else {
                resolvePinned(compatible, pin, release.tag)
            }
            if (matched != null) {
                val decision = decideUpdate(app, release.tag, release.publishedAt, releasePre, matched)
                return UpdateResolution.Target(
                    tag = release.tag,
                    publishedAt = release.publishedAt,
                    prerelease = releasePre,
                    asset = matched,
                    isUpdate = decision.isUpdate,
                    pinState = PinState.MATCHED,
                    siblingCount = compatible.size,
                    pickedIndex = compatible.indexOf(matched),
                    updateReason = decision.reason,
                )
            }

            // 设备兼容子集里没找到 → 放到「全部 APK」里再找一次。
            // 找到了说明变体还在发布，只是当前设备装不了，如实标成 INCOMPATIBLE，
            // 而不是 fail-open 随便装一个别的文件再骗用户说「变体已不提供」。
            val outside = resolvePinned(apks, pin, release.tag)
            if (outside != null) {
                val fits = AssetPicker.isCompatible(outside.name, deviceAbis)
                val decision = decideUpdate(app, release.tag, release.publishedAt, releasePre, outside)
                return UpdateResolution.Target(
                    tag = release.tag,
                    publishedAt = release.publishedAt,
                    prerelease = releasePre,
                    asset = outside,
                    isUpdate = fits && decision.isUpdate,
                    pinState = if (fits) PinState.MATCHED else PinState.INCOMPATIBLE,
                    siblingCount = if (fits) compatible.size else apks.size,
                    pickedIndex = if (fits) compatible.indexOf(outside).coerceAtLeast(0) else apks.indexOf(outside),
                    updateReason = if (fits) decision.reason else
                        "锁定变体 abi=${AssetIdentity.abiOf(outside.name) ?: "—"} 不在本机兼容范围（设备 ${abiText(deviceAbis)}）→ 标记 INCOMPATIBLE，不判定更新",
                )
            }

            // fail-open：指纹对不上时仍然选一个能装的文件，但把状态标成 STALE，
            // 让界面提示「锁定的变体已下线」，用户可以选择重选或解锁跟随最新。
            val fallbackPool = VariantIdentity.filterByPackageFlavor(compatible, app.packageName)
            val auto = AssetPicker.pick(fallbackPool, deviceAbis) ?: continue
            val decision = decideUpdate(app, release.tag, release.publishedAt, releasePre, auto)
            return UpdateResolution.Target(
                tag = release.tag,
                publishedAt = release.publishedAt,
                prerelease = releasePre,
                asset = auto,
                isUpdate = decision.isUpdate,
                pinState = PinState.STALE,
                siblingCount = compatible.size,
                pickedIndex = compatible.indexOf(auto),
                updateReason = "锁定指纹未命中任何候选，fail-open 按架构改选 ${auto.name}；${decision.reason}",
            )
        }

        return if (pin != null) {
            UpdateResolution.PinMissing(pin.assetName)
        } else {
            UpdateResolution.NoCompatibleAsset
        }
    }

    /**
     * 按锁定指纹在一批候选文件里定位同一个变体：指纹四层 → 位置 → 词干+架构 → 架构 → 词干。
     *
     * 顺序是有讲究的：越靠前越精确。`resolveByStemAndAbi` 排在纯架构 / 纯词干之前，
     * 因为「一个仓库两条产品线」时（ani / ani-tv）只有两者合起来才唯一。
     */
    private fun resolvePinned(assets: List<ReleaseAsset>, pin: AssetPin, tag: String?): ReleaseAsset? {
        // 旧记录里的 abi 可能是按老规则算出来的空值（比如当时还不认识 amd64 / armv7），
        // 回退层按文件名当场重算，别让一条过期字段把整个变体匹配链废掉。
        val abi = pin.abi?.takeIf { it.isNotBlank() } ?: AssetIdentity.abiOf(pin.assetName)
        return VariantIdentity.resolvePreferredAsset(assets, pin, tag)
            ?: VariantIdentity.resolveBySamePosition(assets, pin.pickedIndex, pin.siblingCount)
            ?: VariantIdentity.resolveByStemAndAbi(assets, pin.assetName, abi)
            ?: VariantIdentity.resolveByAbi(assets, abi)
            ?: VariantIdentity.resolveByStem(assets, pin.assetName)
    }

    /**
     * Whether [asset] from [release] is newer than what the device currently runs.
     *
     * 版本比较的优先级：
     * 1. 能解析出「已安装版本」和「候选版本」时，只比数字，时间戳不参与；
     * 2. 版本相同：仅当 tag 相同且文件 digest 变化（同版本重传）才算更新。
     *    预发布 Release 与已安装的同一版本号不再当成更新 —— 否则打开「包含预发布版本」
     *    之后，`2.0.0-beta` 会一直提示覆盖已装的 `2.0.0`；
     * 3. 解析不出来时退回 tag 相同性 + 发布时间，避免拿日期 tag 当版本比较。
     */
    fun isUpdate(app: TrackedApp, release: ReleaseInfo, asset: ReleaseAsset): Boolean =
        isUpdate(app, release.tag, release.publishedAt, isPrereleaseRelease(release), asset)

    fun isUpdate(
        app: TrackedApp,
        tag: String,
        publishedAt: Long?,
        prerelease: Boolean,
        asset: ReleaseAsset,
    ): Boolean = decideUpdate(app, tag, publishedAt, prerelease, asset).isUpdate

    /** 更新判定结果 + 可读理由：故障日志里要看到走的是哪条分支，而不只是有 / 无更新。 */
    data class UpdateDecision(val isUpdate: Boolean, val reason: String)

    fun decideUpdate(
        app: TrackedApp,
        tag: String,
        publishedAt: Long?,
        prerelease: Boolean,
        asset: ReleaseAsset,
    ): UpdateDecision {
        fun yes(reason: String) = UpdateDecision(true, reason)
        fun no(reason: String) = UpdateDecision(false, reason)

        // 用户单独忽略了这个应用的更新：任何候选都判否，只刷新最新版本信息。
        // 放在最前面：与跳过某个版本、锁定、预发布等规则无关，恢复后按原规则重新判定。
        if (app.ignoreUpdates) {
            return no("该应用已被单独忽略更新（ignoreUpdates=true）")
        }

        // 用户主动跳过的版本：同一 tag 再出现时一律不再提示。
        // 出现比它更新的版本后由 checkOne 清掉跳过标记。
        if (app.skippedReleaseTag != null && VersionMath.tagsEqual(tag, app.skippedReleaseTag)) {
            return no("候选 tag $tag 已被用户跳过（skippedReleaseTag=${app.skippedReleaseTag}）")
        }

        val neverInstalled = app.installedVersionCode <= 0L &&
            app.installedTag.isNullOrBlank() &&
            app.installedVersionName.isNullOrBlank()
        if (neverInstalled) return yes("本机无安装记录（versionCode/tag/versionName 全空）→ 视为可安装")

        // 装的/候选是同一个文件（digest 一致）时，tag 说什么都不算新版本。
        // 这条是「无限更新」的兜底：tag 与文件版本不一致的仓库（OMniDownload）在装完之后
        // 若仍按 tag 比较会一直提示更新，而实际上文件根本没变。
        if (!digestChanged(app, asset) && app.installedDigest != null && asset.digest != null) {
            return no("候选与已装文件 digest 相同（${shortDigest(asset.digest)}）→ 同一个文件，不算更新")
        }

        // 已安装版本以系统报告的 versionName 为准，tag 只在 versionName 不可用时兜底。
        // 以前把 tag 也塞进 max() 里，等于让「发布者随手写的 tag」参与真实版本比较，
        // tag 虚高的仓库（v1.7.65 里装的是 1.7.62）会把后续正常版本全判成「不需要更新」。
        val current = app.installedVersionName?.takeIf { VersionMath.isVersionLike(it) }
            ?: VersionMath.tagVersion(app.installedTag)
        val candidate = VersionMath.pickVersion(tag, asset.name)

        if (candidate != null && current != null) {
            val delta = VersionMath.compare(candidate, current)
            if (delta != 0) {
                if (delta > 0) return yes("版本比较 候选 $candidate > 已装 $current")
                // 候选是预发布、已装 versionName 恰好是它的基础版本号：Flutter 系 APK 的
                // versionName 不带预发布后缀（FlClash 的 0.9.6-pre.4 装出来仍报 0.9.6，
                // 只有 versionCode 与 tag 区分 pre 序号）。按 semver 0.9.6 > 0.9.6-pre.4
                // 会永远判成「无需更新」，这里改看当初真正装的那个 Release。
                val base = VersionMath.baseVersion(candidate)
                if (prerelease && base != null && VersionMath.compare(current, base) == 0) {
                    return installedPrereleaseNewer(app, tag, publishedAt, candidate)
                }
                return no("版本比较 候选 $candidate < 已装 $current，且已装 versionName 不是候选的基础版本号（或候选非预发布）→ 不算更新")
            }
            // 数字相同：先用构建号（Flutter 的 `2.2.0+5598`）区分同版本的不同构建。
            // 已装 versionName 形如 `2.2.1-217fb54f5` 时，build 号没写进 versionName，而是在
            // versionCode 里（PiliPlus 的 +5655 就是 git rev-list 计数）。此时用系统报告的值补齐，
            // 否则「同版本重建」只能靠 digest 猜，digest 缺失时就永远判不出新构建。
            val candidateBuild = VersionMath.buildFromName(asset.name)
            val installedBuild = VersionMath.buildOf(app.installedVersionName)
                ?: app.installedVersionCode.takeIf {
                    it > 0L && VersionMath.hasCommitSuffix(app.installedVersionName)
                }
            if (candidateBuild != null && installedBuild != null) {
                return if (candidateBuild > installedBuild) {
                    yes("版本相同 $candidate，构建号 候选 $candidateBuild > 已装 $installedBuild")
                } else {
                    no("版本相同 $candidate，构建号 候选 $candidateBuild ≤ 已装 $installedBuild")
                }
            }
            // 预发布 Release 与已装版本同号时不算更新，否则打开「包含预发布」会一直提示覆盖。
            if (prerelease) return no("版本相同 $candidate 且候选是预发布 → 与已装同号，不算更新")
            // 同一个 tag 重新上传了文件：digest 上面已经确认变化，算更新。
            if (VersionMath.tagsEqual(tag, app.installedTag)) {
                return if (digestChanged(app, asset)) {
                    yes("版本相同 $candidate、tag 相同 $tag，digest 变化（已装 ${shortDigest(app.installedDigest)} → 候选 ${shortDigest(asset.digest)}）")
                } else {
                    no("版本相同 $candidate、tag 相同 $tag，digest 未变化或缺失")
                }
            }
            // 走到这里只剩「版本号相同、构建号单边缺失」的情况。
            return if (digestChanged(app, asset)) {
                yes("版本相同 $candidate、tag 不同（已装来源 ${app.installedTag ?: "—"} → 候选 $tag），digest 变化")
            } else {
                no("版本相同 $candidate、tag 不同（已装来源 ${app.installedTag ?: "—"} → 候选 $tag），digest 未变化或缺失")
            }
        }

        if (candidate == null) {
            // 两侧都没有可用版本号：tag 相同就靠 digest，不同再看发布时间。
            if (VersionMath.tagsEqual(tag, app.installedTag)) {
                return if (digestChanged(app, asset)) {
                    yes("候选版本号解析不出；tag 与已装来源相同 $tag，digest 变化")
                } else {
                    no("候选版本号解析不出；tag 与已装来源相同 $tag，digest 未变化或缺失")
                }
            }
            if (prerelease && VersionMath.tagsEqual(tag, app.installedVersionName)) {
                return no("候选版本号解析不出；预发布 tag $tag 与已装 versionName 相同")
            }
            val installedAt = app.installedPublishedAt
            return if (installedAt == null || (publishedAt != null && publishedAt > installedAt)) {
                yes("候选版本号解析不出；来源 tag 不同（${app.installedTag ?: "—"} → $tag），发布时间 ${stamp(installedAt)} → ${stamp(publishedAt)}")
            } else {
                no("候选版本号解析不出；来源 tag 不同但发布时间 ${stamp(installedAt)} ≥ ${stamp(publishedAt)} 或缺失")
            }
        }

        // 有候选版本但没有可比较的已装版本：先看发布时间，其次看 digest / tag。
        val installedAt = app.installedPublishedAt
        if (installedAt != null && publishedAt != null) {
            return if (publishedAt > installedAt) {
                yes("已装版本号不可比较（versionName=${app.installedVersionName ?: "—"}）；发布时间 ${stamp(installedAt)} → ${stamp(publishedAt)}，之后发布")
            } else {
                no("已装版本号不可比较；发布时间 ${stamp(installedAt)} ≥ ${stamp(publishedAt)}，不算更新")
            }
        }
        return if (digestChanged(app, asset) || !VersionMath.tagsEqual(tag, app.installedTag)) {
            yes("已装版本号不可比较；digest 变化或 tag 不同（已装来源 ${app.installedTag ?: "—"} → 候选 $tag）")
        } else {
            no("已装版本号不可比较；digest 未变且 tag 相同 $tag")
        }
    }

    /**
     * 已装 versionName 只剩基础版本（`0.9.6`）、候选是同号预发布（`0.9.6-pre.4`）时的补充判定。
     *
     * 依据是当初安装的来源（[TrackedApp.installedTag] / 锁定的文件名）：
     * - 来源是同号预发布（`v0.9.6-pre.2`）：比预发布序号，pre.4 更新；
     * - 来源 tag 不可信（只是导入时抄的 versionName 快照）或不是同号预发布，但锁定文件本身
     *   就是同号预发布时，以锁定文件的版本为准 —— 导入的 FlClash 记录 `installedTag`
     *   存的是 versionName `0.9.6`，不这样兜底会把 pre.2 → pre.4 永远判否；
     * - 来源是正式版（`v0.9.6`，且锁定文件不是预发布）：正式版比同号预发布新，不提示更新；
     * - 来源都拿不到：退回安装时间判断，仍拿不到就保守判否 —— 宁可漏一次，也不能循环提示更新。
     */
    private fun installedPrereleaseNewer(
        app: TrackedApp,
        candidateTag: String,
        publishedAt: Long?,
        candidate: String,
    ): UpdateDecision {
        val base = VersionMath.baseVersion(candidate)
            ?: return UpdateDecision(false, "候选 $candidate 取不到基础版本号 → 保守判否")
        val candidateVersion = VersionMath.tagVersion(candidateTag) ?: candidate
        val head = "已装 versionName 只剩基础版本 $base、候选 $candidate 是同号预发布 → 改看当初的安装来源"
        val served = VersionMath.tagVersion(app.installedTag)
        val pinned = VersionMath.versionFromName(app.pin?.assetName)
        val pinIsPre = pinned != null &&
            VersionMath.baseVersion(pinned) == base &&
            VersionMath.isPrerelease(pinned)

        if (served != null && VersionMath.baseVersion(served) == base && VersionMath.isPrerelease(served)) {
            val newer = VersionMath.compare(candidateVersion, served) > 0
            return UpdateDecision(
                newer,
                "$head：来源 tag ${app.installedTag} 为同号预发布 → 比较 tag 版本 $candidateVersion vs $served → ${if (newer) "有更新" else "不算更新"}",
            )
        }
        if (pinIsPre) {
            val servedNote = when {
                served == null -> "来源 tag 缺失或不可解析"
                VersionMath.tagsEqual(app.installedTag, app.installedVersionName) ->
                    "来源 tag ${app.installedTag} 与 versionName 相同（只是版本号快照，不是真实 Release tag）"
                else -> "来源 tag ${app.installedTag} 不是同号预发布"
            }
            val newer = VersionMath.compare(candidateVersion, pinned) > 0
            return UpdateDecision(
                newer,
                "$head：$servedNote → 改用锁定文件版本 $pinned → 比较 $candidateVersion vs $pinned → ${if (newer) "有更新" else "不算更新"}",
            )
        }
        if (served != null) {
            if (VersionMath.baseVersion(served) != base) {
                return UpdateDecision(
                    false,
                    "$head：来源 tag ${app.installedTag} 的基础版本与候选不一致，也没有同号预发布锁定文件 → 不算更新",
                )
            }
            return UpdateDecision(
                false,
                "$head：来源 tag ${app.installedTag} 是同号正式版，正式版优先于预发布、不降级 → 不算更新",
            )
        }
        val installedAt = app.installedPublishedAt
        if (installedAt != null && publishedAt != null) {
            val newer = publishedAt > installedAt
            return UpdateDecision(
                newer,
                "$head：无来源 tag、无同号预发布锁定文件 → 退回发布时间 ${stamp(installedAt)} vs ${stamp(publishedAt)} → ${if (newer) "有更新" else "不算更新"}",
            )
        }
        return UpdateDecision(false, "$head：无来源 tag / 同号预发布锁定文件 / 发布时间 → 保守判否")
    }

    /**
     * 跳过的版本被更新的版本取代后，跳过标记应该失效。
     * 只看 tag 里的版本数字：`v1.7.65` → `v1.7.66` 就算取代，日期型 tag 也能比较。
     */
    fun skipSuperseded(skippedTag: String?, candidateTag: String?): Boolean {
        if (skippedTag.isNullOrBlank() || candidateTag.isNullOrBlank()) return false
        if (VersionMath.tagsEqual(skippedTag, candidateTag)) return false
        val skipped = VersionMath.tagVersion(skippedTag) ?: return false
        val candidate = VersionMath.tagVersion(candidateTag) ?: return false
        return VersionMath.compare(candidate, skipped) > 0
    }

    private fun digestChanged(app: TrackedApp, asset: ReleaseAsset): Boolean {
        val candidateDigest = asset.digest ?: return false
        val installedDigest = app.installedDigest ?: return false
        return !candidateDigest.equals(installedDigest, ignoreCase = true)
    }
}
