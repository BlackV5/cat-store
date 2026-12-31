package com.blackv5.catstore.ui.screens

import com.blackv5.catstore.ui.theme.CatShape

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.DragHandle
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.blackv5.catstore.BuildConfig
import com.blackv5.catstore.data.MirrorResolver
import com.blackv5.catstore.domain.MAX_DOWNLOAD_CONCURRENCY
import com.blackv5.catstore.domain.MIN_DOWNLOAD_CONCURRENCY
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.MirrorTestResult
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatChevron
import com.blackv5.catstore.ui.components.CatDivider
import com.blackv5.catstore.ui.components.CatDropdownMenu
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatGroup
import com.blackv5.catstore.ui.components.CatListRow
import com.blackv5.catstore.ui.components.CatMenuDivider
import com.blackv5.catstore.ui.components.CatMenuItem
import com.blackv5.catstore.ui.components.CatMenuPill
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatSectionHeader
import com.blackv5.catstore.ui.components.CatSettingBadge
import com.blackv5.catstore.ui.components.CatStoreIcon
import com.blackv5.catstore.ui.components.CatSwitch
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.CatTextField
import com.blackv5.catstore.ui.components.CatTopBar
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import com.blackv5.catstore.ui.theme.isCatDark
import kotlin.math.abs

/**
 * 设置页：更新行为 / 主题入口 / 下载镜像 / 权限 / 故障诊断 / 关于。
 *
 * 版式对齐 prism_ui 的 grouped list：分组标题 headline 17/22（600，次要色）+ 35dp 组距，
 * 分组是 26dp 连续圆角卡片，行内是「标题 + 副标题 + 右侧值 / 开关 / 箭头」。
 * 外观、深色风格、主题色、色彩风格、导航栏与材质全部收进「主题」入口（[ThemeScreen]）。
 */
