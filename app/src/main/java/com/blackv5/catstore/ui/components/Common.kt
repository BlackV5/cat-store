package com.blackv5.catstore.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.blackv5.catstore.R
import com.blackv5.catstore.ui.liquid.LiquidButton
import com.blackv5.catstore.ui.liquid.LiquidToggle
import com.blackv5.catstore.ui.theme.CatShape
import com.blackv5.catstore.ui.theme.catBlockColor
import com.blackv5.catstore.ui.theme.catCardColor
import com.blackv5.catstore.ui.theme.catFloatingBarColor
import com.blackv5.catstore.ui.theme.isCatDark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * prism_ui 风格卡片：16dp 连续圆角（AppCorner.md）+ 层级表面（浅色白 / 深色第一档抬升），
 * 不加描边也不加投影 —— 层级靠底色差区分，页面是灰底、卡片是白面。
 */
@Composable
fun CatCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CatShape.md,
        color = catCardColor(),
        tonalElevation = 0.dp,
        content = content,
    )
}

/**
 * 顶栏（FlClash AppBar）：20sp / 600，标题左对齐，副标题为 13sp 脚注。
 * 顶栏背景与页面同色、无描边无玻璃，操作按钮用 40dp 圆形按钮。
 */
@Composable
fun CatTopBar(
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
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
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

/** 分组标题：15sp / 600、次要文字色，和行内标题左侧对齐（FlClash ListHeader）。 */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** 设置页 / 列表页的分组容器：整组一张 26dp 圆角卡片，分隔线只在卡片内缩进。 */
@Composable
fun CatGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CatShape.listGroup)
            .background(catCardColor()),
        content = content,
    )
}

@Composable
fun CatSectionHeader(text: String, modifier: Modifier = Modifier) {
    // prism_ui ListHeader：headline 17/22（600），组距 35dp（顶部 27 + 列表 8dp 间距），
    // 标题色 onSurfaceVariant 80%，与卡片内 16dp 起始文字对齐。
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 18.dp, top = 27.dp, bottom = 0.dp),
    )
}

/** 分组内的发丝分隔线：从文字起始位置缩进，不顶到卡片边缘。 */
@Composable
fun CatDivider(startIndent: Dp = 16.dp) {
    // prism_ui Divider：onSurface 14% 发丝线，从行内文字起点缩进。
    HorizontalDivider(
        modifier = Modifier.padding(start = startIndent),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
    )
}

/**
 * 分组列表行（对应 FlClash ListRow）：15~17sp 标题 + 可选脚注，
 * 右侧可放值标签 / 开关 / 箭头。整行可点，最小高度 52dp。
 */
@Composable
fun CatListRow(
    title: String,
    modifier: Modifier = Modifier,
    summary: String? = null,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    leading: @Composable (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    chevron: Boolean = false,
) {
    val contentAlpha = if (enabled) 1f else 0.38f
    val clickModifier = if (onClick != null) {
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    // prism_ui ListRow：最小 44dp，单行上下 15.5dp、带副标题 10dp，左侧图标槽与标题间距 16dp。
    val verticalPadding = if (summary == null) 15.5.dp else 10.dp
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .heightIn(min = 44.dp)
            .padding(horizontal = 16.dp, vertical = verticalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Box(modifier = Modifier.padding(end = 12.dp), contentAlignment = Alignment.Center) {
                leading()
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                trailing()
            }
        }
        if (chevron) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.padding(start = 2.dp).size(20.dp),
            )
        }
    }
}

