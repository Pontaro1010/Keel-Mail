package top.shotaro.keel.domain.mail

data class ReplyFromAddressDecision(val suggestedAddress: String)

class ReplyFromAddressResolver {
    fun resolve(
        primaryAddress: String,
        message: MailMessage,
        useRecipientAddress: Boolean = true,
    ): ReplyFromAddressDecision {
        if (!useRecipientAddress) return ReplyFromAddressDecision(primaryAddress)

        val visibleToAddress = message.toAddress?.takeIf(String::isNotBlank)
        val candidate = message.recipientAddress
        val source = RecipientSource.entries.firstOrNull {
            it.headerName.equals(message.recipientHeaderName, ignoreCase = true)
        }
        val originalRecipient = candidate?.takeIf {
            it.isNotBlank() && source?.isDeliveryHeader == true && source != RecipientSource.DELIVERED_TO
        }
        val suggestedAddress = visibleToAddress
            ?: originalRecipient
            ?: candidate?.takeIf { source == RecipientSource.TO && it.isNotBlank() }
            ?: primaryAddress
        return ReplyFromAddressDecision(suggestedAddress)
    }
}
