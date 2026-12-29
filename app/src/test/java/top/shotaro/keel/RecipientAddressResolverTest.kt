package top.shotaro.keel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import top.shotaro.keel.domain.mail.MailHeader
import top.shotaro.keel.domain.mail.RecipientAddressResolver
import top.shotaro.keel.domain.mail.RecipientSource

class RecipientAddressResolverTest {
    private val resolver = RecipientAddressResolver()

    @Test
    fun resolvesUnregisteredCatchAllAddressFromOriginalRecipientHeader() {
        val result = resolver.resolve(
            listOf(
                MailHeader("X-Original-To", "new-signup@catchall.example"),
                MailHeader("To", "support@service.example"),
            ),
        )

        assertEquals("new-signup@catchall.example", result?.address)
        assertEquals(RecipientSource.X_ORIGINAL_TO, result?.source)
    }

    @Test
    fun prefersDeliveryHeaderOverVisibleToHeader() {
        val result = resolver.resolve(
            listOf(
                MailHeader("To", "support@service.example"),
                MailHeader("Delivered-To", "orders@catchall.example"),
            ),
        )

        assertEquals("orders@catchall.example", result?.address)
        assertEquals(RecipientSource.DELIVERED_TO, result?.source)
    }

    @Test
    fun returnsNullWhenHighestPriorityHeaderIsAmbiguous() {
        val result = resolver.resolve(
            listOf(
                MailHeader("X-Original-To", "first@catchall.example, second@catchall.example"),
                MailHeader("Delivered-To", "first@catchall.example"),
                MailHeader("To", "support@service.example"),
            ),
        )

        assertNull(result)
    }

    @Test
    fun resolvesCatchAllAliasWhenToContainsPrimaryAndAliasAddresses() {
        val result = resolver.resolve(
            listOf(MailHeader("To", "mail@shotaro.top, google@shotaro.top")),
            primaryAddress = "mail@shotaro.top",
        )

        assertEquals("google@shotaro.top", result?.address)
        assertEquals(RecipientSource.TO, result?.source)
    }

    @Test
    fun resolvesGoogleOriginalToHeader() {
        val result = resolver.resolve(
            listOf(MailHeader("X-Google-Original-To", "google@shotaro.top")),
        )

        assertEquals("google@shotaro.top", result?.address)
        assertEquals(RecipientSource.X_GOOGLE_ORIGINAL_TO, result?.source)
    }

    @Test
    fun fallsBackToToWhenNoDeliveryHeaderExists() {
        val result = resolver.resolve(listOf(MailHeader("To", "Team <me@catchall.example>")))

        assertEquals("me@catchall.example", result?.address)
        assertEquals(RecipientSource.TO, result?.source)
    }
}
