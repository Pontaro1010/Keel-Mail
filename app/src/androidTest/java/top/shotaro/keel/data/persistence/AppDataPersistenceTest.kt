package top.shotaro.keel.data.persistence

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.data.repository.RoomInboxRepository
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import top.shotaro.keel.domain.mail.MailMessage
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class AppDataPersistenceTest {
    @Test
    fun accountSettingsAndCredentialsSurviveStoreRecreation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
        val settingsStore = AccountSettingsStore(context)
        val credentialStore = AndroidKeystoreCredentialStore(context)

        try {
            settingsStore.save(account)
            credentialStore.savePassword(account.id, "test-password")

            assertEquals(account, AccountSettingsStore(context).accounts.first().single { it.id == account.id })
            assertEquals("test-password", AndroidKeystoreCredentialStore(context).password(account.id))
        } finally {
            credentialStore.removePassword(account.id)
            settingsStore.remove(account.id)
        }
    }

    @Test
    fun emailsSurviveDatabaseRecreation() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "keel-mail-persistence-${UUID.randomUUID()}.db"
        val message = MailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 1L,
            uid = 1L,
            messageId = "<persisted@example.test>",
            senderName = "Sender",
            senderAddress = "sender@example.test",
            subject = "Persistent mail",
            snippet = "Body",
            receivedAtEpochMillis = 1L,
            isUnread = true,
            recipientAddress = null,
            recipientHeaderName = null,
        )

        try {
            val database = Room.databaseBuilder(context, KeelMailDatabase::class.java, databaseName).build()
            try {
                RoomInboxRepository(database.emailDao()).saveMessages(listOf(message))
            } finally {
                database.close()
            }

            val reopenedDatabase = Room.databaseBuilder(
                context,
                KeelMailDatabase::class.java,
                databaseName,
            ).build()
            try {
                assertEquals(
                    listOf(message),
                    RoomInboxRepository(reopenedDatabase.emailDao()).observeInbox().first(),
                )
            } finally {
                reopenedDatabase.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
