package dev.catstore.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.catstore.BuildConfig
import dev.catstore.data.MirrorResolver
import dev.catstore.domain.MirrorSetting
import dev.catstore.ui.StoreUiState
import dev.catstore.ui.StoreViewModel
import dev.catstore.ui.components.CatCard
import dev.catstore.ui.components.CatTopBar
import dev.catstore.ui.components.SectionTitle
import dev.catstore.ui.components.shortDigest

@Composable
fun SettingsScreen(state: StoreUiState, viewModel: StoreViewModel) {
    var addDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MirrorSetting?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            CatTopBar(title = "设置", subtitle = "更新、镜像与签名")
        }

        item { SectionTitle("更新行为") }
        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingSwitchRow(
                        title = "包含预发布版本",
                        body = "检查更新时把 alpha、beta、rc 等 Release 也算进来",
                        checked = state.settings.includePrerelease,
                        onCheckedChange = viewModel::setIncludePrerelease,
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    )
                    SettingSwitchRow(
                        title = "启动时检查更新",
                        body = "打开应用后自动刷新库中应用的 Release 状态",
                        checked = state.settings.autoCheckOnLaunch,
                        onCheckedChange = viewModel::setAutoCheckOnLaunch,
                    )
                }
            }
        }

        item { SectionTitle("下载镜像") }
        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "下载 Release 文件时按顺序尝试已启用的镜像，失败后自动回退直连。" +
                            "打开「代理 GitHub API」的镜像也会用于搜索、Release 等数据请求，同样失败即回退直连。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    if (state.settings.mirrors.isEmpty()) {
                        Text(
                            text = "没有镜像，当前只使用直连。",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    } else {
                        state.settings.mirrors.forEachIndexed { index, mirror ->
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                            )
                            MirrorRow(
                                mirror = mirror,
                                test = state.mirrorTests[mirror.id],
                                canMoveUp = index > 0,
                                canMoveDown = index < state.settings.mirrors.lastIndex,
                                onEnabledChange = { enabled ->
                                    viewModel.setMirrorEnabled(mirror.id, enabled)
                                },
                                onTest = { viewModel.testMirror(mirror) },
                                onApiToggle = { viewModel.setMirrorApi(mirror.id, it) },
                                onEdit = { editing = mirror },
                                onMove = { delta -> viewModel.moveMirror(mirror.id, delta) },
                                onDelete = { viewModel.deleteMirror(mirror.id) },
                            )
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.padding(start = 8.dp)) {
                            Text(
                                text = "直连 GitHub",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "所有镜像失败后的最后回退",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { addDialog = true },
                        modifier = Modifier.padding(top = 14.dp),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("添加镜像", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }

        item { SectionTitle("安装与签名") }
        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "安装未知应用",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (state.installPermission) "已允许" else "未允许，安装前需要授权",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (state.installPermission) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.error
                                },
                            )
                        }
                        TextButton(
                            onClick = {
                                if (state.installPermission) {
                                    viewModel.onResume()
                                } else {
                                    viewModel.openInstallPermissionSettings()
                                }
                            },
                        ) {
                            Text(if (state.installPermission) "刷新状态" else "去授权")
                        }
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                    )

                    Text(
                        text = "应用签名 SHA-256",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = state.appSignature ?: "读取失败",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Text(
                        text = "Cat Store 的 debug 与 release 构建共用同一 keystore。更换签名会导致所有已安装用户无法覆盖升级。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                }
            }
        }

        item { SectionTitle("数据") }
        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "导入清单会合并到现有库，重复包名会跳过；导入 APK 或已安装应用时可选择关联的仓库。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = viewModel::openImport,
                        modifier = Modifier.padding(top = 12.dp),
                    ) {
                        Text("导入 / 导出")
                    }
                }
            }
        }

        item { SectionTitle("关于") }
        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cat Store ${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "版本检查、第三方库与开源许可",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(onClick = viewModel::openAbout) {
                            Text("查看")
                        }
                    }
                    if (state.pendingLinks.isNotEmpty()) {
                        Text(
                            text = "${state.pendingLinks.size} 个应用还没有关联仓库，关联后才能检查更新。",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
    }

    if (addDialog || editing != null) {
        MirrorDialog(
            initial = editing,
            onDismiss = {
                addDialog = false
                editing = null
            },
            onSave = { id, name, template, apiEnabled ->
                viewModel.saveMirror(id, name, template, apiEnabled)
                addDialog = false
                editing = null
            },
        )
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    body: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun MirrorRow(
    mirror: MirrorSetting,
    test: dev.catstore.domain.MirrorTestResult?,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onTest: () -> Unit,
    onApiToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = mirror.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = mirror.template,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (mirror.apiEnabled) {
                Text(
                    text = "同时代理 GitHub API",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            if (test != null) {
                Text(
                    text = test.message,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (test.ok) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }

        IconButton(onClick = onTest) {
            Icon(
                imageVector = Icons.Rounded.Speed,
                contentDescription = "测试镜像",
                modifier = Modifier.size(19.dp),
            )
        }
        Switch(checked = mirror.enabled, onCheckedChange = onEnabledChange)
        IconButton(onClick = { menuOpen = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = "更多")
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("编辑") },
                onClick = {
                    menuOpen = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text(if (mirror.apiEnabled) "不代理 GitHub API" else "代理 GitHub API") },
                onClick = {
                    menuOpen = false
                    onApiToggle(!mirror.apiEnabled)
                },
            )
            DropdownMenuItem(
                text = { Text("上移") },
                enabled = canMoveUp,
                onClick = {
                    menuOpen = false
                    onMove(-1)
                },
            )
            DropdownMenuItem(
                text = { Text("下移") },
                enabled = canMoveDown,
                onClick = {
                    menuOpen = false
                    onMove(1)
                },
            )
            DropdownMenuItem(
                text = { Text("删除") },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

@Composable
private fun MirrorDialog(
    initial: MirrorSetting?,
    onDismiss: () -> Unit,
    onSave: (String?, String, String, Boolean) -> Unit,
) {
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var template by remember(initial?.id) { mutableStateOf(initial?.template ?: "https://") }
    var apiEnabled by remember(initial?.id) { mutableStateOf(initial?.apiEnabled ?: false) }
    var error by remember(initial?.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "添加镜像" else "编辑镜像") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = template,
                    onValueChange = { template = it },
                    label = { Text("地址模板") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    supportingText = {
                        Text("使用 {url}，或同时使用 {owner} {repo} {tag} {asset}")
                    },
                    isError = error != null,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "代理 GitHub API",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "搜索与 Release 等数据请求也走该镜像，需要 {url} 形式",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = apiEnabled, onCheckedChange = { apiEnabled = it })
                }
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val message = if (apiEnabled) {
                        MirrorResolver.validateApiTemplate(template)
                    } else {
                        MirrorResolver.validateTemplate(template)
                    }
                    if (message != null) {
                        error = message
                    } else {
                        onSave(initial?.id, name, template, apiEnabled)
                    }
                },
            ) {
                Text("保存")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        },
    )
}
