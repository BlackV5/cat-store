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
import androidx.compose.foundation.layout.imePadding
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
import kotlin.math.min

/**
 * 液态玻璃（Backdrop / AndroidLiquidGlass）的接入点。
 *
 * 原理和 Haze 类似但更进一步：根布局先把「页面内容层」用 `Modifier.layerBackdrop(backdrop)`
 * 录进一张 [androidx.compose.ui.graphics.layer.GraphicsLayer]，浮在上面的玻璃控件再用
 * `Modifier.drawBackdrop(backdrop, ...)` 把这张图层读回来，经过
 * 1. `blur` 高斯模糊（参数对齐 FlClash 所用 prism_ui `LiquidGlassStyle.pill` 的 15.6dp）；
 * 2. `colorControls` 只做饱和度提亮（浅 2.1 / 深 1.925）；
 * 3. `lens` AGSL 折射镜片（bevel / refraction 按 prism 的公式收敛到面板半高，不带色散）；
 * 4. `Shadow` 软投影 + `onDrawSurface` 叠半透明底色、上下沿柔光与浅色发丝线；
 * 最后才画玻璃自己的内容（图标、文字）。所以列表从悬浮底栏下面滚过时，底栏里的内容会真的被
 * 扭曲、模糊、染色，而不是单纯盖一块半透明色。
 *
 * 平台差异：模糊需要 API 31+ 的 RenderEffect，折射镜片需要 API 33+ 的 AGSL RuntimeShader。
 * 低版本上库会自动跳过不支持的效果，只剩半透明底色 + 描边，不会闪退也不会花屏。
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

/**
 * prism_ui `LiquidGlassStyle.pill` 的底色：浅色 #F4F4F4 57.6%，深色是 surfaceContainer 抬 7 阶后 48%。
 * 见 prism_ui `liquid_glass.dart` 的 `LiquidGlassStyle.pill` 与 `_darkGlassTint`。
 */
@Composable
private fun catGlassTint(dark: Boolean, tintAlpha: Float?): Color {
    val scheme = MaterialTheme.colorScheme
    val base = if (dark) catDarkGlassTint(scheme) else Color(0xFFF4F4F4)
    return base.copy(alpha = tintAlpha ?: if (dark) 0.48f else 0.576f)
}

/**
 * 真正的液态玻璃（对齐 FlClash / prism_ui 的 `LiquidGlassStyle.pill`）。
 *
 * 采样 [backdrop] 背后的内容，依次做：
 * - **雾化**：标准档等同 prism 的 `blur = 15.6dp`（`_standard` 把 pill 的 haze 折算为整层 15.6dp 模糊）；
 *   极致档对应 prism 的 haze 混合（72% 的 15.6dp 宽雾 + 28% 清晰底图），高斯卷积混合的等效方差
 *   = 0.72σ²，即 σ_eff = √0.72 σ ≈ 0.8485σ，所以极致档取 0.8485×。pill 的 `dispersion = 0`，
 *   **不做色散**（FlClash 的底栏没有彩虹边）。
 * - **色彩**：只做饱和度提亮（浅 2.1 / 深 1.925），亮度与对比度保持中性 —— 即 prism 的 `_optics` 矩阵。
 *   prism 的 `contrast` 是「底色对过暗/过亮内容自动加深不透明度」，不是 ColorMatrix 对比度，
 *   这里不把它塞进 colorControls。
 *   注意 Backdrop 的 `colorControls(brightness, contrast, saturation)`：默认 `brightness = 0`（加性偏移）、
 *   `contrast = 1`（倍率）、`saturation = 1`；之前误把 brightness 当倍率、传 `brightness = 1 / contrast = 0`，
 *   结果矩阵退化成「全 0 系数 + 382.5 偏移」整块洗白，浅色下看不出来，深色下底栏直接发白。
 * - **折射**：沿用 prism 的 `bevel = 20dp`、`refraction = 60dp`，并按它的着色器口径裁剪到面板尺寸：
 *   `bevel = min(20dp, 半高 × 0.5)`、`refraction = min(60dp, 半高)`。例如 62dp 高的底栏胶囊
 *   实际是 bevel 15.5dp / refraction 31dp；小提示条也按同一公式自动收敛。
 * - **表面**：不做 Backdrop 自带 Highlight（整圈均匀亮边，prism 只在上下沿）；改为在 `onDrawSurface`
 *   里先 `clipPath(shape)` 再叠底色，并自绘 prism 的上下沿柔光（`rim = 0.35`，沿 `normal.y²` 只在
 *   顶/底边点亮，约 `kLine(0.67dp) + rimWidth(1.3dp)` 宽）与浅色细暗线（`hairline = 0.35`，0.67dp）。
 * - **投影**：宽而软的落影（blur 24 / offset y 8，浅 8%、深 24%）。
 *
 * [shape] 同时作为裁切形状和折射镜片轮廓，必须是圆角类形状
 * （`CircleShape` / `RoundedCornerShape` / kyant shapes 的胶囊等）；自定义的
 * [com.blackv5.catstore.ui.theme.CatShape] 超椭圆无法给 AGSL 折射提供圆角半径，不要传进来。
 */
