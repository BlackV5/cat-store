package com.blackv5.catstore.ui.screens

import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.domain.MirrorSetting
import com.blackv5.catstore.domain.MirrorTestResult
import com.blackv5.catstore.domain.ThemeMode
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatDropdownMenu
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatMenuDivider
import com.blackv5.catstore.ui.components.CatMenuItem
import com.blackv5.catstore.ui.components.CatMenuPill
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatStoreIcon
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.CatTopBar
import com.blackv5.catstore.ui.components.LocalFloatingGlassUi
import com.blackv5.catstore.ui.components.StatusPill
import com.blackv5.catstore.ui.theme.formatMinuteOfDay
import kotlin.math.abs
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
    var themeMenu by remember { mutableStateOf(false) }
    var darkStyleMenu by remember { mutableStateOf(false) }
    var barStyleMenu by remember { mutableStateOf(false) }
    var uiStyleMenu by remember { mutableStateOf(false) }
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
    ) {
        item { SettingsSectionTitle("更新行为") }
        item {
            SettingsCard {
                SettingsSwitchRow(
                    title = "包含预发布版本",
                    summary = "含 pre / beta / rc",
                    checked = state.settings.includePrerelease,
                    onCheckedChange = viewModel::setIncludePrerelease,
                )
                SettingsDivider()
                SettingsSwitchRow(
                    title = "启动时检查更新",
                    summary = "打开应用时刷新一次",
                    checked = state.settings.autoCheckOnLaunch,
                    onCheckedChange = viewModel::setAutoCheckOnLaunch,
                )
            }
        }

        item { SettingsSectionTitle("外观") }
        item {
            // 外观只留「标题 + 当前值」：说明文字全去掉，一行读起来就是「这项现在是什么」。
            // 菜单挂在右侧胶囊上而不是整行上，点开就从胶囊正下方展开，跟按下的位置对得上。
            SettingsCard {
                MenuRow(
                    title = "主题",
                    value = themeModeLabel(settings.themeMode),
                    valueColor = if (settings.themeMode == ThemeMode.SYSTEM) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    expanded = themeMenu,
                    onOpen = { themeMenu = true },
                    onDismiss = { themeMenu = false },
                    menuTitle = "主题",
                ) {
                    ThemeMode.entries.forEach { mode ->
                        CatMenuItem(
                            text = themeModeLabel(mode),
                            onClick = {
                                themeMenu = false
                                viewModel.setThemeMode(mode)
                            },
                            trailing = if (mode == settings.themeMode) {
                                { CatMenuPill(text = "当前", color = MaterialTheme.colorScheme.secondary) }
                            } else {
                                null
                            },
                        )
                    }
                }
                if (settings.themeMode == ThemeMode.SCHEDULED) {
                    SettingsDivider()
                    BasicComponent(
                        title = "深色开始",
                        summary = null,
                        onClick = {
                            pickTime(settings.darkStartMinute) { viewModel.setNightStart(it) }
                        },
                        endActions = {
                            CatMenuPill(
                                text = formatMinuteOfDay(settings.darkStartMinute),
                                expandable = true,
                            )
                        },
                    )
                    SettingsDivider()
                    BasicComponent(
                        title = "深色结束",
                        summary = null,
                        onClick = {
                            pickTime(settings.darkEndMinute) { viewModel.setNightEnd(it) }
                        },
                        endActions = {
                            CatMenuPill(
                                text = formatMinuteOfDay(settings.darkEndMinute),
                                expandable = true,
                            )
                        },
                    )
                }
                SettingsDivider()
                MenuRow(
                    title = "深色风格",
                    value = if (settings.darkStyle == DarkStyle.PURE_BLACK) "纯黑" else "普通黑",
                    valueColor = if (settings.darkStyle == DarkStyle.PURE_BLACK) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    expanded = darkStyleMenu,
                    onOpen = { darkStyleMenu = true },
                    onDismiss = { darkStyleMenu = false },
                    menuTitle = "深色风格",
                ) {
                    DarkStyle.entries.forEach { style ->
                        CatMenuItem(
                            text = if (style == DarkStyle.PURE_BLACK) "纯黑（OLED）" else "普通黑",
                            onClick = {
                                darkStyleMenu = false
                                viewModel.setDarkStyle(style)
                            },
                            trailing = if (style == settings.darkStyle) {
                                { CatMenuPill(text = "当前", color = MaterialTheme.colorScheme.secondary) }
                            } else {
                                null
                            },
                        )
                    }
                }
                SettingsDivider()
                MenuRow(
                    title = "界面风格",
                    value = if (settings.floatingGlassUi) "悬浮玻璃" else "标准",
                    valueColor = if (settings.floatingGlassUi) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    expanded = uiStyleMenu,
                    onOpen = { uiStyleMenu = true },
                    onDismiss = { uiStyleMenu = false },
                    menuTitle = "界面风格",
                ) {
                    listOf(false to "标准", true to "悬浮玻璃").forEach { (glass, label) ->
                        CatMenuItem(
                            text = label,
                            onClick = {
                                uiStyleMenu = false
                                viewModel.setFloatingGlassUi(glass)
                            },
                            trailing = if (glass == settings.floatingGlassUi) {
                                { CatMenuPill(text = "当前", color = MaterialTheme.colorScheme.secondary) }
                            } else {
                                null
                            },
                        )
                    }
                }
                // 悬浮玻璃风格下底栏固定为悬浮玻璃胶囊形态，「底栏样式」不再单独出现。
                if (!settings.floatingGlassUi) {
                    SettingsDivider()
                    MenuRow(
                        title = "底栏样式",
                        value = if (settings.floatingBottomBar) "悬浮" else "贴底",
                        valueColor = if (settings.floatingBottomBar) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        expanded = barStyleMenu,
                        onOpen = { barStyleMenu = true },
                        onDismiss = { barStyleMenu = false },
                        menuTitle = "底栏样式",
                    ) {
                        listOf(false to "贴底", true to "悬浮（胶囊）").forEach { (floating, label) ->
                            CatMenuItem(
                                text = label,
                                onClick = {
                                    barStyleMenu = false
                                    viewModel.setFloatingBottomBar(floating)
                                },
                                trailing = if (floating == settings.floatingBottomBar) {
                                    { CatMenuPill(text = "当前", color = MaterialTheme.colorScheme.secondary) }
                                } else {
                                    null
                                },
                            )
                        }
                    }
                }
            }
        }

        item { SettingsSectionTitle("下载镜像") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "镜像顺序",
                    summary = "长按行设置 · 拖动 ☰ 排序",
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
                    // 排序改成「长按 ☰ 拖动」：菜单里的上移/下移要点两次才能挪一格，
                    // 而且看不出来挪到哪。拖动时行会跟着手指走，松手即落位。
                    val mirrors = state.settings.mirrors
                    var draggingId by remember { mutableStateOf<String?>(null) }
                    var dragOffset by remember { mutableFloatStateOf(0f) }
                    val rowHeights = remember { mutableStateMapOf<String, Int>() }

                    mirrors.forEach { mirror ->
                        // key 必须挂在行上：没有 key 时换位等于「在这个槽位换内容」，
                        // Compose 会把正在拖动的那一行当成新节点重建，手势随之中断，
                        // 结果只能挪一格。有了 key 才能一路拖到任意位置。
                        key(mirror.id) {
                            SettingsDivider()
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
                                            // 已经顶到列表两端（或还没量到高度），不再积累位移，
                                            // 否则整行会滑出卡片。
                                            dragOffset = 0f
                                        } else if (abs(dragOffset) > height * CatDragSwapRatio) {
                                            // 越过相邻行大半个高度就换位，换位后扣掉这一行的高度，
                                            // 视觉上正好衔接，不会跳。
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

                SettingsDivider()
                BasicComponent(
                    title = "直连 GitHub",
                    summary = "镜像全失败时回退",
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

        item { SettingsSectionTitle("权限") }
        item {
            // 只留标题与状态：说明文字搬去故障诊断，权限行本身一眼能读完。
            SettingsCard {
                PermissionRow(
                    title = "安装应用",
                    granted = state.installPermission,
                    onClick = if (state.installPermission) {
                        viewModel::onResume
                    } else {
                        { viewModel.openInstallPermissionSettings() }
                    },
                )
                SettingsDivider()
                PermissionRow(title = "读取应用", granted = true)
                SettingsDivider()
                PermissionRow(title = "网络访问", granted = true)
            }
        }

        item { SettingsSectionTitle("故障诊断") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "故障日志",
                    summary = "排查用，可导出",
                    onClick = viewModel::openDiagnostics,
                    endActions = {
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
                SettingsDivider()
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

        item { SettingsSectionTitle("关于") }
        item {
            SettingsCard {
                BasicComponent(
                    title = "Cat Store ${BuildConfig.VERSION_NAME}",
                    summary = "版本检查与开源许可",
                    onClick = viewModel::openAbout,
                    startAction = { CatStoreIcon(size = 36.dp) },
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

/** 拖动换位的阈值：位移超过相邻行高度的这个比例就换位（1.0 = 正好一整行，手感偏迟钝）。 */
private const val CatDragSwapRatio = 0.6f

/** Miuix 的分组卡片：圆角 + surface 底色，外圈补一条淡边跟 CatCard 对齐观感。 */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    if (LocalFloatingGlassUi.current) {
        // 悬浮玻璃风格：半透明底 + 轻投影，和 CatCard 的材质保持一致。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(6.dp, shape, clip = false)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f))
                .border(
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                    shape,
                ),
            content = content,
        )
        return
    }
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

/** 一行「权限 + 当前状态」：普通权限没有授权入口，用状态标签说明就够。 */
@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    onClick: (() -> Unit)? = null,
) {
    BasicComponent(
        title = title,
        summary = null,
        onClick = onClick,
        endActions = {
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
                // 箭头只在「点了会跳去授权」时出现；已允许的行点了只是刷新状态，
                // 再挂一个箭头容易被读成「还有二级页面」。
                if (onClick != null && !granted) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
    )
}

/**
 * 「标题 + 右侧当前值」的一行：点行或点胶囊，菜单都从胶囊正下方展开。
 *
 * 之前菜单挂在整行上，会从行首弹出，跟按下的胶囊隔着半个屏幕宽度；把菜单放进胶囊自己的
 * `Box` 里，锚点就是胶囊，位置直观。M3 的 DropdownMenu 会在贴边时自动水平翻转。
 */
@Composable
private fun MenuRow(
    title: String,
    value: String,
    valueColor: Color,
    expanded: Boolean,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    menuTitle: String,
    menu: @Composable () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = null,
        onClick = onOpen,
        endActions = {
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
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (signature != null) {
                Text(
                    text = "点击复制",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Text(
            text = signature ?: "读取失败",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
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
 *
 * 测试、编辑、API 开关、删除都收进长按菜单，菜单挂在这一行上，从行下方展开（下方放不下会向上翻）。
 * 「API」只是状态标签；开关本身在菜单里，一行里不放四个可点区域。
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
    // 拖动回调在手势块里被长期持有，用 rememberUpdatedState 保证拿到最新闭包（列表已换位）。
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
                .padding(start = 4.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.DragHandle,
                contentDescription = "长按拖动排序",
                tint = if (dragging) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                },
                modifier = Modifier
                    .size(24.dp)
                    .pointerInput(mirror.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // 先吃掉按下，整行的 combinedClickable 就不会再判成长按菜单。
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
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // 状态贴在名称旁边：原来它单独占一行，一屏镜像多时整组看起来像表单。
                    if (mirror.apiEnabled) {
                        Box(modifier = Modifier.padding(start = 6.dp)) {
                            CatMenuPill(text = "API")
                        }
                    }
                }
                Text(
                    text = mirror.template,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
                if (test != null) {
                    Text(
                        text = test.message,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (test.ok) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            MiuixSwitch(checked = mirror.enabled, onCheckedChange = { enabledLatest(it) })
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
                        Text("支持 {url} 或 {owner}{repo}{tag}{asset}")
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
                                "数据请求也走该镜像"
                            } else {
                                "需含 {url}"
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
