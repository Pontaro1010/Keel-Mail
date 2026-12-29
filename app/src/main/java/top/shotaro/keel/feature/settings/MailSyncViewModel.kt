package top.shotaro.keel.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import jakarta.mail.AuthenticationFailedException
import jakarta.mail.MessagingException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.shotaro.keel.data.mail.ImapConnectionException
import top.shotaro.keel.data.mail.MailConnectionDiagnostics
import top.shotaro.keel.data.mail.ImapSyncRepository
import top.shotaro.keel.domain.mail.MailFolder
import top.shotaro.keel.domain.mail.MailFolderRole
import top.shotaro.keel.domain.mail.MailMessage
import java.io.IOException
import java.security.GeneralSecurityException

data class MailboxChoice(
    val key: String,
    val label: String,
    val role: MailFolderRole,
    val mailboxNamesByAccount: Map<String, List<String>>,
)

data class MailSyncUiState(
    val syncingAccountIds: Set<String> = emptySet(),
    val updatingMessageIds: Set<String> = emptySet(),
    val discoveringFolderAccountIds: Set<String> = emptySet(),
    val mailboxesByAccount: Map<String, List<MailFolder>> = emptyMap(),
    val mailboxChoices: List<MailboxChoice> = listOf(
        MailboxChoice("INBOX", MailFolderRole.INBOX.displayName, MailFolderRole.INBOX, emptyMap()),
    ),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val messageActionStatus: String? = null,
    val messageActionError: String? = null,
)

internal fun buildMailboxChoices(mailboxesByAccount: Map<String, List<MailFolder>>): List<MailboxChoice> {
    val grouped = linkedMapOf<String, MailboxChoice>()
    mailboxesByAccount.forEach { (accountId, folders) ->
        folders.filter(MailFolder::selectable).forEach { folder ->
            val key = if (folder.role == MailFolderRole.OTHER) {
                "OTHER:${folder.name.lowercase()}"
            } else {
                folder.role.name
            }
            val label = if (folder.role == MailFolderRole.OTHER) folder.name else folder.role.displayName
            val existing = grouped[key]
            grouped[key] = MailboxChoice(
                key = key,
                label = label,
                role = folder.role,
                mailboxNamesByAccount = existing?.mailboxNamesByAccount.orEmpty() +
                    (accountId to (existing?.mailboxNamesByAccount?.get(accountId).orEmpty() + folder.name).distinct()),
            )
        }
    }
    if ("INBOX" !in grouped) {
        grouped["INBOX"] = MailboxChoice(
            "INBOX",
            MailFolderRole.INBOX.displayName,
            MailFolderRole.INBOX,
            mailboxesByAccount.keys.associateWith { listOf("INBOX") },
        )
    }
    val order = MailFolderRole.entries.withIndex().associate { it.value to it.index }
    return grouped.values.sortedWith(
        compareBy<MailboxChoice> { order[it.role] ?: Int.MAX_VALUE }
            .thenBy { it.label.lowercase() },
    )
}

internal fun recipientRefreshActionId(messageId: String): String = "$messageId:recipient-header"

