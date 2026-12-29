package top.shotaro.keel.data.mail

import jakarta.mail.internet.AddressException
import jakarta.mail.internet.InternetAddress
import top.shotaro.keel.domain.mail.MailboxHeaderParser

internal object JakartaMailboxHeaderParser : MailboxHeaderParser {
    override fun parse(headerValue: String): List<String> =
        try {
            InternetAddress.parseHeader(headerValue, true)
                .mapNotNull { (it as? InternetAddress)?.address }
        } catch (_: AddressException) {
            emptyList()
        }
}
