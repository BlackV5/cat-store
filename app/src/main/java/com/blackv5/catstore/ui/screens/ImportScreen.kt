package com.blackv5.catstore.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.AutoMatchItem
import com.blackv5.catstore.domain.InstalledAppInfo
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatBanner
import com.blackv5.catstore.ui.components.CatBannerTone
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatConfirmDialog
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.PackageIcon
import com.blackv5.catstore.ui.components.StatusPill

/**
 * 导入只有两步：选应用（选完自动检索）→ 勾选要入库的条目并导入。
 * 已入库与未入库用状态标签区分，已入库的默认不勾选。
 */
@Composable
fun ImportScreen(state: StoreUiState, viewModel: StoreViewModel) {
    BackHandler { viewModel.closeOverlay() }

    val importState = state.importState
    val openManifest = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importLibrary)
    }
    val createManifest = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportLibrary)
    }

    val chosen = importState.chosenApps
    val pending = state.pendingLinks
    val matched = importState.matches
    val alreadyInLibrary = remember(state.library) { state.library.map { it.packageName }.toSet() }
    val pickCount = importState.selectedMatches.size
    var pendingDelete by remember { mutableStateOf<TrackedApp?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CatOverlayHeader(
                title = "导入应用",
                subtitle = "选择已安装应用，自动匹配 GitHub 仓库",
                onBack = viewModel::closeOverlay,
            )
        }

        if (chosen.isEmpty()) {
            item {
                CatCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "还没有选择应用",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "从已安装应用里勾选，可以一次选多个。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        CatPrimaryButton(
                            text = "选择应用",
                            onClick = viewModel::openAppPicker,
                            icon = Icons.Rounded.Add,
                            modifier = Modifier.padding(top = 12.dp),
                            loading = importState.installedLoading,
                        )
                    }
                }
            }
        } else {
            item {
                CatCard {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "已选 ${chosen.size} 个应用",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            CatTextButton(text = "重新选择", onClick = viewModel::openAppPicker)
                        }
                        chosen.take(6).forEach { app ->
                            ChosenAppRow(
                                app = app,
                                inLibrary = app.packageName in alreadyInLibrary,
                                onRemove = { viewModel.removeSelected(app.packageName) },
                            )
                        }
                        if (chosen.size > 6) {
                            Text(
                                text = "另有 ${chosen.size - 6} 个",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (!importState.matching && matched.isEmpty()) {
                            CatSecondaryButton(
                                text = "重新匹配",
                                onClick = viewModel::startAutoMatch,
                                modifier = Modifier.padding(top = 10.dp),
                            )
                        }
                    }
                }
            }
        }

        if (importState.matching) {
            item { CatBanner(text = "正在匹配 GitHub 仓库 ${importState.matchProgress}") }
        }

        val importError = importState.error
        if (importError != null) {
            item { CatBanner(text = importError, tone = CatBannerTone.Error) }
        }

        if (matched.isNotEmpty()) {
            item {
                Text(
                    text = "匹配结果",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            items(items = matched, key = { it.packageName }) { item ->
                MatchRow(
                    item = item,
                    checked = item.packageName in importState.selectedMatches,
                    inLibrary = item.packageName in alreadyInLibrary,
                    onToggle = { viewModel.toggleMatch(item.packageName) },
                    onChoose = { index -> viewModel.setMatchCandidate(item.packageName, index) },
                    onRemove = { viewModel.removeMatch(item.packageName) },
                )
            }

            item {
                CatCard {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "待导入 $pickCount 个",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (importState.importing) {
                                    "正在导入 ${importState.importProgress}"
                                } else {
                                    "已入库的条目默认跳过"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        CatPrimaryButton(
                            text = "导入",
                            onClick = viewModel::confirmImport,
                            enabled = pickCount > 0,
                            loading = importState.importing,
                        )
                    }
                }
            }
        }

        val report = importState.report
        if (report != null) {
            item {
                CatCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "导入完成",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "新增 ${report.imported} · 跳过 ${report.skipped} · 失败 ${report.failed}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        report.details.take(5).forEach { line ->
                            Text(
                                text = "· $line",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            modifier = Modifier.padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CatPrimaryButton(text = "完成", onClick = viewModel::closeOverlay)
                            CatTextButton(text = "继续导入", onClick = viewModel::dismissImportReport)
                        }
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "待关联仓库 · ${pending.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "长按删除",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(items = pending, key = { it.packageName }) { app ->
                PendingLinkRow(
                    app = app,
                    onLink = { viewModel.openLink(app.packageName) },
                    onLongClick = { pendingDelete = app },
                )
            }
        }

        item {
            Text(
                text = "清单",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "导入或导出 .catpack（JSON），按包名合并，重复条目自动跳过。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CatSecondaryButton(
                            text = "导入清单",
                            onClick = { openManifest.launch(arrayOf("*/*")) },
                        )
                        CatSecondaryButton(
                            text = "导出清单",
                            onClick = { createManifest.launch("catstore-library.catpack") },
                            icon = Icons.Rounded.Download,
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        CatConfirmDialog(
            title = "从应用库中移除？",
            message = "将移除「${deleteTarget.displayName}」的跟踪记录。已安装的应用不会被卸载。",
            confirmText = "移除",
            onConfirm = {
                viewModel.removeApp(deleteTarget.packageName)
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

@Composable
private fun ChosenAppRow(
    app: InstalledAppInfo,
    inLibrary: Boolean,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(onClick = {}, onLongClick = onRemove)
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PackageIcon(packageName = app.packageName, label = app.label, size = 32.dp)
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${app.packageName} · ${app.versionName ?: "—"}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (inLibrary) {
            StatusPill(
                text = "已在库",
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Rounded.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun MatchRow(
    item: AutoMatchItem,
    checked: Boolean,
    inLibrary: Boolean,
    onToggle: () -> Unit,
    onChoose: (Int) -> Unit,
    onRemove: () -> Unit,
) {
    var menuOpen by remember(item.packageName) { mutableStateOf(false) }
    val chosen = item.chosenRepo

    CatCard(modifier = Modifier.combinedClickable(onClick = onToggle, onLongClick = onRemove)) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { onToggle() })
                PackageIcon(packageName = item.packageName, label = item.label, size = 32.dp)
                Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = item.packageName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (inLibrary) {
                    StatusPill(
                        text = "已在库",
                        container = MaterialTheme.colorScheme.surfaceVariant,
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    StatusPill(
                        text = "新增",
                        container = MaterialTheme.colorScheme.primaryContainer,
                        content = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            Box(modifier = Modifier.padding(start = 90.dp, top = 2.dp)) {
                CatSecondaryButton(
                    text = chosen?.fullName ?: "未匹配仓库",
                    onClick = { menuOpen = true },
                    icon = Icons.Rounded.Link,
                    compact = true,
                )
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    item.candidates.forEachIndexed { index, repo ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(repo.fullName, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${repo.stars}★ · ${repo.language ?: "未知语言"}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                            onClick = {
                                menuOpen = false
                                onChoose(index)
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("不关联仓库") },
                        onClick = {
                            menuOpen = false
                            onChoose(-1)
                        },
                    )
                }
            }

            if (item.candidates.isEmpty()) {
                Text(
                    text = item.error ?: "没有找到同名仓库，先入库，稍后再补",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 90.dp, top = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun PendingLinkRow(app: TrackedApp, onLink: () -> Unit, onLongClick: () -> Unit) {
    CatCard(modifier = Modifier.combinedClickable(onClick = onLink, onLongClick = onLongClick)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PackageIcon(packageName = app.packageName, label = app.displayName, size = 32.dp)
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(
                    text = app.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = app.packageName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CatSecondaryButton(
                text = "关联",
                onClick = onLink,
                icon = Icons.Rounded.Link,
                compact = true,
            )
        }
    }
}