/** FlClash 风格开关：开启轨道主色 + 白色拇指，关闭为浅灰轨道 + 白色拇指。 */
@Composable
fun CatSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // 液态玻璃开启时用 AndroidLiquidGlass 的 LiquidToggle（拖动 + 镜片折射 + 弹性回弹）。
    val backdrop = LocalCatBackdrop.current
    if (enabled && onCheckedChange != null && backdrop != null && LocalLiquidGlass.current) {
        LiquidToggle(
            selected = { checked },
            onSelect = { onCheckedChange(it) },
            backdrop = backdrop,
            modifier = modifier,
        )
        return
    }
    // 关闭液态玻璃退回 Material 开关（禁用态也走这里，LiquidToggle 没有禁用样式）。
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedBorderColor = Color.Transparent,
            checkedIconColor = Color.Transparent,
            uncheckedThumbColor = MaterialTheme.colorScheme.outline,
            uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            uncheckedBorderColor = Color.Transparent,
            uncheckedIconColor = Color.Transparent,
            disabledCheckedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.38f),
            disabledUncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f),
            disabledCheckedThumbColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.7f),
            disabledUncheckedThumbColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
    )
}

/** 列表行右侧的箭头。 */
@Composable
fun CatChevron() {
    Icon(
        imageVector = Icons.Outlined.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        modifier = Modifier.size(20.dp),
    )
}

@Composable
fun CatAvatar(
    url: String?,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
) {
    val initial = name.trim().take(1).uppercase().ifEmpty { "?" }
    val colors = avatarColors(name)
    Box(
        modifier = modifier
            .size(size)
            .clip(CatShape.all(size * 0.30f))
            .background(Brush.linearGradient(colors)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initial,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CatShape.all(size * 0.30f)),
            )
        }
    }
}

/**
 * Cat Store 自己的图标：珊瑚底 + 白猫剪影，和桌面启动图标同一份矢量。
 *
 * 前景矢量是 108×108 的自适应图层，系统会裁到中间约 72×72 的安全区再显示，所以这里
 * 按同样比例放大一点，视觉大小才和桌面图标一致（不放大就会明显偏小、留一圈空白）。
 */
@Composable
fun CatStoreIcon(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
) {
    val shape = CatShape.all(size * 0.30f)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(CatIconBackground),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = "Cat Store",
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = CatIconSafeZoneScale
                    scaleY = CatIconSafeZoneScale
                },
        )
    }
}

/** 108 / 72 ≈ 1.5，取 1.35 保留一点边距，避免圆角把耳朵切掉。 */
private const val CatIconSafeZoneScale = 1.35f

/** 与 `values/colors.xml` 的 `cat_icon_bg` 一致；自适应图标不能直接当图片读，只能照着画。 */
private val CatIconBackground = Color(0xFFE8724C)

/** 已安装应用的图标。导入列表里用它区分「这是哪个应用」，读不到的图标回退成首字母方块。 */
@Composable
fun PackageIcon(
    packageName: String,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val pixels = with(density) { size.roundToPx() }.coerceAtLeast(1)
    val key = "$packageName@$pixels"
    val icon by produceState(initialValue = PackageIconCache.get(key), key1 = key) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) { loadPackageIcon(context, packageName, pixels) }
            if (loaded != null) PackageIconCache.put(key, loaded)
            value = loaded
        }
    }
    val bitmap = icon
    if (bitmap == null) {
        CatAvatar(url = null, name = label, size = size, modifier = modifier)
    } else {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(CatShape.all(size * 0.28f)),
        )
    }
}

private fun loadPackageIcon(context: Context, packageName: String, pixels: Int): ImageBitmap? =
    runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, pixels, pixels)
        drawable.draw(Canvas(bitmap))
        bitmap.asImageBitmap()
    }.getOrNull()

private object PackageIconCache {
    private const val LIMIT = 64
    private val entries = object : LinkedHashMap<String, ImageBitmap>(LIMIT, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
            size > LIMIT
    }

    fun get(key: String): ImageBitmap? = synchronized(entries) { entries[key] }

    fun put(key: String, icon: ImageBitmap) {
        synchronized(entries) { entries[key] = icon }
    }
}

/**
 * 设置项左侧的 30dp 图标徽标（prism_ui ListBadge）：主色 14% 圆角方块 + 主色 18dp 图标，
 * 让设置页每一行有 iOS 设置式的视觉锚点。
 */
