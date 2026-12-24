package com.blackv5.catstore.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackv5.catstore.domain.AssetIdentity
import com.blackv5.catstore.domain.PinState
import com.blackv5.catstore.domain.ReleaseAsset
import com.blackv5.catstore.domain.ReleaseInfo
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.domain.UpdateResolver
import com.blackv5.catstore.ui.DownloadView
import com.blackv5.catstore.ui.RepoDetailState
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAvatar
import com.blackv5.catstore.ui.components.CatBanner
import com.blackv5.catstore.ui.components.CatBannerTone
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatConfirmDialog
import com.blackv5.catstore.ui.components.CatDropdownMenu
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatMarkdown
import com.blackv5.catstore.ui.components.CatMenuDivider
import com.blackv5.catstore.ui.components.CatMenuItem
import com.blackv5.catstore.ui.components.CatMenuPill
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryIconButton
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.EmptyState
import com.blackv5.catstore.ui.components.ProgressBlock
import com.blackv5.catstore.ui.components.SectionTitle
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.theme.catBlockColor
import com.blackv5.catstore.ui.components.formatBytes
import com.blackv5.catstore.ui.components.formatDate
import com.blackv5.catstore.ui.components.markdownPreview
import com.blackv5.catstore.ui.components.shortDigest

/**
 * 仓库详情：只保留三层信息 —— 仓库 / 当前状态 / 版本列表。
 *
 * 原来每个 APK 行都并排「下载 + 锁定」两个按钮，加上卡片上的更新、选择文件、卸载、移除，
 * 一屏能出现十几个按钮。现在每屏只有一个主操作（安装 / 更新 / 打开），其余入口收进「⋯」，
 * 锁定状态用图标表达，版本说明按 GitHub 的 markdown 渲染。
 */
