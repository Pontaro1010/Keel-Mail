package top.shotaro.keel.feature.inbox

import org.junit.Assert.assertEquals
import org.junit.Test
import top.shotaro.keel.domain.mail.MailFolderRole
import top.shotaro.keel.feature.settings.MailboxChoice

class AccountMailboxSelectionTest {
    private val choices = listOf(
        MailboxChoice(
            key = "INBOX",
            label = "受信トレイ",
            role = MailFolderRole.INBOX,
            mailboxNamesByAccount = mapOf("first" to listOf("INBOX"), "second" to listOf("受信箱")),
        ),
        MailboxChoice(
            key = "SPAM",
            label = "迷惑メール",
            role = MailFolderRole.SPAM,
            mailboxNamesByAccount = mapOf("first" to listOf("Junk")),
        ),
    )

    @Test
    fun accountSwitchUsesThatAccountsInboxAndShowsOnlyItsAvailableFolders() {
        assertEquals(listOf("受信箱"), accountInboxFolders(choices, "second"))
        assertEquals(listOf("INBOX"), accountInboxFolders(choices, "first"))
        assertEquals(
            listOf("Junk"),
            accountMailboxChoices(choices, "first")
                .first { it.role == MailFolderRole.SPAM }.mailboxNamesByAccount["first"],
        )
        assertEquals(listOf("INBOX"), accountMailboxChoices(choices, "second").map(MailboxChoice::key))
        assertEquals(listOf("INBOX", "SPAM"), accountMailboxChoices(choices, "first").map(MailboxChoice::key))
    }

    @Test
    fun unifiedInboxIncludesAllInboxNamesAndUnknownAccountFallsBackToInbox() {
        assertEquals(listOf("INBOX", "受信箱"), accountInboxFolders(choices, null))
        assertEquals(listOf("INBOX"), accountInboxFolders(choices, "missing"))
    }
}