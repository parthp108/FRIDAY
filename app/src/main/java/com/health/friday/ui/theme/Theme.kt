package com.health.friday.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = DarkFridayColorScheme.royalBlue,
    onPrimary = DarkFridayColorScheme.pureWhite,
    primaryContainer = DarkFridayColorScheme.cardLight,
    onPrimaryContainer = DarkFridayColorScheme.text,
    secondary = DarkFridayColorScheme.sky,
    onSecondary = DarkFridayColorScheme.deepNavy,
    secondaryContainer = DarkFridayColorScheme.surfaceHighlight,
    onSecondaryContainer = DarkFridayColorScheme.text,
    tertiary = DarkFridayColorScheme.cyan,
    onTertiary = DarkFridayColorScheme.deepNavy,
    background = DarkFridayColorScheme.background,
    onBackground = DarkFridayColorScheme.text,
    surface = DarkFridayColorScheme.card,
    onSurface = DarkFridayColorScheme.text,
    surfaceVariant = DarkFridayColorScheme.cardLight,
    onSurfaceVariant = DarkFridayColorScheme.muted,
    outline = DarkFridayColorScheme.borderBright,
    outlineVariant = DarkFridayColorScheme.border,
    error = DarkFridayColorScheme.red,
    onError = DarkFridayColorScheme.pureWhite
)

private val LightColorScheme = lightColorScheme(
    primary = LightFridayColorScheme.royalBlue,
    onPrimary = LightFridayColorScheme.pureWhite,
    primaryContainer = LightFridayColorScheme.surfaceHighlight,
    onPrimaryContainer = LightFridayColorScheme.text,
    secondary = LightFridayColorScheme.blue,
    onSecondary = LightFridayColorScheme.pureWhite,
    secondaryContainer = LightFridayColorScheme.cardLight,
    onSecondaryContainer = LightFridayColorScheme.text,
    tertiary = LightFridayColorScheme.sky,
    onTertiary = LightFridayColorScheme.pureWhite,
    background = LightFridayColorScheme.background,
    onBackground = LightFridayColorScheme.text,
    surface = LightFridayColorScheme.card,
    onSurface = LightFridayColorScheme.text,
    surfaceVariant = LightFridayColorScheme.cardLight,
    onSurfaceVariant = LightFridayColorScheme.muted,
    outline = LightFridayColorScheme.borderBright,
    outlineVariant = LightFridayColorScheme.border,
    error = LightFridayColorScheme.red,
    onError = LightFridayColorScheme.pureWhite
)

val FridayShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun FRIDAYTheme(
    darkTheme: Boolean = false,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val fridayColors = if (darkTheme) DarkFridayColorScheme else LightFridayColorScheme
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    CompositionLocalProvider(
        LocalFridayColors provides fridayColors,
        LocalDarkTheme provides darkTheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = FridayShapes,
            content = content
        )
    }
}
