package com.example.hellocompose.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.hellocompose.R

/**
 * Дизайн-токены в духе OpenCode: нейтральные серые поверхности, тонкие
 * границы вместо теней, маленькие радиусы и акцент только на действиях.
 */
@Immutable
data class OcColors(
    val isDark: Boolean,
    val bgDeep: Color,
    val bgBase: Color,
    val layer01: Color,
    val layer02: Color,
    val layer03: Color,
    val layer04: Color,
    val bgInverse: Color,
    val textInverse: Color,
    val bgAccent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val textBase: Color,
    val textMuted: Color,
    val textFaint: Color,
    val textAccent: Color,
    val borderBase: Color,
    val borderMuted: Color,
    val borderStrong: Color,
    val iconBase: Color,
    val iconMuted: Color,
    val userBubbleBg: Color,
    val userBubbleText: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val info: Color,
)

private val OcBlue = Color(0xFF3B5CF6)

private val LightBase = OcColors(
    isDark = false,
    bgDeep = Color(0xFFFAFAFA),
    bgBase = Color(0xFFFFFFFF),
    layer01 = Color(0xFFFAFAFA),
    layer02 = Color(0xFFF2F2F2),
    layer03 = Color(0xFFEEEEEE),
    layer04 = Color(0xFFDBDBDB),
    bgInverse = Color(0xFF161616),
    textInverse = Color(0xFFFAFAFA),
    bgAccent = OcBlue,
    onAccent = Color.White,
    accentSoft = Color(0xFFECF1FE),
    textBase = Color(0xFF161616),
    textMuted = Color(0xFF5C5C5C),
    textFaint = Color(0xFF808080),
    textAccent = Color(0xFF3B5CF6),
    borderBase = Color(0x1A000000),
    borderMuted = Color(0x14000000),
    borderStrong = Color(0x33000000),
    iconBase = Color(0xFF3A3A3A),
    iconMuted = Color(0xFF808080),
    userBubbleBg = Color(0xFFECF1FE),
    userBubbleText = Color(0xFF2C47C8),
    success = Color(0xFF198B43),
    warning = Color(0xFF8F6E1E),
    danger = Color(0xFFB82D35),
    info = Color(0xFF3250DF),
)

private val DarkBase = OcColors(
    isDark = true,
    bgDeep = Color(0xFF080808),
    bgBase = Color(0xFF161616),
    layer01 = Color(0xFF242424),
    layer02 = Color(0xFF2E2E2E),
    layer03 = Color(0xFF3A3A3A),
    layer04 = Color(0xFF5C5C5C),
    bgInverse = Color(0xFFFFFFFF),
    textInverse = Color(0xFF161616),
    bgAccent = OcBlue,
    onAccent = Color.White,
    accentSoft = Color(0xFF021945),
    textBase = Color(0xFFFAFAFA),
    textMuted = Color(0xFFAEAEAE),
    textFaint = Color(0xFF808080),
    textAccent = Color(0xFFA2BCFF),
    borderBase = Color(0x1AFFFFFF),
    borderMuted = Color(0x14FFFFFF),
    borderStrong = Color(0x33FFFFFF),
    iconBase = Color(0xFFDBDBDB),
    iconMuted = Color(0xFF808080),
    userBubbleBg = Color(0xFF021945),
    userBubbleText = Color(0xFFC3D4FD),
    success = Color(0xFF6BD586),
    warning = Color(0xFFF2CF76),
    danger = Color(0xFFF17471),
    info = Color(0xFF7698FD),
)

/** Акцент пользователя накладывается на нейтральную базу. */
fun ocColors(dark: Boolean, accent: Color): OcColors {
    val base = if (dark) DarkBase else LightBase
    val textAccent = if (dark) {
        lerp(accent, Color.White, 0.38f)
    } else {
        lerp(accent, Color.Black, 0.22f)
    }
    return base.copy(
        bgAccent = accent,
        onAccent = if (accent.luminance() > 0.55f) Color.Black else Color.White,
        textAccent = textAccent,
        accentSoft = if (dark) lerp(base.bgBase, accent, 0.18f)
        else lerp(Color.White, accent, 0.12f),
        userBubbleBg = if (dark) lerp(base.bgBase, accent, 0.18f)
        else lerp(Color.White, accent, 0.12f),
        userBubbleText = textAccent,
    )
}

