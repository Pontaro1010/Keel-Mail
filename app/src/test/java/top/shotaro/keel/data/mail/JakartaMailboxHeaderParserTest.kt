package top.shotaro.keel.data.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.shotaro.keel.domain.mail.MailHeader
import top.shotaro.keel.domain.mail.RecipientAddressResolver
import top.shotaro.keel.domain.mail.RecipientSource

class JakartaMailboxHeaderParserTest {
    @Test
    fun parsesDisplayNameAndMailboxUsingRfcAddressParser() {
        val resolver = RecipientAddressResolver(
            precedence = listOf(RecipientSource.DELIVERED_TO),
            mailboxHeaderParser = JakartaMailboxHeaderParser,
        )

        val result = resolver.resolve(
            listOf(MailHeader("Delivered-To", "Example Person <person@catchall.example>")),
        )

        assertEquals("person@catchall.example", result?.address)
    }

    @Test
    fun doesNotUseLowerPriorityToWhenDeliveryHeaderIsMalformed() {
        val resolver = RecipientAddressResolver(mailboxHeaderParser = JakartaMailboxHeaderParser)

        val result = resolver.resolve(
            listOf(
                MailHeader("X-Original-To", "not a valid mailbox"),
                MailHeader("To", "apparent-recipient@example.com"),
            ),
        )

        assertNull(result)
    }
}
