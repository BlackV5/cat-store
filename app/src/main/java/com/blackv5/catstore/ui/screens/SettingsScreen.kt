package com.blackv5.catstore.ui.screens

import android.app.TimePickerDialog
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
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
import com.blackv5.catstore.domain.CatColorStyle
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.domain.FOLLOW_SYSTEM_COLOR
import com.blackv5.catstore.domain.LiquidGlassMode
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.MirrorTestResult
import com.blackv5.catstore.domain.ThemeMode
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAddColorSwatch
import com.blackv5.catstore.ui.components.CatChevron
import com.blackv5.catstore.ui.components.CatChoiceRow
import com.blackv5.catstore.ui.components.CatColorSwatch
import com.blackv5.catstore.ui.components.CatColorSwatchPanel
import com.blackv5.catstore.ui.components.CatMiniScreen
import com.blackv5.catstore.ui.components.rememberSystemAccentColor
import com.blackv5.catstore.ui.components.CatConfirmDialog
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
import com.blackv5.catstore.ui.components.CatStoreIcon
import com.blackv5.catstore.ui.components.CatSwitch
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.CatTextField
import com.blackv5.catstore.ui.components.CatTopBar
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.theme.catCardColor
import com.blackv5.catstore.ui.theme.isCatDark
import com.blackv5.catstore.ui.theme.rememberThemeSeed
import com.blackv5.catstore.ui.theme.formatMinuteOfDay
import kotlin.math.abs

/**
 * 设置页：更新行为 / 外观 / 下载镜像 / 权限 / 故障诊断 / 关于。
 *
 * 版式对齐 FlClash：分组标题（15sp 次要色）+ 26dp 圆角分组卡片，行内是「标题 + 脚注 +
 * 右侧值 / 开关 / 箭头」。外观一组直接照搬 FlClash 主题页（views/theme.dart）：
 * 主题模式 / 深色风格 / 导航栏 / 液态玻璃都用带迷你屏幕预览的候选行（CatChoiceRow），
 * 主题色是一排色点（CatColorSwatchPanel），可以跟随系统、选预设或添加自定义颜色。
 */
