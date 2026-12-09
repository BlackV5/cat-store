package com.blackv5.catstore.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.blackv5.catstore.BuildConfig
import com.blackv5.catstore.data.MirrorResolver
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.MirrorTestResult
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatDropdownMenu
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatMenuDivider
import com.blackv5.catstore.ui.components.CatMenuItem
import com.blackv5.catstore.ui.components.CatMenuPill
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.CatTopBar
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch as MiuixSwitch

/**
 * 设置页：更新行为 / 下载镜像 / 安装与签名 / 数据 / 关于。
 *
 * 分组卡片与开关用 Miuix 的 [Card] + [BasicComponent] + [Switch]，跟底部导航同一套手感；
 * 镜像行里的「⋯」换成 [CatDropdownMenu]，带图标、分组，删除项分色。
 *
 * 「代理 GitHub API」以前藏在「⋯」菜单的一个文字项里，看不到当前状态，也不知道什么时候
 * 是关的 —— 现在它是行内一个显式开关，旁边给出状态标签，模板不是 `{url}` 形式时开关禁用
 * 并直接说明原因（这种模板在数据请求上根本没法用）。
 */
@Composable
fun SettingsScreen(state: StoreUiState, viewModel: StoreViewModel) {
    var addDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MirrorSetting?>(null) }

    CatGlassScreen(
        header = { CatTopBar(title = "设置", subtitle = "更新、镜像与签名") },
        bottomPadding = 150.dp,
    ) {
        item { SettingsSectionTitle("更新行为") }
        item {
            SettingsCard {
                SettingsSwitchRow(
                    title = "包含预发布版本",
                    summary = "检查更新时把 alpha、beta、rc 等 Release 也算进来",
                    checked = state.settings.includePrerelease,
                    onCheckedChange = viewModel::setIncludePrerelease,
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "启动时检查更新",
                    summary = "打开应用后自动刷新库中应用的 Release 状态",
                    checked = state.settings.autoCheckOnLaunch,
                    onCheckedChange = viewModel::setAutoCheckOnLaunch,
                )
            }
        }

        item { SettingsSectionTitle("下载镜像") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "按顺序尝试已启用的镜像",
                    summary = "全部失败后回退直连 GitHub",
                    endActions = {
                        CatMenuPill(text = "${state.settings.mirrors.count { it.enabled }} 个启用")
                    },
                )

                if (state.settings.mirrors.isEmpty()) {
                    SettingsDivider()
                    BasicComponent(
                        title = "没有镜像",
                        summary = "当前只使用直连",
                    )
                } else {
                    state.settings.mirrors.forEachIndexed { index, mirror ->
                        SettingsDivider()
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

                SettingsDivider()
                BasicComponent(
                    title = "直连 GitHub",
                    summary = "所有镜像失败后的最后回退，始终可用",
                    startAction = {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
        }
        item {
            CatSecondaryButton(
                text = "自定义镜像",
                onClick = { addDialog = true },
                icon = Icons.Rounded.Add,
            )
        }

        item { SettingsSectionTitle("安装与签名") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "安装未知应用",
                    summary = if (state.installPermission) "已允许" else "未允许，安装前需要授权",
                    endActions = {
                        CatSecondaryButton(
                            text = if (state.installPermission) "刷新状态" else "去授权",
                            onClick = {
                                if (state.installPermission) {
                                    viewModel.onResume()
                                } else {
                                    viewModel.openInstallPermissionSettings()
                                }
                            },
                            compact = true,
                        )
                    },
                )
                SettingsDivider()
                BasicComponent(
                    title = "应用签名 SHA-256",
                    summary = state.appSignature ?: "读取失败",
                )
                SettingsDivider()
                BasicComponent(
                    title = "签名一致才能覆盖升级",
                    summary = "更换签名会导致所有已安装用户无法覆盖升级",
                )
            }
        }

        item { SettingsSectionTitle("数据") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "导入 / 导出清单",
                    summary = "清单按包名合并，重复条目自动跳过",
                    endActions = {
                        CatSecondaryButton(
                            text = "打开",
                            onClick = viewModel::openImport,
                            compact = true,
                        )
                    },
                )
            }
        }

        item { SettingsSectionTitle("关于") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "Cat Store ${BuildConfig.VERSION_NAME}",
                    summary = "版本检查与开源许可",
                    onClick = viewModel::openAbout,
                    endActions = {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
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

/** Miuix 的分组卡片：圆角 + surface 底色，外圈补一条淡边跟 CatCard 对齐观感。 */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                shape,
            ),
        cornerRadius = 22.dp,
    ) {
        content()
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    SmallTitle(
        text = text,
        insideMargin = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
    )
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
    )
}

