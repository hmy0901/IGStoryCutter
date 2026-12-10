package com.hmy0901.igstorycutter.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val FallbackLightColors = lightColorScheme(
    primary = Color(0xFFC13584),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD8EC),
    onPrimaryContainer = Color(0xFF3E0024),
    secondary = Color(0xFF833AB4),
    onSecondary = Color.White,
    tertiary = Color(0xFFF56040)
)

private val FallbackDarkColors = darkColorScheme(
    primary = Color(0xFFFFAFD8),
    onPrimary = Color(0xFF63003D),
    primaryContainer = Color(0xFF8E0059),
    onPrimaryContainer = Color(0xFFFFD8EC),
    secondary = Color(0xFFD8B9FF),
    onSecondary = Color(0xFF3E0075),
    tertiary = Color(0xFFFFB59D)
)

@Composable
fun IGStoryCutterTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> FallbackDarkColors
        else -> FallbackLightColors
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
