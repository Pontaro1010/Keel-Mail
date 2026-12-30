package top.shotaro.keel.data.mail

import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType

internal fun isGoogleMail(account: MailAccountSettings): Boolean {
    return account.authType == MailAuthType.GMAIL_OAUTH ||
        account.imapHost.equals(GMAIL_IMAP_HOST, ignoreCase = true) ||
        account.imapHost.equals(GOOGLEMAIL_IMAP_HOST, ignoreCase = true) ||
        account.smtpHost.equals(GMAIL_SMTP_HOST, ignoreCase = true) ||
        account.smtpHost.equals(GOOGLEMAIL_SMTP_HOST, ignoreCase = true) ||
        account.emailAddress.endsWith(GMAIL_DOMAIN, ignoreCase = true) ||
        account.emailAddress.endsWith(GOOGLEMAIL_DOMAIN, ignoreCase = true)
}

internal fun isOutlookMail(account: MailAccountSettings): Boolean {
    return account.authType == MailAuthType.OUTLOOK_OAUTH ||
        account.imapHost.contains("office365.com", ignoreCase = true) ||
        account.imapHost.contains("outlook.com", ignoreCase = true) ||
        account.smtpHost.contains("office365.com", ignoreCase = true) ||
        account.smtpHost.contains("outlook.com", ignoreCase = true) ||
        account.emailAddress.endsWith("@outlook.com", ignoreCase = true) ||
        account.emailAddress.endsWith("@hotmail.com", ignoreCase = true) ||
        account.emailAddress.endsWith("@live.com", ignoreCase = true) ||
        account.emailAddress.endsWith("@msn.com", ignoreCase = true)
}

internal fun normalizeMailPassword(account: MailAccountSettings, password: String): String {
    require(account.authType != MailAuthType.PASSWORD || !isGoogleMail(account)) {
        "${account.emailAddress}: メールアカウントにログインできませんでした。"
    }
    return password
}

internal fun normalizeMailUsername(account: MailAccountSettings): String {
    val username = account.username.trim()
    if (username.isEmpty()) return account.emailAddress.trim()
    if (isGoogleMail(account) && !username.contains('@')) {
        return "${username}@gmail.com"
    }
    return username
}

private const val GMAIL_IMAP_HOST = "imap.gmail.com"
private const val GOOGLEMAIL_IMAP_HOST = "imap.googlemail.com"
private const val GMAIL_SMTP_HOST = "smtp.gmail.com"
private const val GOOGLEMAIL_SMTP_HOST = "smtp.googlemail.com"
private const val GMAIL_DOMAIN = "@gmail.com"
private const val GOOGLEMAIL_DOMAIN = "@googlemail.com"
