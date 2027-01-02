package top.shotaro.keel.data.mail

import jakarta.mail.Message
import jakarta.mail.MessagingException
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.util.ByteArrayDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import java.util.Date

data class MailAttachment(
    val fileName: String,
    val contentType: String,
    val content: ByteArray,
)

class SmtpReplySender(
    private val credentialStore: AndroidKeystoreCredentialStore,
    private val sessionFactory: MailSessionFactory = MailSessionFactory(),
) {
    suspend fun sendReply(
        account: MailAccountSettings,
        fromAddress: String,
        toAddress: String,
        subject: String,
        body: String,
        inReplyToMessageId: String?,
    ) {
        sendMessage(
            account = account,
            fromAddress = fromAddress,
            toAddresses = listOf(toAddress),
            subject = subject,
            body = body,
            inReplyToMessageId = inReplyToMessageId,
        )
    }

    suspend fun sendMessage(
        account: MailAccountSettings,
        fromAddress: String,
        toAddresses: List<String>,
        ccAddresses: List<String> = emptyList(),
        bccAddresses: List<String> = emptyList(),
        subject: String,
        body: String,
        attachments: List<MailAttachment> = emptyList(),
        inReplyToMessageId: String? = null,
        htmlBody: String? = null,
    ) {
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id) ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword
        withContext(Dispatchers.IO) {
            val session = sessionFactory.smtpSession(account)
            val transport = session.getTransport("smtp")
            var stage = "connect"
            try {
                MailConnectionDiagnostics.connecting("SMTP", account)
                val username = normalizeMailUsername(account)
                transport.connect(account.smtpHost, account.smtpPort, username, password)
                MailConnectionDiagnostics.connected("SMTP", account)
                stage = "create reply"
                val message = createMimeOutgoingMessage(
                    session = session,
                    fromAddress = fromAddress,
                    toAddresses = toAddresses,
                    ccAddresses = ccAddresses,
                    bccAddresses = bccAddresses,
                    subject = subject,
                    body = body,
                    attachments = attachments,
                    inReplyToMessageId = inReplyToMessageId,
                    htmlBody = htmlBody,
                )
                stage = "send message"
                transport.sendMessage(message, message.allRecipients)
                MailConnectionDiagnostics.completed("SMTP", account, "reply sent")
            } catch (exception: MessagingException) {
                MailConnectionDiagnostics.failed("SMTP", account, stage, exception)
                throw exception
            } finally {
                if (transport.isConnected) {
                    try {
                        transport.close()
                    } catch (_: MessagingException) {
                    }
                }
            }
        }
    }
}

internal fun createMimeReplyMessage(
    session: jakarta.mail.Session,
    fromAddress: String,
    toAddress: String,
    subject: String,
    body: String,
    inReplyToMessageId: String?,
): MimeMessage = createMimeOutgoingMessage(
    session = session,
    fromAddress = fromAddress,
    toAddresses = listOf(toAddress),
    subject = subject,
    body = body,
    inReplyToMessageId = inReplyToMessageId,
)

internal fun createMimeOutgoingMessage(
    session: jakarta.mail.Session,
    fromAddress: String,
    toAddresses: List<String>,
    ccAddresses: List<String> = emptyList(),
    bccAddresses: List<String> = emptyList(),
    subject: String,
    body: String,
    attachments: List<MailAttachment> = emptyList(),
    inReplyToMessageId: String? = null,
    htmlBody: String? = null,
): MimeMessage {
    require(fromAddress.none { it == '\r' || it == '\n' }) { "From address contains invalid line breaks" }
    require(subject.none { it == '\r' || it == '\n' }) { "Subject contains invalid line breaks" }
    require(toAddresses.isNotEmpty()) { "At least one To recipient is required" }
    require(attachments.all { attachment ->
        attachment.fileName.isNotBlank() &&
            attachment.fileName.none { it == '\r' || it == '\n' || it == '/' || it == '\\' } &&
            attachment.contentType.none { it == '\r' || it == '\n' }
    }) { "Attachment metadata is invalid" }
    val from = InternetAddress(fromAddress, true).apply { validate() }
    val to = toAddresses.map { InternetAddress(it, true).apply { validate() } }.toTypedArray()
    val cc = ccAddresses.map { InternetAddress(it, true).apply { validate() } }.toTypedArray()
    val bcc = bccAddresses.map { InternetAddress(it, true).apply { validate() } }.toTypedArray()
    return MimeMessage(session).apply {
        setFrom(from)
        setRecipients(Message.RecipientType.TO, to)
        if (cc.isNotEmpty()) setRecipients(Message.RecipientType.CC, cc)
        if (bcc.isNotEmpty()) setRecipients(Message.RecipientType.BCC, bcc)
        setSubject(subject, Charsets.UTF_8.name())
        val alternativeBody = htmlBody?.let { html ->
            MimeMultipart("alternative").apply {
                addBodyPart(MimeBodyPart().apply { setText(body, Charsets.UTF_8.name()) })
                addBodyPart(
                    MimeBodyPart().apply {
                        setContent(html, "text/html; charset=${Charsets.UTF_8.name()}")
                    },
                )
            }
        }
        if (htmlBody == null && attachments.isEmpty()) {
            setText(body, Charsets.UTF_8.name())
        } else if (alternativeBody != null && attachments.isEmpty()) {
            setContent(alternativeBody)
        } else {
            val bodyPart = MimeBodyPart().apply {
                if (alternativeBody != null) {
                    setContent(alternativeBody)
                } else {
                    setText(body, Charsets.UTF_8.name())
                }
            }
            val multipart: Multipart = MimeMultipart("mixed")
            multipart.addBodyPart(bodyPart)
            attachments.forEach { attachment ->
                multipart.addBodyPart(
                    MimeBodyPart().apply {
                        dataHandler = jakarta.activation.DataHandler(
                            ByteArrayDataSource(attachment.content, attachment.contentType),
                        )
                        fileName = attachment.fileName
                        disposition = Part.ATTACHMENT
                    },
                )
            }
            setContent(multipart)
        }
        sentDate = Date()
        inReplyToMessageId?.let { messageId ->
            require(messageId.none { it == '\r' || it == '\n' }) {
                "Original Message-ID contains invalid line breaks"
            }
            setHeader("In-Reply-To", messageId)
            setHeader("References", messageId)
        }
    }
}