@Composable
fun CatSettingBadge(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
    container: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
) {
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CatShape.all(8.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * 统一确认框（prism_ui AlertDialog）：34dp 连续圆角、悬浮层底色；普通确认的
 * 默认操作是主色填充胶囊，危险操作改为错误色文字按钮，取消是次要文字按钮。
 */
@Composable
fun CatConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    // 弹窗是独立 Window，采样主窗口内容层会错位/读空，弹窗内关闭玻璃采样走实色按钮。
    CompositionLocalProvider(LocalCatBackdrop provides null) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CatShape.alert,
        containerColor = catFloatingBarColor(),
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            if (destructive) {
                CatTextButton(
                    text = confirmText,
                    onClick = onConfirm,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                CatPrimaryButton(text = confirmText, onClick = onConfirm)
            }
        },
        dismissButton = {
            CatTextButton(
                text = "取消",
                onClick = onDismiss,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
    }
}

private fun avatarColors(name: String): List<Color> {
    val palette = listOf(
        listOf(Color(0xFFF7C6B4), Color(0xFFF1A48A)),
        listOf(Color(0xFFBFE3D5), Color(0xFF8FC8B4)),
        listOf(Color(0xFFF5DFAE), Color(0xFFE2BE7A)),
        listOf(Color(0xFFCBD9F4), Color(0xFF9FB6E4)),
        listOf(Color(0xFFE7CDE8), Color(0xFFCFA8D3)),
    )
    val index = (name.hashCode() and Int.MAX_VALUE) % palette.size
    return palette[index]
}

@Composable
fun StatusPill(
    text: String,
    container: Color,
    content: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CatShape.pill,
        color = container,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun ProgressBlock(
    received: Long,
    total: Long?,
    source: String,
    modifier: Modifier = Modifier,
) {
    val fraction = if (total != null && total > 0L) {
        (received.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    } else {
        null
    }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = source,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (fraction != null) {
                    // received=0 时 formatBytes 会返回「未知」，进度行读成「0% · 未知 / 10.7 MB」很怪，
                    // 有总大小时把已下字节明确写成 0 B。
                    val done = if (received <= 0L) "0 B" else formatBytes(received)
                    "${(fraction * 100).toInt()}%  ·  $done / ${formatBytes(total!!)}"
                } else {
                    formatBytes(received)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(modifier = Modifier.padding(top = 6.dp)) {
            val track = catBlockColor()
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = track,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = track,
                )
            }
        }
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    action: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Surface(
            shape = CatShape.all(22.dp),
            color = catBlockColor(),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(18.dp).size(30.dp),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (action != null) {
            Box(modifier = Modifier.padding(top = 18.dp)) { action() }
        }
    }
}

/**
 * 统一按钮体系（对齐 FlClash 胶囊按钮）：
 *
 * - [CatPrimaryButton]：主色填充胶囊（安装、更新、检查更新）；
 * - [CatSecondaryButton]：次级填充胶囊，底色取 raisedSurface（浅色白 / 深色 block）+ 发丝描边；
 * - [CatTextButton]：文字胶囊，仅用于弹窗按钮与行内操作；
 * - 纯图标操作统一用 40dp 圆形按钮，顶栏按钮在液态玻璃开启时自动变成玻璃圆片。
 */
/** prism_ui TonalButtonSize：bar 44dp、compact 32dp（应用内紧凑按钮取 34dp）。 */
val CatButtonHeight: Dp = 44.dp
val CatButtonHeightCompact: Dp = 34.dp

@Composable
fun CatPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    loading: Boolean = false,
    compact: Boolean = false,
) {
    val backdrop = LocalCatBackdrop.current
    if (enabled && !loading && backdrop != null && LocalLiquidGlass.current) {
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            tint = MaterialTheme.colorScheme.primary,
            height = if (compact) CatButtonHeightCompact else CatButtonHeight,
            horizontalPadding = if (compact) 14.dp else 20.dp,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimary) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatButtonLabel(text = text, icon = icon, loading = false)
                }
            }
        }
        return
    }
    Button(
        onClick = onClick,
        modifier = modifier.height(if (compact) CatButtonHeightCompact else CatButtonHeight),
        enabled = enabled && !loading,
        shape = CatShape.pill,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = if (compact) 14.dp else 20.dp),
    ) {
        CatButtonLabel(text = text, icon = icon, loading = loading)
    }
}

