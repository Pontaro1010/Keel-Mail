package top.shotaro.keel.data.local

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AccountSettingsStoreTest {
    @Test
    fun persistsAccountSettingsAndEncryptsCredential() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settingsStore = AccountSettingsStore(context)
        val credentialStore = AndroidKeystoreCredentialStore(context)
        val account = MailAccountSettings(
            id = UUID.randomUUID().toString(),
            emailAddress = "person@example.test",
            displayName = "Person",
            username = "person@example.test",
            imapHost = "imap.example.test",
            imapPort = 993,
            imapSecurity = TransportSecurity.SSL_TLS,
            smtpHost = "smtp.example.test",
            smtpPort = 465,
            smtpSecurity = TransportSecurity.SSL_TLS,
        )

        try {
            credentialStore.savePassword(account.id, "test-app-password")
            settingsStore.save(account)
            assertEquals(account, settingsStore.accounts.first().single { it.id == account.id })
            assertEquals("test-app-password", credentialStore.password(account.id))
        } finally {
            credentialStore.removePassword(account.id)
            settingsStore.remove(account.id)
        }

        assertNull(credentialStore.password(account.id))
        assertEquals(emptyList<MailAccountSettings>(), settingsStore.accounts.first())
    }
}
