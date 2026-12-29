package top.shotaro.keel.ui.theme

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
import top.shotaro.keel.data.preferences.AccentPalette
import top.shotaro.keel.data.preferences.AppThemeMode
import top.shotaro.keel.data.preferences.AppearanceSettings

@Composable
fun KeelMailTheme(
    appearanceSettings: AppearanceSettings = AppearanceSettings(),
    content: @Composable () -> Unit,
) {
    val darkTheme = when (appearanceSettings.themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val (lightPrimary, darkPrimary) = when (appearanceSettings.accentPalette) {
        AccentPalette.BLUE -> Color(0xFF315D8A) to Color(0xFFA8C9FF)
        AccentPalette.GREEN -> Color(0xFF326B4A) to Color(0xFFA5D6B0)
        AccentPalette.PURPLE -> Color(0xFF6750A4) to Color(0xFFD0BCFF)
        AccentPalette.AMBER -> Color(0xFF805500) to Color(0xFFFFD180)
    }
    val colorScheme = when {
        appearanceSettings.dynamicColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> darkColorScheme(primary = darkPrimary)
        else -> lightColorScheme(primary = lightPrimary)
    }.let { scheme ->
        if (darkTheme && appearanceSettings.pureBlackBackground) {
            scheme.copy(
                background = Color.Black,
                surface = Color.Black,
                surfaceVariant = Color(0xFF171717),
                surfaceContainer = Color(0xFF0A0A0A),
                surfaceContainerLow = Color.Black,
                surfaceContainerHigh = Color(0xFF111111),
            )
        } else {
            scheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content,
    )
}
