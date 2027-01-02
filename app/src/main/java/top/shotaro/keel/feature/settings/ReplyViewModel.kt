package top.shotaro.keel.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import jakarta.mail.AuthenticationFailedException
import jakarta.mail.MessagingException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.shotaro.keel.data.mail.MailAttachment
import top.shotaro.keel.data.mail.SmtpReplySender
import top.shotaro.keel.data.preferences.AccountSettingsStore
import top.shotaro.keel.domain.mail.MailMessage
import java.io.IOException
import java.security.GeneralSecurityException

data class ReplyUiState(
    val isSending: Boolean = false,
    val isSent: Boolean = false,
    val errorMessage: String? = null,
)

internal class ReplyViewModel(
    private val accountSettingsStore: AccountSettingsStore,
    private val replySender: SmtpReplySender,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ReplyUiState())
    val uiState = _uiState.asStateFlow()

    fun sendReply(
        message: MailMessage,
        fromAddress: String,
        body: String,
        preferReplyToHeader: Boolean = true,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, isSent = false, errorMessage = null) }
            try {
                val account = accountSettingsStore.accounts.first().firstOrNull {
                    it.id == message.accountId
                } ?: throw IllegalArgumentException("受信アカウントが見つかりません。")
                val replyTo = if (preferReplyToHeader) {
                    message.replyToAddress?.takeIf(String::isNotBlank) ?: message.senderAddress
                } else {
                    message.senderAddress
                }
                require(replyTo.isNotBlank()) { "返信先メールアドレスがありません。" }
                val subject = if (message.subject.startsWith("re:", ignoreCase = true)) {
                    message.subject
                } else {
                    "Re: ${message.subject}"
                }
                replySender.sendReply(
                    account = account,
                    fromAddress = fromAddress,
                    toAddress = replyTo,
                    subject = subject,
                    body = body,
                    inReplyToMessageId = message.messageId,
                )
                _uiState.update { it.copy(isSending = false, isSent = true) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: AuthenticationFailedException) {
                showSendError(exception)
            } catch (exception: MessagingException) {
                showSendError(exception)
            } catch (exception: IOException) {
                showSendError(exception)
            } catch (exception: GeneralSecurityException) {
                showSendError(exception)
            } catch (exception: IllegalArgumentException) {
                showSendError(exception)
            } catch (exception: IllegalStateException) {
                showSendError(exception)
            }
        }
    }

    fun sendMessage(
        accountId: String,
        fromAddress: String,
        toAddresses: List<String>,
        ccAddresses: List<String>,
        bccAddresses: List<String>,
        subject: String,
        body: String,
        attachments: List<MailAttachment>,
        htmlBody: String? = null,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSending = true, isSent = false, errorMessage = null) }
            try {
                val account = accountSettingsStore.accounts.first().firstOrNull { it.id == accountId }
                    ?: throw IllegalArgumentException("送信アカウントが見つかりません。")
                require(toAddresses.isNotEmpty()) { "宛先を入力してください。" }
                replySender.sendMessage(
                    account = account,
                    fromAddress = fromAddress,
                    toAddresses = toAddresses,
                    ccAddresses = ccAddresses,
                    bccAddresses = bccAddresses,
                    subject = subject,
                    body = body,
                    attachments = attachments,
                    htmlBody = htmlBody,
                )
                _uiState.update { it.copy(isSending = false, isSent = true) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: AuthenticationFailedException) {
                showSendError(exception)
            } catch (exception: MessagingException) {
                showSendError(exception)
            } catch (exception: IOException) {
                showSendError(exception)
            } catch (exception: GeneralSecurityException) {
                showSendError(exception)
            } catch (exception: IllegalArgumentException) {
                showSendError(exception)
            } catch (exception: IllegalStateException) {
                showSendError(exception)
            }
        }
    }

    fun reset() {
        _uiState.value = ReplyUiState()
    }

    private fun showError(message: String) {
        _uiState.update { it.copy(isSending = false, errorMessage = message) }
    }

    private fun showSendError(exception: Exception) {
        when (exception) {
            is AuthenticationFailedException -> showError(
                "SMTP認証に失敗しました。送信サーバーのログイン名と認証方式（パスワードまたはOAuth連携）を確認してください。",
            )
            is MessagingException -> showError("SMTPサーバーがメールを受け付けませんでした: ${exception.message}")
            is IOException -> showError("メール設定を読み込めませんでした: ${exception.message}")
            is GeneralSecurityException -> showError("認証情報を安全に読み込めませんでした: ${exception.message}")
            is IllegalArgumentException -> showError(exception.message ?: "メール内容を確認してください。")
            is IllegalStateException -> showError(exception.message ?: "認証情報を確認してください。")
            else -> showError("メールを送信できませんでした: ${exception.message ?: exception.javaClass.simpleName}")
        }
    }

    companion object {
        fun factory(
            accountSettingsStore: AccountSettingsStore,
            replySender: SmtpReplySender,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ReplyViewModel::class.java))
                return ReplyViewModel(accountSettingsStore, replySender) as T
            }
        }
    }
}
