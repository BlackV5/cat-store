package com.blackv5.catstore.domain

/**
 * 文件「变体」的身份识别 —— 锁定策略的核心。
 *
 * 沿用 Komi Store（`AssetVariant` / `TrackedReleaseResolver`）的四层思路，比单纯把数字
 * 抹成 `#` 稳得多：
 *
 * 1. **词元集**：从文件名里抽出架构 / 渠道词（`arm64-v8a`、`foss`、`nogms`…），
 *    要求集合完全相等。`app-1.7.62-arm64-v8a.apk` 与 `app-1.7.65-arm64-v8a.apk`
 *    的词元都是 `{arm64-v8a}`，版本变化不影响。
 * 2. **Glob**：把版本号（连同紧邻的 commit hash / build 号）替换成 `*`，
 *    `app-*-arm64-v8a.apk`。tag 与文件名版本写法不一致（`2.2.0.2` vs `2.2.0+5598`）也能对上。
 * 3. **变体字符串**：版本号之后的剩余部分（`arm64-v8a` 或 `arm64-v8a-foss`）逐字比对，
 *    这一层对 `-v2` / `-v3` 这类「数字本身是变体区分符」的文件名特别有用 ——
 *    旧实现把数字全抹成 `#`，会把它们混成同一个 key。
 * 4. **位置回退**：三信号都落空时，用「当初选中的下标 + 同批文件数」兜底（数量必须一致）。
 *
 * 都不成立时由调用方决定是 fail-open（自动挑一个并标记变体已丢失）还是 fail-closed。
 */
object VariantIdentity {
    private val ARCH_TOKENS = setOf(
        "arm64-v8a",
        "arm64",
        "aarch64",
        "armeabi-v7a",
        "armeabi",
        "armv7",
        "armv7a",
        "armv8",
        "x86_64",
        "x86-64",
        "x64",
        "amd64",
        "x86",
        "i386",
        "i686",
        "mips",
        "mips64",
        "universal",
        "all",
    )

    private val FLAVOR_TOKENS = setOf(
        "fdroid",
        "f-droid",
        "play",
        "playstore",
        "googleplay",
        "gms",
        "nogms",
        "huawei",
        "amazon",
        "samsung",
        "foss",
        "libre",
        "free",
        "pro",
        "premium",
        "full",
        "lite",
        "beta",
        "stable",
        "canary",
        "nightly",
    )

    private val VOCABULARY: Set<String> by lazy { ARCH_TOKENS + FLAVOR_TOKENS }

    /**
     * 预发布标记词：不算产品线词干的一部分。
     *
     * `FlClash-0.9.5-android-arm64.apk` 与 `FlClash-0.9.6-pre.4-android-arm64.apk` 只差一个
     * 预发布段，如果 `pre` 进了词干，两者的词干（`flclashandroid` vs `flclashpreandroid`）就对不上，
     * 旧版导入时留下的细粒度 pin 在新 pre 版本里会被判成「变体丢失」。
     */
    private val PRE_RELEASE_WORDS = setOf(
        "alpha",
        "beta",
        "rc",
        "pre",
        "preview",
        "dev",
        "nightly",
        "snapshot",
        "canary",
        "milestone",
        "pr",
    )

    private val VERSION_SEGMENT = Regex("""[-_ ]v?\d+(?:\.\d+)+(?=[-_. ]|$)""", RegexOption.IGNORE_CASE)

    private val PRE_RELEASE_PREFIX = Regex(
        """^(beta|rc|alpha|dev|nightly|snapshot|pre|preview|m|milestone|pr)[.\-_]?\d+(?=[-_. ]|$)""",
        RegexOption.IGNORE_CASE,
    )

    private val VERSION_MAJOR = Regex("""(?<![A-Za-z\d])v?(\d+)\.\d+""", RegexOption.IGNORE_CASE)

    private val TAG_VERSION = Regex("""\d+(?:[._]\d+)+""")

    private val VERSION_IN_NAME = Regex("""v?\d+(?:\.\d+)+|(?<![A-Za-z\d])\d{2,}(?![A-Za-z\d])""")

    private val BUILD_ID_SEPARATORS = setOf('.', '-', '_', '+')

    private val LEADING_SEPARATORS = charArrayOf('-', '_', ' ', '.')

    private fun canonicalFlavorToken(token: String): String =
        token.replace('-', ' ').replace('_', ' ').replace(" ", "").lowercase()

