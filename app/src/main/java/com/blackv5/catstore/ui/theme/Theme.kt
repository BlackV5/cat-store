package com.blackv5.catstore.ui.theme

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackv5.catstore.domain.AppSettings
import com.blackv5.catstore.domain.CatColorStyle
import com.blackv5.catstore.domain.DEFAULT_PRIMARY_COLOR
import com.blackv5.catstore.domain.FOLLOW_SYSTEM_COLOR
import com.blackv5.catstore.domain.ThemeMode
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.dynamiccolor.DynamicColor
import com.materialkolor.dynamiccolor.MaterialDynamicColors
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import com.materialkolor.scheme.DynamicScheme
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeTonalSpot
import kotlinx.coroutines.delay

/**
 * 视觉体系对齐 FlClash（Prism UI）：
 * - 默认主色是 iOS 蓝 #007AFF，表面是带一点点主色色相的中性色；
 * - 浅色页面是灰底（surfaceContainer）+ 白卡片（surfaceBright）；
 * - 深色页面是近黑底（surface）+ 抬升卡片（surfaceContainer 15 / High 21 / Highest 27）；
 * - 纯黑把页面压到 #000000，只保留三档容器亮度差。
 *
 * 配色由 [buildCatColorScheme] 按 FlClash `seededColorScheme` 的算法生成：
 * - VIVID（默认，对应 ColorStyle.vivid）：主色保持种子色本身，深色只把明度抬到 50~75；
 * - SOFT（ColorStyle.soft）：TonalSpot，主色取色阶里的 40/80；
 * - MONOCHROME：单色，只保留明暗。
 * 表面色由种子色相的中性色阶按 1.5（浅色纸面）/ 3.0（深色表面）的 chroma 取出来，
 * 深色卡片三档固定 15/21/27 的 tone，而不是 Material 默认的 12/17/22。
 */
private val dynamicColors = MaterialDynamicColors()

private const val SURFACE_CHROMA = 3.0
private const val PAPER_CHROMA = 1.5
private const val PRIMARY_CONTAINER_CHROMA = 48.0
private const val TINT_DIVISOR = 6.0
private const val MAX_TINT_CHROMA = 10.0
private const val DARK_ON_SURFACE_TONE = 97.0
private const val DARK_CARD_TONE = 15.0
private const val DARK_BLOCK_TONE = 21.0
private const val DARK_INSET_TONE = 27.0
private const val MIN_ACCENT_TONE = 35.0
private const val MAX_ACCENT_TONE = 60.0
private const val DARK_ACCENT_LIFT = 3.0
private const val MIN_DARK_ACCENT_TONE = 50.0
private const val MAX_DARK_ACCENT_TONE = 75.0

