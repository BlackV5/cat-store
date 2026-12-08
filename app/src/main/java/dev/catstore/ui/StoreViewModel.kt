package dev.catstore.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.catstore.AppGraph
import dev.catstore.BuildConfig
import dev.catstore.CatStoreInfo
import dev.catstore.data.ApiException
import dev.catstore.data.DownloadException
import dev.catstore.data.ImportException
import dev.catstore.data.RepoRef
import dev.catstore.domain.AssetIdentity
import dev.catstore.domain.AssetPin
import dev.catstore.domain.AutoMatchItem
import dev.catstore.domain.DownloadProgress
import dev.catstore.domain.ImportCandidate
import dev.catstore.domain.ImportReport
import dev.catstore.domain.InstallOutcome
import dev.catstore.domain.MirrorSetting
import dev.catstore.domain.ReleaseAsset
import dev.catstore.domain.SelfUpdate
import dev.catstore.domain.TrackedApp
import dev.catstore.domain.UpdateResolution
import dev.catstore.domain.UpdateResolver
import dev.catstore.domain.VersionMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class StoreViewModel(private val graph: AppGraph) : ViewModel() {

    private val _state = MutableStateFlow(StoreUiState())
    val state: StateFlow<StoreUiState> = _state.asStateFlow()

    private val installJobs = mutableMapOf<String, Job>()
    private var searchJob: Job? = null
    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            graph.library.apps.collect { apps ->
                _state.update { current ->
                    val detail = current.detail
                    current.copy(
                        library = apps,
                        libraryLoading = false,
                        detail = detail?.copy(
                            tracked = apps.firstOrNull {
                                it.owner.equals(detail.summary.owner, true) &&
                                    it.repo.equals(detail.summary.name, true)
                            },
                        ),
                    )
                }
            }
        }
        viewModelScope.launch {
            graph.settings.settings.collect { settings ->
                _state.update { it.copy(settings = settings) }
            }
        }
        viewModelScope.launch {
            graph.library.load()
            graph.settings.load()
            _state.update {
                it.copy(
                    installPermission = graph.installer.hasInstallPermission(),
                    appSignature = graph.appSignature,
                )
            }
            refreshInstalledStatus()
            if (graph.settings.current.autoCheckOnLaunch) checkUpdates(silent = true)
        }
    }

    fun selectTab(tab: MainTab) {
        _state.update { it.copy(tab = tab) }
    }

    fun setQuery(value: String) {
        _state.update { it.copy(query = value) }
    }

    fun search() {
        val query = _state.value.query.trim().ifEmpty { DEFAULT_QUERY }
        searchJob?.cancel()
        _state.update { it.copy(query = query, searching = true, searchError = null) }
        searchJob = viewModelScope.launch {
            try {
                val results = graph.api.searchRepositories(query)
                _state.update { it.copy(searchResults = results, searching = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update { it.copy(searching = false, searchError = userMessage(t)) }
            }
        }
    }

    fun openRepo(owner: String, repo: String) {
        _state.update {
            it.copy(
                overlay = Overlay.Repo(owner, repo),
                detail = null,
                detailLoading = true,
                detailError = null,
            )
        }
        viewModelScope.launch { loadDetail(owner, repo) }
    }

    fun closeOverlay() {
        _state.value.importState.stagedApks.forEach { graph.importer.discard(it.file) }
        _state.update {
            it.copy(
                overlay = null,
                detail = null,
                detailError = null,
                importState = ImportUiState(),
            )
        }
    }

    fun openImport() {
        _state.update { it.copy(overlay = Overlay.Import, importState = ImportUiState()) }
        loadInstalled()
    }

    fun openAbout() {
        _state.update {
            val current = it.selfUpdate ?: SelfUpdate(BuildConfig.VERSION_NAME)
            it.copy(overlay = Overlay.About, selfUpdate = current)
        }
    }

    fun openApp(packageName: String) {
        if (!graph.installer.launch(packageName)) {
            postMessage("无法启动该应用")
        }
    }

    fun uninstall(packageName: String) {
        graph.installer.requestUninstall(packageName)
        postMessage("已打开卸载确认")
    }

    fun removeApp(packageName: String) {
        viewModelScope.launch {
            graph.library.remove(packageName)
            _state.update { it.copy(downloads = it.downloads - packageName) }
            postMessage("已从库中移除")
        }
    }

    fun openInstallPermissionSettings() {
        graph.installer.openInstallPermissionSettings()
    }

    fun onResume() {
        _state.update {
            it.copy(
                installPermission = graph.installer.hasInstallPermission(),
                appSignature = graph.appSignature,
            )
        }
        refreshInstalledStatus()
    }

    fun checkUpdates(silent: Boolean = false) {
        if (checkJob?.isActive == true) return
        val apps = graph.library.apps.value.filter { it.hasRepo }
        if (apps.isEmpty()) {
            if (!silent) postMessage("库里还没有已关联仓库的应用")
            return
        }
        checkJob = viewModelScope.launch {
            _state.update { it.copy(checking = true, checkProgress = "0/${apps.size}") }
            apps.forEachIndexed { index, app ->
                _state.update { it.copy(checkProgress = "${index + 1}/${apps.size}") }
                checkOne(app)
                delay(220)
            }
            _state.update { it.copy(checking = false, checkProgress = "") }
            if (!silent) postMessage("更新检查完成")
        }
    }

    fun updateApp(app: TrackedApp) {
        if (!app.hasRepo) {
            openLink(app.packageName)
            return
        }
        if (installJobs.containsKey(app.packageName)) {
            postMessage("该应用正在处理中")
            return
        }
        viewModelScope.launch {
            try {
                val releases = graph.api.releases(app.owner, app.repo)
                val includePre = app.includePrerelease || graph.settings.current.includePrerelease
                when (val resolution = UpdateResolver.resolve(app, releases, graph.deviceAbis, includePre)) {
                    is UpdateResolution.Target -> {
                        if (app.installedVersionCode > 0L && !resolution.isUpdate) {
                            postMessage("${app.displayName} 已是最新版本")
                            return@launch
                        }
                        launchInstall(
                            InstallPlan(
                                key = app.packageName,
                                owner = app.owner,
                                repo = app.repo,
                                tag = resolution.tag,
                                publishedAt = resolution.publishedAt,
                                asset = resolution.asset,
                                lock = app.pin != null,
                                existing = app,
                                iconUrl = app.iconUrl,
                                payload = null,
                            ),
                        )
                    }

                    is UpdateResolution.PinMissing -> {
                        graph.library.update(app.packageName) {
                            it.copy(
                                pinMissing = true,
                                updateAvailable = false,
                                lastError = "锁定的文件 ${resolution.expectedName} 不存在",
                                lastCheckedAt = System.currentTimeMillis(),
                            )
                        }
                        postMessage("锁定文件在新版本中不存在，已取消更新")
                    }

                    UpdateResolution.NoRelease -> postMessage("仓库没有可用的 Release")
                    UpdateResolution.NoCompatibleAsset -> postMessage("没有与设备 ABI 兼容的 APK")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                postMessage(userMessage(t))
            }
        }
    }

    /**
     * Locks or unlocks the tracked asset at any time. Unlocking keeps following whatever APK the
     * newest release offers; locking pins the currently known file by its version-less fingerprint.
     */
    fun setLock(app: TrackedApp, lock: Boolean) {
        if (!app.hasRepo) {
            postMessage("请先关联仓库，再锁定下载文件")
            return
        }
        viewModelScope.launch {
            if (!lock) {
                graph.library.update(app.packageName) {
                    it.copy(pin = null, pinMissing = false, lastError = null)
                }
                postMessage("已解锁，更新时会选择最新 Release 中最合适的 APK")
                return@launch
            }
            val knownName = app.latestAssetName
            if (knownName != null) {
                graph.library.update(app.packageName) {
                    it.copy(
                        pin = AssetPin(
                            assetName = knownName,
                            stableKey = AssetIdentity.stableKey(knownName),
                            releaseTag = app.latestTag,
                        ),
                        pinMissing = false,
                        lastError = null,
                    )
                }
                postMessage("已锁定 $knownName")
                return@launch
            }
            try {
                val releases = graph.api.releases(app.owner, app.repo)
                val includePre = app.includePrerelease || graph.settings.current.includePrerelease
                when (val resolution = UpdateResolver.resolve(app.copy(pin = null), releases, graph.deviceAbis, includePre)) {
                    is UpdateResolution.Target -> {
                        graph.library.update(app.packageName) {
                            it.copy(
                                pin = AssetIdentity.makePin(resolution.asset, resolution.tag),
                                latestTag = resolution.tag,
                                latestAssetName = resolution.asset.name,
                                latestPublishedAt = resolution.publishedAt,
                                pinMissing = false,
                                lastError = null,
                                lastCheckedAt = System.currentTimeMillis(),
                            )
                        }
                        postMessage("已锁定 ${resolution.asset.name}")
                    }

                    else -> postMessage("这个仓库没有可锁定的 APK，请到仓库详情里手动选择")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                postMessage(userMessage(t))
            }
        }
    }

    fun checkSelfUpdate() {
        val current = _state.value.selfUpdate ?: SelfUpdate(BuildConfig.VERSION_NAME)
        _state.update { it.copy(selfUpdate = current.copy(checking = true, error = null)) }
        viewModelScope.launch {
            try {
                val releases = graph.api.releases(CatStoreInfo.REPO_OWNER, CatStoreInfo.REPO_NAME)
                    .filter { !it.draft && !it.prerelease }
                val latest = releases.maxByOrNull { it.publishedAt ?: 0L }
                if (latest == null) {
                    _state.update {
                        it.copy(
                            selfUpdate = current.copy(
                                checking = false,
                                error = "发布仓库里还没有正式版本",
                            ),
                        )
                    }
                    return@launch
                }
                _state.update {
                    it.copy(
                        selfUpdate = current.copy(
                            checking = false,
                            latestVersion = VersionMath.normalize(latest.tag),
                            tag = latest.tag,
                            publishedAt = latest.publishedAt,
                            htmlUrl = latest.htmlUrl,
                            newer = VersionMath.isNewer(latest.tag, BuildConfig.VERSION_NAME),
                            error = null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        selfUpdate = current.copy(
                            checking = false,
                            error = "无法检查更新：${userMessage(t)}",
                        ),
                    )
                }
            }
        }
    }

    fun installFromDetail(asset: ReleaseAsset, lock: Boolean) {
        val detail = _state.value.detail ?: return
        val release = detail.releases.firstOrNull { info -> info.assets.any { it.id == asset.id } } ?: return
        val existing = graph.library.apps.value.firstOrNull {
            it.owner.equals(detail.summary.owner, true) && it.repo.equals(detail.summary.name, true)
        }
        val key = existing?.packageName ?: "repo:${detail.summary.owner}/${detail.summary.name}"
        launchInstall(
            InstallPlan(
                key = key,
                owner = detail.summary.owner,
                repo = detail.summary.name,
                tag = release.tag,
                publishedAt = release.publishedAt,
                asset = asset,
                lock = lock,
                existing = existing,
                iconUrl = detail.summary.avatarUrl,
                payload = null,
            ),
        )
    }

    fun cancelDownload(key: String) {
        installJobs.remove(key)?.cancel()
        clearDownload(key)
    }

    fun dismissDownload(key: String) {
        clearDownload(key)
    }

    fun setIncludePrerelease(enabled: Boolean) {
        viewModelScope.launch { graph.settings.setIncludePrerelease(enabled) }
    }

    fun setAutoCheckOnLaunch(enabled: Boolean) {
        viewModelScope.launch { graph.settings.setAutoCheckOnLaunch(enabled) }
    }

    fun setMirrorEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { graph.settings.setMirrorEnabled(id, enabled) }
    }

    fun saveMirror(existingId: String?, name: String, template: String) {
        val error = dev.catstore.data.MirrorResolver.validateTemplate(template)
        if (error != null) {
            postMessage(error)
            return
        }
        val mirror = MirrorSetting(
            id = existingId ?: "custom-${System.currentTimeMillis()}",
            name = name.trim().ifEmpty { "自定义镜像" },
            template = template.trim(),
            enabled = true,
        )
        viewModelScope.launch {
            graph.settings.upsertMirror(mirror)
            postMessage("镜像已保存")
        }
    }

    fun deleteMirror(id: String) {
        viewModelScope.launch { graph.settings.deleteMirror(id) }
    }

    fun moveMirror(id: String, delta: Int) {
        viewModelScope.launch { graph.settings.moveMirror(id, delta) }
    }

    fun testMirror(mirror: MirrorSetting) {
        viewModelScope.launch {
            val result = graph.mirrorTester.test(mirror)
            _state.update { it.copy(mirrorTests = it.mirrorTests + (mirror.id to result)) }
        }
    }

    fun setImportMode(mode: ImportMode) {
        _state.update { it.copy(importState = it.importState.copy(mode = mode, error = null)) }
    }

    fun setImportFilter(value: String) {
        _state.update { it.copy(importState = it.importState.copy(filter = value)) }
    }

    fun toggleImported(packageName: String) {
        _state.update { current ->
            val selected = current.importState.selected
            val next = if (packageName in selected) selected - packageName else selected + packageName
            current.copy(importState = current.importState.copy(selected = next))
        }
    }

    fun selectVisibleInstalled() {
        _state.update { current ->
            val visible = current.importState.filteredInstalled().map { it.packageName }.toSet()
            val allSelected = visible.isNotEmpty() && visible.all { it in current.importState.selected }
            val next = if (allSelected) {
                current.importState.selected - visible
            } else {
                current.importState.selected + visible
            }
            current.copy(importState = current.importState.copy(selected = next))
        }
    }

    fun pickApks(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _state.update { it.copy(importState = it.importState.copy(staging = true, error = null)) }
            val added = mutableListOf<dev.catstore.domain.ApkInfo>()
            var problem: String? = null
            uris.forEach { uri ->
                try {
                    added += graph.importer.stageApk(uri)
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    if (problem == null) problem = userMessage(t)
                }
            }
            _state.update { current ->
                val merged = (current.importState.stagedApks + added).distinctBy { it.packageName }
                current.copy(
                    importState = current.importState.copy(
                        stagedApks = merged,
                        staging = false,
                        error = problem,
                    ),
                )
            }
        }
    }

    fun removeStagedApk(packageName: String) {
        val target = _state.value.importState.stagedApks.firstOrNull { it.packageName == packageName }
        target?.let { graph.importer.discard(it.file) }
        _state.update { current ->
            current.copy(
                importState = current.importState.copy(
                    stagedApks = current.importState.stagedApks.filterNot { it.packageName == packageName },
                ),
            )
        }
    }

    fun loadInstalled(force: Boolean = false) {
        val importUi = _state.value.importState
        if (!force && (importUi.installedLoading || importUi.installedApps.isNotEmpty())) return
        viewModelScope.launch {
            _state.update { it.copy(importState = it.importState.copy(installedLoading = true)) }
            val apps = withContext(Dispatchers.IO) { graph.installedApps.list() }
            _state.update {
                it.copy(importState = it.importState.copy(installedApps = apps, installedLoading = false))
            }
        }
    }

    /** Auto mode: search GitHub by each app name, one API call per app. */
    fun startAutoMatch() {
        val importUi = _state.value.importState
        val targets = importUi.installedApps.filter { it.packageName in importUi.selected }
        if (targets.isEmpty()) {
            _state.update { it.copy(importState = it.importState.copy(error = "请先选择要导入的应用")) }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    importState = it.importState.copy(
                        matching = true,
                        error = null,
                        matches = emptyList(),
                        selectedMatches = emptySet(),
                        matchProgress = "0/${targets.size}",
                    ),
                )
            }
            val collected = mutableListOf<AutoMatchItem>()
            targets.forEachIndexed { index, app ->
                _state.update {
                    it.copy(importState = it.importState.copy(matchProgress = "${index + 1}/${targets.size}"))
                }
                val known = graph.library.apps.value.firstOrNull { it.packageName == app.packageName }
                val knownOwner = known?.owner.orEmpty()
                val knownRepo = known?.repo.orEmpty()
                val item = try {
                    val candidates = graph.importer.autoMatch(app.label, app.packageName)
                    val knownIndex = candidates.indexOfFirst {
                        knownOwner.isNotEmpty() &&
                            knownOwner.equals(it.owner, true) &&
                            knownRepo.equals(it.name, true)
                    }
                    AutoMatchItem(
                        packageName = app.packageName,
                        label = app.label,
                        versionName = app.versionName,
                        versionCode = app.versionCode,
                        signatureSha256 = app.signatureSha256,
                        candidates = candidates,
                        chosen = if (knownIndex >= 0) knownIndex else if (candidates.isEmpty()) -1 else 0,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    AutoMatchItem(
                        packageName = app.packageName,
                        label = app.label,
                        versionName = app.versionName,
                        versionCode = app.versionCode,
                        signatureSha256 = app.signatureSha256,
                        candidates = emptyList(),
                        chosen = -1,
                        error = userMessage(t),
                    )
                }
                collected += item
                _state.update {
                    it.copy(
                        importState = it.importState.copy(
                            matches = collected.toList(),
                            selectedMatches = it.importState.selectedMatches + item.packageName,
                        ),
                    )
                }
                delay(180)
            }
            _state.update { it.copy(importState = it.importState.copy(matching = false, matchProgress = "")) }
        }
    }

    fun setMatchCandidate(packageName: String, index: Int) {
        _state.update { current ->
            current.copy(
                importState = current.importState.copy(
                    matches = current.importState.matches.map {
                        if (it.packageName == packageName) it.copy(chosen = index) else it
                    },
                ),
            )
        }
    }

    fun toggleMatch(packageName: String) {
        _state.update { current ->
            val picked = current.importState.selectedMatches
            val next = if (packageName in picked) picked - packageName else picked + packageName
            current.copy(importState = current.importState.copy(selectedMatches = next))
        }
    }

    fun clearImportSelection() {
        _state.value.importState.stagedApks.forEach { graph.importer.discard(it.file) }
        _state.update {
            it.copy(
                importState = it.importState.copy(
                    stagedApks = emptyList(),
                    selected = emptySet(),
                    matches = emptyList(),
                    selectedMatches = emptySet(),
                    error = null,
                ),
            )
        }
    }

    fun openLink(packageName: String) {
        _state.update {
            it.copy(
                importState = it.importState.copy(
                    linkTarget = packageName,
                    linkInput = "",
                    linkResults = emptyList(),
                    linkError = null,
                ),
            )
        }
    }

    fun closeLink() {
        _state.update {
            it.copy(
                importState = it.importState.copy(
                    linkTarget = null,
                    linkInput = "",
                    linkResults = emptyList(),
                    linkError = null,
                    linking = false,
                ),
            )
        }
    }

    fun setLinkInput(value: String) {
        _state.update {
            it.copy(importState = it.importState.copy(linkInput = value, linkError = null))
        }
    }

    fun searchLink() {
        val input = _state.value.importState.linkInput.trim()
        if (input.isEmpty()) {
            _state.update { it.copy(importState = it.importState.copy(linkError = "输入仓库地址或应用名称")) }
            return
        }
        val ref = RepoRef.parse(input)
        if (ref != null) {
            applyLink(ref.first, ref.second)
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(importState = it.importState.copy(linkSearching = true, linkError = null, linkResults = emptyList()))
            }
            try {
                val results = graph.importer.search(input)
                _state.update {
                    it.copy(
                        importState = it.importState.copy(
                            linkSearching = false,
                            linkResults = results,
                            linkError = if (results.isEmpty()) "没有找到匹配的仓库，请直接粘贴 owner/repo" else null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update {
                    it.copy(importState = it.importState.copy(linkSearching = false, linkError = userMessage(t)))
                }
            }
        }
    }

    fun applyLink(owner: String, repo: String) {
        val target = _state.value.importState.linkTarget ?: return
        viewModelScope.launch {
            _state.update { it.copy(importState = it.importState.copy(linking = true, linkError = null)) }
            try {
                val candidate = graph.importer.validateRepo(owner, repo, graph.deviceAbis)
                val now = System.currentTimeMillis()
                graph.library.update(target) { current ->
                    current.copy(
                        owner = candidate.summary.owner,
                        repo = candidate.summary.name,
                        displayName = current.displayName.ifBlank { candidate.summary.name },
                        iconUrl = current.iconUrl ?: candidate.summary.avatarUrl,
                        pin = candidate.pin,
                        latestTag = candidate.tag,
                        latestAssetName = candidate.asset.name,
                        latestPublishedAt = candidate.publishedAt,
                        updateAvailable = false,
                        pinMissing = false,
                        lastError = null,
                        lastCheckedAt = now,
                    )
                }
                _state.update {
                    it.copy(
                        importState = it.importState.copy(
                            linking = false,
                            linkTarget = null,
                            linkInput = "",
                            linkResults = emptyList(),
                            linkError = null,
                        ),
                    )
                }
                postMessage("已关联 ${candidate.summary.fullName}")
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update {
                    it.copy(importState = it.importState.copy(linking = false, linkError = userMessage(t)))
                }
            }
        }
    }

    fun confirmImport() {
        when (_state.value.importState.mode) {
            ImportMode.Auto -> confirmAuto()
            ImportMode.Manual -> confirmManual()
        }
    }

    private fun confirmAuto() {
        val importUi = _state.value.importState
        val rows = importUi.matches.filter { it.packageName in importUi.selectedMatches }
        if (rows.isEmpty()) {
            _state.update { it.copy(importState = it.importState.copy(error = "请至少勾选一个要导入的应用")) }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    importState = it.importState.copy(
                        importing = true,
                        error = null,
                        report = null,
                        importProgress = "0/${rows.size}",
                    ),
                )
            }
            val details = mutableListOf<String>()
            var linked = 0
            var pending = 0
            rows.forEachIndexed { index, row ->
                _state.update {
                    it.copy(importState = it.importState.copy(importProgress = "${index + 1}/${rows.size}"))
                }
                val repo = row.chosenRepo
                val candidate = if (repo == null) {
                    null
                } else {
                    try {
                        graph.importer.validateRepo(repo.owner, repo.name, graph.deviceAbis)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        details += "${row.label}：${userMessage(t)}"
                        null
                    }
                }
                val entry = if (candidate != null) appFromMatch(row, candidate) else pendingEntry(row)
                graph.library.upsert(entry)
                if (entry.hasRepo) linked++ else pending++
                delay(60)
            }
            _state.update {
                it.copy(
                    importState = it.importState.copy(
                        importing = false,
                        importProgress = "",
                        matches = emptyList(),
                        selectedMatches = emptySet(),
                        selected = emptySet(),
                        report = ImportReport(imported = linked + pending, skipped = 0, failed = 0, details = details),
                    ),
                )
            }
            postMessage("已关联 $linked 个，待关联 $pending 个")
        }
    }

    private fun confirmManual() {
        val importUi = _state.value.importState
        val apks = importUi.stagedApks
        val installed = importUi.installedApps.filter { it.packageName in importUi.selected }
        if (apks.isEmpty() && installed.isEmpty()) {
            _state.update { it.copy(importState = it.importState.copy(error = "请选择 APK 文件或已安装应用")) }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(importState = it.importState.copy(importing = true, error = null, report = null))
            }
            var linked = 0
            var pending = 0
            val known = graph.library.apps.value.associateBy { it.packageName }

            apks.forEach { apk ->
                val local = graph.inspector.installed(apk.packageName)
                val entry = manualEntry(
                    packageName = apk.packageName,
                    label = apk.label,
                    versionName = local?.versionName ?: apk.versionName,
                    versionCode = local?.versionCode ?: apk.versionCode,
                    signature = local?.signatureSha256 ?: apk.signatureSha256,
                    installedNow = local != null,
                    keep = known[apk.packageName],
                )
                graph.library.upsert(entry)
                if (entry.hasRepo) linked++ else pending++
                graph.importer.discard(apk.file)
            }
            installed.forEach { app ->
                val entry = manualEntry(
                    packageName = app.packageName,
                    label = app.label,
                    versionName = app.versionName,
                    versionCode = app.versionCode,
                    signature = app.signatureSha256,
                    installedNow = true,
                    keep = known[app.packageName],
                )
                graph.library.upsert(entry)
                if (entry.hasRepo) linked++ else pending++
            }
            _state.update {
                it.copy(
                    importState = it.importState.copy(
                        importing = false,
                        stagedApks = emptyList(),
                        selected = emptySet(),
                        report = ImportReport(imported = linked + pending, skipped = 0, failed = 0),
                    ),
                )
            }
            postMessage("已导入 ${linked + pending} 个，待关联 $pending 个")
        }
    }

    private fun appFromMatch(row: AutoMatchItem, candidate: ImportCandidate): TrackedApp {
        val local = graph.inspector.installed(row.packageName)
        val now = System.currentTimeMillis()
        return TrackedApp(
            packageName = row.packageName,
            owner = candidate.summary.owner,
            repo = candidate.summary.name,
            displayName = row.label.ifBlank { candidate.summary.name },
            iconUrl = candidate.summary.avatarUrl,
            installedVersionName = local?.versionName ?: row.versionName,
            installedVersionCode = local?.versionCode ?: row.versionCode,
            installedTag = local?.versionName ?: row.versionName,
            installedPublishedAt = if (local != null) now else null,
            signatureSha256 = local?.signatureSha256 ?: row.signatureSha256,
            pin = candidate.pin,
            latestTag = candidate.tag,
            latestAssetName = candidate.asset.name,
            latestPublishedAt = candidate.publishedAt,
            updateAvailable = false,
            lastCheckedAt = now,
        )
    }

    private fun pendingEntry(row: AutoMatchItem): TrackedApp {
        val local = graph.inspector.installed(row.packageName)
        val now = System.currentTimeMillis()
        return TrackedApp(
            packageName = row.packageName,
            owner = "",
            repo = "",
            displayName = row.label.ifBlank { row.packageName },
            installedVersionName = local?.versionName ?: row.versionName,
            installedVersionCode = local?.versionCode ?: row.versionCode,
            installedTag = local?.versionName ?: row.versionName,
            installedPublishedAt = if (local != null) now else null,
            signatureSha256 = local?.signatureSha256 ?: row.signatureSha256,
            lastCheckedAt = now,
        )
    }

    private fun manualEntry(
        packageName: String,
        label: String,
        versionName: String?,
        versionCode: Long,
        signature: String?,
        installedNow: Boolean,
        keep: TrackedApp?,
    ): TrackedApp {
        val now = System.currentTimeMillis()
        return TrackedApp(
            packageName = packageName,
            owner = keep?.owner.orEmpty(),
            repo = keep?.repo.orEmpty(),
            displayName = label.ifBlank { keep?.displayName.orEmpty() }.ifBlank { packageName },
            iconUrl = keep?.iconUrl,
            installedVersionName = versionName ?: keep?.installedVersionName,
            installedVersionCode = versionCode.takeIf { it > 0L } ?: keep?.installedVersionCode ?: 0L,
            installedTag = versionName ?: keep?.installedTag,
            installedPublishedAt = if (installedNow) now else keep?.installedPublishedAt,
            signatureSha256 = signature ?: keep?.signatureSha256,
            pin = keep?.pin,
            includePrerelease = keep?.includePrerelease ?: false,
            latestTag = keep?.latestTag,
            latestAssetName = keep?.latestAssetName,
            latestPublishedAt = keep?.latestPublishedAt,
            updateAvailable = false,
            pinMissing = keep?.pinMissing ?: false,
            lastError = null,
            lastCheckedAt = keep?.lastCheckedAt ?: now,
        )
    }

    fun importLibrary(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(importState = it.importState.copy(importing = true, error = null, report = null)) }
            try {
                val parsed = graph.importer.readImport(uri)
                val added = graph.library.addMissing(parsed.apps)
                val report = ImportReport(
                    imported = added,
                    skipped = parsed.apps.size - added,
                    failed = parsed.failed,
                    details = parsed.details,
                )
                _state.update {
                    it.copy(importState = it.importState.copy(importing = false, report = report))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update {
                    it.copy(importState = it.importState.copy(importing = false, error = userMessage(t)))
                }
            }
        }
    }

    fun exportLibrary(uri: Uri) {
        viewModelScope.launch {
            val apps = graph.library.apps.value
            val ok = graph.importer.writeExport(uri, apps)
            postMessage(if (ok) "已导出 ${apps.size} 个应用" else "导出失败")
        }
    }

    fun dismissImportReport() {
        _state.update { it.copy(importState = it.importState.copy(report = null)) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private suspend fun loadDetail(owner: String, repo: String) {
        try {
            val summary = graph.api.repository(owner, repo)
            val releases = graph.api.releases(owner, repo)
            val tracked = graph.library.apps.value.firstOrNull {
                it.owner.equals(owner, true) && it.repo.equals(repo, true)
            }
            if (_state.value.overlay != Overlay.Repo(owner, repo)) return
            _state.update {
                it.copy(
                    detail = RepoDetailState(summary = summary, releases = releases, tracked = tracked),
                    detailLoading = false,
                    detailError = null,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            if (_state.value.overlay != Overlay.Repo(owner, repo)) return
            _state.update { it.copy(detailLoading = false, detailError = userMessage(t)) }
        }
    }

    private suspend fun checkOne(app: TrackedApp) {
        val local = graph.inspector.installed(app.packageName)
        val base = if (local == null) {
            app.copy(
                installedVersionName = null,
                installedVersionCode = 0L,
                installedTag = null,
                installedPublishedAt = null,
                installedDigest = null,
            )
        } else {
            app.copy(
                installedVersionName = local.versionName,
                installedVersionCode = local.versionCode,
                signatureSha256 = local.signatureSha256 ?: app.signatureSha256,
            )
        }

        if (base != app) {
            graph.library.update(app.packageName) { current ->
                current.copy(
                    installedVersionName = base.installedVersionName,
                    installedVersionCode = base.installedVersionCode,
                    installedTag = base.installedTag,
                    installedPublishedAt = base.installedPublishedAt,
                    installedDigest = base.installedDigest,
                    signatureSha256 = base.signatureSha256,
                )
            }
        }

        val installed = local != null
        try {
            val releases = graph.api.releases(app.owner, app.repo)
            val includePre = app.includePrerelease || graph.settings.current.includePrerelease
            when (val resolution = UpdateResolver.resolve(base, releases, graph.deviceAbis, includePre)) {
                is UpdateResolution.Target -> {
                    graph.library.update(app.packageName) { current ->
                        current.copy(
                            latestTag = resolution.tag,
                            latestAssetName = resolution.asset.name,
                            latestPublishedAt = resolution.publishedAt,
                            updateAvailable = installed && resolution.isUpdate,
                            pinMissing = false,
                            lastError = null,
                            lastCheckedAt = System.currentTimeMillis(),
                        )
                    }
                }

                is UpdateResolution.PinMissing -> {
                    graph.library.update(app.packageName) { current ->
                        current.copy(
                            pinMissing = true,
                            updateAvailable = false,
                            lastError = "锁定的文件 ${resolution.expectedName} 不存在",
                            lastCheckedAt = System.currentTimeMillis(),
                        )
                    }
                }

                UpdateResolution.NoRelease -> {
                    graph.library.update(app.packageName) { current ->
                        current.copy(
                            updateAvailable = false,
                            lastError = "仓库没有可用的 Release",
                            lastCheckedAt = System.currentTimeMillis(),
                        )
                    }
                }

                UpdateResolution.NoCompatibleAsset -> {
                    graph.library.update(app.packageName) { current ->
                        current.copy(
                            updateAvailable = false,
                            lastError = "没有与设备 ABI 兼容的 APK",
                            lastCheckedAt = System.currentTimeMillis(),
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            graph.library.update(app.packageName) { current ->
                current.copy(
                    updateAvailable = false,
                    lastError = userMessage(t),
                    lastCheckedAt = System.currentTimeMillis(),
                )
            }
        }
    }

    private fun launchInstall(plan: InstallPlan) {
        if (installJobs.containsKey(plan.key)) {
            postMessage("该任务正在进行中")
            return
        }

        val initial = if (plan.payload != null) {
            DownloadView.Installing(plan.asset.name)
        } else {
            DownloadView.Running(
                assetName = plan.asset.name,
                received = 0L,
                total = plan.asset.size.takeIf { it > 0L },
                source = "准备下载",
            )
        }

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            var payload: File? = plan.payload
            try {
                setDownload(plan.key, initial)
                if (payload == null) {
                    val downloaded = graph.downloader.download(
                        asset = plan.asset,
                        owner = plan.owner,
                        repo = plan.repo,
                        tag = plan.tag,
                        mirrors = graph.settings.current.mirrors,
                        onProgress = { progress: DownloadProgress ->
                            setDownload(
                                plan.key,
                                DownloadView.Running(
                                    assetName = plan.asset.name,
                                    received = progress.received,
                                    total = progress.total,
                                    source = progress.source,
                                ),
                            )
                        },
                    )
                    payload = downloaded.file
                }

                setDownload(plan.key, DownloadView.Installing(plan.asset.name))
                val payloadFile: File = payload ?: throw IllegalStateException("没有可安装的文件")
                val archive = graph.inspector.inspect(payloadFile)
                    ?: throw IllegalStateException("APK 无法解析，文件可能已损坏")

                if (plan.existing != null && archive.packageName != plan.existing.packageName) {
                    throw IllegalStateException(
                        "文件包名为 ${archive.packageName}，与 ${plan.existing.packageName} 不一致",
                    )
                }

                val installed = graph.inspector.installed(archive.packageName)
                verifySignature(plan.existing, installed?.signatureSha256, archive.signatureSha256)
                verifyVersion(installed?.versionCode, archive.versionCode)

                if (!graph.installer.hasInstallPermission()) {
                    graph.installer.openInstallPermissionSettings()
                    throw IllegalStateException("请先允许 Cat Store 安装未知应用，然后重试")
                }

                when (val outcome = graph.installer.install(payloadFile, archive.packageName)) {
                    is InstallOutcome.Failure -> throw IllegalStateException(outcome.message)
                    InstallOutcome.Success -> Unit
                }

                val after = awaitInstalled(archive.packageName)
                val pin = if (plan.lock) {
                    AssetIdentity.makePin(plan.asset, plan.tag)
                } else {
                    plan.existing?.pin?.takeIf {
                        it.effectiveKey() == AssetIdentity.stableKey(plan.asset.name)
                    }
                }
                val base = plan.existing ?: TrackedApp(
                    packageName = archive.packageName,
                    owner = plan.owner,
                    repo = plan.repo,
                    displayName = archive.label,
                    iconUrl = plan.iconUrl,
                )
                val updated = base.copy(
                    owner = plan.owner,
                    repo = plan.repo,
                    displayName = base.displayName.ifBlank { archive.label },
                    iconUrl = base.iconUrl ?: plan.iconUrl,
                    installedVersionName = after?.versionName ?: archive.versionName,
                    installedVersionCode = after?.versionCode ?: archive.versionCode,
                    installedTag = plan.tag,
                    installedPublishedAt = plan.publishedAt,
                    installedDigest = plan.asset.digest,
                    signatureSha256 = archive.signatureSha256 ?: after?.signatureSha256
                        ?: plan.existing?.signatureSha256,
                    pin = pin,
                    latestTag = plan.tag,
                    latestAssetName = plan.asset.name,
                    latestPublishedAt = plan.publishedAt,
                    updateAvailable = false,
                    pinMissing = false,
                    lastError = null,
                    lastCheckedAt = System.currentTimeMillis(),
                )
                graph.library.upsert(updated)
                setDownload(plan.key, DownloadView.Done(plan.asset.name))
                postMessage("已安装 ${updated.displayName}")
                payloadFile.delete()
                payload = null
                delay(2200)
                clearDownload(plan.key)
            } catch (e: CancellationException) {
                payload?.let { graph.importer.discard(it) }
                clearDownload(plan.key)
                throw e
            } catch (t: Throwable) {
                payload?.let { graph.importer.discard(it) }
                setDownload(plan.key, DownloadView.Failed(plan.asset.name, userMessage(t)))
            } finally {
                installJobs.remove(plan.key)
            }
        }
        installJobs[plan.key] = job
        job.start()
    }

    private suspend fun awaitInstalled(packageName: String): dev.catstore.domain.InstalledAppInfo? {
        repeat(20) {
            graph.inspector.installed(packageName)?.let { return it }
            delay(150)
        }
        return graph.inspector.installed(packageName)
    }

    private fun verifySignature(
        existing: TrackedApp?,
        installedSignature: String?,
        archiveSignature: String?,
    ) {
        val actual = archiveSignature
            ?: throw IllegalStateException("无法读取下载文件的签名，已取消安装")

        if (installedSignature != null && !installedSignature.equals(actual, ignoreCase = true)) {
            throw IllegalStateException(
                "签名与已安装版本不一致（已安装 ${shortHash(installedSignature)}，文件 ${shortHash(actual)}）。" +
                    "继续安装会失败，已阻止",
            )
        }
        val expected = existing?.signatureSha256
        if (expected != null && !expected.equals(actual, ignoreCase = true)) {
            throw IllegalStateException(
                "签名与库中记录不一致（记录 ${shortHash(expected)}，文件 ${shortHash(actual)}），已阻止",
            )
        }
    }

    private fun verifyVersion(installedCode: Long?, archiveCode: Long) {
        if (installedCode == null || installedCode <= 0L || archiveCode <= 0L) return
        if (archiveCode < installedCode) {
            throw IllegalStateException(
                "下载的文件版本较旧（versionCode $archiveCode < $installedCode），已取消安装",
            )
        }
    }

    private fun refreshInstalledStatus() {
        viewModelScope.launch {
            graph.library.apps.value.forEach { app ->
                val local = graph.inspector.installed(app.packageName)
                if (local == null) {
                    if (app.installedVersionCode != 0L || app.installedTag != null || app.installedVersionName != null) {
                        graph.library.update(app.packageName) {
                            it.copy(
                                installedVersionName = null,
                                installedVersionCode = 0L,
                                installedTag = null,
                                installedPublishedAt = null,
                                installedDigest = null,
                                updateAvailable = false,
                            )
                        }
                    }
                } else if (
                    app.installedVersionCode != local.versionCode ||
                    app.installedVersionName != local.versionName ||
                    (local.signatureSha256 != null && app.signatureSha256 != local.signatureSha256)
                ) {
                    graph.library.update(app.packageName) {
                        it.copy(
                            installedVersionName = local.versionName,
                            installedVersionCode = local.versionCode,
                            signatureSha256 = local.signatureSha256 ?: it.signatureSha256,
                        )
                    }
                }
            }
        }
    }

    private fun setDownload(key: String, view: DownloadView) {
        _state.update { it.copy(downloads = it.downloads + (key to view)) }
    }

    private fun clearDownload(key: String) {
        _state.update { it.copy(downloads = it.downloads - key) }
    }

    private fun postMessage(text: String) {
        _state.update { it.copy(message = UiMessage(System.nanoTime(), text)) }
    }

    private fun shortHash(hash: String): String =
        hash.replace(":", "").take(12) + "…"

    private fun userMessage(t: Throwable): String = when (t) {
        is ApiException -> t.message ?: "GitHub 请求失败"
        is DownloadException -> t.message ?: "下载失败"
        is ImportException -> t.message ?: "导入失败"
        is java.net.UnknownHostException -> "无法连接网络，请检查网络或镜像设置"
        is java.net.SocketTimeoutException -> "网络超时，请重试"
        is SecurityException -> t.message ?: "签名校验失败"
        is IllegalStateException -> t.message ?: "操作失败"
        else -> t.message?.takeIf { it.isNotBlank() } ?: "操作失败（${t.javaClass.simpleName}）"
    }

    private data class InstallPlan(
        val key: String,
        val owner: String,
        val repo: String,
        val tag: String,
        val publishedAt: Long?,
        val asset: ReleaseAsset,
        val lock: Boolean,
        val existing: TrackedApp?,
        val iconUrl: String?,
        val payload: File?,
    )

    companion object {
        private const val DEFAULT_QUERY = "topic:android stars:>100"

        fun factory(graph: AppGraph): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(StoreViewModel::class.java)) {
                        "Unknown ViewModel class: ${modelClass.name}"
                    }
                    return StoreViewModel(graph) as T
                }
            }
    }
}
