package com.blackv5.catstore.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.CheckboxDefaults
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
import com.blackv5.catstore.domain.ImportReport
import com.blackv5.catstore.domain.InstalledAppInfo
import com.blackv5.catstore.domain.TrackedApp
import com.blackv5.catstore.ui.ImportUiState
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatBanner
import com.blackv5.catstore.ui.components.CatBannerTone
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatConfirmDialog
import com.blackv5.catstore.ui.components.CatDropdownMenu
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatMenuItem
import com.blackv5.catstore.ui.components.CatMenuDivider
import com.blackv5.catstore.ui.components.CatMenuPill
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatSwitch
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.PackageIcon
import com.blackv5.catstore.ui.components.PendingLinkRow
import com.blackv5.catstore.ui.components.PendingSelectionBar
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.theme.catBlockColor

/**
 * 导入是一条单线流程：选应用 → 自动匹配 → 自动入库 → 看结果。
 *
 * 以前「匹配结果」是一张需要用户再确认一次的清单，可点开每一项换仓库、取消勾选，
 * 但绝大多数情况下默认候选就是对的，那一步只是让流程看起来可控，实际只是多一次点击。
 * 现在默认匹配完直接入库，把「逐条确认」降级成页面底部的一个开关：
 * 需要挑剔的时候再打开它，结果列表才会出现。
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
    val report = importState.report
    val alreadyInLibrary = remember(state.library) { state.library.map { it.packageName }.toSet() }
    val pickCount = importState.selectedMatches.size
    var pendingDelete by remember { mutableStateOf<TrackedApp?>(null) }

    CatGlassScreen(
        header = {
            CatOverlayHeader(
                title = "导入应用",
                subtitle = "选好应用后自动匹配并入库",
                onBack = viewModel::closeOverlay,
            )
        },
        bottomPadding = 40.dp,
    ) {
        when {
            importState.running -> item { ImportProgressCard(importState, viewModel) }

            report != null -> item {
                ImportReportCard(
                    report = report,
                    onDone = viewModel::closeOverlay,
                    onContinue = viewModel::dismissImportReport,
                )
            }

            else -> item {
                ImportStartCard(
                    importState = importState,
                    chosen = chosen,
                    inLibrary = alreadyInLibrary,
                    onPick = viewModel::openAppPicker,
                    onRemove = { viewModel.removeSelected(it) },
                    onRematch = viewModel::startAutoMatch,
                    onToggleAuto = viewModel::setAutoImport,
                )
            }
        }

        val importError = importState.error
        if (importError != null) {
            item { CatBanner(text = importError, tone = CatBannerTone.Error) }
        }

        // 关掉自动导入时才会走到这里：匹配结果 + 全量导入按钮。
        if (!importState.running && matched.isNotEmpty()) {
            val undecided = matched.count { it.needsChoice }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "匹配结果 · ${matched.size}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    CatTextButton(
                        text = if (pickCount > 0) "全不选" else "全选",
                        onClick = viewModel::toggleAllMatches,
                    )
                }
            }

            // 同名仓库不替用户猜：这几条没选定前不会入库，也没被勾上。
            if (undecided > 0) {
                item {
                    CatBanner(
                        text = "$undecided 个应用匹配到多个同名仓库，选择后才会入库",
                        tone = CatBannerTone.Warning,
                    )
                }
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

            if (pickCount > 0) {
                item {
                    CatCard {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "确认导入 $pickCount 个",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "已入库的条目默认跳过",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            CatPrimaryButton(
                                text = "导入",
                                onClick = viewModel::confirmImport,
                                enabled = pickCount > 0,
                            )
                        }
                    }
                }
            }
        }

        if (pending.isNotEmpty()) {
            val selectMode = state.pendingSelectMode
            val picked = state.pendingSelection.count { pkg -> pending.any { it.packageName == pkg } }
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
                    CatTextButton(
                        text = if (selectMode) "完成" else "选择",
                        onClick = if (selectMode) viewModel::exitPendingSelect else viewModel::startPendingSelect,
                    )
                }
            }
            if (selectMode) {
                item {
                    PendingSelectionBar(
                        selectedCount = picked,
                        total = pending.size,
                        allSelected = picked == pending.size,
                        onToggleAll = viewModel::selectAllPending,
                        onDelete = viewModel::deleteSelectedPending,
                    )
                }
            }
            items(items = pending, key = { it.packageName }) { app ->
                PendingLinkRow(
                    app = app,
                    selectMode = selectMode,
                    selected = app.packageName in state.pendingSelection,
                    onToggle = { viewModel.togglePendingSelected(app.packageName) },
                    onLink = { viewModel.openLink(app.packageName) },
                    onLongClick = { pendingDelete = app },
                )
            }
        }

        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "清单文件",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "导入或导出 .catpack（JSON），按包名合并，重复条目自动跳过。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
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
                            icon = Icons.Outlined.Download,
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

/**
 * 首屏卡片：一个主入口 + 一个开关，不做别的。
 *
 * 开关放在这里是刻意的——它是「要不要多一次确认」的全局偏好，
 * 不属于任何一个应用，藏在设置页里没人找得到。
 */
