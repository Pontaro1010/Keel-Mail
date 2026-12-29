package top.shotaro.keel.data.mail

import top.shotaro.keel.data.preferences.MailAccountSettings

internal fun normalizeMailPassword(account: MailAccountSettings, password: String): String {
    val usesGoogleMail = account.imapHost.equals(GMAIL_IMAP_HOST, ignoreCase = true) ||
        account.smtpHost.equals(GMAIL_SMTP_HOST, ignoreCase = true)
    if (!usesGoogleMail) return password

    val pastedAppPassword = password.trim()
    return if (GOOGLE_GROUPED_APP_PASSWORD.matches(pastedAppPassword)) {
        pastedAppPassword.filterNot(Char::isWhitespace)
    } else {
        password
    }
}

private const val GMAIL_IMAP_HOST = "imap.gmail.com"
private const val GMAIL_SMTP_HOST = "smtp.gmail.com"
private val GOOGLE_GROUPED_APP_PASSWORD = Regex("""[A-Za-z0-9]{4}(?:\s+[A-Za-z0-9]{4}){3}""")
