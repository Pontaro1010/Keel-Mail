package top.shotaro.keel.domain.mail

data class MailMessage(
    val accountId: String,
    val folder: String,
    val uidValidity: Long,
    val uid: Long,
    val messageId: String?,
    val senderName: String?,
    val senderAddress: String,
    val subject: String,
    val snippet: String,
    val receivedAtEpochMillis: Long,
    val isUnread: Boolean,
    val recipientAddress: String?,
    val recipientHeaderName: String?,
    val bodyText: String = "",
    val replyToAddress: String? = null,
    val htmlBody: String? = null,
    val toHeader: String? = null,
    val toAddress: String? = null,
    val isStarred: Boolean = false,
    val ccHeader: String? = null,
    val rawHeaders: String? = null,
) {
    val localId: String get() = "$accountId:$folder:$uidValidity:$uid"
}
