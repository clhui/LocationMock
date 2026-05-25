package com.dingwei.locationmock.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

// 品牌色
val Teal500 = Color(0xFF009688)
val Teal700 = Color(0xFF00796B)
val Teal200 = Color(0xFF80CBC4)
val Orange500 = Color(0xFFFF5722)
val Green500 = Color(0xFF4CAF50)
val Red500 = Color(0xFFF44336)

private val DarkColorScheme = darkColorScheme(
    primary = Teal200,
    secondary = Teal500,
    tertiary = Orange500,
    background = Color(0xFF121212),
    surface = Color(0xFF1E1E1E),
    surfaceVariant = Color(0xFF2C2C2C),
)

private val LightColorScheme = lightColorScheme(
    primary = Teal700,
    secondary = Teal500,
    tertiary = Orange500,
    background = Color(0xFFF5F5F5),
    surface = Color.White,
    surfaceVariant = Color(0xFFE0E0E0),
)

@Composable
fun LocationMockTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.primary.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography(),
        content = content
    )
}
