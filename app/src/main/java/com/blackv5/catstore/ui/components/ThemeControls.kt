package com.blackv5.catstore.ui.components

import android.os.Build
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.CatColorStyle
import com.blackv5.catstore.domain.DEFAULT_PRIMARY_COLOR
import com.blackv5.catstore.ui.theme.buildCatColorScheme
import com.blackv5.catstore.ui.theme.catCardColor
import com.blackv5.catstore.ui.theme.catFloatingBarColor

/**
 * 主题设置里的迷你屏幕预览（对齐 FlClash `MiniScreenThumb`）：
 * 用当前种子色 / 深浅 / 色彩风格画出页面底色、一张卡片、主色按钮与底栏形态，
 * 让用户不用离开设置页就能看出每个选项长什么样。
 */
@Composable
fun CatMiniScreen(
    seed: Int,
    dark: Boolean,
    style: CatColorStyle,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    floatingBar: Boolean = true,
    liquidGlass: Boolean = true,
    selectedIndex: Int = 1,
) {
    val scheme = remember(seed, dark, style, pureBlack) {
        buildCatColorScheme(seed, dark, style, pureBlack)
    }
    val shape = RoundedCornerShape(9.dp)
    val cardColor = if (dark) scheme.surfaceContainer else scheme.surfaceBright
    val barColor = if (dark) scheme.surfaceContainerHigh else scheme.surfaceBright
    val dotIdle = scheme.onSurfaceVariant.copy(alpha = 0.5f)
    val page = scheme.background

    androidx.compose.foundation.Canvas(
        modifier = modifier
            .size(width = 50.dp, height = 34.dp)
            .clip(shape)
            .background(page),
    ) {
        val w = size.width
        val h = size.height
        // 标题条
        drawRoundRect(
            color = scheme.onSurface.copy(alpha = 0.85f),
            topLeft = Offset(w * 0.08f, h * 0.10f),
            size = Size(w * 0.34f, h * 0.075f),
            cornerRadius = CornerRadius(h * 0.04f),
        )
        // 主卡片
        val cardLeft = w * 0.08f
        val cardTop = h * 0.26f
        val cardW = w * 0.84f
        val cardH = h * (if (floatingBar) 0.42f else 0.40f)
        drawRoundRect(
            color = cardColor,
            topLeft = Offset(cardLeft, cardTop),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(h * 0.10f),
        )
        // 浅色下卡片与页面都是浅色，补一圈细描边才看得出卡片边界
        drawRoundRect(
            color = scheme.outlineVariant.copy(alpha = if (dark) 0.35f else 0.6f),
            topLeft = Offset(cardLeft, cardTop),
            size = Size(cardW, cardH),
            cornerRadius = CornerRadius(h * 0.10f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = h * 0.022f),
        )
        // 卡片里的两行文字与主色按钮
        drawRoundRect(
            color = scheme.onSurfaceVariant.copy(alpha = 0.42f),
            topLeft = Offset(cardLeft + cardW * 0.08f, cardTop + cardH * 0.18f),
            size = Size(cardW * 0.52f, h * 0.05f),
            cornerRadius = CornerRadius(h * 0.025f),
        )
        drawRoundRect(
            color = scheme.onSurfaceVariant.copy(alpha = 0.26f),
            topLeft = Offset(cardLeft + cardW * 0.08f, cardTop + cardH * 0.40f),
            size = Size(cardW * 0.36f, h * 0.045f),
            cornerRadius = CornerRadius(h * 0.02f),
        )
        drawRoundRect(
            color = scheme.primary,
            topLeft = Offset(cardLeft + cardW * 0.08f, cardTop + cardH * 0.64f),
            size = Size(cardW * 0.30f, h * 0.085f),
            cornerRadius = CornerRadius(h * 0.13f),
        )

        // 底栏：悬浮药丸或贴底条，三个入口里中间那个选中
        fun dockDot(index: Int, centerX: Float, centerY: Float) {
            drawCircle(
                color = if (index == selectedIndex) scheme.primary else dotIdle,
                radius = h * 0.045f,
                center = Offset(centerX, centerY),
            )
        }
        if (floatingBar) {
            val barLeft = w * 0.16f
            val barW = w * 0.68f
            val barTop = h * 0.80f
            val barH = h * 0.17f
            drawRoundRect(
                color = if (liquidGlass) barColor.copy(alpha = 0.92f) else barColor,
                topLeft = Offset(barLeft, barTop),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barH / 2f),
            )
            drawRoundRect(
                color = scheme.outlineVariant.copy(alpha = if (dark) 0.45f else 0.75f),
                topLeft = Offset(barLeft, barTop),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barH / 2f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = h * 0.022f),
            )
            // 选中镜头
            val lensW = barW / 3f
            drawRoundRect(
                color = scheme.primary.copy(alpha = 0.22f),
                topLeft = Offset(barLeft + lensW * selectedIndex, barTop),
                size = Size(lensW, barH),
                cornerRadius = CornerRadius(barH / 2f),
            )
            for (i in 0..2) {
                dockDot(i, barLeft + lensW * (i + 0.5f), barTop + barH / 2f)
            }
        } else {
            drawRect(
                color = barColor,
                topLeft = Offset(0f, h * 0.82f),
                size = Size(w, h * 0.18f),
            )
            for (i in 0..2) {
                dockDot(i, w * (0.2f + i * 0.3f), h * 0.91f)
            }
        }
        // 顶部细线把页面与底部区分开（贴底时）
        if (!floatingBar) {
            drawRect(
                color = scheme.outlineVariant.copy(alpha = 0.5f),
                topLeft = Offset(0f, h * 0.82f),
                size = Size(w, h * 0.012f),
            )
        }
    }
}

