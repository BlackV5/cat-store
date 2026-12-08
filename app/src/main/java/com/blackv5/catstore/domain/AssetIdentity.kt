package com.blackv5.catstore.domain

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
        "x86_64",
        "x86",
        "universal",
    )

    private val DIGITS = Regex("""\d+""")

    fun stableKey(name: String): String {
        var value = name.lowercase()
        val masked = mutableListOf<Pair<String, String>>()
        ABI_TOKENS.forEachIndexed { index, token ->
            if (value.contains(token)) {
                val placeholder = "\u0001$index\u0002"
                value = value.replace(token, placeholder)
                masked += token to placeholder
            }
        }
        value = DIGITS.replace(value, "#")
        masked.forEach { (token, placeholder) -> value = value.replace(placeholder, token) }
        return value
    }

    fun abiOf(name: String): String? {
        val value = name.lowercase()
        return when {
            "arm64-v8a" in value || "aarch64" in value || "arm64" in value -> "arm64"
            "armeabi-v7a" in value || "armeabi" in value -> "armv7"
            "x86_64" in value -> "x86_64"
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
            value.contains("armeabi") -> "armv7"
            value == "x86_64" || value.contains("x86_64") -> "x86_64"
            value.contains("x86") -> "x86"
            else -> null
        }
    }
}

object UpdateResolver {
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
        val usable = releases
            .asSequence()
            .filter { !it.draft }
            .filter { includePrerelease || !it.prerelease }
            .sortedWith(NEWEST_FIRST)
            .toList()

        if (usable.isEmpty()) return UpdateResolution.NoRelease

        val pin = app.pin
        if (pin != null) {
            val key = pin.effectiveKey()
            for (release in usable) {
                val asset = pickPinned(release.assets, pin, key) ?: continue
                return UpdateResolution.Target(
                    tag = release.tag,
                    publishedAt = release.publishedAt,
                    asset = asset,
                    isUpdate = isUpdate(app, release.tag, release.publishedAt, asset),
                )
            }
            return UpdateResolution.PinMissing(pin.assetName)
        }

        for (release in usable) {
            val asset = AssetPicker.pick(release.assets, deviceAbis) ?: continue
            return UpdateResolution.Target(
                tag = release.tag,
                publishedAt = release.publishedAt,
                asset = asset,
                isUpdate = isUpdate(app, release.tag, release.publishedAt, asset),
            )
        }
        return UpdateResolution.NoCompatibleAsset
    }

    private fun pickPinned(
        assets: List<ReleaseAsset>,
        pin: AssetPin,
        key: String,
    ): ReleaseAsset? {
        val candidates = assets.filter { AssetIdentity.stableKey(it.name) == key }
        if (candidates.isEmpty()) return null
        return candidates.sortedWith(
            compareByDescending<ReleaseAsset> { it.name.equals(pin.assetName, ignoreCase = true) }
                .thenByDescending { pin.abi != null && AssetIdentity.abiOf(it.name) == pin.abi }
                .thenByDescending { it.size }
                .thenBy { it.name.lowercase() },
        ).first()
    }

    /**
     * Whether [asset] from release [tag] is newer than what the device currently runs.
     *
     * The comparison uses every version signal available: the GitHub tag, the version embedded in
     * the asset name, and the version name the package manager reports. Relying on the tag alone
     * misjudges repos that tag with dates or `release-` prefixes, and relying on the stored tag
     * alone breaks as soon as the app is updated outside Cat Store.
     */
    fun isUpdate(
        app: TrackedApp,
        tag: String,
        publishedAt: Long?,
        asset: ReleaseAsset,
    ): Boolean {
        val neverInstalled = app.installedVersionCode <= 0L &&
            app.installedTag.isNullOrBlank() &&
            app.installedVersionName.isNullOrBlank()
        if (neverInstalled) return true

        val current = VersionMath.highest(listOf(app.installedTag, app.installedVersionName))
        val candidate = VersionMath.highest(listOf(tag, VersionMath.versionFromName(asset.name)))

        if (candidate != null && current != null) {
            val delta = VersionMath.compare(candidate, current)
            if (delta > 0) return true
            if (delta < 0) return false
            // Same version: only re-offer when the published file itself was replaced.
            return digestChanged(app, asset)
        }

        if (candidate == null) {
            // No usable version on the release side: fall back to the recorded tag, then to time.
            if (digestChanged(app, asset)) return true
            if (!VersionMath.tagsEqual(tag, app.installedTag)) {
                val installedAt = app.installedPublishedAt
                return installedAt == null || (publishedAt != null && publishedAt > installedAt)
            }
            return false
        }

        // A comparable candidate but no comparable installed version: trust publish time first.
        val installedAt = app.installedPublishedAt
        if (installedAt != null && publishedAt != null) return publishedAt > installedAt
        return digestChanged(app, asset) || !VersionMath.tagsEqual(tag, app.installedTag)
    }

    private fun digestChanged(app: TrackedApp, asset: ReleaseAsset): Boolean {
        val candidateDigest = asset.digest ?: return false
        val installedDigest = app.installedDigest ?: return false
        return !candidateDigest.equals(installedDigest, ignoreCase = true)
    }
}
