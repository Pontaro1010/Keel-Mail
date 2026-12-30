package top.shotaro.keel

import org.junit.Test
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.data.preferences.validate

class MailAccountSettingsTest {
    @Test(expected = IllegalArgumentException::class)
    fun rejectsInvalidServerPort() {
        account(imapPort = 0).validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAddressWithoutSingleAtSign() {
        account(emailAddress = "invalid-address").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAddressWithMissingLocalOrDomainPart() {
        account(emailAddress = "@example.test").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsAddressWithTrailingAtSign() {
        account(emailAddress = "person@").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsLineBreaksInServerHost() {
        account(imapHost = "imap.example.test\r\nBAD").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsLineBreaksInDrawerName() {
        account().copy(drawerName = "Work\nOther").validate()
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOverlongDrawerName() {
        account().copy(drawerName = "x".repeat(41)).validate()
    }

    private fun account(
        emailAddress: String = "person@example.test",
        imapPort: Int = 993,
        imapHost: String = "imap.example.test",
    ) = MailAccountSettings(
        id = "account-id",
        emailAddress = emailAddress,
        displayName = "Person",
        username = "person@example.test",
        imapHost = imapHost,
        imapPort = imapPort,
        imapSecurity = TransportSecurity.SSL_TLS,
        smtpHost = "smtp.example.test",
        smtpPort = 465,
        smtpSecurity = TransportSecurity.SSL_TLS,
    )
}