    private fun tokenize(assetName: String): List<String> =
        assetName.substringBeforeLast('.')
            .lowercase()
            .split('-', '_', ' ', '.', '+')
            .filter { it.isNotEmpty() }

    /** 文件名里出现的架构 / 渠道词，按最长匹配优先（`arm64-v8a` 不会被拆成 `arm64` + `v8a`）。 */
    fun extractTokens(assetName: String): Set<String> {
        val tokens = tokenize(assetName)
        if (tokens.isEmpty()) return emptySet()
        val found = mutableSetOf<String>()
        val consumed = BooleanArray(tokens.size)

        for (i in 0 until tokens.size - 2) {
            if (consumed[i] || consumed[i + 1] || consumed[i + 2]) continue
            val candidate = "${tokens[i]}-${tokens[i + 1]}-${tokens[i + 2]}"
            if (candidate in VOCABULARY) {
                found += candidate
                consumed[i] = true
                consumed[i + 1] = true
                consumed[i + 2] = true
            }
        }
        for (i in 0 until tokens.size - 1) {
            if (consumed[i] || consumed[i + 1]) continue
            val dashed = "${tokens[i]}-${tokens[i + 1]}"
            val underscored = "${tokens[i]}_${tokens[i + 1]}"
            val match = when {
                dashed in VOCABULARY -> dashed
                underscored in VOCABULARY -> underscored
                else -> null
            }
            if (match != null) {
                found += match
                consumed[i] = true
                consumed[i + 1] = true
            }
        }
        for (i in tokens.indices) {
            if (consumed[i]) continue
            if (tokens[i] in VOCABULARY) {
                found += tokens[i]
                consumed[i] = true
            }
        }
        return found
    }

    /** 去掉架构词、渠道词和纯数字段之后剩下的词干，用于判断「是不是同一个 App 的文件」。 */
    fun extractBaseStem(assetName: String): String {
        val tokens = tokenize(assetName)
        if (tokens.isEmpty()) return ""
        val consumed = BooleanArray(tokens.size)
        for (i in 0 until tokens.size - 2) {
            if (consumed[i] || consumed[i + 1] || consumed[i + 2]) continue
            if ("${tokens[i]}-${tokens[i + 1]}-${tokens[i + 2]}" in VOCABULARY) {
                consumed[i] = true
                consumed[i + 1] = true
                consumed[i + 2] = true
            }
        }
        for (i in 0 until tokens.size - 1) {
            if (consumed[i] || consumed[i + 1]) continue
            val dashed = "${tokens[i]}-${tokens[i + 1]}"
            val underscored = "${tokens[i]}_${tokens[i + 1]}"
            if (dashed in VOCABULARY || underscored in VOCABULARY) {
                consumed[i] = true
                consumed[i + 1] = true
            }
        }
        val out = StringBuilder()
        tokens.forEachIndexed { index, token ->
            if (consumed[index]) return@forEachIndexed
            if (token in VOCABULARY) return@forEachIndexed
            if (token in PRE_RELEASE_WORDS) return@forEachIndexed
            if (isVersionLikeToken(token)) return@forEachIndexed
            // commit hash（`217fb54f5`）和构建号每版都变，不能进词干，否则词干永远对不上。
            if (isBuildIdLikeToken(token)) return@forEachIndexed
            out.append(token)
        }
        return out.toString()
    }

    /** 6 位以上、同时含字母和数字的短 hash / 构建串，例如 `217fb54f5`。 */
    private fun isBuildIdLikeToken(token: String): Boolean =
        token.length >= 6 && token.any { it.isDigit() } && token.any { it.isLetter() }

    private fun isVersionLikeToken(token: String): Boolean {
        if (token.isEmpty()) return false
        if (token.all { it.isDigit() }) return true
        return token.startsWith("v") && token.drop(1).all { it.isDigit() }
    }

    /** 首段是四位年份 / 构建号时，`tagVersion` 不认，避免把日期当版本。 */
    fun tagVersion(tag: String?): String? {
        if (tag.isNullOrBlank()) return null
        val lower = tag.trim().lowercase()
        val start = TAG_VERSION.find(lower)?.range?.first ?: lower.indexOfFirst { it.isDigit() }
        if (start < 0) return null
        return lower.substring(start).takeIf { it.length >= 2 }
    }

    /**
     * 文件名里「不含版本号」的形态：把本 Release 的版本号（连同相邻的 commit hash / build 号）
     * 抹成 `*`。tag 与文件名的版本写法不必一致，[versionInName] 会容忍分隔符差异。
     */
    fun tagGlob(assetName: String, releaseTag: String?): String? {
        val version = tagVersion(releaseTag) ?: return null
        val lower = assetName.lowercase()
        val range = releaseVersionRange(lower, version) ?: return null
        return lower.replaceRange(range, "*")
    }

