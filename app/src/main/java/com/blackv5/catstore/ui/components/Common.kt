package com.blackv5.catstore.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.blackv5.catstore.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CatCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.large
    if (LocalFloatingGlassUi.current) {
        // 悬浮玻璃风格：半透明底 + 细边 + 轻投影，卡片从背景里「浮」起来。
        Surface(
            modifier = modifier.fillMaxWidth().shadow(6.dp, shape, clip = false),
            shape = shape,
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
            tonalElevation = 0.dp,
            border = androidx.compose.foundation.BorderStroke(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            ),
            content = content,
        )
        return
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
        ),
        content = content,
    )
}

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
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = actions,
        )
    }
}

@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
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
            .clip(RoundedCornerShape(size * 0.32f))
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
                    .clip(RoundedCornerShape(size * 0.32f)),
            )
        }
    }
}

/**
 * Cat Store 自己的图标：珊瑚底 + 白猫剪影，和桌面启动图标同一份矢量。
 *
 * 关于页以前用 [CatAvatar]（首字母 + 渐变色块）占位，跟桌面上的猫头完全不是一个东西，
 * 看起来像两个应用。这里直接用启动图标的前景矢量，改图标时也只改一处。
 *
 * 前景矢量是 108×108 的自适应图层，系统会裁到中间约 72×72 的安全区再显示，所以这里
 * 按同样比例放大一点，视觉大小才和桌面图标一致（不放大就会明显偏小、留一圈空白）。
 */
@Composable
fun CatStoreIcon(
    modifier: Modifier = Modifier,
    size: Dp = 52.dp,
) {
    val shape = RoundedCornerShape(size * 0.3f)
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

/**
 * 已安装应用的图标。导入列表里用它区分「这是哪个应用」，读不到的图标回退成首字母方块。
 */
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
                .clip(RoundedCornerShape(size * 0.28f)),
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

/** 危险操作的统一确认框：长按删除这类不可撤销动作必须二次确认。 */
@Composable
fun CatConfirmDialog(
    title: String,
    message: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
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
            CatTextButton(
                text = confirmText,
                onClick = onConfirm,
                color = if (destructive) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.primary
                },
            )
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
        shape = CircleShape,
        color = container,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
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
                    "${(fraction * 100).toInt()}%  ·  ${formatBytes(received)} / ${formatBytes(total!!)}"
                } else {
                    formatBytes(received)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box(modifier = Modifier.padding(top = 6.dp)) {
            if (fraction != null) {
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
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
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        ) {
            androidx.compose.material3.Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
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
            Box(modifier = Modifier.padding(top = 16.dp)) { action() }
        }
    }
}

/**
 * 统一按钮体系：全应用只有三档，尺寸与圆角固定，避免同一操作在不同页面换一种样子。
 *
 * - [CatPrimaryButton]：每屏最多一个主操作（安装、更新、导入、保存）。
 * - [CatSecondaryButton]：并列或次一级操作（打开、关联、选择文件、重试）。
 * - [CatTextButton]：仅用于对话框取消、展开说明、横幅内联操作与危险操作。
 * - 纯图标操作统一用 [CatSecondaryIconButton] / [CatPrimaryIconButton]。
 */
val CatButtonHeight: Dp = 40.dp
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
    Button(
        onClick = onClick,
        modifier = modifier.height(if (compact) CatButtonHeightCompact else CatButtonHeight),
        enabled = enabled && !loading,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 18.dp),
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
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(if (compact) CatButtonHeightCompact else CatButtonHeight),
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 16.dp),
    ) {
        CatButtonLabel(text = text, icon = icon, loading = false, dropdown = dropdown)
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
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 10.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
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
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    OutlinedIconButton(
        onClick = onClick,
        modifier = modifier.size(CatButtonHeightCompact),
        enabled = enabled,
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp),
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
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.size(CatButtonHeight),
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
    ) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun CatButtonLabel(
    text: String,
    icon: ImageVector?,
    loading: Boolean,
    dropdown: Boolean = false,
) {
    if (loading) {
        CircularProgressIndicator(
            modifier = Modifier.size(14.dp),
            strokeWidth = 2.dp,
            color = LocalContentColor.current,
        )
    } else if (icon != null) {
        androidx.compose.material3.Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
        )
    }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (loading || icon != null) Modifier.padding(start = 6.dp) else Modifier,
    )
    if (dropdown) {
        // 点开是菜单的按钮：末尾一枚向下箭头，否则它的样子和「执行动作」的按钮完全一样。
        androidx.compose.material3.Icon(
            imageVector = Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier
                .padding(start = 2.dp)
                .size(16.dp),
        )
    }
}

enum class CatBannerTone { Info, Warning, Error }

/** 全应用统一的提示条：一段说明 + 可选的内联操作，不再各页各写一种 Surface。 */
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
        shape = MaterialTheme.shapes.medium,
        color = container,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.Icon(
                imageVector = if (tone == CatBannerTone.Error) Icons.Rounded.ErrorOutline else Icons.Rounded.Info,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = content,
                modifier = Modifier.weight(1f).padding(start = 8.dp),
            )
            if (!actionText.isNullOrEmpty() && onAction != null) {
                CatTextButton(text = actionText, onClick = onAction, color = content)
            }
        }
    }
}

/** 二级页面（详情、导入、关于）统一的返回栏，标题字号与主页面一致。 */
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
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            androidx.compose.material3.Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
            )
        }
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
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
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