/** 按种子色 + 深浅 + 色彩风格生成一套 Material 3 配色（纯黑是在深色方案上再压黑表面）。 */
internal fun buildCatColorScheme(
    seedArgb: Int,
    dark: Boolean,
    style: CatColorStyle,
    pureBlack: Boolean = false,
): ColorScheme {
    val source = Hct.fromInt(seedArgb)
    val spec = ColorSpec.SpecVersion.SPEC_2021
    val platform = DynamicScheme.Platform.PHONE
    val scheme: DynamicScheme = when (style) {
        CatColorStyle.VIVID, CatColorStyle.TINTED ->
            SchemeContent(source, dark, 0.0, spec, platform)
        CatColorStyle.SOFT -> SchemeTonalSpot(source, dark, 0.0, spec, platform)
        CatColorStyle.MONOCHROME -> SchemeMonochrome(source, dark, 0.0, spec, platform)
    }
    val primaryPalette = scheme.primaryPalette
    val containerPalette = TonalPalette.fromHueAndChroma(
        primaryPalette.hue,
        minOf(primaryPalette.chroma, PRIMARY_CONTAINER_CHROMA),
    )
    fun role(color: DynamicColor): Color = Color(color.getArgb(scheme))

    // TINTED（对应 prism_ui ColorStyle.tinted）：表面也带上种子色的色相，chroma 收到
    // min(种子 chroma / 6, 10)，页面/卡片都泛一层同色。
    val tintChroma = if (style == CatColorStyle.TINTED) {
        minOf(source.chroma / TINT_DIVISOR, MAX_TINT_CHROMA)
    } else {
        null
    }
    // 中性角色：色相取角色自己的调色板，chroma 收到 maxChroma，深色下卡片三档用固定 tone。
    fun neutral(color: DynamicColor, maxChroma: Double, darkTone: Double? = null): Color {
        val palette = color.palette.invoke(scheme)
        val tone = if (dark) darkTone ?: color.getTone(scheme) else color.getTone(scheme)
        val chroma = tintChroma ?: minOf(palette.chroma, maxChroma)
        return Color(Hct.from(palette.hue, chroma, tone).toInt())
    }

    val primary: Color
    val onPrimary: Color
    if (style == CatColorStyle.VIVID || style == CatColorStyle.TINTED) {
        val tone = if (dark) {
            (source.tone + DARK_ACCENT_LIFT).coerceIn(MIN_DARK_ACCENT_TONE, MAX_DARK_ACCENT_TONE)
        } else {
            source.tone.coerceIn(MIN_ACCENT_TONE, MAX_ACCENT_TONE)
        }
        primary = if (tone == source.tone) {
            Color(seedArgb)
        } else {
            Color(Hct.from(source.hue, source.chroma, tone).toInt())
        }
        onPrimary = if (tone <= MAX_ACCENT_TONE) {
            Color.White
        } else {
            Color(TonalPalette.fromHueAndChroma(source.hue, source.chroma).tone(10))
        }
    } else {
        primary = role(dynamicColors.primary())
        onPrimary = role(dynamicColors.onPrimary())
    }

    val paperChroma = if (dark) SURFACE_CHROMA else PAPER_CHROMA
    val surface = neutral(dynamicColors.surface(), paperChroma)
    // 页面底色对齐 FlClash SurfaceLevel.page：浅色用灰底（surfaceContainer），深色用近黑（surface）。
    val page = if (dark) surface else neutral(dynamicColors.surfaceContainer(), SURFACE_CHROMA)
    val onSurface = if (dark) {
        val palette = dynamicColors.onSurface().palette.invoke(scheme)
        Color(Hct.from(palette.hue, palette.chroma, DARK_ON_SURFACE_TONE).toInt())
    } else {
        role(dynamicColors.onSurface())
    }
    val base = ColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = Color(containerPalette.tone(if (dark) 30 else 90)),
        onPrimaryContainer = Color(containerPalette.tone(if (dark) 90 else 30)),
        inversePrimary = role(dynamicColors.inversePrimary()),
        secondary = role(dynamicColors.secondary()),
        onSecondary = role(dynamicColors.onSecondary()),
        secondaryContainer = role(dynamicColors.secondaryContainer()),
        onSecondaryContainer = role(dynamicColors.onSecondaryContainer()),
        tertiary = role(dynamicColors.tertiary()),
        onTertiary = role(dynamicColors.onTertiary()),
        tertiaryContainer = role(dynamicColors.tertiaryContainer()),
        onTertiaryContainer = role(dynamicColors.onTertiaryContainer()),
        background = page,
        onBackground = onSurface,
        surface = surface,
        onSurface = onSurface,
        surfaceVariant = role(dynamicColors.surfaceVariant()),
        onSurfaceVariant = role(dynamicColors.onSurfaceVariant()),
        surfaceTint = primary,
        inverseSurface = role(dynamicColors.inverseSurface()),
        inverseOnSurface = role(dynamicColors.inverseOnSurface()),
        error = role(dynamicColors.error()),
        onError = role(dynamicColors.onError()),
        errorContainer = role(dynamicColors.errorContainer()),
        onErrorContainer = role(dynamicColors.onErrorContainer()),
        outline = role(dynamicColors.outline()),
        outlineVariant = neutral(dynamicColors.outlineVariant(), 4.0),
        scrim = role(dynamicColors.scrim()),
        surfaceBright = neutral(dynamicColors.surfaceBright(), paperChroma),
        surfaceDim = neutral(dynamicColors.surfaceDim(), paperChroma),
        surfaceContainerLowest = neutral(dynamicColors.surfaceContainerLowest(), SURFACE_CHROMA),
        surfaceContainerLow = neutral(dynamicColors.surfaceContainerLow(), SURFACE_CHROMA),
        surfaceContainer = neutral(
            dynamicColors.surfaceContainer(),
            SURFACE_CHROMA,
            if (dark) DARK_CARD_TONE else null,
        ),
        surfaceContainerHigh = neutral(
            dynamicColors.surfaceContainerHigh(),
            SURFACE_CHROMA,
            if (dark) DARK_BLOCK_TONE else null,
        ),
        surfaceContainerHighest = neutral(
            dynamicColors.surfaceContainerHighest(),
            SURFACE_CHROMA,
            if (dark) DARK_INSET_TONE else null,
        ),
    )
    if (!pureBlack) return base
    // 纯黑（OLED）：页面纯黑，卡片与分组按 3 档亮度差分层，主色与其他角色沿用当前种子色。
    return base.copy(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceBright = Color(0xFF2A2A2A),
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF070707),
        surfaceContainer = Color(0xFF0E0E0E),
        surfaceContainerHigh = Color(0xFF171717),
        surfaceContainerHighest = Color(0xFF212121),
        surfaceVariant = Color(0xFF1B1B1B),
    )
}

