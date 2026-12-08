package dev.catstore.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import dev.catstore.domain.TrackedApp
import dev.catstore.ui.DownloadView
import dev.catstore.ui.MainTab
import dev.catstore.ui.StoreUiState
import dev.catstore.ui.StoreViewModel
import dev.catstore.ui.components.CatAvatar
import dev.catstore.ui.components.CatBanner
import dev.catstore.ui.components.CatCard
import dev.catstore.ui.components.CatConfirmDialog
import dev.catstore.ui.components.CatPrimaryButton
import dev.catstore.ui.components.CatSecondaryButton
import dev.catstore.ui.components.CatTopBar
import dev.catstore.ui.components.EmptyState
import dev.catstore.ui.components.ProgressBlock
import dev.catstore.ui.components.StatusPill

@Composable
fun LibraryScreen(state: StoreUiState, viewModel: StoreViewModel) {
    val updates = state.library.count { it.updateAvailable }
    val pending = state.pendingLinks.size
    var pendingDelete by remember { mutableStateOf<TrackedApp?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CatTopBar(
                title = "Cat Store",
                subtitle = "从 GitHub 安装并跟踪你的 Android 应用",
            ) {
                IconButton(onClick = { viewModel.checkUpdates() }) {
                    if (state.checking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = "检查更新")
                    }
                }
                IconButton(onClick = viewModel::openImport) {
                    Icon(Icons.Rounded.Download, contentDescription = "导入应用")
                }
            }
        }

        if (state.checking && state.checkProgress.isNotEmpty()) {
            item { CatBanner(text = "正在检查 ${state.checkProgress}") }
        }

        if (updates > 0) {
            item { UpdatesBanner(count = updates) }
        }

        if (pending > 0) {
            item { PendingBanner(count = pending, onClick = viewModel::openImport) }
        }

        if (state.libraryLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            }
        } else if (state.library.isEmpty()) {
            item {
                EmptyState(
                    icon = Icons.Rounded.Apps,
                    title = "应用库还是空的",
                    body = "在“发现”里搜索 GitHub 仓库，锁定一个 Release 文件，就可以跟踪后续更新。",
                    action = {
                        CatPrimaryButton(
                            text = "去发现应用",
                            onClick = { viewModel.selectTab(MainTab.Discover) },
                        )
                    },
                )
            }
        } else {
            items(items = state.library, key = { it.packageName }) { app ->
                LibraryCard(
                    app = app,
                    download = state.downloads[app.packageName],
                    onClick = {
                        if (app.hasRepo) {
                            viewModel.openRepo(app.owner, app.repo)
                        } else {
                            viewModel.openLink(app.packageName)
                        }
                    },
                    onLongClick = { pendingDelete = app },
                    onUpdate = { viewModel.updateApp(app) },
                    onOpen = { viewModel.openApp(app.packageName) },
                    onCancel = { viewModel.cancelDownload(app.packageName) },
                    onDismiss = { viewModel.dismissDownload(app.packageName) },
                    onPickAsset = { viewModel.openAssetPicker(app) },
                    onUnlock = { viewModel.toggleLock(app) },
                    onLink = { viewModel.openLink(app.packageName) },
                )
            }
        }
    }

    val target = pendingDelete
    if (target != null) {
        CatConfirmDialog(
            title = "从应用库中移除？",
            message = "将移除「${target.displayName}」的跟踪记录。${target.displayName} 已安装的应用不会被卸载，重新导入即可恢复。",
            confirmText = "移除",
            onConfirm = {
                viewModel.removeApp(target.packageName)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun UpdatesBanner(count: Int) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text(
                text = "$count 个应用可以更新",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Text(
                text = "只会下载你锁定的那个 Release 文件",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun PendingBanner(count: Int, onClick: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    text = "$count 个应用待关联仓库",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = "关联后才能检查更新与安装",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                )
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LibraryCard(
    app: TrackedApp,
    download: DownloadView?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onUpdate: () -> Unit,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onPickAsset: () -> Unit,
    onUnlock: () -> Unit,
    onLink: () -> Unit,
) {
    CatCard(modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        Column(modifier = Modifier.padding(14.dp)) {
            val pin = app.pin
            val error = app.lastError
            Row(verticalAlignment = Alignment.CenterVertically) {
                CatAvatar(url = app.iconUrl, name = app.displayName, size = 48.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = app.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (app.hasRepo) app.repoFullName else app.packageName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val (text, container, content) = statusOf(app)
                        StatusPill(text = text, container = container, content = content)
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                when (download) {
                    is DownloadView.Running, is DownloadView.Installing -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "取消下载")
                        }
                    }

                    is DownloadView.Failed -> {
                        CatSecondaryButton(text = "重试", onClick = onUpdate, compact = true)
                    }

                    else -> {
                        if (!app.hasRepo) {
                            CatSecondaryButton(text = "关联仓库", onClick = onLink, compact = true)
                        } else if (app.updateAvailable) {
                            CatPrimaryButton(text = "更新", onClick = onUpdate, compact = true)
                        } else if (app.isInstalled) {
                            CatSecondaryButton(text = "打开", onClick = onOpen, compact = true)
                        } else {
                            CatPrimaryButton(text = "安装", onClick = onUpdate, compact = true)
                        }
                    }
                }
            }

            if (app.hasRepo) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (pin != null) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = if (pin != null) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = pin?.assetName ?: "未锁定 · 跟随最新 Release",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 6.dp, end = 8.dp),
                    )
                    CatSecondaryButton(
                        text = if (pin != null) "解锁" else "选择文件",
                        onClick = if (pin != null) onUnlock else onPickAsset,
                        icon = if (pin != null) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                        compact = true,
                    )
                }
            }

            when (download) {
                is DownloadView.Running -> {
                    ProgressBlock(
                        received = download.received,
                        total = download.total,
                        source = download.source,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }

                is DownloadView.Installing -> {
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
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
                }

                is DownloadView.Failed -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = download.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f).padding(start = 6.dp),
                        )
                        CatSecondaryButton(
                            text = "关闭",
                            onClick = onDismiss,
                            compact = true,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }

                is DownloadView.Done -> {
                    Text(
                        text = "安装完成",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                null -> Unit
            }

            if (error != null && download == null) {
                Row(modifier = Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp).padding(top = 1.dp),
                    )
                    Text(
                        text = error,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun statusOf(app: TrackedApp): Triple<String, androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color> {
    val colorScheme = MaterialTheme.colorScheme
    return when {
        !app.hasRepo -> Triple(
            "未关联仓库",
            colorScheme.surfaceVariant,
            colorScheme.onSurfaceVariant,
        )

        app.pinMissing -> Triple(
            "锁定文件缺失",
            colorScheme.errorContainer,
            colorScheme.onErrorContainer,
        )

        app.updateAvailable -> Triple(
            "可更新 ${app.latestTag ?: ""}".trim(),
            colorScheme.primaryContainer,
            colorScheme.onPrimaryContainer,
        )

        !app.isInstalled -> Triple(
            "未安装",
            colorScheme.surfaceVariant,
            colorScheme.onSurfaceVariant,
        )

        else -> Triple(
            "已是最新 ${app.installedVersionName ?: ""}".trim(),
            colorScheme.secondaryContainer,
            colorScheme.onSecondaryContainer,
        )
    }
}
