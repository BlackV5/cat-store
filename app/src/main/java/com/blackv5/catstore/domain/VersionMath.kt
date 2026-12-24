package com.blackv5.catstore.domain

/**
 * Small, deterministic version comparison used for release tags and asset names. It intentionally
 * does not try to be a full semver library: it only needs to answer "is the candidate newer than
 * installed" without inventing a version that does not exist.
 *
 * Assumption/constraint: GitHub gives no versionName before the APK is downloaded, so the only
 * pre-download signals are the tag and the asset file name. Both are treated as *hints*: the real
 * version always comes from the APK itself once the file is on disk (see ApkInspector).
 */
object VersionMath {
    private val PREFIX = Regex(
        """^(?:refs/tags/)?(?:version|release|app|build|ver)?[\s._/-]*""",
        RegexOption.IGNORE_CASE,
    )
    private val CALVER = Regex("""^((?:19|20)\d{2})-(\d{1,2})-(\d{1,2})(.*)$""")

    /** ABI / 架构标记，必须先抠掉，否则 `arm64-v8a` 里的 8 会被当成版本。 */
    private val ABI_NOISE = Regex(
        """(?i)(arm64-v8a|armeabi-v7a|aarch64|arm64|armeabi|x86_64|x86|universal|nodpi|noarch)""",
    )

    /** `1080p`、`2k`、`4k`、`240dpi` 这类分辨率/密度标记不是版本。 */
    private val RESOLUTION_NOISE = Regex("""(?i)(\d{3,4}[pPK])|(\d{2,3}\s?dpi)""")

    /**
     * 平台标记不是版本后缀。`FlClash-0.9.5-android-arm64.apk` 里的 `-android` 以前被
     * DOTTED 的预发布后缀分支吞掉，版本号解析成 `0.9.5-android`：界面上显示「0.9.5-android」，
     * 比较时又被当成 `0.9.5` 的预发布（比 0.9.5 小），和已装的 0.9.5 判成「不需要更新」。
     * 这类词要先当噪声抠掉，剩下的后缀才是真正的预发布标记（`-pre.4`、`-beta.2`）。
     */
    private val PLATFORM_NOISE = Regex(
        """(?i)(?<![a-z0-9])(android|linux|windows|win|macos|osx|darwin|desktop|ios)(?![a-z0-9])""",
    )

    /** `20240101`、`2024-01-01`、`2024.01.01` 是日期戳，把它们从候选里排除。 */
    private val DATE_NOISE = Regex("""(?<!\d)((?:19|20)\d{6}|(?:19|20)\d{2}[-_.]\d{1,2}[-_.]\d{1,2})(?!\d)""")

    /**
     * 文件名里的版本号：只接受「点/下划线分段」的数字串（至少两段），可以带 `-beta.1` 之类的
     * 预发布后缀。单段数字（`1`、`2024`、`1080`）一律不当版本，这是 piliplus、OMniDownload
     * 这类命名的误判来源。
     */
    private val DOTTED = Regex(
        """(?<![\d.])(\d{1,3}(?:[._]\d{1,3}){1,3})(-[A-Za-z][\w.]*)?(?!\d|\.\d)""",
    )

    /** `v2`、`_v12` 这种只有主版本的写法，作为最后兜底。 */
    private val SINGLE = Regex("""(?i)(?<![a-z0-9])v(\d{1,2})(?![\d])""")

    fun normalize(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var value = raw.trim().removePrefix("refs/tags/").trim()
        value = value.substringBefore('+').trim()
        value = value.removePrefix("v").removePrefix("V").trim()
        value = PREFIX.replace(value, "").trim().trimStart('-', '_', '.')
        CALVER.matchEntire(value)?.let { match ->
            value = "${match.groupValues[1]}.${match.groupValues[2]}.${match.groupValues[3]}${match.groupValues[4]}"
        }
        return value
    }

