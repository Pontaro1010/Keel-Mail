package top.shotaro.keel.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MailSwipeSettingsTest {
    @Test
    fun swipeActionsAndDeleteConfirmationSurviveSettingsSerialization() {
        val settings = MailBehaviorSettings(
            swipeLeftAction = SwipeAction.STAR,
            swipeRightAction = SwipeAction.DELETE,
            confirmBeforeDeleting = false,
            showComposeAccountColor = false,
            newMailNotificationPrimaryField = NewMailNotificationField.SUBJECT,
            newMailNotificationSecondaryField = NewMailNotificationField.NEW_MAIL,
        )

        assertEquals(settings, MailBehaviorSettings.fromMap(settings.toMap()))
    }

    @Test
    fun unknownStoredSwipeActionFallsBackToSafeDefaults() {
        val restored = MailBehaviorSettings.fromMap(
            mapOf(
                "swipeLeftAction" to "ARCHIVE",
                "swipeRightAction" to "INVALID",
            ),
        )

        assertEquals(SwipeAction.DELETE, restored.swipeLeftAction)
        assertEquals(SwipeAction.NONE, restored.swipeRightAction)
    }

    @Test
    fun invalidNotificationFieldsFallBackToSenderAndSubject() {
        val restored = MailBehaviorSettings.fromMap(
            mapOf(
                "newMailNotificationPrimaryField" to "INVALID",
                "newMailNotificationSecondaryField" to "INVALID",
            ),
        )

        assertEquals(NewMailNotificationField.SENDER, restored.newMailNotificationPrimaryField)
        assertEquals(NewMailNotificationField.SUBJECT, restored.newMailNotificationSecondaryField)
    }

    @Test
    fun noActionDisablesGesturesAndPreventsMovementInThatDirection() {
        assertFalse(swipeGesturesEnabled(SwipeAction.NONE, SwipeAction.NONE))
        assertTrue(swipeGesturesEnabled(SwipeAction.DELETE, SwipeAction.NONE))
        assertEquals(
            0f,
            swipeOffsetAfterDrag(0f, 90f, SwipeAction.DELETE, SwipeAction.NONE, 160f),
        )
        assertEquals(
            -90f,
            swipeOffsetAfterDrag(0f, -90f, SwipeAction.DELETE, SwipeAction.NONE, 160f),
        )
        assertEquals(SwipeAction.NONE, MailBehaviorSettings().swipeRightAction)
    }
}