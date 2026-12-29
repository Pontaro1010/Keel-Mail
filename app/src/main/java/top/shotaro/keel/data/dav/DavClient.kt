package top.shotaro.keel.data.dav

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import top.shotaro.keel.data.local.StoredDavCalendar
import top.shotaro.keel.data.local.StoredDavContact
import top.shotaro.keel.data.local.StoredDavEvent
import top.shotaro.keel.data.preferences.DavAccountSettings
import top.shotaro.keel.data.preferences.DavServiceType
import top.shotaro.keel.data.preferences.validate
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.parsers.ParserConfigurationException
import org.xml.sax.SAXException

/**
 * Small RFC 4918/4791/6352 client. Uses HTTPS only, bounded responses, and a namespace-aware,
 * external-entity-disabled XML parser. Credentials are sent only to the configured HTTPS host.
 */
class DavClient(
    connectTimeoutMillis: Int = 15_000,
    readTimeoutMillis: Int = 30_000,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(connectTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
        .readTimeout(readTimeoutMillis.toLong(), TimeUnit.MILLISECONDS)
        .followRedirects(false)
        .followSslRedirects(false)
        .build(),
) {
    private val _diagnosticLogs = MutableStateFlow<List<String>>(emptyList())
    val diagnosticLogs = _diagnosticLogs.asStateFlow()

    fun clearDiagnosticLogs() {
        _diagnosticLogs.value = emptyList()
    }

    suspend fun synchronize(
        account: DavAccountSettings,
        password: String,
    ): DavSyncResult = withContext(Dispatchers.IO) {
        account.validate()
        require(password.isNotEmpty()) { "DAVパスワードが空です。" }
        recordDiagnostic("${account.serviceType}同期を開始")
        val root = davOriginRoot(account.serverUrl)
        val configuredUrl = account.serverUrl.trimEnd('/')
        val calendarResources = if (account.serviceType == DavServiceType.CARDDAV) {
            null
        } else {
            discoverCalendarCollections(
                root,
                configuredUrl,
                account.principalUrl?.trim()?.takeIf(String::isNotEmpty),
                account.username,
                password,
                wellKnownPath = "caldav",
                required = account.serviceType == DavServiceType.CALDAV,
            )
        }
        val addressBookResources = if (account.serviceType == DavServiceType.CALDAV) {
            null
        } else {
            discoverAddressBookCollections(
                root,
                configuredUrl,
                account.username,
                password,
                wellKnownPath = "carddav",
                required = account.serviceType == DavServiceType.CARDDAV,
            )
        }
        val calendars = (calendarResources ?: emptyList()).map {
            StoredDavCalendar(account.id, it.href, it.displayName.ifBlank { it.href.substringAfterLast('/') })
        }
        val enabledCalendars = calendars
        val enabledBooks = addressBookResources ?: emptyList()
        val events = enabledCalendars.flatMap { calendar ->
            queryCalendar(calendar.calendarUrl, account, password)
        }
        val contacts = enabledBooks.flatMap { book ->
            queryAddressBook(book.href, account, password)
        }
        recordDiagnostic("同期完了: カレンダー${enabledCalendars.size}件、予定${events.size}件、連絡先${contacts.size}件")
        DavSyncResult(enabledCalendars, events, contacts)
    }

    suspend fun updateEvent(
        account: DavAccountSettings,
        password: String,
        event: StoredDavEvent,
        title: String,
        location: String?,
        startEpochMillis: Long,
        endEpochMillis: Long,
        allDay: Boolean,
    ) = withContext(Dispatchers.IO) {
        account.validate()
        require(event.accountId == account.id) { "予定とDAVアカウントが一致しません。" }
        requireSameDavOrigin(event.eventUrl, account.serverUrl)
        require(endEpochMillis > startEpochMillis) { "終了時刻は開始時刻より後にしてください。" }
        val updatedCalendarData = replaceIcalEvent(
            input = event.icalData,
            uid = event.uid,
            title = title,
            location = location,
            startEpochMillis = startEpochMillis,
            endEpochMillis = endEpochMillis,
            allDay = allDay,
        )
        val headers = event.etag?.let { mapOf("If-Match" to it) }.orEmpty()
        request(
            event.eventUrl,
            account.username,
            password,
            "PUT",
            updatedCalendarData,
            headers,
            allowEmptyResponse = true,
            contentType = "text/calendar; charset=utf-8",
        )
    }

    suspend fun createEvent(
        account: DavAccountSettings,
        password: String,
        calendar: StoredDavCalendar,
        uid: String,
        title: String,
        location: String?,
        startEpochMillis: Long,
        endEpochMillis: Long,
        allDay: Boolean,
    ) = withContext(Dispatchers.IO) {
        account.validate()
        require(calendar.accountId == account.id) { "カレンダーとDAVアカウントが一致しません。" }
        requireSameDavOrigin(calendar.calendarUrl, account.serverUrl)
        require(endEpochMillis > startEpochMillis) { "終了時刻は開始時刻より後にしてください。" }
        val resourceName = UUID.randomUUID().toString()
        val eventUrl = URI(calendar.calendarUrl.trimEnd('/') + "/").resolve("$resourceName.ics").toString()
        requireSameDavOrigin(eventUrl, account.serverUrl)
        request(
            eventUrl,
            account.username,
            password,
            "PUT",
            buildIcalEvent(uid, title, location, startEpochMillis, endEpochMillis, allDay),
            mapOf("If-None-Match" to "*"),
            allowEmptyResponse = true,
            contentType = "text/calendar; charset=utf-8",
        )
    }

    suspend fun deleteCalendar(account: DavAccountSettings, password: String, calendar: StoredDavCalendar) =
        withContext(Dispatchers.IO) {
            account.validate()
            require(calendar.accountId == account.id) { "カレンダーとDAVアカウントが一致しません。" }
            requireSameDavOrigin(calendar.calendarUrl, account.serverUrl)
            request(
                calendar.calendarUrl,
                account.username,
                password,
                "DELETE",
                "",
                emptyMap(),
                allowEmptyResponse = true,
            )
        }

    private fun discoverCalendarCollections(
        rootUrl: String,
        configuredUrl: String,
        principalUrl: String?,
        user: String,
        password: String,
        wellKnownPath: String,
        required: Boolean,
    ): List<Resource>? {
        val calendars = discoverCollections(
            rootUrl,
            configuredUrl,
            principalUrl,
            wellKnownPath,
            user,
            password,
            CALENDAR_DISCOVERY_PROPS,
            CALENDAR_PRINCIPAL_PROPS,
            Resource::calendarHomeSet,
            Resource::isCalendar,
            required,
        )
        if (calendars == null) {
            recordDiagnostic("CalDAV Calendar Home Setが見つかりませんでした")
            if (required) throw DavDiscoveryException("DAVサーバーからCalendar Home Setを取得できませんでした。")
        }
        return calendars
    }

    private fun discoverAddressBookCollections(
        rootUrl: String,
        configuredUrl: String,
        user: String,
        password: String,
        wellKnownPath: String,
        required: Boolean,
    ): List<Resource>? {
        val addressBooks = discoverCollections(
            rootUrl,
            configuredUrl,
            null,
            wellKnownPath,
            user,
            password,
            ADDRESSBOOK_DISCOVERY_PROPS,
            ADDRESSBOOK_PRINCIPAL_PROPS,
            Resource::addressBookHomeSet,
            Resource::isAddressBook,
            required,
        )
        if (addressBooks == null) {
            recordDiagnostic("CardDAV Address Book Home Setが見つかりませんでした")
            if (required) throw DavDiscoveryException("DAVサーバーからAddress Book Home Setを取得できませんでした。")
        }
        return addressBooks
    }

    private fun discoverCollections(
        rootUrl: String,
        configuredUrl: String,
        principalUrl: String?,
        wellKnownPath: String,
        user: String,
        password: String,
        discoveryProps: String,
        principalProps: String,
        homeSet: (Resource) -> String?,
        isServiceCollection: (Resource) -> Boolean,
        required: Boolean,
    ): List<Resource>? {
        principalUrl?.let { requireSameDavOrigin(it, rootUrl) }
        val candidates = listOfNotNull(
            principalUrl,
            configuredUrl,
            "$rootUrl/.well-known/$wellKnownPath",
            rootUrl,
        ).distinct()
        var lastNotFound: DavHttpException? = null
        for (candidate in candidates) {
            val resources = try {
                parseResponses(propfind(candidate, user, password, 0, discoveryProps), candidate)
            } catch (exception: DavHttpException) {
                if (exception.statusCode != HTTP_NOT_FOUND) throw exception
                lastNotFound = exception
                recordDiagnostic("${diagnosticEndpoint(candidate)} がHTTP 404のため、次のDAV検出先を試します")
                continue
            }
            val directCollections = resources.filter(isServiceCollection)
            if (directCollections.isNotEmpty()) return directCollections
            val directHomeSet = resources.firstNotNullOfOrNull(homeSet)
            if (directHomeSet != null) {
                return fetchCollections(directHomeSet, rootUrl, user, password, isServiceCollection)
            }
            if (candidate != rootUrl && resources.any(Resource::isCollection)) {
                val collections = fetchCollections(candidate, rootUrl, user, password, isServiceCollection)
                if (collections.isNotEmpty()) return collections
            }
            val principalUrl = resources.firstNotNullOfOrNull(Resource::currentUserPrincipal)
            if (principalUrl == null) {
                recordDiagnostic("${diagnosticEndpoint(candidate)} からPrincipal URLを取得できませんでした")
                continue
            }
            requireSameDavOrigin(principalUrl, rootUrl)
            val principalResources = try {
                parseResponses(propfind(principalUrl, user, password, 0, principalProps), principalUrl)
            } catch (exception: DavHttpException) {
                if (exception.statusCode != HTTP_NOT_FOUND) throw exception
                lastNotFound = exception
                recordDiagnostic("Principal ${diagnosticEndpoint(principalUrl)} がHTTP 404を返しました")
                continue
            }
            val principalHomeSet = principalResources.firstNotNullOfOrNull(homeSet)
            if (principalHomeSet != null) {
                return fetchCollections(principalHomeSet, rootUrl, user, password, isServiceCollection)
            }
            recordDiagnostic("Principal ${diagnosticEndpoint(principalUrl)} からサービス別Home Setを取得できませんでした")
        }
        if (lastNotFound != null) {
            if (required) throw lastNotFound
            return null
        }
        return null
    }

    private fun fetchCollections(
        homeUrl: String,
        rootUrl: String,
        user: String,
        password: String,
        isServiceCollection: (Resource) -> Boolean,
    ): List<Resource> {
        requireSameDavOrigin(homeUrl, rootUrl)
        return parseResponses(
            propfind(homeUrl, user, password, 1, COLLECTION_PROPS),
            homeUrl,
        ).filter(isServiceCollection)
    }


    private fun queryCalendar(
        calendarUrl: String,
        account: DavAccountSettings,
        password: String,
    ): List<StoredDavEvent> {
        requireSameDavOrigin(calendarUrl, account.serverUrl)
        val body = """<?xml version="1.0" encoding="utf-8"?>
            <c:calendar-query xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop><d:getetag/><c:calendar-data/></d:prop>
              <c:filter><c:comp-filter name="VCALENDAR"><c:comp-filter name="VEVENT"/></c:comp-filter></c:filter>
            </c:calendar-query>""".trimIndent()
        val responses = parseResponses(report(calendarUrl, account.username, password, body), calendarUrl)
        val events = responses.flatMap { resource ->
            resource.calendarData?.let { parseIcal(it, account.id, calendarUrl, resource.href, resource.etag) }
                .orEmpty()
        }
        recordDiagnostic(
            "CalDAV予定取得 ${diagnosticEndpoint(calendarUrl)}: responses=${responses.size}, " +
                "calendar-data=${responses.count { it.calendarData != null }}, VEVENT=${events.size}",
        )
        return events
    }

    private fun queryAddressBook(
        addressBookUrl: String,
        account: DavAccountSettings,
        password: String,
    ): List<StoredDavContact> {
        requireSameDavOrigin(addressBookUrl, account.serverUrl)
        val body = """<?xml version="1.0" encoding="utf-8"?>
            <card:addressbook-query xmlns:d="DAV:" xmlns:card="urn:ietf:params:xml:ns:carddav">
              <d:prop><d:getetag/><card:address-data/></d:prop>
              <card:filter/>
            </card:addressbook-query>""".trimIndent()
        return parseResponses(report(addressBookUrl, account.username, password, body), addressBookUrl)
            .mapNotNull { resource ->
                val vcard = resource.addressData ?: return@mapNotNull null
                val fields = parseVcard(vcard)
                val uid = fields["UID"] ?: resource.href
                StoredDavContact(
                    accountId = account.id,
                    addressBookUrl = addressBookUrl,
                    contactUrl = resource.href,
                    uid = uid,
                    displayName = fields["FN"] ?: fields["N"] ?: uid,
                    email = fields["EMAIL"].orEmpty(),
                    phone = fields["TEL"].orEmpty(),
                    organization = fields["ORG"].orEmpty(),
                    etag = resource.etag,
                )
            }
    }

    private fun parseIcal(
        input: String,
        accountId: String,
        calendarUrl: String,
        eventUrl: String,
        etag: String?,
    ): List<StoredDavEvent> {
        val lines = unfold(input).lineSequence().toList()
        val result = mutableListOf<StoredDavEvent>()
        var current: MutableMap<String, String>? = null
        for (line in lines) {
            when {
                line.equals("BEGIN:VEVENT", true) -> current = linkedMapOf()
                line.equals("END:VEVENT", true) -> {
                    val values = current
                    if (values != null) {
                        val start = parseIcalDate(values["DTSTART"])
                        val end = parseIcalDate(values["DTEND"]) ?: start?.plusSeconds(3600)
                        if (start != null && end != null) {
                            result += StoredDavEvent(
                                accountId = accountId,
                                calendarUrl = calendarUrl,
                                eventUrl = eventUrl,
                                uid = values["UID"].orEmpty(),
                                title = values["SUMMARY"].orEmpty(),
                                description = values["DESCRIPTION"].orEmpty(),
                                location = values["LOCATION"],
                                startEpochMillis = start.toEpochMilli(),
                                endEpochMillis = end.toEpochMilli(),
                                allDay = values["DTSTART;VALUE=DATE"] != null,
                                etag = etag,
                                icalData = input,
                            )
                        }
                    }
                    current = null
                }
                current != null -> {
                    val separator = line.indexOf(':')
                    if (separator > 0) {
                        val name = line.substring(0, separator).substringBefore(';').uppercase()
                        val value = unescapeIcalText(line.substring(separator + 1))
                        current.putIfAbsent(name, value)
                        if (name == "DTSTART" && line.substringBefore(':').contains("VALUE=DATE", true)) {
                            current["DTSTART;VALUE=DATE"] = value
                        }
                    }
                }
            }
        }
        return result
    }

    private fun parseIcalDate(value: String?): java.time.Instant? {
        if (value.isNullOrBlank()) return null
        return runCatching {
            when {
                value.matches(Regex("\\d{8}T\\d{6}Z")) ->
                    java.time.LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
                        .toInstant(java.time.ZoneOffset.UTC)
                value.matches(Regex("\\d{8}T\\d{6}")) ->
                    java.time.LocalDateTime.parse(value, DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss"))
                        .atZone(ZoneId.systemDefault()).toInstant()
                value.matches(Regex("\\d{8}")) ->
                    LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE).atStartOfDay(ZoneOffset.UTC).toInstant()
                else -> null
            }
        }.getOrNull()
    }

    private fun parseVcard(input: String): Map<String, String> =
        unfold(input).lineSequence().mapNotNull { line ->
            val separator = line.indexOf(':')
            if (separator <= 0) null else {
                val name = line.substring(0, separator).substringBefore(';').uppercase()
                name to line.substring(separator + 1).replace("\\,", ",").replace("\\n", "\n")
            }
        }.toMap()

    private fun unfold(input: String): String = input.replace("\r\n ", "").replace("\n ", "")

    private fun propfind(url: String, user: String, password: String, depth: Int, props: String): ByteArray =
        request(url, user, password, "PROPFIND", props, mapOf("Depth" to depth.toString()))

    private fun report(url: String, user: String, password: String, body: String): ByteArray =
        request(url, user, password, "REPORT", body, emptyMap())

    private fun request(
        url: String,
        user: String,
        password: String,
        method: String,
        body: String,
        headers: Map<String, String>,
        allowEmptyResponse: Boolean = false,
        contentType: String = "application/xml; charset=utf-8",
    ): ByteArray {
        val origin = URI(url)
        require(origin.scheme.equals("https", true) && !origin.host.isNullOrBlank()) {
            "DAV接続先はHTTPS URLにしてください。"
        }
        var currentUrl = origin.toString()
        repeat(MAX_REDIRECTS + 1) { redirectCount ->
            val current = URI(currentUrl)
            require(hasSameDavOrigin(current.toString(), origin.toString())) {
                "DAVサーバーが安全でない転送先を指定しました。"
            }
            val request = buildDavRequest(currentUrl, user, password, method, body, headers, contentType)
            recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} を送信")
            val response = try {
                httpClient.newCall(request).execute()
            } catch (exception: IOException) {
                LOGGER.log(Level.WARNING, "DAV communication failure", exception)
                recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} 通信失敗: ${exception.message.orEmpty()}")
                throw DavCommunicationException("DAVサーバーとの通信に失敗しました。", exception)
            }
            response.use {
                val status = it.code
                val contentType = it.header("Content-Type") ?: "不明"
                if (status == HTTP_UNAUTHORIZED) {
                    LOGGER.warning("DAV authentication failed (HTTP $status)")
                    recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} HTTP $status (認証エラー)")
                    throw DavAuthenticationException("DAV認証に失敗しました。ユーザー名とパスワードを確認してください。")
                }
                if (status == HTTP_FORBIDDEN) {
                    LOGGER.warning("DAV permission denied (HTTP $status)")
                    recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} HTTP $status (DAV権限エラー)")
                    throw DavPermissionException("DAV権限がありません。アプリパスワードのDAV権限を確認してください。")
                }
                if (status in REDIRECT_STATUSES) {
                    if (redirectCount == MAX_REDIRECTS) throw DavCommunicationException("DAV転送回数が上限を超えました。")
                    val location = it.header("Location")
                        ?: throw DavCommunicationException("DAV転送先がありません。")
                    currentUrl = current.resolve(location).toString()
                    recordDiagnostic("$method HTTP $status 転送先: ${diagnosticEndpoint(currentUrl)}")
                    return@repeat
                }
                if (status !in 200..299) {
                    LOGGER.warning("DAV server returned HTTP $status")
                    recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} HTTP $status ($contentType)")
                    throw DavHttpException(status)
                }
                val responseBody = it.body ?: run {
                    if (allowEmptyResponse) return ByteArray(0)
                    recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} HTTP $status: 応答本文なし")
                    throw DavXmlException("DAVサーバーのXML応答が空です。")
                }
                val source = responseBody.source()
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                var total = 0
                try {
                    while (true) {
                        val read = source.read(buffer, 0, buffer.size)
                        if (read < 0) break
                        total += read
                        if (total > MAX_RESPONSE_BYTES) throw DavCommunicationException("DAV応答が大きすぎます。")
                        output.write(buffer, 0, read)
                    }
                } catch (exception: DavSyncException) {
                    throw exception
                } catch (exception: IOException) {
                    LOGGER.log(Level.WARNING, "DAV response read failed", exception)
                    recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} 応答読み込み失敗: ${exception.message.orEmpty()}")
                    throw DavCommunicationException("DAVサーバーとの通信に失敗しました。", exception)
                }
                val bytes = output.toByteArray()
                recordDiagnostic("$method ${diagnosticEndpoint(currentUrl)} HTTP $status ($contentType, ${bytes.size} bytes)")
                return bytes
            }
        }
        throw DavCommunicationException("DAV転送先を解決できませんでした。")
    }

    internal fun parseResponses(xml: ByteArray, baseUrl: String): List<Resource> {
        try {
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                isExpandEntityReferences = false
                setOptionalFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                setOptionalFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                setOptionalFeature("http://xml.org/sax/features/external-general-entities", false)
                setOptionalFeature("http://xml.org/sax/features/external-parameter-entities", false)
                setOptionalFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false)
                setOptionalAttribute("http://javax.xml.XMLConstants/property/accessExternalDTD", "")
                setOptionalAttribute("http://javax.xml.XMLConstants/property/accessExternalSchema", "")
                runCatching { isXIncludeAware = false }
            }
            val builder = factory.newDocumentBuilder().apply {
                // Android parsers vary in supported feature flags. This resolver remains the
                // final guard against loading any external entity when a flag is unavailable.
                setEntityResolver { _, _ -> throw SAXException("External XML entities are disabled.") }
            }
            val document = builder.parse(ByteArrayInputStream(xml))
            val root = document.documentElement
            if (root.namespaceURI != "DAV:" || root.localName != "multistatus") {
                throw DavXmlException("DAVサーバーが207 Multi-Status形式のXMLを返しませんでした。")
            }
            val responses = root.getElementsByTagNameNS("DAV:", "response")
            val resources = (0 until responses.length).mapNotNull { index ->
                val response = responses.item(index) as? org.w3c.dom.Element ?: return@mapNotNull null
                val href = response.firstDirectText("href") ?: return@mapNotNull null
                val responseStatus = response.firstDirectText("status")
                if (responseStatus != null && parseHttpStatus(responseStatus)?.let { it in 200..299 } != true) {
                    return@mapNotNull null
                }
                val absoluteHref = URI(baseUrl).resolve(href).toString()
                val properties = response.successfulProperties()
                val resourceTypes = properties.flatMap { it.getElementsByTagNameNS("DAV:", "resourcetype").elements() }
                val types = resourceTypes.flatMap { type ->
                    (0 until type.childNodes.length).mapNotNull { child -> type.childNodes.item(child).localName }
                }
                Resource(
                    href = absoluteHref,
                    displayName = properties.firstPropertyText("DAV:", "displayname").orEmpty(),
                    etag = properties.firstPropertyText("DAV:", "getetag"),
                    isCollection = "collection" in types,
                    isCalendar = "calendar" in types,
                    isAddressBook = "addressbook" in types,
                    calendarData = properties.firstPropertyText("urn:ietf:params:xml:ns:caldav", "calendar-data"),
                    addressData = properties.firstPropertyText("urn:ietf:params:xml:ns:carddav", "address-data"),
                    calendarHomeSet = properties.firstPropertyHref("urn:ietf:params:xml:ns:caldav", "calendar-home-set", baseUrl),
                    addressBookHomeSet = properties.firstPropertyHref("urn:ietf:params:xml:ns:carddav", "addressbook-home-set", baseUrl),
                    currentUserPrincipal = properties.firstPropertyHref("DAV:", "current-user-principal", baseUrl),
                )
            }
            recordDiagnostic("XML解析成功: ${resources.size}件 (${diagnosticEndpoint(baseUrl)})")
            return resources
        } catch (exception: DavXmlException) {
            LOGGER.log(Level.WARNING, "DAV XML parsing failed", exception)
            recordDiagnostic(
                "XML解析失敗 (${diagnosticEndpoint(baseUrl)}, ${exception.javaClass.simpleName}): " +
                    "${exception.message.orEmpty()}; 応答抜粋: ${responsePreview(xml)}",
            )
            throw exception
        } catch (exception: Exception) {
            LOGGER.log(Level.WARNING, "DAV XML parsing failed", exception)
            recordDiagnostic(
                "XML解析失敗 (${diagnosticEndpoint(baseUrl)}, ${exception.javaClass.simpleName}): " +
                    "${exception.message.orEmpty()}; 応答抜粋: ${responsePreview(xml)}",
            )
            throw DavXmlException("DAVサーバーのXML応答を解析できませんでした。", exception)
        }
    }

    private fun DocumentBuilderFactory.setOptionalFeature(name: String, value: Boolean) {
        try {
            setFeature(name, value)
        } catch (_: ParserConfigurationException) {
            recordDiagnostic("XML parser feature unavailable; resolver protection remains active: $name")
        }
    }

    private fun DocumentBuilderFactory.setOptionalAttribute(name: String, value: String) {
        try {
            setAttribute(name, value)
        } catch (_: IllegalArgumentException) {
            recordDiagnostic("XML parser attribute unavailable; resolver protection remains active: $name")
        }
    }

    fun recordSyncFailure(exception: Exception) {
        recordDiagnostic("同期失敗 (${exception.javaClass.simpleName}): ${exception.message.orEmpty()}")
    }

    private fun recordDiagnostic(message: String) {
        val timestamp = java.time.LocalTime.now().toString().take(8)
        _diagnosticLogs.update { (it + "$timestamp $message").takeLast(MAX_DIAGNOSTIC_LOGS) }
        LOGGER.fine(message)
    }

    private fun diagnosticEndpoint(url: String): String = runCatching {
        URI(url).let { uri ->
            "${uri.scheme}://${uri.host}${if (uri.port == -1) "" else ":${uri.port}"}${uri.rawPath.orEmpty()}"
        }
    }.getOrDefault("<invalid URL>")

    private fun responsePreview(xml: ByteArray): String {
        val decoded = xml.toString(Charsets.UTF_8)
        val redacted = decoded.replace(
            Regex("(?is)<(?:[\\w.-]+:)?(?:calendar-data|address-data)\\b[^>]*>.*?</(?:[\\w.-]+:)?(?:calendar-data|address-data)\\s*>"),
            "<data>[redacted]</data>",
        )
        return redacted.replace(Regex("[\\r\\n\\t]+"), " ").take(MAX_RESPONSE_PREVIEW_CHARS)
    }

    private fun org.w3c.dom.Element.firstDirectText(localName: String): String? =
        childElements().firstOrNull { it.namespaceURI == "DAV:" && it.localName == localName }
            ?.textContent?.trim()

    private fun org.w3c.dom.Element.successfulProperties(): List<org.w3c.dom.Element> {
        val propstats = childElements().filter { it.namespaceURI == "DAV:" && it.localName == "propstat" }
        if (propstats.isEmpty()) return listOf(this)
        return propstats.mapNotNull { propstat ->
            val statusCode = parseHttpStatus(propstat.firstDirectText("status").orEmpty())
            if (statusCode == null || statusCode !in 200..299) return@mapNotNull null
            propstat.childElements().firstOrNull { it.namespaceURI == "DAV:" && it.localName == "prop" }
        }
    }

    private fun parseHttpStatus(status: String): Int? =
        Regex("""\s(\d{3})(?:\s|$)""").find(status)?.groupValues?.get(1)?.toIntOrNull()

    private fun org.w3c.dom.Element.childElements(): List<org.w3c.dom.Element> =
        (0 until childNodes.length).mapNotNull { childNodes.item(it) as? org.w3c.dom.Element }

    private fun org.w3c.dom.NodeList.elements(): List<org.w3c.dom.Element> =
        (0 until length).mapNotNull { item(it) as? org.w3c.dom.Element }

    private fun List<org.w3c.dom.Element>.firstPropertyText(namespace: String, localName: String): String? =
        asSequence()
            .flatMap { it.getElementsByTagNameNS(namespace, localName).elements().asSequence() }
            .firstOrNull()?.textContent?.trim()

    private fun List<org.w3c.dom.Element>.firstPropertyHref(
        namespace: String,
        localName: String,
        baseUrl: String,
    ): String? {
        val property = asSequence()
            .flatMap { it.getElementsByTagNameNS(namespace, localName).elements().asSequence() }
            .firstOrNull() ?: return null
        val href = property.getElementsByTagNameNS("DAV:", "href").item(0)?.textContent?.trim()
            ?.takeIf(String::isNotBlank) ?: return null
        return URI(baseUrl).resolve(href).toString()
    }

    internal data class Resource(
        val href: String,
        val displayName: String,
        val etag: String?,
        val isCollection: Boolean,
        val isCalendar: Boolean,
        val isAddressBook: Boolean,
        val calendarData: String?,
        val addressData: String?,
        val calendarHomeSet: String?,
        val addressBookHomeSet: String?,
        val currentUserPrincipal: String?,
    )

    companion object {
        private val LOGGER = Logger.getLogger(DavClient::class.java.name)
        private const val CALENDAR_DISCOVERY_PROPS = """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop><d:current-user-principal/><d:displayname/><d:resourcetype/><c:calendar-home-set/></d:prop>
            </d:propfind>"""
        private const val ADDRESSBOOK_DISCOVERY_PROPS = """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:" xmlns:card="urn:ietf:params:xml:ns:carddav">
              <d:prop><d:current-user-principal/><d:displayname/><d:resourcetype/><card:addressbook-home-set/></d:prop>
            </d:propfind>"""
        private const val CALENDAR_PRINCIPAL_PROPS = """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:" xmlns:c="urn:ietf:params:xml:ns:caldav">
              <d:prop><c:calendar-home-set/></d:prop>
            </d:propfind>"""
        private const val ADDRESSBOOK_PRINCIPAL_PROPS = """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:" xmlns:card="urn:ietf:params:xml:ns:carddav">
              <d:prop><card:addressbook-home-set/></d:prop>
            </d:propfind>"""
        private const val COLLECTION_PROPS = """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:">
              <d:prop><d:displayname/><d:resourcetype/></d:prop>
            </d:propfind>"""
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
        private const val MAX_DIAGNOSTIC_LOGS = 120
        private const val MAX_RESPONSE_PREVIEW_CHARS = 1_200
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_STATUSES = setOf(301, 302, 307, 308)
    }
}

