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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.blackv5.catstore.ui.theme.catCardColor
import com.blackv5.catstore.ui.theme.isCatDark
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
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
 * （会读到自己上一帧或空白），所以页面内的玻璃小按钮走 [catGlassSurface] 的装饰版本，
 * 只有浮在内容层之上的控件（底栏、弹层）才用 [catLiquidGlass]。
 */
val LocalCatBackdrop = staticCompositionLocalOf<LayerBackdrop?> { null }

/**
 * 全局「液态玻璃」开关（对应 FlClash 的 Liquid Glass）。
 *
 * 打开时底部悬浮导航栏和顶栏图标按钮使用真实模糊 + 折射的玻璃材质；
 * 关闭时它们退回普通的实色浮层（与 FlClash 关闭液态玻璃后的观感一致）。
 */
val LocalLiquidGlass = compositionLocalOf { true }

/** 液态玻璃的「极致」档：更厚的模糊、更强的折射与高光、色散。只在 [LocalLiquidGlass] 为 true 时有意义。 */
val LocalLiquidGlassUltra = compositionLocalOf { false }

/** prism_ui pill 玻璃的底色：浅色 #F4F4F4 58%，深色抬升表面 48%；极致档再加 7% 不透明度。 */
@Composable
private fun catGlassTint(dark: Boolean, ultra: Boolean, tintAlpha: Float?): Color {
    val scheme = MaterialTheme.colorScheme
    val base = if (dark) {
        scheme.surfaceContainerHigh.copy(alpha = tintAlpha ?: 0.48f)
    } else {
        Color(0xFFF4F4F4).copy(alpha = tintAlpha ?: 0.58f)
    }
    return if (ultra) base.copy(alpha = (base.alpha + 0.07f).coerceAtMost(0.82f)) else base
}

/**
 * 真正的液态玻璃：采样 [backdrop] 背后的内容，依次做模糊、镜片折射、高光描边、软投影，
 * 再铺一层半透明底色（[onDrawSurface]）。
 *
 * [shape] 会同时作为裁切形状和镜片折射的圆角轮廓，必须是圆角类形状
 * （`CircleShape` / `RoundedCornerShape` / kyant shapes 的 `Capsule` 等）；
 * 自定义的 [com.blackv5.catstore.ui.theme.CatShape] 超椭圆无法给 AGSL 折射提供圆角半径，不要传进来。
 *
 * @param blurRadius 高斯模糊半径（prism_ui hazeBlur 15.6dp；极致档 ×1.45）
 * @param lensHeight 镜片边缘的折射高度（影响圆角附近弯曲的范围，单位 dp）
 * @param lensAmount 折射偏移量（越大背景被拉得越弯，单位 dp）
 * @param shadowElevation 玻璃悬浮高度：换算成库的 Shadow 半径与偏移
 * @param tint 覆盖底色（例如选中镜头想做淡染色时传入）；不传用主题推导的玻璃底色
 */
@Composable
fun Modifier.catLiquidGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    tintAlpha: Float? = null,
    blurRadius: Dp = 14.dp,
    lensHeight: Dp = 22.dp,
    lensAmount: Dp = 26.dp,
    shadowElevation: Dp = 10.dp,
    tint: Color = Color.Unspecified,
): Modifier {
    val dark = MaterialTheme.colorScheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val glassTint = if (tint.isSpecified) tint else catGlassTint(dark, ultra, tintAlpha)
    val blurScale = if (ultra) 1.45f else 1f
    val lensScale = if (ultra) 1.35f else 1f
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(blurRadius.toPx() * blurScale)
            // prism_ui pill 玻璃的鲜艳化：背景饱和度拉到约 2 倍，暗色略压对比、亮色略提对比。
            colorControls(
                brightness = if (dark) 0.02f else 0.05f,
                contrast = if (dark) -0.15f else 0.2f,
                saturation = if (dark) 1.925f else 2.1f,
            )
            lens(
                refractionHeight = lensHeight.toPx() * lensScale,
                refractionAmount = lensAmount.toPx() * lensScale,
                depthEffect = ultra,
                chromaticAberration = ultra,
            )
        },
        highlight = {
            Highlight(
                width = if (ultra) 0.9.dp else 0.6.dp,
                alpha = if (dark) 0.55f else 0.85f,
            )
        },
        shadow = if (shadowElevation > 0.dp) {
            {
                Shadow(
                    radius = shadowElevation * 1.8f,
                    offset = DpOffset(0.dp, shadowElevation * 0.55f),
                    color = Color.Black.copy(alpha = if (dark) 0.36f else 0.16f),
                )
            }
        } else {
            null
        },
        onDrawSurface = {
            drawRect(glassTint)
            // 极致档再加一层顶部镜面渐变，让玻璃看起来更厚。
            if (ultra) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (dark) 0.10f else 0.16f),
                        0.55f to Color.Transparent,
                    ),
                )
            }
        },
    )
}