val LocalOcColors = staticCompositionLocalOf { LightBase }

object OcTheme {
    val colors: OcColors
        @Composable get() = LocalOcColors.current
}

/** Spacing scale: 2 / 4 / 8 / 12 / 16 / 24 / 32 / 48. */
object OcSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp
    val gutter = 16.dp
}

val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
)

val MonoFamily = FontFamily(
    Font(R.font.ibm_plex_mono_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_mono_medium, FontWeight.Medium),
)

private val OcTypography = Typography(
    displayLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 48.sp),
    displayMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 40.sp),
    displaySmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 36.sp),
    headlineLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 28.sp),
    headlineSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = InterFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 15.sp),
)

private val OcShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(8.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
)

private fun Color.onAccent(): Color =
    if (luminance() > 0.55f) Color.Black else Color.White

private fun materialScheme(colors: OcColors) = if (colors.isDark) {
    darkColorScheme(
        primary = colors.bgAccent,
        onPrimary = colors.onAccent,
        primaryContainer = colors.accentSoft,
        onPrimaryContainer = colors.textBase,
        secondary = colors.textMuted,
        onSecondary = colors.bgBase,
        secondaryContainer = colors.layer02,
        onSecondaryContainer = colors.textBase,
        tertiary = colors.textAccent,
        onTertiary = colors.bgBase,
        background = colors.bgDeep,
        onBackground = colors.textBase,
        surface = colors.bgBase,
        onSurface = colors.textBase,
        surfaceVariant = colors.layer02,
        onSurfaceVariant = colors.textMuted,
        outline = colors.borderStrong,
        outlineVariant = colors.borderBase,
        error = colors.danger,
        onError = Color(0xFF16090A),
        surfaceContainer = colors.layer01,
        surfaceContainerHigh = colors.layer02,
        surfaceContainerHighest = colors.layer03,
    )
} else {
    lightColorScheme(
        primary = colors.bgAccent,
        onPrimary = colors.onAccent,
        primaryContainer = colors.accentSoft,
        onPrimaryContainer = colors.textBase,
        secondary = colors.textMuted,
        onSecondary = colors.bgBase,
        secondaryContainer = colors.layer02,
        onSecondaryContainer = colors.textBase,
        tertiary = colors.textAccent,
        onTertiary = colors.bgBase,
        background = colors.bgDeep,
        onBackground = colors.textBase,
        surface = colors.bgBase,
        onSurface = colors.textBase,
        surfaceVariant = colors.layer02,
        onSurfaceVariant = colors.textMuted,
        outline = colors.borderStrong,
        outlineVariant = colors.borderBase,
        error = colors.danger,
        onError = Color.White,
        surfaceContainer = colors.layer01,
        surfaceContainerHigh = colors.layer02,
        surfaceContainerHighest = colors.layer03,
    )
}

/** Единая тема приложения: нейтральная база + настраиваемый акцент. */
@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    accent: Color = Color(0xFF3B5CF6),
    content: @Composable () -> Unit
) {
    val colors = ocColors(darkTheme, accent)
    CompositionLocalProvider(LocalOcColors provides colors) {
        MaterialTheme(
            colorScheme = materialScheme(colors),
            typography = OcTypography,
            shapes = OcShapes
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.onBackground,
                content = content
            )
        }
    }
}

/** Пресеты акцентных цветов для выбора в настройках. */
val AccentPresets: List<Pair<String, String>> = listOf(
    "#3B5CF6" to "Синий",
    "#FFA000" to "Оранжевый",
    "#FFC107" to "Янтарный",
    "#F4511E" to "Коралловый",
    "#42A5F5" to "Голубой",
    "#26A69A" to "Бирюзовый",
    "#66BB6A" to "Зелёный",
    "#AB47BC" to "Фиолетовый",
    "#EC407A" to "Розовый",
    "#EF5350" to "Красный"
)

fun accentColor(hex: String, fallback: Color = Color(0xFF3B5CF6)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
