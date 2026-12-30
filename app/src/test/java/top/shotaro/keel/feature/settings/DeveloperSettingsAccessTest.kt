package top.shotaro.keel.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperSettingsAccessTest {
    @Test
    fun unlocksOnTenthTapAndOnlyOnce() {
        var tapCount = 0
        repeat(9) {
            val result = registerDeveloperSettingsTap(tapCount, isEnabled = false)
            tapCount = result.tapCount
            assertFalse(result.justEnabled)
        }

        val unlocked = registerDeveloperSettingsTap(tapCount, isEnabled = false)
        assertEquals(10, unlocked.tapCount)
        assertTrue(unlocked.justEnabled)

        val laterTap = registerDeveloperSettingsTap(unlocked.tapCount, isEnabled = true)
        assertEquals(10, laterTap.tapCount)
        assertFalse(laterTap.justEnabled)
    }
}