    /**
     * A tag is only trusted as a version when it really looks like one. Date-stamped tags such as
     * `20240101` parse as a huge number and would always beat the real version from the file name,
     * which is exactly the `piliplus` / `OMniDownload` failure mode.
     */
    fun isVersionLike(raw: String?): Boolean {
        val value = normalize(raw)
        if (value.isEmpty()) return false
        val core = value.substringBefore('-')
        val parts = core.split('.', '_')
        if (parts.isEmpty() || parts.size > 4) return false
        val numbers = parts.map { it.toIntOrNull() ?: return false }
        // 首段 >= 100 基本可以确定是年份或构建号，而不是主版本号。
        if (numbers[0] >= 100) return false
        if (numbers.size == 1) return numbers[0] < 100
        return numbers.drop(1).all { it <= 9999 }
    }

    fun compare(a: String?, b: String?): Int {
        val left = normalize(a).lowercase()
        val right = normalize(b).lowercase()
        if (left == right) return 0

        val parsedLeft = parse(left)
        val parsedRight = parse(right)
        if (parsedLeft != null && parsedRight != null) {
            val max = maxOf(parsedLeft.numbers.size, parsedRight.numbers.size)
            for (index in 0 until max) {
                val l = parsedLeft.numbers.getOrElse(index) { 0L }
                val r = parsedRight.numbers.getOrElse(index) { 0L }
                if (l != r) return l.compareTo(r)
            }
            return comparePreRelease(parsedLeft.preRelease, parsedRight.preRelease)
        }
        return left.compareTo(right)
    }

    fun isNewer(candidate: String?, current: String?): Boolean {
        if (candidate.isNullOrBlank() || current.isNullOrBlank()) return false
        if (!isComparable(candidate) || !isComparable(current)) return false
        return compare(candidate, current) > 0
    }

    fun isComparable(raw: String?): Boolean {
        val value = normalize(raw)
        return value.isNotEmpty() && parse(value.lowercase()) != null
    }

    /** The version a release tag carries, or `null` when the tag is not a version. */
    fun tagVersion(tag: String?): String? {
        if (tag.isNullOrBlank()) return null
        val value = normalize(tag)
        return value.takeIf { isVersionLike(it) && isComparable(it) }
    }

    /**
     * The version embedded in an asset file name.
     *
     * Only dot-separated numbers are accepted, after stripping ABI, resolution and date noise.
     * Anything else falls through to `null` so the caller can fall back to publish time instead of
     * comparing against a made-up number.
     */
    fun versionFromName(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val base = name.substringBeforeLast('.').ifEmpty { name }
        val cleaned = base
            .replace(ABI_NOISE, " ")
            .replace(RESOLUTION_NOISE, " ")
            .replace(DATE_NOISE, " ")
            .replace(PLATFORM_NOISE, " ")
        DOTTED.findAll(cleaned).forEach { match ->
            val token = match.groupValues[1] + match.groupValues[2]
            acceptToken(token)?.let { return it }
        }
        return SINGLE.find(cleaned)?.groupValues?.getOrNull(1)?.let { single ->
            normalize(single).takeIf { isComparable(it) }
        }
    }

    /**
     * Best known version for a release: **the asset file name first**, the tag second.
     *
     * Why the file name wins: the tag is whatever the maintainer typed, while the file name is
     * produced by the build and is therefore much closer to the `versionName` baked into the APK.
     * OMniDownload is the textbook case — tag `v1.7.65` ships `OmniDownloader-1.7.62-arm64-v8a.apk`,
     * so trusting the tag makes the library advertise 1.7.65 while every install lands 1.7.62,
     * and the app can never reach "up to date" (infinite update loop). PiliPlus does the same
     * thing in the other direction: tag `2.2.0.2` with a `2.2.0+5598` artifact.
     */
    fun pickVersion(tag: String?, assetName: String?): String? =
        versionFromName(assetName) ?: tagVersion(tag)

    /**
     * 版本号的「基础部分」：去掉 `-pre.4`、`-beta.2`、`-<commit>` 这类后缀。
     * 用来识别「已装 versionName 和候选预发布版本同属一个基础版本」的歧义场景。
     */
    fun baseVersion(raw: String?): String? {
        val value = normalize(raw)
        if (value.isEmpty()) return null
        val base = value.substringBefore('-')
        return base.takeIf { isComparable(it) }
    }

