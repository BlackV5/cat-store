package com.blackv5.catstore.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.ui.theme.catDarkGlassTint
import com.blackv5.catstore.ui.theme.isCatDark
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.shadow.Shadow

/**
 * 液态玻璃（Backdrop / AndroidLiquidGlass）的接入点。
 *
 * 原理和 Haze 类似但更进一步：根布局先把「页面内容层」用 `Modifier.layerBackdrop(backdrop)`
 * 录进一张 [androidx.compose.ui.graphics.layer.GraphicsLayer]，浮在上面的玻璃控件再用
 * `Modifier.drawBackdrop(backdrop, ...)` 把这张图层读回来，经过
 * 1. `blur` 高斯模糊；
 * 2. `lens` AGSL 折射镜片（圆角处把背景压缩变形，带色散，呈现真实的水滴/玻璃厚度）；
 * 3. `Highlight` 库内高光着色器（边缘反光）；
 * 4. `Shadow` 软投影 + `onDrawSurface` 叠一层半透明底色；
 * 最后才画玻璃自己的内容（图标、文字）。所以列表从悬浮底栏下面滚过时，底栏里的内容会真的被
 * 扭曲、模糊、染色，而不是单纯盖一块半透明色。
 *
 * 平台差异：模糊需要 API 31+ 的 RenderEffect，折射镜片需要 API 33+ 的 AGSL RuntimeShader。
 * 低版本上库会自动跳过不支持的效果，只剩半透明底色 + 高光，不会闪退也不会花屏。
 *
 * 注意：被 [Modifier.layerBackdrop] 录制的内容层「内部」不能再反向采样同一个 backdrop
 * （会读到自己上一帧或空白），只有浮在内容层之上的控件（底栏、提示条）才用 [catLiquidGlass]。
 */
val LocalCatBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 全局「液态玻璃」开关（对应 FlClash 的 Liquid Glass）。
 *
 * 打开时底部悬浮导航栏和提示条使用真实模糊 + 折射的玻璃材质；
 * 关闭时它们退回普通的实色浮层（与 FlClash 关闭液态玻璃后的观感一致）。顶栏始终是普通实色。
 */
val LocalLiquidGlass = compositionLocalOf { true }

/** 液态玻璃的「极致」档：对应 prism 的 haze 混合（比标准档更通透、轮廓更清楚，不做色散）。 */
val LocalLiquidGlassUltra = compositionLocalOf { false }

/** prism_ui `LiquidGlassStyle.pill` 的底色：浅色 #93F4F4F4（约 58%），深色是 surfaceContainer 抬 7 阶后 48%。 */
@Composable
private fun catGlassTint(dark: Boolean, tintAlpha: Float?): Color {
    val scheme = MaterialTheme.colorScheme
    val base = if (dark) catDarkGlassTint(scheme) else Color(0xFFF4F4F4)
    return base.copy(alpha = tintAlpha ?: if (dark) 0.48f else 0.576f)
}

/**
 * 真正的液态玻璃（对齐 FlClash / prism_ui 的 `LiquidGlassStyle.pill`）：
 * 采样 [backdrop] 背后的内容，先按 prism 的药丸规格处理再叠一层半透明底色：
 * - 高斯模糊：标准档为单层 15.6dp 雾化；极致档是 prism 的 haze 混合（0.72 宽雾 + 0.28 轻霜），
 *   等效模糊更轻，轮廓更清晰，**不做色散**（pill 样式 dispersion 为 0，FlClash 的底栏也没有彩虹边）。
 * - 饱和度 2.1（浅）/ 1.925（深）做鲜艳化，亮度只轻微抬一点。
 * - 边缘折射沿用 prism 的倒角参数（bevel 20dp、refraction 60dp 截到胶囊半高）；
 *   不做 Backdrop 自带的高光环（它是不分上下的整圈亮边，prism 只在上下沿有 0.35 的柔光）。
 * - 底色之上自己画 prism 的上下沿高光（`rim` 0.35、约 2dp 内沿、向圆头自然淡出）
 *   与浅色下的细暗线（hairline 0.35）。
 *
 * [shape] 会同时作为裁切形状和镜片折射的圆角轮廓，必须是圆角类形状
 * （`CircleShape` / `RoundedCornerShape` / kyant shapes 的 `Capsule` 等）；
 * 自定义的 [com.blackv5.catstore.ui.theme.CatShape] 超椭圆无法给 AGSL 折射提供圆角半径，不要传进来。
 */