@Composable
fun Modifier.catLiquidGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    tintAlpha: Float? = null,
    blurRadius: Dp = 15.6.dp,
    bevel: Dp = 20.dp,
    refraction: Dp = 60.dp,
    shadowElevation: Dp = 10.dp,
    tint: Color = Color.Unspecified,
    rim: Float = 0.35f,
    rimWidth: Dp = 1.3.dp,
    hairline: Float? = null,
): Modifier {
    val dark = MaterialTheme.colorScheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val glassTint = if (tint.isSpecified) tint else catGlassTint(dark, tintAlpha)
    // prism 极致档 = 72% 宽雾（15.6dp）+ 28% 清晰底图，等效高斯 σ×√0.72≈0.8485。
    val frost = if (ultra) blurRadius * 0.8485f else blurRadius
    // 浅色 pill：hairline 0.35；深色 pill：hairline 0。
    val lineStrength = hairline ?: if (dark) 0f else 0.35f
    val rimColor = Color.White
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            blur(frost.toPx())
            // 只提饱和度：brightness 保持默认 0、contrast 保持默认 1（偏移 = 0.5 - 0.5×contrast + brightness）。
            colorControls(
                brightness = 0f,
                contrast = 1f,
                saturation = if (dark) 1.925f else 2.1f,
            )
            // prism 的折射着色器会把倒角/折射量裁到面板尺寸内，这里用同一口径换算成 Backdrop 参数。
            val halfMinor = size.minDimension / 2f
            val lensBevel = min(bevel.toPx(), halfMinor * 0.5f).coerceAtLeast(1f)
            val lensDepth = min(refraction.toPx(), halfMinor)
            lens(
                refractionHeight = lensBevel,
                refractionAmount = lensDepth,
                depthEffect = false,
                chromaticAberration = false,
            )
        },
        highlight = null,
        shadow = if (shadowElevation > 0.dp) {
            {
                // prism 底栏的软落影：blur 24 / offset y 8 / 浅 8%、深 24%。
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
                // 上下沿柔光：prism 用 normal.y² 做 facing，只在顶/底的水平边点亮、圆头自然归零；
                // 用竖直渐变近似这个朝向衰减。可见环宽 = kLine(0.67) + rimWidth(1.3) = 1.97dp，
                // 描边居中绘制并被 clipPath 裁掉外侧一半，所以线宽取两倍。
                if (rim > 0f) {
                    val rimStop = ((0.67.dp + rimWidth).toPx() / size.height).coerceIn(0.01f, 0.5f)
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            0f to rimColor.copy(alpha = rim),
                            rimStop to Color.Transparent,
                            1f - rimStop to Color.Transparent,
                            1f to rimColor.copy(alpha = rim),
                        ),
                        style = Stroke(width = ((rimWidth + 0.67.dp) * 2).toPx()),
                    )
                }
                // 浅色玻璃的发丝暗线：prism 的 hairline 0.35 × 最多压暗 29.8% ≈ 黑色 10%。
                // 线宽 kLine = 0.67dp，居中描边被裁掉外侧一半，所以线宽取两倍。
                if (lineStrength > 0f) {
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.30f * lineStrength),
                        style = Stroke(width = 1.34.dp.toPx()),
                    )
                }
            }
        },
    )
}

