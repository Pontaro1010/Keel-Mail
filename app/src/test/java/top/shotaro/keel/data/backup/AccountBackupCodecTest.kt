package top.shotaro.keel.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.AccountLogo
import top.shotaro.keel.data.preferences.TransportSecurity
import java.security.GeneralSecurityException

class AccountBackupCodecTest {
    @Test
    fun encryptedBackupRoundTripsAccountSettingsAndPassword() {
        val expected = listOf(
            BackedUpMailAccount(account().copy(icon = AccountLogo.WORK), "application-password"),
        )

        val decoded = AccountBackupCodec.decode(
            AccountBackupCodec.encode(expected, "a-strong-backup-passphrase"),
            "a-strong-backup-passphrase",
        )

        assertEquals(expected, decoded)
    }

    @Test
    fun encryptedBackupIncludesApplicationSettings() {
        val expected = mapOf("appearance.themeMode" to "DARK", "security.blockScreenshots" to "true")
        val decoded = AccountBackupCodec.decodePackage(
            AccountBackupCodec.encode(emptyList(), "a-strong-backup-passphrase", expected),
            "a-strong-backup-passphrase",
        )
        assertEquals(emptyList<BackedUpMailAccount>(), decoded.accounts)
        assertEquals(expected, decoded.appSettings)
    }

    @Test
    fun backupCannotBeDecodedWithWrongPassphrase() {
        val encoded = AccountBackupCodec.encode(
            listOf(BackedUpMailAccount(account(), null)),
            "a-strong-backup-passphrase",
        )

        assertThrows(GeneralSecurityException::class.java) {
            AccountBackupCodec.decode(encoded, "another-strong-passphrase")
        }
    }

    @Test
    fun rejectsShortPassphrase() {
        assertThrows(IllegalArgumentException::class.java) {
            AccountBackupCodec.encode(listOf(BackedUpMailAccount(account(), null)), "short")
        }
    }

    private fun account() = MailAccountSettings(
        id = "account-id",
        emailAddress = "mail@example.com",
        displayName = "Example",
        drawerName = "Work",
        username = "mail@example.com",
        imapHost = "imap.example.com",
        imapPort = 993,
        imapSecurity = TransportSecurity.SSL_TLS,
        smtpHost = "smtp.example.com",
        smtpPort = 465,
        smtpSecurity = TransportSecurity.SSL_TLS,
    )
}
