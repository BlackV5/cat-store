package dev.catstore.ui.screens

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
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import dev.catstore.ui.components.CatCard
import dev.catstore.ui.components.CatTopBar
import dev.catstore.ui.components.EmptyState
import dev.catstore.ui.components.ProgressBlock
import dev.catstore.ui.components.StatusPill
import dev.catstore.ui.components.shortDigest

@Composable
fun LibraryScreen(state: StoreUiState, viewModel: StoreViewModel) {
    val updates = state.library.count { it.updateAvailable }
    val pending = state.pendingLinks.size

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
            item {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            text = "正在检查 ${state.checkProgress}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }
        }

        if (updates > 0) {
            item {
                UpdatesBanner(count = updates, onCheck = { viewModel.checkUpdates() })
            }
        }

        if (pending > 0) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = viewModel::openImport),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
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
                                text = "$pending 个应用待关联仓库",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            Text(
                                text = "关联后才能检查更新与安装",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                            )
                        }
                        Text(
                            text = "去关联",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }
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
                        Button(onClick = { viewModel.selectTab(MainTab.Discover) }) {
                            Text("去发现应用")
                        }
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

        item {
            Text(
                text = "所有安装包只从 GitHub Release 下载，安装前会校验包名、versionCode 与签名。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        }
    }
}

@Composable
private fun UpdatesBanner(count: Int, onCheck: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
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
            TextButton(onClick = onCheck) {
                Text("重新检查")
            }
        }
    }
}

@Composable
private fun LibraryCard(
    app: TrackedApp,
    download: DownloadView?,
    onClick: () -> Unit,
    onUpdate: () -> Unit,
    onOpen: () -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onPickAsset: () -> Unit,
    onUnlock: () -> Unit,
    onLink: () -> Unit,
) {
    CatCard(modifier = Modifier.clickable(onClick = onClick)) {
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
                        text = if (app.hasRepo) app.repoFullName else "未关联仓库",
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

                when (download) {
                    is DownloadView.Running, is DownloadView.Installing -> {
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Rounded.Close, contentDescription = "取消下载")
                        }
                    }

                    is DownloadView.Failed -> {
                        TextButton(onClick = onDismiss) { Text("关闭") }
                    }

                    else -> {
                        if (!app.hasRepo) {
                            OutlinedButton(onClick = onLink) { Text("关联仓库") }
                        } else if (app.updateAvailable) {
                            Button(onClick = onUpdate) { Text("更新") }
                        } else if (app.isInstalled) {
                            OutlinedButton(onClick = onOpen) { Text("打开") }
                        } else {
                            Button(onClick = onUpdate) { Text("安装") }
                        }
                    }
                }
            }

            if (app.hasRepo) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .clickable(onClick = onPickAsset),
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
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                    TextButton(
                        onClick = if (pin != null) onUnlock else onPickAsset,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = if (pin != null) "解锁" else "选择文件",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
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
                        TextButton(onClick = onUpdate) { Text("重试") }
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

            if (pin != null && app.signatureSha256 != null) {
                Text(
                    text = "签名 ${shortDigest(app.signatureSha256)} · 更新时必须一致",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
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
