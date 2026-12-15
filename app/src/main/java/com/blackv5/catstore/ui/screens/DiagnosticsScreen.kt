package com.blackv5.catstore.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blackv5.catstore.diagnostics.Diagnostics
import com.blackv5.catstore.diagnostics.LogEntry
import com.blackv5.catstore.diagnostics.LogLevel
import com.blackv5.catstore.ui.StoreViewModel
import com.blackv5.catstore.ui.components.CatCard
import com.blackv5.catstore.ui.components.CatFilterChip
import com.blackv5.catstore.ui.components.CatConfirmDialog
import com.blackv5.catstore.ui.components.CatGlassScreen
import com.blackv5.catstore.ui.components.CatOverlayHeader
import com.blackv5.catstore.ui.components.CatSecondaryButton
import com.blackv5.catstore.ui.components.CatTextButton
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class LogFilter(val label: String) {
    All("全部"),
    Problems("警告与错误"),
    Errors("仅错误"),
}

/**
 * 故障诊断页：把「为什么这样判定」摊开给用户看，而不是只留一句「失败了」。
 *
 * 日志是本地的、可导出的：用户遇到问题时的标准动作是「打开这个页面 → 导出 → 发给我」，
 * 不需要再教他抓 logcat。
 */
@Composable
fun DiagnosticsScreen(viewModel: StoreViewModel) {
    BackHandler { viewModel.closeOverlay() }

    val context = LocalContext.current
    val entries by Diagnostics.entries.collectAsStateWithLifecycle()
    var filter by remember { mutableStateOf(LogFilter.All) }
    var expanded by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmClear by remember { mutableStateOf(false) }

    val visible = remember(entries, filter) {
        val filtered = when (filter) {
            LogFilter.All -> entries
            LogFilter.Problems -> entries.filter { it.level == LogLevel.WARN || it.level == LogLevel.ERROR }
            LogFilter.Errors -> entries.filter { it.level == LogLevel.ERROR }
        }.asReversed()
        // 列表 key 用序号，一旦出现重复 LazyColumn 会抛「Key was already used」整页崩掉，
        // 所以这里再兜一层：历史日志的序号理论上可能撞车，撞了就只留先出现的。
        filtered.distinctBy { entryKey(it) }
    }
    val problemCount = entries.count { it.level == LogLevel.WARN || it.level == LogLevel.ERROR }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = Diagnostics.exportText()
        val ok = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
                output.flush()
            } ?: return@runCatching false
            true
        }.getOrDefault(false)
        viewModel.notify(if (ok) "日志已导出" else "导出失败，请换个目录再试")
    }

    CatGlassScreen(
        header = {
            CatOverlayHeader(
                title = "故障诊断",
                subtitle = "更新判定、下载与安装的过程记录",
                onBack = viewModel::closeOverlay,
            )
        },
        bottomPadding = 48.dp,
    ) {
        item {
            CatCard {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "本次记录 ${entries.size} 条",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (problemCount > 0) {
                                    "其中 $problemCount 条警告或错误 · 反馈问题时先导出这段日志"
                                } else {
                                    "暂无异常 · 日志只保存在本机，不会上传"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CatSecondaryButton(
                            text = "导出",
                            onClick = {
                                exportLauncher.launch(
                                    "catstore-diag-" + stampForName() + ".txt",
                                )
                            },
                            icon = Icons.Outlined.Download,
                            compact = true,
                        )
                        CatSecondaryButton(
                            text = "复制全部",
                            onClick = {
                                copyToClipboard(context, Diagnostics.exportText())
                                viewModel.notify("已复制到剪贴板")
                            },
                            icon = Icons.Outlined.ContentCopy,
                            compact = true,
                        )
                        CatTextButton(
                            text = "清空",
                            onClick = { confirmClear = true },
                            enabled = entries.isNotEmpty(),
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LogFilter.entries.forEach { option ->
                    CatFilterChip(
                        label = option.label,
                        selected = filter == option,
                        onClick = { filter = option },
                    )
                }
            }
        }

        if (visible.isEmpty()) {
            item {
                CatCard {
                    Text(
                        text = if (entries.isEmpty()) "还没有日志" else "当前筛选下没有记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        items(items = visible, key = { entryKey(it) }) { entry ->
            LogRow(
                entry = entry,
                expanded = entryKey(entry) in expanded,
                onToggle = {
                    val key = entryKey(entry)
                    expanded = if (key in expanded) expanded - key else expanded + key
                },
            )
        }

        item {
            Text(
                text = "日志按会话累积并自动滚动，最多保留最近 600 条；" +
                    "导出的内容包含设备信息与完整堆栈，便于定位。",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
            )
        }
    }

    if (confirmClear) {
        CatConfirmDialog(
            title = "清空日志？",
            message = "会删除本次记录的 ${entries.size} 条日志。已导出或复制的内容不受影响。",
            confirmText = "清空",
            onConfirm = {
                Diagnostics.clear()
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun LogRow(entry: LogEntry, expanded: Boolean, onToggle: () -> Unit) {
    val accent = levelColor(entry.level)
    CatCard(modifier = Modifier.clickable(enabled = entry.detail != null, onClick = onToggle)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeFormat.format(Instant.ofEpochMilli(entry.at)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = entry.tag,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                    if (entry.detail != null) {
                        Text(
                            text = if (expanded) "收起" else "详情",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 8.dp).weight(1f),
                        )
                    }
                }
                Text(
                    text = entry.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (expanded) {
                    entry.detail?.let { detail ->
                        Text(
                            text = detail,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun levelColor(level: LogLevel): Color = when (level) {
    LogLevel.ERROR -> MaterialTheme.colorScheme.error
    LogLevel.WARN -> MaterialTheme.colorScheme.tertiary
    LogLevel.INFO -> MaterialTheme.colorScheme.primary
    LogLevel.DEBUG -> MaterialTheme.colorScheme.onSurfaceVariant
}

private val timeFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US).withZone(ZoneId.systemDefault())

/** 稳定的列表 key：新日志用自增序号，旧日志（回读后 seq 为 0）退回时间+内容。 */
private fun entryKey(entry: LogEntry): Long =
    if (entry.seq > 0L) entry.seq else entry.at * 31 + entry.message.hashCode()

private fun stampForName(): String =
    DateTimeFormatter.ofPattern("yyyyMMdd-HHmm", Locale.US)
        .withZone(ZoneId.systemDefault())
        .format(Instant.now())

private fun copyToClipboard(context: Context, text: String) {
    val manager = context.getSystemService(ClipboardManager::class.java) ?: return
    manager.setPrimaryClip(ClipData.newPlainText("Cat Store 诊断日志", text))
}