internal fun buildDavRequest(
    url: String,
    user: String,
    password: String,
    method: String,
    body: String,
    headers: Map<String, String>,
    contentType: String = "application/xml; charset=utf-8",
): Request = Request.Builder()
    .url(url)
    .header("Authorization", "Basic " + Base64.getEncoder().encodeToString("$user:$password".toByteArray(Charsets.UTF_8)))
    .header("Content-Type", contentType)
    .apply { headers.forEach { (name, value) -> header(name, value) } }
    .method(method, body.toRequestBody(contentType.toMediaType()))
    .build()

internal fun replaceIcalEvent(
    input: String,
    uid: String,
    title: String,
    location: String?,
    startEpochMillis: Long,
    endEpochMillis: Long,
    allDay: Boolean,
): String {
    require(input.isNotBlank()) { "元のiCalendarデータがありません。再同期してから編集してください。" }
    require(endEpochMillis > startEpochMillis) { "終了時刻は開始時刻より後にしてください。" }
    val lines = input.replace("\r\n ", "").replace("\n ", "").lineSequence().toMutableList()
    var eventStart = -1
    var eventEnd = -1
    var targetStart = -1
    var targetEnd = -1
    var targetUid: String? = null
    lines.forEachIndexed { index, line ->
        when {
            line.equals("BEGIN:VEVENT", ignoreCase = true) -> {
                eventStart = index
                targetUid = null
            }
            eventStart >= 0 && line.equals("END:VEVENT", ignoreCase = true) -> {
                if (targetUid == uid) {
                    targetStart = eventStart
                    targetEnd = index
                }
                eventStart = -1
                targetUid = null
            }
            eventStart >= 0 && line.substringBefore(':').substringBefore(';').equals("UID", true) -> {
                targetUid = unescapeIcalText(line.substringAfter(':'))
            }
        }
    }
    require(targetStart >= 0 && targetEnd > targetStart) { "編集対象の予定がiCalendarデータに見つかりません。" }

    val dateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    val startLine: String
    val endLine: String
    if (allDay) {
        startLine = "DTSTART;VALUE=DATE:${Instant.ofEpochMilli(startEpochMillis).atZone(ZoneOffset.UTC).toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)}"
        endLine = "DTEND;VALUE=DATE:${Instant.ofEpochMilli(endEpochMillis).atZone(ZoneOffset.UTC).toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)}"
    } else {
        startLine = "DTSTART:${dateFormatter.format(Instant.ofEpochMilli(startEpochMillis))}"
        endLine = "DTEND:${dateFormatter.format(Instant.ofEpochMilli(endEpochMillis))}"
    }
    val replacements = linkedMapOf(
        "SUMMARY" to "SUMMARY:${escapeIcalText(title)}",
        "LOCATION" to location?.takeIf(String::isNotBlank)?.let { "LOCATION:${escapeIcalText(it)}" },
        "DTSTART" to startLine,
        "DTEND" to endLine,
    )
    val eventLines = lines.subList(targetStart, targetEnd + 1)
        .filterNot { line ->
            val propertyName = line.substringBefore(':').substringBefore(';').uppercase()
            propertyName in replacements.keys
        }.toMutableList()
    val insertionIndex = 1
    replacements.values.filterNotNull().forEachIndexed { index, replacement ->
        eventLines.add(insertionIndex + index, replacement)
    }
    lines.subList(targetStart, targetEnd + 1).clear()
    lines.addAll(targetStart, eventLines)
    return lines.joinToString("\r\n").trimEnd('\r', '\n') + "\r\n"
}