    /**
     * 文件名里的构建号，兼容两种写法：
     * - Flutter 的 `2.2.1+5655`；
     * - 紧跟版本号的 `2.2.1-5655` / `2.2.1_5655`（同时存在的 `-217fb54f5` 这类 commit hash 不会被当成构建号：
     *   hash 里带字母，纯数字段才算）。
     *
     * 只在「候选带构建号、已装不带」时用于显示与提示，绝不单独拿它判定更新
     * （PiliPlus 的 APK versionName 是 `2.2.1`，文件名却是 `2.2.1-217fb54f5+5655`，
     * 单边有构建号就判更新会让它永远提示有新版本）。
     */
    fun buildFromName(name: String?): Long? {
        if (name.isNullOrBlank()) return null
        val base = name.substringBeforeLast('.', name)
        val plus = base.lastIndexOf('+')
        if (plus >= 0) {
            base.substring(plus + 1).takeWhile { it.isDigit() }.toLongOrNull()?.let { return it }
        }
        val version = versionFromName(name) ?: return null
        val core = version.substringBefore('+')
        val at = base.indexOf(core)
        if (at < 0) return null
        val tail = base.substring(at + core.length)
        tail.split('-', '_', '+', '.').filter { it.isNotBlank() }.forEach { token ->
            if (token.all { it.isDigit() }) {
                return token.takeIf { it.length >= 2 }?.toLongOrNull() ?: return null
            }
            // `217fb54f5` 这类 commit hash 继续往后找，其余词（abi / 渠道）说明没有构建号。
            if (!isCommitHash(token)) return null
        }
        return null
    }

    /** 6 位以上、同时含字母和数字的短 hash。 */
    private fun isCommitHash(token: String): Boolean =
        token.length >= 6 && token.any { it.isDigit() } && token.any { it.isLetter() }

    /**
     * 纯十六进制的短 hash：`217fb54f5`、`d9e9626f1`。
     *
     * 用来把「版本号后面紧跟的 commit」和真正的预发布标记区分开。必须是纯 hex 才算，
     * 否则 `beta.1`（长度 6、含字母含数字）会被误认成 commit。
     */
    private val COMMIT_SUFFIX = Regex("""^[0-9a-f]{6,40}$""", RegexOption.IGNORE_CASE)

    /**
     * 版本号后面是否挂着 commit 短 hash（PiliPlus 的 `2.2.1-217fb54f5`）。
     *
     * 这类 versionName 的 `-<hash>` 是 CI 用 `git rev-parse` 拼进去的构建标识，语义上等同于
     * 「同一个 2.2.1 的另一个构建」，绝不是 semver 的预发布标记。
     */
    fun hasCommitSuffix(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        val value = normalize(raw).lowercase()
        val hyphen = value.indexOf('-')
        if (hyphen < 0 || hyphen >= value.length - 1) return false
        return COMMIT_SUFFIX.matches(value.substring(hyphen + 1))
    }

    /**
     * 文件名里紧跟版本号的 commit 短 hash。
     *
     * PiliPlus 的文件名是 `2.2.1-217fb54f5+5655`：`-217fb54f5` 是构建时插入的 commit，
     * `+5655` 是 Flutter 的 build number。真正能区分「同版本不同构建」的是 commit，
     * 界面上显示 `2.2.1-217fb54f5` 才和发布页一致，`+5655` 没有意义。
     */
    fun revisionFromName(name: String?): String? {
        if (name.isNullOrBlank()) return null
        val base = name.substringBeforeLast('.', name)
        val version = versionFromName(name) ?: return null
        val core = version.substringBefore('+')
        val at = base.indexOf(core)
        if (at < 0) return null
        // 只看紧邻版本号的那一段，避免把 ABI / 渠道词当成 commit。
        val first = base.substring(at + core.length)
            .split('-', '_', '+', '.')
            .firstOrNull { it.isNotBlank() } ?: return null
        return first.takeIf { isCommitHash(it) }
    }

