package top.shotaro.keel.data.mail.imap

import java.nio.charset.StandardCharsets
import java.util.Base64

internal object ImapMailboxCodec {
    fun encode(mailbox: String): String {
        require(mailbox.none { it == '\r' || it == '\n' || it == '\u0000' }) {
            "IMAP mailbox contains a line break or NUL"
        }
        val result = StringBuilder()
        val nonAscii = StringBuilder()

        fun flushNonAscii() {
            if (nonAscii.isEmpty()) return
            val encoded = Base64.getEncoder()
                .encodeToString(nonAscii.toString().toByteArray(StandardCharsets.UTF_16BE))
                .trimEnd('=')
                .replace('/', ',')
            result.append('&').append(encoded).append('-')
            nonAscii.clear()
        }

        mailbox.forEach { character ->
            if (character in ' '..'~') {
                flushNonAscii()
                if (character == '&') result.append("&-") else result.append(character)
            } else {
                nonAscii.append(character)
            }
        }
        flushNonAscii()
        return result.toString()
    }

    fun decode(mailbox: String): String {
        val result = StringBuilder()
        var index = 0
        while (index < mailbox.length) {
            if (mailbox[index] != '&') {
                result.append(mailbox[index++])
                continue
            }

            val end = mailbox.indexOf('-', startIndex = index + 1)
            if (end < 0) throw IllegalArgumentException("IMAP modified UTF-7 mailbox is unterminated")
            val encoded = mailbox.substring(index + 1, end)
            if (encoded.isEmpty()) {
                result.append('&')
            } else {
                val base64 = encoded.replace(',', '/') + when (encoded.length % 4) {
                    0 -> ""
                    2 -> "=="
                    3 -> "="
                    else -> throw IllegalArgumentException("IMAP modified UTF-7 mailbox has invalid padding")
                }
                val bytes = try {
                    Base64.getDecoder().decode(base64)
                } catch (exception: IllegalArgumentException) {
                    throw IllegalArgumentException("IMAP modified UTF-7 mailbox is invalid", exception)
                }
                if (bytes.size % 2 != 0) {
                    throw IllegalArgumentException("IMAP modified UTF-7 mailbox has an incomplete UTF-16 code unit")
                }
                result.append(String(bytes, StandardCharsets.UTF_16BE))
            }
            index = end + 1
        }
        return result.toString()
    }
}
