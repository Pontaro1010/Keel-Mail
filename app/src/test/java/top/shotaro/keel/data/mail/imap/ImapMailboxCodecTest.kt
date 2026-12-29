package top.shotaro.keel.data.mail.imap

import org.junit.Assert.assertEquals
import org.junit.Test

class ImapMailboxCodecTest {
    @Test
    fun encodesAndDecodesModifiedUtf7MailboxNames() {
        listOf("INBOX", "A&B", "プロジェクト/受信箱", "絵文字📨").forEach { mailbox ->
            assertEquals(mailbox, ImapMailboxCodec.decode(ImapMailboxCodec.encode(mailbox)))
        }
    }
}