/**
 * 把设置里的主题色换成生成配色用的种子色。
 *
 * [FOLLOW_SYSTEM_COLOR] 时 Android 12+ 取系统壁纸动态色的主色作为种子，低版本退回默认蓝。
 */
@Composable
fun rememberThemeSeed(primaryColor: Long): Int {
    val context = LocalContext.current
    val fallback = DEFAULT_PRIMARY_COLOR.toInt()
    if (primaryColor != FOLLOW_SYSTEM_COLOR) return primaryColor.toInt()
    return remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { dynamicLightColorScheme(context).primary.toArgb() }.getOrDefault(fallback)
        } else {
            fallback
        }
    }
}

/**
 * 字号对齐 prism_ui `AppTextStyle`（iOS Dynamic Type 默认档）：
 * pageTitle 24/30 · title2 22/28 · title3 20/25 · headline 17/22 · body 17/22 ·
 * subheadline 15/20 · footnote 13/18 · caption1 12/16 · caption2 11/13。
 * 顶栏标题是 title3（20/25，常规字重），卡片标题用 headline（17/22，600）。
 */
private val CatTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = 0.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.sp,
    ),
)

/**
 * Material 的 [Shapes] 只收 CornerBasedShape，放不下连续圆角；组件里统一直接用
 * [CatShape]（CatCard / CatGroup / 按钮 / 弹窗），这里保留同尺寸的圆角给 Material 遗留组件兜底。
 */
private val CatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

/** 主题过渡时长：长到能看出「渐变」，短到不像卡住。 */
private val ThemeTween = tween<Float>(durationMillis = 380, easing = FastOutSlowInEasing)

/**
 * 表面层级（对应 FlClash `SurfaceLevel`）：
 * - card：卡片 / 分组列表底色，浅色是白（surfaceBright），深色是第一档抬升（surfaceContainer）；
 * - block：卡片里的嵌套块、底部悬浮栏，浅色是页面灰（surfaceContainer），深色是第二档；
 * - inset：卡片内部的输入框、次级胶囊，深色是第三档（surfaceContainerHighest）。
 */
@Composable
fun catCardColor(): Color = MaterialTheme.colorScheme.let {
    if (it.isCatDark) it.surfaceContainer else it.surfaceBright
}

@Composable
fun catBlockColor(): Color = MaterialTheme.colorScheme.let {
    if (it.isCatDark) it.surfaceContainerHigh else it.surfaceContainer
}

@Composable
fun catInsetColor(): Color = MaterialTheme.colorScheme.let {
    if (it.isCatDark) it.surfaceContainerHighest else it.surfaceContainerHighest
}

@Composable
fun catFloatingBarColor(): Color = MaterialTheme.colorScheme.let {
    if (it.isCatDark) it.surfaceContainerHigh else it.surfaceBright
}

val ColorScheme.isCatDark: Boolean
    get() = background.luminance() < 0.4f

/**
 * 主题入口：按当前这一帧的配色套 MaterialTheme。
 *
 * 换主题不是直接换一个配色实例（那样是「啪」地闪一下），而是把浅色 / 深色两套的每个颜色
 * 按同一个进度插值：背景、卡片、开关轨道逐帧过渡。纯黑与普通黑之间、切换主题色与色彩风格
 * 时也走同一条通道，所以颜色变化都是渐变而不是闪切。
 */
@Composable
fun CatStoreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    primaryColor: Long = DEFAULT_PRIMARY_COLOR,
    colorStyle: CatColorStyle = CatColorStyle.VIVID,
    content: @Composable () -> Unit,
) {
    val seed = rememberThemeSeed(primaryColor)
    val light = remember(seed, colorStyle) {
        buildCatColorScheme(seed, dark = false, style = colorStyle)
    }
    val dark = remember(seed, colorStyle) {
        buildCatColorScheme(seed, dark = true, style = colorStyle)
    }
    val pure = remember(seed, colorStyle) {
        buildCatColorScheme(seed, dark = true, style = colorStyle, pureBlack = true)
    }
    val scheme = rememberAnimatedScheme(darkTheme, pureBlack, light, dark, pure)
    MaterialTheme(colorScheme = scheme, typography = CatTypography, shapes = CatShapes) {
        content()
    }
}

