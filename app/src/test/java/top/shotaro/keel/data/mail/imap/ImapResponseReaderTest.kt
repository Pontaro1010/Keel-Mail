package top.shotaro.keel.data.mail.imap

import java.io.ByteArrayInputStream
import java.io.IOException
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImapResponseReaderTest {
    @Test
    fun readsLiteralBytesWithoutTreatingTheirContentsAsProtocolLines() {
        val literal = "Subject: test\r\n\r\nbody )\r\n* OK not a response".toByteArray(StandardCharsets.ISO_8859_1)
        val prefix = "* 1 FETCH (UID 42 BODY[] {${literal.size}}\r\n"
            .toByteArray(StandardCharsets.ISO_8859_1)
        val suffix = ")\r\nA1 OK fetch complete\r\n".toByteArray(StandardCharsets.ISO_8859_1)
        val reader = ImapResponseReader(ByteArrayInputStream(prefix + literal + suffix))

        val fetch = reader.readResponse()
        val completion = reader.readResponse()

        assertTrue(fetch.text.contains("UID 42"))
        assertArrayEquals(literal, fetch.literals.single())
        assertEquals("A1 OK fetch complete", completion.text)
    }

    @Test
    fun ignoresParenthesesInsideQuotedStrings() {
        val reader = ImapResponseReader(
            ByteArrayInputStream("* LIST () \"/\" \"Archive (2025)\"\r\n".toByteArray()),
        )

        assertEquals("* LIST () \"/\" \"Archive (2025)\"", reader.readResponse().text)
    }

    @Test
    fun rejectsOversizedLiteralsBeforeReadingTheirPayload() {
        val reader = ImapResponseReader(
            ByteArrayInputStream("* 1 FETCH (BODY[] {3}\r\nabc)\r\n".toByteArray()),
            maxLiteralBytes = 2,
        )

        try {
            reader.readResponse()
            throw AssertionError("Expected an oversized literal to be rejected")
        } catch (expected: IOException) {
            assertTrue(expected.message.orEmpty().contains("size limit"))
        }
    }
}