/**
 * 主题选项行（对齐 FlClash `DecorationListItem`）：左侧是迷你预览或色点，中间是名称，
 * 选中时右侧出现主色圆勾 —— 不用下拉菜单，也不用开关，所有候选项一眼可见。
 */
@Composable
fun CatChoiceRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(12.dp))
        }
        androidx.compose.foundation.layout.Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "已选中",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(22.dp),
            )
        }
    }
}

/**
 * 主题色色点（对齐 FlClash `_ColorSwatch`）：44dp 触控区、32dp 色点，
 * 选中时外面套一圈同色描边并在点内画勾；长按自定义色可删除。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CatColorSwatch(
    color: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    badge: (@Composable () -> Unit)? = null,
) {
    val interaction = if (onLongClick != null) {
        Modifier.combinedClickable(onClick = onClick, onLongClick = onLongClick)
    } else {
        Modifier.clickable(role = Role.RadioButton, onClick = onClick)
    }
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(interaction),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .border(2.5.dp, color, CircleShape),
            )
        }
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(color),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = if (color.luminance() < 0.45f) Color.White else Color.Black,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (badge != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 1.dp, bottom = 1.dp),
            ) {
                badge()
            }
        }
    }
}

/** 主题色色板容器：一行可换行的色点 + 末尾的「添加自定义颜色」按钮。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CatColorSwatchPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = catCardColor(),
    ) {
        FlowRow(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
        ) {
            content()
        }
    }
}

/** 「添加自定义颜色」按钮：32dp 的灰底圆片 + 加号（对齐 FlClash `_AddColorButton`）。 */
@Composable
fun CatAddColorSwatch(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(catFloatingBarColor()),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "添加颜色",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 「跟随系统」色点的颜色：Android 12+ 取系统动态色的主色，低版本退回默认蓝。
 */
@Composable
fun rememberSystemAccentColor(): Color {
    val context = LocalContext.current
    return remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val dark = context.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
                val scheme = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
                scheme.primary
            }.getOrDefault(Color(DEFAULT_PRIMARY_COLOR.toInt()))
        } else {
            Color(DEFAULT_PRIMARY_COLOR.toInt())
        }
    }
}