@Composable
fun SettingsScreen(state: StoreUiState, viewModel: StoreViewModel) {
    var addDialog by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MirrorSetting?>(null) }
    var colorStyleMenu by remember { mutableStateOf(false) }
    var addColorDialog by remember { mutableStateOf(false) }
    var deletingColor by remember { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val settings = state.settings
    val pickTime: (Int, (Int) -> Unit) -> Unit = { initial, onPicked ->
        TimePickerDialog(
            context,
            { _, hour, minute -> onPicked(hour * 60 + minute) },
            initial / 60,
            initial % 60,
            true,
        ).show()
    }

    CatGlassScreen(
        header = { CatTopBar(title = "设置", subtitle = "更新、外观与镜像") },
        bottomPadding = 150.dp,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { CatSectionHeader("更新行为") }
        item {
            CatGroup {
                SettingsSwitchRow(
                    title = "包含预发布版本",
                    summary = "含 pre / beta / rc",
                    checked = state.settings.includePrerelease,
                    onCheckedChange = viewModel::setIncludePrerelease,
                )
                CatDivider()
                SettingsSwitchRow(
                    title = "启动时检查更新",
                    summary = "打开应用时刷新一次",
                    checked = state.settings.autoCheckOnLaunch,
                    onCheckedChange = viewModel::setAutoCheckOnLaunch,
                )
            }
        }

        item { CatSectionHeader("外观") }
        item {
            // 主题模式：对齐 FlClash PreviewChoiceGroup —— 候选项全部摊开，每行带一枚迷你屏幕预览，
            // 选中项右侧是主色圆勾，不需要再点开菜单才知道有哪些选项。
            val seed = rememberThemeSeed(settings.primaryColor)
            val previewDark = MaterialTheme.colorScheme.isCatDark
            CatGroup {
                ThemeMode.entries.forEachIndexed { index, mode ->
                    if (index > 0) CatDivider()
                    CatChoiceRow(
                        label = themeModeLabel(mode),
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                        leading = {
                            val split = mode == ThemeMode.SYSTEM || mode == ThemeMode.SCHEDULED
                            val dark = when (mode) {
                                ThemeMode.DARK -> true
                                ThemeMode.LIGHT -> false
                                else -> previewDark
                            }
                            if (split) {
                                SplitMiniScreen(
                                    seed = seed,
                                    style = settings.colorStyle,
                                    floating = settings.floatingBottomBar,
                                    glass = settings.liquidGlassMode != LiquidGlassMode.NONE,
                                )
                            } else {
                                CatMiniScreen(
                                    seed = seed,
                                    dark = dark,
                                    style = settings.colorStyle,
                                    floatingBar = settings.floatingBottomBar,
                                    liquidGlass = settings.liquidGlassMode != LiquidGlassMode.NONE,
                                )
                            }
                        },
                    )
                }
                if (settings.themeMode == ThemeMode.SCHEDULED) {
                    CatDivider()
                    CatListRow(
                        title = "深色开始",
                        onClick = { pickTime(settings.darkStartMinute) { viewModel.setNightStart(it) } },
                        trailing = {
                            CatMenuPill(
                                text = formatMinuteOfDay(settings.darkStartMinute),
                                expandable = true,
                            )
                        },
                    )
                    CatDivider()
                    CatListRow(
                        title = "深色结束",
                        onClick = { pickTime(settings.darkEndMinute) { viewModel.setNightEnd(it) } },
                        trailing = {
                            CatMenuPill(
                                text = formatMinuteOfDay(settings.darkEndMinute),
                                expandable = true,
                            )
                        },
                    )
                }
            }
        }

        item { CatSectionHeader("深色风格") }
        item {
            val seed = rememberThemeSeed(settings.primaryColor)
            CatGroup {
                listOf(false to "标准", true to "纯黑").forEachIndexed { index, (pure, label) ->
                    if (index > 0) CatDivider()
                    CatChoiceRow(
                        label = label,
                        selected = (settings.darkStyle == DarkStyle.PURE_BLACK) == pure,
                        onClick = {
                            viewModel.setDarkStyle(if (pure) DarkStyle.PURE_BLACK else DarkStyle.NORMAL)
                        },
                        leading = {
                            CatMiniScreen(
                                seed = seed,
                                dark = true,
                                style = settings.colorStyle,
                                pureBlack = pure,
                                floatingBar = settings.floatingBottomBar,
                                liquidGlass = settings.liquidGlassMode != LiquidGlassMode.NONE,
                            )
                        },
                    )
                }
            }
        }

        item { CatSectionHeader("主题色") }
        item {
            val systemAccent = rememberSystemAccentColor()
            CatColorSwatchPanel {
                CatColorSwatch(
                    color = systemAccent,
                    selected = settings.primaryColor == FOLLOW_SYSTEM_COLOR,
                    onClick = { viewModel.setPrimaryColor(FOLLOW_SYSTEM_COLOR) },
                )
                presetColors.forEach { color ->
                    CatColorSwatch(
                        color = Color(color),
                        selected = settings.primaryColor == color,
                        onClick = { viewModel.setPrimaryColor(color) },
                    )
                }
                settings.customColors.forEach { color ->
                    CatColorSwatch(
                        color = Color(color),
                        selected = settings.primaryColor == color,
                        onClick = { viewModel.setPrimaryColor(color) },
                        onLongClick = { deletingColor = color },
                    )
                }
                CatAddColorSwatch(onClick = { addColorDialog = true })
            }
        }
        item {
            CatGroup {
                MenuRow(
                    title = "色彩风格",
                    summary = "鲜艳保持种子色，柔和从色阶取柔化后的主色，单色只有明暗",
                    value = colorStyleLabel(settings.colorStyle),
                    valueColor = if (settings.colorStyle == CatColorStyle.VIVID) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    expanded = colorStyleMenu,
                    onOpen = { colorStyleMenu = true },
                    onDismiss = { colorStyleMenu = false },
                    menuTitle = "色彩风格",
                ) {
                    CatColorStyle.entries.forEach { style ->
                        CatMenuItem(
                            text = colorStyleLabel(style),
                            onClick = {
                                colorStyleMenu = false
                                viewModel.setColorStyle(style)
                            },
                            trailing = if (style == settings.colorStyle) {
                                { CatMenuPill(text = "当前", color = MaterialTheme.colorScheme.primary) }
                            } else {
                                null
                            },
                        )
                    }
                }
            }
        }

        item { CatSectionHeader("导航栏与材质") }
        item {
            val seed = rememberThemeSeed(settings.primaryColor)
            val previewDark = MaterialTheme.colorScheme.isCatDark
            CatGroup {
                listOf(true to "悬浮", false to "贴底").forEachIndexed { index, (floating, label) ->
                    if (index > 0) CatDivider()
                    CatChoiceRow(
                        label = label,
                        selected = settings.floatingBottomBar == floating,
                        onClick = { viewModel.setFloatingBottomBar(floating) },
                        leading = {
                            CatMiniScreen(
                                seed = seed,
                                dark = previewDark,
                                style = settings.colorStyle,
                                floatingBar = floating,
                                liquidGlass = settings.liquidGlassMode != LiquidGlassMode.NONE,
                            )
                        },
                    )
                }
            }
        }
        item {
            val seed = rememberThemeSeed(settings.primaryColor)
            val previewDark = MaterialTheme.colorScheme.isCatDark
            val labels = linkedMapOf(
                LiquidGlassMode.NONE to "关闭",
                LiquidGlassMode.STANDARD to "标准",
                LiquidGlassMode.ULTRA to "极致",
            )
            CatGroup {
                labels.entries.forEachIndexed { index, (mode, label) ->
                    if (index > 0) CatDivider()
                    CatChoiceRow(
                        label = label,
                        selected = settings.liquidGlassMode == mode,
                        onClick = { viewModel.setLiquidGlassMode(mode) },
                        summary = when (mode) {
                            LiquidGlassMode.NONE -> "底栏退化为实色胶囊"
                            LiquidGlassMode.STANDARD -> "真实模糊 + 高光描边"
                            LiquidGlassMode.ULTRA -> "更厚的模糊与更亮的高光"
                            else -> null
                        },
                        leading = {
                            CatMiniScreen(
                                seed = seed,
                                dark = previewDark,
                                style = settings.colorStyle,
                                floatingBar = true,
                                liquidGlass = mode != LiquidGlassMode.NONE,
                            )
                        },
                    )
                }
            }
        }

        item { CatSectionHeader("下载镜像") }
        item {
            CatGroup {
                CatListRow(
                    title = "镜像顺序",
                    summary = "长按行设置 · 拖动 ☰ 排序",
                    trailing = {
                        CatMenuPill(text = "${state.settings.mirrors.count { it.enabled }} 个启用")
                    },
                )

                if (state.settings.mirrors.isEmpty()) {
                    CatDivider()
                    CatListRow(
                        title = "没有镜像",
                        summary = "当前只使用直连",
                    )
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
                    summary = "镜像全失败时回退",
                    leading = {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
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
                icon = Icons.Rounded.Add,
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
                    summary = "排查用，可导出",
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
                    summary = "版本检查与开源许可",
                    onClick = viewModel::openAbout,
                    leading = { CatStoreIcon(size = 36.dp) },
                    chevron = true,
                )
            }
        }
    }

    if (addColorDialog) {
        ColorInputDialog(
            onDismiss = { addColorDialog = false },
            onConfirm = { color ->
                addColorDialog = false
                viewModel.addCustomColor(color)
            },
        )
    }
    val pendingColorDelete = deletingColor
    if (pendingColorDelete != null) {
        CatConfirmDialog(
            title = "删除自定义颜色？",
            message = "只会从色板里移除 ${colorHex(pendingColorDelete)}；如果当前正在使用它，会回到默认蓝。",
            confirmText = "删除",
            onConfirm = {
                viewModel.removeCustomColor(pendingColorDelete)
                deletingColor = null
            },
            onDismiss = { deletingColor = null },
        )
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

/** 拖动换位的阈值：位移超过相邻行高度的这个比例就换位。 */
private const val CatDragSwapRatio = 0.6f

/** 一行开关：整行可点，右侧是 FlClash 风格开关。 */
@Composable
private fun SettingsSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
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

/** 「标题 + 右侧当前值」的一行：点行或点胶囊，菜单都从胶囊正下方展开。 */
@Composable
private fun MenuRow(
    title: String,
    value: String,
    valueColor: Color,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    menuTitle: String,
    summary: String? = null,
    menu: @Composable () -> Unit,
) {
    CatListRow(
        title = title,
        summary = summary,
        onClick = onOpen,
        trailing = {
            Box {
                CatMenuPill(text = value, color = valueColor, expandable = true)
                CatDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = onDismiss,
                    title = menuTitle,
                ) {
                    menu()
                }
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

private fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
    ThemeMode.SCHEDULED -> "定时"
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
                imageVector = Icons.Rounded.DragHandle,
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
        shape = RoundedCornerShape(28.dp),
        containerColor = catCardColor(),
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
                    supportingText = "支持 {url} 或 {owner}{repo}{tag}{asset}",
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
                        Text(
                            text = if (apiCapable) "数据请求也走该镜像" else "需含 {url}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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

/** FlClash 默认色板之外的常用主色：iOS 系统色系，选中即写入 [AppSettings.primaryColor]。 */
private val presetColors: List<Long> = listOf(
    0xFF007AFF,
    0xFF5856D6,
    0xFFAF52DE,
    0xFFFF2D55,
    0xFFFF9500,
    0xFFFFCC00,
    0xFF34C759,
    0xFF30B0C7,
)

private fun colorStyleLabel(style: CatColorStyle): String = when (style) {
    CatColorStyle.VIVID -> "鲜艳"
    CatColorStyle.SOFT -> "柔和"
    CatColorStyle.MONOCHROME -> "单色"
}

private fun colorHex(color: Long): String = String.format("#%06X", (color and 0xFFFFFFL).toInt())

/** 把左侧一半留给浅色、右侧一半留给深色的分屏预览（对应 FlClash `MiniSplitScreen`）。 */
@Composable
private fun SplitMiniScreen(
    seed: Int,
    style: CatColorStyle,
    floating: Boolean,
    glass: Boolean,
) {
    Box(modifier = Modifier.size(width = 50.dp, height = 34.dp)) {
        CatMiniScreen(
            seed = seed,
            dark = false,
            style = style,
            floatingBar = floating,
            liquidGlass = glass,
        )
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .width(25.dp)
                .clipToBounds(),
        ) {
            CatMiniScreen(
                seed = seed,
                dark = true,
                style = style,
                floatingBar = floating,
                liquidGlass = glass,
                modifier = Modifier.offset(x = (-25).dp),
            )
        }
    }
}

/** 添加自定义主题色：输入 #RRGGBB，确认后加入色板并立即应用。 */
@Composable
private fun ColorInputDialog(
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var input by remember { mutableStateOf("#") }
    val parsed = parseHexColor(input)
    val error = input.trim().length > 1 && parsed == null
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = catCardColor(),
        title = {
            Text(
                text = "添加颜色",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 10.dp),
                ) {
                    if (parsed != null) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(parsed)),
                        )
                        androidx.compose.foundation.layout.Spacer(modifier = Modifier.size(10.dp))
                    }
                    Text(
                        text = if (parsed != null) colorHex(parsed) else "输入十六进制颜色",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CatTextField(
                    value = input,
                    onValueChange = { value ->
                        input = value.filter { it == '#' || it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }.take(7)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = "#RRGGBB",
                    singleLine = true,
                    isError = error,
                    supportingText = if (error) "格式应为 #RRGGBB，例如 #007AFF" else null,
                )
            }
        },
        confirmButton = {
            CatPrimaryButton(
                text = "添加",
                onClick = { parsed?.let(onConfirm) },
                enabled = parsed != null,
            )
        },
        dismissButton = {
            CatTextButton(text = "取消", onClick = onDismiss)
        },
    )
}

private fun parseHexColor(input: String): Long? {
    val text = input.trim().removePrefix("#")
    if (text.length != 6 || text.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
    val rgb = text.toLongOrNull(16) ?: return null
    return 0xFF000000L or rgb
}
