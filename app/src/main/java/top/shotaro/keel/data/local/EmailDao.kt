package top.shotaro.keel.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EmailDao {
    @Query("SELECT * FROM emails WHERE folder = 'INBOX' ORDER BY receivedAtEpochMillis DESC")
    fun observeInbox(): Flow<List<StoredEmail>>

    @Query("SELECT * FROM emails ORDER BY receivedAtEpochMillis DESC LIMIT :limit")
    suspend fun getLatestMessages(limit: Int): List<StoredEmail>

    @Query("SELECT * FROM emails WHERE folder IN (:folders) ORDER BY receivedAtEpochMillis DESC")
    fun observeMailboxes(folders: List<String>): Flow<List<StoredEmail>>

    @Query("SELECT * FROM emails WHERE accountId = :accountId AND folder IN (:folders) ORDER BY receivedAtEpochMillis DESC")
    fun observeAccountMailboxes(accountId: String, folders: List<String>): Flow<List<StoredEmail>>

    @Query("SELECT * FROM sync_cursors WHERE accountId = :accountId AND folder = :folder LIMIT 1")
    suspend fun getSyncCursor(accountId: String, folder: String): SyncCursor?

    @Query("DELETE FROM emails WHERE accountId = :accountId AND folder = :folder")
    suspend fun deleteMailbox(accountId: String, folder: String)

    @Query("DELETE FROM emails WHERE accountId = :accountId")
    suspend fun deleteAccountEmails(accountId: String)

    @Query("DELETE FROM sync_cursors WHERE accountId = :accountId")
    suspend fun deleteAccountCursors(accountId: String)

    @Query("DELETE FROM emails")
    suspend fun deleteAllEmails()

    @Query("DELETE FROM sync_cursors")
    suspend fun deleteAllCursors()

    @Query(
        """
        UPDATE emails SET isUnread = :isUnread
        WHERE accountId = :accountId AND folder = :folder
          AND uidValidity = :uidValidity AND uid = :uid
        """,
    )
    suspend fun updateUnread(
        accountId: String,
        folder: String,
        uidValidity: Long,
        uid: Long,
        isUnread: Boolean,
    )

    @Query(
        """
        UPDATE emails SET isStarred = :isStarred
        WHERE accountId = :accountId AND folder = :folder
          AND uidValidity = :uidValidity AND uid = :uid
        """,
    )
    suspend fun updateStarred(
        accountId: String,
        folder: String,
        uidValidity: Long,
        uid: Long,
        isStarred: Boolean,
    )

    @Query(
        """
        DELETE FROM emails
        WHERE accountId = :accountId AND folder = :folder
          AND uidValidity = :uidValidity AND uid = :uid
        """,
    )
    suspend fun deleteMessage(accountId: String, folder: String, uidValidity: Long, uid: Long)

    @Query(
        """
        UPDATE emails SET toHeader = :toHeader, toAddress = :toAddress
        WHERE accountId = :accountId AND folder = :folder
          AND uidValidity = :uidValidity AND uid = :uid
        """,
    )
    suspend fun updateToHeader(
        accountId: String,
        folder: String,
        uidValidity: Long,
        uid: Long,
        toHeader: String?,
        toAddress: String?,
    )

    @Upsert
    suspend fun upsert(emails: List<StoredEmail>)

    @Upsert
    suspend fun saveSyncCursor(cursor: SyncCursor)
}
