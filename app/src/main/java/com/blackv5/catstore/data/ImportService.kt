package com.blackv5.catstore.data

import android.content.Context
import android.net.Uri
import com.blackv5.catstore.CatStoreInfo
import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.domain.ApkInfo
import com.blackv5.catstore.domain.AssetIdentity
import com.blackv5.catstore.domain.PinState
import com.blackv5.catstore.domain.AssetPicker
import com.blackv5.catstore.domain.ImportCandidate
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.RepoSummary
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.domain.VariantIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.UUID

class ImportException(message: String) : Exception(message)

@Serializable
data class LibraryExport(
    val schema: Int = 1,
    val exportedAt: Long = 0L,
    val apps: List<TrackedApp> = emptyList(),
    /** 下载镜像列表（顺序、启用状态、自定义镜像）随清单一同导出/恢复；旧清单没有该字段时为空。 */
    val mirrors: List<MirrorSetting> = emptyList(),
)

data class ParsedImport(
    val apps: List<TrackedApp>,
    val failed: Int,
    val details: List<String>,
    val mirrors: List<MirrorSetting> = emptyList(),
)

object RepoRef {
    private val SEGMENT = Regex("""^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,98})$""")

    fun parse(input: String): Pair<String, String>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        val path = if (trimmed.contains("github.com/", ignoreCase = true)) {
            trimmed.substringAfter("github.com/", "")
        } else {
            trimmed
        }
        val cleaned = path.trim().trim('/').removeSuffix(".git")
        val parts = cleaned.split('/').filter { it.isNotBlank() }
        if (parts.size != 2) return null
        val owner = parts[0]
        val repo = parts[1]
        if (!SEGMENT.matches(owner) || !SEGMENT.matches(repo)) return null
        if (owner == "." || repo == "." || owner == ".." || repo == "..") return null
        return owner to repo
    }
}

