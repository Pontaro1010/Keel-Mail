package top.shotaro.keel.data.mail

import android.text.Html
import jakarta.mail.Header
import jakarta.mail.MessagingException
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.internet.AddressException
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import java.io.IOException
import top.shotaro.keel.domain.mail.MailHeader
import top.shotaro.keel.domain.mail.RecipientAddressResolver
import top.shotaro.keel.domain.mail.RecipientSource
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.Date
import java.util.Properties

internal data class ToHeaderInfo(
    val displayValue: String?,
    val selectedAddress: String?,
)

internal class MimeMessageMapper {
    fun toHeaderInfo(rawHeaders: ByteArray, primaryAddress: String): ToHeaderInfo {
        val message = MimeMessage(
            Session.getInstance(Properties()),
            ByteArrayInputStream(rawHeaders),
        )
        return toHeaderInfo(message, message.headers(), primaryAddress)
    }

    fun toMailMessage(
        accountId: String,
        folder: String,
        uidValidity: Long,
        uid: Long,
        message: MimeMessage,
        isUnread: Boolean? = null,
        primaryAddress: String? = null,
        isStarred: Boolean = false,
    ): top.shotaro.keel.domain.mail.MailMessage {
        val sender = try {
            message.from?.firstOrNull() as? InternetAddress
        } catch (_: MessagingException) {
            null
        }
        val replyTo = try {
            (message.replyTo?.firstOrNull() as? InternetAddress)?.address
        } catch (_: MessagingException) {
            null
        }
        val resolver = RecipientAddressResolver(
            precedence = RecipientAddressResolver.DEFAULT_PRECEDENCE,
            mailboxHeaderParser = JakartaMailboxHeaderParser,
        )
        val headers = message.headers()
        val recipient = resolver.resolve(headers, primaryAddress)
        val toHeaderInfo = toHeaderInfo(message, headers, primaryAddress)
        val bodyCandidates = extractBodyCandidates(message, depth = 0)
        val htmlBody = bodyCandidates.htmlBody.takeIf(String::isNotBlank)
        val bodyText = bodyCandidates.plainText
            .ifEmpty { htmlBody?.let(::htmlToText).orEmpty() }
            .replace(INLINE_WHITESPACE, " ")
            .trim()
            .take(MAX_BODY_CHARACTERS)
        val subject = try {
            message.subject.orEmpty()
        } catch (_: MessagingException) {
            ""
        }
        val receivedDate = try {
            message.receivedDate ?: message.sentDate ?: Date(0)
        } catch (_: MessagingException) {
            Date(0)
        }
        val resolvedUnread = isUnread ?: try {
            !message.isSet(jakarta.mail.Flags.Flag.SEEN)
        } catch (_: MessagingException) {
            true
        }
        val messageId = try {
            message.getHeader("Message-ID")?.firstOrNull()
        } catch (_: MessagingException) {
            null
        }
        val ccHeader = try {
            message.getRecipients(jakarta.mail.Message.RecipientType.CC)
                ?.joinToString(", ") { address ->
                    (address as? InternetAddress)?.toUnicodeString() ?: address.toString()
                }
        } catch (_: MessagingException) {
            null
        }
        val rawHeaders = headers.take(120)
            .joinToString("\n") { "${it.name}: ${it.value}" }
            .replace("\u0000", "")
            .take(MAX_RAW_HEADERS_CHARACTERS)
            .takeIf(String::isNotBlank)
        return top.shotaro.keel.domain.mail.MailMessage(
            accountId = accountId,
            folder = folder,
            uidValidity = uidValidity,
            uid = uid,
            messageId = messageId,
            senderName = sender?.personal,
            senderAddress = sender?.address.orEmpty(),
            subject = subject,
            snippet = bodyText.replace(WHITESPACE, " ").trim().take(SNIPPET_LENGTH),
            receivedAtEpochMillis = receivedDate.time,
            isUnread = resolvedUnread,
            recipientAddress = recipient?.address,
            recipientHeaderName = recipient?.source?.headerName,
            bodyText = bodyText,
            replyToAddress = replyTo,
            htmlBody = htmlBody,
            toHeader = toHeaderInfo.displayValue,
            toAddress = toHeaderInfo.selectedAddress,
            isStarred = isStarred,
            ccHeader = ccHeader,
            rawHeaders = rawHeaders,
        )
    }

