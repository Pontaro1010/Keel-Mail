package top.shotaro.keel.data.mail

import android.util.Log
import jakarta.mail.AuthenticationFailedException
import jakarta.mail.MessagingException
import top.shotaro.keel.data.mail.imap.ImapAuthenticationException
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

internal object MailConnectionDiagnostics {
    private const val TAG = "KeelMailMail"

    fun connecting(protocol: String, account: MailAccountSettings) {
        val (host, port, security) = endpoint(protocol, account)
        val safeHost = sanitize(host).take(MAX_HOST_LENGTH)
        Log.i(
            TAG,
            "$protocol connection starting account=${account.id.take(8)} host=$safeHost port=$port " +
                "security=$security auth=${if (account.authType == top.shotaro.keel.data.preferences.MailAuthType.PASSWORD) "PLAIN/LOGIN" else "XOAUTH2"}",
        )
    }

    fun connected(protocol: String, account: MailAccountSettings) {
        Log.i(TAG, "$protocol authentication succeeded account=${account.id.take(8)}")
    }

    fun completed(protocol: String, account: MailAccountSettings, detail: String) {
        Log.i(TAG, "$protocol completed account=${account.id.take(8)} $detail")
    }

    fun failed(protocol: String, account: MailAccountSettings, stage: String, error: Exception) {
        val (host, port, security) = endpoint(protocol, account)
        val safeHost = sanitize(host).take(MAX_HOST_LENGTH)
        Log.e(
            TAG,
            "$protocol $stage failed account=${account.id.take(8)} host=$safeHost port=$port " +
                "security=$security reason=${failureReason(error)}",
        )
    }

    internal fun failureReason(error: Exception): String {
        val chain = generateSequence(error as Throwable?) { current ->
            (current as? MessagingException)?.nextException ?: current.cause
        }.take(8).toList()

        val category = when {
            chain.any { it is AuthenticationFailedException || it is ImapAuthenticationException } ->
                "server rejected authentication"
            chain.any { it is SSLException } -> "TLS handshake or certificate validation failed"
            chain.any { it is UnknownHostException } -> "DNS lookup failed"
            chain.any { it is SocketTimeoutException } -> "connection timed out"
            chain.any { it is ConnectException } -> "connection refused"
            else -> chain.firstNotNullOfOrNull { it.message?.takeIf(String::isNotBlank) }
                ?.let(::sanitize)
                ?: error.javaClass.simpleName
        }
        val safeServerDetail = if (category == "server rejected authentication") {
            chain.firstOrNull { it is AuthenticationFailedException || it is ImapAuthenticationException }
                ?.message
                ?.takeIf(String::isNotBlank)
                ?.let(::sanitize)
        } else {
            null
        }
        return listOfNotNull(category, safeServerDetail).joinToString(": ").take(MAX_REASON_LENGTH)
    }

    private fun endpoint(
        protocol: String,
        account: MailAccountSettings,
    ): Triple<String, Int, TransportSecurity> = if (protocol == "SMTP") {
        Triple(account.smtpHost, account.smtpPort, account.smtpSecurity)
    } else {
        Triple(account.imapHost, account.imapPort, account.imapSecurity)
    }

    private fun sanitize(message: String): String = message
        .replace(EMAIL_ADDRESS, "[email]")
        .replace(SECRET_ASSIGNMENT, "$1=[redacted]")
        .replace(BEARER_TOKEN, "$1[redacted]")
        .replace(LONG_TOKEN, "[redacted]")
        .replace(WHITESPACE, " ")
        .trim()

    private const val MAX_REASON_LENGTH = 240
    private const val MAX_HOST_LENGTH = 120
    private val EMAIL_ADDRESS = Regex("""[A-Z0-9._%+-]+@[A-Z0-9.-]+\.[A-Z]{2,}""", RegexOption.IGNORE_CASE)
    private val SECRET_ASSIGNMENT =
        Regex("""(?i)\b(password|passwd|token|authorization|credential)\b\s*[:=]\s*("[^"]*"|'[^']*'|\S+)""")
    private val BEARER_TOKEN = Regex("""(?i)(Bearer\s+)[A-Z0-9._~-]+""")
    private val LONG_TOKEN = Regex("""\b[A-Z0-9+/=_-]{40,}\b""", RegexOption.IGNORE_CASE)
    private val WHITESPACE = Regex("\\s+")
}
