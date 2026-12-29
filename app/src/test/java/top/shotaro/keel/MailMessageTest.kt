package top.shotaro.keel

import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import top.shotaro.keel.domain.mail.MailMessage

class MailMessageTest {
    @Test
    fun localIdentityIncludesUidValidity() {
        val first = message(uidValidity = 10L)
        val afterMailboxReset = message(uidValidity = 11L)

        assertNotEquals(first.localId, afterMailboxReset.localId)
        assertEquals("account:INBOX:10:4", first.localId)
    }

    private fun message(uidValidity: Long) = MailMessage(
        accountId = "account",
        folder = "INBOX",
        uidValidity = uidValidity,
        uid = 4L,
        messageId = null,
        senderName = null,
        senderAddress = "sender@example.test",
        subject = "Subject",
        snippet = "Snippet",
        receivedAtEpochMillis = 0L,
        isUnread = true,
        recipientAddress = null,
        recipientHeaderName = null,
    )
}
