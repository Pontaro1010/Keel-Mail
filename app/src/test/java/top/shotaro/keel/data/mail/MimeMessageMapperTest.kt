package top.shotaro.keel.data.mail

import jakarta.mail.Session
import jakarta.mail.Part
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Properties

class MimeMessageMapperTest {
    @Test
    fun mapsPlainTextAndDeliveryRecipientWithoutApprovalConfiguration() {
        val source = MimeMessage(Session.getInstance(Properties())).apply {
            setFrom(InternetAddress("sender@example.net"))
            setReplyTo(arrayOf(InternetAddress("support@example.net")))
            setText("First line\nSecond line", "UTF-8")
            setHeader("Delivered-To", "New Customer <new-customer@catchall.example>")
        }

        val message = MimeMessageMapper().toMailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 20L,
            uid = 8L,
            message = source,
        )

        assertEquals("First line\nSecond line", message.bodyText)
        assertEquals("new-customer@catchall.example", message.recipientAddress)
        assertEquals("delivered-to", message.recipientHeaderName)
        assertEquals("support@example.net", message.replyToAddress)
    }

    @Test
    fun readsNestedBodyAndDoesNotTreatNamedInlinePartsAsMessageText() {
        val alternative = MimeMultipart("alternative").apply {
            addBodyPart(MimeBodyPart().apply { setText("Plain message", "UTF-8") })
        }
        val mixed = MimeMultipart("mixed").apply {
            addBodyPart(MimeBodyPart().apply { setContent(alternative) })
            addBodyPart(MimeBodyPart().apply {
                setText("This is an attached text file, not the message body.", "UTF-8")
                fileName = "notes.txt"
                disposition = Part.INLINE
            })
        }
        val source = MimeMessage(Session.getInstance(Properties())).apply {
            setFrom(InternetAddress("sender@example.net"))
            setContent(mixed)
            saveChanges()
        }

        val message = MimeMessageMapper().toMailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 20L,
            uid = 9L,
            message = source,
        )

        assertEquals("Plain message", message.bodyText)
    }

    @Test
    fun preservesHtmlPartAlongsidePlainTextAlternative() {
        val html = "<html><body><p>Styled text</p><img src=\"https://tracker.example/pixel\"></body></html>"
        val alternative = MimeMultipart("alternative").apply {
            addBodyPart(MimeBodyPart().apply { setText("Plain text", "UTF-8") })
            addBodyPart(MimeBodyPart().apply { setContent(html, "text/html; charset=UTF-8") })
        }
        val source = MimeMessage(Session.getInstance(Properties())).apply {
            setFrom(InternetAddress("sender@example.net"))
            setContent(alternative)
            saveChanges()
        }

        val message = MimeMessageMapper().toMailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 20L,
            uid = 10L,
            message = source,
        )

        assertEquals("Plain text", message.bodyText)
        assertEquals(html, message.htmlBody)
    }

    @Test
    fun selectsCatchAllAliasBesidePrimaryAddressInToHeader() {
        val source = MimeMessage(Session.getInstance(Properties())).apply {
            setFrom(InternetAddress("sender@example.net"))
            setRecipients(
                jakarta.mail.Message.RecipientType.TO,
                arrayOf(
                    InternetAddress("mail@shotaro.top"),
                    InternetAddress("google@shotaro.top"),
                ),
            )
            setHeader("Delivered-To", "mail@shotaro.top")
            setText("Message body", "UTF-8")
            saveChanges()
        }

        val message = MimeMessageMapper().toMailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 20L,
            uid = 12L,
            message = source,
            primaryAddress = "mail@shotaro.top",
        )

        assertEquals("mail@shotaro.top", message.recipientAddress)
        assertEquals("delivered-to", message.recipientHeaderName)
        assertEquals("google@shotaro.top", message.toAddress)
        assertEquals("mail@shotaro.top, google@shotaro.top", message.toHeader)
    }

    @Test
    fun parsesToRecipientFromHeaderOnlyImapFetch() {
        val info = MimeMessageMapper().toHeaderInfo(
            "To: mail@shotaro.top, google@shotaro.top\r\n\r\n".toByteArray(Charsets.UTF_8),
            primaryAddress = "mail@shotaro.top",
        )

        assertEquals("mail@shotaro.top, google@shotaro.top", info.displayValue)
        assertEquals("google@shotaro.top", info.selectedAddress)
    }

    @Test
    fun usesVisibleToHeaderWhenDeliveryHeadersAreAbsent() {
        val source = MimeMessage(Session.getInstance(Properties())).apply {
            setFrom(InternetAddress("sender@example.net"))
            setRecipients(
                jakarta.mail.Message.RecipientType.TO,
                arrayOf(InternetAddress("visible-recipient@example.com")),
            )
            setText("Message body", "UTF-8")
            saveChanges()
        }

        val message = MimeMessageMapper().toMailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 20L,
            uid = 11L,
            message = source,
        )

        assertEquals("visible-recipient@example.com", message.recipientAddress)
        assertEquals("to", message.recipientHeaderName)
    }

    @Test
    fun handlesMalformedAddressHeadersWithoutCrashing() {
        val source = MimeMessage(Session.getInstance(Properties())).apply {
            setHeader("From", "not a valid address @@@")
            setHeader("To", "\"unclosed quote <broken@example")
            setHeader("Reply-To", "also@@broken")
            setSubject("Malformed")
            setText("Still readable", "UTF-8")
            saveChanges()
        }

        val message = MimeMessageMapper().toMailMessage(
            accountId = "account",
            folder = "INBOX",
            uidValidity = 20L,
            uid = 13L,
            message = source,
        )

        assertEquals("Malformed", message.subject)
        assertEquals("Still readable", message.bodyText)
    }
}
