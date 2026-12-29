package top.shotaro.keel.data.dav

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.DavServiceType

class DavClientTest {
    @Test
    fun discoversPrincipalAndHomeSetUrlsFromProperties() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:response>
                <d:href>/dav/</d:href>
                <d:propstat><d:prop>
                  <d:current-user-principal><d:href>/principals/alice/</d:href></d:current-user-principal>
                  <c:calendar-home-set><d:href>/calendars/alice/</d:href></c:calendar-home-set>
                </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat>
              </d:response>
            </d:multistatus>""".trimIndent().toByteArray()

        val resource = DavClient().parseResponses(xml, "https://dav.example/dav/").single()

        assertEquals("https://dav.example/principals/alice/", resource.currentUserPrincipal)
        assertEquals("https://dav.example/calendars/alice/", resource.calendarHomeSet)
    }

    @Test
    fun acceptsOnlyTheConfiguredHttpsOrigin() {
        assertTrue(hasSameDavOrigin("https://dav.example/principals/alice", "https://dav.example/dav"))
        assertFalse(hasSameDavOrigin("https://other.example/principals/alice", "https://dav.example/dav"))
        assertFalse(hasSameDavOrigin("http://dav.example/principals/alice", "https://dav.example/dav"))
        assertFalse(hasSameDavOrigin("https://user@dav.example/principals/alice", "https://dav.example/dav"))
    }

    @Test
    fun supportsCalDavMethodsAndBasicAuthentication() {
        listOf("PROPFIND", "PROPPATCH", "REPORT").forEach { method ->
            val request = buildDavRequest(
                url = "https://dav.example/dav/",
                user = "alice",
                password = "secret",
                method = method,
                body = "<d:propfind xmlns:d=\"DAV:\"/>",
                headers = mapOf("Depth" to "0"),
            )

            assertEquals(method, request.method)
            assertEquals("Basic YWxpY2U6c2VjcmV0", request.header("Authorization"))
            assertEquals("0", request.header("Depth"))
        }
    }

    @Test
    fun ignoresFailedPropstatsInMultiStatusResponses() {
        val xml = """<?xml version="1.0"?>
            <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:response>
                <d:href>/calendars/alice/work/</d:href>
                <d:propstat>
                  <d:prop><d:displayname>failed name</d:displayname></d:prop>
                  <d:status>HTTP/1.1 404 Not Found</d:status>
                </d:propstat>
                <d:propstat>
                  <d:prop>
                    <d:displayname>Work</d:displayname>
                    <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                  </d:prop>
                  <d:status>HTTP/1.1 200 OK</d:status>
                </d:propstat>
              </d:response>
              <d:response>
                <d:href>/calendars/alice/denied/</d:href>
                <d:status>HTTP/1.1 403 Forbidden</d:status>
              </d:response>
            </d:multistatus>""".trimIndent().toByteArray()

        val resource = DavClient().parseResponses(xml, "https://dav.example/").single()

        assertEquals("Work", resource.displayName)
        assertTrue(resource.isCalendar)
    }

    @Test
    fun reportsInvalidMultiStatusXmlAsXmlFailure() {
        org.junit.Assert.assertThrows(DavXmlException::class.java) {
            DavClient().parseResponses("<not-xml".toByteArray(), "https://dav.example/")
        }
    }

    @Test
    fun recordsMalformedResponsePreviewInTemporaryDiagnostics() {
        val client = DavClient()
        org.junit.Assert.assertThrows(DavXmlException::class.java) {
            client.parseResponses("<not-xml".toByteArray(), "https://dav.example/")
        }

        val diagnostic = client.diagnosticLogs.value.single()
        assertTrue(diagnostic.contains("XML解析失敗"))
        assertTrue(diagnostic.contains("<not-xml"))
        client.clearDiagnosticLogs()
        assertTrue(client.diagnosticLogs.value.isEmpty())
    }

    @Test
    fun blocksExternalXmlEntitiesWithoutApacheSpecificParserFeatures() {
        val xml = """<!DOCTYPE d:multistatus [<!ENTITY x SYSTEM "file:///etc/passwd">]>
            <d:multistatus xmlns:d="DAV:"><d:response><d:href>/resource</d:href>
            <d:propstat><d:prop><d:displayname>&x;</d:displayname></d:prop>
            <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>""".toByteArray()

        val resources = runCatching { DavClient().parseResponses(xml, "https://dav.example/") }
            .getOrDefault(emptyList())

        assertTrue(resources.none { it.displayName.contains("root:") })
    }

    @Test
    fun discoversCalDavFromConfiguredUrlAndOnlyRequestsCalendarProperties() {
        assertPurelymailDiscovery(DavServiceType.CALDAV, "calendar-home-set", "/calendars/alice/")
    }

    @Test
    fun discoversPurelymailCardDavSeparatelyFromOriginRoot() {
        assertPurelymailDiscovery(DavServiceType.CARDDAV, "addressbook-home-set", "/addressbooks/alice/")
    }

    @Test
    fun fallsBackToWellKnownWhenConfiguredDavPathReturnsNotFound() {
        assertPurelymailDiscovery(
            DavServiceType.CALDAV,
            "calendar-home-set",
            "/calendars/alice/",
            configuredUrlNotFound = true,
        )
    }

    @Test
    fun fallsBackToOriginRootWhenConfiguredAndWellKnownUrlsReturnNotFound() {
        assertPurelymailDiscovery(
            DavServiceType.CALDAV,
            "calendar-home-set",
            "/calendars/alice/",
            configuredUrlNotFound = true,
            wellKnownNotFound = true,
        )
    }

    @Test
    fun reportsHttpNotFoundWhenEveryStandardDiscoveryUrlReturnsNotFound() {
        val requests = mutableListOf<Request>()
        val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(404)
                .message("Not Found")
                .body("".toResponseBody("application/xml".toMediaType()))
                .build()
        }.build()
        val davClient = DavClient(httpClient = httpClient)

        val exception = org.junit.Assert.assertThrows(DavHttpException::class.java) {
            runBlocking {
                davClient.synchronize(
                    DavAccountSettings(
                        id = "purelymail",
                        displayName = "Purelymail",
                        serverUrl = "https://purelymail.com/webdav/1904231/caldav/svg",
                        username = "alice",
                        serviceType = DavServiceType.CALDAV,
                    ),
                    "app-password",
                )
            }
        }

        assertEquals(404, exception.statusCode)
        assertEquals(
            listOf(
                "https://purelymail.com/webdav/1904231/caldav/svg",
                "https://purelymail.com/.well-known/caldav",
                "https://purelymail.com/",
            ),
            requests.map { it.url.toString() },
        )
        assertTrue(davClient.diagnosticLogs.value.count { it.contains("HTTP 404") } >= 3)
    }

    @Test
    fun usesCalendarHomeSetReturnedByConfiguredPrincipalUrl() {
        val requests = mutableListOf<Request>()
        val configuredUrl = "https://purelymail.com/webdav/1904231/caldav/svg"
        val homeUrl = "https://purelymail.com/calendars/alice/"
        val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val xml = when (request.url.encodedPath) {
                "/webdav/1904231/caldav/svg" -> """
                    <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                      <d:response><d:href>/webdav/1904231/caldav/svg</d:href><d:propstat><d:prop>
                        <c:calendar-home-set><d:href>/calendars/alice/</d:href></c:calendar-home-set>
                      </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                    </d:multistatus>
                """.trimIndent()
                "/calendars/alice/" -> """
                    <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                      <d:response><d:href>/calendars/alice/primary/</d:href><d:propstat><d:prop>
                        <d:displayname>Primary</d:displayname><d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                      </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                    </d:multistatus>
                """.trimIndent()
                else -> "<d:multistatus xmlns:d=\"DAV:\"/>"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(207)
                .message("Multi-Status")
                .body(xml.toResponseBody("application/xml".toMediaType()))
                .build()
        }.build()

        val result = runBlocking {
            DavClient(httpClient = httpClient).synchronize(
                DavAccountSettings("purelymail", "Purelymail", configuredUrl, "alice", DavServiceType.CALDAV),
                "app-password",
            )
        }

        assertEquals(1, result.calendars.size)
        assertEquals(
            listOf(configuredUrl, homeUrl, "${homeUrl}primary/"),
            requests.map { it.url.toString() },
        )
    }

    @Test
    fun usesConfiguredMacPrincipalAndAcceptsCalendarWithoutComponentSet() {
        val requests = mutableListOf<Request>()
        val principalUrl = "https://purelymail.com/webdav/user/principal-token"
        val homeUrl = "https://purelymail.com/webdav/user/calendars/"
        val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val xml = if (request.url.toString() == principalUrl) {
                """<d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                    <d:response><d:href>$principalUrl</d:href><d:propstat><d:prop>
                    <c:calendar-home-set><d:href>$homeUrl</d:href></c:calendar-home-set>
                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>""".trimIndent()
            } else if (request.url.toString() == homeUrl) {
                """<d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                    <d:response><d:href>${homeUrl}primary/</d:href><d:propstat><d:prop>
                    <d:displayname>Primary</d:displayname>
                    <d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>""".trimIndent()
            } else {
                """<d:multistatus xmlns:d="DAV:"/>"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(207)
                .message("Multi-Status").body(xml.toResponseBody("application/xml".toMediaType())).build()
        }.build()

        val result = runBlocking {
            DavClient(httpClient = httpClient).synchronize(
                DavAccountSettings(
                    "purelymail", "Purelymail", "https://purelymail.com", "user@example.com",
                    DavServiceType.CALDAV, principalUrl = principalUrl,
                ),
                "app-password",
            )
        }

        assertEquals(listOf(principalUrl, homeUrl, "${homeUrl}primary/"), requests.map { it.url.toString() })
        assertEquals(1, result.calendars.size)
        assertEquals("Primary", result.calendars.single().displayName)
    }

    @Test
    fun usesConfiguredCollectionAsCalendarHomeSet() {
        val requests = mutableListOf<Request>()
        val configuredUrl = "https://purelymail.com/webdav/1904231/caldav/svg"
        val httpClient = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val xml = if (request.header("Depth") == "1") {
                """
                    <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
                      <d:response><d:href>/webdav/1904231/caldav/svg/primary/</d:href><d:propstat><d:prop>
                        <d:displayname>Primary</d:displayname><d:resourcetype><d:collection/><c:calendar/></d:resourcetype>
                      </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                    </d:multistatus>
                """.trimIndent()
            } else {
                """
                    <d:multistatus xmlns:d="DAV:"><d:response><d:href>/webdav/1904231/caldav/svg</d:href>
                      <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop>
                      <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>
                """.trimIndent()
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(207)
                .message("Multi-Status")
                .body(xml.toResponseBody("application/xml".toMediaType()))
                .build()
        }.build()

        val result = runBlocking {
            DavClient(httpClient = httpClient).synchronize(
                DavAccountSettings("purelymail", "Purelymail", configuredUrl, "alice", DavServiceType.CALDAV),
                "app-password",
            )
        }

        assertEquals(1, result.calendars.size)
        assertEquals(listOf("PROPFIND", "PROPFIND", "REPORT"), requests.map { it.method })
        assertEquals("0", requests[0].header("Depth"))
        assertEquals("1", requests[1].header("Depth"))
        assertEquals("https://purelymail.com/webdav/1904231/caldav/svg/primary/", result.calendars.single().calendarUrl)
    }

    private fun assertPurelymailDiscovery(
        serviceType: DavServiceType,
        expectedHomeProperty: String,
        expectedHomePath: String,
        configuredUrlNotFound: Boolean = false,
        wellKnownNotFound: Boolean = false,
    ) {
        val requests = mutableListOf<Request>()
        val collectionType = if (serviceType == DavServiceType.CALDAV) "<c:calendar/>" else "<card:addressbook/>"
        val configuredPath = "/webdav/1904231/caldav/svg"
        val wellKnownPath = if (serviceType == DavServiceType.CALDAV) "/.well-known/caldav" else "/.well-known/carddav"
        val rootXml = """
            <d:multistatus xmlns:d="DAV:"><d:response><d:href>/</d:href><d:propstat><d:prop>
            <d:current-user-principal><d:href>/principals/alice/</d:href></d:current-user-principal>
            </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val xml = when (request.url.encodedPath) {
                configuredPath -> if (configuredUrlNotFound) "<d:multistatus xmlns:d=\"DAV:\"/>" else rootXml
                wellKnownPath -> if (wellKnownNotFound) "<d:multistatus xmlns:d=\"DAV:\"/>" else rootXml
                "/" -> rootXml
                "/principals/alice/" -> """
                    <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"
                      xmlns:card="urn:ietf:params:xml:ns:carddav"><d:response><d:href>/principals/alice/</d:href>
                    <d:propstat><d:prop><c:calendar-home-set><d:href>/calendars/alice/</d:href></c:calendar-home-set>
                    <card:addressbook-home-set><d:href>/addressbooks/alice/</d:href></card:addressbook-home-set>
                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>
                """.trimIndent()
                expectedHomePath -> """
                    <d:multistatus xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav"
                      xmlns:card="urn:ietf:params:xml:ns:carddav"><d:response><d:href>$expectedHomePath</d:href>
                    <d:propstat><d:prop><d:resourcetype><d:collection/></d:resourcetype></d:prop>
                    <d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response>
                    <d:response><d:href>${expectedHomePath}primary/</d:href><d:propstat><d:prop>
                    <d:displayname>Primary</d:displayname><d:resourcetype><d:collection/>$collectionType</d:resourcetype>
                    </d:prop><d:status>HTTP/1.1 200 OK</d:status></d:propstat></d:response></d:multistatus>
                """.trimIndent()
                else -> "<d:multistatus xmlns:d=\"DAV:\"/>"
            }
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(
                    if ((configuredUrlNotFound && request.url.encodedPath == configuredPath) ||
                        (wellKnownNotFound && request.url.encodedPath == wellKnownPath)
                    ) 404 else 207,
                )
                .message(
                    if ((configuredUrlNotFound && request.url.encodedPath == configuredPath) ||
                        (wellKnownNotFound && request.url.encodedPath == wellKnownPath)
                    ) "Not Found" else "Multi-Status",
                )
                .body(xml.toResponseBody("application/xml".toMediaType()))
                .build()
        }.build()

        val result = runBlocking {
            DavClient(httpClient = client).synchronize(
                DavAccountSettings(
                    id = "purelymail",
                    displayName = "Purelymail",
                    serverUrl = "https://purelymail.com/webdav/1904231/caldav/svg",
                    username = "alice",
                    serviceType = serviceType,
                ),
                "app-password",
            )
        }

        assertEquals(if (serviceType == DavServiceType.CALDAV) 1 else 0, result.calendars.size)
        val discoveryRequests = 3 + (if (configuredUrlNotFound) 1 else 0) + (if (wellKnownNotFound) 1 else 0)
        assertEquals(List(discoveryRequests) { "PROPFIND" } + "REPORT", requests.map { it.method })
        val expectedUrls = buildList {
            add("https://purelymail.com$configuredPath")
            if (configuredUrlNotFound) add("https://purelymail.com$wellKnownPath")
            if (wellKnownNotFound) add("https://purelymail.com/")
            add("https://purelymail.com/principals/alice/")
            add("https://purelymail.com$expectedHomePath")
        }
        assertEquals(
            expectedUrls,
            requests.take(discoveryRequests).map { it.url.toString() },
        )
        assertEquals(
            List(discoveryRequests - 1) { "0" } + "1",
            requests.take(discoveryRequests).map { it.header("Depth") },
        )
        assertEquals("https://purelymail.com${expectedHomePath}primary/", requests.last().url.toString())
        assertTrue(requests.all { it.header("Authorization") == "Basic YWxpY2U6YXBwLXBhc3N3b3Jk" })
        val discoveryBody = requests[0].body!!.let { body ->
            okio.Buffer().also(body::writeTo).readUtf8()
        }
        val principalRequestIndex = 1 + (if (configuredUrlNotFound) 1 else 0) + (if (wellKnownNotFound) 1 else 0)
        val principalBody = requests[principalRequestIndex].body!!.let { body ->
            okio.Buffer().also(body::writeTo).readUtf8()
        }
        assertTrue(discoveryBody.contains(expectedHomeProperty))
        assertFalse(discoveryBody.contains(if (expectedHomeProperty == "calendar-home-set") "addressbook-home-set" else "calendar-home-set"))
        assertTrue(principalBody.contains(expectedHomeProperty))
        assertFalse(principalBody.contains(if (expectedHomeProperty == "calendar-home-set") "addressbook-home-set" else "calendar-home-set"))
    }
}