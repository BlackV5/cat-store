package dev.catstore.domain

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
            .sortedByDescending { it.publishedAt ?: 0L }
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

    fun isUpdate(
        app: TrackedApp,
        tag: String,
        publishedAt: Long?,
        asset: ReleaseAsset,
    ): Boolean {
        val currentTag = app.installedTag ?: app.installedVersionName
        if (app.installedVersionCode <= 0L && currentTag.isNullOrBlank()) return true
        if (currentTag.isNullOrBlank()) return true

        if (VersionMath.tagsEqual(tag, currentTag)) {
            return asset.digest != null &&
                app.installedDigest != null &&
                !asset.digest.equals(app.installedDigest, ignoreCase = true)
        }

        if (VersionMath.isNewer(tag, currentTag)) return true
        if (VersionMath.isComparable(tag) && VersionMath.isComparable(currentTag)) return false

        val installedAt = app.installedPublishedAt
        return installedAt != null && publishedAt != null && publishedAt > installedAt
    }
}
