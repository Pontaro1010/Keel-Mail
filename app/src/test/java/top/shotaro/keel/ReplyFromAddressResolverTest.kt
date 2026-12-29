package top.shotaro.keel

import org.junit.Assert.assertEquals
import org.junit.Test
import top.shotaro.keel.domain.mail.MailMessage
import top.shotaro.keel.domain.mail.ReplyFromAddressResolver

class ReplyFromAddressResolverTest {
    private val resolver = ReplyFromAddressResolver()

    @Test
    fun usesOriginalRecipientAddressWithoutCatchAllApproval() {
        val result = resolver.resolve(
            primaryAddress = "person@example.com",
            message = message(
                recipientAddress = "new-customer@unregistered.example",
                recipientHeaderName = "x-original-to",
            ),
        )

        assertEquals("new-customer@unregistered.example", result.suggestedAddress)
    }

    @Test
    fun prefersVisibleToOverDeliveredTo() {
        val result = resolver.resolve(
            primaryAddress = "mail@shotaro.top",
            message = message(
                recipientAddress = "mail@shotaro.top",
                recipientHeaderName = "delivered-to",
                toAddress = "google@shotaro.top",
                toHeader = "google@shotaro.top",
            ),
        )

        assertEquals("google@shotaro.top", result.suggestedAddress)
    }

    @Test
    fun usesSingleVisibleToRecipientWhenDeliveryHeaderIsAbsent() {
        val result = resolver.resolve(
            primaryAddress = "person@example.com",
            message = message(
                recipientAddress = "apparent-recipient@example.com",
                recipientHeaderName = "to",
            ),
        )

        assertEquals("apparent-recipient@example.com", result.suggestedAddress)
    }

    @Test
    fun usesPrimaryAddressWhenRecipientMatchingIsDisabled() {
        val result = resolver.resolve(
            primaryAddress = "mail@shotaro.top",
            message = message(
                recipientAddress = "mail@shotaro.top",
                recipientHeaderName = "delivered-to",
                toAddress = "google@shotaro.top",
                toHeader = "google@shotaro.top",
            ),
            useRecipientAddress = false,
        )

        assertEquals("mail@shotaro.top", result.suggestedAddress)
    }

    @Test
    fun fallsBackWhenDeliveryAddressIsUnavailable() {
        val result = resolver.resolve(
            primaryAddress = "person@example.com",
            message = message(recipientAddress = "contact@other.example", recipientHeaderName = null),
        )

        assertEquals("person@example.com", result.suggestedAddress)
    }

    private fun message(
        recipientAddress: String,
        recipientHeaderName: String?,
        toAddress: String? = null,
        toHeader: String? = null,
    ) = MailMessage(
        accountId = "account",
        folder = "INBOX",
        uidValidity = 1L,
        uid = 1L,
        messageId = null,
        senderName = null,
        senderAddress = "sender@sender.example",
        subject = "Subject",
        snippet = "Snippet",
        receivedAtEpochMillis = 0L,
        isUnread = true,
        recipientAddress = recipientAddress,
        recipientHeaderName = recipientHeaderName,
        toAddress = toAddress,
        toHeader = toHeader,
    )
}
