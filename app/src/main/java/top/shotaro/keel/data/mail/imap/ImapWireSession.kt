package top.shotaro.keel.data.mail.imap

import top.shotaro.keel.data.mail.interleaveAddresses
import top.shotaro.keel.data.mail.normalizeMailPassword
import top.shotaro.keel.data.mail.normalizeMailUsername
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.domain.mail.MailFolder
import top.shotaro.keel.domain.mail.MailFolderRole
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLParameters
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

internal data class ImapSelectedMailbox(
    val uidValidity: Long,
    val uidNext: Long,
)

internal data class ImapFetchedMessage(
    val uid: Long,
    val isUnread: Boolean,
    val isDeleted: Boolean,
    val rawMessage: ByteArray,
    val isFlagged: Boolean = false,
)

internal fun imapUidSet(uids: List<Long>): String {
    require(uids.isNotEmpty()) { "At least one IMAP UID is required" }
    require(uids.all { it > 0 }) { "IMAP UIDs must be positive" }
    return uids.distinct().joinToString(",")
}

internal class ImapWireSession(
    private var socket: Socket,
    private val host: String,
    private val port: Int,
) : Closeable {
    private var responseReader = ImapResponseReader(socket.getInputStream())
    private var output = BufferedOutputStream(socket.getOutputStream())
    private var tagSequence = 0
    private var authenticated = false
    private var closed = false
    private var capabilities = emptySet<String>()

    fun initialize(account: MailAccountSettings, password: String) {
        val greeting = responseReader.readResponse().text
        if (greeting.startsWith("* BYE", ignoreCase = true)) {
            throw ImapProtocolException("IMAP server rejected the connection greeting")
        }
        val preauthenticated = greeting.startsWith("* PREAUTH", ignoreCase = true)
        if (!preauthenticated && !greeting.startsWith("* OK", ignoreCase = true)) {
            throw ImapProtocolException("IMAP server returned an invalid connection greeting")
        }

        var capabilities = capabilitySet()
        if (account.imapSecurity == TransportSecurity.STARTTLS) {
            if ("STARTTLS" !in capabilities) {
                throw ImapProtocolException("IMAP server does not advertise STARTTLS")
            }
            requireOk(command("STARTTLS"), "STARTTLS")
            upgradeToTls()
            capabilities = capabilitySet()
        }
        this.capabilities = capabilities

        if (!preauthenticated) authenticate(account, password, capabilities)
        authenticated = true
    }

    fun selectMailbox(folder: String): ImapSelectedMailbox {
        check(authenticated) { "IMAP session is not authenticated" }
        val responses = command("SELECT ${quote(ImapMailboxCodec.encode(folder))}")
        requireOk(responses, "SELECT")
        val responseText = responses.joinToString("\n") { it.text }
        val uidValidity = UID_VALIDITY.find(responseText)?.groupValues?.get(1)?.toLongOrNull()
            ?: throw ImapProtocolException("IMAP SELECT response omitted UIDVALIDITY")
        val uidNext = UID_NEXT.find(responseText)?.groupValues?.get(1)?.toLongOrNull()
            ?: throw ImapProtocolException("IMAP SELECT response omitted UIDNEXT")
        if (uidValidity == 0L || uidNext == 0L) {
            throw ImapProtocolException("IMAP SELECT response contained invalid UID metadata")
        }
        return ImapSelectedMailbox(uidValidity, uidNext)
    }

    fun listMailboxes(): List<MailFolder> {
        check(authenticated) { "IMAP session is not authenticated" }
        val responses = command("LIST \"\" \"*\"")
        requireOk(responses, "LIST")
        return responses.mapNotNull(::parseMailboxResponse)
            .distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    fun fetchUidRange(firstUid: Long, lastUid: Long): List<ImapFetchedMessage> {
        check(authenticated) { "IMAP session is not authenticated" }
        require(firstUid > 0 && lastUid >= firstUid) { "IMAP UID range is invalid" }
        val responses = command("UID FETCH $firstUid:$lastUid (UID FLAGS BODY.PEEK[])")
        requireOk(responses, "UID FETCH")

        return responses.mapNotNull { response ->
            if (!FETCH_RESPONSE.containsMatchIn(response.text)) return@mapNotNull null
            val uid = UID.find(response.text)?.groupValues?.get(1)?.toLongOrNull() ?: return@mapNotNull null
            val rawMessage = response.literals.firstOrNull() ?: return@mapNotNull null
            val flags = FLAGS.find(response.text)?.groupValues?.get(1).orEmpty()
            ImapFetchedMessage(
                uid = uid,
                isUnread = !SEEN_FLAG.containsMatchIn(flags),
                isDeleted = DELETED_FLAG.containsMatchIn(flags),
                rawMessage = rawMessage,
                isFlagged = FLAGGED_FLAG.containsMatchIn(flags),
            )
        }
    }

    fun fetchToHeader(uid: Long): ByteArray? {
        check(authenticated) { "IMAP session is not authenticated" }
        require(uid > 0) { "IMAP UID must be positive" }
        val responses = command("UID FETCH $uid (UID BODY.PEEK[HEADER.FIELDS (TO)])")
        requireOk(responses, "UID FETCH To header")
        return responses.firstNotNullOfOrNull { response ->
            val responseUid = UID.find(response.text)?.groupValues?.get(1)?.toLongOrNull()
            if (responseUid == uid && FETCH_RESPONSE.containsMatchIn(response.text)) {
                response.literals.firstOrNull()
            } else {
                null
            }
        }
    }

    fun setUnread(uid: Long, isUnread: Boolean) = setUnread(listOf(uid), isUnread)

    fun setUnread(uids: List<Long>, isUnread: Boolean) {
        check(authenticated) { "IMAP session is not authenticated" }
        val operation = if (isUnread) "-FLAGS.SILENT" else "+FLAGS.SILENT"
        requireOk(command("UID STORE ${imapUidSet(uids)} $operation (\\Seen)"), "UID STORE")
    }

    fun setFlagged(uid: Long, isFlagged: Boolean) = setFlagged(listOf(uid), isFlagged)

    fun setFlagged(uids: List<Long>, isFlagged: Boolean) {
        check(authenticated) { "IMAP session is not authenticated" }
        val operation = if (isFlagged) "+FLAGS.SILENT" else "-FLAGS.SILENT"
        requireOk(command("UID STORE ${imapUidSet(uids)} $operation (\\Flagged)"), "UID STORE")
    }

    fun deleteUid(uid: Long) = deleteUids(listOf(uid))

    fun deleteUids(uids: List<Long>) {
        check(authenticated) { "IMAP session is not authenticated" }
        val uidSet = imapUidSet(uids)
        requireOk(command("UID STORE $uidSet +FLAGS.SILENT (\\Deleted)"), "UID STORE")
        // Without UIDPLUS, plain EXPUNGE could remove unrelated messages already marked as deleted.
        if ("UIDPLUS" in capabilities) {
            requireOk(command("UID EXPUNGE $uidSet"), "UID EXPUNGE")
        }
    }

    fun idle(timeoutMillis: Int): Boolean {
        check(authenticated) { "IMAP session is not authenticated" }
        require("IDLE" in capabilities) { "IMAP server does not support IDLE" }
        require(timeoutMillis > 0) { "IMAP IDLE timeout must be positive" }

        val tag = nextTag()
        writeLine("$tag IDLE")
        val continuation = responseReader.readResponse()
        if (!continuation.text.startsWith("+")) {
            requireTaggedOk(continuation, tag, "IDLE")
            return false
        }

        val previousTimeout = socket.soTimeout
        socket.soTimeout = timeoutMillis
        try {
            while (true) {
                val response = responseReader.readResponse()
                if (response.text.startsWith("$tag ", ignoreCase = true)) {
                    requireTaggedOk(response, tag, "IDLE")
                    return false
                }
                if (response.text.startsWith("* BYE", ignoreCase = true)) {
                    throw ImapProtocolException("IMAP server closed the connection during IDLE")
                }
                if (EXISTS_RESPONSE.containsMatchIn(response.text)) {
                    writeLine("DONE")
                    requireOk(readUntilTag(tag), "IDLE")
                    return true
                }
            }

        } finally {
            socket.soTimeout = previousTimeout
        }
    }

    fun supportsIdle(): Boolean = "IDLE" in capabilities

    fun noop(): Boolean {
        check(authenticated) { "IMAP session is not authenticated" }
        val responses = command("NOOP")
        requireOk(responses, "NOOP")
        return responses.any { EXISTS_RESPONSE.containsMatchIn(it.text) }
    }

    override fun close() {
        if (closed) return
        closed = true
        socket.close()
    }

    private fun capabilitySet(): Set<String> {
        val responses = command("CAPABILITY")
        requireOk(responses, "CAPABILITY")
        return responses.asSequence()
            .mapNotNull { CAPABILITY_RESPONSE.find(it.text)?.groupValues?.get(1) }
            .flatMap { it.split(WHITESPACE).asSequence() }
            .map { it.uppercase(Locale.ROOT) }
            .toSet()
    }

    private fun parseMailboxResponse(response: ImapResponse): MailFolder? {
        if (!response.text.startsWith("* LIST ", ignoreCase = true)) return null
        val tokens = tokenizeListResponse(response.text.substring("* LIST ".length))
        if (tokens.size < 3) throw ImapProtocolException("IMAP LIST response is malformed")
        val flags = tokens[0].trim().removePrefix("(").removeSuffix(")")
            .split(WHITESPACE).filter(String::isNotBlank).map { it.uppercase(Locale.ROOT) }
        val mailboxToken = tokens[2]
        val literalMatch = LIST_LITERAL.find(mailboxToken)
        val encodedName = if (literalMatch != null) {
            val literalIndex = literalMatch.groupValues[1].toIntOrNull()
                ?: throw ImapProtocolException("IMAP LIST literal reference is invalid")
            val literal = response.literals.getOrNull(literalIndex)
                ?: throw ImapProtocolException("IMAP LIST literal is missing")
            String(literal, StandardCharsets.US_ASCII)
        } else {
            mailboxToken
        }
        val name = try {
            ImapMailboxCodec.decode(encodedName)
        } catch (exception: IllegalArgumentException) {
            throw ImapProtocolException("IMAP LIST mailbox name is invalid")
        }
        if (name.isBlank()) return null
        return MailFolder(
            name = name,
            role = folderRole(name, flags),
            selectable = "\\NOSELECT" !in flags,
        )
    }

    private fun tokenizeListResponse(value: String): List<String> {
        val tokens = mutableListOf<String>()
        var index = 0
        while (index < value.length) {
            while (index < value.length && value[index].isWhitespace()) index++
            if (index >= value.length) break
            when (value[index]) {
                '(' -> {
                    val start = index++
                    var depth = 1
                    while (index < value.length && depth > 0) {
                        when (value[index++]) {
                            '(' -> depth++
                            ')' -> depth--
                        }
                    }
                    if (depth != 0) throw ImapProtocolException("IMAP LIST flags are unbalanced")
                    tokens += value.substring(start, index)
                }
                '"' -> {
                    index++
                    val token = StringBuilder()
                    var closed = false
                    while (index < value.length) {
                        val character = value[index++]
                        when {
                            character == '\\' && index < value.length -> token.append(value[index++])
                            character == '"' -> {
                                closed = true
                                break
                            }
                            else -> token.append(character)
                        }
                    }
                    if (!closed) throw ImapProtocolException("IMAP LIST quoted string is unterminated")
                    tokens += token.toString()
                }
                else -> {
                    val start = index
                    while (index < value.length && !value[index].isWhitespace()) index++
                    tokens += value.substring(start, index)
                }
            }
        }
        return tokens
    }

    private fun folderRole(name: String, flags: List<String>): MailFolderRole {
        val specialUse = flags.firstOrNull { it in SPECIAL_USE_ROLES }?.let(SPECIAL_USE_ROLES::get)
        if (specialUse != null) return specialUse
        val normalized = name.substringAfterLast('/').lowercase(Locale.ROOT)
        return when {
            normalized == "inbox" -> MailFolderRole.INBOX
            normalized.contains("sent") -> MailFolderRole.SENT
            normalized.contains("spam") || normalized.contains("junk") -> MailFolderRole.SPAM
            normalized.contains("archive") -> MailFolderRole.ARCHIVE
            normalized.contains("trash") || normalized.contains("deleted") -> MailFolderRole.TRASH
            normalized.contains("draft") -> MailFolderRole.DRAFTS
            normalized.contains("all mail") -> MailFolderRole.ALL_MAIL
            else -> MailFolderRole.OTHER
        }
    }

    private fun authenticate(account: MailAccountSettings, password: String, capabilities: Set<String>) {
        val username = normalizeMailUsername(account)
        val effectivePassword = normalizeMailPassword(account, password)
        if (account.authType != MailAuthType.PASSWORD) {
            if ("AUTH=XOAUTH2" !in capabilities) throw ImapAuthenticationException("XOAUTH2 not supported")
            val payload = ("user=$username" + 1.toChar() + "auth=Bearer $password" + 1.toChar() + 1.toChar())
                .toByteArray(StandardCharsets.UTF_8)
            val tag = nextTag()
            writeLine("$tag AUTHENTICATE XOAUTH2 " + Base64.getEncoder().encodeToString(payload))
            val response = responseReader.readResponse()
            if (response.text.startsWith("+")) {
                val challengeText = response.text.substringAfter("+").trim()
                val decodedChallenge = try {
                    String(Base64.getDecoder().decode(challengeText), StandardCharsets.UTF_8)
                } catch (_: Exception) {
                    ""
                }
                writeLine("")
                val completionResponses = readUntilTag(tag, listOf(response))
                val lastResponse = completionResponses.lastOrNull()
                val status = lastResponse?.let { TAGGED_COMPLETION.find(it.text)?.groupValues?.get(2)?.uppercase(Locale.ROOT) } ?: "NO"
                val detailMessage = if (decodedChallenge.isNotBlank()) {
                    "Google XOAUTH2 Error: $decodedChallenge"
                } else {
                    lastResponse?.text ?: response.text
                }
                throw ImapAuthenticationException(status, detailMessage)
            } else {
                requireTaggedOk(response, tag, "AUTHENTICATE XOAUTH2")
            }
            return
        }
        if ("AUTH=PLAIN" in capabilities) {
            val tag = nextTag()
            writeLine("$tag AUTHENTICATE PLAIN")
            val challenge = responseReader.readResponse()
            if (challenge.text.startsWith("+")) {
                val payload = byteArrayOf(0) +
                    username.toByteArray(StandardCharsets.UTF_8) +
                    byteArrayOf(0) +
                    effectivePassword.toByteArray(StandardCharsets.UTF_8)
                writeLine(Base64.getEncoder().encodeToString(payload))
                val response = readUntilTag(tag, listOf(challenge))
                requireTaggedOk(
                    response.lastOrNull() ?: throw ImapProtocolException("IMAP PLAIN auth returned no status"),
                    tag,
                    "AUTHENTICATE PLAIN",
                )
                return
            }
            requireTaggedOk(challenge, tag, "AUTHENTICATE PLAIN")
            return
        }

        val response = command("LOGIN ${quote(username)} ${quote(effectivePassword)}")
        requireOk(response, "LOGIN")
    }

    private fun command(command: String): List<ImapResponse> {
        require(command.none { it == '\r' || it == '\n' || it == '\u0000' }) {
            "IMAP command contains a line break or NUL"
        }
        val tag = nextTag()
        writeLine("$tag $command")
        return readUntilTag(tag)
    }

    private fun readUntilTag(tag: String, initial: List<ImapResponse> = emptyList()): List<ImapResponse> {
        val responses = initial.toMutableList()
        while (true) {
            val response = responseReader.readResponse()
            if (response.text.startsWith("$tag ", ignoreCase = true)) {
                responses += response
                return responses
            }
            if (response.text.startsWith("* BYE", ignoreCase = true)) {
                throw ImapProtocolException("IMAP server closed the session during $tag")
            }
            responses += response
        }
    }

    private fun requireOk(responses: List<ImapResponse>, command: String) {
        val tagged = responses.lastOrNull()
            ?: throw ImapProtocolException("IMAP $command returned no completion response")
        requireTaggedOk(tagged, tagged.text.substringBefore(' '), command)
    }

    private fun requireTaggedOk(response: ImapResponse, tag: String, command: String) {
        val completion = TAGGED_COMPLETION.find(response.text)
        if (completion == null) {
            val untaggedStatus = UNTAGGED_COMPLETION.find(response.text)?.groupValues?.get(1)
                ?.uppercase(Locale.ROOT)
            val authResponseCode = authenticationResponseCode(response.text)
            if (
                (command.startsWith("LOGIN", ignoreCase = true) ||
                    command.startsWith("AUTHENTICATE", ignoreCase = true)) &&
                (untaggedStatus != null || authResponseCode != null)
            ) {
                throw ImapAuthenticationException(untaggedStatus ?: "NO", response.text)
            }
            throw ImapProtocolException("IMAP $command returned an invalid response")
        }
        if (
            !completion.groupValues[1].equals(tag, ignoreCase = true) ||
            !completion.groupValues[2].equals("OK", ignoreCase = true)
        ) {
            val status = completion.groupValues[2].uppercase(Locale.ROOT)
            if (command.startsWith("LOGIN", ignoreCase = true) ||
                command.startsWith("AUTHENTICATE", ignoreCase = true)
            ) {
                throw ImapAuthenticationException(status, response.text)
            }
            throw ImapProtocolException("IMAP $command failed with status $status")
        }
    }

    private fun upgradeToTls() {
        val tlsSocket = (SSLSocketFactory.getDefault() as SSLSocketFactory)
            .createSocket(socket, host, port, true) as SSLSocket
        configureTls(tlsSocket)
        tlsSocket.startHandshake()
        socket = tlsSocket
        responseReader = ImapResponseReader(tlsSocket.getInputStream())
        output = BufferedOutputStream(tlsSocket.getOutputStream())
    }

    private fun writeLine(line: String) {
        output.write(line.toByteArray(StandardCharsets.UTF_8))
        output.write(CRLF)
        output.flush()
    }

    private fun nextTag(): String = "K${++tagSequence}"

    private fun quote(value: String): String {
        require(value.none { it == '\r' || it == '\n' || it == '\u0000' }) {
            "IMAP string contains a line break or NUL"
        }
        return "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""
    }

    companion object {
        private val CRLF = byteArrayOf('\r'.code.toByte(), '\n'.code.toByte())
        private val CAPABILITY_RESPONSE = Regex("""(?i)^\*\s+CAPABILITY\s+(.+)$""")
        private val TAGGED_COMPLETION = Regex("""(?i)^(\S+)\s+(OK|NO|BAD)\b""")
        private val UNTAGGED_COMPLETION = Regex("""(?i)^\*\s+(NO|BAD)\b""")
        private val UID_VALIDITY = Regex("""(?i)\[UIDVALIDITY\s+(\d+)]""")
        private val UID_NEXT = Regex("""(?i)\[UIDNEXT\s+(\d+)]""")
        private val FETCH_RESPONSE = Regex("""(?i)^\*\s+\d+\s+FETCH\b""")
        private val EXISTS_RESPONSE = Regex("""(?i)^\*\s+\d+\s+EXISTS\b""")
        private val UID = Regex("""(?i)\bUID\s+(\d+)\b""")
        private val FLAGS = Regex("""(?i)\bFLAGS\s+\(([^)]*)\)""")
        private val SEEN_FLAG = Regex("""(?i)(?:^|\s)\\Seen(?:\s|$)""")
        private val DELETED_FLAG = Regex("""(?i)(?:^|\s)\\Deleted(?:\s|$)""")
        private val FLAGGED_FLAG = Regex("""(?i)(?:^|\s)\\Flagged(?:\s|$)""")
        private val LIST_LITERAL = Regex("""^\{LITERAL:(\d+)\}$""")
        private val SPECIAL_USE_ROLES = mapOf(
            "\\INBOX" to MailFolderRole.INBOX,
            "\\SENT" to MailFolderRole.SENT,
            "\\ARCHIVE" to MailFolderRole.ARCHIVE,
            "\\JUNK" to MailFolderRole.SPAM,
            "\\TRASH" to MailFolderRole.TRASH,
            "\\DRAFTS" to MailFolderRole.DRAFTS,
            "\\ALL" to MailFolderRole.ALL_MAIL,
        )
        private val WHITESPACE = Regex("\\s+")
        private const val SOCKET_TIMEOUT_MILLIS = 15_000
        private const val SOCKET_CONNECT_TIMEOUT_MILLIS = 15_000
        private const val SOCKET_ADDRESS_CONNECT_TIMEOUT_MILLIS = 5_000
        private const val SOCKET_ADDRESS_CONNECT_DELAY_MILLIS = 250L
        private const val MAX_PARALLEL_SOCKET_ATTEMPTS = 8

        fun connect(account: MailAccountSettings, password: String): ImapWireSession {
            val socket = when (account.imapSecurity) {
                TransportSecurity.SSL_TLS -> createTlsSocket(account.imapHost, account.imapPort)
                TransportSecurity.STARTTLS -> createPlainSocket(account.imapHost, account.imapPort)
            }
            val session = ImapWireSession(socket, account.imapHost, account.imapPort)
            try {
                session.initialize(account, password)
                return session
            } catch (exception: Exception) {
                try {
                    session.close()
                } catch (closeException: IOException) {
                    exception.addSuppressed(closeException)
                }
                throw exception
            }
        }

        private fun createPlainSocket(host: String, port: Int): Socket =
            connectToAnyAddress(InetAddress.getAllByName(host), port).apply {
                soTimeout = SOCKET_TIMEOUT_MILLIS
                tcpNoDelay = true
            }

        internal fun connectToAnyAddress(
            addresses: Array<InetAddress>,
            port: Int,
            socketFactory: () -> Socket = ::Socket,
        ): Socket {
            if (addresses.isEmpty()) throw SocketTimeoutException("IMAP host resolved to no addresses")

            val orderedAddresses = interleaveAddresses(addresses)
            val startedAtNanos = System.nanoTime()
            val connected = AtomicBoolean(false)
            val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
            val executor = Executors.newFixedThreadPool(minOf(orderedAddresses.size, MAX_PARALLEL_SOCKET_ATTEMPTS))
            val completion = ExecutorCompletionService<SocketConnectAttempt>(executor)
            val futures = orderedAddresses.mapIndexed { index, address ->
                completion.submit {
                    var candidate: Socket? = null
                    try {
                        if (index > 0) Thread.sleep(index * SOCKET_ADDRESS_CONNECT_DELAY_MILLIS)
                        if (connected.get()) return@submit SocketConnectAttempt()

                        candidate = socketFactory()
                        activeSockets.add(candidate)
                        if (connected.get()) {
                            activeSockets.remove(candidate)
                            candidate.close()
                            return@submit SocketConnectAttempt()
                        }

                        val elapsedMillis = (System.nanoTime() - startedAtNanos) / 1_000_000L
                        val remainingMillis = (SOCKET_CONNECT_TIMEOUT_MILLIS - elapsedMillis).toInt()
                        if (remainingMillis <= 0) throw SocketTimeoutException("IMAP server connection timed out")

                        val addressTimeoutMillis = if (addresses.size == 1) {
                            remainingMillis
                        } else {
                            minOf(remainingMillis, SOCKET_ADDRESS_CONNECT_TIMEOUT_MILLIS)
                        }
                        candidate.connect(InetSocketAddress(address, port), addressTimeoutMillis)
                        if (connected.compareAndSet(false, true)) {
                            activeSockets.remove(candidate)
                            SocketConnectAttempt(socket = candidate)
                        } else {
                            activeSockets.remove(candidate)
                            candidate.close()
                            SocketConnectAttempt()
                        }
                    } catch (exception: InterruptedException) {
                        Thread.currentThread().interrupt()
                        closeSocket(candidate, activeSockets)
                        SocketConnectAttempt(failure = IOException("IMAP connection attempt was interrupted", exception))
                    } catch (exception: IOException) {
                        closeSocket(candidate, activeSockets)
                        SocketConnectAttempt(failure = exception)
                    }
                }
            }

            var lastFailure: IOException? = null
            var timeoutFailure: SocketTimeoutException? = null
            var completedAttempts = 0
            try {
                while (completedAttempts < orderedAddresses.size) {
                    val elapsedMillis = (System.nanoTime() - startedAtNanos) / 1_000_000L
                    val remainingMillis = (SOCKET_CONNECT_TIMEOUT_MILLIS - elapsedMillis).toInt()
                    if (remainingMillis <= 0) break
                    val future = completion.poll(remainingMillis.toLong(), TimeUnit.MILLISECONDS) ?: break
                    completedAttempts++
                    val attempt = future.get()
                    attempt.socket?.let { return it }
                    attempt.failure?.let { exception ->
                        if (lastFailure == null) lastFailure = exception else lastFailure.addSuppressed(exception)
                        if (exception is SocketTimeoutException) timeoutFailure = exception
                    }
                }

                throw timeoutFailure ?: lastFailure ?: SocketTimeoutException("IMAP server connection timed out")
            } catch (exception: InterruptedException) {
                Thread.currentThread().interrupt()
                throw IOException("IMAP server connection was interrupted", exception)
            } finally {
                connected.set(true)
                activeSockets.forEach { socket ->
                    try {
                        socket.close()
                    } catch (_: IOException) {
                    }
                }
                futures.forEach { it.cancel(true) }
                executor.shutdownNow()
            }
        }

        private fun closeSocket(socket: Socket?, activeSockets: MutableSet<Socket>) {
            if (socket == null) return
            activeSockets.remove(socket)
            try {
                socket.close()
            } catch (_: IOException) {
            }
        }

        private fun createTlsSocket(host: String, port: Int): Socket {
            val tcpSocket = createPlainSocket(host, port)
            try {
                return (SSLSocketFactory.getDefault() as SSLSocketFactory)
                    .createSocket(tcpSocket, host, port, true)
                    .let { it as SSLSocket }
                    .apply {
                    configureTls(this)
                    soTimeout = SOCKET_TIMEOUT_MILLIS
                    tcpNoDelay = true
                    startHandshake()
                }
            } catch (exception: Exception) {
                tcpSocket.close()
                throw exception
            }
        }

        private fun configureTls(socket: SSLSocket) {
            val parameters: SSLParameters = socket.sslParameters
            parameters.endpointIdentificationAlgorithm = "HTTPS"
            socket.sslParameters = parameters
        }
    }
}

private data class SocketConnectAttempt(
    val socket: Socket? = null,
    val failure: IOException? = null,
)

internal open class ImapProtocolException(message: String) : IOException(message)

internal class ImapAuthenticationException(
    val status: String,
    serverResponse: String? = null,
) : ImapProtocolException(
    "IMAP server rejected authentication with status $status" +
        authenticationResponseCode(serverResponse)?.let { " ($it)" }.orEmpty() +
        googleOAuthStatus(serverResponse)?.let { " (Google OAuth status $it)" }.orEmpty(),
) {
    val responseCode: String? = authenticationResponseCode(serverResponse)
    val googleOAuthStatus: String? = googleOAuthStatus(serverResponse)
}

private fun authenticationResponseCode(response: String?): String? =
    AUTHENTICATION_RESPONSE_CODE.find(response.orEmpty())?.groupValues?.get(1)?.uppercase(Locale.ROOT)

private fun googleOAuthStatus(response: String?): String? =
    GOOGLE_OAUTH_STATUS.find(response.orEmpty())?.groupValues?.get(1)

private val AUTHENTICATION_RESPONSE_CODE = Regex("""\[((?:AUTHENTICATIONFAILED|AUTHORIZATIONFAILED|PRIVACYREQUIRED))(?=\]|\s)""", RegexOption.IGNORE_CASE)
private val GOOGLE_OAUTH_STATUS = Regex("""[\"']status[\"']\s*:\s*[\"']?(\d{3})\b""", RegexOption.IGNORE_CASE)
