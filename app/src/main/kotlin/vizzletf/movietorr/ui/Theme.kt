package vizzletf.movietorr.ui

import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import vizzletf.movietorr.ThemeMode

// tertiary is the "all good" colour, secondaryContainer the grey of chips and quiet buttons
private val light = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    background = Color(0xFFF2F2F7),
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF636366),
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color.White,
    secondaryContainer = Color(0xFFE3E3E8),
    onSecondaryContainer = Color.Black,
    outlineVariant = Color(0xFFD1D1D6),
    tertiary = Color(0xFF1E7B34),
    error = Color(0xFFD70015),
)

private val dark = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFA1A1A8),
    surfaceContainer = Color(0xFF2C2C2E),
    surfaceContainerHigh = Color(0xFF2C2C2E),
    secondaryContainer = Color(0xFF2C2C2E),
    onSecondaryContainer = Color.White,
    outlineVariant = Color(0xFF38383A),
    tertiary = Color(0xFF30D158),
    error = Color(0xFFFF6961),
)

@Composable
fun AppTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val isDark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val activity = LocalActivity.current as? ComponentActivity
    LaunchedEffect(isDark) {
        val clear = Color.Transparent.toArgb()
        val bars = if (isDark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, Color(0x80000000).toArgb())
        activity?.enableEdgeToEdge(bars, bars)
    }
    MaterialTheme(colorScheme = if (isDark) dark else light, content = content)
}
