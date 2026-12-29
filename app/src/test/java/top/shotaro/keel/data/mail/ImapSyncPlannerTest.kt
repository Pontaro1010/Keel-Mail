package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.local.SyncCursor

class ImapSyncPlannerTest {
    @Test
    fun initialSyncFetchesOnlyTheMostRecentUidWindow() {
        val plan = ImapSyncPlanner.plan(
            accountId = "account",
            folder = "INBOX",
            previousCursor = null,
            serverUidValidity = 7,
            serverUidNext = 1_001,
            initialUidWindow = 100,
            maximumUidRange = 250,
        )

        assertEquals(ImapUidRange(901, 1_000), plan.uidRange)
        assertEquals(1_000L, plan.nextCursor.highestUid)
        assertFalse(plan.clearMailbox)
    }

    @Test
    fun subsequentSyncIsCappedToOneUidRange() {
        val plan = ImapSyncPlanner.plan(
            accountId = "account",
            folder = "INBOX",
            previousCursor = SyncCursor("account", "INBOX", 7, 1_000),
            serverUidValidity = 7,
            serverUidNext = 2_001,
            initialUidWindow = 100,
            maximumUidRange = 250,
        )

        assertEquals(ImapUidRange(1_001, 1_250), plan.uidRange)
        assertEquals(1_250L, plan.nextCursor.highestUid)
    }

    @Test
    fun uidValidityChangeClearsMailboxAndRestartsFromInitialWindow() {
        val plan = ImapSyncPlanner.plan(
            accountId = "account",
            folder = "INBOX",
            previousCursor = SyncCursor("account", "INBOX", 7, 5_000),
            serverUidValidity = 8,
            serverUidNext = 11,
            initialUidWindow = 100,
            maximumUidRange = 250,
        )

        assertTrue(plan.clearMailbox)
        assertEquals(ImapUidRange(1, 10), plan.uidRange)
        assertEquals(8L, plan.nextCursor.uidValidity)
    }

    @Test
    fun emptyMailboxDoesNotInventUidRangeOrAdvanceCursor() {
        val plan = ImapSyncPlanner.plan(
            accountId = "account",
            folder = "INBOX",
            previousCursor = SyncCursor("account", "INBOX", 7, 100),
            serverUidValidity = 7,
            serverUidNext = 101,
            initialUidWindow = 100,
            maximumUidRange = 250,
        )

        assertNull(plan.uidRange)
        assertEquals(100L, plan.nextCursor.highestUid)
        assertFalse(plan.clearMailbox)
    }
}
