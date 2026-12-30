package top.shotaro.keel.data.mail

import top.shotaro.keel.data.local.StoredEmail

internal data class NewMailNotificationDisplay(
    val title: String,
    val text: String,
)

internal fun newMailNotificationDisplay(
    count: Int,
    hideContent: Boolean,
    latestMessage: StoredEmail?,
): NewMailNotificationDisplay {
    val summary = "新規メールが${count}件あります"
    if (hideContent || latestMessage == null) {
        return NewMailNotificationDisplay(title = "新着メール", text = summary)
    }

    val subject = latestMessage.subject.notificationSafeText()
    val sender = (latestMessage.senderName ?: latestMessage.senderAddress)
        .notificationSafeText()
        .ifBlank { "差出人不明" }
    val snippet = latestMessage.snippet.notificationSafeText()
    val details = listOfNotNull(
        sender.takeIf { subject.isNotBlank() },
        snippet.takeIf(String::isNotBlank),
    ).joinToString(" · ")
    val countSuffix = if (count > 1) "（ほか${count - 1}件）" else ""

    return NewMailNotificationDisplay(
        title = subject.ifBlank { sender },
        text = (details.ifBlank { summary } + countSuffix).take(MAX_NOTIFICATION_TEXT_LENGTH),
    )
}

private fun String.notificationSafeText(): String =
    filterNot { Character.isISOControl(it) }
        .replace(WHITESPACE, " ")
        .trim()
        .take(MAX_NOTIFICATION_TEXT_LENGTH)

private const val MAX_NOTIFICATION_TEXT_LENGTH = 180
private val WHITESPACE = Regex("\\s+")