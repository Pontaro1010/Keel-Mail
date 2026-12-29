package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Test
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity

class MailCredentialNormalizerTest {
    @Test
    fun removesGoogleAppPasswordDisplaySpaces() {
        assertEquals(
            "abcd1234efgh5678",
            normalizeMailPassword(
                account(imapHost = "imap.gmail.com"),
                "abcd 1234 efgh 5678",
            ),
        )
    }

    @Test
    fun preservesPasswordsForOtherProvidersAndNonGroupedGmailPasswords() {
        val passwordWithSpaces = "a password with spaces"

        assertEquals(
            passwordWithSpaces,
            normalizeMailPassword(account(imapHost = "imap.example.com"), passwordWithSpaces),
        )
        assertEquals(
            passwordWithSpaces,
            normalizeMailPassword(account(imapHost = "imap.gmail.com"), passwordWithSpaces),
        )
    }

    private fun account(imapHost: String) = MailAccountSettings(
        id = "account",
        emailAddress = "person@example.test",
        displayName = "Person",
        username = "person@example.test",
        imapHost = imapHost,
        imapPort = 993,
        imapSecurity = TransportSecurity.SSL_TLS,
        smtpHost = "smtp.example.test",
        smtpPort = 465,
        smtpSecurity = TransportSecurity.SSL_TLS,
    )
}
