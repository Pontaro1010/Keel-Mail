package top.shotaro.keel.data.local

import androidx.room.Entity

@Entity(tableName = "sync_cursors", primaryKeys = ["accountId", "folder"])
data class SyncCursor(
    val accountId: String,
    val folder: String,
    val uidValidity: Long,
    val highestUid: Long,
)
