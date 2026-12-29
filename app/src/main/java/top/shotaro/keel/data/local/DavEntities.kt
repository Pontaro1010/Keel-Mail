package top.shotaro.keel.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "dav_calendars",
    primaryKeys = ["accountId", "calendarUrl"],
)
data class StoredDavCalendar(
    val accountId: String,
    val calendarUrl: String,
    val displayName: String,
    val colorHex: String? = null,
    val ctag: String? = null,
)

@Entity(
    tableName = "dav_events",
    primaryKeys = ["accountId", "eventUrl"],
    indices = [
        Index(value = ["accountId", "calendarUrl", "startEpochMillis"]),
        Index(value = ["endEpochMillis"]),
    ],
)
data class StoredDavEvent(
    val accountId: String,
    val calendarUrl: String,
    val eventUrl: String,
    val uid: String,
    val title: String,
    val description: String = "",
    val location: String? = null,
    val startEpochMillis: Long,
    val endEpochMillis: Long,
    val allDay: Boolean = false,
    val etag: String? = null,
    @ColumnInfo(defaultValue = "''") val icalData: String = "",
)

@Entity(
    tableName = "dav_contacts",
    primaryKeys = ["accountId", "contactUrl"],
    indices = [Index(value = ["accountId", "displayName"])],
)
data class StoredDavContact(
    val accountId: String,
    val addressBookUrl: String,
    val contactUrl: String,
    val uid: String,
    val displayName: String,
    val email: String = "",
    val phone: String = "",
    val organization: String = "",
    val etag: String? = null,
)
