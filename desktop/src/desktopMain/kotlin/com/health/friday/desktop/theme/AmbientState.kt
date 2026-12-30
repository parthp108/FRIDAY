package com.health.friday.desktop.theme

import androidx.compose.ui.graphics.Color

enum class AmbientState(val primaryHue: Color, val secondaryHue: Color, val pulseSpeedMs: Int) {
    IDLE(
        primaryHue = Color(0xFF091632),
        secondaryHue = Color(0xFF1D3A75),
        pulseSpeedMs = 8000
    ),
    THINKING(
        primaryHue = Color(0xFF0F2147),
        secondaryHue = Color(0xFF3B82F6),
        pulseSpeedMs = 3000
    ),
    FOCUS(
        primaryHue = Color(0xFF091632),
        secondaryHue = Color(0xFF2563EB),
        pulseSpeedMs = 12000
    ),
    ALERT(
        primaryHue = Color(0xFF152C5C),
        secondaryHue = Color(0xFF93C5FD),
        pulseSpeedMs = 1800
    )
}
