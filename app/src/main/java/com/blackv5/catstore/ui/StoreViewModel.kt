package com.blackv5.catstore.ui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.blackv5.catstore.AppGraph
import com.blackv5.catstore.BuildConfig
import com.blackv5.catstore.CatStoreInfo
import com.blackv5.catstore.data.ApiException
import com.blackv5.catstore.data.DownloadException
import com.blackv5.catstore.data.ImportException
import com.blackv5.catstore.data.RepoRef
import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.domain.AssetIdentity
import com.blackv5.catstore.domain.AssetPicker
import com.blackv5.catstore.domain.AutoMatchItem
import com.blackv5.catstore.domain.CatColorStyle
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.domain.DownloadProgress
import com.blackv5.catstore.domain.ImportCandidate
import com.blackv5.catstore.domain.ImportReport
import com.blackv5.catstore.domain.InstallOutcome
import com.blackv5.catstore.domain.LiquidGlassMode
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.PinState
import com.blackv5.catstore.domain.ReleaseAsset
import com.blackv5.catstore.domain.ReleaseInfo
import com.blackv5.catstore.domain.SelfUpdate
import com.blackv5.catstore.domain.ThemeMode
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.domain.UpdateResolution
import com.blackv5.catstore.domain.UpdateResolver
import com.blackv5.catstore.domain.VariantIdentity
import com.blackv5.catstore.domain.VersionMath
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

class StoreViewModel(private val graph: AppGraph) : ViewModel() {

    private val _state = MutableStateFlow(StoreUiState(settings = graph.initialSettings))
    val state: StateFlow<StoreUiState> = _state.asStateFlow()

    /**
     * 每个应用当前进行中的下载/安装任务。
     *
     * 用并发 Map：下载进度回调在 IO 线程上，会读这张表确认自己还是「当前任务」才允许写状态
     * （见 [launchInstall] 里的 publish）；普通 HashMap 跨线程读会读到过期视图。
     */
    private val installJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()

    /**
     * 安装阶段串行：下载可以并行，但「提交系统安装会话 + 等用户确认」必须一个一个来。
     * 同时提交两个会话时，系统的确认流程只认一个，另一个会直接以「安装已取消」失败——
     * 这就是同时更新多个应用时报错的主要来源。
     */
    private val installGate = kotlinx.coroutines.sync.Mutex()

    /**
     * 下载成功但安装失败的方案。保留下来是为了「重试」能直接用本地包，
     * 不再走一次 Release 请求（断网时也能装）。
     */
    private val cachedPlans = mutableMapOf<String, InstallPlan>()

    private var searchJob: Job? = null
    private var checkJob: Job? = null
    private var matchJob: Job? = null
    private var updateAllJob: Job? = null

    /** 「全部更新」里限制同时解析 Release 的应用数，避免一口气打太多 GitHub 请求。 */
    private val updateResolveGate = kotlinx.coroutines.sync.Semaphore(3)

