package top.shotaro.keel.data.mail

import top.shotaro.keel.data.local.SyncCursor

internal data class ImapUidRange(
    val firstUid: Long,
    val lastUid: Long,
)

internal data class ImapSyncPlan(
    val clearMailbox: Boolean,
    val uidRange: ImapUidRange?,
    val nextCursor: SyncCursor,
)

internal object ImapSyncPlanner {
    fun plan(
        accountId: String,
        folder: String,
        previousCursor: SyncCursor?,
        serverUidValidity: Long,
        serverUidNext: Long,
        initialUidWindow: Long,
        maximumUidRange: Long,
    ): ImapSyncPlan {
        require(serverUidValidity > 0) { "IMAP server returned an invalid UIDVALIDITY" }
        require(serverUidNext > 0) { "IMAP server returned an invalid UIDNEXT" }
        require(initialUidWindow > 0 && maximumUidRange > 0) { "IMAP sync ranges must be positive" }

        val cursorValidityChanged =
            previousCursor != null && previousCursor.uidValidity != serverUidValidity
        val cursorAheadOfServer =
            previousCursor != null &&
                !cursorValidityChanged &&
                previousCursor.highestUid >= serverUidNext
        val clearMailbox = cursorValidityChanged || cursorAheadOfServer
        val usableCursor = previousCursor?.takeUnless { clearMailbox }
        val firstUid = when {
            usableCursor == null -> maxOf(1L, serverUidNext - initialUidWindow)
            else -> usableCursor.highestUid + 1
        }
        val lastExistingUid = serverUidNext - 1
        val rangeLimit = if (maximumUidRange - 1 > Long.MAX_VALUE - firstUid) {
            Long.MAX_VALUE
        } else {
            firstUid + maximumUidRange - 1
        }
        val lastUid = minOf(lastExistingUid, rangeLimit)
        val uidRange = if (firstUid <= lastUid) ImapUidRange(firstUid, lastUid) else null
        val highestUid = uidRange?.lastUid ?: usableCursor?.highestUid ?: 0L

        return ImapSyncPlan(
            clearMailbox = clearMailbox,
            uidRange = uidRange,
            nextCursor = SyncCursor(
                accountId = accountId,
                folder = folder,
                uidValidity = serverUidValidity,
                highestUid = highestUid,
            ),
        )
    }
}
