package top.shotaro.keel.feature.inbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HtmlMailContentPolicyTest {
    @Test
    fun detectsTrackingPixelsButNotOrdinaryRemoteImages() {
        val trackingHtml = """<img src="https://tracker.example/pixel.gif">"""
        val normalHtml = """<img src="https://images.example/photo.jpg" width="640" height="480">"""

        assertTrue(hasTrackingMailImages(trackingHtml))
        assertTrue(hasTrackingMailImages("""<td style="background:url(//tracker.example/open.gif)">"""))
        assertFalse(hasTrackingMailImages(normalHtml))
        assertFalse(hasTrackingMailImages("""<img src="data:image/png;base64,abc">"""))
    }

    @Test
    fun blocksOnlyDetectedTrackingImagesUntilConsent() {
        val trackingUrls = trackingMailImageUrls(
            """<img src="https://tracker.example/pixel.gif">""",
        )

        assertTrue(
            shouldBlockRemoteMailResource(
                "https://tracker.example/pixel.gif",
                allowTrackingImages = false,
                trackingUrls = trackingUrls,
            ),
        )
        assertFalse(
            shouldBlockRemoteMailResource(
                "https://tracker.example/pixel.gif",
                allowTrackingImages = true,
                trackingUrls = trackingUrls,
            ),
        )
        assertFalse(
            shouldBlockRemoteMailResource(
                "https://images.example/photo.jpg",
                allowTrackingImages = false,
                trackingUrls = trackingUrls,
            ),
        )
        assertTrue(
            shouldBlockRemoteMailResource(
                "https://images.example/photo.jpg",
                allowTrackingImages = false,
                trackingUrls = trackingUrls,
                allowRemoteImages = false,
            ),
        )
        assertTrue(hasRemoteMailImages("<img src=\"https://images.example/photo.jpg\">"))
        assertFalse(
            shouldBlockRemoteMailResource(
                "data:image/png;base64,abc",
                allowTrackingImages = false,
                trackingUrls = trackingUrls,
            ),
        )
    }

    @Test
    fun detectsTinyImageAsTrackingPixel() {
        assertTrue(
            hasTrackingMailImages(
                """<img src="https://mail.example/assets/collect.gif" width="1" height="1">""",
            ),
        )
    }

    @Test
    fun scalesHtmlMailTextFromTheConfiguredBodySize() {
        assertEquals(100, mailTextZoomPercent(16))
        assertEquals(125, mailTextZoomPercent(20))
        assertEquals(88, mailTextZoomPercent(14))
    }

    @Test
    fun onlyHttpAndHttpsLinksCanOpenOutsideTheMailWebView() {
        assertTrue(isExternalBrowserLink("https://example.com/message?id=1"))
        assertTrue(isExternalBrowserLink("http://example.com"))
        assertFalse(isExternalBrowserLink("javascript:alert(1)"))
        assertFalse(isExternalBrowserLink("file:///etc/passwd"))
        assertFalse(isExternalBrowserLink("https:///missing-host"))
        assertFalse(isExternalBrowserLink("not a url"))
    }

    @Test
    fun removesActiveContentAndAddsRestrictiveContentPolicy() {
        val sanitized = sanitizeMailHtml(
            """<script>track()</script><iframe src="https://tracker.example"></iframe>""" +
                """<img src="https://tracker.example/pixel" onload="track()">""",
        )

        assertFalse(sanitized.contains("track()"))
        assertFalse(sanitized.contains("<iframe"))
        assertFalse(sanitized.contains("onload"))
        assertTrue(sanitized.contains("Content-Security-Policy"))
        assertTrue(sanitized.contains("<img"))
    }

    @Test
    fun removesUnclosedOrSelfClosingActiveElements() {
        val sanitized = sanitizeMailHtml(
            """<p>Hello</p><script src="https://evil.example/a.js"><iframe src="https://evil.example"/>""",
        )

        assertTrue(sanitized.contains("<p>Hello</p>"))
        assertFalse(sanitized.contains("<script", ignoreCase = true))
        assertFalse(sanitized.contains("<iframe", ignoreCase = true))
    }

    @Test
    fun removesBareCssPrologueAndKeepsTheHtmlMessageBody() {
        val sanitized = sanitizeMailHtml(
            """body { color: black; } #content { margin: 0; }<div>Visible message</div>""",
        )

        assertFalse(sanitized.contains("color: black"))
        assertTrue(sanitized.contains("<div>Visible message</div>"))
    }

    @Test
    fun addsResponsiveSizingAndLightBackgroundForHtmlMail() {
        val sanitized = sanitizeMailHtml(
            "<html><head><style>body{white-space:nowrap}</style></head>" +
                "<body><img src=\"photo.png\"></body></html>",
        )

        assertTrue(sanitized.contains("name=\"viewport\""))
        assertTrue(sanitized.contains("max-width:100%"))
        assertTrue(sanitized.contains("background:#fff"))
        assertTrue(sanitized.indexOf("white-space:nowrap") < sanitized.indexOf("white-space:normal!important"))
        assertTrue(sanitized.contains("overflow-wrap:anywhere!important"))
        assertTrue(sanitized.contains("word-break:break-word!important"))
    }
}