/** 一行开关：整行可点，右侧是 Miuix 开关，避免只有开关本身能点。 */
@Composable
private fun SettingsSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
) {
    BasicComponent(
        title = title,
        summary = summary,
        enabled = enabled,
        onClick = { if (enabled) onCheckedChange(!checked) },
        endActions = {
            MiuixSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
    )
}

/**
 * 单个镜像：标题/模板 + 测试结果 + 启用开关 + 「⋯」菜单，底部一行是 API 代理开关。
 *
 * 菜单原来的问题：五个纯文字项平铺，「删除」和「编辑」完全同色，容易误触。现在按
 * 「编辑 / 排序」分组，删除单独隔开并标红，API 状态用标签直接给出来。
 */
@Composable
private fun MirrorRow(
    mirror: MirrorSetting,
    test: MirrorTestResult?,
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
    val apiCapable = mirror.template.contains("{url}")

    Column {
        BasicComponent(
            title = mirror.name.ifBlank { "未命名镜像" },
            summary = mirror.template,
            endActions = {
                IconButton(onClick = onTest) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = "测试镜像",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp),
                    )
                }
                MiuixSwitch(checked = mirror.enabled, onCheckedChange = onEnabledChange)
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "更多操作",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            bottomAction = {
                Column(modifier = Modifier.padding(bottom = 2.dp)) {
                    if (mirror.apiEnabled || test != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (mirror.apiEnabled) {
                                CatMenuPill("数据镜像 · API")
                            }
                            if (test != null) {
                                CatMenuPill(
                                    text = test.message,
                                    color = if (test.ok) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cloud,
                            contentDescription = null,
                            tint = if (apiCapable) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            },
                            modifier = Modifier.size(16.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "代理 GitHub API",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (apiCapable) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                },
                            )
                            Text(
                                text = if (apiCapable) {
                                    "搜索与 Release 请求也走此镜像"
                                } else {
                                    "此模板不含 {url}，无法代理 API"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        MiuixSwitch(
                            checked = mirror.apiEnabled,
                            onCheckedChange = onApiToggle,
                            enabled = apiCapable,
                        )
                    }
                }
            },
        )

        CatDropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            title = mirror.name.ifBlank { "未命名镜像" },
            subtitle = if (mirror.enabled) "已启用" else "已停用",
        ) {
            CatMenuItem(
                text = "编辑镜像",
                icon = Icons.Rounded.Edit,
                onClick = {
                    menuOpen = false
                    onEdit()
                },
            )
            CatMenuItem(
                text = "测试连接",
                icon = Icons.Rounded.Speed,
                onClick = {
                    menuOpen = false
                    onTest()
                },
                trailing = {
                    if (test != null) {
                        CatMenuPill(
                            text = if (test.ok) "通" else "失败",
                            color = if (test.ok) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                },
            )
            CatMenuItem(
                text = "代理 GitHub API",
                icon = Icons.Rounded.Cloud,
                enabled = apiCapable,
                onClick = {
                    menuOpen = false
                    onApiToggle(!mirror.apiEnabled)
                },
                trailing = {
                    CatMenuPill(
                        text = when {
                            !apiCapable -> "需 {url}"
                            mirror.apiEnabled -> "已开"
                            else -> "关闭"
                        },
                        color = if (mirror.apiEnabled && apiCapable) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
            )
            CatMenuDivider()
            CatMenuItem(
                text = "上移",
                icon = Icons.Rounded.ArrowUpward,
                enabled = canMoveUp,
                onClick = {
                    menuOpen = false
                    onMove(-1)
                },
            )
            CatMenuItem(
                text = "下移",
                icon = Icons.Rounded.ArrowDownward,
                enabled = canMoveDown,
                onClick = {
                    menuOpen = false
                    onMove(1)
                },
            )
            CatMenuDivider()
            CatMenuItem(
                text = "删除镜像",
                icon = Icons.Rounded.Delete,
                danger = true,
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
    val apiCapable = template.contains("{url}")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "自定义镜像" else "编辑镜像") },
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
                            text = if (apiCapable) {
                                "搜索与 Release 等数据请求也走该镜像"
                            } else {
                                "需要 {url} 形式才能代理 API"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    MiuixSwitch(
                        checked = apiEnabled && apiCapable,
                        onCheckedChange = { apiEnabled = it },
                        enabled = apiCapable,
                    )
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
            CatPrimaryButton(
                text = "保存",
                onClick = {
                    val message = if (apiEnabled) {
                        MirrorResolver.validateApiTemplate(template)
                    } else {
                        MirrorResolver.validateTemplate(template)
                    }
                    if (message != null) {
                        error = message
                    } else {
                        onSave(initial?.id, name, template, apiEnabled && apiCapable)
                    }
                },
            )
        },
        dismissButton = {
            CatTextButton(text = "取消", onClick = onDismiss)
        },
    )
}
