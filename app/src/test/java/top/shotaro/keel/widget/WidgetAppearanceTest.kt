package top.shotaro.keel.widget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.preferences.AppThemeMode

class WidgetAppearanceTest {
    @Test
    fun widgetThemeHonorsForcedLightDarkAndSystemModes() {
        assertTrue(widgetIsDarkMode(AppThemeMode.DARK, systemIsDark = false))
        assertFalse(widgetIsDarkMode(AppThemeMode.LIGHT, systemIsDark = true))
        assertTrue(widgetIsDarkMode(AppThemeMode.SYSTEM, systemIsDark = true))
        assertFalse(widgetIsDarkMode(AppThemeMode.SYSTEM, systemIsDark = false))
    }
}