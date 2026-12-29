package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity

class MailSessionFactoryTest {
    private val sessionFactory = MailSessionFactory()

    @Test
    fun enablesCertificateCheckedSslForSmtp() {
        val account = account(TransportSecurity.SSL_TLS)

        assertEquals("true", sessionFactory.smtpProperties(account).getProperty("mail.smtp.ssl.enable"))
        assertEquals("PLAIN LOGIN", sessionFactory.smtpProperties(account).getProperty("mail.smtp.auth.mechanisms"))
        assertEquals("true", sessionFactory.smtpProperties(account).getProperty("mail.smtp.auth"))
    }

    @Test
    fun requiresStarttlsInsteadOfFallingBackToPlaintext() {
        val account = account(TransportSecurity.STARTTLS)

        assertEquals("true", sessionFactory.smtpProperties(account).getProperty("mail.smtp.starttls.required"))
        assertNull(sessionFactory.smtpProperties(account).getProperty("mail.smtp.ssl.enable"))
    }

    private fun account(security: TransportSecurity) = MailAccountSettings(
        id = "account",
        emailAddress = "person@example.test",
        displayName = "Person",
        username = "person@example.test",
        imapHost = "imap.example.test",
        imapPort = 993,
        imapSecurity = security,
        smtpHost = "smtp.example.test",
        smtpPort = 465,
        smtpSecurity = security,
    )
}