@Composable
fun DetailScreen(
    state: StoreUiState,
    viewModel: StoreViewModel,
    owner: String,
    repo: String,
) {
    BackHandler { viewModel.closeOverlay() }

    CatGlassScreen(
        header = {
            CatOverlayHeader(
                title = "$owner/$repo",
                subtitle = "仓库详情",
                onBack = viewModel::closeOverlay,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
            )
        },
        bottomPadding = 40.dp,
    ) {
        if (state.detailLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        }

        val detailError = state.detailError
        if (detailError != null && !state.detailLoading) {
            item {
                CatBanner(
                    text = detailError,
                    tone = CatBannerTone.Error,
                    actionText = "重试",
                    onAction = { viewModel.openRepo(owner, repo) },
                )
            }
        }

        val detail = state.detail
        if (detail != null && !state.detailLoading) {
            val downloadKey = detail.tracked?.packageName ?: "repo:${detail.summary.owner}/${detail.summary.name}"
            val download = state.downloads[downloadKey]

            item {
                HeroCard(
                    detail = detail,
                    download = download,
                    onPrimary = {
                        val tracked = detail.tracked
                        if (tracked != null) {
                            if (tracked.isInstalled && !tracked.updateAvailable) {
                                viewModel.openApp(tracked.packageName)
                            } else {
                                viewModel.updateApp(tracked)
                            }
                        } else {
                            viewModel.installLatestFromDetail()
                        }
                    },
                    onUpdate = { detail.tracked?.let(viewModel::updateApp) },
                    onPickAsset = { detail.tracked?.let(viewModel::openAssetPicker) },
                    onUnlock = { detail.tracked?.let(viewModel::toggleLock) },
                    onSkipVersion = { detail.tracked?.let(viewModel::skipVersion) },
                    onClearSkip = { detail.tracked?.let(viewModel::clearSkippedVersion) },
                    onIgnoreUpdates = { detail.tracked?.let(viewModel::ignoreAppUpdates) },
                    onResumeUpdates = { detail.tracked?.let(viewModel::resumeAppUpdates) },
                    onToggleFallback = {
                        detail.tracked?.let {
                            viewModel.setFallbackToOlderReleases(it, !it.fallbackToOlderReleases)
                        }
                    },
                    onUninstall = { detail.tracked?.let { viewModel.uninstall(it.packageName) } },
                    onRemove = { detail.tracked?.let { viewModel.removeApp(it.packageName) } },
                    onCheck = { detail.tracked?.let(viewModel::checkAppUpdate) },
                    onInstallLocal = { detail.tracked?.let(viewModel::installLocal) },
                    openUrl = {
                        viewModel.openRepo(
                            detail.summary.owner,
                            detail.summary.name,
                            detail.tracked?.packageName,
                        )
                    },
                )
            }

            if (download != null) {
                item {
                    DownloadStatusCard(
                        download = download,
                        onCancel = { viewModel.cancelDownload(downloadKey) },
                        onDismiss = { viewModel.dismissDownload(downloadKey) },
                        onRetry = { viewModel.retryDownload(downloadKey, detail.tracked) },
                    )
                }
            }

            if (detail.releases.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Outlined.Download,
                        title = "没有 Release",
                        body = "这个仓库还没有发布可供下载的版本。",
                    )
                }
            } else {
                item {
                    SectionTitle(
                        "版本 · ${detail.releases.size}",
                        modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                    )
                }
                items(items = detail.releases, key = { it.id }) { release ->
                    ReleaseSection(
                        release = release,
                        tracked = detail.tracked,
                        isNewest = release.id == detail.releases.first().id,
                        // 详情页的下载状态只有一个（按应用/仓库聚合），传到每个附件行：
                        // 正在下的那一行直接就地显示进度、取消与重试，不用滚回顶部去找状态卡。
                        download = download,
                        onInstall = { asset -> viewModel.installFromDetail(asset, lock = false) },
                        onLock = { asset -> viewModel.lockFromDetail(asset) },
                        onCancelDownload = { viewModel.cancelDownload(downloadKey) },
                        onDismissDownload = { viewModel.dismissDownload(downloadKey) },
                        onRetryDownload = { viewModel.retryDownload(downloadKey, detail.tracked) },
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    detail: RepoDetailState,
    download: DownloadView?,
    onPrimary: () -> Unit,
    onUpdate: () -> Unit,
    onPickAsset: () -> Unit,
    onUnlock: () -> Unit,
    onSkipVersion: () -> Unit,
    onClearSkip: () -> Unit,
    onIgnoreUpdates: () -> Unit,
    onResumeUpdates: () -> Unit,
    onToggleFallback: () -> Unit,
    onUninstall: () -> Unit,
    onRemove: () -> Unit,
    onCheck: () -> Unit,
    onInstallLocal: () -> Unit,
    openUrl: () -> Unit,
) {
    val summary = detail.summary
    val tracked = detail.tracked
    var menuOpen by remember { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    CatCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CatAvatar(url = summary.avatarUrl, name = summary.owner, size = 54.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = summary.fullName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.padding(top = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = "${summary.stars}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!summary.language.isNullOrBlank()) {
                            Text(
                                text = "· ${summary.language}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                CatSecondaryIconButton(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = "更多操作",
                    onClick = { menuOpen = true },
                )
                CatDropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    title = summary.fullName,
                    subtitle = "仓库操作",
                ) {
                    CatMenuItem(
                        text = "在 GitHub 打开",
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        onClick = {
                            menuOpen = false
                            uriHandler.openUri(summary.htmlUrl)
                        },
                    )
                    if (tracked != null) {
                        // 只查这一个应用：整库检查在条目多时会把结论稀释成进度数字。
                        CatMenuItem(
                            text = "检查更新",
                            icon = Icons.Outlined.Refresh,
                            onClick = {
                                menuOpen = false
                                onCheck()
                            },
                        )
                        // 已经下好但还没装成的包，直接本地安装，不再走一次网络请求。
                        CatMenuItem(
                            text = "从本地安装",
                            icon = Icons.Outlined.FileDownload,
                            onClick = {
                                menuOpen = false
                                onInstallLocal()
                            },
                        )
                        CatMenuDivider()
                        CatMenuItem(
                            text = if (tracked.pin != null) "更换锁定文件" else "选择锁定文件",
                            icon = if (tracked.pin != null) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                            onClick = {
                                menuOpen = false
                                onPickAsset()
                            },
                        )
                        if (tracked.pin != null) {
                            CatMenuItem(
                                text = "解锁，跟随最新版本",
                                icon = Icons.Outlined.LockOpen,
                                onClick = {
                                    menuOpen = false
                                    onUnlock()
                                },
                            )
                            CatMenuItem(
                                text = "变体缺失时回退旧版本",
                                icon = Icons.Outlined.History,
                                onClick = {
                                    menuOpen = false
                                    onToggleFallback()
                                },
                                trailing = {
                                    CatMenuPill(
                                        text = if (tracked.fallbackToOlderReleases) "开" else "关",
                                        color = if (tracked.fallbackToOlderReleases) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                },
                            )
                        }
                        if (tracked.ignoreUpdates) {
                            CatMenuItem(
                                text = "恢复更新提示",
                                icon = Icons.Outlined.Visibility,
                                onClick = {
                                    menuOpen = false
                                    onResumeUpdates()
                                },
                            )
                        } else {
                            CatMenuItem(
                                text = "忽略此应用更新",
                                icon = Icons.Outlined.VisibilityOff,
                                onClick = {
                                    menuOpen = false
                                    onIgnoreUpdates()
                                },
                            )
                        }
                        if (tracked.updateAvailable && tracked.latestTag != null) {
                            CatMenuItem(
                                text = "跳过 ${tracked.latestTag}",
                                icon = Icons.Outlined.VisibilityOff,
                                onClick = {
                                    menuOpen = false
                                    onSkipVersion()
                                },
                            )
                        }
                        if (tracked.skippedReleaseTag != null) {
                            CatMenuItem(
                                text = "恢复提示 ${tracked.skippedReleaseTag}",
                                icon = Icons.Outlined.Visibility,
                                onClick = {
                                    menuOpen = false
                                    onClearSkip()
                                },
                            )
                        }
                        CatMenuDivider()
                        if (tracked.isInstalled) {
                            CatMenuItem(
                                text = "卸载应用",
                                icon = Icons.Outlined.Warning,
                                danger = true,
                                onClick = {
                                    menuOpen = false
                                    onUninstall()
                                },
                            )
                        }
                        CatMenuItem(
                            text = "从应用库移除",
                            icon = Icons.Outlined.Delete,
                            danger = true,
                            onClick = {
                                menuOpen = false
                                confirmRemove = true
                            },
                        )
                    }
                }
            }

            if (!summary.description.isNullOrBlank()) {
                Text(
                    text = summary.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }

            if (tracked != null) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = versionSummary(tracked),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = buildString {
                                append(
                                    tracked.pinLabel?.let { "锁定 · $it" } ?: "跟随最新 Release",
                                )
                                when (tracked.pinState) {
                                    PinState.STALE -> append("  ·  变体已不提供")
                                    PinState.INCOMPATIBLE -> append("  ·  与当前设备不兼容")
                                    PinState.MISSING -> append("  ·  锁定文件缺失")
                                    else -> Unit
                                }
                                if (tracked.ignoreUpdates) append("  ·  已忽略更新")
                                tracked.skippedReleaseTag?.let { append("  ·  已跳过 $it") }
                                append("  ·  签名 ")
                                append(shortDigest(tracked.signatureSha256))
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    when {
                        download is DownloadView.Running || download is DownloadView.Installing -> Unit
                        !tracked.isInstalled -> CatPrimaryButton(
                            text = "安装",
                            onClick = onPrimary,
                            compact = true,
                        )

                        tracked.updateAvailable -> CatPrimaryButton(
                            text = "更新",
                            onClick = onUpdate,
                            compact = true,
                            icon = Icons.Outlined.SystemUpdate,
                        )

                        else -> CatPrimaryButton(
                            text = "打开",
                            onClick = onPrimary,
                            compact = true,
                            icon = Icons.AutoMirrored.Outlined.ArrowForward,
                        )
                    }
                }
                if (tracked.lastError != null && download == null) {
                    Text(
                        text = tracked.lastError,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.padding(top = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "还没有加入应用库，安装后会跟踪它的更新。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    CatPrimaryButton(text = "安装最新版", onClick = onPrimary, compact = true)
                }
            }
        }
    }

    if (confirmRemove) {
        CatConfirmDialog(
            title = "从应用库中移除？",
            message = "将移除「${tracked?.displayName ?: summary.name}」的跟踪记录，已安装的应用不会被卸载。",
            confirmText = "移除",
            onConfirm = {
                confirmRemove = false
                onRemove()
            },
            onDismiss = { confirmRemove = false },
        )
    }
}

private fun versionSummary(app: TrackedApp): String {
    val current = app.currentVersion
    val latest = app.latestVersion
    return when {
        app.updateAvailable && current != null && latest != null && current != latest -> "$current → $latest"
        app.updateAvailable && latest != null -> "可更新到 $latest"
        !app.isInstalled && latest != null -> "未安装 · 最新 $latest"
        current != null -> "已安装 $current"
        else -> "已安装"
    }
}

@Composable
private fun DownloadStatusCard(
    download: DownloadView,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    CatCard {
        Column(modifier = Modifier.padding(14.dp)) {
            when (download) {
                is DownloadView.Running -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = download.assetName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        CatTextButton(text = "取消", onClick = onCancel)
                    }
                    ProgressBlock(
                        received = download.received,
                        total = download.total,
                        source = download.source,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }

                is DownloadView.Installing -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(
                        text = "正在安装 ${download.assetName}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }

                is DownloadView.Failed -> {
                    Text(
                        text = download.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row(modifier = Modifier.padding(top = 4.dp)) {
                        CatTextButton(text = "重试", onClick = onRetry)
                        CatTextButton(text = "关闭", onClick = onDismiss)
                    }
                }

                is DownloadView.Done -> Text(
                    text = "安装完成",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/**
 * 一个版本：tag / 预发布标记 / 日期 → 变更说明（markdown，与 GitHub 页面一致）→ APK 列表。
 * 只有展开的版本才显示完整说明，历史版本默认折叠，避免详情页被几屏文字淹没。
 */
@Composable
private fun ReleaseSection(
    release: ReleaseInfo,
    tracked: TrackedApp?,
    isNewest: Boolean,
    download: DownloadView?,
    onInstall: (ReleaseAsset) -> Unit,
    onLock: (ReleaseAsset) -> Unit,
    onCancelDownload: () -> Unit,
    onDismissDownload: () -> Unit,
    onRetryDownload: () -> Unit,
) {
    var expanded by remember(release.id) { mutableStateOf(isNewest) }
    val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
    val pinKey = tracked?.pin?.effectiveKey()

    CatCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = release.tag,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (UpdateResolver.isPrereleaseRelease(release)) {
                    StatusPill(
                        text = "预发布",
                        container = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        content = MaterialTheme.colorScheme.primary,
                    )
                }
                Text(
                    text = formatDate(release.publishedAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            if (release.title != release.tag && release.title.isNotBlank()) {
                Text(
                    text = release.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }

            if (release.notes.isNotBlank()) {
                if (expanded) {
                    CatMarkdown(
                        text = release.notes,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                } else {
                    // 预览必须是「纯文本」：直接 take(160) 会把 `##`、`**`、`- ` 这些
                    // markdown 记号原样显示出来，和展开后的排版完全两个样。
                    Text(
                        text = markdownPreview(release.notes, 160),
                        style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
                CatTextButton(
                    text = if (expanded) "收起变更日志" else "展开变更日志",
                    onClick = { expanded = !expanded },
                    icon = if (expanded) {
                        Icons.Outlined.KeyboardArrowUp
                    } else {
                        Icons.Outlined.KeyboardArrowDown
                    },
                    modifier = Modifier.padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (apks.isEmpty()) {
                Text(
                    text = "此版本没有 APK 文件",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                apks.forEach { asset ->
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 10.dp),
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                    AssetRow(
                        asset = asset,
                        pinned = pinKey != null && pinKey == AssetIdentity.stableKey(asset.name),
                        canLock = tracked != null,
                        download = download?.takeIf { it.belongsTo(asset) },
                        onInstall = { onInstall(asset) },
                        onLock = { onLock(asset) },
                        onCancel = onCancelDownload,
                        onDismiss = onDismissDownload,
                        onRetry = onRetryDownload,
                    )
                }
            }
        }
    }
}

/** 这条下载状态是不是属于这个附件：有远程 id 时按 id 精确匹配，本地缓存安装退化成按文件名匹配。 */
private fun DownloadView.belongsTo(asset: ReleaseAsset): Boolean {
    val id = assetId
    return if (id != null) id == asset.id else assetName == asset.name
}

@Composable
private fun AssetRow(
    asset: ReleaseAsset,
    pinned: Boolean,
    canLock: Boolean,
    download: DownloadView?,
    onInstall: () -> Unit,
    onLock: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
) {
    val active = download is DownloadView.Running || download is DownloadView.Installing
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = formatBytes(asset.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AssetIdentity.abiOf(asset.name)?.let { abi ->
                        StatusPill(
                            text = abi,
                            container = catBlockColor(),
                            content = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (pinned) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "已锁定",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(start = 8.dp),
            ) {
                // 正在下载/安装这一个文件时，同一个位置的按钮变成「取消」：
                // 不用另找入口，也不会因为再点一次只弹出「该任务正在进行中」。
                if (active) {
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "取消下载 ${asset.name}",
                        onClick = onCancel,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                } else {
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Download,
                        contentDescription = "下载并安装 ${asset.name}",
                        onClick = onInstall,
                        tint = if (download is DownloadView.Done) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
                if (canLock) {
                    CatSecondaryIconButton(
                        icon = Icons.Outlined.Lock,
                        contentDescription = if (pinned) "已锁定" else "锁定此文件",
                        onClick = onLock,
                        tint = if (pinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }

        if (download != null) {
            AssetDownloadStatus(
                download = download,
                onDismiss = onDismiss,
                onRetry = onRetry,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** 附件行内的下载详情：进度、安装中、失败重试、完成，全部贴在用户刚才点的那一行下面。 */
@Composable
private fun AssetDownloadStatus(
    download: DownloadView,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (download) {
        is DownloadView.Running -> ProgressBlock(
            received = download.received,
            total = download.total,
            source = download.source,
            modifier = modifier,
        )

        is DownloadView.Installing -> Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
            Text(
                text = "正在安装…",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp),
            )
        }

        is DownloadView.Failed -> Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = download.message,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f).padding(start = 6.dp),
            )
            CatTextButton(text = "重试", onClick = onRetry)
            CatTextButton(text = "关闭", onClick = onDismiss)
        }

        is DownloadView.Done -> Text(
            text = "安装完成",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = modifier,
        )
    }
}