    /**
     * 界面上展示的版本：`版本-commit`（有 commit 时）或 `版本+构建号`（只有 build number 时）。
     * 纯版本号无法区分同 versionName 的不同构建，PiliPlus 这类仓库全靠它。
     */
    fun versionLabel(tag: String?, assetName: String?): String? {
        val version = pickVersion(tag, assetName) ?: return null
        if ('+' in version) return version
        revisionFromName(assetName)?.let { return "$version-$it" }
        val build = buildFromName(assetName) ?: return version
        return "$version+$build"
    }

    /**
     * 下载过 APK 之后展示的版本：以文件里真实的 versionName 为基准，
     * 再补上文件名里的 commit / 构建号。
     *
     * 为什么不直接用 versionName：Flutter 系应用（PiliPlus）的 versionName 只有 `2.2.1`，
     * 同版本重建后版本号不变，界面看不出差异；文件名里的 `-217fb54f5` 才是这次构建的身份。
     */
    fun displayVersion(apkVersionName: String?, tag: String?, assetName: String?): String? {
        val base = apkVersionName?.takeIf { isVersionLike(it) } ?: return versionLabel(tag, assetName)
        if (base.contains('+') || base.contains('-')) return base
        // Flutter 系 APK 的 versionName 不带预发布后缀（FlClash 的 0.9.6-pre.4 装出来仍是
        // 0.9.6），展示时把 tag 里同号的预发布后缀补回来，否则界面上分不出 pre.2 和 pre.4。
        val fromTag = tagVersion(tag)
        if (fromTag != null && fromTag != base && isPrerelease(fromTag) &&
            baseVersion(fromTag) == normalize(base)
        ) {
            return fromTag
        }
        revisionFromName(assetName)?.let { return "$base-$it" }
        val build = buildFromName(assetName) ?: return base
        return "$base+$build"
    }

    /**
     * Whether the given file name carries a version of its own. When it does, callers can treat
     * [pickVersion] as trustworthy; when it does not, the tag is the only signal and comparisons
     * should stay conservative.
     */
    fun hasVersionInName(assetName: String?): Boolean = versionFromName(assetName) != null

    /**
     * Build/commit counter that some projects put after `+` (Flutter's `2.2.0+5598`).
     *
     * Used only as a tie-breaker when the numeric parts are equal: PiliPlus ships
     * `2.2.0+5590` and `2.2.0+5598` under tags `2.2.0.1` / `2.2.0.2`, and those are genuinely
     * different builds even though `versionName` is the same.
     */
    fun buildOf(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val plus = raw.indexOf('+')
        if (plus < 0 || plus == raw.lastIndex) return null
        return raw.substring(plus + 1).takeWhile { it.isDigit() }.toLongOrNull()
    }

    /** Highest of the candidates that can actually be parsed; unparsable values are ignored. */
    fun highest(values: List<String?>): String? = values
        .mapNotNull { tagVersion(it) }
        .maxWithOrNull { left, right -> compare(left, right) }

    fun tagsEqual(a: String?, b: String?): Boolean {
        val left = normalize(a).lowercase()
        val right = normalize(b).lowercase()
        return left.isNotEmpty() && left == right
    }