    /** 只按「版本号长什么样」推断的 glob，作为 tag glob 不可用时的备选。 */
    fun deriveGlob(assetName: String): String? {
        val lower = assetName.lowercase()
        if (!VERSION_IN_NAME.containsMatchIn(lower)) return null
        return VERSION_IN_NAME.replace(lower, "*")
    }

    /** 两个名字属于同一「文件族」：两种 glob 形态任一相等即可。 */
    fun familyGlobs(assetName: String, releaseTag: String?): Set<String> =
        setOfNotNull(deriveGlob(assetName), tagGlob(assetName, releaseTag))

    /**
     * 版本号之后的变体串，例如 `arm64-v8a` 或 `arm64-v8a-foss`。
     * 版本号之前的部分（应用名）与版本号本身都被切掉，所以版本变化不影响结果。
     */
    fun extract(assetName: String, releaseTag: String? = null): String? {
        val withoutExt = assetName.substringBeforeLast('.')
        val tagRange = tagVersion(releaseTag)?.let {
            releaseVersionRange(withoutExt.lowercasePerChar(), it)
        }
        val tailStart = tagRange?.let { it.last + 1 }
            ?: VERSION_SEGMENT.find(withoutExt)?.let { it.range.last + 1 }
            ?: return null
        var tail = withoutExt.substring(tailStart).trimStart(*LEADING_SEPARATORS).trim()
        while (true) {
            val match = PRE_RELEASE_PREFIX.find(tail) ?: break
            tail = tail.substring(match.range.last + 1).trimStart(*LEADING_SEPARATORS).trim()
        }
        return tail
    }

    /** 主版本号，仅用于判断「两个 tag 是不是同一大版本」。 */
    fun versionMajor(name: String): Int? =
        VERSION_MAJOR.find(name)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * 按锁定指纹在候选文件里找同一个变体：词元集 → glob → 变体串，逐层放宽。
     * 返回 null 表示这一层都没对上，交给调用方决定位置回退或 fail-open。
     */
    fun resolvePreferredAsset(
        assets: List<ReleaseAsset>,
        pin: AssetPin,
        releaseTag: String? = null,
    ): ReleaseAsset? {
        val pinnedTokens = pin.tokens.toSet()
        if (pinnedTokens.isNotEmpty()) {
            val sameTokens = assets.filter { extractTokens(it.name) == pinnedTokens }
            // 词元集撞车是常态而不是例外：`ani-6.4.1-arm64-v8a.apk` 与
            // `ani-tv-6.4.1-arm64-v8a.apk` 的架构词完全一样，`firstOrNull` 会把
            // TV 版悄悄换成手机版。多命中时必须再用词干 / stableKey 收窄。
            if (sameTokens.size == 1) return sameTokens[0]
            if (sameTokens.size > 1) {
                narrowByStem(sameTokens, pin.assetName)?.let { return it }
            }
        }

        val glob = pin.glob?.takeIf { it.isNotBlank() }
        if (glob != null) {
            assets.firstOrNull { glob in familyGlobs(it.name, releaseTag) }?.let { return it }
        }

        val variant = pin.variant?.trim()?.takeIf { it.isNotBlank() }
        if (variant != null) {
            assets.firstOrNull { asset ->
                extract(asset.name)?.equals(variant, ignoreCase = true) == true ||
                    extract(asset.name, releaseTag)?.equals(variant, ignoreCase = true) == true
            }?.let { return it }
        }

        // 旧版本只存了 stableKey（数字抹成 # 的整个文件名），没有指纹字段。
        // 这类记录按原逻辑兜底，否则升级后所有历史锁定都会被判成「变体丢失」。
        // 新版指纹对不上时也再走一遍：stableKey 本身就是「版本无关」的形状，
        // 比直接报「变体已下线」更接近事实（发布者改了分隔符、加了 hash 都会走到这里）。
        val key = pin.effectiveKey()
        return assets.firstOrNull { AssetIdentity.stableKey(it.name) == key }
    }

    /** 词元撞车时用词干（产品线，`ani` vs `ani-tv`）收窄，唯一命中才生效。 */
    private fun narrowByStem(candidates: List<ReleaseAsset>, pinnedName: String): ReleaseAsset? {
        val stem = extractBaseStem(pinnedName)
        if (stem.isBlank()) return null
        val sameStem = candidates.filter { extractBaseStem(it.name) == stem }
        if (sameStem.size == 1) return sameStem[0]
        return null
    }

