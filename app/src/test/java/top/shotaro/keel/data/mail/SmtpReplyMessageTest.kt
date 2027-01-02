package top.shotaro.keel.data.mail

import jakarta.mail.Message
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.internet.InternetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Properties

class SmtpReplyMessageTest {
    @Test
    fun usesTheSelectedCatchAllAddressAsFrom() {
        val message = createMimeReplyMessage(
            session = Session.getInstance(Properties()),
            fromAddress = "unregistered@catchall.example",
            toAddress = "sender@example.net",
            subject = "Re: Welcome",
            body = "Thanks",
            inReplyToMessageId = "<original@example.net>",
        )

        assertEquals("unregistered@catchall.example", (message.from.single() as InternetAddress).address)
        assertEquals(
            "sender@example.net",
            (message.getRecipients(Message.RecipientType.TO).single() as InternetAddress).address,
        )
        assertEquals("Re: Welcome", message.subject)
        assertEquals("<original@example.net>", message.getHeader("In-Reply-To").single())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsLineBreaksInReplyReferenceHeaders() {
        createMimeReplyMessage(
            session = Session.getInstance(Properties()),
            fromAddress = "unregistered@catchall.example",
            toAddress = "sender@example.net",
            subject = "Re: Welcome",
            body = "Thanks",
            inReplyToMessageId = "<original@example.net>\r\nBcc: other@example.org",
        )
    }

    @Test
    fun createsMultipartMessageWithCcBccAndAttachment() {
        val content = "attachment text".toByteArray(StandardCharsets.UTF_8)
        val message = createMimeOutgoingMessage(
            session = Session.getInstance(Properties()),
            fromAddress = "alias@example.test",
            toAddresses = listOf("to@example.test"),
            ccAddresses = listOf("cc@example.test"),
            bccAddresses = listOf("bcc@example.test"),
            subject = "Quarterly report",
            body = "See attached",
            attachments = listOf(MailAttachment("report.txt", "text/plain", content)),
        )

        assertEquals(
            "to@example.test",
            (message.getRecipients(Message.RecipientType.TO).single() as InternetAddress).address,
        )
        assertEquals(
            "cc@example.test",
            (message.getRecipients(Message.RecipientType.CC).single() as InternetAddress).address,
        )
        assertEquals(
            "bcc@example.test",
            (message.getRecipients(Message.RecipientType.BCC).single() as InternetAddress).address,
        )
        val multipart = message.content as Multipart
        assertEquals(2, multipart.count)
        val attachment = multipart.getBodyPart(1)
        assertEquals("report.txt", attachment.fileName)
        assertEquals(Part.ATTACHMENT, attachment.disposition)
        assertArrayEquals(content, attachment.inputStream.use { it.readBytes() })
    }

    @Test
    fun keepsHtmlAlternativeAndAttachmentsInMultipartMessage() {
        val message = createMimeOutgoingMessage(
            session = Session.getInstance(Properties()),
            fromAddress = "sender@example.test",
            toAddresses = listOf("recipient@example.test"),
            subject = "Formatted message",
            body = "Plain text",
            htmlBody = "<strong>Formatted</strong>",
            attachments = listOf(MailAttachment("note.txt", "text/plain", byteArrayOf(1))),
        )
        message.saveChanges()

        val mixed = message.content as Multipart
        assertTrue(mixed.contentType.contains("multipart/mixed"))
        val alternative = mixed.getBodyPart(0).content as Multipart
        assertTrue(alternative.contentType.contains("multipart/alternative"))
        assertEquals(2, alternative.count)
        assertEquals("Plain text", alternative.getBodyPart(0).content)
        assertTrue(alternative.getBodyPart(1).contentType.startsWith("text/html"))
        assertEquals("<strong>Formatted</strong>", alternative.getBodyPart(1).content)
        assertEquals("note.txt", mixed.getBodyPart(1).fileName)
    }

    @Test
    fun createsAlternativeTextAndHtmlPartsWithoutAttachments() {
        val message = createMimeOutgoingMessage(
            session = Session.getInstance(Properties()),
            fromAddress = "sender@example.test",
            toAddresses = listOf("recipient@example.test"),
            subject = "Formatted message",
            body = "Plain text",
            htmlBody = "<strong>Formatted</strong>",
        )
        message.saveChanges()

        val alternative = message.content as Multipart
        assertTrue(alternative.contentType.contains("multipart/alternative"))
        assertEquals(2, alternative.count)
        assertEquals("Plain text", alternative.getBodyPart(0).content)
        assertEquals("<strong>Formatted</strong>", alternative.getBodyPart(1).content)
    }

    @Test(expected = IllegalArgumentException::class)
    fun refusesToCreateMessageWithoutPrimaryRecipients() {
        createMimeOutgoingMessage(
            session = Session.getInstance(Properties()),
            fromAddress = "sender@example.test",
            toAddresses = emptyList(),
            subject = "No recipients",
            body = "Message",
        )
    }
}
