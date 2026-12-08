package dev.catstore.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.catstore.domain.ApkInfo
import dev.catstore.domain.AutoMatchItem
import dev.catstore.domain.InstalledAppInfo
import dev.catstore.domain.TrackedApp
import dev.catstore.ui.ImportMode
import dev.catstore.ui.StoreUiState
import dev.catstore.ui.StoreViewModel
import dev.catstore.ui.components.CatCard
import dev.catstore.ui.components.StatusPill
import dev.catstore.ui.components.shortDigest
import dev.catstore.ui.filteredInstalled

@Composable
fun ImportScreen(state: StoreUiState, viewModel: StoreViewModel) {
    BackHandler { viewModel.closeOverlay() }

    val importState = state.importState
    val openApks = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) viewModel.pickApks(uris)
    }
    val openManifest = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(viewModel::importLibrary)
    }
    val createManifest = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(viewModel::exportLibrary)
    }

    val installed = importState.filteredInstalled()
    val pending = state.pendingLinks
    val chosenCount = importState.selected.size + importState.stagedApks.size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = viewModel::closeOverlay) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                }
                Column {
                    Text(
                        text = "导入应用",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "选择应用，之后统一补仓库",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = importState.mode == ImportMode.Auto,
                    onClick = { viewModel.setImportMode(ImportMode.Auto) },
                    label = { Text("按名称自动匹配") },
                )
                FilterChip(
                    selected = importState.mode == ImportMode.Manual,
                    onClick = { viewModel.setImportMode(ImportMode.Manual) },
                    label = { Text("手动多选") },
                )
            }
        }

        item {
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = if (importState.mode == ImportMode.Auto) {
                        "勾选应用后按名称在 GitHub 检索，匹配不到的会先入库，之后逐个补仓库。"
                    } else {
                        "直接多选 APK 或已安装应用入库，不检索仓库；导入后逐个补仓库。"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepHeader(number = "1", title = "选择应用")
                Box(modifier = Modifier.weight(1f))
                TextButton(onClick = viewModel::selectVisibleInstalled) {
                    Text("全选 / 取消")
                }
            }
        }

        item {
            OutlinedTextField(
                value = importState.filter,
                onValueChange = viewModel::setImportFilter,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (importState.filter.isNotEmpty()) {
                        IconButton(onClick = { viewModel.setImportFilter("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清空", modifier = Modifier.size(17.dp))
                        }
                    }
                },
            )
        }

        if (importState.mode == ImportMode.Manual) {
            item {
                OutlinedButton(
                    onClick = { openApks.launch(arrayOf("*/*")) },
                    enabled = !importState.staging,
                ) {
                    if (importState.staging) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text("正在读取", modifier = Modifier.padding(start = 6.dp))
                    } else {
                        Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("选择 APK 文件（可多选）", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }

        if (importState.installedLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }
        }

        items(items = installed, key = { it.packageName }) { app ->
            InstalledRow(
                app = app,
                checked = app.packageName in importState.selected,
                onToggle = { viewModel.toggleImported(app.packageName) },
            )
        }

        if (!importState.installedLoading && installed.isEmpty()) {
            item {
                Text(
                    text = "没有匹配的已安装应用。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (importState.stagedApks.isNotEmpty()) {
            item { SectionLabel("已选 APK") }
            items(items = importState.stagedApks, key = { it.packageName }) { apk ->
                StagedApkRow(apk = apk, onRemove = { viewModel.removeStagedApk(apk.packageName) })
            }
        }

        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (importState.mode == ImportMode.Auto) {
                    Button(
                        onClick = viewModel::startAutoMatch,
                        enabled = chosenCount > 0 && !importState.matching && !importState.importing,
                    ) {
                        if (importState.matching) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Text(
                                text = "检索中 ${importState.matchProgress}",
                                modifier = Modifier.padding(start = 6.dp),
                            )
                        } else {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text("按名称检索（$chosenCount）", modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                } else {
                    Button(
                        onClick = viewModel::confirmImport,
                        enabled = chosenCount > 0 && !importState.importing && !importState.staging,
                    ) {
                        if (importState.importing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Text("直接导入（$chosenCount）")
                        }
                    }
                }
                if (chosenCount > 0) {
                    TextButton(onClick = viewModel::clearImportSelection) { Text("清空") }
                }
            }
        }

        val error = importState.error
        if (error != null) {
            item { ErrorSurface(message = error) }
        }

        if (importState.mode == ImportMode.Auto && importState.matches.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StepHeader(number = "2", title = "确认匹配")
                    Box(modifier = Modifier.weight(1f))
                    if (importState.importing) {
                        Text(
                            text = "导入中 ${importState.importProgress}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        TextButton(
                            onClick = viewModel::confirmImport,
                            enabled = importState.selectedMatches.isNotEmpty(),
                        ) {
                            Text("导入所选（${importState.selectedMatches.size}）")
                        }
                    }
                }
            }

            items(items = importState.matches, key = { it.packageName }) { match ->
                MatchRow(
                    item = match,
                    checked = match.packageName in importState.selectedMatches,
                    onToggle = { viewModel.toggleMatch(match.packageName) },
                    onChoose = { index -> viewModel.setMatchCandidate(match.packageName, index) },
                )
            }

            item {
                Text(
                    text = "「不关联仓库」的条目会先入库，可以在这里或应用库里逐个补上。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item { SectionLabel("待关联仓库（${pending.size}）") }

        if (pending.isEmpty()) {
            item {
                Text(
                    text = "所有条目都已关联仓库。",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            items(items = pending, key = { it.packageName }) { app ->
                PendingLinkRow(app = app, onLink = { viewModel.openLink(app.packageName) })
            }
        }

        val report = importState.report
        if (report != null) {
            item {
                CatCard {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "导入结果",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "新增 ${report.imported} · 跳过 ${report.skipped} · 失败 ${report.failed}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        report.details.take(6).forEach { line ->
                            Text(
                                text = "· $line",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row {
                            TextButton(onClick = viewModel::dismissImportReport) { Text("关闭") }
                            if (pending.isNotEmpty()) {
                                TextButton(onClick = viewModel::closeOverlay) { Text("去应用库") }
                            }
                        }
                    }
                }
            }
        }

        item { SectionLabel("清单导入 / 导出") }

        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "清单包含包名、仓库、锁定的文件名与签名摘要。导出文件使用 .catpack 后缀，内容为 JSON。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(onClick = { openManifest.launch(arrayOf("*/*")) }) {
                            Text("导入清单")
                        }
                        OutlinedButton(onClick = { createManifest.launch("catstore-library.catpack") }) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                            Text("导出清单", modifier = Modifier.padding(start = 5.dp))
                        }
                    }
                    Text(
                        text = "当前库中有 ${state.library.size} 个应用",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepHeader(number: String, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
            Box(modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun ErrorSurface(message: String) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
    }
}

@Composable
private fun InstalledRow(app: InstalledAppInfo, checked: Boolean, onToggle: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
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
    }
}

@Composable
private fun StagedApkRow(apk: ApkInfo, onRemove: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = apk.label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${apk.packageName} · ${apk.versionName ?: "—"} · 签名 ${shortDigest(apk.signatureSha256)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, contentDescription = "移除", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MatchRow(
    item: AutoMatchItem,
    checked: Boolean,
    onToggle: () -> Unit,
    onChoose: (Int) -> Unit,
) {
    var menuOpen by remember(item.packageName) { mutableStateOf(false) }
    val chosen = item.chosenRepo
    val error = item.error

    CatCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = { onToggle() })
                Column(modifier = Modifier.weight(1f).padding(start = 2.dp)) {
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
                Box {
                    TextButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                        Text(
                            text = chosen?.fullName ?: "不关联",
                            modifier = Modifier.padding(start = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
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
            }

            if (item.candidates.isEmpty()) {
                Text(
                    text = error ?: "没有找到同名仓库，先入库，稍后手动补仓库",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 42.dp, top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun PendingLinkRow(app: TrackedApp, onLink: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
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
        StatusPill(
            text = "待关联",
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onLink) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(15.dp))
            Text("仓库", modifier = Modifier.padding(start = 2.dp))
        }
    }
}