@Composable
fun Modifier.catLiquidGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    tintAlpha: Float? = null,
    blurRadius: Dp = 15.6.dp,
    lensHeight: Dp = 20.dp,
    lensAmount: Dp = 31.dp,
    shadowElevation: Dp = 10.dp,
    tint: Color = Color.Unspecified,
    rim: Float = 0.35f,
): Modifier {
    val dark = MaterialTheme.colorScheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val glassTint = if (tint.isSpecified) tint else catGlassTint(dark, tintAlpha)
    // prism 的极致档：28% 轻霜 + 72% 宽雾，看起来比标准档更通透、轮廓更清楚。
    val frost = if (ultra) blurRadius * 0.58f else blurRadius
    val rimColor = Color.White
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(frost.toPx())
            colorControls(
                brightness = if (dark) 0.01f else 0.03f,
                contrast = if (dark) -0.10f else 0.08f,
                saturation = if (dark) 1.925f else 2.1f,
            )
            lens(
                refractionHeight = lensHeight.toPx(),
                refractionAmount = lensAmount.toPx(),
                depthEffect = false,
                chromaticAberration = false,
            )
        },
        highlight = null,
        shadow = if (shadowElevation > 0.dp) {
            {
                // prism 底栏是宽而软的落影：blur 24 / offset y8 / 浅 8%、深 24%。
                Shadow(
                    radius = shadowElevation * 2.4f,
                    offset = DpOffset(0.dp, shadowElevation * 0.8f),
                    color = Color.Black.copy(alpha = if (dark) 0.24f else 0.08f),
                )
            }
        } else {
            null
        },
        onDrawSurface = {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            clipPath(path) {
                drawPath(path, glassTint)
                // 上下沿柔光：prism 只在接近水平边（normal.y²）的地方点亮，圆头两侧自然归零。
                if (rim > 0f) {
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            0f to rimColor.copy(alpha = rim),
                            0.22f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1f to rimColor.copy(alpha = rim),
                        ),
                        style = Stroke(width = 2.4.dp.toPx()),
                    )
                }
                // 浅色玻璃的细暗线（hairline 0.35，prism 只在浅色 pill 上画）。
                if (!dark) {
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.07f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
        },
    )
}

/**
 * 页面骨架：不透明顶栏 + 可滚动列表。
 *
 * 顶栏按 FlClash 的做法保持普通实色（页面底色），不做玻璃材质；列表紧接在顶栏下面，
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
    content: LazyListScope.() -> Unit,
) {
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 横滑分页时页面会离开组合；用 saveable 的列表状态，滑回来还是原来的滚动位置。
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val pageColor = MaterialTheme.colorScheme.background

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pageColor),
    ) {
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
}

/**
 * 悬浮玻璃提示条（Snackbar）：一条浮在页面与底栏之上的液态玻璃胶囊，
 * 采样根内容层（[LocalCatBackdrop]）做模糊 + 轻微折射；关闭液态玻璃时退回半透明实色胶囊。
 */
@Composable
fun CatGlassSnackbar(
    message: String,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalCatBackdrop.current
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.isCatDark
    val capsule = CircleShape
    val solid = if (dark) Color(0xFF242424).copy(alpha = 0.78f) else Color(0xFFFAFAFA).copy(alpha = 0.80f)
    val background = if (backdrop != null && LocalLiquidGlass.current) {
        Modifier.catLiquidGlass(
            backdrop = backdrop,
            shape = capsule,
            tint = solid,
            blurRadius = 18.dp,
            lensHeight = 14.dp,
            lensAmount = 18.dp,
            shadowElevation = 10.dp,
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
