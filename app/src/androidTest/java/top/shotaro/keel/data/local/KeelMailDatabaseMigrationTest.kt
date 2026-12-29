package top.shotaro.keel.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import top.shotaro.keel.data.repository.RoomInboxRepository
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class KeelMailDatabaseMigrationTest {
    @Test
    fun migrationFromVersionFourKeepsMailAndAddsHtmlColumn() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val databaseName = "keel-mail-migration-${UUID.randomUUID()}.db"
        val databaseFile = context.getDatabasePath(databaseName)
        databaseFile.parentFile?.mkdirs()
        val legacyDatabase = SQLiteDatabase.openOrCreateDatabase(databaseFile, null)
        legacyDatabase.execSQL(
            """
            CREATE TABLE emails (
                accountId TEXT NOT NULL,
                folder TEXT NOT NULL,
                uidValidity INTEGER NOT NULL,
                uid INTEGER NOT NULL,
                messageId TEXT,
                senderName TEXT,
                senderAddress TEXT NOT NULL,
                subject TEXT NOT NULL,
                snippet TEXT NOT NULL,
                receivedAtEpochMillis INTEGER NOT NULL,
                isUnread INTEGER NOT NULL,
                recipientAddress TEXT,
                recipientHeaderName TEXT,
                bodyText TEXT NOT NULL DEFAULT '',
                replyToAddress TEXT,
                PRIMARY KEY(accountId, folder, uidValidity, uid)
            )
            """.trimIndent(),
        )
        legacyDatabase.execSQL(
            "CREATE INDEX index_emails_accountId_folder_receivedAtEpochMillis " +
                "ON emails(accountId, folder, receivedAtEpochMillis)",
        )
        legacyDatabase.execSQL(
            """
            CREATE TABLE sync_cursors (
                accountId TEXT NOT NULL,
                folder TEXT NOT NULL,
                uidValidity INTEGER NOT NULL,
                highestUid INTEGER NOT NULL,
                PRIMARY KEY(accountId, folder)
            )
            """.trimIndent(),
        )
        legacyDatabase.execSQL(
            """
            INSERT INTO emails (
                accountId, folder, uidValidity, uid, messageId, senderName,
                senderAddress, subject, snippet, receivedAtEpochMillis, isUnread,
                recipientAddress, recipientHeaderName, bodyText, replyToAddress
            ) VALUES (
                'account', 'INBOX', 10, 4, '<saved@example.test>', 'Sender',
                'sender@example.test', 'Saved subject', 'Saved snippet', 1234, 1,
                'alias@example.test', 'to', 'Saved body', NULL
            )
            """.trimIndent(),
        )
        legacyDatabase.version = 4
        legacyDatabase.close()

        try {
            val database = KeelMailDatabase.createBuilder(context, databaseName).build()
            try {
                val migratedMail = RoomInboxRepository(database.emailDao()).observeInbox().first().single()

                assertEquals("Saved subject", migratedMail.subject)
                assertEquals("Saved body", migratedMail.bodyText)
                assertEquals("alias@example.test", migratedMail.recipientAddress)
                assertEquals("alias@example.test", migratedMail.toAddress)
                assertEquals(null, migratedMail.toHeader)
                assertEquals(null, migratedMail.htmlBody)
            } finally {
                database.close()
            }
        } finally {
            context.deleteDatabase(databaseName)
        }
    }
}