internal fun buildIcalEvent(
    uid: String,
    title: String,
    location: String?,
    startEpochMillis: Long,
    endEpochMillis: Long,
    allDay: Boolean,
    createdEpochMillis: Long = System.currentTimeMillis(),
): String {
    require(uid.isNotBlank()) { "予定IDが空です。" }
    require(title.isNotBlank()) { "予定のタイトルを入力してください。" }
    require(endEpochMillis > startEpochMillis) { "終了時刻は開始時刻より後にしてください。" }
    val utcFormatter = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)
    val startLine: String
    val endLine: String
    if (allDay) {
        startLine = "DTSTART;VALUE=DATE:${Instant.ofEpochMilli(startEpochMillis).atZone(ZoneOffset.UTC).toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)}"
        endLine = "DTEND;VALUE=DATE:${Instant.ofEpochMilli(endEpochMillis).atZone(ZoneOffset.UTC).toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)}"
    } else {
        startLine = "DTSTART:${utcFormatter.format(Instant.ofEpochMilli(startEpochMillis))}"
        endLine = "DTEND:${utcFormatter.format(Instant.ofEpochMilli(endEpochMillis))}"
    }
    return listOfNotNull(
        "BEGIN:VCALENDAR",
        "VERSION:2.0",
        "PRODID:-//KeelMail//Calendar//EN",
        "CALSCALE:GREGORIAN",
        "BEGIN:VEVENT",
        "UID:${escapeIcalText(uid)}",
        "DTSTAMP:${utcFormatter.format(Instant.ofEpochMilli(createdEpochMillis))}",
        startLine,
        endLine,
        "SUMMARY:${escapeIcalText(title)}",
        location?.takeIf(String::isNotBlank)?.let { "LOCATION:${escapeIcalText(it)}" },
        "END:VEVENT",
        "END:VCALENDAR",
    ).joinToString("\r\n", postfix = "\r\n")
}