@Composable
private fun ImportStartCard(
    importState: ImportUiState,
    chosen: List<InstalledAppInfo>,
    inLibrary: Set<String>,
    onPick: () -> Unit,
    onRemove: (String) -> Unit,
    onRematch: () -> Unit,
    onToggleAuto: (Boolean) -> Unit,
) {
    CatCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (chosen.isEmpty()) "从已安装应用开始" else "已选 ${chosen.size} 个应用",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = if (chosen.isEmpty()) {
                    "勾选应用后自动按名称找到 GitHub 仓库，并把当前版本记成基线。" +
                        "找不到仓库的先入库，之后随时可以补上。"
                } else {
                    "确认后会依次匹配仓库并直接入库，不需要再点一次确认。"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )

            chosen.take(5).forEach { app ->
                ChosenAppRow(
                    app = app,
                    inLibrary = app.packageName in inLibrary,
                    onRemove = { onRemove(app.packageName) },
                )
            }
            if (chosen.size > 5) {
                Text(
                    text = "另有 ${chosen.size - 5} 个",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CatPrimaryButton(
                    text = if (chosen.isEmpty()) "选择应用" else "重新选择",
                    onClick = onPick,
                    icon = Icons.Outlined.Add,
                    loading = importState.installedLoading,
                )
                if (chosen.isNotEmpty()) {
                    CatSecondaryButton(text = "重新匹配", onClick = onRematch)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(
                        text = "匹配后直接入库",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "关掉后先看匹配结果，再决定导入哪些",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CatSwitch(checked = importState.autoImport, onCheckedChange = onToggleAuto)
            }
        }
    }
}

/** 进行中的唯一一张卡：标题说在做什么，数字说做到哪了。 */
@Composable
private fun ImportProgressCard(importState: ImportUiState, viewModel: StoreViewModel) {
    val matching = importState.matching
    val fraction = progressFraction(if (matching) importState.matchProgress else importState.importProgress)
    CatCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (matching) "正在匹配 GitHub 仓库" else "正在入库",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (matching) {
                            "按应用名检索，逐个确认可用的安装包"
                        } else {
                            "写入应用库，已入库的条目会自动跳过"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                Text(
                    text = if (matching) importState.matchProgress else importState.importProgress,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
            }
            Text(
                text = "这期间不用操作，做完会自动停在这里",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 10.dp),
            )
            if (matching) {
                CatTextButton(
                    text = "停止",
                    onClick = viewModel::cancelAutoMatch,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun ImportReportCard(report: ImportReport, onDone: () -> Unit, onContinue: () -> Unit) {
    CatCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "导入完成",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "已入库 ${report.imported} 个 · 跳过 ${report.skipped} · 失败 ${report.failed}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            if (report.details.isNotEmpty()) {
                Text(
                    text = "这些需要留意：",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                report.details.take(6).forEach { line ->
                    Text(
                        text = "· $line",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (report.details.size > 6) {
                    Text(
                        text = "另有 ${report.details.size - 6} 条，可在故障日志里查看",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier.padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CatPrimaryButton(text = "完成", onClick = onDone)
                CatTextButton(text = "继续导入", onClick = onContinue)
            }
        }
    }
}

/** "3/8" → 0.375；解析不出来返回 null，让调用方退化成不确定进度条。 */
private fun progressFraction(text: String): Float? {
    val parts = text.split('/')
    if (parts.size != 2) return null
    val done = parts[0].trim().toFloatOrNull() ?: return null
    val total = parts[1].trim().toFloatOrNull() ?: return null
    if (total <= 0f) return null
    return (done / total).coerceIn(0f, 1f)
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
                container = catBlockColor(),
                content = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Outlined.Close, contentDescription = "移除", modifier = Modifier.size(16.dp))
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
    val needsChoice = item.needsChoice

    // 待选择时整行点击直接打开候选列表——这时候勾选没有意义，
    // 点一下就在两个同名仓库里二选一，比「先点勾选框发现点不动」顺手。
    CatCard(
        modifier = Modifier.combinedClickable(
            onClick = if (needsChoice) ({ menuOpen = true }) else onToggle,
            onLongClick = onRemove,
        ),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = checked && !needsChoice,
                    onCheckedChange = { onToggle() },
                    enabled = !needsChoice,
                    colors = CheckboxDefaults.colors(
                        checkedColor = MaterialTheme.colorScheme.primary,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                        uncheckedColor = MaterialTheme.colorScheme.outline,
                    ),
                )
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
                when {
                    needsChoice -> StatusPill(
                        text = "需选择",
                        container = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                        content = MaterialTheme.colorScheme.error,
                    )

                    inLibrary -> StatusPill(
                        text = "已在库",
                        container = catBlockColor(),
                        content = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    else -> StatusPill(
                        text = "新增",
                        container = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        content = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Box(modifier = Modifier.padding(start = 90.dp, top = 2.dp)) {
                CatSecondaryButton(
                    text = when {
                        needsChoice -> "选择仓库 · ${item.candidates.size} 个同名"
                        chosen != null -> chosen.fullName
                        item.candidates.isEmpty() -> "未匹配仓库"
                        else -> "不关联仓库"
                    },
                    onClick = { menuOpen = true },
                    icon = Icons.Outlined.Link,
                    compact = true,
                    dropdown = true,
                )
                CatDropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    title = "关联仓库",
                    subtitle = when {
                        item.candidates.isEmpty() -> "无候选"
                        needsChoice -> "${item.candidates.size} 个候选 · 仓库名相同，请选一个"
                        else -> "${item.candidates.size} 个候选"
                    },
                ) {
                    item.candidates.forEachIndexed { index, repo ->
                        CatMenuItem(
                            text = repo.fullName,
                            icon = Icons.Outlined.Link,
                            onClick = {
                                menuOpen = false
                                onChoose(index)
                            },
                            trailing = {
                                CatMenuPill(
                                    text = "${repo.stars}★",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        )
                    }
                    CatMenuDivider()
                    CatMenuItem(
                        text = "不关联仓库",
                        icon = Icons.Outlined.Close,
                        danger = true,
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
            } else if (needsChoice) {
                Text(
                    text = "这些仓库名相同、来自不同账号，选错会跟到别人的版本上",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 90.dp, top = 4.dp),
                )
            } else if (chosen != null) {
                // 同名冲突但星数优势明显时自动选了头部：这一步是判断，不是事实，
                // 必须写出来，否则用户永远不知道系统替他做过选择。
                val sameName = item.candidates.count { it.name.equals(chosen.name, ignoreCase = true) }
                if (sameName > 1) {
                    Text(
                        text = "同名仓库 $sameName 个，已按星数选头部 · 可点上面更换",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 90.dp, top = 4.dp),
                    )
                }
            }
        }
    }
}