    /**
     * 词干 + 架构的组合唯一匹配。
     *
     * 单看词干（[resolveByStem]）或单看架构（[resolveByAbi]）在「一个仓库两条产品线」时都会失配：
     * Animeko 同时发 `ani-*` 与 `ani-tv-*`，词干 `ani` 会命中 3 个文件，架构 `arm64` 也会命中 2 个，
     * 但 `ani` + `arm64` 只对应一个。这一层就是用来消掉这种歧义的。
     */
    fun resolveByStemAndAbi(assets: List<ReleaseAsset>, pinnedAssetName: String, abi: String?): ReleaseAsset? {
        if (abi.isNullOrBlank()) return null
        val stem = extractBaseStem(pinnedAssetName)
        if (stem.isBlank()) return null
        return assets
            .filter { extractBaseStem(it.name) == stem && AssetIdentity.abiOf(it.name) == abi }
            .singleOrNull()
    }

    /**
     * 应用名（词干）层的唯一匹配：候选里只有一个文件与锁定文件的词干一致时认作同一个变体。
     *
     * 这一层专治「文件名里带每次构建都变的 commit hash」的仓库：hash 的字母部分各不相同，
     * stableKey 和 glob 都会失配，但 `piliplusandroid` 这样的词干是稳定的。
     * 只在唯一命中时生效 —— 多个同词干文件（不同 ABI / 渠道）说明确实有歧义，继续报 STALE。
     */
    fun resolveByStem(assets: List<ReleaseAsset>, pinnedAssetName: String): ReleaseAsset? {
        val stem = extractBaseStem(pinnedAssetName)
        if (stem.isBlank()) return null
        return assets.filter { extractBaseStem(it.name) == stem }.singleOrNull()
    }

    /**
     * 架构层的唯一匹配：`pin.abi` 与候选的 ABI 完全一致且只有一个候选。
     * 用来兜住「词元集 / glob / 变体串都没对上，但其实只有一个 arm64 文件」的情况，
     * 这类情况本来就不存在歧义，报「变体已下线」反而误导。
     */
    fun resolveByAbi(assets: List<ReleaseAsset>, abi: String?): ReleaseAsset? {
        if (abi.isNullOrBlank()) return null
        val same = assets.filter { AssetIdentity.abiOf(it.name) == abi }
        return same.singleOrNull()
    }

    /**
     * 位置回退：同批文件数量没变时，按下标取同一个位置。
     * 只在「数量完全一致」时生效 —— 数量变了说明发布方式改了，按下标猜就会拿错文件。
     */
    fun resolveBySamePosition(
        assets: List<ReleaseAsset>,
        originalIndex: Int?,
        siblingCountAtPickTime: Int?,
    ): ReleaseAsset? {
        if (originalIndex == null || siblingCountAtPickTime == null) return null
        if (siblingCountAtPickTime <= 0) return null
        if (assets.size != siblingCountAtPickTime) return null
        return assets.getOrNull(originalIndex)
    }

    /**
     * 从「用户选中的那个文件」推导锁定指纹。
     * 只有一个候选文件时不锁定：没有可compare的对象，锁了只会让后续更新更脆弱。
     */
    fun fingerprint(
        asset: ReleaseAsset,
        siblingAssetCount: Int,
        releaseTag: String? = null,
        pickedIndex: Int? = null,
    ): AssetPin? {
        if (siblingAssetCount <= 1) return null
        val variant = extract(asset.name, releaseTag)?.takeIf { it.isNotEmpty() }
        val tokens = extractTokens(asset.name)
        val glob = tagGlob(asset.name, releaseTag) ?: deriveGlob(asset.name)
        if (variant == null && tokens.isEmpty() && glob == null) return null
        return AssetIdentity.makePin(asset, releaseTag.orEmpty()).copy(
            tokens = tokens.sorted(),
            glob = glob,
            variant = variant,
            pickedIndex = pickedIndex,
            siblingCount = siblingAssetCount,
        )
    }

    fun serializeTokens(tokens: Collection<String>): String? =
        tokens.takeIf { it.isNotEmpty() }?.sorted()?.joinToString("|")

    fun deserializeTokens(serialized: String?): Set<String> {
        if (serialized.isNullOrBlank()) return emptySet()
        return serialized.split('|').filter { it.isNotBlank() }.toSet()
    }

