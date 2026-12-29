package top.shotaro.keel.feature.inbox

import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

internal data class MailLinkWarnings(
    val insecureHttp: Boolean,
    val punycodeHost: Boolean,
)

internal fun sanitizeMailLink(url: String, stripTracking: Boolean): String {
    val uri = URI(url)
    require(uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) {
        "サポートされていないリンク形式です。"
    }
    if (!stripTracking || uri.rawQuery.isNullOrBlank()) return uri.toASCIIString()
    val retained = uri.rawQuery.split('&').filterNot { parameter ->
        val name = runCatching {
            URLDecoder.decode(parameter.substringBefore('='), StandardCharsets.UTF_8.name())
        }.getOrDefault(parameter.substringBefore('=')).lowercase()
        name.startsWith("utm_") || name in setOf(
            "fbclid", "gclid", "dclid", "msclkid", "mc_cid", "mc_eid", "igshid", "vero_id",
        )
    }
    val base = url.substringBefore('?').substringBefore('#')
    val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
    val query = retained.takeIf { it.isNotEmpty() }?.joinToString("&")?.let { "?$it" }.orEmpty()
    return base + query + fragment
}

internal fun mailLinkWarnings(url: String): MailLinkWarnings {
    val uri = URI(url)
    val host = uri.host.orEmpty()
    return MailLinkWarnings(
        insecureHttp = uri.scheme.equals("http", true),
        punycodeHost = host.split('.').any { it.startsWith("xn--", ignoreCase = true) },
    )
}
