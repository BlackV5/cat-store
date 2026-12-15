package com.blackv5.catstore.ui.components

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.domain.TrackedApp

/**
 * 「待关联」分区的操作条。一个条目时也给「选择」，因为「长按删除」是纯手势，
 * 屏幕上看不见；批量导入之后往往一次要清掉十几条，只能靠这个入口。
 */
@Composable
fun PendingSelectionBar(
    selectedCount: Int,
    total: Int,
    allSelected: Boolean,
    onToggleAll: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var confirming by remember { mutableStateOf(false) }

    CatCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (selectedCount == 0) "选择要删除的条目" else "已选 $selectedCount / $total",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            CatTextButton(text = if (allSelected) "全不选" else "全选", onClick = onToggleAll)
            CatTextButton(
                text = "删除",
                onClick = { confirming = true },
                enabled = selectedCount > 0,
                color = if (selectedCount > 0) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }

    if (confirming) {
        CatConfirmDialog(
            title = "移除 $selectedCount 个待关联条目？",
            message = "将移除这些条目在应用库里的跟踪记录，已安装的应用不会被卸载。之后仍可重新导入。",
            confirmText = "移除",
            onConfirm = {
                confirming = false
                onDelete()
            },
            onDismiss = { confirming = false },
        )
    }
}

/**
 * 一条待关联记录：常态下点一下去关联，长按单条删除；多选模式下点一下改勾选。
 *
 * 多选模式里不显示「关联」按钮，避免两件事挤在同一行、点错。
 */
@Composable
fun PendingLinkRow(
    app: TrackedApp,
    selectMode: Boolean,
    selected: Boolean,
    onToggle: () -> Unit,
    onLink: () -> Unit,
    onLongClick: () -> Unit,
) {
    CatCard(
        modifier = Modifier.combinedClickable(
            onClick = if (selectMode) onToggle else onLink,
            onLongClick = if (selectMode) null else onLongClick,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            if (selectMode) {
                Checkbox(checked = selected, onCheckedChange = { onToggle() })
            } else {
                CatAvatar(url = app.iconUrl, name = app.displayName, size = 36.dp)
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = app.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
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
            if (!selectMode) {
                CatSecondaryButton(
                    text = "关联",
                    onClick = onLink,
                    icon = Icons.Outlined.Link,
                    compact = true,
                )
            }
        }
    }
}
