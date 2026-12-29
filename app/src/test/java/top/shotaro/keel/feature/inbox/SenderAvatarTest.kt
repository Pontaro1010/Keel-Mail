package top.shotaro.keel.feature.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SenderAvatarTest {
    @Test
    fun senderColorIsStableAndDistinctByAddress() {
        val firstHue = senderAvatarHue("first@example.com")

        assertEquals(firstHue, senderAvatarHue(" FIRST@example.com "))
        assertNotEquals(firstHue, senderAvatarHue("second@example.com"))
    }
}
