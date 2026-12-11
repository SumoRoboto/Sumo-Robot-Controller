package com.example.sumoroboto.data.settings

import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val displayName: String) {
    DARK("Dark"),
    LIGHT("Light"),
    AUTO("System Auto")
}

enum class AppAccentColor(
    val primaryColor: Color
) {
    CYAN(Color(0xFF06B6D4)),
    BLUE(Color(0xFF3B82F6)),
    GREEN(Color(0xFF10B981)),
    AMBER(Color(0xFFF59E0B)),
    ORANGE(Color(0xFFF97316)),
    RED(Color(0xFFEF4444)),
    PURPLE(Color(0xFF8B5CF6)),
    PINK(Color(0xFFEC4899))
}