/**
 * 按「深色进度」「纯黑进度」和「换色进度」插值出当前这一帧的配色。
 *
 * 三级插值：浅色 / 深色 / 纯黑各自在换主题色时从旧配色渐变到新配色，然后先在深色与纯黑
 * 之间插值，再在浅色与这个深色目标之间插值 —— 不管改哪一项，都只有一条动画在跑。
 */
@Composable
private fun rememberAnimatedScheme(
    darkTheme: Boolean,
    pureBlack: Boolean,
    light: ColorScheme,
    dark: ColorScheme,
    pure: ColorScheme,
): ColorScheme {
    val darkAmount = remember { Animatable(if (darkTheme) 1f else 0f) }
    val blackAmount = remember { Animatable(if (pureBlack) 1f else 0f) }
    LaunchedEffect(darkTheme) {
        darkAmount.animateTo(if (darkTheme) 1f else 0f, ThemeTween)
    }
    LaunchedEffect(pureBlack) {
        blackAmount.animateTo(if (pureBlack) 1f else 0f, ThemeTween)
    }

    // 换主题色 / 色彩风格：从当前看到的那一帧渐变到新配色。
    var fromLight by remember { mutableStateOf(light) }
    var fromDark by remember { mutableStateOf(dark) }
    var fromPure by remember { mutableStateOf(pure) }
    var toLight by remember { mutableStateOf(light) }
    var toDark by remember { mutableStateOf(dark) }
    var toPure by remember { mutableStateOf(pure) }
    val colorAmount = remember { Animatable(1f) }
    LaunchedEffect(light, dark, pure) {
        if (toLight != light || toDark != dark || toPure != pure) {
            fromLight = lerpScheme(fromLight, toLight, colorAmount.value)
            fromDark = lerpScheme(fromDark, toDark, colorAmount.value)
            fromPure = lerpScheme(fromPure, toPure, colorAmount.value)
            toLight = light
            toDark = dark
            toPure = pure
            colorAmount.snapTo(0f)
            colorAmount.animateTo(1f, ThemeTween)
        }
    }
    val progress = colorAmount.value
    val currentLight = lerpScheme(fromLight, toLight, progress)
    val currentDark = lerpScheme(fromDark, toDark, progress)
    val currentPure = lerpScheme(fromPure, toPure, progress)
    val darkTarget = lerpScheme(currentDark, currentPure, blackAmount.value)
    return lerpScheme(currentLight, darkTarget, darkAmount.value)
}

/** 逐字段插值两套配色；漏掉任何一个字段都会在切换瞬间「跳」一下。 */
private fun lerpScheme(from: ColorScheme, to: ColorScheme, t: Float): ColorScheme {
    if (t <= 0f) return from
    if (t >= 1f) return to
    fun mix(a: Color, b: Color) = lerpColor(a, b, t)
    return from.copy(
        primary = mix(from.primary, to.primary),
        onPrimary = mix(from.onPrimary, to.onPrimary),
        primaryContainer = mix(from.primaryContainer, to.primaryContainer),
        onPrimaryContainer = mix(from.onPrimaryContainer, to.onPrimaryContainer),
        inversePrimary = mix(from.inversePrimary, to.inversePrimary),
        secondary = mix(from.secondary, to.secondary),
        onSecondary = mix(from.onSecondary, to.onSecondary),
        secondaryContainer = mix(from.secondaryContainer, to.secondaryContainer),
        onSecondaryContainer = mix(from.onSecondaryContainer, to.onSecondaryContainer),
        tertiary = mix(from.tertiary, to.tertiary),
        onTertiary = mix(from.onTertiary, to.onTertiary),
        tertiaryContainer = mix(from.tertiaryContainer, to.tertiaryContainer),
        onTertiaryContainer = mix(from.onTertiaryContainer, to.onTertiaryContainer),
        background = mix(from.background, to.background),
        onBackground = mix(from.onBackground, to.onBackground),
        surface = mix(from.surface, to.surface),
        onSurface = mix(from.onSurface, to.onSurface),
        surfaceVariant = mix(from.surfaceVariant, to.surfaceVariant),
        onSurfaceVariant = mix(from.onSurfaceVariant, to.onSurfaceVariant),
        surfaceTint = mix(from.surfaceTint, to.surfaceTint),
        inverseSurface = mix(from.inverseSurface, to.inverseSurface),
        inverseOnSurface = mix(from.inverseOnSurface, to.inverseOnSurface),
        error = mix(from.error, to.error),
        onError = mix(from.onError, to.onError),
        errorContainer = mix(from.errorContainer, to.errorContainer),
        onErrorContainer = mix(from.onErrorContainer, to.onErrorContainer),
        outline = mix(from.outline, to.outline),
        outlineVariant = mix(from.outlineVariant, to.outlineVariant),
        scrim = mix(from.scrim, to.scrim),
        surfaceBright = mix(from.surfaceBright, to.surfaceBright),
        surfaceDim = mix(from.surfaceDim, to.surfaceDim),
        surfaceContainer = mix(from.surfaceContainer, to.surfaceContainer),
        surfaceContainerHigh = mix(from.surfaceContainerHigh, to.surfaceContainerHigh),
        surfaceContainerHighest = mix(from.surfaceContainerHighest, to.surfaceContainerHighest),
        surfaceContainerLow = mix(from.surfaceContainerLow, to.surfaceContainerLow),
        surfaceContainerLowest = mix(from.surfaceContainerLowest, to.surfaceContainerLowest),
    )
}

