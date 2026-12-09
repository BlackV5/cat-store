package com.blackv5.catstore.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import top.yukonga.miuix.kmp.theme.Colors as MiuixColors
import top.yukonga.miuix.kmp.theme.darkColorScheme as miuixDarkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme as miuixLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

@Composable
fun CatStoreTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = CatTypography,
        shapes = CatShapes,
        content = content,
    )
}

/**
 * Miuix 的配色，按 Cat Store 的珊瑚 / 米白 / 墨色重新映射。
 *
 * 两套主题并存：Material3 负责布局与文字排版，Miuix 负责开关、列表行、分组卡片这些
 * 「MIUI 手感」的控件。只有当两边用同一组颜色时，混排才不会显得像两个 App。
 */
@Composable
fun catMiuixColors(darkTheme: Boolean = isSystemInDarkTheme()): MiuixColors =
    catMiuixColorsFor(darkTheme)

/**
 * 非 Composable 版本：配色对象要在 recomposition 之间保持同一实例，
 * 所以调用方用 `remember(darkTheme) { catMiuixColorsFor(darkTheme) }` 缓存它。
 */
fun catMiuixColorsFor(darkTheme: Boolean): MiuixColors =
    if (darkTheme) {
        miuixDarkColorScheme(
            primary = Color(0xFFFFB59B),
            onPrimary = Color(0xFF4B1A07),
            primaryVariant = Color(0xFFFF8F6B),
            onPrimaryVariant = Color(0xFF6B2D15),
            secondary = Color(0xFF2E271F),
            onSecondary = Color(0xFFF2E7DC),
            secondaryVariant = Color(0xFF2E271F),
            onSecondaryVariant = Color(0xFFF2E7DC),
            secondaryContainer = Color(0xFF2E271F),
            onSecondaryContainer = Color(0xFFD3C5B6),
            background = Color(0xFF17130F),
            onBackground = Color(0xFFF2E7DC),
            onBackgroundVariant = Color(0xFFD3C5B6),
            surface = Color(0xFF201B16),
            onSurface = Color(0xFFF2E7DC),
            surfaceVariant = Color(0xFF2E271F),
            surfaceContainer = Color(0xFF241E18),
            onSurfaceContainer = Color(0xFFF2E7DC),
            surfaceContainerHigh = Color(0xFF2E271F),
            onSurfaceContainerHigh = Color(0xFFD3C5B6),
            outline = Color(0xFF8C7F71),
            dividerLine = Color(0xFF473E35),
            error = Color(0xFFFFB4AB),
            onError = Color(0xFF690005),
        )
    } else {
        miuixLightColorScheme(
            primary = CatCoral,
            onPrimary = Color.White,
            primaryVariant = CatCoral,
            onPrimaryVariant = Color(0xFF3F1407),
            secondary = Color(0xFFF2E9DC),
            onSecondary = Color(0xFF6D6155),
            secondaryVariant = Color(0xFFF7F0E6),
            onSecondaryVariant = Color(0xFF201B16),
            secondaryContainer = Color(0xFFF2E9DC),
            onSecondaryContainer = Color(0xFF6D6155),
            background = CatCream,
            onBackground = CatInk,
            onBackgroundVariant = Color(0xFF6D6155),
            surface = Color(0xFFFFFDF8),
            onSurface = CatInk,
            surfaceVariant = Color(0xFFF2E9DC),
            surfaceContainer = Color(0xFFFFFDF8),
            onSurfaceContainer = CatInk,
            surfaceContainerHigh = Color(0xFFF5EDE2),
            onSurfaceContainerHigh = Color(0xFF6D6155),
            outline = Color(0xFFD9CCBC),
            dividerLine = Color(0xFFE9DFD2),
            error = Color(0xFFB3261E),
            onError = Color.White,
        )
    }

