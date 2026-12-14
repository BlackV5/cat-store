package com.blackv5.catstore.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blackv5.catstore.domain.AppSettings
import com.blackv5.catstore.domain.ThemeMode
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.Colors as MiuixColors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme

val CatCoral = Color(0xFFE8724C)
val CatCream = Color(0xFFFBF6EE)
val CatInk = Color(0xFF201B16)
val CatTeal = Color(0xFF2F6F5E)
val CatAmber = Color(0xFFB7791F)

private val LightColors = lightColorScheme(
    primary = CatCoral,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFE1D4),
    onPrimaryContainer = Color(0xFF3F1407),
    secondary = CatTeal,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD7EFE6),
    onSecondaryContainer = Color(0xFF0C2F26),
    tertiary = CatAmber,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFBEBC8),
    onTertiaryContainer = Color(0xFF3D2B05),
    background = CatCream,
    onBackground = CatInk,
    surface = Color(0xFFFFFDF8),
    onSurface = CatInk,
    surfaceVariant = Color(0xFFF2E9DC),
    onSurfaceVariant = Color(0xFF6D6155),
    outline = Color(0xFFD9CCBC),
    outlineVariant = Color(0xFFE9DFD2),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB59B),
    onPrimary = Color(0xFF4B1A07),
    primaryContainer = Color(0xFF6B2D15),
    onPrimaryContainer = Color(0xFFFFDBCB),
    secondary = Color(0xFF9BD6C3),
    onSecondary = Color(0xFF07372C),
    secondaryContainer = Color(0xFF1C4E41),
    onSecondaryContainer = Color(0xFFD0F2E7),
    tertiary = Color(0xFFE8C36B),
    onTertiary = Color(0xFF3C2E08),
    tertiaryContainer = Color(0xFF554311),
    onTertiaryContainer = Color(0xFFFBEBC8),
    background = Color(0xFF17130F),
    onBackground = Color(0xFFF2E7DC),
    surface = Color(0xFF201B16),
    onSurface = Color(0xFFF2E7DC),
    surfaceVariant = Color(0xFF2E271F),
    onSurfaceVariant = Color(0xFFD3C5B6),
    outline = Color(0xFF8C7F71),
    outlineVariant = Color(0xFF473E35),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

/**
 * 纯黑（OLED）版深色：背景压到 #000000，卡片只留极小的亮度差。
 *
 * 不能简单地把所有颜色都变黑 —— 卡片、分割线、开关轨道之间没有亮度差就看不出层级，
 * 所以 surface / surfaceVariant / outline 各留一档，保证「黑得干净但结构还在」。
 */
private val PureBlackColors = DarkColors.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF070707),
    surfaceVariant = Color(0xFF131313),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainer = Color(0xFF080808),
    surfaceContainerHigh = Color(0xFF111111),
    surfaceContainerHighest = Color(0xFF181818),
    surfaceBright = Color(0xFF1D1D1D),
    surfaceDim = Color(0xFF000000),
    onSurface = Color(0xFFEDE5DC),
    onSurfaceVariant = Color(0xFFC8BBAE),
    outline = Color(0xFF6E645A),
    outlineVariant = Color(0xFF2A2521),
)

private val CatTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
    ),
)

private val CatShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

/** 主题过渡时长：长到能看出「渐变」，短到不像卡住。 */
private val ThemeTween = tween<Float>(durationMillis = 380, easing = FastOutSlowInEasing)

/**
 * 主题入口：Material3 与 Miuix 两套配色一起切换。
 *
 * 换主题不是直接换一个配色实例（那样是「啪」地闪一下），而是把浅色 / 深色两套的每个颜色
 * 按同一个进度插值：背景、卡片、开关轨道逐帧过渡。纯黑与普通黑之间也走同一条通道，
 * 所以「偏黑一点」这种微调同样有动画。
 */
@Composable
fun CatStoreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    content: @Composable () -> Unit,
) {
    val scheme = rememberAnimatedScheme(darkTheme, pureBlack)
    // Miuix 的配色必须整份重新推导并缓存：它没有 copy，且每帧新建会让整棵子树重建。
    val miuixColors = remember(scheme) { catMiuixColorsFrom(scheme) }
    MaterialTheme(colorScheme = scheme, typography = CatTypography, shapes = CatShapes) {
        MiuixTheme(colors = miuixColors, content = content)
    }
}

