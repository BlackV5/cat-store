package com.blackv5.catstore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.ui.theme.CatShape

/**
 * 下拉菜单：直接用 Material 3（Google 标准）的 [DropdownMenu] / [DropdownMenuItem]。
 *
 * 交互、动效、键盘与无障碍行为全部来自 Material 3 组件本身：触发器点击展开、点击外部 /
 * 返回键关闭、菜单自带的缩放淡入动画、菜单项的水波纹与 48dp 高度。这里只做两件事：
 * 1. 通过 [CatDropdownMenu] 统一挂一个可选的标题头（上下文信息）；
 * 2. 通过 [CatMenuItem] 把「左图标 + 文案 + 尾部状态」映射到 M3 的 leadingIcon / trailingIcon。
 */

/** Material 3 下拉菜单，锚定在最近一次布局的触发区域下方。 */
@Composable
fun CatDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    offset: DpOffset = DpOffset.Zero,
    title: String? = null,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        offset = offset,
    ) {
        if (title != null) {
            Column(
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            CatMenuDivider()
        }
        content()
    }
}

/**
 * 菜单项：M3 [DropdownMenuItem] 的一层薄封装。
 * [danger] 用错误色；[trailing] 放进 M3 的 trailingIcon 槽位（状态标签之类）。
 */
@Composable
fun CatMenuItem(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    danger: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = if (danger) {
        MenuDefaults.itemColors(
            textColor = scheme.error,
            leadingIconColor = scheme.error,
            trailingIconColor = scheme.error,
        )
    } else {
        MenuDefaults.itemColors()
    }
    DropdownMenuItem(
        text = {
            Text(
                text = text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        onClick = onClick,
        modifier = modifier,
        leadingIcon = icon?.let { vector ->
            {
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            }
        },
        trailingIcon = trailing,
        enabled = enabled,
        colors = colors,
    )
}

/** 菜单里的分隔线。 */
@Composable
fun CatMenuDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

/**
 * 菜单里的状态标签（例如「API 已开」），也是「点这里会弹菜单」的触发器。
 *
 * [expandable] 给「当前值」型的触发器用（主题、时间、底栏样式这些）：带一枚向下的箭头，
 * 否则一排灰底小字看起来只是状态，根本看不出点下去会弹出菜单。
 */
@Composable
fun CatMenuPill(
    text: String,
    color: Color = MaterialTheme.colorScheme.primary,
    expandable: Boolean = false,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(CatShape.pill)
            .background(color.copy(alpha = 0.14f))
            .heightIn(min = 32.dp)
            .padding(start = 12.dp, end = if (expandable) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = color,
            maxLines = 1,
        )
        if (expandable) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowDown,
                contentDescription = null,
                tint = color.copy(alpha = 0.9f),
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(18.dp),
            )
        }
    }
}
