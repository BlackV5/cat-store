package com.blackv5.catstore.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.AssetIdentity
import com.blackv5.catstore.domain.ReleaseAsset
import com.blackv5.catstore.domain.ReleaseInfo
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.ui.DownloadView
import com.blackv5.catstore.ui.RepoDetailState
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAvatar
import com.blackv5.catstore.ui.components.CatBanner
import com.blackv5.catstore.ui.components.CatBannerTone
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatSecondaryIconButton
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.EmptyState
import com.blackv5.catstore.ui.components.ProgressBlock
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.components.formatBytes
import com.blackv5.catstore.ui.components.formatDate
import com.blackv5.catstore.ui.components.shortDigest

@Composable
fun DetailScreen(
    state: StoreUiState,
    viewModel: StoreViewModel,
    owner: String,
    repo: String,
) {
    BackHandler { viewModel.closeOverlay() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CatOverlayHeader(
                title = "$owner/$repo",
                subtitle = "仓库详情",
                onBack = viewModel::closeOverlay,
            )
        }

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

        if (state.detailError != null && !state.detailLoading) {
            val detailError = state.detailError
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
            item { RepoHeader(detail = detail) }

            val downloadKey = detail.tracked?.packageName ?: "repo:${detail.summary.owner}/${detail.summary.name}"
            val download = state.downloads[downloadKey]
            if (download != null) {
                item {
                    DownloadStatusCard(
                        download = download,
                        onCancel = { viewModel.cancelDownload(downloadKey) },
                        onDismiss = { viewModel.dismissDownload(downloadKey) },
                    )
                }
            }

            val tracked = detail.tracked
            if (tracked != null) {
                item {
                    TrackedCard(
                        app = tracked,
                        onUpdate = { viewModel.updateApp(tracked) },
                        onPickAsset = { viewModel.openAssetPicker(tracked) },
                        onUnlock = { viewModel.toggleLock(tracked) },
                        onUninstall = { viewModel.uninstall(tracked.packageName) },
                        onRemove = { viewModel.removeApp(tracked.packageName) },
                    )
                }
            } else {
                item {
                    CatBanner(text = "点 APK 旁的下载按钮即可安装；锁定后更新只下载同一个文件。")
                }
            }

            item {
                Text(
                    text = "Releases",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (detail.releases.isEmpty()) {
                item {
                    EmptyState(
                        icon = Icons.Rounded.Download,
                        title = "没有 Release",
                        body = "这个仓库还没有发布可供下载的版本。",
                    )
                }
            } else {
                items(items = detail.releases, key = { it.id }) { release ->
                    ReleaseCard(
                        release = release,
                        tracked = detail.tracked,
                        busy = download is DownloadView.Running || download is DownloadView.Installing,
                        onDownload = { asset -> viewModel.installFromDetail(asset, lock = false) },
                        onLock = { asset -> viewModel.installFromDetail(asset, lock = true) },
                    )
                }
            }
        }
    }
}

@Composable
private fun RepoHeader(detail: RepoDetailState) {
    val summary = detail.summary
    CatCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CatAvatar(url = summary.avatarUrl, name = summary.owner, size = 56.dp)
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
                        modifier = Modifier.padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(14.dp),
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
            }
            if (!summary.description.isNullOrBlank()) {
                Text(
                    text = summary.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun TrackedCard(
    app: TrackedApp,
    onUpdate: () -> Unit,
    onPickAsset: () -> Unit,
    onUnlock: () -> Unit,
    onUninstall: () -> Unit,
    onRemove: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            val pin = app.pin
            val error = app.lastError
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append("已安装 ")
                            append(app.installedVersionName ?: app.installedTag ?: "—")
                            append("  ·  最新 ")
                            append(app.latestTag ?: "—")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                if (app.updateAvailable) {
                    CatPrimaryButton(text = "更新", onClick = onUpdate, compact = true)
                } else if (!app.isInstalled) {
                    CatPrimaryButton(text = "安装", onClick = onUpdate, compact = true)
                } else {
                    StatusPill(
                        text = "已是最新",
                        container = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (pin != null) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                    contentDescription = null,
                    tint = if (pin != null) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(15.dp),
                )
                Column(modifier = Modifier.weight(1f).padding(start = 8.dp, end = 8.dp)) {
                    Text(
                        text = pin?.let { "锁定文件 ${it.assetName}" } ?: "未锁定 · 跟随最新 Release",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "签名 ${shortDigest(app.signatureSha256)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CatSecondaryButton(
                    text = if (pin != null) "解锁" else "选择文件",
                    onClick = if (pin != null) onUnlock else onPickAsset,
                    icon = if (pin != null) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    compact = true,
                )
            }

            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            Row(modifier = Modifier.padding(top = 6.dp)) {
                if (app.isInstalled) {
                    CatTextButton(
                        text = "卸载",
                        onClick = onUninstall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                CatTextButton(
                    text = "从库中移除",
                    onClick = onRemove,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun DownloadStatusCard(
    download: DownloadView,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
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

                is DownloadView.Installing -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            text = "正在安装 ${download.assetName}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                is DownloadView.Failed -> {
                    Text(
                        text = download.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        CatTextButton(text = "关闭", onClick = onDismiss)
                    }
                }

                is DownloadView.Done -> {
                    Text(
                        text = "安装完成",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: ReleaseInfo,
    tracked: TrackedApp?,
    busy: Boolean,
    onDownload: (ReleaseAsset) -> Unit,
    onLock: (ReleaseAsset) -> Unit,
) {
    var expanded by remember(release.id) { mutableStateOf(false) }
    val apks = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }

    CatCard {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = release.tag,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (release.prerelease) {
                    StatusPill(
                        text = "预发布",
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (release.title != release.tag) {
                    Text(
                        text = release.title,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = formatDate(release.publishedAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (release.notes.isNotBlank()) {
                Text(
                    text = release.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) 40 else 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp),
                )
                if (release.notes.length > 180) {
                    CatTextButton(
                        text = if (expanded) "收起" else "展开说明",
                        onClick = { expanded = !expanded },
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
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
                    val pinned = tracked?.pin?.effectiveKey() == AssetIdentity.stableKey(asset.name)
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    )
                    AssetRow(
                        asset = asset,
                        pinned = pinned,
                        busy = busy,
                        onDownload = { onDownload(asset) },
                        onLock = { onLock(asset) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AssetRow(
    asset: ReleaseAsset,
    pinned: Boolean,
    busy: Boolean,
    onDownload: () -> Unit,
    onLock: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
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
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (pinned) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "已锁定",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 8.dp),
        ) {
            CatSecondaryButton(
                text = "下载",
                onClick = onDownload,
                enabled = !busy,
                icon = Icons.Rounded.Download,
                compact = true,
            )
            CatSecondaryIconButton(
                icon = Icons.Rounded.Lock,
                contentDescription = if (pinned) "已锁定此文件" else "锁定此文件并下载",
                onClick = onLock,
                enabled = !busy,
                tint = if (pinned) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}
