package top.shotaro.keel.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import top.shotaro.keel.data.mail.MailAccountConnectionTester
import top.shotaro.keel.data.mail.MailAccountConnectionException
import top.shotaro.keel.data.mail.normalizeMailPassword
import top.shotaro.keel.data.mail.normalizeMailUsername
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.validate
import top.shotaro.keel.data.security.AndroidKeystoreCredentialStore
import java.io.IOException
import java.security.GeneralSecurityException

data class AccountSettingsUiState(
    val accounts: List<MailAccountSettings> = emptyList(),
    val hasLoadedAccounts: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val lastSavedAccountId: String? = null,
)

class AccountSettingsViewModel(
    private val settingsStore: AccountSettingsStore,
    private val credentialStore: AndroidKeystoreCredentialStore,
    private val onAccountRemoved: (suspend (String) -> Unit)? = null,
    private val connectionTester: MailAccountConnectionTester = MailAccountConnectionTester(),
) : ViewModel() {
    private val _uiState = MutableStateFlow(AccountSettingsUiState())
    val uiState = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            settingsStore.accounts.collect { accounts ->
                _uiState.update { it.copy(accounts = accounts, hasLoadedAccounts = true) }
            }
        }
    }

    fun saveAccount(account: MailAccountSettings, password: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, lastSavedAccountId = null) }
            try {
                val normalizedUsername = normalizeMailUsername(account)
                val normalizedPassword = normalizeMailPassword(account, password)
                val accountToSave = account.copy(username = normalizedUsername)
                accountToSave.validate()
                require(normalizedPassword.isNotEmpty()) { "パスワードを入力してください。" }
                connectionTester.test(accountToSave, normalizedPassword)
                credentialStore.savePassword(accountToSave.id, normalizedPassword)
                settingsStore.save(accountToSave)
                _uiState.update { it.copy(isSaving = false, lastSavedAccountId = accountToSave.id) }
            } catch (exception: IllegalArgumentException) {
                _uiState.update { it.copy(isSaving = false, errorMessage = exception.message) }
            } catch (exception: MailAccountConnectionException) {
                _uiState.update { it.copy(isSaving = false, errorMessage = exception.message) }
            } catch (exception: IOException) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "設定を保存できませんでした: ${exception.message}")
                }
            } catch (exception: GeneralSecurityException) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "認証情報を安全に保存できませんでした: ${exception.message}")
                }
            }
        }
    }

    fun removeAccount(accountId: String) {
        viewModelScope.launch {
            try {
                credentialStore.removePassword(accountId)
                settingsStore.remove(accountId)
                onAccountRemoved?.invoke(accountId)
                _uiState.update { it.copy(errorMessage = null) }
            } catch (exception: IOException) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "アカウントを削除できませんでした: ${exception.message}")
                }
            } catch (exception: GeneralSecurityException) {
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = "認証情報を削除できませんでした: ${exception.message}")
                }
            }
        }
    }

    companion object {
        fun factory(
            settingsStore: AccountSettingsStore,
            credentialStore: AndroidKeystoreCredentialStore,
            onAccountRemoved: (suspend (String) -> Unit)? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(AccountSettingsViewModel::class.java))
                return AccountSettingsViewModel(settingsStore, credentialStore, onAccountRemoved) as T
            }
        }
    }
}
