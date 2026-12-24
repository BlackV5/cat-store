package com.blackv5.catstore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.ui.theme.isCatDark
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.rememberCanvasBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule

/**
 * 液态玻璃（AndroidLiquidGlass / Backdrop 2.x）的接入点。
 *
 * 根布局先把「页面内容层」用 `Modifier.layerBackdrop(backdrop)` 录进一张图层，浮在上面的
 * 玻璃控件（底栏、按钮、开关、提示条）再用 `Modifier.drawBackdrop(backdrop, ...)` 把这张图层
 * 读回来，经过 `vibrancy()` + `blur()` + `lens()` 折射后叠到胶囊形状上。
 * 组件实现全部来自 Kyant0/AndroidLiquidGlass，见 [com.blackv5.catstore.ui.liquid]。
 */
val LocalCatBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * 全局「液态玻璃」开关。打开时悬浮底栏、按钮、开关、提示条使用真实模糊 + 折射的玻璃材质；
 * 关闭时它们退回普通的实色胶囊。顶栏始终是普通实色。
 */
val LocalLiquidGlass = compositionLocalOf { true }

/** 液态玻璃的「极致」档：模糊与折射强度乘以 0.8485（对应原先 prism 的 haze 混合档位）。 */
val LocalLiquidGlassUltra = compositionLocalOf { false }

/**
 * 内容层内部的玻璃控件（按钮 / 开关）的采样源。
 *
 * 根内容层（[LocalCatBackdrop]）由 `layerBackdrop` 录制，录制范围内的控件不能反向采样同一个
 * backdrop（会读到上一帧或把自己录进去），所以内容层里统一换成「页面底色的纯色画布」作为
 * 采样源：可交互高光、按压弹性、投影都照常生效，只是 blur / lens 作用在纯色上。
 */
@Composable
fun rememberCatSurfaceBackdrop(): Backdrop {
    val pageColor = MaterialTheme.colorScheme.background
    return rememberCanvasBackdrop { drawRect(pageColor) }
}

/**
 * 页面骨架：不透明顶栏 + 可滚动列表。
 *
 * 顶栏保持普通实色（页面底色），不做玻璃材质；列表紧接在顶栏下面，
 * 滚动位置用 saveable 的 [LazyListState] 保存，横滑切页回来仍停在原处。
 * 底部额外让出导航栏高度，避免最后一项被手势条盖住。
 */
@Composable
fun CatGlassScreen(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    topPadding: Dp = 4.dp,
    bottomPadding: Dp = 128.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    listState: LazyListState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() },
    floatingAction: (@Composable BoxScope.() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pageColor = MaterialTheme.colorScheme.background

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(pageColor)
            // 软键盘弹出时把内容顶到键盘上方（搜索页 / 页内搜索都能滚到结果）。
            .imePadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(pageColor)
                    .statusBarsPadding(),
            ) {
                header()
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = topPadding,
                    bottom = bottomPadding + navigationBarHeight,
                ),
                verticalArrangement = verticalArrangement,
                content = content,
            )
        }
        floatingAction?.invoke(this)
    }
}

/**
 * 悬浮玻璃提示条（Snackbar）：照搬 AndroidLiquidGlass 的液态玻璃胶囊参数
 * （vibrancy + blur 8dp + lens 24/24dp），采样根内容层；关闭液态玻璃时退回半透明实色胶囊。
 */
@Composable
fun CatGlassSnackbar(
    message: String,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalCatBackdrop.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val intensity = if (ultra) 0.8485f else 1f
    val capsule = Capsule()
    val container = if (dark) Color(0xFF121212).copy(0.4f) else Color(0xFFFAFAFA).copy(0.4f)
    val solid = if (dark) Color(0xFF242424).copy(alpha = 0.9f) else Color(0xFFFAFAFA).copy(alpha = 0.94f)
    val background = if (backdrop != null && LocalLiquidGlass.current) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { capsule },
            effects = {
                vibrancy()
                blur(8.dp.toPx() * intensity)
                lens(24.dp.toPx() * intensity, 24.dp.toPx() * intensity)
            },
            onDrawSurface = { drawRect(container) },
        )
    } else {
        Modifier.background(solid, capsule)
    }
    Box(
        modifier = modifier
            .widthIn(max = 420.dp)
            .then(background)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}