/**
 * 悬浮底栏选中镜头（prism_ui `_Lens`）：取 secondary 的色相、压成浅色 90 / 深色 4 的
 * 淡色托盘，85% 不透明。玻璃开启时它垫在玻璃下面，关闭时是普通悬浮面上的 8% 淡染。
 */
/** 把半透明前景叠在不透明底色上（避开 Compose 版本差异的 alphaBlend 扩展）。 */
fun catBlend(over: Color, under: Color): Color {
    val a = over.alpha.coerceIn(0f, 1f)
    return Color(
        red = over.red * a + under.red * (1f - a),
        green = over.green * a + under.green * (1f - a),
        blue = over.blue * a + under.blue * (1f - a),
        alpha = under.alpha,
    )
}

/** prism_ui `_darkGlassTint`：深色玻璃底色 = surfaceContainer 色相/彩度不变、明度抬高 7。 */
fun catDarkGlassTint(scheme: ColorScheme): Color {
    val container = Hct.fromInt(scheme.surfaceContainer.toArgb())
    return Color(Hct.from(container.hue, container.chroma, container.tone + 7.0).toInt())
}

fun catDockLensColor(scheme: ColorScheme): Color {
    val dark = scheme.isCatDark
    val secondary = Hct.fromInt(scheme.secondary.toArgb())
    val tone = if (dark) 4.0 else 90.0
    return Color(Hct.from(secondary.hue, secondary.chroma, tone).toInt()).copy(alpha = 0.85f)
}

/**
 * 把「主题模式 + 定时窗口」换算成「现在要不要深色」。
 *
 * 定时模式下用 20 秒轮询而不是精确到分钟的延时：跨零点、系统时间被改、从后台回来这些
 * 情况都不用单独处理，代价只是每分钟最多三次空转。
 */
@Composable
fun rememberDarkTheme(settings: AppSettings): Boolean {
    val systemDark = isSystemInDarkTheme()
    var minuteOfDay by remember { mutableIntStateOf(minuteOfDayNow()) }
    LaunchedEffect(settings.themeMode) {
        if (settings.themeMode != ThemeMode.SCHEDULED) return@LaunchedEffect
        while (true) {
            minuteOfDay = minuteOfDayNow()
            delay(20_000L)
        }
    }
    return when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SCHEDULED -> inDarkWindow(
            minuteOfDay = minuteOfDay,
            startMinute = settings.darkStartMinute,
            endMinute = settings.darkEndMinute,
        )
    }
}

private fun minuteOfDayNow(): Int {
    val now = java.time.LocalTime.now()
    return now.hour * 60 + now.minute
}

/**
 * 定时深色的判定：起止时间都是「当天第几分钟」，start > end 表示跨零点（22:00 → 07:00）。
 * 两者相等时视为没有定时窗口，避免出现「全天深色」这种用户没有明确选择的状态。
 */
fun inDarkWindow(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
    if (startMinute == endMinute) return false
    return if (startMinute < endMinute) {
        minuteOfDay >= startMinute && minuteOfDay < endMinute
    } else {
        minuteOfDay >= startMinute || minuteOfDay < endMinute
    }
}

/** 「当天第几分钟」→ `22:05`，用于设置页展示。 */
fun formatMinuteOfDay(minuteOfDay: Int): String {
    val clamped = minuteOfDay.coerceIn(0, 24 * 60 - 1)
    return "%02d:%02d".format(clamped / 60, clamped % 60)
}
