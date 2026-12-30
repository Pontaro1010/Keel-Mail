package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.local.StoredEmail

class NewMailNotificationContentTest {
    @Test
    fun showsSubjectSenderAndSnippetWhenContentIsAllowed() {
        val display = newMailNotificationDisplay(
            count = 2,
            hideContent = false,
            latestMessage = storedEmail(),
        )

        assertEquals("Project update", display.title)
        assertEquals("Sender Name · The deployment is ready.（ほか1件）", display.text)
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
            latestMessage = storedEmail().copy(snippet = "Ready\n${"x".repeat(220)}"),
        )

        assertTrue(display.text.startsWith("Sender Name · Ready"))
        assertTrue(display.text.length <= 180)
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