/**
 * 抬起镜片的玻璃外观（对齐 prism_ui `_GlassLens` / `LiquidGlassStyle.lens`）。
 *
 * 底栏按下时选中的 secondary 托盘淡出，镜片本体变成一块清透的玻璃并向上「抬起」：
 * - 折射：`refraction = -4.3dp`（向外凸起）、`bevel = 5.5dp`，按 `style.scale(lift)` 随抬起进度缩放；
 * - 色彩：亮度按 `1 + (1.33 - 1) * lift`（仅深色；浅色保持 1），饱和度 1；
 * - 色散：`dispersion = 6.5` 只在极致档出现（standard 档 prism 把色散归零）；
 * - 高光/描边：rim 浅 0.6 / 深 0.3、rimWidth 1.1，发丝线 0.42，均随 lift 缩放；
 * - 投影：`alpha = 0.055 × (浅 1 / 深 3) × lift`，blur 5、offset y 8。
 *
 * [lift] 为 0 时不绘制（调用方直接不挂这条 Modifier）；[shape] 必须是圆角类形状。
 */
@Composable
fun Modifier.catLensGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    lift: Float,
): Modifier {
    val dark = MaterialTheme.colorScheme.isCatDark
    val ultra = LocalLiquidGlassUltra.current
    val amount = lift.coerceIn(0f, 1f)
    val strength = if (dark) 3f else 1f
    val rim = (if (dark) 0.3f else 0.6f) * amount
    val hairline = 0.42f * amount
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            // 深色下按 lift 把镜片提亮到最多 1.33×（prism `LensContent.lit`）。
            // colorControls 的「倍率」是 contrast（默认 1），brightness 是加性偏移（默认 0）；
            // 要纯倍率 k 且不抬高黑位，取 contrast = k、brightness = (k - 1) / 2 让偏移抵消为 0。
            val k = 1f + (if (dark) 0.33f else 0f) * amount
            colorControls(
                brightness = (k - 1f) * 0.5f,
                contrast = k,
                saturation = 1f,
            )
            lens(
                refractionHeight = 5.5.dp.toPx(),
                refractionAmount = 4.3.dp.toPx() * amount,
                depthEffect = false,
                chromaticAberration = ultra,
            )
        },
        highlight = null,
        shadow = {
            Shadow(
                radius = 5.dp,
                offset = DpOffset(0.dp, 8.dp),
                color = Color.Black.copy(alpha = 0.055f * strength * amount),
            )
        },
        onDrawSurface = {
            val outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            clipPath(path) {
                // prism lens 的 rim 用 smoothstep(0.65, 0.95, |normal.y|)，只在顶/底弧段点亮；
                // 用竖直渐变近似，可见环宽 = kLine(0.67) + rimWidth(1.1) = 1.77dp。
                if (rim > 0f) {
                    val rimStop = ((0.67.dp + 1.1.dp).toPx() / size.height).coerceIn(0.01f, 0.5f)
                    drawPath(
                        path = path,
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = rim),
                            rimStop to Color.Transparent,
                            1f - rimStop to Color.Transparent,
                            1f to Color.White.copy(alpha = rim),
                        ),
                        style = Stroke(width = ((1.1.dp + 0.67.dp) * 2).toPx()),
                    )
                }
                if (hairline > 0f) {
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.30f * hairline),
                        style = Stroke(width = 1.34.dp.toPx()),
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
            .background(pageColor)
            // 软键盘弹出时把内容顶到键盘上方（搜索页 / 页内搜索都能滚到结果）。
            .imePadding(),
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
            blurRadius = 15.6.dp,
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