/**
 * 页面内容层内部的「装饰版」玻璃（顶栏圆形图标按钮等）：不采样背景，只用
 * 半透明底色 + 顶部渐变高光描边 + 软投影模拟 prism_ui 药丸玻璃的观感。
 *
 * 内容层内部不能反向采样 [LocalCatBackdrop]（正在被录制的图层读不到自己），
 * 而顶栏按钮背后本来就是纯色页面底，模糊与否观感差别很小，因此不值得为它再录一层。
 */
@Composable
fun Modifier.catGlassSurface(
    shape: Shape,
    shadowElevation: Dp = 5.dp,
    rimStrength: Float = 0.85f,
): Modifier {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val glassTint = catGlassTint(dark, ultra, null)
    val rim = (if (dark) 0.36f else 0.52f) * rimStrength * if (ultra) 1.25f else 1f
    var modifier = this
    if (shadowElevation > 0.dp) {
        modifier = modifier.shadow(
            elevation = if (ultra) shadowElevation * 1.35f else shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.10f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.10f),
        )
    }
    return modifier
        .clip(shape)
        .background(glassTint, shape)
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = rim),
                0.5f to Color.White.copy(alpha = rim * 0.25f),
                1f to Color.White.copy(alpha = rim * 0.12f),
            ),
            shape = shape,
        )
}

/**
 * 带悬浮玻璃顶栏的列表页骨架。
 *
 * 顶栏在液态玻璃开启时是一块**悬浮玻璃面板**（Backdrop）：列表先通过 `layerBackdrop`
 * 录进本页专属的采样层，顶栏用 `drawBackdrop` 取回来做模糊 + 圆角折射 + 高光 + 投影，
 * 所以列表向上滚时，条目会从顶栏的玻璃后面模糊、扭曲地透出来；关闭液态玻璃时退回
 * 贴顶的不透明顶栏。顶栏高度用 [onSizeChanged] 量出来回填列表顶部内边距，
 * 这样标题 / 返回栏怎么变都不用手写魔数高度。
 *
 * 沉浸式：玻璃顶栏让出状态栏高度后带 12dp 左右留白悬浮在列表上方，列表底部额外让出
 * 导航栏高度，否则最后一项会被小横条盖住。
 *
 * [glassHeader] 传 false 可强制某个页面用不透明顶栏（例如全屏表单）。
 */
@Composable
fun CatGlassScreen(
    header: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 20.dp,
    topPadding: Dp = 4.dp,
    bottomPadding: Dp = 128.dp,
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(10.dp),
    glassHeader: Boolean = true,
    content: LazyListScope.() -> Unit,
) {
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val headerHeight = with(density) { headerHeightPx.toDp() }
    val navigationBarHeight = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // 横滑分页时页面会离开组合；用 saveable 的列表状态，滑回来还是原来的滚动位置。
    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
    val pageColor = MaterialTheme.colorScheme.background
    // 每页自己的采样层：只录本页列表，供本页顶栏玻璃采样；与根部的底栏采样层互不干扰。
    val glass = glassHeader && LocalLiquidGlass.current
    val backdrop = rememberLayerBackdrop()
    val headerShape = RoundedCornerShape(26.dp)
    val dark = MaterialTheme.colorScheme.isCatDark

    Box(modifier.fillMaxSize().background(pageColor)) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .then(if (glass) Modifier.layerBackdrop(backdrop) else Modifier),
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
                    if (glass) {
                        Modifier
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    } else {
                        Modifier
                            .background(pageColor)
                            .statusBarsPadding()
                    },
                ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (glass) {
                            // 顶栏底色比底栏稍不透明一点（0.66 / 0.56），保证滚动时标题仍清晰可读。
                            Modifier.catLiquidGlass(
                                backdrop = backdrop,
                                shape = headerShape,
                                tintAlpha = if (dark) 0.56f else 0.66f,
                                blurRadius = 22.dp,
                                lensHeight = 20.dp,
                                lensAmount = 22.dp,
                                shadowElevation = 8.dp,
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                header()
            }
        }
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
