package top.shotaro.keel.data.mail

import jakarta.mail.AuthenticationFailedException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailConnectionDiagnosticsTest {
    @Test
    fun authenticationFailureExplainsCauseAndRedactsSensitiveValues() {
        val error = AuthenticationFailedException(
            "AUTHENTICATE failed for alex@example.com password=secret Bearer abcdefghijklmnopqrstuvwxyz0123456789",
        )

        val reason = MailConnectionDiagnostics.failureReason(error)

        assertTrue(reason.contains("server rejected authentication"))
        assertFalse(reason.contains("alex@example.com"))
        assertFalse(reason.contains("secret"))
        assertFalse(reason.contains("abcdefghijklmnopqrstuvwxyz0123456789"))
    }
}
