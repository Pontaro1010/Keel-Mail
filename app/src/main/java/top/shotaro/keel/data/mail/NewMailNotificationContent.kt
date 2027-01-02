package top.shotaro.keel.data.mail

import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.data.preferences.NewMailNotificationField

internal data class NewMailNotificationDisplay(
    val title: String,
    val text: String,
)

internal fun newMailNotificationDisplay(
    count: Int,
    hideContent: Boolean,
    latestMessage: StoredEmail?,
    primaryField: NewMailNotificationField = NewMailNotificationField.SENDER,
    secondaryField: NewMailNotificationField = NewMailNotificationField.SUBJECT,
): NewMailNotificationDisplay {
    val summary = "新規メールが${count}件あります"
    if (hideContent || latestMessage == null) {
        return NewMailNotificationDisplay(title = "新着メール", text = summary)
    }

    val subject = latestMessage.subject.notificationSafeText().ifBlank { "（件名なし）" }
    val sender = (latestMessage.senderName ?: latestMessage.senderAddress)
        .notificationSafeText()
        .ifBlank { "差出人不明" }
    fun fieldValue(field: NewMailNotificationField): String = when (field) {
        NewMailNotificationField.SENDER -> sender
        NewMailNotificationField.SUBJECT -> subject
        NewMailNotificationField.NEW_MAIL -> "新着メール"
    }
    val countSuffix = if (count > 1) "（ほか${count - 1}件）" else ""

    return NewMailNotificationDisplay(
        title = fieldValue(primaryField).take(MAX_NOTIFICATION_TEXT_LENGTH),
        text = (fieldValue(secondaryField) + countSuffix).take(MAX_NOTIFICATION_TEXT_LENGTH),
    )
}

private fun String.notificationSafeText(): String =
    filterNot { Character.isISOControl(it) }
        .replace(WHITESPACE, " ")
        .trim()
        .take(MAX_NOTIFICATION_TEXT_LENGTH)

private const val MAX_NOTIFICATION_TEXT_LENGTH = 180
private val WHITESPACE = Regex("\\s+")