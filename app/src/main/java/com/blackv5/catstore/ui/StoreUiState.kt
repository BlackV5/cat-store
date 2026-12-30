package com.blackv5.catstore.ui

import com.blackv5.catstore.domain.AppSettings
import com.blackv5.catstore.domain.AutoMatchItem
import com.blackv5.catstore.domain.ImportReport
import com.blackv5.catstore.domain.InstalledAppInfo
import com.blackv5.catstore.domain.MirrorTestResult
import com.blackv5.catstore.domain.ReleaseInfo
import com.blackv5.catstore.domain.RepoSummary
import com.blackv5.catstore.domain.SelfUpdate
import com.blackv5.catstore.domain.TrackedApp

/**
 * 主页面顺序就是底栏顺序、也就是横滑顺序：发现 → 应用库 → 设置。
 * 枚举 ordinal 同时当 Pager 页码用，改动顺序等于同时改底栏与横滑，不要在别处再写死下标。
 */
enum class MainTab {
    Discover,
    Library,
    Settings,
}

sealed interface Overlay {
    /**
     * 仓库详情。[packageName] 是打开详情的那条库记录（从应用库卡片进来时带上）：
     * 同一个仓库可能对应多条记录（手机版 / TV 版等），只按 owner/repo 找会拿错跟踪记录，
     * 下载时校验包名直接失败。
     */
    data class Repo(
        val owner: String,
        val repo: String,
        val packageName: String? = null,
    ) : Overlay
    data object Import : Overlay
    data object About : Overlay
    data object Diagnostics : Overlay
    data object Theme : Overlay
}

sealed interface DownloadView {
    val assetName: String

    /** 远程 Release 附件的 id；本地缓存安装没有远程 id 时为 null，只能按文件名匹配。 */
    val assetId: Long?

    data class Running(
        override val assetName: String,
        val received: Long,
        val total: Long?,
        val source: String,
        override val assetId: Long? = null,
    ) : DownloadView

    data class Installing(
        override val assetName: String,
        override val assetId: Long? = null,
    ) : DownloadView

    data class Failed(
        override val assetName: String,
        val message: String,
        override val assetId: Long? = null,
    ) : DownloadView

    data class Done(
        override val assetName: String,
        override val assetId: Long? = null,
    ) : DownloadView
}

data class RepoDetailState(
    val summary: RepoSummary,
    val releases: List<ReleaseInfo>,
    val tracked: TrackedApp?,
)

/**
 * Import always goes through the same path: pick installed apps in a dialog, then match them on
 * GitHub by name. [pickerDraft] holds the dialog's working selection until it is confirmed.
 *
 * 默认 [autoImport] 打开：匹配完成后直接入库。整条链路因此只有一次真实点击（选应用），
 * 中间不再有「确认匹配结果」这一步。
 */
data class ImportUiState(
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val installedLoading: Boolean = false,
    val selected: Set<String> = emptySet(),
    val pickerOpen: Boolean = false,
    val pickerDraft: Set<String> = emptySet(),
    val pickerFilter: String = "",
    val matching: Boolean = false,
    val matchProgress: String = "",
    val selectedMatches: Set<String> = emptySet(),
    val matches: List<AutoMatchItem> = emptyList(),
    val autoImport: Boolean = true,
    val importing: Boolean = false,
    val importProgress: String = "",
    val error: String? = null,
    val report: ImportReport? = null,
    // "Link a repository later" dialog, keyed by package name.
    val linkTarget: String? = null,
    val linkInput: String = "",
    val linkSearching: Boolean = false,
    val linkResults: List<RepoSummary> = emptyList(),
    val linking: Boolean = false,
    val linkError: String? = null,
) {
    val chosenApps: List<InstalledAppInfo> get() = installedApps.filter { it.packageName in selected }

    /** 自动流程正在跑（匹配或入库），此时界面只展示进度，不展示可编辑的列表。 */
    val running: Boolean get() = matching || importing

    fun visibleInstalled(keyword: String = pickerFilter): List<InstalledAppInfo> {
        val trimmed = keyword.trim().lowercase()
        if (trimmed.isEmpty()) return installedApps
        return installedApps.filter {
            it.label.lowercase().contains(trimmed) || it.packageName.lowercase().contains(trimmed)
        }
    }
}

/** The dialog that lists a repository's releases so a specific asset can be locked. */
data class AssetPickerState(
    val packageName: String,
    val appName: String,
    val owner: String,
    val repo: String,
    val currentKey: String? = null,
    /** 本机 ABI，用来在列表里标出装不了的文件（如 arm64 手机上的 amd64 包）。 */
    val deviceAbis: List<String> = emptyList(),
    val loading: Boolean = true,
    val error: String? = null,
    val releases: List<ReleaseInfo> = emptyList(),
)

data class UiMessage(
    val id: Long,
    val text: String,
)

data class StoreUiState(
    val tab: MainTab = MainTab.Library,
    val libraryLoading: Boolean = true,
    val library: List<TrackedApp> = emptyList(),
    val checking: Boolean = false,
    val checkProgress: String = "",
    /** 正在单独检查的应用集合（卡片上的 ⟳ 要转起来）；整库检查时不包含在里。 */
    val checkingPackages: Set<String> = emptySet(),
    /** 「全部更新」批量任务是否在跑，[updateAllProgress] 形如 "2/5"（已处理完的应用数 / 总数）。 */
    val updatingAll: Boolean = false,
    val updateAllProgress: String = "",
    val downloads: Map<String, DownloadView> = emptyMap(),
    val query: String = "",
    /** 最近一次真正发给 GitHub 的检索式（空输入搜索时为默认推荐查询），用于高亮对应的快捷主题 chip。 */
    val searchedQuery: String = "",
    val searching: Boolean = false,
    val searchResults: List<RepoSummary> = emptyList(),
    val searchError: String? = null,
    val overlay: Overlay? = null,
    val detail: RepoDetailState? = null,
    val detailLoading: Boolean = false,
    val detailError: String? = null,
    val settings: AppSettings = AppSettings(),
    val mirrorTests: Map<String, MirrorTestResult> = emptyMap(),
    val importState: ImportUiState = ImportUiState(),
    val assetPicker: AssetPickerState? = null,
    val installPermission: Boolean = false,
    val appSignature: String? = null,
    val selfUpdate: SelfUpdate? = null,
    val message: UiMessage? = null,
    /** 「待关联」分区的多选状态：这两个字段由库页和导入页共用，两处行为必须一致。 */
    val pendingSelectMode: Boolean = false,
    val pendingSelection: Set<String> = emptySet(),
) {
    /** Entries that were imported without a repository and still need to be linked. */
    val pendingLinks: List<TrackedApp> get() = library.filter { !it.hasRepo }
}
