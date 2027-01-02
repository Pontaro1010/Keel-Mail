package top.shotaro.keel.feature.inbox

import org.junit.Assert.assertEquals
import org.junit.Test
import top.shotaro.keel.domain.mail.MailMessage

class InboxSearchTest {
    @Test
    fun filtersCaseInsensitivelyAcrossSubjectSenderAndBody() {
        val matching = message(
            senderAddress = "billing@example.com",
            subject = "Invoice",
            bodyText = "Payment received online",
        )
        val other = message(
            senderAddress = "updates@example.com",
            subject = "Invoice",
            bodyText = "Payment pending",
        )

        assertEquals(
            listOf(matching),
            InboxViewModel.filterInboxMessages(listOf(matching, other), "BILLING online"),
        )
    }

    @Test
    fun blankQueryReturnsAllMessages() {
        val messages = listOf(message(subject = "First"), message(subject = "Second"))

        assertEquals(messages, InboxViewModel.filterInboxMessages(messages, "  "))
    }

    @Test
    fun togglesIndividualMessagesInTheSelectionSet() {
        val firstSelection = toggleMessageSelection(emptySet(), "message-1")

        assertEquals(setOf("message-1"), firstSelection)
        assertEquals(setOf("message-1", "message-2"), toggleMessageSelection(firstSelection, "message-2"))
        assertEquals(emptySet<String>(), toggleMessageSelection(firstSelection, "message-1"))
    }

    private fun message(
        senderAddress: String = "sender@example.com",
        subject: String,
        bodyText: String = "",
    ) = MailMessage(
        accountId = "account",
        folder = "INBOX",
        uidValidity = 1L,
        uid = subject.hashCode().toLong(),
        messageId = null,
        senderName = null,
        senderAddress = senderAddress,
        subject = subject,
        snippet = "",
        receivedAtEpochMillis = 0L,
        isUnread = true,
        recipientAddress = null,
        recipientHeaderName = null,
        bodyText = bodyText,
    )
}
