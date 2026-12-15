package com.blackv5.catstore.ui.components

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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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
 * - 页面内容挂 [catHazeSource]，成为模糊源；
 * - 顶部栏挂 [catGlass]，把背后的内容模糊后画在自己下面。
 *
 * 平台差异：真实模糊需要 Android 12（API 31）的 RenderEffect。更低版本
 * [HazeDefaults.blurEnabled] 返回 false，此时直接把源状态置空，浮层退化成不透明底色 ——
 * 不会出现「半透明但没模糊」导致文字压在图上的可读性问题。
 */
val LocalCatHaze = compositionLocalOf<HazeState?> { null }

/**
 * 全局「悬浮玻璃」界面风格开关（由设置页切换）。
 *
 * 标准风格里顶栏贴着屏幕顶边、卡片不透明；打开后顶栏变成四角圆润的悬浮磨砂面板，
 * 卡片带半透明底色、细高光边与阴影，底部导航固定为悬浮玻璃形态。
 */
val LocalFloatingGlassUi = compositionLocalOf { false }

/** 悬浮玻璃面板：外投影 + 裁剪磨砂 + 高光描边。 */
@Composable
fun Modifier.catFloatingGlassPanel(
    shape: Shape,
    alpha: Float = 0.58f,
    elevation: Dp = 10.dp,
    blur: Boolean = true,
): Modifier = this
    .shadow(elevation = elevation, shape = shape, clip = false)
    .catGlass(shape = shape, alpha = alpha, blur = blur)
    .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)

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
 * 玻璃材质：裁剪 → 模糊 → 底色。
 *
 * 顺序不能反：clip 必须在 hazeEffect 之前，否则模糊结果是个不带圆角的方块。
 *
 * [blur] 为 false 时只画半透明底色，不挂 RenderEffect —— 底部导航这种「一直压在滚动内容上方」
 * 的浮层用它：模糊层每帧都要跟着源内容重新录制，滚动时会出现明暗跳变（闪烁），
 * 而静止的半透明材质同样有磨砂观感，且不会掉帧。
 */
@Composable
fun Modifier.catGlass(
    shape: Shape = RoundedCornerShape(0.dp),
    radius: Dp = 24.dp,
    alpha: Float = 0.62f,
    blur: Boolean = true,
): Modifier {
    val state = LocalCatHaze.current
    val surface = MaterialTheme.colorScheme.surface
    val background = MaterialTheme.colorScheme.background
    var modifier = this.clip(shape)
    modifier = if (state != null && blur) {
        modifier.hazeEffect(state) {
            backgroundColor = surface.copy(alpha = alpha)
            blurRadius = radius
            // 噪点是逐帧叠加的纹理，滚动时会被读成「闪」；玻璃本身靠模糊就够，这里关掉。
            noiseFactor = 0f
            tints = listOf(HazeTint(background.copy(alpha = 0.16f)))
            fallbackTint = HazeTint(surface.copy(alpha = 0.97f))
        }
    } else {
        modifier.background(surface.copy(alpha = if (blur) 0.98f else 0.93f))
    }
    return modifier
}

/**
 * 带「毛玻璃顶栏」的列表页骨架：列表是模糊源，顶栏浮在它上面。
 *
 * 顶栏高度用 [onSizeChanged] 量出来，再回填列表的顶部内边距 —— 这样顶栏内容（标题 + 副标题、
 * 或返回栏）怎么变都不用手写魔数高度。
 *
 * 沉浸式：顶栏玻璃一直画到状态栏下面（内容靠 [statusBarsPadding] 让位），列表底部额外让出
 * 导航栏高度，否则最后一项会被小横条盖住。
 */
@Composable
fun CatGlassScreen(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    topPadding: Dp = 2.dp,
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

    val floatingUi = LocalFloatingGlassUi.current
    Box(modifier.fillMaxSize()) {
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
                .then(
                    if (floatingUi) {
                        // 悬浮风格：面板四周留白、浮在状态栏下方，高度里含状态栏让位，
                        // 列表顶部内边距同样取这个测量值，标题不会被面板压住。
                        Modifier
                            .padding(horizontal = 14.dp)
                            .statusBarsPadding()
                            .padding(top = 8.dp, bottom = 6.dp)
                    } else {
                        Modifier
                    },
                ),
        ) {
            if (floatingUi) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .catFloatingGlassPanel(shape = RoundedCornerShape(26.dp), alpha = 0.6f, elevation = 10.dp),
                ) {
                    header()
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .catGlass(shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp), alpha = 0.66f),
                ) {
                    // 玻璃覆盖状态栏区域，内容下移，观感上「顶栏是透明的」。
                    Box(modifier = Modifier.statusBarsPadding()) {
                        header()
                    }
                }
            }
        }
    }
}

/**
 * 浮在滚动内容之上的不透明材质（底部导航用）。
 *
 * 不用模糊：底部导航会在滑动过程中反复重新录制模糊层，表现为连续闪烁；
 * 这里用轻微透明的 surface + 顶部发丝线，观感接近磨砂且完全静止。
 */
@Composable
fun Modifier.catQuietGlass(shape: Shape = RoundedCornerShape(0.dp)): Modifier {
    val surface = MaterialTheme.colorScheme.surface
    val outline = MaterialTheme.colorScheme.outlineVariant
    return this
        .clip(shape)
        .background(surface.copy(alpha = 0.94f))
        .border(1.dp, outline.copy(alpha = 0.55f), shape)
}
