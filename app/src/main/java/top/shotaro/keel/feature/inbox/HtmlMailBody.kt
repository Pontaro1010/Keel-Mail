package top.shotaro.keel.feature.inbox

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.webkit.WebSettings
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import top.shotaro.keel.data.preferences.SecuritySettings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import java.io.ByteArrayInputStream
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale
import kotlin.math.roundToInt
import top.shotaro.keel.R

private val IMAGE_ELEMENT = Regex("(?is)<img\\b[^>]*>")
private val REMOTE_URL = Regex("(?i)(?:https?:)?//[^\\s\"'<>),;]+")
private val IMAGE_ATTRIBUTE = Regex("(?is)\\b(?:src|srcset|background|style)\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))")
private val CSS_IMAGE_URL = Regex("(?is)url\\(\\s*[\"']?((?:https?:)?//[^)'\"\\s]+)")
private val TRACKER_URL = Regex(
    "(?i)(?:^|[/_.-])(?:pixel|tracking(?:[-_]?pixel)?|beacon|open(?:[-_]?tracking)?|email[-_]?open|transparent|1x1)(?:[/?&=_.-]|$)",
)
private val TRACKER_QUERY = Regex("(?i)(?:^|[?&])(?:pixel|tracking|beacon|open_track|email_open)(?:=|&|$)")
private val SMALL_DIMENSION = Regex("(?i)\\b(?:width|height)\\s*[:=]\\s*[\"']?\\s*[012](?:px)?\\b")
private val HIDDEN_IMAGE_STYLE = Regex("(?i)(?:display\\s*:\\s*none|visibility\\s*:\\s*hidden|opacity\\s*:\\s*0(?:\\D|$))")
private val ACTIVE_ELEMENT = Regex(
    "(?is)<\\s*(script|iframe|object|embed|form)\\b[^>]*>.*?</\\s*\\1\\s*>",
)
private val SINGLE_ACTIVE_ELEMENT = Regex("(?is)<\\s*/?\\s*(?:base|embed|script|iframe|object|form)\\b[^>]*>")
private val META_REFRESH = Regex(
    "(?is)<\\s*meta\\b(?=[^>]*http-equiv\\s*=\\s*['\"]?refresh)[^>]*>",
)
private val EVENT_HANDLER = Regex(
    "(?is)\\s+on[a-z0-9_:-]+\\s*=\\s*(\"[^\"]*\"|'[^']*'|[^\\s>]+)",
)
private val HTML_HEAD_OPEN = Regex("(?i)<head\\b[^>]*>")
private val HTML_HEAD_CLOSE = Regex("(?i)</head\\s*>")
private val HTML_BODY_CLOSE = Regex("(?i)</body\\s*>")
private val HTML_DOCTYPE = Regex("(?is)^\\s*<!doctype[^>]*>")
private val LEADING_CSS_PROLOGUE = Regex(
    "(?is)^\\s*(?:(?:/\\*.*?\\*/\\s*)?[^{}<>]+\\{[^{}]*:[^{}]*;?[^{}]*\\}\\s*)+" +
        "(?=<(?:!doctype|html|head|body|div|table|p|section|article|main|img)\\b)",
)
private const val MAIL_LAYOUT_STYLES =
    "html,body{width:100%!important;max-width:100%!important;min-width:0!important;" +
        "margin:0!important;padding:0!important;overflow-x:hidden!important;box-sizing:border-box!important;" +
        "background:#fff!important;color:#202124!important;overflow-wrap:anywhere!important;word-break:break-word!important;}" +
        "body *{max-width:100%!important;min-width:0!important;box-sizing:border-box!important;" +
        "white-space:normal!important;overflow-wrap:anywhere!important;word-break:break-word!important;}" +
        "table{width:100%!important;table-layout:fixed!important;border-collapse:collapse!important;}" +
        "td,th{white-space:normal!important;overflow-wrap:anywhere!important;word-break:break-word!important;}" +
        "img,video,svg{max-width:100%!important;height:auto!important;}" +
        "pre,code{white-space:pre-wrap!important;overflow-wrap:anywhere!important;word-break:break-word!important;}"

