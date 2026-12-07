package com.example.hellocompose.widget

import androidx.compose.ui.graphics.Color

/** Палитра виджетов: только две темы, без прозрачности и размеров. */
data class WidgetPalette(
    val background: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val checkbox: Color
)

object WidgetTheme {

    fun palette(theme: String): WidgetPalette = when (theme) {
        "light" -> WidgetPalette(
            background = Color(0xFFF2F2F5),
            text = Color(0xFF161616),
            muted = Color(0xFF5C5C66),
            accent = Color(0xFF3B5CF6),
            checkbox = Color(0xFF8A8A96)
        )
        else -> WidgetPalette(
            background = Color(0xFF1B1B1F),
            text = Color(0xFFFFFFFF),
            muted = Color(0xFFB0B0B8),
            accent = Color(0xFFFFA000),
            checkbox = Color(0xFFB0B0B8)
        )
    }
}
