package top.shotaro.keel.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import top.shotaro.keel.data.repository.RoomInboxRepository
import top.shotaro.keel.domain.mail.MailMessage

@RunWith(AndroidJUnit4::class)
class RoomInboxRepositoryTest {
    private lateinit var database: KeelMailDatabase
    private lateinit var repository: RoomInboxRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext<Context>(),
            KeelMailDatabase::class.java,
        ).build()
        repository = RoomInboxRepository(database.emailDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun savesAndObservesInboxMessages() = runBlocking {
        val message = MailMessage(
            accountId = "account-1",
            folder = "INBOX",
            uidValidity = 100L,
            uid = 7L,
            messageId = "<message-7@example.test>",
            senderName = "Example Sender",
            senderAddress = "sender@example.test",
            subject = "Hello",
            snippet = "First line",
            receivedAtEpochMillis = 1_767_000_000_000L,
            isUnread = true,
            recipientAddress = "signup@catchall.example",
            recipientHeaderName = "X-Original-To",
            bodyText = "Welcome to the mailing list.",
            replyToAddress = "support@example.test",
            toHeader = "signup@catchall.example",
            toAddress = "signup@catchall.example",
        )

        repository.saveMessages(listOf(message))

        assertEquals(listOf(message), repository.observeInbox().first())
    }

    @Test
    fun filtersUnifiedInboxMessagesBySelectedAccount() = runBlocking {
        val firstAccount = message(uidValidity = 100L)
        val secondAccount = firstAccount.copy(accountId = "account-2", uid = 8L)
        repository.saveMessages(listOf(firstAccount, secondAccount))

        assertEquals(listOf(secondAccount), repository.observeMailboxes(listOf("INBOX"), "account-2").first())
        assertEquals(setOf("account-1", "account-2"), repository.observeInbox().first().map { it.accountId }.toSet())
    }

    @Test
    fun keepsSameUidAcrossDifferentUidValidityValues() = runBlocking {
        val first = message(uidValidity = 100L)
        val second = message(uidValidity = 101L)

        repository.saveMessages(listOf(first, second))

        assertEquals(2, repository.observeInbox().first().size)
    }

    @Test
    fun observesSelectedMailboxesAcrossFolders() = runBlocking {
        val inbox = message(uidValidity = 100L)
        val sent = inbox.copy(folder = "Sent", uid = 8L)
        val spam = inbox.copy(folder = "Junk", uid = 9L)
        repository.saveMessages(listOf(inbox, sent, spam))

        assertEquals(
            setOf("INBOX", "Sent"),
            repository.observeMailboxes(listOf("INBOX", "Sent")).first().map { it.folder }.toSet(),
        )
    }

    @Test
    fun updatesReadStateAndDeletesOnlyTheMatchingMessage() = runBlocking {
        val first = message(uidValidity = 100L)
        val second = first.copy(uid = 8L)
        repository.saveMessages(listOf(first, second))

        database.emailDao().updateUnread(
            accountId = first.accountId,
            folder = first.folder,
            uidValidity = first.uidValidity,
            uid = first.uid,
            isUnread = true,
        )
        assertEquals(true, repository.observeInbox().first().single { it.uid == first.uid }.isUnread)

        database.emailDao().deleteMessage(first.accountId, first.folder, first.uidValidity, first.uid)
        assertEquals(listOf(second), repository.observeInbox().first())
    }

    private fun message(uidValidity: Long) = MailMessage(
        accountId = "account-1",
        folder = "INBOX",
        uidValidity = uidValidity,
        uid = 7L,
        messageId = null,
        senderName = null,
        senderAddress = "sender@example.test",
        subject = "Hello",
        snippet = "Snippet",
        receivedAtEpochMillis = 1_767_000_000_000L,
        isUnread = false,
        recipientAddress = null,
        recipientHeaderName = null,
        bodyText = "Stored body",
        replyToAddress = "reply@example.test",
    )
}