@Composable
fun CatSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    compact: Boolean = false,
    dropdown: Boolean = false,
) {
    val dark = MaterialTheme.colorScheme.isCatDark
    val backdrop = LocalCatBackdrop.current
    if (enabled && backdrop != null && LocalLiquidGlass.current) {
        LiquidButton(
            onClick = onClick,
            backdrop = backdrop,
            modifier = modifier,
            surfaceColor = catBlockColor(),
            height = if (compact) CatButtonHeightCompact else CatButtonHeight,
            horizontalPadding = if (compact) 14.dp else 18.dp,
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatButtonLabel(
                        text = text,
                        icon = icon,
                        loading = false,
                        dropdown = dropdown,
                        dropdownTint = MaterialTheme.colorScheme.onSurfaceVariant,
                        iconTint = if (dark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        return
    }
    Button(
        onClick = onClick,
        modifier = modifier.height(if (compact) CatButtonHeightCompact else CatButtonHeight),
        enabled = enabled,
        shape = CatShape.pill,
        colors = ButtonDefaults.buttonColors(
            containerColor = catBlockColor(),
            contentColor = MaterialTheme.colorScheme.onSurface,
            disabledContainerColor = catBlockColor().copy(alpha = 0.6f),
            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
        ),
        elevation = null,
        contentPadding = PaddingValues(horizontal = if (compact) 14.dp else 18.dp),
    ) {
        CatButtonLabel(
            text = text,
            icon = icon,
            loading = false,
            dropdown = dropdown,
            dropdownTint = MaterialTheme.colorScheme.onSurfaceVariant,
            iconTint = if (dark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun CatTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.height(CatButtonHeightCompact),
        enabled = enabled,
        shape = CatShape.pill,
        contentPadding = PaddingValues(horizontal = 12.dp),
        colors = ButtonDefaults.textButtonColors(
            contentColor = color,
            disabledContentColor = color.copy(alpha = 0.38f),
        ),
    ) {
        CatButtonLabel(text = text, icon = icon, loading = false)
    }
}

@Composable
fun CatSecondaryIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val shape = CatShape.pill
    // 顶栏不做玻璃材质：图标按钮也用普通实色底，和 prism/FlClash 的普通顶栏一致。
    Box(
        modifier = modifier
            .size(CatButtonHeight)
            .background(catBlockColor(), shape)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint.copy(alpha = if (enabled) 1f else 0.38f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
fun CatPrimaryIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Box(
        modifier = modifier
            .size(CatButtonHeight)
            .clip(CatShape.pill)
            .background(
                MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.38f),
                CatShape.pill,
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = if (enabled) 1f else 0.6f),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun CatButtonLabel(
    text: String,
    icon: ImageVector?,
    loading: Boolean,
    dropdown: Boolean = false,
    dropdownTint: Color = LocalContentColor.current,
    iconTint: Color = LocalContentColor.current,
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = LocalContentColor.current,
        )
    } else if (icon != null) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(17.dp),
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (loading || icon != null) Modifier.padding(start = 6.dp) else Modifier,
    )
    if (dropdown) {
        Icon(
            imageVector = Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            tint = dropdownTint,
            modifier = Modifier
                .padding(start = 2.dp)
                .size(18.dp),
        )
    }
}

enum class CatBannerTone { Info, Warning, Error }

/** 全应用统一的提示条：16dp 圆角 + 低饱和容器色。 */
@Composable
fun CatBanner(
    text: String,
    modifier: Modifier = Modifier,
    tone: CatBannerTone = CatBannerTone.Info,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val container = when (tone) {
        CatBannerTone.Info -> MaterialTheme.colorScheme.secondaryContainer
        CatBannerTone.Warning -> MaterialTheme.colorScheme.tertiaryContainer
        CatBannerTone.Error -> MaterialTheme.colorScheme.errorContainer
    }
    val content = when (tone) {
        CatBannerTone.Info -> MaterialTheme.colorScheme.onSecondaryContainer
        CatBannerTone.Warning -> MaterialTheme.colorScheme.onTertiaryContainer
        CatBannerTone.Error -> MaterialTheme.colorScheme.onErrorContainer
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CatShape.md,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (tone == CatBannerTone.Error) Icons.Outlined.ErrorOutline else Icons.Outlined.Info,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = content,
                modifier = Modifier.weight(1f).padding(start = 8.dp, top = 4.dp, bottom = 4.dp),
            )
            if (!actionText.isNullOrEmpty() && onAction != null) {
                CatTextButton(text = actionText, onClick = onAction, color = content)
            }
        }
    }
}

/**
 * 二级页面（详情、导入、关于）的返回栏：40dp 圆形返回按钮（液态玻璃开启时是玻璃圆片）+
 * 20sp 标题，与主页面的大标题形成清晰的层级差。
 */
@Composable
fun CatOverlayHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CatSecondaryIconButton(
            icon = Icons.AutoMirrored.Outlined.ArrowBack,
            contentDescription = "返回",
            onClick = onBack,
            modifier = Modifier.size(CatButtonHeight),
        )
        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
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
                )
            }
        }
    }
}

