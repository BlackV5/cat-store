package com.blackv5.catstore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
 * - 顶部栏 / 底部导航挂 [catGlass]，把背后的内容模糊后画在自己下面。
 *
 * 平台差异：真实模糊需要 Android 12（API 31）的 RenderEffect。更低版本
 * [HazeDefaults.blurEnabled] 返回 false，此时直接把源状态置空，浮层退化成不透明底色 ——
 * 不会出现「半透明但没模糊」导致文字压在图上的可读性问题。
 */
val LocalCatHaze = compositionLocalOf<HazeState?> { null }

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
 */
@Composable
fun Modifier.catGlass(
    shape: Shape = RoundedCornerShape(0.dp),
    radius: Dp = 24.dp,
    alpha: Float = 0.62f,
): Modifier {
    val state = LocalCatHaze.current
    val surface = MaterialTheme.colorScheme.surface
    val background = MaterialTheme.colorScheme.background
    var modifier = this.clip(shape)
    modifier = if (state != null) {
        modifier.hazeEffect(state) {
            backgroundColor = surface.copy(alpha = alpha)
            blurRadius = radius
            noiseFactor = 0.03f
            tints = listOf(HazeTint(background.copy(alpha = 0.16f)))
            fallbackTint = HazeTint(surface.copy(alpha = 0.97f))
        }
    } else {
        modifier.background(surface.copy(alpha = 0.98f))
    }
    return modifier
}

/**
 * 带「毛玻璃顶栏」的列表页骨架：列表是模糊源，顶栏浮在它上面。
 *
 * 顶栏高度用 [onSizeChanged] 量出来，再回填列表的顶部内边距 —— 这样顶栏内容（标题 + 副标题、
 * 或返回栏）怎么变都不用手写魔数高度。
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
    val haze = LocalCatHaze.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeight = with(density) { headerHeightPx.toDp() }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().catHazeSource(),
            contentPadding = PaddingValues(
                start = horizontalPadding,
                end = horizontalPadding,
                top = topPadding + headerHeight,
                bottom = bottomPadding,
            ),
            verticalArrangement = verticalArrangement,
            content = content,
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { headerHeightPx = it.height }
                .catGlass(shape = RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp), alpha = 0.66f),
        ) {
            header()
        }
        // 避免 haze 未启用时列表第一项被顶栏压住时看不出边界
        if (haze == null) Box(Modifier.fillMaxSize())
    }
}
