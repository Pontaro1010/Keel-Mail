package top.shotaro.keel.domain.mail

import kotlinx.coroutines.flow.Flow

interface InboxRepository {
    fun observeMailboxes(folders: List<String>, accountId: String? = null): Flow<List<MailMessage>>

    fun observeInbox(): Flow<List<MailMessage>> = observeMailboxes(listOf("INBOX"))

    suspend fun saveMessages(messages: List<MailMessage>)
}