    private fun toHeaderInfo(
        message: MimeMessage,
        headers: List<MailHeader>,
        primaryAddress: String?,
    ): ToHeaderInfo {
        val selectedAddress = RecipientAddressResolver(
            precedence = listOf(RecipientSource.TO),
            mailboxHeaderParser = JakartaMailboxHeaderParser,
        ).resolve(headers, primaryAddress)?.address
        val displayValue = try {
            message.getRecipients(jakarta.mail.Message.RecipientType.TO)
                ?.joinToString(", ") { address ->
                    (address as? InternetAddress)?.toUnicodeString() ?: address.toString()
                }
        } catch (_: AddressException) {
            try {
                message.getHeader("To")?.joinToString(", ")
            } catch (_: MessagingException) {
                null
            }
        } catch (_: MessagingException) {
            null
        }
        return ToHeaderInfo(displayValue, selectedAddress)
    }

    private fun MimeMessage.headers(): List<MailHeader> {
        val enumeration = try {
            allHeaders
        } catch (_: MessagingException) {
            return emptyList()
        }
        return buildList {
            while (enumeration.hasMoreElements()) {
                val header: Header = enumeration.nextElement()
                add(MailHeader(header.name, header.value))
            }
        }
    }

    private fun extractBodyCandidates(part: Part, depth: Int): TextCandidates {
        if (depth > MAX_MIME_NESTING_DEPTH) return TextCandidates()
        return try {
            when {
                part.isMimeType("text/plain") ->
                    TextCandidates(plainText = readBoundedText(part.inputStream, part.contentType))
                part.isMimeType("text/html") ->
                    TextCandidates(htmlBody = readBoundedText(part.inputStream, part.contentType))
                part.isMimeType("multipart/*") ->
                    extractMultipartCandidates(part.content as? Multipart, depth + 1)
                else -> TextCandidates()
            }
        } catch (_: MessagingException) {
            TextCandidates()
        } catch (_: IOException) {
            TextCandidates()
        }
    }

    private fun extractMultipartCandidates(multipart: Multipart?, depth: Int): TextCandidates {
        if (multipart == null || depth > MAX_MIME_NESTING_DEPTH) return TextCandidates()
        var plainText = ""
        var htmlBody = ""
        val partCount = minOf(multipart.count, MAX_PARTS_PER_MULTIPART)
        for (index in 0 until partCount) {
            val part = try {
                multipart.getBodyPart(index)
            } catch (_: MessagingException) {
                continue
            }
            val isAttachment = try {
                part.disposition.equals(Part.ATTACHMENT, ignoreCase = true) ||
                    !part.fileName.isNullOrBlank()
            } catch (_: MessagingException) {
                false
            }
            if (isAttachment) continue
            val candidates = extractBodyCandidates(part, depth)
            if (plainText.isEmpty()) plainText = candidates.plainText
            if (htmlBody.isEmpty()) htmlBody = candidates.htmlBody
            if (plainText.isNotEmpty() && htmlBody.isNotEmpty()) break
        }
        return TextCandidates(plainText, htmlBody)
    }

    private data class TextCandidates(
        val plainText: String = "",
        val htmlBody: String = "",
    )

    private fun readBoundedText(input: InputStream, contentType: String): String = input.use {
        val bytes = ByteArray(MAX_BODY_BYTES)
        var offset = 0
        while (offset < bytes.size) {
            val count = it.read(bytes, offset, bytes.size - offset)
            if (count < 0) break
            if (count == 0) break
            offset += count
        }
        String(bytes, 0, offset, charsetFor(contentType))
    }

    private fun charsetFor(contentType: String): Charset {
        val name = CHARSET_PARAMETER.find(contentType)?.groupValues?.get(1) ?: return StandardCharsets.UTF_8
        return try {
            Charset.forName(name)
        } catch (_: IllegalArgumentException) {
            StandardCharsets.UTF_8
        }
    }

    private fun htmlToText(html: String): String =
        Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()

    private companion object {
        const val MAX_BODY_BYTES = 256 * 1024
        const val MAX_BODY_CHARACTERS = 60_000
        const val MAX_RAW_HEADERS_CHARACTERS = 16_000
        const val MAX_MIME_NESTING_DEPTH = 16
        const val MAX_PARTS_PER_MULTIPART = 256
        const val SNIPPET_LENGTH = 280
        val WHITESPACE = Regex("\\s+")
        val INLINE_WHITESPACE = Regex("[\\t\\r ]+")
        val CHARSET_PARAMETER = Regex("(?i)charset\\s*=\\s*[\"']?([^;\"'\\s]+)")
    }
}
