package top.shotaro.keel.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceSettingsTest {
    @Test
    fun supportsThreeListDensityPresets() {
        val compact = AppearanceSettings().withListDensityPreset(ListDensity.COMPACT)
        assertEquals(0, compact.listVerticalSpacingDp)
        assertEquals(4, compact.listHorizontalPaddingDp)
        assertEquals(28, compact.senderAvatarSizeDp)
        val normal = AppearanceSettings().withListDensityPreset(ListDensity.NORMAL)
        assertEquals(4, normal.listVerticalSpacingDp)
        assertEquals(10, normal.listHorizontalPaddingDp)
        assertEquals(36, normal.senderAvatarSizeDp)
        val wide = AppearanceSettings().withListDensityPreset(ListDensity.WIDE)
        assertEquals(8, wide.listVerticalSpacingDp)
        assertEquals(14, wide.listHorizontalPaddingDp)
        assertEquals(40, wide.senderAvatarSizeDp)
    }

    @Test
    fun readsTheFormerComfortableDensityAsWide() {
        val settings = AppearanceSettings.fromMap(mapOf("listDensity" to "COMFORTABLE"))

        assertEquals(ListDensity.WIDE, settings.listDensity)
    }

    @Test
    fun widgetStyleSurvivesAppearanceSettingsSerialization() {
        val settings = AppearanceSettings(widgetStyle = WidgetStyle.MINIMAL)

        assertEquals(settings, AppearanceSettings.fromMap(settings.toMap()))
        assertEquals(
            WidgetStyle.CARDS,
            AppearanceSettings.fromMap(mapOf("widgetStyle" to "UNKNOWN")).widgetStyle,
        )
    }
}