    /** 正在做安装后复查的包名，避免「返回页面刷新」与「安装协程收尾」同时各查一遍。 */
    private val refreshChecks = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            graph.library.apps.collect { apps ->
                _state.update { current ->
                    val detail = current.detail
                    // 详情页对应的跟踪记录：优先按打开时那条记录的包名匹配，
                    // 只有从「发现」搜进来（没有 packageName）才退回按 owner/repo 找第一条。
                    val hint = (current.overlay as? Overlay.Repo)?.packageName
                    current.copy(
                        library = apps,
                        libraryLoading = false,
                        detail = detail?.copy(
                            tracked = apps.firstOrNull { hint != null && it.packageName == hint }
                                ?: apps.firstOrNull {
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
                graph.downloader.setConcurrency(settings.downloadConcurrency)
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

    /**
     * 执行搜索。输入框为空时用默认推荐查询（热门 Android），但不会把默认查询串写回 [StoreUiState.query]：
     * 输入框始终保持用户输入的内容，空输入显示占位文字，而不是一长串 GitHub 检索语法。
     */
    fun search() {
        runSearch(_state.value.query.trim().ifEmpty { DEFAULT_QUERY })
    }

    /** 点快捷主题 chip：直接按该检索式搜索，不改写搜索框内容。 */
    fun searchQuick(query: String) {
        runSearch(query)
    }

    private fun runSearch(apiQuery: String) {
        searchJob?.cancel()
        _state.update { it.copy(searchedQuery = apiQuery, searching = true, searchError = null) }
        searchJob = viewModelScope.launch {
            try {
                val results = graph.api.searchRepositories(apiQuery)
                _state.update { it.copy(searchResults = results, searching = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                _state.update { it.copy(searching = false, searchError = userMessage(t)) }
            }
        }
    }

    fun openRepo(owner: String, repo: String, packageName: String? = null) {
        _state.update {
            it.copy(
                overlay = Overlay.Repo(owner, repo, packageName),
                detail = null,
                detailLoading = true,
                detailError = null,
            )
        }
        viewModelScope.launch { loadDetail(owner, repo, packageName) }
    }

    fun closeOverlay() {
        // 退出页面就停掉还在跑的匹配：继续跑会在界面关闭后写入库，用户看不到发生了什么。
        matchJob?.cancel()
        matchJob = null
        _state.update {
            it.copy(
                overlay = null,
                assetPicker = null,
            )
        }
        // 二级页自己的数据（详情、导入状态）等退场动画播完再清：立刻清的话，
        // 页面在缩回去的这 360ms 里内容会先变空，观感是「页面先白一下再消失」。
    }

    /** 二级页退场动画结束后调用：释放只属于二级页的数据。 */
    fun clearOverlayContent() {
        _state.update {
            it.copy(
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

    fun openDiagnostics() {
        _state.update { it.copy(overlay = Overlay.Diagnostics) }
    }

    /** 设置页的「主题」按钮：进入主题设置页（外观 / 深色风格 / 主题色 / 色彩风格 / 导航栏与材质）。 */
    fun openTheme() {
        _state.update { it.copy(overlay = Overlay.Theme) }
    }

    /** 页面内的轻提示（复制、导出结果），和业务提示共用同一条 Snackbar。 */
    fun notify(text: String) = postMessage(text)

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
            // 顺手把多选状态清掉：删到最后一条时列表会整个消失，
            // 留着 selectMode 只会让下次出现待关联条目时莫名其妙处于选择态。
            val stillPending = graph.library.apps.value.any { !it.hasRepo }
            _state.update {
                it.copy(
                    downloads = it.downloads - packageName,
                    pendingSelection = it.pendingSelection - packageName,
                    pendingSelectMode = it.pendingSelectMode && stillPending,
                )
            }
            postMessage("已从库中移除")
        }
    }

    // ---- 待关联条目的多选删除 -------------------------------------------------------------
    // 待关联列表通常是批量导入留下的「没匹配到仓库」的残留，一条条长按删太费手。
    // 选择状态放在 StoreUiState 而不是 ImportUiState：导入页和库页共用同一份。

    fun startPendingSelect() {
        _state.update { it.copy(pendingSelectMode = true, pendingSelection = emptySet()) }
    }

    fun exitPendingSelect() {
        _state.update { it.copy(pendingSelectMode = false, pendingSelection = emptySet()) }
    }

    fun togglePendingSelected(packageName: String) {
        _state.update { current ->
            val picked = current.pendingSelection
            val next = if (packageName in picked) picked - packageName else picked + packageName
            current.copy(pendingSelection = next)
        }
    }

    fun selectAllPending() {
        _state.update { current ->
            val all = current.pendingLinks.map { it.packageName }.toSet()
            val next = if (current.pendingSelection.containsAll(all) && all.isNotEmpty()) emptySet() else all
            current.copy(pendingSelection = next)
        }
    }

    fun deleteSelectedPending() {
        val targets = _state.value.pendingSelection
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val removed = graph.library.removeAll(targets)
            Diagnostics.info(
                "LIBRARY",
                "批量移除待关联条目 $removed 个",
                targets.joinToString("\n"),
            )
            _state.update {
                it.copy(
                    downloads = it.downloads - targets,
                    pendingSelectMode = false,
                    pendingSelection = emptySet(),
                )
            }
            postMessage("已移除 $removed 个待关联条目")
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
        val linked = graph.library.apps.value.filter { it.hasRepo }
        if (linked.isEmpty()) {
            if (!silent) postMessage("库里还没有已关联仓库的应用")
            return
        }
        // 被单独忽略更新的应用不参与整库检查：既不会提示更新，也省下一次 Release 请求；
        // 恢复提示时会单独检修那一个应用把版本信息补齐。正在单独检查的应用也让开。
        val apps = linked.filter {
            !it.ignoreUpdates && it.packageName !in _state.value.checkingPackages
        }
        if (apps.isEmpty()) {
            if (!silent) postMessage("没有需要检查的应用")
            return
        }
        checkJob = viewModelScope.launch {
            _state.update { it.copy(checking = true, checkProgress = "0/${apps.size}") }
            apps.forEachIndexed { index, app ->
                _state.update { it.copy(checkProgress = "${index + 1}/${apps.size}") }
                if (app.packageName !in _state.value.checkingPackages) {
                    checkOne(app, recordFailure = !silent)
                }
                delay(220)
            }
            _state.update { it.copy(checking = false, checkProgress = "") }
            if (!silent) postMessage("更新检查完成")
        }
    }

    /**
     * 只检查一个应用。
     *
     * 整库检查会把一个应用的结果稀释在「x/y」的进度里，用户从卡片菜单直接点这一个时，
     * 要的是明确结论（有没有新版本 / 为什么失败），所以这里单独给一条提示。
     */
    fun checkAppUpdate(app: TrackedApp) {
        if (!app.hasRepo) {
            postMessage("请先关联仓库，再检查更新")
            return
        }
        // 每个应用各记各的：连续点多个应用的检查入口时全部并行跑，互不吞掉。
        if (app.packageName in _state.value.checkingPackages) return
        if (app.ignoreUpdates) {
            postMessage("${app.displayName} 已忽略更新，可在菜单中恢复提示")
            return
        }
        _state.update { it.copy(checkingPackages = it.checkingPackages + app.packageName) }
        viewModelScope.launch {
            try {
                checkOne(app)
            } finally {
                _state.update { it.copy(checkingPackages = it.checkingPackages - app.packageName) }
            }
            val refreshed = graph.library.apps.value.firstOrNull { it.packageName == app.packageName }
            val text = when {
                refreshed == null -> "已检查 ${app.displayName}"
                refreshed.ignoreUpdates -> "${app.displayName} 已忽略更新，可在菜单中恢复提示"
                refreshed.lastError != null -> "${app.displayName} 检查失败：${refreshed.lastError}"
                refreshed.updateAvailable -> {
                    val version = refreshed.latestVersion.orEmpty()
                    if (version.isNotBlank()) {
                        "${app.displayName} 有新版本 $version，点卡片右侧「更新」下载"
                    } else {
                        "${app.displayName} 有新版本，点卡片右侧「更新」下载"
                    }
                }
                else -> "${app.displayName} 已是最新版本"
            }
            postMessage(text)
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
        viewModelScope.launch { updateAppInternal(app) }
    }

    /**
     * 全部更新：把当前所有可更新的应用一起交给更新队列，由各项并发上限统一调度，
     * 而不是等一个装完再开始下一个。
     *
     * - 解析 Release 受 [updateResolveGate] 限制，最多 3 个应用同时请求；
     * - 下载由 PayloadDownloader 的并发名额排队（默认 2 个，可在设置里改 1..6），多出来的显示「排队等待其他下载」；
     * - 提交安装由 [installGate] 串行化，因为系统同一时间只接受一个待确认的安装流程。
     *
     * 于是多个应用会同时出现在下载 / 排队 / 安装状态里，安装按完成顺序一个个确认，直到全部装完。
     */
    fun updateAll() {
        if (updateAllJob?.isActive == true) return
        val targets = _state.value.library.filter {
            it.hasRepo && it.updateAvailable && !installJobs.containsKey(it.packageName)
        }
        if (targets.isEmpty()) {
            postMessage("没有可更新的应用")
            return
        }
        val total = targets.size
        _state.update { it.copy(updatingAll = true, updateAllProgress = "0/$total") }
        updateAllJob = viewModelScope.launch {
            var finished = 0
            try {
                coroutineScope {
                    targets.forEach { app ->
                        launch {
                            val job = updateResolveGate.withPermit { updateAppInternal(app) }
                            job?.join()
                            finished += 1
                            _state.update { it.copy(updateAllProgress = "$finished/$total") }
                        }
                    }
                }
            } finally {
                _state.update { it.copy(updatingAll = false, updateAllProgress = "") }
            }
            postMessage("全部更新完成")
        }
    }

    /**
     * 更新单个应用：读系统里当前版本、解析最新 Release、交给 [launchInstall]。
     * 返回已启动的安装任务（没有需要安装的东西或解析失败时为 null），供「全部更新」等待收尾。
     */
    private suspend fun updateAppInternal(app: TrackedApp): Job? {
        return try {
            // 每次更新都从系统里重新读一遍当前版本，再用最新数据解析目标文件：
            // 库里的记录可能已经过期，拿旧记录去判定会重复下载当前版本。
            val local = graph.inspector.installed(app.packageName)
            val stored = graph.library.apps.value.firstOrNull { it.packageName == app.packageName } ?: app
            val base = if (local == null) {
                stored.copy(
                    installedVersionName = null,
                    installedVersionCode = 0L,
                    installedTag = null,
                    installedPublishedAt = null,
                    installedDigest = null,
                )
            } else {
                stored.reconcileInstalled(local)
            }
            val releases = graph.api.releases(base.owner, base.repo)
            val includePre = base.includePrerelease || graph.settings.current.includePrerelease
            when (val resolution = UpdateResolver.resolve(base, releases, graph.deviceAbis, includePre)) {
                is UpdateResolution.Target -> {
                    // 本地已有这个安装包就直接拿来用（并读文件里的真实版本），不再重复下载。
                    val payload = graph.downloader.cached(resolution.asset, base.owner, base.repo)
                    val archive = payload?.let { withContext(Dispatchers.IO) { graph.inspector.inspect(it) } }

                    val needInstall = when {
                        local == null -> true
                        archive != null -> archive.versionCode > local.versionCode
                        else -> resolution.isUpdate
                    }

                    if (!needInstall) {
                        val version = archive?.versionName
                            ?: VersionMath.pickVersion(resolution.tag, resolution.asset.name)
                            ?: local?.versionName
                        graph.library.update(base.packageName) {
                            it.copy(
                                latestTag = resolution.tag,
                                latestAssetName = resolution.asset.name,
                                latestPublishedAt = resolution.publishedAt,
                                latestVersionName = VersionMath.displayVersion(
                                    archive?.versionName,
                                    resolution.tag,
                                    resolution.asset.name,
                                ),
                                updateAvailable = false,
                                pinState = resolution.pinState,
                                skippedReleaseTag = it.skippedReleaseTag.takeIf { skip ->
                                    !UpdateResolver.skipSuperseded(skip, resolution.tag)
                                },
                                lastError = null,
                                lastCheckedAt = System.currentTimeMillis(),
                            )
                        }
                        postMessage(
                            if (version != null) {
                                "${base.displayName} 已是最新版本 $version"
                            } else {
                                "${base.displayName} 已是最新版本"
                            },
                        )
                        return null
                    }

                    launchInstall(
                        InstallPlan(
                            key = base.packageName,
                            owner = base.owner,
                            repo = base.repo,
                            tag = resolution.tag,
                            publishedAt = resolution.publishedAt,
                            asset = resolution.asset,
                            lock = base.pin != null,
                            siblingCount = resolution.siblingCount,
                            pickedIndex = resolution.pickedIndex,
                            existing = base,
                            iconUrl = base.iconUrl,
                            payload = payload,
                        ),
                    )
                }

                is UpdateResolution.PinMissing -> {
                    graph.library.update(base.packageName) {
                        it.copy(
                            pinState = PinState.MISSING,
                            updateAvailable = false,
                            lastError = "锁定的文件 ${resolution.expectedName} 不存在",
                            lastCheckedAt = System.currentTimeMillis(),
                        )
                    }
                    postMessage("锁定文件在新版本中不存在，已取消更新")
                    null
                }

                UpdateResolution.NoRelease -> {
                    postMessage("仓库没有可用的 Release")
                    null
                }

                UpdateResolution.NoCompatibleAsset -> {
                    postMessage("没有与设备 ABI 兼容的 APK")
                    null
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // 断网 / GitHub 请求失败时，本地若已有这个应用的安装包就直接装它：
            // 「取消安装后断网再点安装」不能因为重新解析 Release 失败而永远装不上，
            // 缓存里的包本来就能离线安装，不该被网络请求挡在门外。
            val text = userMessage(t)
            when (launchCachedInstall(app)) {
                CachedInstall.LAUNCHED -> Diagnostics.info(
                    "INSTALL",
                    "更新请求失败，改用本地安装包 · ${app.displayName}",
                    text,
                )
                CachedInstall.NO_MATCH -> postMessage("$text；本地缓存的安装包不适用于当前版本，请联网后重试")
                CachedInstall.EMPTY -> postMessage(text)
            }
            null
        }
    }

    /**
     * Locking never guesses: the user picks the exact asset in a dialog. Unlocking simply drops
     * the pin so updates follow whatever APK the newest release offers.
     */
    fun toggleLock(app: TrackedApp) {
        if (!app.hasRepo) {
            postMessage("请先关联仓库，再选择要锁定的文件")
            return
        }
        if (app.pin != null) {
            viewModelScope.launch {
                graph.library.update(app.packageName) {
                    it.copy(pin = null, pinState = PinState.NONE, lastError = null)
                }
                postMessage("已解锁，之后跟随最新 Release")
                // 解锁后 latestTag 仍指向锁定时的那个版本，必须重新解析一次，
                // 否则卡片会继续显示旧版本、更新按钮也继续下载旧文件。
                val refreshed = graph.library.apps.value.firstOrNull { it.packageName == app.packageName }
                if (refreshed != null) checkOne(refreshed)
            }
            return
        }
        openAssetPicker(app)
    }

    /** 跳过当前最新版本：之后同一个 tag 不再提示更新，出现更新的版本时自动失效。 */
    fun skipVersion(app: TrackedApp) {
        val tag = app.latestTag ?: return
        viewModelScope.launch {
            graph.library.update(app.packageName) {
                it.copy(skippedReleaseTag = tag, updateAvailable = false)
            }
            postMessage("已跳过 $tag，出现更新版本时会重新提示")
        }
    }

    fun clearSkippedVersion(app: TrackedApp) {
        viewModelScope.launch {
            graph.library.update(app.packageName) { it.copy(skippedReleaseTag = null) }
            val refreshed = graph.library.apps.value.firstOrNull { it.packageName == app.packageName }
            if (refreshed != null) checkOne(refreshed)
            postMessage("已恢复提示该版本")
        }
    }

    /**
     * 单独忽略这个应用的更新：只影响这一个应用，保留它的记录和安装状态。
     * 检查时仍会刷新最新版本信息，但不再提示「可更新」；整库检查也会跳过它。
     */
    fun ignoreAppUpdates(app: TrackedApp) {
        if (!app.hasRepo) {
            postMessage("请先关联仓库，再忽略更新")
            return
        }
        viewModelScope.launch {
            graph.library.update(app.packageName) {
                it.copy(ignoreUpdates = true, updateAvailable = false, lastError = null)
            }
            Diagnostics.info(
                "LIBRARY",
                "忽略应用更新 · ${app.displayName}",
                "最新 ${app.latestTag ?: "—"} · ${app.latestAssetName ?: "—"} · 已装 ${app.currentVersion ?: "—"}",
            )
            postMessage("已忽略 ${app.displayName} 的更新，可在菜单中恢复提示")
        }
    }

    /** 取消对某个应用的更新忽略，并立刻按当前 Release 重新检查一次。 */
    fun resumeAppUpdates(app: TrackedApp) {
        viewModelScope.launch {
            graph.library.update(app.packageName) { it.copy(ignoreUpdates = false) }
            Diagnostics.info("LIBRARY", "恢复应用更新提示 · ${app.displayName}", "")
            val refreshed = graph.library.apps.value.firstOrNull { it.packageName == app.packageName }
            if (refreshed != null) runCatching { checkOne(refreshed) }
            postMessage("已恢复 ${app.displayName} 的更新提示")
        }
    }

    /**
     * 锁定的变体在新版里消失时，是否允许退回旧 Release 继续用它。
     * 关掉（默认）才会在界面上明确提示「变体已下线」，而不是停在旧版本上假装已是最新。
     */
    fun setFallbackToOlderReleases(app: TrackedApp, enabled: Boolean) {
        viewModelScope.launch {
            graph.library.update(app.packageName) { it.copy(fallbackToOlderReleases = enabled) }
            val refreshed = graph.library.apps.value.firstOrNull { it.packageName == app.packageName }
            if (refreshed != null) checkOne(refreshed)
            postMessage(if (enabled) "锁定变体缺失时允许回退到旧版本" else "锁定变体缺失时将直接提示")
        }
    }

    /** 该版本是否被用户主动跳过。 */
    private fun isSkipped(app: TrackedApp, tag: String): Boolean =
        app.skippedReleaseTag != null && VersionMath.tagsEqual(tag, app.skippedReleaseTag)

    fun openAssetPicker(app: TrackedApp) {
        if (!app.hasRepo) {
            postMessage("请先关联仓库，再选择要锁定的文件")
            return
        }
        _state.update {
            it.copy(
                assetPicker = AssetPickerState(
                    packageName = app.packageName,
                    appName = app.displayName,
                    owner = app.owner,
                    repo = app.repo,
                    currentKey = app.pin?.effectiveKey(),
                    deviceAbis = graph.deviceAbis,
                    loading = true,
                ),
            )
        }
        viewModelScope.launch {
            try {
                val includePre = app.includePrerelease || graph.settings.current.includePrerelease
                val releases = graph.api.releases(app.owner, app.repo)
                    .filter { !it.draft && (includePre || !UpdateResolver.isPrereleaseRelease(it)) }
                    .map { release ->
                        release.copy(assets = release.assets.filter { it.name.endsWith(".apk", true) })
                    }
                    .filter { it.assets.isNotEmpty() }
                val picker = _state.value.assetPicker
                if (picker?.packageName != app.packageName) return@launch
                _state.update {
                    it.copy(
                        assetPicker = picker.copy(
                            loading = false,
                            releases = releases,
                            error = if (releases.isEmpty()) "这个仓库的 Release 里没有 APK 文件" else null,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val picker = _state.value.assetPicker ?: return@launch
                if (picker.packageName != app.packageName) return@launch
                _state.update {
                    it.copy(assetPicker = picker.copy(loading = false, error = userMessage(t)))
                }
            }
        }
    }

    fun closeAssetPicker() {
        _state.update { it.copy(assetPicker = null) }
    }

    fun pickAsset(release: ReleaseInfo, asset: ReleaseAsset) {
        val picker = _state.value.assetPicker ?: return
        viewModelScope.launch {
            val installed = graph.inspector.installed(picker.packageName)
            // 同批候选文件数与下标一起存下来，作为指纹之外的最后一层回退。
            // 兼容文件走「设备兼容子集」；用户明确锁了不兼容的包（如 arm64 手机选 amd64）时，
            // 改用全部 APK 作为兄弟集合 —— 拿原来那套兼容列表算下标会得到 null / 数量对不上。
            val compatible = release.assets.filter { AssetPicker.isCompatible(it.name, graph.deviceAbis) }
            val fits = compatible.any { it.id == asset.id }
            val siblings = if (fits) compatible else release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            val picked = siblings.indexOfFirst { it.id == asset.id }.takeIf { it >= 0 }
            val pin = VariantIdentity.fingerprint(
                asset = asset,
                siblingAssetCount = siblings.size,
                releaseTag = release.tag,
                pickedIndex = picked,
            ) ?: AssetIdentity.makePin(asset, release.tag).copy(
                pickedIndex = picked,
                siblingCount = siblings.size,
            )
            graph.library.update(picker.packageName) { current ->
                val reconciled = if (installed != null) current.reconcileInstalled(installed) else current
                reconciled.copy(
                    pin = pin,
                    latestTag = release.tag,
                    latestAssetName = asset.name,
                    latestPublishedAt = release.publishedAt,
                    pinState = if (fits) PinState.MATCHED else PinState.INCOMPATIBLE,
                    lastError = null,
                    // 锁定到哪个版本就按哪个版本判定，别等下一次检查才显示「可更新」。
                    updateAvailable = fits && installed != null &&
                        UpdateResolver.isUpdate(reconciled, release, asset),
                    lastCheckedAt = System.currentTimeMillis(),
                )
            }
            _state.update { it.copy(assetPicker = null) }
            postMessage(
                if (fits) "已锁定 ${asset.name}"
                else "已锁定 ${asset.name}（与本机架构不兼容，本机无法安装）",
            )
        }
    }

    fun checkSelfUpdate() {
        val current = _state.value.selfUpdate ?: SelfUpdate(BuildConfig.VERSION_NAME)
        _state.update { it.copy(selfUpdate = current.copy(checking = true, error = null)) }
        viewModelScope.launch {
            try {
                val releases = graph.api.releases(CatStoreInfo.REPO_OWNER, CatStoreInfo.REPO_NAME)
                    .filter { !it.draft && !UpdateResolver.isPrereleaseRelease(it) }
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

    /** 详情页对应的库记录：先认打开时那条（detail.tracked），同仓库多包时才不会拿错包名。 */
    private fun detailTrackedApp(detail: RepoDetailState): TrackedApp? {
        val apps = graph.library.apps.value
        return detail.tracked?.let { tracked ->
            apps.firstOrNull { it.packageName == tracked.packageName }
        } ?: apps.firstOrNull {
            it.owner.equals(detail.summary.owner, true) && it.repo.equals(detail.summary.name, true)
        }
    }

    fun installFromDetail(asset: ReleaseAsset, lock: Boolean) {
        val detail = _state.value.detail ?: return
        val release = detail.releases.firstOrNull { info -> info.assets.any { it.id == asset.id } } ?: return
        val existing = detailTrackedApp(detail)
        val key = existing?.packageName ?: "repo:${detail.summary.owner}/${detail.summary.name}"
        // 指纹里的位置回退要和解析时用的列表一致：都是「与本机兼容」的文件，而不是全部 apk。
        val compatible = release.assets.filter { AssetPicker.isCompatible(it.name, graph.deviceAbis) }
        launchInstall(
            InstallPlan(
                key = key,
                owner = detail.summary.owner,
                repo = detail.summary.name,
                tag = release.tag,
                publishedAt = release.publishedAt,
                asset = asset,
                lock = lock,
                siblingCount = compatible.size,
                pickedIndex = compatible.indexOfFirst { it.id == asset.id }.coerceAtLeast(0),
                existing = existing,
                iconUrl = detail.summary.avatarUrl,
                // 之前下过的同一个文件直接复用，避免在详情页重复下载。
                payload = graph.downloader.cached(asset, detail.summary.owner, detail.summary.name),
            ),
        )
    }

    /**
     * 仓库详情页「安装最新版」：按设备 ABI 挑一个兼容的 APK 再走安装流程。
     *
     * 以前是在界面里 `firstOrNull { abiOf(it.name) != null }`：不认 `amd64`/`armv7` 的包里
     * 挑不到真机对应的那个（x86_64 模拟器上会挑到 arm64 包），也可能挑到非 APK 附件。
     */
    fun installLatestFromDetail() {
        val detail = _state.value.detail ?: return
        val latest = detail.releases.firstOrNull() ?: return
        val asset = AssetPicker.pick(latest.assets, graph.deviceAbis)
        if (asset == null) {
            postMessage("最新版本没有与本机兼容的 APK")
            return
        }
        installFromDetail(asset, lock = false)
    }

    /**
     * 只锁定文件，不下载也不安装。
     *
     * 详情页每个 APK 行有两个按钮：下载图标 = 下载并安装，锁图标 = 只锁定这个变体。
     * 以前两个都走 [installFromDetail]，点「锁定」会直接把几千万字节的包拉下来并弹安装，
     * 与「锁定只是一个标记」的语义完全不符。
     */
    fun lockFromDetail(asset: ReleaseAsset) {
        val detail = _state.value.detail ?: return
        val release = detail.releases.firstOrNull { info -> info.assets.any { it.id == asset.id } } ?: return
        val existing = detailTrackedApp(detail)
        if (existing == null) {
            postMessage("请先安装或加入应用库，再锁定文件")
            return
        }
        val compatible = release.assets.filter { AssetPicker.isCompatible(it.name, graph.deviceAbis) }
        val fits = compatible.any { it.id == asset.id }
        val siblings = if (fits) compatible else release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val pickedIndex = siblings.indexOfFirst { it.id == asset.id }.takeIf { it >= 0 }
        val pin = VariantIdentity.fingerprint(asset, siblings.size, release.tag, pickedIndex)
            ?: AssetIdentity.makePin(asset, release.tag)
        viewModelScope.launch {
            graph.library.update(existing.packageName) {
                it.copy(
                    pin = pin,
                    pinState = if (fits) PinState.MATCHED else PinState.INCOMPATIBLE,
                    lastError = null,
                )
            }
            postMessage(
                if (fits) "已锁定 ${asset.name}"
                else "已锁定 ${asset.name}（与本机架构不兼容，本机无法安装）",
            )
            // 锁定只改「跟随哪个变体」，最新版本与可更新状态要按新锁重新算一次，
            // 否则详情页的版本行还停在锁定前的结论。
            val refreshed = graph.library.apps.value.firstOrNull { it.packageName == existing.packageName }
            if (refreshed != null) runCatching { checkOne(refreshed) }
        }
    }

    fun cancelDownload(key: String) {
        cachedPlans.remove(key)
        val job = installJobs.remove(key)
        clearDownload(key)
        job?.cancel()
    }

    /** 本地缓存安装的结果：发起安装 / 有缓存但没有适用于本应用的可用包 / 没有任何缓存。 */
    private enum class CachedInstall { LAUNCHED, NO_MATCH, EMPTY }

    /**
     * 用本地已经下好的安装包直接安装，全程不请求网络。
     *
     * 场景：下载完成后安装被系统拦下（未知来源权限）、确认框被打断、或者 App 被杀掉后重新打开。
     * 这些时候文件已经躺在缓存里，再走一次 Release 请求既慢又有可能因为断网直接失败。
     */
    fun installLocal(app: TrackedApp) {
        if (!app.hasRepo) {
            postMessage("请先关联仓库，再安装本地包")
            return
        }
        if (installJobs.containsKey(app.packageName)) {
            postMessage("该应用正在处理中")
            return
        }
        viewModelScope.launch {
            when (launchCachedInstall(app, announce = true)) {
                CachedInstall.EMPTY -> postMessage("本地没有 ${app.displayName} 的安装包，请先下载")
                CachedInstall.NO_MATCH -> postMessage("本地缓存里没有 ${app.displayName} 的安装包，请先下载")
                CachedInstall.LAUNCHED -> Unit
            }
        }
    }

    /**
     * 从本地缓存里挑出属于 [app] 的安装包并发起安装（全程不联网）。
     *
     * 同一仓库可能发过多个包（手机版 / TV 版等），逐个读包名，只装这一个应用对应的文件；
     * 同一应用有多份缓存时取 versionCode 最高的一份，且不能比已装版本旧（否则 [launchInstall]
     * 的版本校验会直接拒绝）。返回 [CachedInstall.NO_MATCH] 表示有缓存但没有可安装的匹配包。
     */
    private suspend fun launchCachedInstall(
        app: TrackedApp,
        announce: Boolean = false,
    ): CachedInstall {
        val payloads = withContext(Dispatchers.IO) { graph.downloader.cachedFor(app.owner, app.repo) }
        if (payloads.isEmpty()) return CachedInstall.EMPTY
        val local = graph.inspector.installed(app.packageName)
        val installedCode = local?.versionCode ?: app.installedVersionCode
        val found = withContext(Dispatchers.IO) {
            payloads.mapNotNull { file ->
                val info = graph.inspector.inspect(file)
                if (info == null) {
                    runCatching { file.delete() }
                    return@mapNotNull null
                }
                if (info.packageName != app.packageName) return@mapNotNull null
                if (installedCode > 0L && info.versionCode in 1 until installedCode) return@mapNotNull null
                file to info
            }.maxByOrNull { it.second.versionCode }
        }
        if (found == null) return CachedInstall.NO_MATCH
        val (payload, archive) = found
        Diagnostics.info(
            "INSTALL",
            "从本地缓存安装 · ${app.displayName} · ${archive.versionName ?: archive.versionCode}",
            "文件 ${payload.name}",
        )
        if (announce) postMessage("正在使用本地安装包，不联网")
        launchInstall(
            InstallPlan(
                key = app.packageName,
                owner = app.owner,
                repo = app.repo,
                tag = app.latestTag ?: archive.versionName ?: "local",
                publishedAt = app.latestPublishedAt,
                asset = ReleaseAsset(
                    id = 0L,
                    name = app.latestAssetName?.takeIf { it.isNotBlank() } ?: payload.name,
                    size = payload.length(),
                    downloadUrl = "",
                    digest = null,
                ),
                lock = false,
                existing = app,
                iconUrl = app.iconUrl,
                payload = payload,
            ),
        )
        return CachedInstall.LAUNCHED
    }

    /**
     * 重试上一次失败的下载/安装。
     *
     * 只把「安装包已经下好」的情况切到本地安装；下载本身失败时没有文件可复用，
     * 仍然回到正常的更新流程（需要联网重新下载）。
     */
    fun retryDownload(key: String, app: TrackedApp?) {
        val plan = cachedPlans[key]?.takeIf { it.payload?.isFile == true }
        if (plan != null) {
            cachedPlans.remove(key)
            clearDownload(key)
            Diagnostics.info("INSTALL", "重试安装 · 复用本地安装包 · ${plan.asset.name}")
            launchInstall(plan)
            return
        }
        if (app != null) {
            updateApp(app)
            return
        }
        postMessage("本地没有可用的安装包，请重新开始下载")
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

    /** 修改同时下载的应用数量；下载器在 settings 收集里同步上限，正在排队的下载会立刻按新值放行。 */
    fun setDownloadConcurrency(value: Int) {
        viewModelScope.launch { graph.settings.setDownloadConcurrency(value) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { graph.settings.setThemeMode(mode) }
    }

    fun setDarkStyle(style: DarkStyle) {
        viewModelScope.launch { graph.settings.setDarkStyle(style) }
    }

    fun setNightStart(minuteOfDay: Int) {
        val current = graph.settings.current
        viewModelScope.launch { graph.settings.setNightWindow(minuteOfDay, current.darkEndMinute) }
    }

    fun setNightEnd(minuteOfDay: Int) {
        val current = graph.settings.current
        viewModelScope.launch { graph.settings.setNightWindow(current.darkStartMinute, minuteOfDay) }
    }

    fun setFloatingBottomBar(enabled: Boolean) {
        viewModelScope.launch { graph.settings.setFloatingBottomBar(enabled) }
    }

    fun setLiquidGlassMode(mode: LiquidGlassMode) {
        viewModelScope.launch { graph.settings.setLiquidGlassMode(mode) }
    }

    fun setPrimaryColor(color: Long) {
        viewModelScope.launch { graph.settings.setPrimaryColor(color) }
    }

    fun addCustomColor(color: Long) {
        viewModelScope.launch { graph.settings.addCustomColor(color) }
    }

    fun removeCustomColor(color: Long) {
        viewModelScope.launch { graph.settings.removeCustomColor(color) }
    }

    fun setColorStyle(style: CatColorStyle) {
        viewModelScope.launch { graph.settings.setColorStyle(style) }
    }

    fun setMirrorEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { graph.settings.setMirrorEnabled(id, enabled) }
    }

    fun saveMirror(existingId: String?, name: String, template: String, apiEnabled: Boolean) {
        val trimmed = template.trim()
        val error = if (apiEnabled) {
            com.blackv5.catstore.data.MirrorResolver.validateApiTemplate(trimmed)
        } else {
            com.blackv5.catstore.data.MirrorResolver.validateTemplate(trimmed)
        }
        if (error != null) {
            postMessage(error)
            return
        }
        val mirror = MirrorSetting(
            id = existingId ?: "custom-${System.currentTimeMillis()}",
            name = name.trim().ifEmpty { "自定义镜像" },
            template = trimmed,
            enabled = true,
            // Only the full-URL form can wrap an api.github.com request.
            apiEnabled = apiEnabled && "{url}" in trimmed,
        )
        viewModelScope.launch {
            graph.settings.upsertMirror(mirror)
            postMessage("镜像已保存")
        }
    }

    fun setMirrorApi(id: String, enabled: Boolean) {
        val mirror = graph.settings.current.mirrors.firstOrNull { it.id == id } ?: return
        if (!mirror.template.contains("{url}")) {
            postMessage("该镜像使用 {owner}/{repo}/{asset} 形式，无法代理 API，请改用 {url}")
            return
        }
        viewModelScope.launch {
            graph.settings.upsertMirror(mirror.copy(apiEnabled = enabled))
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

    fun openAppPicker() {
        _state.update { current ->
            val inLibrary = current.library.map { it.packageName }.toSet()
            current.copy(
                importState = current.importState.copy(
                    pickerOpen = true,
                    // 已在库的条目不可再选，草稿里也一并剔除。
                    pickerDraft = current.importState.selected - inLibrary,
                    pickerFilter = "",
                    error = null,
                ),
            )
        }
        loadInstalled()
    }

    fun closeAppPicker() {
        _state.update { it.copy(importState = it.importState.copy(pickerOpen = false)) }
    }

    fun setPickerFilter(value: String) {
        _state.update { it.copy(importState = it.importState.copy(pickerFilter = value)) }
    }

    fun togglePickerDraft(packageName: String) {
        if (graph.library.apps.value.any { it.packageName == packageName }) return
        _state.update { current ->
            val draft = current.importState.pickerDraft
            val next = if (packageName in draft) draft - packageName else draft + packageName
            current.copy(importState = current.importState.copy(pickerDraft = next))
        }
    }

    /** 整体替换草稿选择，避免逐条切换带来的多次重组。 */
    fun setPickerDraft(packageNames: Set<String>) {
        _state.update { it.copy(importState = it.importState.copy(pickerDraft = packageNames)) }
    }

    fun confirmAppPicker() {
        _state.update { current ->
            current.copy(
                importState = current.importState.copy(
                    pickerOpen = false,
                    selected = current.importState.pickerDraft,
                    // The selection changed, so earlier match results no longer describe it.
                    matches = emptyList(),
                    selectedMatches = emptySet(),
                    error = null,
                ),
            )
        }
        // 选择即开始检索：去掉“选完再点一次检索”的中间步骤。
        if (_state.value.importState.selected.isNotEmpty()) startAutoMatch()
    }

    fun removeSelected(packageName: String) {
        _state.update { current ->
            current.copy(
                importState = current.importState.copy(
                    selected = current.importState.selected - packageName,
                    // 已有结果只需按新的选择裁剪，不必重新请求一次网络。
                    matches = current.importState.matches.filterNot { it.packageName == packageName },
                    selectedMatches = current.importState.selectedMatches - packageName,
                ),
            )
        }
    }

    /** 长按删除匹配结果：连同已选应用一起剔除，避免导出一个被删掉的条目。 */
    fun removeMatch(packageName: String) {
        _state.update { current ->
            current.copy(
                importState = current.importState.copy(
                    matches = current.importState.matches.filterNot { it.packageName == packageName },
                    selectedMatches = current.importState.selectedMatches - packageName,
                    selected = current.importState.selected - packageName,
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
        matchJob?.cancel()
        matchJob = viewModelScope.launch {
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
            // 已在库中的应用默认不勾选，避免“再导一次”的重复劳动；需要时可手动勾上。
            val libraryPackages = graph.library.apps.value.map { it.packageName }.toSet()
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
                    // 同名不同 owner：搜索会同时给出 foo/bar 和 baz/bar，谁都不是天然的正确答案。
                    // 已经在库里的仓库是用户之前亲手选过的，可以消除歧义；
                    // 剩下的再交给星数优势判断，只有头部不够突出时才打断流程问用户。
                    val ambiguous = knownIndex < 0 && graph.importer.needsChoice(candidates)
                    AutoMatchItem(
                        packageName = app.packageName,
                        label = app.label,
                        versionName = app.versionName,
                        versionCode = app.versionCode,
                        signatureSha256 = app.signatureSha256,
                        candidates = candidates,
                        chosen = when {
                            knownIndex >= 0 -> knownIndex
                            ambiguous -> -1
                            candidates.isEmpty() -> -1
                            else -> 0
                        },
                        ambiguous = ambiguous,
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
                    val picked = it.importState.selectedMatches
                    it.copy(
                        importState = it.importState.copy(
                            matches = collected.toList(),
                            selectedMatches = if (app.packageName in libraryPackages || item.needsChoice) {
                                picked
                            } else {
                                picked + item.packageName
                            },
                        ),
                    )
                }
                delay(180)
            }
            _state.update { it.copy(importState = it.importState.copy(matching = false, matchProgress = "")) }
            val finished = _state.value.importState
            val undecided = finished.matches.count { it.needsChoice }
            Diagnostics.info(
                "IMPORT",
                "匹配完成 · 结果 ${finished.matches.size} 条 · 待入库 ${finished.selectedMatches.size} 条" +
                    if (undecided > 0) " · 待选择 $undecided 条" else "",
                finished.matches.joinToString("\n") {
                    "${it.label} → ${it.chosenRepo?.fullName ?: "无候选"}" +
                        (if (it.needsChoice) "（同名仓库，等待选择）" else "") +
                        (it.error?.let { e -> "（$e）" } ?: "")
                },
            )
            // 匹配完直接入库：这一步以前要用户再点一次「导入」，是整条流程里最没信息量的点击。
            // 关掉自动导入的开关后仍然保留逐条确认。
            // 有同名仓库没定下来时不自动入库：此时继续就等于替用户挑了一个仓库，
            // 而这类条目根本没进 selectedMatches，硬跑也只会把它们丢掉。
            if (finished.autoImport && undecided == 0 && finished.selectedMatches.isNotEmpty()) {
                // runImport 会一次性切到 importing，中间不经过「匹配结果」那一帧，列表不会闪。
                runImport(automatic = true)
            } else {
                if (undecided > 0) postMessage("$undecided 个应用匹配到同名仓库，请选择")
            }
        }
    }

    /**
     * 选择候选仓库。[index] < 0 表示「不关联仓库」。
     *
     * 显式选过之后歧义就消除了：条目回到可导入状态，并自动勾上——
     * 用户刚做完决定，没必要再让他回去点一次复选框。
     */
    fun setMatchCandidate(packageName: String, index: Int) {
        _state.update { current ->
            current.copy(
                importState = current.importState.copy(
                    matches = current.importState.matches.map {
                        if (it.packageName == packageName) it.copy(chosen = index, ambiguous = false) else it
                    },
                    // 选了具体仓库才顺手勾上。选「不关联」时不动勾选状态：
                    // 已在库的条目本就不勾，免得一次误点把已关联的仓库覆盖成待关联。
                    selectedMatches = if (index >= 0) {
                        current.importState.selectedMatches + packageName
                    } else {
                        current.importState.selectedMatches
                    },
                ),
            )
        }
    }

    fun toggleMatch(packageName: String) {
        _state.update { current ->
            // 同名仓库还没选定的条目不能勾选：勾上就等于「不带仓库入库」，把问题藏起来。
            if (current.importState.matches.any { it.packageName == packageName && it.needsChoice }) {
                return@update current
            }
            val picked = current.importState.selectedMatches
            val next = if (packageName in picked) picked - packageName else picked + packageName
            current.copy(importState = current.importState.copy(selectedMatches = next))
        }
    }

    /** 关闭自动导入后出现的批量选择：一次勾上/取消当前所有匹配结果。 */
    fun toggleAllMatches() {
        // 已在库的条目默认不参与：再导一次只是覆盖同一份记录，白白多一轮请求。
        // 待选择的同名仓库也不参与，先让用户挑完。
        val libraryPackages = graph.library.apps.value.map { it.packageName }.toSet()
        _state.update { current ->
            val selectable = current.importState.matches
                .filterNot { it.packageName in libraryPackages || it.needsChoice }
                .map { it.packageName }
                .toSet()
            val next = if (current.importState.selectedMatches.containsAll(selectable)) {
                emptySet()
            } else {
                selectable
            }
            current.copy(importState = current.importState.copy(selectedMatches = next))
        }
    }

    /** 匹配阶段的中断：批量导入会发不少请求，用户想随时停下时不该只能杀进程。 */
    fun cancelAutoMatch() {
        if (matchJob?.isActive != true) return
        matchJob?.cancel()
        matchJob = null
        Diagnostics.warn("IMPORT", "用户停止了自动匹配")
        _state.update {
            it.copy(importState = it.importState.copy(matching = false, matchProgress = ""))
        }
        // 用轻提示而不是错误横幅：主动停止不是故障。
        postMessage("已停止匹配")
    }

    fun clearImportSelection() {
        _state.update {
            it.copy(
                importState = it.importState.copy(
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
                val installed = graph.library.apps.value.firstOrNull { it.packageName == target }
                graph.library.update(target) { current ->
                    val linked = current.copy(
                        owner = candidate.summary.owner,
                        repo = candidate.summary.name,
                        displayName = current.displayName.ifBlank { candidate.summary.name },
                        iconUrl = current.iconUrl ?: candidate.summary.avatarUrl,
                        pin = candidate.pin,
                        pinState = PinState.MATCHED,
                        latestTag = candidate.tag,
                        latestAssetName = candidate.asset.name,
                        latestPublishedAt = candidate.publishedAt,
                        latestVersionName = VersionMath.displayVersion(null, candidate.tag, candidate.asset.name),
                        lastError = null,
                        lastCheckedAt = now,
                    )
                    linked.copy(
                        updateAvailable = installed != null && UpdateResolver.isUpdate(
                            app = linked,
                            tag = candidate.tag,
                            publishedAt = candidate.publishedAt,
                            prerelease = VersionMath.isPrerelease(
                                VersionMath.tagVersion(candidate.tag) ?: candidate.tag,
                            ) || VersionMath.versionFromName(candidate.asset.name)
                                ?.let(VersionMath::isPrerelease) == true,
                            asset = candidate.asset,
                        ),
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
        runImport(automatic = false)
    }

    /** 关掉以后回到逐条确认：匹配完先看结果，再决定入库哪些。 */
    fun setAutoImport(enabled: Boolean) {
        _state.update { it.copy(importState = it.importState.copy(autoImport = enabled)) }
    }

    /**
     * 入库的唯一实现。自动与手动共用一条路径，差别只有两点：
     * 谁触发，以及校验失败时是否弹错（自动流程把它写进报告，不打断）。
     */
    private fun runImport(automatic: Boolean) {
        val importUi = _state.value.importState
        if (importUi.importing) return
        val rows = importUi.matches.filter { it.packageName in importUi.selectedMatches && !it.needsChoice }
        if (rows.isEmpty()) {
            if (!automatic) {
                _state.update { it.copy(importState = it.importState.copy(error = "请至少勾选一个要导入的应用")) }
            }
            return
        }
        viewModelScope.launch {
            _state.update {
                it.copy(
                    importState = it.importState.copy(
                        importing = true,
                        // 从匹配直接切过来时，matching 还开着：一起改掉才能一次刷新到「正在入库」。
                        matching = false,
                        matchProgress = "",
                        error = null,
                        report = null,
                        importProgress = "0/${rows.size}",
                    ),
                )
            }
            Diagnostics.info(
                "IMPORT",
                "开始入库 ${rows.size} 个（${if (automatic) "匹配后自动" else "手动确认"}）",
                rows.joinToString("\n") { "${it.label} → ${it.chosenRepo?.fullName ?: "未匹配仓库"}" },
            )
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
                        // 候选本来就来自搜索结果，直接把 summary 传进去，省掉一次仓库详情请求。
                        graph.importer.validateRepo(repo.owner, repo.name, graph.deviceAbis, known = repo)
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
                delay(40)
            }
            // 没选定仓库的同名条目保留在列表里：它们本来就没入库，
            // 跟着匹配清单一同清掉会让人以为「已经导入了」。
            val leftover = _state.value.importState.matches.filter { it.needsChoice }
            _state.update {
                it.copy(
                    importState = it.importState.copy(
                        importing = false,
                        importProgress = "",
                        matches = leftover,
                        selectedMatches = emptySet(),
                        selected = emptySet(),
                        report = ImportReport(imported = linked + pending, skipped = 0, failed = 0, details = details),
                    ),
                )
            }
            Diagnostics.info(
                "IMPORT",
                "入库完成 · 关联 $linked · 待关联 $pending · 失败 ${details.size}",
                details.takeIf { it.isNotEmpty() }?.joinToString("\n"),
            )
            postMessage("已关联 $linked 个，待关联 $pending 个")
        }
    }

    private fun appFromMatch(row: AutoMatchItem, candidate: ImportCandidate): TrackedApp {
        val local = graph.inspector.installed(row.packageName)
        val now = System.currentTimeMillis()
        val base = TrackedApp(
            packageName = row.packageName,
            owner = candidate.summary.owner,
            repo = candidate.summary.name,
            displayName = row.label.ifBlank { candidate.summary.name },
            iconUrl = candidate.summary.avatarUrl,
            installedVersionName = local?.versionName ?: row.versionName,
            installedVersionCode = local?.versionCode ?: row.versionCode,
            installedTag = local?.versionName ?: row.versionName,
            installedPublishedAt = null,
            signatureSha256 = local?.signatureSha256 ?: row.signatureSha256,
            pin = candidate.pin,
            pinState = if (candidate.pin != null) PinState.MATCHED else PinState.NONE,
            latestTag = candidate.tag,
            latestAssetName = candidate.asset.name,
            latestPublishedAt = candidate.publishedAt,
            latestVersionName = VersionMath.displayVersion(null, candidate.tag, candidate.asset.name),
            lastCheckedAt = now,
        )
        // 导入时就把「当前装的版本 vs 仓库最新版」算出来：直接写 false 会让刚导入的应用
        // 在应用库 / 仓库详情里一直显示「已是最新 / 打开」，点不进下载更新。
        val update = local != null && UpdateResolver.isUpdate(
            app = base,
            tag = candidate.tag,
            publishedAt = candidate.publishedAt,
            prerelease = VersionMath.isPrerelease(VersionMath.tagVersion(candidate.tag) ?: candidate.tag) ||
                VersionMath.versionFromName(candidate.asset.name)?.let(VersionMath::isPrerelease) == true,
            asset = candidate.asset,
        )
        return base.copy(updateAvailable = update)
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
            installedPublishedAt = null,
            signatureSha256 = local?.signatureSha256 ?: row.signatureSha256,
            lastCheckedAt = now,
        )
    }

    fun importLibrary(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(importState = it.importState.copy(importing = true, error = null, report = null)) }
            try {
                val parsed = graph.importer.readImport(uri)
                val added = graph.library.addMissing(parsed.apps)
                if (parsed.mirrors.isNotEmpty()) {
                    graph.settings.replaceMirrors(parsed.mirrors)
                }
                val details = if (parsed.mirrors.isNotEmpty()) {
                    parsed.details + "已恢复 ${parsed.mirrors.size} 个下载镜像"
                } else {
                    parsed.details
                }
                val report = ImportReport(
                    imported = added,
                    skipped = parsed.apps.size - added,
                    failed = parsed.failed,
                    details = details,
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
            val ok = graph.importer.writeExport(uri, apps, graph.settings.current.mirrors)
            postMessage(if (ok) "已导出 ${apps.size} 个应用" else "导出失败")
        }
    }

    fun dismissImportReport() {
        _state.update { it.copy(importState = it.importState.copy(report = null)) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private suspend fun loadDetail(owner: String, repo: String, packageName: String? = null) {
        fun stillOpen(): Boolean {
            val overlay = _state.value.overlay as? Overlay.Repo ?: return false
            return overlay.owner.equals(owner, true) && overlay.repo.equals(repo, true) &&
                (packageName == null || overlay.packageName == packageName)
        }
        try {
            val summary = graph.api.repository(owner, repo)
            val releases = graph.api.releases(owner, repo)
            val apps = graph.library.apps.value
            val rawTracked = (packageName?.let { pkg -> apps.firstOrNull { it.packageName == pkg } })
                ?: apps.firstOrNull { it.owner.equals(owner, true) && it.repo.equals(repo, true) }
            // 详情页已经拿到了完整 Release 列表，顺手按它重算一次跟踪记录：
            // 导入的应用（清单恢复 / 导入本机应用）入库时没有做过更新判定，
            // 不重算的话详情页顶部永远显示「打开 / 已是最新」，没法从这里下载新版本。
            val tracked = rawTracked?.let { syncTrackedWithReleases(it, releases) }
            if (!stillOpen()) return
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
            if (!stillOpen()) return
            _state.update { it.copy(detailLoading = false, detailError = userMessage(t)) }
        }
    }

    /**
     * 用已经取到的 Release 列表校正一条跟踪记录，并写回应用库。
     *
     * 与 [checkOne] 的区别：不重新请求网络、也不看本地缓存文件，只回答「当前版本要不要更新」。
     * 导入时记录里只有基线（`updateAvailable=false`），打开详情页或从别处回来时靠这里把它修正。
     * 返回校正后的记录（找不到该记录时返回原值）。
     */
    private suspend fun syncTrackedWithReleases(
        app: TrackedApp,
        releases: List<ReleaseInfo>,
    ): TrackedApp {
        val app = app.withoutImportedBaselineTime()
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
            app.reconcileInstalled(local)
        }
        val includePre = base.includePrerelease || graph.settings.current.includePrerelease
        val now = System.currentTimeMillis()
        val resolution = UpdateResolver.resolve(base, releases, graph.deviceAbis, includePre)
        fun applyTo(target: TrackedApp): TrackedApp = when (resolution) {
            is UpdateResolution.Target -> target.copy(
                latestTag = resolution.tag,
                latestAssetName = resolution.asset.name,
                latestPublishedAt = resolution.publishedAt,
                latestVersionName = VersionMath.displayVersion(
                    null,
                    resolution.tag,
                    resolution.asset.name,
                ),
                updateAvailable = local != null && resolution.isUpdate,
                pinState = resolution.pinState,
                lastError = null,
                lastCheckedAt = now,
                installedVersionName = base.installedVersionName,
                installedVersionCode = base.installedVersionCode,
                installedTag = base.installedTag,
                installedPublishedAt = base.installedPublishedAt,
                installedDigest = base.installedDigest,
                signatureSha256 = base.signatureSha256,
            )

            is UpdateResolution.PinMissing -> target.copy(
                pinState = PinState.MISSING,
                updateAvailable = false,
                lastError = "锁定的文件 ${resolution.expectedName} 不存在",
                lastCheckedAt = now,
            )

            UpdateResolution.NoRelease -> target.copy(
                updateAvailable = false,
                lastError = "仓库没有可用的 Release",
                lastCheckedAt = now,
            )

            UpdateResolution.NoCompatibleAsset -> target.copy(
                updateAvailable = false,
                lastError = "没有与设备 ABI 兼容的 APK",
                lastCheckedAt = now,
            )
        }
        var saved = applyTo(base)
        graph.library.update(app.packageName) { current ->
            saved = applyTo(current)
            saved
        }
        return saved
    }

    /**
     * 旧版本（v1.0.37 及以前）导入本机应用时，会把「导入那一刻」写成 installedPublishedAt。
     * 这个时间比 GitHub 上的 Release 还新，版本号解析不出来的应用会因此永远判成「已是最新」。
     * 识别方式是它与 lastCheckedAt 完全相等且没有已装文件摘要（导入基线的特征），读到就当没有。
     */
    private fun TrackedApp.withoutImportedBaselineTime(): TrackedApp =
        if (installedPublishedAt != null &&
            installedDigest == null &&
            installedPublishedAt == lastCheckedAt
        ) {
            copy(installedPublishedAt = null)
        } else {
            this
        }

    private suspend fun checkOne(app: TrackedApp, recordFailure: Boolean = true) {
        val app = app.withoutImportedBaselineTime()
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
            // 以系统里实际装的版本为准：在别处升级过之后，库里记录的 tag 已经不成立了。
            app.reconcileInstalled(local)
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
                    // 本地还留着这个安装包时，用它内部真实的 versionName/versionCode 修正判定：
                    // 文件名与 tag 都可能与真实版本不一致（piliplus、日期型 tag 等）。
                    val cached = graph.downloader.cached(resolution.asset, app.owner, app.repo)
                    val cachedInfo = cached?.let { withContext(Dispatchers.IO) { graph.inspector.inspect(it) } }
                    val alreadyHaveFile = cachedInfo != null && local != null &&
                        cachedInfo.versionCode <= local.versionCode
                    graph.library.update(app.packageName) { current ->
                        current.copy(
                            latestTag = resolution.tag,
                            latestAssetName = resolution.asset.name,
                            latestPublishedAt = resolution.publishedAt,
                            // 缓存里没有包时不要留空：留空会让列表退回只有数字的版本号，
                            // 看起来像「最新版本没变」（Flutter 系应用还会丢掉 +build）。
                            latestVersionName = VersionMath.displayVersion(
                                cachedInfo?.versionName,
                                resolution.tag,
                                resolution.asset.name,
                            ),
                            updateAvailable = installed && resolution.isUpdate && !alreadyHaveFile &&
                                !isSkipped(current, resolution.tag),
                            pinState = resolution.pinState,
                            skippedReleaseTag = current.skippedReleaseTag.takeIf { skip ->
                                !UpdateResolver.skipSuperseded(skip, resolution.tag)
                            },
                            lastError = null,
                            lastCheckedAt = System.currentTimeMillis(),
                        )
                    }
                }

                is UpdateResolution.PinMissing -> {
                    graph.library.update(app.packageName) { current ->
                        current.copy(
                            pinState = PinState.MISSING,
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
            Diagnostics.warn(
                "RESOLVE",
                "检查失败 · ${app.displayName}",
                t.message ?: t.javaClass.simpleName,
            )
            // 只是这次检查失败（断网、超时、限流），不能把已确认的「可更新」抹掉：
            // 抹掉后卡片会从「更新」变成「打开/安装」，用户重连网络也找不到更新入口，
            // 只能重启应用等启动时的自动检查把状态找回来。
            // 静默复查（装完/启动时）连错误文案也不写进库：装完离线时卡片会一直挂着
            // 「无法连接网络」，看起来像安装本身出了问题。
            if (recordFailure) {
                graph.library.update(app.packageName) { current ->
                    current.copy(
                        lastError = userMessage(t),
                        lastCheckedAt = System.currentTimeMillis(),
                    )
                }
            }
        }
    }

    private fun launchInstall(plan: InstallPlan): Job? {
        if (installJobs.containsKey(plan.key)) {
            postMessage("该任务正在进行中")
            return null
        }

        // 详情页按附件 id 把进度挂到对应那一行（本地缓存安装 id=0，退化成按文件名匹配）。
        val assetId = plan.asset.id.takeIf { it > 0L }
        val initial = if (plan.payload != null) {
            // 本地已有安装包：直接从「安装」开始，不再走下载态。
            DownloadView.Installing(plan.asset.name, assetId)
        } else {
            DownloadView.Running(
                assetName = plan.asset.name,
                received = 0L,
                total = plan.asset.size.takeIf { it > 0L },
                source = "准备下载",
                assetId = assetId,
            )
        }

        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            // 取消后立刻重试时，旧任务还没收尾、新任务已经用同一个 key 入表：
            // 状态与缓存计划的写回、以及收尾时的移除，都必须确认自己仍是该 key 的当前任务。
            val self = coroutineContext[Job]
            // 所有对外的下载状态都只能由「仍是当前任务的自己」写入。
            // 取消下载是先把自己从 installJobs 摘掉再 cancel，而下载线程可能刚好读完一块数据、
            // 在检查取消之前发出最后一次进度回调：不校验身份的话会把刚清掉的 Running 状态又写回来，
            // 卡片上会重新冒出 ✕ 且再也不会自己消失 —— 表现就是「取消要点两次 ✕」（v1.0.37 修）。
            fun publish(view: DownloadView) {
                if (installJobs[plan.key] === self) setDownload(plan.key, view)
            }
            var payload: File? = plan.payload
            // 安装被系统确认后记下包名，等界面收尾完立刻复查这一个应用。
            var installedPackage: String? = null
            try {
                publish(initial)
                if (payload == null) {
                    val downloaded = graph.downloader.download(
                        asset = plan.asset,
                        owner = plan.owner,
                        repo = plan.repo,
                        tag = plan.tag,
                        mirrors = graph.settings.current.mirrors,
                        onProgress = { progress: DownloadProgress ->
                            publish(
                                DownloadView.Running(
                                    assetName = plan.asset.name,
                                    received = progress.received,
                                    total = progress.total,
                                    source = progress.source,
                                    assetId = assetId,
                                ),
                            )
                        },
                    )
                    payload = downloaded.file
                }

                publish(DownloadView.Installing(plan.asset.name, assetId))

                // 下载可以并行，安装会话必须串行提交：系统同一时间只保留一个待确认的安装流程，
                // 同时提交时会有一个直接以「安装已取消」失败。排队在这里发生，界面各自显示「正在安装…」。
                installGate.withLock {
                    val payloadFile: File = payload ?: throw IllegalStateException("没有可安装的文件")
                    // 安装前的版本一律以文件内部的 versionName/versionCode 为准。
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

                    val after = awaitInstalled(archive.packageName, archive.versionCode)
                    // 只有系统真的报出目标 versionCode 才算装上；否则保留旧记录，别把「已是最新」写死。
                    val confirmed = after != null && after.versionCode >= archive.versionCode
                    val pin = if (plan.lock) {
                        VariantIdentity.fingerprint(
                            asset = plan.asset,
                            siblingAssetCount = plan.siblingCount,
                            releaseTag = plan.tag,
                            pickedIndex = plan.pickedIndex,
                        ) ?: AssetIdentity.makePin(plan.asset, plan.tag)
                    } else {
                        // 没要求锁定时沿用已有的 pin，但只在「新文件仍属于同一变体」时保留，
                        // 否则留着指向别的文件的指纹会让后续更新一直是 STALE。
                        plan.existing?.pin?.takeIf { existing ->
                            existing.effectiveKey() == AssetIdentity.stableKey(plan.asset.name) ||
                                VariantIdentity.resolvePreferredAsset(listOf(plan.asset), existing, plan.tag) != null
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
                        installedVersionName = if (confirmed) {
                            after?.versionName ?: archive.versionName
                        } else {
                            after?.versionName ?: base.installedVersionName
                        },
                        installedVersionCode = if (confirmed) {
                            after?.versionCode ?: archive.versionCode
                        } else {
                            base.installedVersionCode
                        },
                        installedTag = if (confirmed) plan.tag else base.installedTag,
                        installedPublishedAt = if (confirmed) plan.publishedAt else base.installedPublishedAt,
                        installedDigest = if (confirmed) plan.asset.digest else base.installedDigest,
                        signatureSha256 = archive.signatureSha256 ?: after?.signatureSha256
                            ?: plan.existing?.signatureSha256,
                        pin = pin,
                        pinState = if (pin != null) PinState.MATCHED else PinState.NONE,
                        latestTag = plan.tag,
                        latestAssetName = plan.asset.name,
                        latestPublishedAt = plan.publishedAt,
                        latestVersionName = VersionMath.displayVersion(
                            archive.versionName,
                            plan.tag,
                            plan.asset.name,
                        ),
                        updateAvailable = !confirmed && !base.ignoreUpdates,
                        lastError = if (confirmed) null else "安装结果未确认，请重新检查更新",
                        lastCheckedAt = System.currentTimeMillis(),
                    )
                    graph.library.upsert(updated)
                    Diagnostics.info(
                        "INSTALL",
                        "安装落库 · ${updated.displayName} · ${if (confirmed) "已确认" else "未确认"}",
                        buildString {
                            append("系统读回 ${after?.versionName ?: "—"} (versionCode ${after?.versionCode ?: 0}) · 文件内 ${archive.versionName ?: "—"} (versionCode ${archive.versionCode})")
                            append("\n写入 installedTag=${updated.installedTag ?: "—"} · installedPublishedAt=${updated.installedPublishedAt ?: "—"} · installedDigest=${updated.installedDigest?.take(16) ?: "—"}")
                            append("\n写入 pin=${updated.pin?.assetName ?: "—"} · pinState=${updated.pinState} · tokens=${updated.pin?.tokens} abi=${updated.pin?.abi ?: "—"} variant=${updated.pin?.variant ?: "—"}")
                            append("\n写入 latest=${updated.latestTag ?: "—"} · ${updated.latestAssetName ?: "—"} · 展示版本 ${updated.latestVersionName ?: "—"} · updateAvailable=${updated.updateAvailable}")
                            append("\n锁定请求 lock=${plan.lock} · 同批兼容文件 ${plan.siblingCount} 个 · 选中 #${plan.pickedIndex}")
                        },
                    )
                    if (confirmed) {
                        installedPackage = archive.packageName
                        publish(DownloadView.Done(plan.asset.name, assetId))
                        val version = updated.installedVersionName?.takeIf { it.isNotBlank() }
                        postMessage(
                            if (version != null) {
                                "已安装 ${updated.displayName} $version"
                            } else {
                                "已安装 ${updated.displayName}"
                            },
                        )
                    } else {
                        if (installJobs[plan.key] === self) clearDownload(plan.key)
                        postMessage("安装已提交，但系统还未确认新版本，请稍后重新检查更新")
                    }
                    // 安装包留在缓存里：同一版本要重装、或卸载后再装，都不用重新下载。
                    payload = null
                }
                delay(2200)
                if (installJobs[plan.key] === self) clearDownload(plan.key)
                // 装完立刻复查这一个应用：不复查的话库里还挂着「可更新」，用户得自己再点一次
                // 才会变「已是最新」。这里静默跑，结论已经由「已安装 x」提示过了，不重复弹。
                // 等复查结束再收尾：批量更新要等所有应用都复查完才算这一项处理完，
                // 否则批次刚结束、库里还挂着「可更新」，按钮会立刻又亮起来。
                installedPackage?.let { refreshAfterInstall(it)?.join() }
            } catch (e: CancellationException) {
                if (installJobs[plan.key] === self) clearDownload(plan.key)
                throw e
            } catch (t: Throwable) {
                if (installJobs[plan.key] === self) {
                    // 已经下载好的包保留，重试时直接复用；只有下载中途的临时文件会被丢弃。
                    val keep = payload?.takeIf { it.isFile }
                    if (keep != null) cachedPlans[plan.key] = plan.copy(payload = keep) else cachedPlans.remove(plan.key)
                    publish(DownloadView.Failed(plan.asset.name, userMessage(t), assetId))
                }
            } finally {
                if (installJobs[plan.key] === self) installJobs.remove(plan.key)
            }
        }
        installJobs[plan.key] = job
        job.start()
        return job
    }

    /**
     * 安装确认后立刻复查这一个应用。
     *
     * 复用 [checkOne]：它先读系统里的实际版本，再拉一次 Release 判定并写回库，
     * 装完不久「可更新」就会落成「已是最新」，不用用户再手动点一次。
     * 单独开协程：复查要联网，不能卡住这个应用后续的更新/重装操作。
     * 返回这次复查的任务（已经在复查同一个应用时返回 null），批量更新用它等收尾。
     */
    private fun refreshAfterInstall(packageName: String): Job? {
        if (!refreshChecks.add(packageName)) return null
        return viewModelScope.launch {
            try {
                val app = graph.library.apps.value.firstOrNull { it.packageName == packageName } ?: return@launch
                if (!app.hasRepo) return@launch
                // 整库检查正在跑时不能直接跳过：跳过就永远不复查，卡片会一直停在「可更新」，
                // 直到用户手动点一次检查。等它跑完再补这一条（checkOne 幂等，重复查也无害）。
                checkJob?.join()
                val latest = graph.library.apps.value.firstOrNull { it.packageName == packageName } ?: return@launch
                Diagnostics.info("INSTALL", "安装完成，复查这一个应用 · ${latest.displayName}")
                runCatching { checkOne(latest, recordFailure = false) }.onFailure { t ->
                    Diagnostics.warn(
                        "INSTALL",
                        "安装后复查失败 · ${latest.displayName}",
                        t.message ?: t.javaClass.simpleName,
                    )
                }
            } finally {
                refreshChecks.remove(packageName)
            }
        }
    }

    /** 等到系统报出至少 [expectedVersionCode] 再认定安装完成，避免把慢提交误读成旧版本。 */
    private suspend fun awaitInstalled(
        packageName: String,
        expectedVersionCode: Long,
    ): com.blackv5.catstore.domain.InstalledAppInfo? {
        repeat(30) {
            graph.inspector.installed(packageName)?.let { info ->
                if (info.versionCode >= expectedVersionCode) return info
            }
            delay(200)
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
                    return@forEach
                }

                val versionChanged = app.installedVersionCode != local.versionCode ||
                    (local.versionName != null && !VersionMath.tagsEqual(app.installedVersionName, local.versionName))
                val signatureChanged = local.signatureSha256 != null && app.signatureSha256 != local.signatureSha256
                if (!versionChanged && !signatureChanged) return@forEach

                val reconciled = app.reconcileInstalled(local)
                // 系统里的版本已经变了（在 Cat Store 里装完后点了安装完成页的「完成」、
                // 在别处升级、或进程被回收后安装协程没能收尾），这里必须顺手把「可更新」
                // 也一起核掉：只改 installedVersion* 的话卡片还挂着「需要更新」，
                // 要等用户手动检查更新才变 —— 就是「装完了列表还说需要更新」的根因。
                val latest = VersionMath.pickVersion(app.latestTag, app.latestAssetName)
                val upToDate = latest != null && local.versionName != null &&
                    VersionMath.isComparable(latest) && VersionMath.isComparable(local.versionName) &&
                    VersionMath.compare(local.versionName, latest) >= 0
                graph.library.update(app.packageName) { current ->
                    current.copy(
                        installedVersionName = reconciled.installedVersionName,
                        installedVersionCode = reconciled.installedVersionCode,
                        installedTag = reconciled.installedTag,
                        installedPublishedAt = reconciled.installedPublishedAt,
                        installedDigest = reconciled.installedDigest,
                        signatureSha256 = reconciled.signatureSha256,
                        updateAvailable = if (upToDate) false else current.updateAvailable,
                        lastError = if (upToDate) null else current.lastError,
                    )
                }
                // 版本真的变了：不等用户点检查，静默复查这一个应用，把最新版本/可更新状态
                // 按网络上的真实 Release 再校准一次。
                refreshAfterInstall(app.packageName)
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
        /**
         * 同一 Release 里「与设备兼容」的 APK 个数，以及选中文件在其中的下标。
         * 必须和 [UpdateResolver.resolve] 里的 compatible 列表一致，位置回退才对得上。
         */
        val siblingCount: Int = 1,
        val pickedIndex: Int = 0,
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