/**
 * 按「深色进度」和「纯黑进度」插值出当前这一帧的配色。
 *
 * 两级插值：先在普通深色与纯黑之间插值（浅色模式下这一步看不见），再在浅色与这个深色
 * 目标之间插值。这样不管是切深浅、还是只改深色风格，都只有一条动画在跑。
 */
@Composable
private fun rememberAnimatedScheme(darkTheme: Boolean, pureBlack: Boolean): ColorScheme {
    val darkAmount = remember { Animatable(if (darkTheme) 1f else 0f) }
    val blackAmount = remember { Animatable(if (pureBlack) 1f else 0f) }
    LaunchedEffect(darkTheme) {
        darkAmount.animateTo(if (darkTheme) 1f else 0f, ThemeTween)
    }
    LaunchedEffect(pureBlack) {
        blackAmount.animateTo(if (pureBlack) 1f else 0f, ThemeTween)
    }
    val dark = lerpScheme(DarkColors, PureBlackColors, blackAmount.value)
    return lerpScheme(LightColors, dark, darkAmount.value)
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
 * Miuix 配色从「当前这一帧的 Material 配色」推导。
 *
 * 两套主题并存：Material3 负责布局与文字排版，Miuix 负责开关、列表行、分组卡片这些
 * 「MIUI 手感」的控件。只有两边取同一组颜色时，混排才不会显得像两个 App —— 所以这里不再
 * 各写一份常量，而是直接吃插值后的 Material 配色，动画自然就同步了。
 */
private fun catMiuixColorsFrom(scheme: ColorScheme): MiuixColors {
    // 动画跨过明暗中线时切换工厂：两边所有字段都是显式给的，所以切换本身不产生跳变。
    val dark = scheme.background.luminance() < 0.35f
    return if (dark) {
        miuixDarkColorScheme(
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            primaryVariant = scheme.primary,
            onPrimaryVariant = scheme.onPrimaryContainer,
            secondary = scheme.surfaceVariant,
            onSecondary = scheme.onSurfaceVariant,
            secondaryVariant = scheme.surfaceVariant,
            onSecondaryVariant = scheme.onSurface,
            secondaryContainer = scheme.surfaceVariant,
            onSecondaryContainer = scheme.onSurfaceVariant,
            background = scheme.background,
            onBackground = scheme.onBackground,
            onBackgroundVariant = scheme.onSurfaceVariant,
            surface = scheme.surface,
            onSurface = scheme.onSurface,
            surfaceVariant = scheme.surfaceVariant,
            surfaceContainer = scheme.surface,
            onSurfaceContainer = scheme.onSurface,
            surfaceContainerHigh = scheme.surfaceVariant,
            onSurfaceContainerHigh = scheme.onSurfaceVariant,
            outline = scheme.outline,
            dividerLine = scheme.outlineVariant,
            error = scheme.error,
            onError = scheme.onError,
        )
    } else {
        miuixLightColorScheme(
            primary = scheme.primary,
            onPrimary = scheme.onPrimary,
            primaryVariant = scheme.primary,
            onPrimaryVariant = scheme.onPrimaryContainer,
            secondary = scheme.surfaceVariant,
            onSecondary = scheme.onSurfaceVariant,
            secondaryVariant = scheme.surfaceVariant,
            onSecondaryVariant = scheme.onSurface,
            secondaryContainer = scheme.surfaceVariant,
            onSecondaryContainer = scheme.onSurfaceVariant,
            background = scheme.background,
            onBackground = scheme.onBackground,
            onBackgroundVariant = scheme.onSurfaceVariant,
            surface = scheme.surface,
            onSurface = scheme.onSurface,
            surfaceVariant = scheme.surfaceVariant,
            surfaceContainer = scheme.surface,
            onSurfaceContainer = scheme.onSurface,
            surfaceContainerHigh = scheme.surfaceVariant,
            onSurfaceContainerHigh = scheme.onSurfaceVariant,
            outline = scheme.outline,
            dividerLine = scheme.outlineVariant,
            error = scheme.error,
            onError = scheme.onError,
        )
    }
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

