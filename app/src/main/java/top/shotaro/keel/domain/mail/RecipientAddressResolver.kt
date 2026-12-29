package top.shotaro.keel.domain.mail

import java.util.Locale

/** A single field from the parsed message headers. */
data class MailHeader(
    val name: String,
    val value: String,
)

enum class RecipientSource(
    val headerName: String,
    val isDeliveryHeader: Boolean,
) {
    X_GOOGLE_ORIGINAL_TO("x-google-original-to", true),
    X_ORIGINAL_TO("x-original-to", true),
    X_ENVELOPE_TO("x-envelope-to", true),
    ENVELOPE_TO("envelope-to", true),
    DELIVERED_TO("delivered-to", true),
    X_RCPT_TO("x-rcpt-to", true),
    X_FORWARDED_TO("x-forwarded-to", true),
    TO("to", false),
}

data class RecipientResolution(
    val address: String,
    val source: RecipientSource,
)

fun interface MailboxHeaderParser {
    fun parse(headerValue: String): List<String>
}

private object DefaultRegexMailboxHeaderParser : MailboxHeaderParser {
    private val mailboxPattern = Regex(
        "[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+",
        RegexOption.IGNORE_CASE,
    )

    override fun parse(headerValue: String): List<String> =
        mailboxPattern.findAll(headerValue).map { it.value }.toList()
}

/**
 * Resolves a likely recipient from delivery-related headers before falling back to To.
 * This parser does not verify who added a header or authorize sending from that address.
 */
class RecipientAddressResolver(
    private val precedence: List<RecipientSource> = DEFAULT_PRECEDENCE,
    private val mailboxHeaderParser: MailboxHeaderParser = DefaultRegexMailboxHeaderParser,
) {
    init {
        require(precedence.isNotEmpty()) { "At least one recipient header must be configured" }
        require(precedence.distinct().size == precedence.size) { "Recipient header precedence must not contain duplicates" }
    }

    fun resolve(headers: Iterable<MailHeader>, primaryAddress: String? = null): RecipientResolution? {
        val headersByName = headers.groupBy { it.name.trim().lowercase(Locale.ROOT) }

        for (source in precedence) {
            val values = headersByName[source.headerName] ?: continue
            val addresses = values.flatMap { value -> mailboxHeaderParser.parse(value.value) }
            if (addresses.isEmpty()) return null

            val normalizedAddresses = addresses.mapNotNull(::normalizeAddress)
            if (normalizedAddresses.size != addresses.size) return null
            val distinctAddresses = normalizedAddresses
                .distinctBy { it.lowercase(Locale.ROOT) }
            val resolvedAddress = when {
                distinctAddresses.size == 1 -> distinctAddresses.single()
                primaryAddress != null -> distinctAddresses
                    .filterNot { it.equals(primaryAddress.trim(), ignoreCase = true) }
                    .singleOrNull()
                else -> null
            } ?: return null

            return RecipientResolution(
                address = resolvedAddress,
                source = source,
            )
        }

        return null
    }

    private fun normalizeAddress(address: String): String? {
        val separator = address.lastIndexOf('@')
        if (separator <= 0 || separator == address.lastIndex) return null
        return address.substring(0, separator) + "@" + address.substring(separator + 1).lowercase(Locale.ROOT)
    }

    companion object {
        val DEFAULT_PRECEDENCE = listOf(
            RecipientSource.X_GOOGLE_ORIGINAL_TO,
            RecipientSource.X_ORIGINAL_TO,
            RecipientSource.X_ENVELOPE_TO,
            RecipientSource.ENVELOPE_TO,
            RecipientSource.DELIVERED_TO,
            RecipientSource.X_RCPT_TO,
            RecipientSource.X_FORWARDED_TO,
            RecipientSource.TO,
        )
    }
}
