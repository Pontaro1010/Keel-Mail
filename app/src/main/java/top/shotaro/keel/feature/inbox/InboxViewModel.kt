package top.shotaro.keel.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.shotaro.keel.domain.mail.InboxRepository
import top.shotaro.keel.domain.mail.MailFolderRole
import top.shotaro.keel.domain.mail.MailMessage
import top.shotaro.keel.feature.settings.MailboxChoice
import java.util.Locale

data class InboxUiState(
    val isLoading: Boolean = true,
    val messages: List<MailMessage> = emptyList(),
    val searchQuery: String = "",
    val selectedFolderKey: String = "INBOX",
    val selectedAccountId: String? = null,
)

internal fun accountInboxFolders(folders: List<MailboxChoice>, accountId: String?): List<String> {
    val inbox = folders.firstOrNull { it.role == MailFolderRole.INBOX } ?: return listOf("INBOX")
    val selected = if (accountId == null) {
        inbox.mailboxNamesByAccount.values.flatten()
    } else {
        inbox.mailboxNamesByAccount[accountId].orEmpty()
    }
    return selected.distinct().ifEmpty { listOf("INBOX") }
}

internal fun accountMailboxChoices(folders: List<MailboxChoice>, accountId: String?): List<MailboxChoice> =
    folders.filter { folder ->
        accountId == null || folder.role == MailFolderRole.INBOX || accountId in folder.mailboxNamesByAccount
    }

internal fun accountMailboxFolders(folder: MailboxChoice, accountId: String?): List<String> =
    (if (accountId == null) folder.mailboxNamesByAccount.values.flatten() else folder.mailboxNamesByAccount[accountId].orEmpty())
        .distinct()
        .ifEmpty { listOf("INBOX") }

internal fun toggleMessageSelection(selectedMessageIds: Set<String>, messageId: String): Set<String> =
    if (messageId in selectedMessageIds) selectedMessageIds - messageId else selectedMessageIds + messageId

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModel(
    repository: InboxRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(InboxUiState())
    val uiState = _uiState.asStateFlow()
    private var allMessages: List<MailMessage> = emptyList()
    private val mailboxSelection = MutableStateFlow(MailboxSelection(listOf("INBOX"), null))

    init {
        viewModelScope.launch {
            mailboxSelection
                .flatMapLatest { selection -> repository.observeMailboxes(selection.folders, selection.accountId) }
                .collect { messages ->
                allMessages = messages
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        messages = filterInboxMessages(messages, it.searchQuery),
                    )
                }
            }
        }
    }

    fun selectFolder(key: String, folders: List<String>) {
        val selected = folders.ifEmpty { listOf("INBOX") }
        val current = mailboxSelection.value
        if (current.folders == selected) {
            _uiState.update { it.copy(selectedFolderKey = key) }
            return
        }
        _uiState.update { state ->
            state.copy(selectedFolderKey = key, isLoading = true, messages = emptyList())
        }
        mailboxSelection.value = current.copy(folders = selected)
    }

    fun selectAccount(accountId: String?, folderKey: String, selectedFolders: List<String>) {
        val selected = selectedFolders.ifEmpty { listOf("INBOX") }
        val current = mailboxSelection.value
        if (
            current.accountId == accountId && current.folders == selected &&
            _uiState.value.selectedFolderKey == folderKey
        ) return
        _uiState.update {
            it.copy(
                selectedAccountId = accountId,
                selectedFolderKey = folderKey,
                isLoading = true,
                messages = emptyList(),
            )
        }
        mailboxSelection.value = MailboxSelection(selected, accountId)
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update {
            it.copy(
                searchQuery = query,
                messages = filterInboxMessages(allMessages, query),
            )
        }
    }

    companion object {
        private data class MailboxSelection(val folders: List<String>, val accountId: String?)
        fun factory(repository: InboxRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    require(modelClass.isAssignableFrom(InboxViewModel::class.java))
                    return InboxViewModel(repository) as T
                }
            }

            internal fun filterInboxMessages(messages: List<MailMessage>, query: String): List<MailMessage> {
                val terms = query.trim().split(WHITESPACE)
                    .filter(String::isNotEmpty)
                    .map { it.lowercase(Locale.ROOT) }
                if (terms.isEmpty()) return messages

                return messages.filter { message ->
                    val searchableText = listOf(
                        message.senderName.orEmpty(),
                        message.senderAddress,
                        message.subject,
                        message.snippet,
                        message.bodyText,
                    ).joinToString(" ").lowercase(Locale.ROOT)
                    terms.all { term -> searchableText.contains(term) }
                }
            }

            private val WHITESPACE = Regex("\\s+")
    }
}