@Composable
fun SettingsScreen(state: StoreUiState, viewModel: StoreViewModel) {
    var addDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MirrorSetting?>(null) }
    var concurrencyDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current

    CatGlassScreen(
        header = { CatTopBar(title = "设置") },
        bottomPadding = 150.dp,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { CatSectionHeader("更新行为") }
        item {
            CatGroup {
                SettingsSwitchRow(
                    title = "包含预发布版本",
                    checked = state.settings.includePrerelease,
                    onCheckedChange = viewModel::setIncludePrerelease,
                )
                CatDivider()
                SettingsSwitchRow(
                    title = "启动时检查更新",
                    checked = state.settings.autoCheckOnLaunch,
                    onCheckedChange = viewModel::setAutoCheckOnLaunch,
                )
                CatDivider()
                CatListRow(
                    title = "下载并发数",
                    summary = "全部更新时同时下载的应用数量（$MIN_DOWNLOAD_CONCURRENCY–$MAX_DOWNLOAD_CONCURRENCY）",
                    trailing = {
                        CatMenuPill(
                            text = "${state.settings.downloadConcurrency} 个",
                            expandable = true,
                        )
                    },
                    onClick = { concurrencyDialog = true },
                )
            }
        }

        item { CatSectionHeader("外观") }
        item {
            // 主题相关设置全部收进「主题」入口（prism_ui / FlClash 主题页），这里只留一行入口。
            CatGroup {
                CatListRow(
                    title = "主题",
                    leading = { CatSettingBadge(Icons.Outlined.Palette) },
                    chevron = true,
                    onClick = viewModel::openTheme,
                )
            }
        }

        item { CatSectionHeader("下载镜像") }
        item {
            CatGroup {
                CatListRow(
                    title = "镜像顺序",
                    trailing = {
                        CatMenuPill(text = "${state.settings.mirrors.count { it.enabled }} 个启用")
                    },
                )

                if (state.settings.mirrors.isEmpty()) {
                    CatDivider()
                    CatListRow(title = "没有镜像")
                } else {
                    val mirrors = state.settings.mirrors
                    var draggingId by remember { mutableStateOf<String?>(null) }
                    var dragOffset by remember { mutableFloatStateOf(0f) }
                    val rowHeights = remember { mutableStateMapOf<String, Int>() }

                    mirrors.forEach { mirror ->
                        key(mirror.id) {
                            CatDivider()
                            MirrorRow(
                                mirror = mirror,
                                test = state.mirrorTests[mirror.id],
                                dragging = draggingId == mirror.id,
                                dragOffset = if (draggingId == mirror.id) dragOffset else 0f,
                                onMeasured = { rowHeights[mirror.id] = it },
                                onDragStart = {
                                    draggingId = mirror.id
                                    dragOffset = 0f
                                },
                                onDrag = { delta ->
                                    if (draggingId == mirror.id) {
                                        dragOffset += delta
                                        val index = mirrors.indexOfFirst { it.id == mirror.id }
                                        val neighbourDelta = if (dragOffset > 0f) 1 else if (dragOffset < 0f) -1 else 0
                                        val neighbour = mirrors.getOrNull(index + neighbourDelta)
                                        val height = neighbour?.let { rowHeights[it.id] } ?: 0
                                        if (index < 0 || neighbour == null || height <= 0) {
                                            dragOffset = 0f
                                        } else if (abs(dragOffset) > height * CatDragSwapRatio) {
                                            viewModel.moveMirror(mirror.id, neighbourDelta)
                                            dragOffset -= height * neighbourDelta
                                        }
                                    }
                                },
                                onDragEnd = {
                                    draggingId = null
                                    dragOffset = 0f
                                },
                                onEnabledChange = { enabled ->
                                    viewModel.setMirrorEnabled(mirror.id, enabled)
                                },
                                onTest = { viewModel.testMirror(mirror) },
                                onApiToggle = { viewModel.setMirrorApi(mirror.id, it) },
                                onEdit = { editing = mirror },
                                onDelete = { viewModel.deleteMirror(mirror.id) },
                            )
                        }
                    }
                }

                CatDivider()
                CatListRow(
                    title = "直连 GitHub",
                    leading = {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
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
                icon = Icons.Outlined.Add,
                modifier = Modifier.padding(top = 2.dp),
            )
        }

        item { CatSectionHeader("权限") }
        item {
            CatGroup {
                PermissionRow(
                    title = "安装应用",
                    granted = state.installPermission,
                    onClick = if (state.installPermission) {
                        viewModel::onResume
                    } else {
                        { viewModel.openInstallPermissionSettings() }
                    },
                )
                CatDivider()
                PermissionRow(title = "读取应用", granted = true)
                CatDivider()
                PermissionRow(title = "网络访问", granted = true)
            }
        }

        item { CatSectionHeader("故障诊断") }
        item {
            CatGroup {
                CatListRow(
                    title = "故障日志",
                    onClick = viewModel::openDiagnostics,
                    chevron = true,
                )
                CatDivider()
                SignatureRow(
                    signature = state.appSignature,
                    onCopy = { text ->
                        context.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Cat Store 签名", text))
                        viewModel.notify("签名已复制")
                    },
                )
            }
        }

        item { CatSectionHeader("关于") }
        item {
            CatGroup {
                CatListRow(
                    title = "Cat Store ${BuildConfig.VERSION_NAME}",
                    onClick = viewModel::openAbout,
                    leading = { CatStoreIcon(size = 36.dp) },
                    chevron = true,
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

    if (concurrencyDialog) {
        ConcurrencyDialog(
            current = state.settings.downloadConcurrency,
            onDismiss = { concurrencyDialog = false },
            onSelect = { value ->
                viewModel.setDownloadConcurrency(value)
                concurrencyDialog = false
            },
        )
    }
}

@Composable
private fun ConcurrencyDialog(
    current: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    var selected by remember(current) { mutableIntStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CatShape.alert,
        containerColor = catFloatingBarColor(),
        title = {
            Text(
                text = "下载并发数",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column {
                Text(
                    text = "同时下载的应用数量，超过这个数量的应用会排队等待；安装仍然按系统确认一个个进行。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (value in MIN_DOWNLOAD_CONCURRENCY..MAX_DOWNLOAD_CONCURRENCY) {
                        val active = value == selected
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(CatShape.pill)
                                .background(
                                    if (active) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
                                    },
                                )
                                .clickable { selected = value },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = value.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            CatPrimaryButton(
                text = "确定",
                onClick = { onSelect(selected) },
            )
        },
        dismissButton = {
            CatTextButton(text = "取消", onClick = onDismiss)
        },
    )
}

/** 拖动换位的阈值：位移超过相邻行高度的这个比例就换位。 */
private const val CatDragSwapRatio = 0.6f

/** 一行开关：整行可点，右侧是 FlClash 风格开关。 */
@Composable
private fun SettingsSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    enabled: Boolean = true,
) {
    CatListRow(
        title = title,
        summary = summary,
        enabled = enabled,
        onClick = { if (enabled) onCheckedChange(!checked) },
        trailing = {
            CatSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
            )
        },
    )
}

/** 一行「权限 + 当前状态」：普通权限没有授权入口，用状态标签说明就够。 */
@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onClick: (() -> Unit)? = null,
) {
    CatListRow(
        title = title,
        enabled = onClick != null || true,
        onClick = onClick,
        trailing = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                StatusPill(
                    text = if (granted) "已允许" else "未授权",
                    container = if (granted) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    content = if (granted) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                )
                // 箭头只在「点了会跳去授权」时出现；已允许的行点了只是刷新状态。
                if (onClick != null && !granted) CatChevron()
            }
        },
    )
}

/** 应用签名整串显示：SHA-256 是 64 位十六进制，截断成「前 20 位…」等于没给。点一下复制。 */
@Composable
private fun SignatureRow(signature: String?, onCopy: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = signature != null) { signature?.let(onCopy) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "应用签名",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (signature != null) {
                Text(
                    text = "点击复制",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Text(
            text = signature ?: "读取失败",
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * 单个镜像：☰ 拖动手柄 + 名称（开了 API 代理时名称后面跟一枚小标签）+ 模板 + 右侧开关。
 * 测试、编辑、API 开关、删除都收进长按菜单。
 */
@Composable
private fun MirrorRow(
    mirror: MirrorSetting,
    test: MirrorTestResult?,
    dragging: Boolean,
    dragOffset: Float,
    onMeasured: (Int) -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onTest: () -> Unit,
    onApiToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val apiCapable = mirror.template.contains("{url}")
    val haptic = LocalHapticFeedback.current
    val dragStartLatest by rememberUpdatedState(onDragStart)
    val dragLatest by rememberUpdatedState(onDrag)
    val dragEndLatest by rememberUpdatedState(onDragEnd)
    val enabledLatest by rememberUpdatedState(onEnabledChange)

    Box(
        modifier = Modifier
            .zIndex(if (dragging) 1f else 0f)
            .graphicsLayer { translationY = dragOffset }
            .onGloballyPositioned { onMeasured(it.size.height) },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {},
                    onLongClick = { menuOpen = true },
                    onLongClickLabel = "镜像设置",
                )
                .padding(start = 4.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.DragHandle,
                contentDescription = "长按拖动排序",
                tint = if (dragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                },
                modifier = Modifier
                    .size(24.dp)
                    .pointerInput(mirror.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val longPress = awaitLongPressOrCancellation(down.id)
                            if (longPress != null) {
                                longPress.consume()
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                dragStartLatest()
                                drag(longPress.id) { change ->
                                    val dy = change.position.y - change.previousPosition.y
                                    change.consume()
                                    dragLatest(dy)
                                }
                                dragEndLatest()
                            }
                        }
                    }
                    .padding(horizontal = 4.dp),
            )
            Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = mirror.name.ifBlank { "未命名镜像" },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (mirror.apiEnabled) {
                        Box(modifier = Modifier.padding(start = 6.dp)) {
                            CatMenuPill(text = "API")
                        }
                    }
                }
                Text(
                    text = mirror.template,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
                if (test != null) {
                    Text(
                        text = test.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (test.ok) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            CatSwitch(checked = mirror.enabled, onCheckedChange = { enabledLatest(it) })
        }

        CatDropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            title = mirror.name.ifBlank { "未命名镜像" },
            subtitle = if (mirror.enabled) "已启用" else "已停用",
        ) {
            CatMenuItem(
                text = "编辑镜像",
                icon = Icons.Outlined.Edit,
                onClick = {
                    onEdit()
                },
            )
            CatMenuItem(
                text = "测试连接",
                icon = Icons.Outlined.Speed,
                onClick = {
                    onTest()
                },
                trailing = {
                    if (test != null) {
                        CatMenuPill(
                            text = if (test.ok) "通" else "失败",
                            color = if (test.ok) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            },
                        )
                    }
                },
            )
            CatMenuItem(
                text = "代理 GitHub API",
                icon = Icons.Outlined.Cloud,
                enabled = apiCapable,
                onClick = {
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
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                },
            )
            CatMenuDivider()
            CatMenuItem(
                text = "删除镜像",
                icon = Icons.Outlined.Delete,
                danger = true,
                onClick = {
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
        shape = CatShape.alert,
        containerColor = catFloatingBarColor(),
        title = {
            Text(
                text = if (initial == null) "自定义镜像" else "编辑镜像",
                style = MaterialTheme.typography.titleMedium,
            )
        },
        text = {
            Column {
                CatTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "名称",
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CatTextField(
                    value = template,
                    onValueChange = { template = it },
                    label = "地址模板",
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    supportingText = "{url} {owner} {repo} {tag} {asset}",
                    isError = error != null,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "代理 GitHub API",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (!apiCapable) {
                            Text(
                                text = "需含 {url}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    CatSwitch(
                        checked = apiEnabled && apiCapable,
                        onCheckedChange = { apiEnabled = it },
                        enabled = apiCapable,
                    )
                }
                if (error != null) {
                    Text(
                        text = error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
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
