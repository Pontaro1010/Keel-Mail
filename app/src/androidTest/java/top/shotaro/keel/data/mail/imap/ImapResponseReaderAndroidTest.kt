package top.shotaro.keel.data.mail.imap

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ImapResponseReaderAndroidTest {
    @Test
    fun initializesLiteralPatternAndReadsLiteralOnAndroidRuntime() {
        val literal = "Body".toByteArray(StandardCharsets.US_ASCII)
        val responseBytes = (
            "* 1 FETCH (BODY[] {${literal.size}}\r\n" +
                String(literal, StandardCharsets.US_ASCII) +
                ")\r\n"
            ).toByteArray(StandardCharsets.US_ASCII)

        val response = ImapResponseReader(ByteArrayInputStream(responseBytes)).readResponse()

        assertEquals("* 1 FETCH (BODY[] {LITERAL:0})", response.text)
        assertArrayEquals(literal, response.literals.single())
    }
}
