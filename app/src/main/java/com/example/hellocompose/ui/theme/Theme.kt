package com.example.hellocompose.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

val JarvisBackground = Color(0xFF0D0D10)
val JarvisSurface = Color(0xFF1B1B1F)
val JarvisSurfaceVariant = Color(0xFF232327)
val JarvisAccent = Color(0xFFFFA000)
val JarvisMuted = Color(0xFF9A9AA0)
val JarvisText = Color(0xFFF2F2F5)

/** Пресеты акцентных цветов для выбора в настройках. */
val AccentPresets: List<Pair<String, String>> = listOf(
    "#FFA000" to "Оранжевый",
    "#FFC107" to "Янтарный",
    "#F4511E" to "Коралловый",
    "#42A5F5" to "Синий",
    "#26A69A" to "Бирюзовый",
    "#66BB6A" to "Зелёный",
    "#AB47BC" to "Фиолетовый",
    "#EC407A" to "Розовый",
    "#EF5350" to "Красный"
)

fun accentColor(hex: String, fallback: Color = JarvisAccent): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

private fun Color.onAccent(): Color =
    if (luminance() > 0.5f) Color.Black else Color.White

private fun darkScheme(accent: Color) = darkColorScheme(
    primary = accent,
    onPrimary = accent.onAccent(),
    primaryContainer = lerp(JarvisSurface, accent, 0.32f),
    onPrimaryContainer = JarvisText,
    secondary = accent,
    onSecondary = accent.onAccent(),
    secondaryContainer = lerp(JarvisSurface, accent, 0.22f),
    onSecondaryContainer = JarvisText,
    tertiary = accent,
    onTertiary = accent.onAccent(),
    background = JarvisBackground,
    onBackground = JarvisText,
    surface = JarvisSurface,
    onSurface = JarvisText,
    surfaceVariant = JarvisSurfaceVariant,
    onSurfaceVariant = Color(0xFFCFCFD4),
    outline = Color(0xFF3A3A40),
    outlineVariant = Color(0xFF2A2A2F),
    error = Color(0xFFFF6B6B),
    onError = Color.Black
)

private fun lightScheme(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = accent.onAccent(),
    primaryContainer = lerp(Color.White, accent, 0.30f),
    onPrimaryContainer = Color(0xFF16161A),
    secondary = accent,
    onSecondary = accent.onAccent(),
    secondaryContainer = lerp(Color.White, accent, 0.22f),
    onSecondaryContainer = Color(0xFF16161A),
    tertiary = accent,
    onTertiary = accent.onAccent(),
    background = Color(0xFFF6F6F9),
    onBackground = Color(0xFF16161A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF16161A),
    surfaceVariant = Color(0xFFEDEDF2),
    onSurfaceVariant = Color(0xFF5A5A62),
    outline = Color(0xFFC4C4CC),
    outlineVariant = Color(0xFFDDDDE3),
    error = Color(0xFFB3261E),
    onError = Color.White
)

/** Единая тема приложения: акцент настраивается пользователем. */
@Composable
fun JarvisTheme(
    darkTheme: Boolean = true,
    accent: Color = JarvisAccent,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) darkScheme(accent) else lightScheme(accent)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            content = content
        )
    }
}
