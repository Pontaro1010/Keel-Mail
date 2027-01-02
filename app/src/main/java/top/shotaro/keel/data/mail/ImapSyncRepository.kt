package top.shotaro.keel.data.mail

import androidx.room.withTransaction
import jakarta.mail.MessagingException
import jakarta.mail.Session
import jakarta.mail.internet.MimeMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import top.shotaro.keel.data.local.KeelMailDatabase
import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.data.mail.imap.ImapProtocolException
import top.shotaro.keel.data.mail.imap.ImapWireSession
import top.shotaro.keel.data.mail.imap.imapUidSet
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import top.shotaro.keel.widget.MailWidgetProvider
import android.content.Context
import top.shotaro.keel.domain.mail.MailFolder
import top.shotaro.keel.domain.mail.MailFolderRole
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.Properties

internal class ImapSyncRepository(
    private val database: KeelMailDatabase,
    private val accountSettingsStore: AccountSettingsStore,
    private val credentialStore: AndroidKeystoreCredentialStore,
    private val messageMapper: MimeMessageMapper = MimeMessageMapper(),
    private val context: Context? = null,
) {
    suspend fun syncInbox(accountId: String): Int = syncFolder(accountId, INBOX)

    suspend fun listMailboxes(accountId: String): List<MailFolder> {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == accountId }
            ?: throw IllegalArgumentException("Mail account '$accountId' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(accountId) ?: throw IllegalStateException("No saved credentials exist for mail account '$accountId'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        return withContext(Dispatchers.IO) {
            MailConnectionDiagnostics.connecting("IMAP", account)
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            try {
                val folders = withImapFailure(account, "LIST") { session.listMailboxes() }
                MailConnectionDiagnostics.completed("IMAP", account, "mailboxes=${folders.size}")
                folders
            } finally {
                session.close()
            }
        }
    }

    suspend fun syncAllMailboxes(accountId: String, includeAllFolders: Boolean = true): Int {
        return syncAllMailboxesWithNewMessages(accountId, includeAllFolders).size
    }

    suspend fun syncAllMailboxesWithNewMessages(
        accountId: String,
        includeAllFolders: Boolean = true,
    ): List<StoredEmail> {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == accountId }
            ?: throw IllegalArgumentException("Mail account '$accountId' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(accountId) ?: throw IllegalStateException("No saved credentials exist for mail account '$accountId'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        return withContext(Dispatchers.IO) {
            MailConnectionDiagnostics.connecting("IMAP", account)
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            MailConnectionDiagnostics.connected("IMAP", account)
            try {
                val discovered = withImapFailure(account, "LIST") { session.listMailboxes() }
                    .filter(MailFolder::selectable)
                MailConnectionDiagnostics.completed("IMAP", account, "mailboxes=${discovered.size}")
                val folders = if (discovered.any { it.name.equals(INBOX, ignoreCase = true) }) {
                    discovered
                } else {
                    discovered + MailFolder(INBOX, MailFolderRole.INBOX)
                }
                val selected = if (includeAllFolders) {
                    folders
                } else {
                    folders.filter { it.role == MailFolderRole.INBOX || it.name.equals(INBOX, ignoreCase = true) }
                }
                val syncedMessages = mutableListOf<StoredEmail>()
                var succeededFolders = 0
                var firstError: Exception? = null
                selected.forEach { folder ->
                    try {
                        syncedMessages += syncFolderWithSession(session, account, folder.name)
                        succeededFolders++
                    } catch (exception: IOException) {
                        if (firstError == null) firstError = exception
                        if (folder.role == MailFolderRole.INBOX || folder.name.equals(INBOX, ignoreCase = true)) {
                            throw exception
                        }
                    }
                }
                if (succeededFolders == 0 && firstError != null) throw firstError
                syncedMessages
            } finally {
                session.close()
            }
        }
    }

    suspend fun syncFolder(accountId: String, folder: String): Int {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == accountId }
            ?: throw IllegalArgumentException("Mail account '$accountId' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(accountId) ?: throw IllegalStateException("No saved credentials exist for mail account '$accountId'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        return withContext(Dispatchers.IO) {
            MailConnectionDiagnostics.connecting("IMAP", account)
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            MailConnectionDiagnostics.connected("IMAP", account)
            try {
                syncFolderWithSession(session, account, folder).size
            } finally {
                session.close()
            }
        }
    }

    private suspend fun syncFolderWithSession(
        session: ImapWireSession,
        account: top.shotaro.keel.data.preferences.MailAccountSettings,
        folder: String,
    ): List<StoredEmail> {
        val mailbox = withImapFailure(account, "SELECT $folder") {
            session.selectMailbox(folder)
        }
        val oldCursor = database.emailDao().getSyncCursor(account.id, folder)
        val plan = ImapSyncPlanner.plan(
            accountId = account.id,
            folder = folder,
            previousCursor = oldCursor,
            serverUidValidity = mailbox.uidValidity,
            serverUidNext = mailbox.uidNext,
            initialUidWindow = INITIAL_UID_WINDOW,
            maximumUidRange = MAX_MESSAGES_PER_SYNC,
        )
        MailConnectionDiagnostics.completed(
            "IMAP",
            account,
            "selected $folder uidValidity=${mailbox.uidValidity} uidNext=${mailbox.uidNext}",
        )
        val uidRange = plan.uidRange
        val fetched = if (uidRange != null) {
            withImapFailure(account, "UID FETCH") {
                session.fetchUidRange(uidRange.firstUid, uidRange.lastUid)
            }
        } else {
            emptyList()
        }
        val mapped = fetched.filterNot { it.isDeleted }.mapNotNull { fetchedMessage ->
            try {
                messageMapper.toMailMessage(
                    accountId = account.id,
                    folder = folder,
                    uidValidity = mailbox.uidValidity,
                    uid = fetchedMessage.uid,
                    message = MimeMessage(
                        Session.getInstance(Properties()),
                        ByteArrayInputStream(fetchedMessage.rawMessage),
                    ),
                    isUnread = fetchedMessage.isUnread,
                    primaryAddress = account.emailAddress,
                    isStarred = fetchedMessage.isFlagged,
                )
            } catch (exception: MessagingException) {
                MailConnectionDiagnostics.failed("IMAP", account, "MIME parse", exception)
                null
            } catch (exception: IOException) {
                MailConnectionDiagnostics.failed("IMAP", account, "MIME parse", exception)
                null
            }
        }
        val storedMessages = mapped.map { it.toStoredEmail() }
        database.withTransaction {
            val currentCursor = database.emailDao().getSyncCursor(account.id, folder)
            val validityChanged = currentCursor != null && currentCursor.uidValidity != plan.nextCursor.uidValidity
            if (plan.clearMailbox && (currentCursor == null || validityChanged || currentCursor.highestUid >= mailbox.uidNext)) {
                database.emailDao().deleteMailbox(account.id, folder)
            }
            if (storedMessages.isNotEmpty()) database.emailDao().upsert(storedMessages)
            val shouldAdvanceCursor = currentCursor == null ||
                validityChanged ||
                plan.clearMailbox ||
                plan.nextCursor.highestUid > currentCursor.highestUid
            if (shouldAdvanceCursor) {
                database.emailDao().saveSyncCursor(plan.nextCursor)
            }
        }
        context?.let(MailWidgetProvider::requestUpdate)
        MailConnectionDiagnostics.completed("IMAP", account, "messages=${mapped.size}")
        return storedMessages
    }

    suspend fun refreshRecipientHeaders(message: top.shotaro.keel.domain.mail.MailMessage) {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == message.accountId }
            ?: throw IllegalArgumentException("Mail account '${message.accountId}' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id) ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        withContext(Dispatchers.IO) {
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            try {
                val mailbox = withImapFailure(account, "SELECT ${message.folder}") {
                    session.selectMailbox(message.folder)
                }
                requireMessageMailboxValidity(account, message.uidValidity, mailbox.uidValidity)
                val rawHeader = withImapFailure(account, "UID FETCH To header") {
                    session.fetchToHeader(message.uid)
                }
                val toHeaderInfo = rawHeader?.let { messageMapper.toHeaderInfo(it, account.emailAddress) }
                database.emailDao().updateToHeader(
                    accountId = message.accountId,
                    folder = message.folder,
                    uidValidity = message.uidValidity,
                    uid = message.uid,
                    toHeader = toHeaderInfo?.displayValue.orEmpty(),
                    toAddress = toHeaderInfo?.selectedAddress,
                )
            } finally {
                session.close()
            }
        }
    }

    suspend fun setUnread(
        messages: List<top.shotaro.keel.domain.mail.MailMessage>,
        unreadByUid: Map<Long, Boolean>,
    ) {
        performBatchMessageAction(
            messages = messages,
            stage = "UID STORE",
            serverAction = { session, uids ->
                uids.groupBy { uid ->
                    unreadByUid[uid] ?: throw IllegalArgumentException("No unread state was provided for UID $uid")
                }.forEach { (isUnread, groupUids) -> session.setUnread(groupUids, isUnread) }
            },
            persistLocal = {
                database.withTransaction {
                    messages.forEach { message ->
                        database.emailDao().updateUnread(
                            accountId = message.accountId,
                            folder = message.folder,
                            uidValidity = message.uidValidity,
                            uid = message.uid,
                            isUnread = unreadByUid[message.uid]
                                ?: throw IllegalArgumentException("No unread state was provided for UID ${message.uid}"),
                        )
                    }
                }
            },
        )
    }

    suspend fun setStarred(
        messages: List<top.shotaro.keel.domain.mail.MailMessage>,
        starredByUid: Map<Long, Boolean>,
    ) {
        performBatchMessageAction(
            messages = messages,
            stage = "UID STORE",
            serverAction = { session, uids ->
                uids.groupBy { uid ->
                    starredByUid[uid] ?: throw IllegalArgumentException("No starred state was provided for UID $uid")
                }.forEach { (isStarred, groupUids) -> session.setFlagged(groupUids, isStarred) }
            },
            persistLocal = {
                database.withTransaction {
                    messages.forEach { message ->
                        database.emailDao().updateStarred(
                            accountId = message.accountId,
                            folder = message.folder,
                            uidValidity = message.uidValidity,
                            uid = message.uid,
                            isStarred = starredByUid[message.uid]
                                ?: throw IllegalArgumentException("No starred state was provided for UID ${message.uid}"),
                        )
                    }
                }
            },
        )
    }

    suspend fun deleteMessages(messages: List<top.shotaro.keel.domain.mail.MailMessage>) {
        performBatchMessageAction(
            messages = messages,
            stage = "UID STORE/EXPUNGE",
            serverAction = { session, uids -> session.deleteUids(uids) },
            persistLocal = {
                database.withTransaction {
                    messages.forEach { message ->
                        database.emailDao().deleteMessage(
                            accountId = message.accountId,
                            folder = message.folder,
                            uidValidity = message.uidValidity,
                            uid = message.uid,
                        )
                    }
                }
                context?.let(MailWidgetProvider::requestUpdate)
            },
        )
    }

    private suspend fun performBatchMessageAction(
        messages: List<top.shotaro.keel.domain.mail.MailMessage>,
        stage: String,
        serverAction: (ImapWireSession, List<Long>) -> Unit,
        persistLocal: suspend () -> Unit,
    ) {
        require(messages.isNotEmpty()) { "At least one message is required" }
        val first = messages.first()
        require(messages.all {
            it.accountId == first.accountId && it.folder == first.folder && it.uidValidity == first.uidValidity
        }) { "Batch messages must belong to one mailbox UIDVALIDITY" }
        val uids = messages.map { it.uid }.distinct()
        imapUidSet(uids)
        require(uids.size == messages.size) { "Batch messages must not contain duplicate UIDs" }

        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == first.accountId }
            ?: throw IllegalArgumentException("Mail account '${first.accountId}' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id)
                ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            normalizeMailPassword(account, storedPassword)
        } else {
            storedPassword
        }

        withContext(Dispatchers.IO) {
            val session = withImapFailure(account, "connect") { ImapWireSession.connect(account, password) }
            try {
                val mailbox = withImapFailure(account, "SELECT ${first.folder}") {
                    session.selectMailbox(first.folder)
                }
                requireMessageMailboxValidity(account, first.uidValidity, mailbox.uidValidity)
                withImapFailure(account, stage) { serverAction(session, uids) }
                persistLocal()
            } finally {
                session.close()
            }
        }
    }

    suspend fun setUnread(message: top.shotaro.keel.domain.mail.MailMessage, isUnread: Boolean) {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == message.accountId }
            ?: throw IllegalArgumentException("Mail account '${message.accountId}' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id) ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        withContext(Dispatchers.IO) {
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            try {
                val mailbox = withImapFailure(account, "SELECT ${message.folder}") {
                    session.selectMailbox(message.folder)
                }
                requireMessageMailboxValidity(account, message.uidValidity, mailbox.uidValidity)
                withImapFailure(account, "UID STORE") {
                    session.setUnread(message.uid, isUnread)
                }
                database.emailDao().updateUnread(
                    accountId = message.accountId,
                    folder = message.folder,
                    uidValidity = message.uidValidity,
                    uid = message.uid,
                    isUnread = isUnread,
                )
            } finally {
                session.close()
            }
        }
    }

    suspend fun setStarred(message: top.shotaro.keel.domain.mail.MailMessage, isStarred: Boolean) {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == message.accountId }
            ?: throw IllegalArgumentException("Mail account '${message.accountId}' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id) ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        withContext(Dispatchers.IO) {
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            try {
                val mailbox = withImapFailure(account, "SELECT ${message.folder}") {
                    session.selectMailbox(message.folder)
                }
                requireMessageMailboxValidity(account, message.uidValidity, mailbox.uidValidity)
                withImapFailure(account, "UID STORE") {
                    session.setFlagged(message.uid, isStarred)
                }
                database.emailDao().updateStarred(
                    accountId = message.accountId,
                    folder = message.folder,
                    uidValidity = message.uidValidity,
                    uid = message.uid,
                    isStarred = isStarred,
                )
            } finally {
                session.close()
            }
        }
    }

    suspend fun deleteMessage(message: top.shotaro.keel.domain.mail.MailMessage) {
        val account = accountSettingsStore.accounts.first().firstOrNull { it.id == message.accountId }
            ?: throw IllegalArgumentException("Mail account '${message.accountId}' was not found")
        val storedPassword = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) {
            credentialStore.password(account.id) ?: throw IllegalStateException("No saved credentials exist for mail account '${account.id}'")
        } else top.shotaro.keel.data.security.OAuthTokenProvider(credentialStore).accessToken(account)
        val password = if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) normalizeMailPassword(account, storedPassword) else storedPassword

        withContext(Dispatchers.IO) {
            val session = withImapFailure(account, "connect") {
                ImapWireSession.connect(account, password)
            }
            try {
                val mailbox = withImapFailure(account, "SELECT ${message.folder}") {
                    session.selectMailbox(message.folder)
                }
                requireMessageMailboxValidity(account, message.uidValidity, mailbox.uidValidity)
                withImapFailure(account, "UID STORE/EXPUNGE") {
                    session.deleteUid(message.uid)
                }
                database.emailDao().deleteMessage(
                    accountId = message.accountId,
                    folder = message.folder,
                    uidValidity = message.uidValidity,
                    uid = message.uid,
                )
                context?.let(MailWidgetProvider::requestUpdate)
            } finally {
                session.close()
            }
        }
    }

    private inline fun <T> withImapFailure(
        account: top.shotaro.keel.data.preferences.MailAccountSettings,
        stage: String,
        operation: () -> T,
    ): T = try {
        operation()
    } catch (exception: IOException) {
        MailConnectionDiagnostics.failed("IMAP", account, stage, exception)
        throw ImapConnectionException(stage, exception)
    }

    private fun requireMessageMailboxValidity(
        account: top.shotaro.keel.data.preferences.MailAccountSettings,
        expected: Long,
        actual: Long,
    ) {
        if (expected == actual) return
        val cause = ImapProtocolException("Mailbox UIDVALIDITY changed; refusing to modify a stale message UID")
        MailConnectionDiagnostics.failed("IMAP", account, "UIDVALIDITY", cause)
        throw ImapConnectionException("UIDVALIDITY", cause)
    }

    private fun top.shotaro.keel.domain.mail.MailMessage.toStoredEmail() =
        top.shotaro.keel.data.local.StoredEmail(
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

    private companion object {
        const val INBOX = "INBOX"
        const val INITIAL_UID_WINDOW = 100L
        const val MAX_MESSAGES_PER_SYNC = 250L
    }
}

internal class ImapConnectionException(
    val stage: String,
    cause: IOException,
) : IOException("IMAP $stage failed", cause)