    /**
     * 包名里带渠道词时（`com.app.foss`），优先只在同渠道的文件里挑；
     * 包名不带渠道词时，优先挑不带渠道词的文件。这是 monorepo / 多渠道仓库自动选文件的兜底。
     */
    fun filterByPackageFlavor(assets: List<ReleaseAsset>, packageName: String): List<ReleaseAsset> {
        if (assets.isEmpty()) return assets
        val packageFlavorTokens = packageName.lowercase()
            .split('.')
            .filter { it.isNotBlank() && it in FLAVOR_TOKENS }
            .map(::canonicalFlavorToken)
            .toSet()

        return if (packageFlavorTokens.isNotEmpty()) {
            val matching = assets.filter { asset ->
                extractTokens(asset.name).any { canonicalFlavorToken(it) in packageFlavorTokens }
            }
            matching.ifEmpty { assets }
        } else {
            val unflavoured = assets.filter { asset ->
                extractTokens(asset.name).none { it in FLAVOR_TOKENS }
            }
            unflavoured.ifEmpty { assets }
        }
    }

    // --- 版本号在文件名中的定位 -------------------------------------------------

    private fun releaseVersionRange(lower: String, version: String): IntRange? {
        for (match in versionInName(version).findAll(lower)) {
            val at = match.range.first
            if (!startsCleanly(lower, at)) continue
            var end = match.range.last + 1
            while (true) {
                val next = buildIdAfter(lower, end) ?: break
                end = next
            }
            if (!endsCleanly(lower, end)) continue
            val start = if (hasVersionPrefix(lower, at)) at - 1 else at
            return (buildIdBefore(lower, start) ?: start) until end
        }
        return null
    }

    /** tag 与文件名常把同一个版本写成不同分隔符（`4.5.0beta05` vs `4.5.0_beta05`），这里互认。 */
    private fun versionInName(version: String): Regex {
        val pattern = StringBuilder()
        var previous: Char? = null
        for (c in version) {
            when {
                c in BUILD_ID_SEPARATORS -> pattern.append("[._+-]")
                previous != null && previous !in BUILD_ID_SEPARATORS && previous.isDigit() != c.isDigit() ->
                    pattern.append("[._-]?").append(Regex.escape(c.toString()))
                else -> pattern.append(Regex.escape(c.toString()))
            }
            previous = c
        }
        return Regex(pattern.toString())
    }

    private fun startsCleanly(lower: String, at: Int): Boolean {
        val before = lower.getOrNull(at - 1) ?: return true
        if (before.isDigit()) return false
        if (before.isLetter()) return hasVersionPrefix(lower, at)
        return !(before == '.' && lower.getOrNull(at - 2)?.isDigit() == true)
    }

    private fun hasVersionPrefix(lower: String, at: Int): Boolean =
        lower.getOrNull(at - 1) == 'v' && lower.getOrNull(at - 2)?.isLetterOrDigit() != true

    private fun endsCleanly(lower: String, end: Int): Boolean {
        val after = lower.getOrNull(end) ?: return true
        if (after.isDigit()) return false
        return !((after == '.' || after == '_') && lower.getOrNull(end + 1)?.isDigit() == true)
    }

    private fun buildIdAfter(lower: String, from: Int): Int? {
        val start = if (lower.getOrNull(from)?.let { it in BUILD_ID_SEPARATORS } == true) from + 1 else from
        var end = start
        while (end < lower.length && lower[end].isLetterOrDigit()) end++
        return end.takeIf { isBuildId(lower.substring(start, end)) }
    }

    private fun buildIdBefore(lower: String, versionAt: Int): Int? {
        if (lower.getOrNull(versionAt - 1)?.let { it in BUILD_ID_SEPARATORS } != true) return null
        val end = versionAt - 1
        var start = end
        while (start > 0 && lower[start - 1].isLetterOrDigit()) start--
        return start.takeIf { isBuildId(lower.substring(start, end)) }
    }

    /** 构建号（3 位以上纯数字）或短 commit hash（6 位以上含数字的十六进制）。 */
    private fun isBuildId(token: String): Boolean =
        (token.length >= 3 && token.all { it.isDigit() }) ||
            (
                token.length >= 6 &&
                    token.all { it.isDigit() || it in 'a'..'f' } &&
                    token.any { it.isDigit() } &&
                    token.any { it.isLetter() }
                )

    private fun String.lowercasePerChar(): String = String(CharArray(length) { this[it].lowercaseChar() })
}
