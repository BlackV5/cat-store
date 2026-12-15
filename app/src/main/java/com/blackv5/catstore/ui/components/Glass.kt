package com.blackv5.catstore.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.ui.theme.catCardColor
import com.blackv5.catstore.ui.theme.isCatDark
import dev.chrisbanes.haze.HazeDefaults
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * 毛玻璃（Haze）的接入点。
 *
 * Haze 的工作原理是「把某一层内容录进 GraphicsLayer，再用 RenderEffect 做高斯模糊贴在浮层背后」，
 * 所以必须有「内容层」和「浮层」两个角色：
 * - 页面列表挂 [catHazeSource]，成为模糊源；
 * - 底部玻璃导航栏 / 顶栏玻璃按钮挂 [catLiquidGlass]，把背后的内容模糊后画在自己下面。
 *
 * 平台差异：真实模糊需要 Android 12（API 31）的 RenderEffect。更低版本
 * [HazeDefaults.blurEnabled] 返回 false，此时直接把源状态置空，浮层退化成不透明底色 ——
 * 不会出现「半透明但没模糊」导致文字压在图上的可读性问题。
 */
val LocalCatHaze = compositionLocalOf<HazeState?> { null }

/**
 * 全局「液态玻璃」开关（对应 FlClash 的 Liquid Glass）。
 *
 * 打开时底部悬浮导航栏和顶栏图标按钮使用 Haze 真实模糊 + 高光描边的玻璃材质；
 * 关闭时它们退回普通的实色浮层（与 FlClash 关闭液态玻璃后的观感一致）。
 * 卡片与页面本身保持 FlClash 的层级表面，不做半透明处理 —— 玻璃只出现在浮层控件上。
 */
val LocalLiquidGlass = compositionLocalOf { true }

/** 液态玻璃的「极致」档：更厚的模糊、更亮的边缘高光。只在 [LocalLiquidGlass] 为 true 时有意义。 */
val LocalLiquidGlassUltra = compositionLocalOf { false }

@Composable
fun rememberCatHazeState(): HazeState? {
    if (!HazeDefaults.blurEnabled()) return null
    return rememberHazeState(blurEnabled = true)
}

/** 标记「这一层可以被玻璃采样」。没有开玻璃时是空操作。 */
@Composable
fun Modifier.catHazeSource(): Modifier {
    val state = LocalCatHaze.current ?: return this
    return hazeSource(state)
}

/**
 * 液态玻璃材质（对齐 prism_ui `LiquidGlassStyle.pill` 与 iOS 26 的观感）：
 *
 * 1. 外部柔和投影（shadow 8%，大半径，低透明度，避免「脏」）；
 * 2. Haze 高斯模糊 + 低噪点，底色保持高透：浅色是 58% 的 #F4F4F4（0x93F4F4F4），
 *    深色是 48% 的抬升表面（surfaceContainer 提亮 7 tone，接近 surfaceContainerHigh）；
 * 3. 细高光描边（hairline 约 0.35）：顶部亮、底部淡的垂直渐变，模拟玻璃边缘的全反射；
 * 4. 顶部内侧一层极淡的镜面高光，让玻璃有厚度而不遮住下方内容。
 *
 * [blurRadius] 默认 16dp：prism_ui 药丸玻璃的 hazeBlur 是 15.6；
 * [noise] 保留 0.10 的细微颗粒，既不会像之前逐帧闪烁，也避免纯黑的模糊看起来像塑料。
 */
@Composable
fun Modifier.catLiquidGlass(
    shape: Shape,
    tintAlpha: Float? = null,
    blurRadius: Dp = 16.dp,
    rimStrength: Float = 1f,
    shadowElevation: Dp = 8.dp,
    noise: Float = 0.10f,
): Modifier {
    val state = LocalCatHaze.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val card = catCardColor()
    val glassTint = if (dark) {
        scheme.surfaceContainerHigh.copy(alpha = tintAlpha ?: 0.48f)
    } else {
        Color(0xFFF4F4F4).copy(alpha = tintAlpha ?: 0.58f)
    }.let { if (ultra) it.copy(alpha = (it.alpha + 0.07f).coerceAtMost(0.82f)) else it }
    val effectiveBlur = if (ultra) blurRadius * 1.45f else blurRadius
    val effectiveRim = rimStrength * if (ultra) 1.25f else 1f
    val effectiveElevation = if (ultra) shadowElevation * 1.35f else shadowElevation
    var modifier = this
    if (effectiveElevation > 0.dp) {
        modifier = modifier.shadow(
            elevation = effectiveElevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.10f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.10f),
        )
    }
    modifier = modifier.clip(shape)
    modifier = if (state != null) {
        modifier.hazeEffect(state = state) {
            backgroundColor = glassTint
            this.blurRadius = effectiveBlur
            noiseFactor = noise
            tints = listOf(
                HazeTint(
                    if (dark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.14f),
                ),
            )
            fallbackTint = HazeTint(card.copy(alpha = 0.97f))
        }
    } else {
        modifier.background(card.copy(alpha = 0.96f))
    }
    // prism_ui 药丸玻璃 hairline = 0.35（浅色）/ rim = 0.35（深色）。
    val rim = if (dark) 0.36f * effectiveRim else 0.52f * effectiveRim
    val sheen = (if (dark) 0.04f else 0.07f) * if (ultra) 1.5f else 1f
    return modifier
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = rim),
                0.5f to Color.White.copy(alpha = rim * 0.22f),
                1f to Color.White.copy(alpha = rim * 0.12f),
            ),
            shape = shape,
        )
        .drawWithContent {
            drawContent()
            // 顶部镜面高光：只在顶部薄薄一层，向下迅速消失。
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = sheen),
                    0.42f to Color.Transparent,
                    startY = 0f,
                    endY = size.height,
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, size.height),
            )
        }
}

/**
 * 带 FlClash 风格顶栏的列表页骨架。
 *
 * 页面使用层级表面（浅色灰底、深色近黑底），顶栏和页面同色、不描边也不加投影；
 * 内容列表从顶栏下方 12dp 开始，顶栏高度用 [onSizeChanged] 量出来回填内边距，
 * 这样标题 / 返回栏怎么变都不用手写魔数高度。
 *
 * 沉浸式：顶栏铺到状态栏下面（内容靠 [statusBarsPadding] 让位），列表底部额外让出
 * 导航栏高度，否则最后一项会被小横条盖住。
 */
@Composable
fun CatGlassScreen(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    topPadding: Dp = 4.dp,
    bottomPadding: Dp = 128.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    content: LazyListScope.() -> Unit,
) {
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeight = with(density) { headerHeightPx.toDp() }
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 横滑分页时页面会离开组合；用 saveable 的列表状态，滑回来还是原来的滚动位置。
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val pageColor = MaterialTheme.colorScheme.background

    Box(modifier.fillMaxSize().background(pageColor)) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().catHazeSource(),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topPadding + headerHeight,
                bottom = bottomPadding + navigationBarHeight,
            ),
            verticalArrangement = verticalArrangement,
            content = content,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { headerHeightPx = it.height }
                .background(pageColor)
                .statusBarsPadding(),
        ) {
            header()
        }
    }
}