internal class MailSyncViewModel(
    private val syncRepository: ImapSyncRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(MailSyncUiState())
    val uiState = _uiState.asStateFlow()

    fun syncInbox(accountId: String) {
        sync(accountId) { syncRepository.syncAllMailboxes(accountId) }
    }

    fun syncForBackground(accountId: String, includeAllFolders: Boolean) {
        sync(accountId) { syncRepository.syncAllMailboxes(accountId, includeAllFolders) }
    }

    fun syncFolder(accountId: String, folder: String) {
        syncFolders(accountId, listOf(folder))
    }

    fun syncFolders(accountId: String, folders: List<String>) {
        val selectedFolders = folders.distinct()
        if (selectedFolders.isEmpty()) return
        sync(accountId) {
            selectedFolders.sumOf { folder -> syncRepository.syncFolder(accountId, folder) }
        }
    }

    fun retainAccounts(accountIds: Set<String>) {
        _uiState.update { state ->
            val mailboxesByAccount = state.mailboxesByAccount.filterKeys(accountIds::contains)
            val discoveringFolderAccountIds = state.discoveringFolderAccountIds intersect accountIds
            if (
                mailboxesByAccount == state.mailboxesByAccount &&
                discoveringFolderAccountIds == state.discoveringFolderAccountIds
            ) {
                state
            } else {
                state.copy(
                    mailboxesByAccount = mailboxesByAccount,
                    mailboxChoices = buildMailboxChoices(mailboxesByAccount),
                    discoveringFolderAccountIds = discoveringFolderAccountIds,
                )
            }
        }
    }

    fun discoverMailboxes(accountId: String) {
        if (accountId in _uiState.value.discoveringFolderAccountIds) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(discoveringFolderAccountIds = it.discoveringFolderAccountIds + accountId)
            }
            try {
                val folders = syncRepository.listMailboxes(accountId)
                _uiState.update { state ->
                    val mailboxesByAccount = state.mailboxesByAccount + (accountId to folders)
                    state.copy(
                        discoveringFolderAccountIds = state.discoveringFolderAccountIds - accountId,
                        mailboxesByAccount = mailboxesByAccount,
                        mailboxChoices = buildMailboxChoices(mailboxesByAccount),
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: ImapConnectionException) {
                val cause = exception.cause as? Exception ?: exception
                showError(
                    accountId,
                    "IMAP ${exception.stage} で失敗しました: " +
                        MailConnectionDiagnostics.failureReason(cause),
                )
            } catch (exception: AuthenticationFailedException) {
                showError(accountId, "IMAP認証に失敗しました。アカウント設定を確認してください。")
            } catch (exception: MessagingException) {
                showError(accountId, "メールサーバーとの通信に失敗しました: ${exception.message}")
            } catch (exception: IOException) {
                showError(accountId, "フォルダー一覧を取得できませんでした: ${exception.message}")
            } catch (exception: GeneralSecurityException) {
                showError(accountId, "認証情報を安全に読み込めませんでした: ${exception.message}")
            } catch (exception: IllegalArgumentException) {
                showError(accountId, exception.message ?: "アカウント設定が不正です。")
            } catch (exception: IllegalStateException) {
                showError(accountId, exception.message ?: "アカウント認証情報を確認してください。")
            } finally {
                _uiState.update {
                    it.copy(discoveringFolderAccountIds = it.discoveringFolderAccountIds - accountId)
                }
            }
        }
    }

    private fun sync(accountId: String, operation: suspend () -> Int) {
        if (accountId in _uiState.value.syncingAccountIds) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    syncingAccountIds = it.syncingAccountIds + accountId,
                    statusMessage = null,
                    errorMessage = null,
                )
            }
            try {
                val count = operation()
                _uiState.update {
                    it.copy(
                        syncingAccountIds = it.syncingAccountIds - accountId,
                        statusMessage = "$count 件のメールを同期しました。",
                    )
                }
            } catch (exception: ImapConnectionException) {
                val cause = exception.cause as? Exception ?: exception
                showError(
                    accountId,
                    "IMAP ${exception.stage} で失敗しました: " +
                        MailConnectionDiagnostics.failureReason(cause),
                )
            } catch (exception: CancellationException) {
                _uiState.update {
                    it.copy(syncingAccountIds = it.syncingAccountIds - accountId)
                }
                throw exception
            } catch (exception: AuthenticationFailedException) {
                showError(
                    accountId,
                    "IMAP認証に失敗しました。ログイン名とパスワードを確認してください。" +
                        "2段階認証が有効なGmailでは、通常のパスワードではなくアプリパスワードが必要です。" +
                        "IMAPが有効かも確認してください。",
                )
            } catch (exception: MessagingException) {
                showError(accountId, "メールサーバーとの通信に失敗しました: ${exception.message}")
            } catch (exception: IOException) {
                showError(accountId, "ローカルデータにアクセスできませんでした: ${exception.message}")
            } catch (exception: GeneralSecurityException) {
                showError(accountId, "保存済み認証情報を復号できませんでした: ${exception.message}")
            } catch (exception: IllegalArgumentException) {
                showError(accountId, exception.message ?: "アカウント設定が不正です。")
            } catch (exception: IllegalStateException) {
                showError(accountId, exception.message ?: "アカウント認証情報を確認してください。")
            } catch (exception: UnsupportedOperationException) {
                showError(accountId, exception.message ?: "IMAPサーバーの機能に対応していません。")
            }
        }

    }

    fun clearMessageActionFeedback() {
        _uiState.update { it.copy(messageActionStatus = null, messageActionError = null) }
    }

    fun refreshRecipientHeaders(message: MailMessage) {
        if (message.toAddress.isNullOrBlank() && message.toHeader == null) {
            performMessageAction(
                message = message,
                actionId = recipientRefreshActionId(message.localId),
                silentSuccess = true,
            ) {
                syncRepository.refreshRecipientHeaders(message)
            }
        }
    }

    fun setUnread(message: MailMessage, isUnread: Boolean) {
        performMessageAction(message) {
            syncRepository.setUnread(message, isUnread)
        }
    }

    fun setStarred(message: MailMessage, isStarred: Boolean) {
        performMessageAction(message) {
            syncRepository.setStarred(message, isStarred)
        }
    }

    fun deleteMessage(message: MailMessage) {
        performMessageAction(message) {
            syncRepository.deleteMessage(message)
        }
    }

    private fun performMessageAction(
        message: MailMessage,
        actionId: String = message.localId,
        silentSuccess: Boolean = false,
        action: suspend () -> Unit,
    ) {
        if (actionId in _uiState.value.updatingMessageIds) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updatingMessageIds = it.updatingMessageIds + actionId,
                    messageActionStatus = if (silentSuccess) it.messageActionStatus else null,
                    messageActionError = if (silentSuccess) it.messageActionError else null,
                )
            }
            try {
                action()
                _uiState.update {
                    it.copy(
                        updatingMessageIds = it.updatingMessageIds - actionId,
                        messageActionStatus = if (silentSuccess) it.messageActionStatus else "メールを更新しました。",
                    )
                }
            } catch (exception: CancellationException) {
                _uiState.update {
                    it.copy(updatingMessageIds = it.updatingMessageIds - actionId)
                }
                throw exception
            } catch (exception: ImapConnectionException) {
                val cause = exception.cause as? Exception ?: exception
                showMessageActionError(
                    actionId,
                    "IMAP ${exception.stage} で失敗しました: " +
                        MailConnectionDiagnostics.failureReason(cause),
                )
            } catch (exception: AuthenticationFailedException) {
                showMessageActionError(actionId, "IMAP認証に失敗しました。アカウント設定を確認してください。")
            } catch (exception: MessagingException) {
                showMessageActionError(actionId, "メールサーバーとの通信に失敗しました: ${exception.message}")
            } catch (exception: IOException) {
                showMessageActionError(actionId, "メールを更新できませんでした: ${exception.message}")
            } catch (exception: GeneralSecurityException) {
                showMessageActionError(actionId, "保存済み認証情報を復号できませんでした: ${exception.message}")
            } catch (exception: IllegalArgumentException) {
                showMessageActionError(actionId, exception.message ?: "メール操作が不正です。")
            } catch (exception: IllegalStateException) {
                showMessageActionError(actionId, exception.message ?: "アカウント認証情報を確認してください。")
            } catch (exception: UnsupportedOperationException) {
                showMessageActionError(actionId, exception.message ?: "IMAPサーバーの機能に対応していません。")
            }
        }
    }

    private fun showMessageActionError(messageId: String, message: String) {
        _uiState.update {
            it.copy(
                updatingMessageIds = it.updatingMessageIds - messageId,
                messageActionError = message,
            )
        }
    }

    private fun showError(accountId: String, message: String) {
        _uiState.update {
            it.copy(
                syncingAccountIds = it.syncingAccountIds - accountId,
                errorMessage = message,
            )
        }
    }

    companion object {
        fun factory(repository: ImapSyncRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(MailSyncViewModel::class.java))
                    return MailSyncViewModel(repository) as T
                }
            }
    }
}