internal fun trackingMailImageUrls(html: String): Set<String> {
    val trackedUrls = linkedSetOf<String>()
    IMAGE_ELEMENT.findAll(html).forEach { match ->
        val tag = match.value
        val urls = IMAGE_ATTRIBUTE.findAll(tag)
            .flatMap { attribute -> attribute.groupValues.drop(1).firstOrNull(String::isNotBlank).orEmpty().let(REMOTE_URL::findAll) }
            .mapNotNull { canonicalRemoteImageKey(it.value) }
            .toList()
        val hasTrackerUrl = urls.any(::looksLikeTrackerUrl)
        val hasPixelDimensions = SMALL_DIMENSION.containsMatchIn(tag) || HIDDEN_IMAGE_STYLE.containsMatchIn(tag)
        if (hasTrackerUrl || hasPixelDimensions) trackedUrls += urls
    }
    CSS_IMAGE_URL.findAll(html).mapNotNull { canonicalRemoteImageKey(it.groupValues[1]) }
        .filter(::looksLikeTrackerUrl)
        .forEach(trackedUrls::add)
    return trackedUrls
}

internal fun hasTrackingMailImages(html: String): Boolean = trackingMailImageUrls(html).isNotEmpty()

internal fun hasRemoteMailImages(html: String): Boolean = IMAGE_ATTRIBUTE.findAll(html).any { attribute ->
    attribute.groupValues.drop(1)
        .firstOrNull(String::isNotBlank)
        .orEmpty()
        .let(REMOTE_URL::findAll)
        .any { canonicalRemoteImageKey(it.value) != null }
}

internal fun shouldBlockRemoteMailResource(
    url: String,
    allowTrackingImages: Boolean,
    trackingUrls: Set<String>,
    allowRemoteImages: Boolean = true,
): Boolean {
    val key = canonicalRemoteImageKey(url) ?: return false
    if (!allowRemoteImages) return true
    return !allowTrackingImages && key in trackingUrls
}

private fun looksLikeTrackerUrl(key: String): Boolean {
    val uri = URI("https://$key")
    val pathAndQuery = (uri.path.orEmpty() + uri.rawQuery?.let { "?$it" }.orEmpty())
    return TRACKER_URL.containsMatchIn(pathAndQuery) || TRACKER_QUERY.containsMatchIn(pathAndQuery)
}

private fun canonicalRemoteImageKey(rawUrl: String): String? {
    val url = rawUrl.trim().replace("&amp;", "&").trimEnd(')', ',', ';')
    val absoluteUrl = if (url.startsWith("//")) "https:$url" else url
    return try {
        val uri = URI(absoluteUrl)
        if (uri.scheme?.lowercase(Locale.ROOT) !in setOf("http", "https") || uri.host.isNullOrBlank()) {
            null
        } else {
            buildString {
                append(uri.host.lowercase(Locale.ROOT))
                uri.rawPath?.let(::append)
                uri.rawQuery?.let { append('?').append(it) }
            }
        }
    } catch (_: URISyntaxException) {
        null
    }
}

internal fun mailTextZoomPercent(textSizeSp: Int): Int = (textSizeSp * 100f / 16f).roundToInt()

internal fun isExternalBrowserLink(url: String): Boolean {
    val uri = try {
        URI(url)
    } catch (_: URISyntaxException) {
        return false
    }
    return uri.scheme?.lowercase(Locale.ROOT) in setOf("http", "https") && !uri.host.isNullOrBlank()
}

internal fun sanitizeMailHtml(html: String): String {
    val withoutCssPrologue = LEADING_CSS_PROLOGUE.replace(html, "")
    val withoutActiveElements = ACTIVE_ELEMENT.replace(withoutCssPrologue, "")
    val withoutNavigationTriggers = SINGLE_ACTIVE_ELEMENT.replace(withoutActiveElements, "")
        .replace(META_REFRESH, "")
        .replace(EVENT_HANDLER, "")
        .replace(Regex("(?i)javascript\\s*:"), "")
    val contentSecurityPolicy =
        "<meta http-equiv=\"Content-Security-Policy\" " +
            "content=\"default-src 'none'; img-src data: http: https:; " +
            "style-src 'unsafe-inline' data:; font-src data:; form-action 'none'\">"
    val securityHeadContent = contentSecurityPolicy +
        "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
    val layoutStyles = "<style>$MAIL_LAYOUT_STYLES</style>"
    val head = HTML_HEAD_OPEN.find(withoutNavigationTriggers)
    if (head != null) {
        val withSecurityHead = withoutNavigationTriggers.replaceRange(
            head.range.last + 1,
            head.range.last + 1,
            securityHeadContent,
        )
        val headClose = HTML_HEAD_CLOSE.find(withSecurityHead)
        return if (headClose == null) {
            "$withSecurityHead$layoutStyles"
        } else {
            withSecurityHead.replaceRange(headClose.range.first, headClose.range.first, layoutStyles)
        }
    }
    val doctype = HTML_DOCTYPE.find(withoutNavigationTriggers)
    val withSecurityHead = if (doctype != null) {
        withoutNavigationTriggers.replaceRange(
            doctype.range.last + 1,
            doctype.range.last + 1,
            securityHeadContent,
        )
    } else {
        "$securityHeadContent$withoutNavigationTriggers"
    }
    val bodyClose = HTML_BODY_CLOSE.find(withSecurityHead)
    return if (bodyClose == null) "$withSecurityHead$layoutStyles"
    else withSecurityHead.replaceRange(bodyClose.range.first, bodyClose.range.first, layoutStyles)
}