    /**
     * 预发布标记词：`-pre`、`-pre1`、`-preview`、`-beta.2`、`2.0.0rc1`、`-dev` 这类写法。
     *
     * 前后都不能紧挨字母：`express` 里藏着 `pre`，`premium` 开头也是 `pre`，不加边界会误伤；
     * 但 `2.0.0pre1` / `1.0.0beta2` 这种「版本号后直接跟标记」很常见，必须认，所以只排除字母。
     */
    private val PRERELEASE_MARK = Regex(
        """(?<![a-z])(alpha|beta|rc|pre|preview|canary|nightly|snapshot|dev|milestone)(?![a-z])""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * tag / 文件名里是否带预发布标记（`v2.0.0-pre`、`App-1.4.0-beta.2.apk`）。
     *
     * 与 GitHub Release 的 `prerelease` 勾选互补：很多仓库根本不打那个勾，只把 tag 写成
     * `v2.4.0-pre`，只看勾选的话它会被当成正式版 —— 关掉「包含预发布版本」照样推给用户，
     * 打开之后又和正式版混在一起分不出来。
     */
    fun isPrerelease(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return false
        return PRERELEASE_MARK.containsMatchIn(normalize(raw).lowercase())
    }

    private fun acceptToken(raw: String): String? {
        val value = normalize(raw)
        if (value.isEmpty()) return null
        val core = value.substringBefore('-')
        val parts = core.split('.', '_')
        if (parts.size < 2 || parts.size > 4) return null
        val numbers = parts.map { it.toIntOrNull() ?: return null }
        if (numbers[0] >= 100) return null
        if (numbers.drop(1).any { it > 9999 }) return null
        return value.takeIf { isComparable(it) }
    }

    private data class Parsed(val numbers: List<Long>, val preRelease: String?)

    private fun parse(value: String): Parsed? {
        if (value.isEmpty()) return null
        val hyphen = value.indexOf('-')
        val core = if (hyphen >= 0) value.substring(0, hyphen) else value
        val rawPre = if (hyphen >= 0 && hyphen < value.length - 1) value.substring(hyphen + 1) else null
        // `2.2.1-217fb54f5` 的 `-217fb54f5` 是构建时拼上的 commit，不是预发布标记。
        // 按 semver 处理会得出「2.2.1 比 2.2.1-217fb54f5 新」——已装的就是后者，
        // 于是每次检查都判成有新版，装完仍然提示更新，PiliPlus 就是被这条坑住的。
        // 去掉之后同版本号的两种写法相等，是否更新交给 +build / versionCode 决定。
        val pre = rawPre?.takeUnless { COMMIT_SUFFIX.matches(it) }
        val parts = core.split('.', '_')
        if (parts.isEmpty()) return null
        val numbers = parts.map { it.toLongOrNull() ?: return null }
        return Parsed(numbers, pre)
    }

    private fun comparePreRelease(a: String?, b: String?): Int {
        return when {
            a == null && b == null -> 0
            a == null -> 1
            b == null -> -1
            else -> {
                val left = a.split('.')
                val right = b.split('.')
                for (index in 0 until minOf(left.size, right.size)) {
                    val result = comparePreToken(left[index], right[index])
                    if (result != 0) return result
                }
                left.size.compareTo(right.size)
            }
        }
    }

    /** `pre2` / `rc10` 这类「前缀 + 数字」的令牌。 */
    private val PRE_TOKEN = Regex("""^([a-z]*)(\d*)$""")

    /**
     * 单个预发布令牌的比较。纯数字按数值比、纯字母按字典序比（保持 semver 的
     * 「数字 < 字母」）；混合的 `pre9` / `pre10` 必须把前缀和数字拆开比 ——
     * 否则按字符串序 `pre10 < pre9`，带 pre 后缀的更新在 pre9 之后就永远收不到了。
     */
    private fun comparePreToken(l: String, r: String): Int {
        val lNum = l.toLongOrNull()
        val rNum = r.toLongOrNull()
        if (lNum != null && rNum != null) return lNum.compareTo(rNum)
        if (lNum != null) return -1
        if (rNum != null) return 1
        val lMatch = PRE_TOKEN.matchEntire(l)
        val rMatch = PRE_TOKEN.matchEntire(r)
        if (lMatch != null && rMatch != null) {
            val lPrefix = lMatch.groupValues[1]
            val rPrefix = rMatch.groupValues[1]
            if (lPrefix != rPrefix) return lPrefix.compareTo(rPrefix)
            val lTail = lMatch.groupValues[2]
            val rTail = rMatch.groupValues[2]
            return when {
                lTail == rTail -> 0
                lTail.isEmpty() -> -1
                rTail.isEmpty() -> 1
                else -> lTail.toLong().compareTo(rTail.toLong())
            }
        }
        return l.compareTo(r)
    }
}
