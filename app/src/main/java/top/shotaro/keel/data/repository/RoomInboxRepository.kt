package top.shotaro.keel.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import top.shotaro.keel.data.local.EmailDao
import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.domain.mail.InboxRepository
import top.shotaro.keel.domain.mail.MailMessage

class RoomInboxRepository(
    private val emailDao: EmailDao,
) : InboxRepository {
    override fun observeMailboxes(folders: List<String>, accountId: String?): Flow<List<MailMessage>> {
        val targetFolders = folders.ifEmpty { listOf("INBOX") }
        val flow = if (accountId == null) {
            emailDao.observeMailboxes(targetFolders)
        } else {
            emailDao.observeAccountMailboxes(accountId, targetFolders)
        }
        return flow.map { emails -> emails.map(StoredEmail::toDomain) }
    }

    override suspend fun saveMessages(messages: List<MailMessage>) {
        emailDao.upsert(messages.map(MailMessage::toEntity))
    }
}

private fun StoredEmail.toDomain() = MailMessage(
    accountId = accountId,
    folder = folder,
    uidValidity = uidValidity,
    uid = uid,
    messageId = messageId,
    senderName = senderName,
    senderAddress = senderAddress,
    subject = subject,
    snippet = snippet,
    receivedAtEpochMillis = receivedAtEpochMillis,
    isUnread = isUnread,
    recipientAddress = recipientAddress,
    recipientHeaderName = recipientHeaderName,
    bodyText = bodyText,
    replyToAddress = replyToAddress,
    htmlBody = htmlBody,
    toHeader = toHeader,
    toAddress = toAddress,
    isStarred = isStarred,
    ccHeader = ccHeader,
    rawHeaders = rawHeaders,
)

private fun MailMessage.toEntity() = StoredEmail(
    accountId = accountId,
    folder = folder,
    uidValidity = uidValidity,
    uid = uid,
    messageId = messageId,
    senderName = senderName,
    senderAddress = senderAddress,
    subject = subject,
    snippet = snippet,
    receivedAtEpochMillis = receivedAtEpochMillis,
    isUnread = isUnread,
    recipientAddress = recipientAddress,
    recipientHeaderName = recipientHeaderName,
    bodyText = bodyText,
    replyToAddress = replyToAddress,
    htmlBody = htmlBody,
    toHeader = toHeader,
    toAddress = toAddress,
    isStarred = isStarred,
    ccHeader = ccHeader,
    rawHeaders = rawHeaders,
)
