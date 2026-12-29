package top.shotaro.keel.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.domain.mail.MailFolder
import top.shotaro.keel.domain.mail.MailFolderRole

class MailboxChoiceTest {
    @Test
    fun combinesSameRoleAcrossAccountsAndKeepsOtherFoldersSelectable() {
        val choices = buildMailboxChoices(
            mapOf(
                "first" to listOf(
                    MailFolder("INBOX", MailFolderRole.INBOX),
                    MailFolder("Sent", MailFolderRole.SENT),
                    MailFolder("Sent Archive", MailFolderRole.SENT),
                    MailFolder("Projects", MailFolderRole.OTHER),
                ),
                "second" to listOf(
                    MailFolder("INBOX", MailFolderRole.INBOX),
                    MailFolder("Sent Mail", MailFolderRole.SENT),
                    MailFolder("Junk", MailFolderRole.SPAM),
                ),
            ),
        )

        assertEquals(
            mapOf("first" to listOf("Sent", "Sent Archive"), "second" to listOf("Sent Mail")),
            choices.single { it.role == MailFolderRole.SENT }.mailboxNamesByAccount,
        )
        assertEquals(
            "Projects",
            choices.single { it.key == "OTHER:projects" }.label,
        )
        assertTrue(choices.any { it.role == MailFolderRole.SPAM })
    }

    @Test
    fun addsInboxChoiceWhenServerDoesNotListOne() {
        val choices = buildMailboxChoices(mapOf("account" to emptyList()))

        assertEquals(MailFolderRole.INBOX, choices.single().role)
        assertEquals(listOf("INBOX"), choices.single().mailboxNamesByAccount.values.singleOrNull())
    }
}
