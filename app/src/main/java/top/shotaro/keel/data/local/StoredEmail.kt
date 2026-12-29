package top.shotaro.keel.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.ColumnInfo

@Entity(
    tableName = "emails",
    primaryKeys = ["accountId", "folder", "uidValidity", "uid"],
    indices = [Index(value = ["accountId", "folder", "receivedAtEpochMillis"])],
)
data class StoredEmail(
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
    @ColumnInfo(defaultValue = "''")
    val bodyText: String = "",
    val replyToAddress: String? = null,
    val htmlBody: String? = null,
    val toHeader: String? = null,
    val toAddress: String? = null,
    @ColumnInfo(defaultValue = "0")
    val isStarred: Boolean = false,
    val ccHeader: String? = null,
    val rawHeaders: String? = null,
)