/**
 * FlClash 风格的填充输入框：16dp 圆角、次级表面底色、无描边（聚焦时主色细边）。
 * 搜索框、链接输入、镜像地址与弹窗表单统一用它，避免 Material 默认的紫色边框和 4dp 圆角。
 */
@Composable
fun CatTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = false,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    val dark = MaterialTheme.colorScheme.isCatDark
    val container = catBlockColor()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = singleLine,
        shape = CatShape.md,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                )
            }
        },
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        supportingText = supportingText?.let {
            {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        isError = isError,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        textStyle = MaterialTheme.typography.bodyLarge,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = container,
            unfocusedContainerColor = container,
            disabledContainerColor = container,
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = Color.Transparent,
            disabledBorderColor = Color.Transparent,
            errorBorderColor = MaterialTheme.colorScheme.error,
            focusedLabelColor = MaterialTheme.colorScheme.primary,
            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            cursorColor = MaterialTheme.colorScheme.primary,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
            focusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
            focusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            unfocusedSupportingTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
            errorSupportingTextColor = MaterialTheme.colorScheme.error,
            errorContainerColor = container,
        ),
    )
}

/**
 * FlClash Chip：36dp 胶囊筛选标签，选中时主色实心 + onPrimary 文字，
 * 未选中用卡片色底 + 次要文字（与 TonalButtonSize.section 对齐）。
 */
@Composable
fun CatFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val shape = CatShape.pill
    val bg = if (selected) MaterialTheme.colorScheme.primary else catCardColor()
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (selected) {
                    Modifier
                } else {
                    Modifier.border(
                        width = 0.75.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(
                            alpha = if (MaterialTheme.colorScheme.isCatDark) 0.5f else 0.8f,
                        ),
                        shape = shape,
                    )
                },
            )
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "未知"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var index = 0
    while (value >= 1024.0 && index < units.lastIndex) {
        value /= 1024.0
        index++
    }
    return if (index == 0) "$bytes B" else String.format(Locale.US, "%.1f %s", value, units[index])
}

fun formatDate(epochMs: Long?): String {
    if (epochMs == null || epochMs <= 0L) return ""
    return runCatching {
        Instant.ofEpochMilli(epochMs)
            .atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
    }.getOrDefault("")
}

fun shortDigest(hash: String?): String {
    if (hash.isNullOrBlank()) return "未知"
    return hash.replace(":", "").take(12) + "…"
}
