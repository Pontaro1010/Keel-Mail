package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.TransportSecurity

class MailCredentialNormalizerTest {
    @Test
    fun rejectsPasswordAuthenticationForGoogleMail() {
        val gmailAccount = account(imapHost = "imap.gmail.com").copy(emailAddress = "person@gmail.com")

        try {
            normalizeMailPassword(gmailAccount, "app-password")
            throw AssertionError("Expected Gmail password authentication to be rejected")
        } catch (expected: IllegalArgumentException) {
            assertEquals("person@gmail.com: メールアカウントにログインできませんでした。", expected.message)
            assertFalse(expected.message.orEmpty().contains("認証方式"))
        }
    }

    @Test
    fun preservesGmailOAuthAccessTokenAndOtherMailPasswords() {
        val gmailOAuthAccount = account(imapHost = "imap.gmail.com").copy(
            emailAddress = "person@gmail.com",
            authType = MailAuthType.GMAIL_OAUTH,
        )
        val passwordAccount = account(imapHost = "imap.example.com")

        assertEquals("oauth-access-token", normalizeMailPassword(gmailOAuthAccount, "oauth-access-token"))
        assertEquals("a password with spaces", normalizeMailPassword(passwordAccount, "a password with spaces"))
    }

    @Test
    fun normalizesGmailUsernameToFullEmailAddress() {
        val accountWithoutDomain = account(imapHost = "imap.gmail.com").copy(
            emailAddress = "user@gmail.com",
            username = "user",
        )
        assertEquals("user@gmail.com", normalizeMailUsername(accountWithoutDomain))

        val accountWithDomain = account(imapHost = "imap.gmail.com").copy(
            emailAddress = "user@gmail.com",
            username = "user@gmail.com",
        )
        assertEquals("user@gmail.com", normalizeMailUsername(accountWithDomain))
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
