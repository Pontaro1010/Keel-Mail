package top.shotaro.keel.data.mail.imap

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.nio.charset.StandardCharsets

internal data class ImapResponse(
    val text: String,
    val literals: List<ByteArray>,
)

internal class ImapResponseReader(
    private val input: InputStream,
    private val maxLineBytes: Int = DEFAULT_MAX_LINE_BYTES,
    private val maxLiteralBytes: Long = DEFAULT_MAX_LITERAL_BYTES,
    private val maxResponseBytes: Long = DEFAULT_MAX_RESPONSE_BYTES,
) {
    fun readResponse(): ImapResponse {
        val text = StringBuilder()
        val literals = mutableListOf<ByteArray>()
        var responseBytes = 0L
        var parenthesisDepth = 0

        while (true) {
            val line = readLine()
            responseBytes += line.length
            checkResponseSize(responseBytes)

            val literalMarker = LITERAL_MARKER.find(line)
            val visibleLine = if (literalMarker == null) line else line.substring(0, literalMarker.range.first)
            text.append(visibleLine)
            parenthesisDepth += parenthesisDelta(visibleLine)
            if (parenthesisDepth < 0) {
                throw IOException("IMAP response has unbalanced parentheses")
            }

            if (literalMarker != null) {
                text.append("{LITERAL:").append(literals.size).append('}')
                val literalSize = literalMarker.groupValues[1].toLongOrNull()
                    ?: throw IOException("IMAP literal length is invalid")
                if (literalSize > maxLiteralBytes || literalSize > Int.MAX_VALUE) {
                    throw IOException("IMAP literal exceeds the configured size limit")
                }
                responseBytes += literalSize
                checkResponseSize(responseBytes)
                literals += readExactly(literalSize.toInt())
                continue
            }

            if (parenthesisDepth <= 0) {
                return ImapResponse(text.toString(), literals)
            }
            text.append('\n')
        }
    }

    private fun readLine(): String {
        val bytes = ByteArrayOutputStream()
        while (bytes.size() <= maxLineBytes) {
            val next = input.read()
            if (next < 0) throw EOFException("IMAP server closed the connection")
            if (next == '\n'.code) {
                val line = bytes.toByteArray()
                val length = if (line.lastOrNull() == '\r'.code.toByte()) line.size - 1 else line.size
                return String(line, 0, length, StandardCharsets.ISO_8859_1)
            }
            bytes.write(next)
        }
        throw IOException("IMAP response line exceeds the configured size limit")
    }

    private fun readExactly(size: Int): ByteArray {
        val literal = ByteArray(size)
        var offset = 0
        while (offset < size) {
            val count = input.read(literal, offset, size - offset)
            if (count < 0) throw EOFException("IMAP literal ended before its declared length")
            if (count == 0) continue
            offset += count
        }
        return literal
    }

    private fun parenthesisDelta(line: String): Int {
        var depth = 0
        var inQuotedString = false
        var escaped = false
        for (character in line) {
            if (escaped) {
                escaped = false
                continue
            }
            when {
                inQuotedString && character == '\\' -> escaped = true
                character == '"' -> inQuotedString = !inQuotedString
                !inQuotedString && character == '(' -> depth++
                !inQuotedString && character == ')' -> depth--
            }
        }
        return depth
    }

    private fun checkResponseSize(size: Long) {
        if (size > maxResponseBytes) {
            throw IOException("IMAP response exceeds the configured size limit")
        }
    }

    private companion object {
        const val DEFAULT_MAX_LINE_BYTES = 64 * 1024
        const val DEFAULT_MAX_LITERAL_BYTES = 25L * 1024 * 1024
        const val DEFAULT_MAX_RESPONSE_BYTES = 32L * 1024 * 1024
        val LITERAL_MARKER = Regex("""(?:~)?\{([0-9]+)\+?\}$""")
    }
}