class ImportService(
    private val context: Context,
    private val api: GithubApi,
    private val inspector: ApkInspector,
    private val json: Json,
) {
    private val packagePattern = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z][A-Za-z0-9_]*)+$""")
    private val assetPattern = Regex("""^[^/\\]{1,255}$""")

    fun exportJson(apps: List<TrackedApp>, mirrors: List<MirrorSetting> = emptyList()): String =
        json.encodeToString(
            LibraryExport.serializer(),
            LibraryExport(
                schema = 1,
                exportedAt = System.currentTimeMillis(),
                apps = apps,
                mirrors = mirrors,
            ),
        )

    suspend fun writeExport(
        uri: Uri,
        apps: List<TrackedApp>,
        mirrors: List<MirrorSetting> = emptyList(),
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                output.write(exportJson(apps, mirrors).toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: return@withContext false
            true
        }.getOrDefault(false)
    }

    suspend fun readImport(uri: Uri): ParsedImport = withContext(Dispatchers.IO) {
        val bytes = readLimited(uri, MAX_IMPORT_BYTES) ?: throw ImportException("无法读取所选文件")
        val text = String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        val exported: LibraryExport = try {
            json.decodeFromString<LibraryExport>(text)
        } catch (e: Exception) {
            val legacy = try {
                json.decodeFromString<List<TrackedApp>>(text)
            } catch (e2: Exception) {
                throw ImportException("文件不是有效的 Cat Store 清单")
            }
            LibraryExport(apps = legacy)
        }
        val decoded = exported.apps
        val mirrors = sanitizeMirrors(exported.mirrors)

        val details = mutableListOf<String>()
        var failed = 0
        val accepted = linkedMapOf<String, TrackedApp>()

        decoded.forEach { raw ->
            val label = "${raw.owner}/${raw.repo}"
            val app = sanitize(raw)
            if (app == null) {
                failed++
                details += "跳过无效条目：$label"
                return@forEach
            }
            if (app.packageName in accepted) {
                details += "跳过重复条目：${app.packageName}"
                return@forEach
            }
            val local = inspector.installed(app.packageName)
            val merged = if (local != null) {
                app.copy(
                    installedVersionName = local.versionName,
                    installedVersionCode = local.versionCode,
                    signatureSha256 = local.signatureSha256 ?: app.signatureSha256,
                )
            } else {
                app.copy(
                    installedVersionName = null,
                    installedVersionCode = 0L,
                    installedTag = null,
                    installedPublishedAt = null,
                    installedDigest = null,
                    updateAvailable = false,
                    pinState = PinState.NONE,
                    lastError = null,
                )
            }
            accepted[merged.packageName] = merged
        }

        ParsedImport(accepted.values.toList(), failed, details, mirrors)
    }

    suspend fun stageApk(uri: Uri): ApkInfo = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "imports").apply { mkdirs() }
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        runCatching {
            directory.listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }

        val file = File(directory, "import-${UUID.randomUUID()}.bin")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_APK_BYTES) throw ImportException("APK 文件超过 300 MB 限制")
                        output.write(buffer, 0, read)
                    }
                }
            } ?: throw ImportException("无法读取所选 APK")
        } catch (e: ImportException) {
            file.delete()
            throw e
        } catch (e: Exception) {
            file.delete()
            throw ImportException("复制 APK 失败：${e.message ?: "未知错误"}")
        }

        if (file.length() <= 0L) {
            file.delete()
            throw ImportException("所选 APK 为空")
        }

        val info = inspector.inspect(file)
        if (info == null) {
            file.delete()
            throw ImportException("无法解析 APK，文件可能已损坏")
        }
        info
    }

    fun discard(file: File) {
        runCatching { file.delete() }
    }

    suspend fun validateRepo(
        owner: String,
        repo: String,
        deviceAbis: List<String>,
        known: RepoSummary? = null,
    ): ImportCandidate = withContext(Dispatchers.IO) {
        // 自动匹配时候选本来就来自搜索接口，summary 已经在手里；省掉一次 repo 请求，
        // 批量导入少掉的正是匿名限流最吃紧的那部分配额。
        val summary = known ?: try {
            api.repository(owner, repo)
        } catch (e: ApiException) {
            Diagnostics.error("IMPORT", "读取仓库失败 · $owner/$repo", e)
            throw ImportException(e.message ?: "仓库不可用")
        }
        val releases = try {
            api.releases(owner, repo)
        } catch (e: ApiException) {
            Diagnostics.error("IMPORT", "读取版本失败 · $owner/$repo", e)
            throw ImportException(e.message ?: "无法读取版本")
        }.filter { !it.draft }

        for (release in releases.sortedByDescending { it.publishedAt ?: 0L }) {
            val asset = AssetPicker.pick(release.assets, deviceAbis) ?: continue
            Diagnostics.info(
                "IMPORT",
                "关联 $owner/$repo → ${release.tag} · ${asset.name}",
                "设备 ABI ${deviceAbis.joinToString("/")}\n该版本 APK ${release.assets.count { it.name.endsWith(".apk", true) }} 个",
            )
            // 导入时就存完整指纹（词元 / glob / 变体串 / 位置），别只存一个 stableKey：
            // 版本号从 `0.9.5` 变成 `0.9.6-pre.4` 时 stableKey 会把 `-pre.#` 也抹进形状里，
            // 裸 pin 在第一个预发布版本上就匹配不上，界面报「锁定的文件不存在」、永远查不到更新。
            val compatible = release.assets.filter { AssetPicker.isCompatible(it.name, deviceAbis) }
            val pickedIndex = compatible.indexOfFirst { it.id == asset.id }.coerceAtLeast(0)
            val pin = VariantIdentity.fingerprint(asset, compatible.size, release.tag, pickedIndex)
                ?: AssetIdentity.makePin(asset, release.tag)
            return@withContext ImportCandidate(
                summary = summary,
                tag = release.tag,
                publishedAt = release.publishedAt,
                asset = asset,
                pin = pin,
            )
        }
        Diagnostics.warn(
            "IMPORT",
            "$owner/$repo 没有可用的 APK",
            "Release 数 ${releases.size}，其中含 APK 的 ${releases.count { r -> r.assets.any { it.name.endsWith(".apk", true) } }} 个",
        )
        throw ImportException("该仓库的 Release 中没有可用的 APK")
    }

    /**
     * Search GitHub for repositories matching an app name. Only one API call per app: the
     * candidates are never verified for downloadable assets here, that happens later when the
     * user confirms, so a batch import stays inside the anonymous rate limit.
     */
    suspend fun autoMatch(label: String, packageName: String): List<RepoSummary> =
        withContext(Dispatchers.IO) {
            val keyword = searchKeyword(label, packageName)
            if (keyword.isEmpty()) return@withContext emptyList()
            val found = try {
                rank(api.searchRepositories(keyword), label)
            } catch (e: ApiException) {
                Diagnostics.error("IMPORT", "检索仓库失败 · $label", e)
                throw ImportException(e.message ?: "检索失败")
            }
            // Own repository first: searching by name rarely surfaces it, and using the app to
            // track its own releases is a supported case.
            val result = if (packageName != context.packageName) {
                found
            } else {
                val self = selfSummary()
                (listOf(self) + found.filterNot { it.fullName.equals(self.fullName, true) })
                    .take(MAX_CANDIDATES)
            }
            val duplicated = result.groupBy { it.name.lowercase() }.filterValues { it.size > 1 }
            val ask = needsChoice(result)
            Diagnostics.info(
                "IMPORT",
                "匹配「$label」→ ${result.size} 个候选 · ${result.firstOrNull()?.fullName ?: "无"}" +
                    if (duplicated.isEmpty()) "" else if (ask) " · 同名冲突，需用户选择" else " · 同名冲突但头部优势明显",
                "关键词 $keyword\n候选 " + result.joinToString(" / ") { "${it.fullName}(${it.stars}★)" },
            )
            result
        }

    private fun selfSummary(): RepoSummary = RepoSummary(
        owner = CatStoreInfo.REPO_OWNER,
        name = CatStoreInfo.REPO_NAME,
        fullName = CatStoreInfo.REPO_LABEL,
        description = null,
        stars = 0,
        language = "Kotlin",
        avatarUrl = null,
        htmlUrl = CatStoreInfo.PROJECT_URL,
    )

    /** Free-form search used by the "link a repository later" dialog. */
    suspend fun search(keyword: String): List<RepoSummary> = withContext(Dispatchers.IO) {
        val cleaned = searchKeyword(keyword, keyword)
        if (cleaned.isEmpty()) return@withContext emptyList()
        try {
            rank(api.searchRepositories(cleaned), keyword)
        } catch (e: ApiException) {
            throw ImportException(e.message ?: "检索失败")
        }
    }

    private fun searchKeyword(label: String, packageName: String): String {
        val keyword = label.trim()
            .replace(Regex("""["\\]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(48)
        if (keyword.isNotEmpty()) return "$keyword in:name,description"
        val tail = packageName.substringAfterLast('.').trim()
        return if (tail.isEmpty()) "" else "$tail in:name"
    }

    private fun rank(repositories: List<RepoSummary>, label: String): List<RepoSummary> {
        val needle = label.trim().lowercase()
        return repositories
            .sortedWith(
                compareByDescending<RepoSummary> { it.name.lowercase() == needle }
                    .thenByDescending { it.name.lowercase().contains(needle) }
                    .thenByDescending { it.language in listOf("Kotlin", "Java") }
                    .thenByDescending { it.stars },
            )
            .take(MAX_CANDIDATES)
    }

    /**
     * 同名仓库要不要问用户。
     *
     * GitHub 上同名仓库几乎是常态：PiliPlus 搜出来 4 个同名，animeko 3 个，legado 5 个，
     * 绝大多数是 fork。如果「同名就问」，导入十来个应用要挨个选一遍，等于把自动流程废掉。
     *
     * 所以只在**头部候选没有明显优势**时才问：主力仓库的星数得比第二名高一个量级（3 倍以上），
     * 并且不低于 [CONFIDENT_RANK_STARS]。达不到就说明从公开信息看不出哪个是真的，
     * 那时候替用户猜就是在赌——赌错的表现是整个版本线跟到别人的仓库上。
     */
    fun needsChoice(candidates: List<RepoSummary>): Boolean {
        val duplicated = candidates.groupBy { it.name.lowercase() }.filterValues { it.size > 1 }
        if (duplicated.isEmpty()) return false
        return duplicated.values.any { group ->
            val sorted = group.sortedByDescending { it.stars }
            val top = sorted[0].stars
            val runnerUp = sorted[1].stars
            !(top >= CONFIDENT_RANK_STARS && top >= runnerUp * DOMINANT_RANK_RATIO)
        }
    }

    fun installed(packageName: String): com.blackv5.catstore.domain.InstalledAppInfo? = inspector.installed(packageName)

    /** 校验清单里的镜像：模板必须是库认识的形式，id 不能为空且去重，保持清单里的顺序。 */
    private fun sanitizeMirrors(raw: List<MirrorSetting>): List<MirrorSetting> {
        val seen = mutableSetOf<String>()
        return raw.mapNotNull { mirror ->
            val id = mirror.id.trim()
            val name = mirror.name.trim()
            val template = mirror.template.trim()
            if (id.isEmpty() || name.isEmpty() || id in seen) return@mapNotNull null
            val error = if (mirror.apiEnabled) {
                MirrorResolver.validateApiTemplate(template)
            } else {
                MirrorResolver.validateTemplate(template)
            }
            if (error != null) return@mapNotNull null
            seen += id
            mirror.copy(id = id, name = name, template = template)
        }
    }

    private fun sanitize(raw: TrackedApp): TrackedApp? {
        if (!packagePattern.matches(raw.packageName)) return null
        val owner = raw.owner.trim()
        val repo = raw.repo.trim()
        // Entries imported without a repository are valid and simply wait to be linked later;
        // a half-filled pair is not.
        val linked = owner.isNotEmpty() || repo.isNotEmpty()
        if (linked && RepoRef.parse("$owner/$repo") == null) return null
        if (raw.displayName.isBlank()) return null
        val pin = raw.pin?.let { pin ->
            if (pin.assetName.isBlank() || !assetPattern.matches(pin.assetName)) return null
            pin.copy(stableKey = AssetIdentity.stableKey(pin.assetName))
        }
        return raw.copy(
            owner = owner,
            repo = repo,
            displayName = raw.displayName.trim(),
            pin = pin,
            updateAvailable = false,
            pinState = if (pin != null) PinState.MATCHED else PinState.NONE,
            lastError = null,
        )
    }

    private fun readLimited(uri: Uri, maxBytes: Int): ByteArray? {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw ImportException("清单文件过大")
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
        return null
    }

    private companion object {
        const val MAX_IMPORT_BYTES = 4 * 1024 * 1024
        const val MAX_APK_BYTES = 300L * 1024L * 1024L
        const val MAX_CANDIDATES = 4

        /** 头部仓库至少要这么多星，才有资格「不问用户直接选它」。 */
        const val CONFIDENT_RANK_STARS = 20
        const val DOMINANT_RANK_RATIO = 3
    }
}