private fun escapeIcalText(value: String): String = value
    .replace("\\", "\\\\")
    .replace(";", "\\;")
    .replace(",", "\\,")
    .replace("\r\n", "\\n")
    .replace("\n", "\\n")
    .replace("\r", "\\n")

internal fun unescapeIcalText(value: String): String {
    val output = StringBuilder(value.length)
    var index = 0
    while (index < value.length) {
        if (value[index] == '\\' && index + 1 < value.length) {
            output.append(
                when (val escaped = value[index + 1]) {
                    'n', 'N' -> '\n'
                    '\\' -> '\\'
                    ',' -> ','
                    ';' -> ';'
                    else -> escaped
                },
            )
            index += 2
        } else {
            output.append(value[index])
            index++
        }
    }
    return output.toString()
}

open class DavSyncException(message: String, cause: Throwable? = null) : IOException(message, cause)
class DavAuthenticationException(message: String) : DavSyncException(message)
class DavPermissionException(message: String) : DavSyncException(message)
class DavCommunicationException(message: String, cause: Throwable? = null) : DavSyncException(message, cause)
class DavHttpException(val statusCode: Int) : DavSyncException("DAVサーバーがHTTP $statusCode を返しました。")
class DavXmlException(message: String, cause: Throwable? = null) : DavSyncException(message, cause)
class DavDiscoveryException(message: String) : DavSyncException(message)

