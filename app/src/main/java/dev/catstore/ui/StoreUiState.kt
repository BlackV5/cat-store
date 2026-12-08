package dev.catstore.ui

import dev.catstore.domain.ApkInfo
import dev.catstore.domain.AppSettings
import dev.catstore.domain.AutoMatchItem
import dev.catstore.domain.ImportReport
import dev.catstore.domain.InstalledAppInfo
import dev.catstore.domain.MirrorTestResult
import dev.catstore.domain.ReleaseInfo
import dev.catstore.domain.RepoSummary
import dev.catstore.domain.SelfUpdate
import dev.catstore.domain.TrackedApp

enum class MainTab {
    Library,
    Discover,
    Settings,
}

sealed interface Overlay {
    data class Repo(val owner: String, val repo: String) : Overlay
    data object Import : Overlay
    data object About : Overlay
}

sealed interface DownloadView {
    data class Running(
        val assetName: String,
        val received: Long,
        val total: Long?,
        val source: String,
    ) : DownloadView

    data class Installing(val assetName: String) : DownloadView

    data class Failed(val assetName: String, val message: String) : DownloadView

    data class Done(val assetName: String) : DownloadView
}

data class RepoDetailState(
    val summary: RepoSummary,
    val releases: List<ReleaseInfo>,
    val tracked: TrackedApp?,
)

/** Two ways of importing: match by name, or pick files/apps manually. */
enum class ImportMode {
    Auto,
    Manual,
}

data class ImportUiState(
    val mode: ImportMode = ImportMode.Auto,
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val installedLoading: Boolean = false,
    val filter: String = "",
    val selected: Set<String> = emptySet(),
    val stagedApks: List<ApkInfo> = emptyList(),
    val staging: Boolean = false,
    val matching: Boolean = false,
    val matchProgress: String = "",
    val selectedMatches: Set<String> = emptySet(),
    val matches: List<AutoMatchItem> = emptyList(),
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
    val downloads: Map<String, DownloadView> = emptyMap(),
    val query: String = "",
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
    val installPermission: Boolean = false,
    val appSignature: String? = null,
    val selfUpdate: SelfUpdate? = null,
    val message: UiMessage? = null,
) {
    /** Entries that were imported without a repository and still need to be linked. */
    val pendingLinks: List<TrackedApp> get() = library.filter { !it.hasRepo }
}

/** Installed apps narrowed by the import screen's filter field. */
fun ImportUiState.filteredInstalled(): List<InstalledAppInfo> {
    val keyword = filter.trim().lowercase()
    if (keyword.isEmpty()) return installedApps
    return installedApps.filter {
        it.label.lowercase().contains(keyword) || it.packageName.lowercase().contains(keyword)
    }
}
