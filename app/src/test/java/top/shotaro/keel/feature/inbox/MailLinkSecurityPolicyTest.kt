package top.shotaro.keel.feature.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MailLinkSecurityPolicyTest {
    @Test
    fun removesKnownTrackingParametersButKeepsOtherQueryAndFragment() {
        assertEquals(
            "https://example.com/path?view=full#section",
            sanitizeMailLink("https://example.com/path?utm_source=mail&view=full&fbclid=track#section", true),
        )
    }

    @Test
    fun reportsInsecureAndPunycodeHosts() {
        val warnings = mailLinkWarnings("http://xn--bcher-kva.example/path")
        assertTrue(warnings.insecureHttp)
        assertTrue(warnings.punycodeHost)
    }
}
