package top.shotaro.keel.data.mail

import jakarta.mail.Session
import jakarta.mail.Transport
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.TransportSecurity
import java.util.Properties

class MailSessionFactory {
    fun smtpSession(account: MailAccountSettings): Session =
        Session.getInstance(smtpProperties(account))

    fun smtpTransport(account: MailAccountSettings): Transport =
        smtpSession(account).getTransport("smtp")

    internal fun smtpProperties(account: MailAccountSettings): Properties = Properties().apply {
        setProperty("mail.smtp.host", account.smtpHost)
        setProperty("mail.smtp.port", account.smtpPort.toString())
        setProperty("mail.smtp.auth", "true")
        setProperty("mail.smtp.auth.mechanisms", if (account.authType == MailAuthType.PASSWORD) PASSWORD_AUTH_MECHANISMS else "XOAUTH2")
        setProperty("mail.smtp.connectiontimeout", SOCKET_TIMEOUT_MILLIS.toString())
        setProperty("mail.smtp.timeout", SOCKET_TIMEOUT_MILLIS.toString())
        setProperty("mail.smtp.writetimeout", SOCKET_TIMEOUT_MILLIS.toString())
        setProperty("mail.smtp.socketFactory.class", SmtpMultiAddressSocketFactory::class.java.name)
        setProperty("mail.smtp.socketFactory.fallback", "false")
        setProperty("mail.smtp.ssl.socketFactory.class", SmtpMultiAddressSSLSocketFactory::class.java.name)
        setProperty("mail.smtp.ssl.socketFactory.fallback", "false")
        setProperty("mail.smtp.ssl.checkserveridentity", "true")
        when (account.smtpSecurity) {
            TransportSecurity.SSL_TLS -> setProperty("mail.smtp.ssl.enable", "true")
            TransportSecurity.STARTTLS -> {
                setProperty("mail.smtp.starttls.enable", "true")
                setProperty("mail.smtp.starttls.required", "true")
            }
        }
    }

    private companion object {
        const val SOCKET_TIMEOUT_MILLIS = 15_000
        const val PASSWORD_AUTH_MECHANISMS = "PLAIN LOGIN"
    }
}