internal fun hasSameDavOrigin(candidateUrl: String, configuredUrl: String): Boolean {
    val candidate = runCatching { java.net.URI(candidateUrl) }.getOrNull() ?: return false
    val configured = runCatching { java.net.URI(configuredUrl) }.getOrNull() ?: return false
    return candidate.scheme.equals("https", true) &&
        configured.scheme.equals("https", true) &&
        candidate.userInfo == null &&
        candidate.host?.equals(configured.host, true) == true &&
        (candidate.port.takeIf { it >= 0 } ?: 443) == (configured.port.takeIf { it >= 0 } ?: 443)
}

private fun requireSameDavOrigin(candidateUrl: String, configuredUrl: String) {
    if (!hasSameDavOrigin(candidateUrl, configuredUrl)) {
        throw DavDiscoveryException("DAVサーバーが設定と異なる接続先を指定しました。")
    }
}

internal fun davOriginRoot(serverUrl: String): String {
    val uri = URI(serverUrl.trim())
    require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null) {
        "DAV接続先は認証情報を含まないHTTPS URLにしてください。"
    }
    return URI(uri.scheme.lowercase(), null, uri.host, uri.port, "/", null, null)
        .toString()
        .removeSuffix("/")
}

data class DavSyncResult(
    val calendars: List<StoredDavCalendar>,
    val events: List<StoredDavEvent>,
    val contacts: List<StoredDavContact>,
)
