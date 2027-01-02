package top.shotaro.keel.feature.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.preferences.SwipeAction
import top.shotaro.keel.domain.mail.MailMessage
import top.shotaro.keel.feature.settings.optimisticMessageResult

class OptimisticMessageActionTest {
    @Test
    fun optimisticActionsUpdateFlagsAndHideDeletedMessages() {
        val unread = message("1", isUnread = true)
        val starred = optimisticMessageResult(unread, SwipeAction.STAR)
        val read = optimisticMessageResult(unread, SwipeAction.MARK_READ_UNREAD)

        assertTrue(starred?.isStarred == true)
        assertFalse(read?.isUnread == true)
        assertNull(optimisticMessageResult(unread, SwipeAction.DELETE))
    }

    @Test
    fun appliesOptimisticOverridesAndRemovesDeletedMessages() {
        val first = message("1")
        val second = message("2")
        val updated = second.copy(isStarred = true)

        val result = applyOptimisticMessageOverrides(
            listOf(first, second),
            mapOf(first.localId to null, second.localId to updated),
        )

        assertEquals(listOf(updated), result)
    }

    private fun message(uid: String, isUnread: Boolean = false) = MailMessage(
        accountId = "account",
        folder = "INBOX",
        uidValidity = 1,
        uid = uid.toLong(),
        messageId = null,
        senderName = null,
        senderAddress = "sender@example.test",
        subject = "Subject $uid",
        snippet = "",
        receivedAtEpochMillis = 1,
        isUnread = isUnread,
        recipientAddress = null,
        recipientHeaderName = null,
    )
}
