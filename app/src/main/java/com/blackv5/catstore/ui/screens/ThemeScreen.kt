package com.blackv5.catstore.ui.screens

import android.app.TimePickerDialog
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.CatColorStyle
import com.blackv5.catstore.domain.DarkStyle
import com.blackv5.catstore.domain.FOLLOW_SYSTEM_COLOR
import com.blackv5.catstore.domain.LiquidGlassMode
import com.blackv5.catstore.domain.ThemeMode
import com.blackv5.catstore.ui.StoreUiState
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatAddColorSwatch
import com.blackv5.catstore.ui.components.CatChoiceRow
import com.blackv5.catstore.ui.components.CatColorSwatch
import com.blackv5.catstore.ui.components.CatColorSwatchPanel
import com.blackv5.catstore.ui.components.CatConfirmDialog
import com.blackv5.catstore.ui.components.CatDivider
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatGroup
import com.blackv5.catstore.ui.components.CatListRow
import com.blackv5.catstore.ui.components.CatMenuPill
import com.blackv5.catstore.ui.components.CatMiniScreen
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatPrimaryButton
import com.blackv5.catstore.ui.components.CatSectionHeader
import com.blackv5.catstore.ui.components.CatTextButton
import com.blackv5.catstore.ui.components.CatTextField
import com.blackv5.catstore.ui.components.rememberSystemAccentColor
import com.blackv5.catstore.ui.theme.CatShape
import com.blackv5.catstore.ui.theme.catCardColor
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import com.blackv5.catstore.ui.theme.formatMinuteOfDay
import com.blackv5.catstore.ui.theme.rememberThemeSeed

/**
 * 主题页：prism_ui / FlClash 的主题设置集中在这里，从设置页的「主题」按钮进入。
 *
 * 版式按 prism_ui 的列表规范：分组标题 headline 17/22（600，次要色）+ 35dp 组距，
 * 分组是 26dp 连续圆角卡片；候选项全部摊开带迷你屏幕预览，选中项右侧主色对勾。
 * 包含：外观（主题模式 / 定时）、深色风格（标准 / 纯黑）、主题色（跟随系统 + 预设 +
 * 自定义色板 + 添加）、色彩风格（鲜艳 / 浸染 / 柔和 / 单色）、导航栏与材质
 * （悬浮 / 贴底 + 液态玻璃关闭 / 标准 / 极致）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemeScreen(state: StoreUiState, viewModel: StoreViewModel) {
    BackHandler { viewModel.closeOverlay() }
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
        header = {
            CatOverlayHeader(
                title = "主题",
                subtitle = "配色、深浅与材质",
                onBack = viewModel::closeOverlay,
            )
        },
        bottomPadding = 48.dp,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { CatSectionHeader("外观") }
        item {
            // 主题模式：对齐 FlClash PreviewChoiceGroup —— 候选项全部摊开，每行带一枚迷你屏幕预览，
            // 选中项右侧是主色圆勾，不需要再点开菜单才知道有哪些选项。
            val seed = rememberThemeSeed(settings.primaryColor)
            val previewDark = MaterialTheme.colorScheme.let { it.background.luminance() < 0.4f }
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

        item { CatSectionHeader("色彩风格") }
        item {
            CatGroup {
                CatListRow(
                    title = "色彩风格",
                    summary = colorStyleSummary(settings.colorStyle),
                    onClick = { colorStyleMenu = true },
                    trailing = {
                        // 用 Material 3 的 ExposedDropdownMenuBox 做锚定与定位（库负责贴锚点弹出、
                        // 空间不足自动向上翻、跟随键盘/窗口变化），不再自己用 Box 叠一个零偏移的菜单。
                        ExposedDropdownMenuBox(
                            expanded = colorStyleMenu,
                            onExpandedChange = { colorStyleMenu = it },
                        ) {
                            CatMenuPill(
                                text = colorStyleLabel(settings.colorStyle),
                                color = MaterialTheme.colorScheme.primary,
                                expandable = true,
                                modifier = Modifier.menuAnchor(
                                    ExposedDropdownMenuAnchorType.PrimaryNotEditable,
                                ),
                            )
                            ExposedDropdownMenu(
                                expanded = colorStyleMenu,
                                onDismissRequest = { colorStyleMenu = false },
                                matchAnchorWidth = false,
                                modifier = Modifier.widthIn(min = 220.dp),
                                shape = CatShape.xxl,
                                containerColor = catCardColor(),
                                tonalElevation = 0.dp,
                                shadowElevation = 10.dp,
                                border = null,
                            ) {
                                CatColorStyle.entries.forEach { style ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = colorStyleLabel(style),
                                                style = MaterialTheme.typography.bodyMedium,
                                            )
                                        },
                                        onClick = {
                                            colorStyleMenu = false
                                            viewModel.setColorStyle(style)
                                        },
                                        trailingIcon = if (style == settings.colorStyle) {
                                            {
                                                Icon(
                                                    imageVector = Icons.Outlined.Check,
                                                    contentDescription = "当前",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }
                    },
                )
            }
        }

        item { CatSectionHeader("导航栏与材质") }
        item {
            val seed = rememberThemeSeed(settings.primaryColor)
            val previewDark = MaterialTheme.colorScheme.let { it.background.luminance() < 0.4f }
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
            val previewDark = MaterialTheme.colorScheme.let { it.background.luminance() < 0.4f }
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
}

internal fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "跟随系统"
    ThemeMode.LIGHT -> "浅色"
    ThemeMode.DARK -> "深色"
    ThemeMode.SCHEDULED -> "定时"
}

/** prism_ui 的四种色彩风格（ColorStyle）。 */
internal fun colorStyleLabel(style: CatColorStyle): String = when (style) {
    CatColorStyle.VIVID -> "鲜艳"
    CatColorStyle.TINTED -> "浸染"
    CatColorStyle.SOFT -> "柔和"
    CatColorStyle.MONOCHROME -> "单色"
}

internal fun colorStyleSummary(style: CatColorStyle): String = when (style) {
    CatColorStyle.VIVID -> "种子色原样作主色，表面保持中性"
    CatColorStyle.TINTED -> "页面与卡片也带上种子色的淡色相"
    CatColorStyle.SOFT -> "主色从色阶里取柔化后的一档"
    CatColorStyle.MONOCHROME -> "去掉色相，只留明暗层次"
}

internal fun colorHex(color: Long): String = String.format("#%06X", (color and 0xFFFFFFL).toInt())

/** FlClash 默认色板之外的常用主色：iOS 系统色系，选中即写入 [AppSettings.primaryColor]。 */
internal val presetColors: List<Long> = listOf(
    0xFF007AFF,
    0xFF5856D6,
    0xFFAF52DE,
    0xFFFF2D55,
    0xFFFF9500,
    0xFFFFCC00,
    0xFF34C759,
    0xFF30B0C7,
)

/** 把左侧一半留给浅色、右侧一半留给深色的分屏预览（对应 FlClash `MiniSplitScreen`）。 */
@Composable
internal fun SplitMiniScreen(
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
        shape = CatShape.alert,
        containerColor = catFloatingBarColor(),
        title = {
            Text(
                text = "添加颜色",
                style = MaterialTheme.typography.titleMedium,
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
                                .clip(CatShape.pill)
                                .background(Color(parsed)),
                        )
                        Spacer(modifier = Modifier.size(10.dp))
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
