package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.local.StoredEmail
import top.shotaro.keel.data.preferences.NewMailNotificationField

class NewMailNotificationContentTest {
    @Test
    fun defaultsToSenderAndSubjectAndSupportsCustomFields() {
        val defaultDisplay = newMailNotificationDisplay(
            count = 2,
            hideContent = false,
            latestMessage = storedEmail(),
        )
        val customDisplay = newMailNotificationDisplay(
            count = 1,
            hideContent = false,
            latestMessage = storedEmail(),
            primaryField = NewMailNotificationField.NEW_MAIL,
            secondaryField = NewMailNotificationField.SENDER,
        )

        assertEquals("Sender Name", defaultDisplay.title)
        assertEquals("Project update（ほか1件）", defaultDisplay.text)
        assertEquals("新着メール", customDisplay.title)
        assertEquals("Sender Name", customDisplay.text)
    }

    @Test
    fun hidesAllMessageFieldsWhenPrivacySettingIsEnabled() {
        val display = newMailNotificationDisplay(
            count = 1,
            hideContent = true,
            latestMessage = storedEmail(),
        )

        assertEquals("新着メール", display.title)
        assertEquals("新規メールが1件あります", display.text)
        assertFalse(display.title.contains("Project update"))
        assertFalse(display.text.contains("deployment"))
    }

    @Test
    fun removesControlCharactersAndLimitsNotificationTextLength() {
        val display = newMailNotificationDisplay(
            count = 1,
            hideContent = false,
            latestMessage = storedEmail().copy(subject = "Project\n${"x".repeat(220)}"),
        )

        assertFalse(display.text.contains('\n'))
        assertTrue(display.text.length <= 180)
    }

    @Test
    fun notificationTagsAreStableAndUniquePerMailboxMessage() {
        val first = storedEmail()
        val second = first.copy(uid = first.uid + 1)

        assertEquals(newMailNotificationTag(first), newMailNotificationTag(first))
        assertTrue(newMailNotificationTag(first) != newMailNotificationTag(second))
    }

    private fun storedEmail() = StoredEmail(
        accountId = "account",
        folder = "INBOX",
        uidValidity = 1,
        uid = 1,
        messageId = null,
        senderName = "Sender Name",
        senderAddress = "sender@example.test",
        subject = "Project update",
        snippet = "The deployment is ready.",
        receivedAtEpochMillis = 1,
        isUnread = true,
        recipientAddress = null,
        recipientHeaderName = null,
    )
}