@Composable
internal fun HtmlMailBody(
    html: String,
    allowTrackingImages: Boolean,
    modifier: Modifier = Modifier,
    textSizeSp: Int = 16,
    allowRemoteImages: Boolean = true,
    securitySettings: SecuritySettings = SecuritySettings(),
) {
    val appContext = LocalContext.current
    val safeHtml = remember(html) { sanitizeMailHtml(html) }
    val trackingUrls = remember(html) { trackingMailImageUrls(html) }
    val allowTrackingImagesState = rememberUpdatedState(allowTrackingImages)
    val trackingUrlsState = rememberUpdatedState(trackingUrls)
    val allowRemoteImagesState = rememberUpdatedState(allowRemoteImages)
    val securitySettingsState = rememberUpdatedState(securitySettings)
    var pendingExternalUrl by remember { mutableStateOf<String?>(null) }
    AndroidView(
        modifier = modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(Color.WHITE)
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.blockNetworkLoads = false
                settings.useWideViewPort = false
                settings.loadWithOverviewMode = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    settings.forceDark = WebSettings.FORCE_DARK_OFF
                }
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                settings.setSupportMultipleWindows(false)
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(
                        view: WebView,
                        request: WebResourceRequest,
                    ): Boolean {
                        val url = request.url.toString()
                        if (request.isForMainFrame && isExternalBrowserLink(url)) {
                            val policy = securitySettingsState.value
                            val safeUrl = runCatching { sanitizeMailLink(url, policy.stripTrackingParams) }.getOrNull()
                            if (safeUrl != null) {
                                val warnings = mailLinkWarnings(safeUrl)
                                if (policy.confirmExternalLinks ||
                                    (policy.warnNonHttpsLinks && warnings.insecureHttp) ||
                                    (policy.warnPunycodeLinks && warnings.punycodeHost)
                                ) {
                                    pendingExternalUrl = safeUrl
                                } else {
                                    openMailLinkInBrowser(context, safeUrl)
                                }
                            }
                        }
                        return true
                    }

                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest,
                    ): WebResourceResponse? = if (
                        shouldBlockRemoteMailResource(
                            request.url.toString(),
                            allowTrackingImagesState.value,
                            trackingUrlsState.value,
                            allowRemoteImagesState.value,
                        )
                    ) {
                        blockedResource()
                    } else {
                        null
                    }
                }
            }
        },
        update = { webView ->
            webView.settings.textZoom = mailTextZoomPercent(textSizeSp)
            val loadKey = Triple(safeHtml, allowTrackingImages, allowRemoteImages)
            if (webView.tag != loadKey) {
                webView.tag = loadKey
                webView.loadDataWithBaseURL(null, safeHtml, "text/html", "UTF-8", null)
            }
        },
        onRelease = WebView::destroy,
    )
    pendingExternalUrl?.let { url ->
        val warnings = mailLinkWarnings(url)
        AlertDialog(
            onDismissRequest = { pendingExternalUrl = null },
            title = { Text(stringResource(R.string.external_link_confirm)) },
            text = {
                Column {
                    Text(url)
                    if (warnings.insecureHttp) Text(stringResource(R.string.external_link_insecure))
                    if (warnings.punycodeHost) Text(stringResource(R.string.external_link_punycode))
                }
            },
            confirmButton = {
                TextButton(onClick = { pendingExternalUrl = null; openMailLinkInBrowser(appContext, url) }) {
                    Text(stringResource(R.string.common_open))
                }
            },
            dismissButton = { TextButton(onClick = { pendingExternalUrl = null }) { Text(stringResource(R.string.account_cancel)) } },
        )
    }
}

private fun openMailLinkInBrowser(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, context.getString(R.string.html_no_browser), Toast.LENGTH_SHORT).show()
    } catch (_: SecurityException) {
        Toast.makeText(context, context.getString(R.string.html_no_permission), Toast.LENGTH_SHORT).show()
    }
}

private fun blockedResource() = WebResourceResponse(
    "text/plain",
    "UTF-8",
    403,
    "Blocked",
    emptyMap(),
    ByteArrayInputStream(ByteArray(0)),
)
