package top.shotaro.keel.data.mail

import jakarta.mail.AuthenticationFailedException
import jakarta.mail.MessagingException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.shotaro.keel.data.mail.imap.ImapAuthenticationException
import top.shotaro.keel.data.mail.imap.ImapWireSession
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.MailAccountSettings
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertificateException
import javax.net.ssl.SSLHandshakeException

class MailAccountConnectionTester(
    private val sessionFactory: MailSessionFactory = MailSessionFactory(),
) {
    suspend fun test(account: MailAccountSettings, password: String) {
        withContext(Dispatchers.IO) {
            val normalizedUsername = normalizeMailUsername(account)
            val normalizedPassword = normalizeMailPassword(account, password)
            val testAccount = account.copy(username = normalizedUsername)
            try {
                ImapWireSession.connect(testAccount, normalizedPassword).close()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                throw MailAccountConnectionException(
                    connectionFailureMessage("IMAP", exception, testAccount.authType),
                    exception,
                )
            }

            val transport = sessionFactory.smtpTransport(testAccount)
            try {
                transport.connect(testAccount.smtpHost, testAccount.smtpPort, normalizedUsername, normalizedPassword)
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                throw MailAccountConnectionException(
                    connectionFailureMessage("SMTP", exception, testAccount.authType),
                    exception,
                )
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

class MailAccountConnectionException(message: String, cause: Throwable) : IOException(message, cause)

internal fun connectionFailureMessage(
    protocol: String,
    exception: Throwable,
    authType: MailAuthType = MailAuthType.PASSWORD,
): String {
    val causes = mutableListOf<Throwable>()
    val seen = mutableSetOf<Throwable>()
    var current: Throwable? = exception
    while (current != null && seen.add(current)) {
        causes += current
        current = if (current is MessagingException) {
            current.nextException ?: current.cause
        } else {
            current.cause
        }
    }

    val detail = causes.firstNotNullOfOrNull { it.message?.takeIf(String::isNotBlank) }
    val imapAuthentication = causes.filterIsInstance<ImapAuthenticationException>().firstOrNull()
    return when {
        authType == MailAuthType.GMAIL_OAUTH && imapAuthentication != null ->
            "${protocol} Gmail OAuth認証が拒否されました" +
                imapAuthentication.googleOAuthStatus?.let { " (Google status $it)" }.orEmpty() +
                "。テストユーザー登録に加え、Gmailメールへのアクセス権を許可したOAuth連携が必要です。既存のGmailアカウントを削除し、アカウント追加画面の「Gmailでサインイン」から再連携してください。"
        authType == MailAuthType.OUTLOOK_OAUTH && imapAuthentication != null ->
            "${protocol} Outlook OAuth認証が拒否されました。アカウントを再連携してメールアクセスを許可してください。"
        authType != MailAuthType.PASSWORD &&
            (detail?.contains("XOAUTH2", ignoreCase = true) == true || detail?.contains("invalid_token", ignoreCase = true) == true) ->
            "${protocol} OAuth認証に失敗しました。連携したアカウントとメールアクセス権を確認して、再認証してください。"
        causes.any { it is AuthenticationFailedException || it.message?.contains("rejected authentication", ignoreCase = true) == true } ||
            detail?.contains("authentication failed", ignoreCase = true) == true ||
            detail?.contains("username and password", ignoreCase = true) == true ->
            "${protocol}認証に失敗しました。メールアドレス、ユーザー名、パスワード、およびサーバー側のメール接続設定を確認してください。"
        causes.any { it is UnknownHostException } ->
            "${protocol}サーバーが見つかりません。サーバー名とネットワークを確認してください。"
        causes.any { it is SSLHandshakeException || it is CertificateException } ->
            "${protocol}のSSL証明書を検証できませんでした。端末の日付とサーバー設定を確認してください。"
        causes.any { it is SocketTimeoutException } ->
            "${protocol}接続がタイムアウトしました。ネットワークを確認して再試行してください。"
        causes.any { it is ConnectException || it is NoRouteToHostException } ->
            "${protocol}サーバーに接続できません。ネットワークとポート番号を確認してください。"
        detail != null -> "${protocol}接続に失敗しました: $detail"
        else -> "${protocol}接続に失敗しました。サーバー設定とネットワークを確認してください。"
    }
}