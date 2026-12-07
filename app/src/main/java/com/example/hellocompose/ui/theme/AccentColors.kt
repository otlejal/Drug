package com.example.hellocompose.ui.theme

import androidx.compose.ui.graphics.Color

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

/** Проверяет HEX вида `#RRGGBB` (решётка необязательна) и возвращает канонический цвет. */
fun parseAccentHex(raw: String): String? {
    val trimmed = raw.trim()
    if (!trimmed.matches(Regex("#?[0-9A-Fa-f]{6}"))) return null
    return "#" + trimmed.removePrefix("#").uppercase()
}

fun accentColor(hex: String, fallback: Color = Color(0xFF3B5CF6)): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
