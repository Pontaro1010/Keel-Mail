package top.shotaro.keel.data.mail.imap

import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import top.shotaro.keel.data.preferences.MailAuthType
import top.shotaro.keel.data.preferences.MailAccountSettings
import top.shotaro.keel.data.preferences.TransportSecurity
import top.shotaro.keel.domain.mail.MailFolderRole

class ImapWireSessionTest {
    @Test
    fun serializesUidSetsAndRejectsInvalidUids() {
        assertEquals("12,10,11", imapUidSet(listOf(12, 10, 12, 11)))
        assertTrue(runCatching { imapUidSet(emptyList()) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { imapUidSet(listOf(12, 0)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun keepsOnlyAuthenticationResponseCodeFromServerRejection() {
        val exception = ImapAuthenticationException(
            "NO",
            "K2 NO [AUTHENTICATIONFAILED] Invalid credentials for user@example.test",
        )

        assertEquals("AUTHENTICATIONFAILED", exception.responseCode)
        assertTrue(exception.message.orEmpty().contains("AUTHENTICATIONFAILED"))
        assertFalse(exception.message.orEmpty().contains("Invalid credentials"))
        assertFalse(exception.message.orEmpty().contains("user@example.test"))
    }

    @Test
    fun reportsUntaggedAuthenticationRejectionAsNoInsteadOfInvalid() {
        ServerSocket(0).use { server ->
            val serverResult = CompletableFuture<Unit>()
            val serverThread = Thread {
                try {
                    server.accept().use { socket ->
                        val input = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                        val output = socket.getOutputStream()
                        fun sendLine(value: String) {
                            output.write("$value\r\n".toByteArray(StandardCharsets.US_ASCII))
                            output.flush()
                        }
                        sendLine("* OK IMAP ready")
                        assertEquals("K1 CAPABILITY", input.readLine())
                        sendLine("* CAPABILITY IMAP4rev1 AUTH=PLAIN")
                        sendLine("K1 OK capability complete")
                        assertEquals("K2 AUTHENTICATE PLAIN", input.readLine())
                        sendLine("* BYE [AUTHENTICATIONFAILED] Invalid credentials")
                    }
                    serverResult.complete(Unit)
                } catch (exception: Exception) {
                    serverResult.completeExceptionally(exception)
                }
            }.apply { start() }

            val session = ImapWireSession(
                Socket("127.0.0.1", server.localPort).apply { soTimeout = 5_000 },
                "localhost",
                server.localPort,
            )
            try {
                try {
                    session.initialize(account(server.localPort), "secret")
                    throw AssertionError("Expected authentication rejection")
                } catch (expected: ImapAuthenticationException) {
                    assertEquals("NO", expected.status)
                    assertEquals("AUTHENTICATIONFAILED", expected.responseCode)
                }
                serverResult.get(5, TimeUnit.SECONDS)
            } finally {
                session.close()
                serverThread.join(5_000)
            }
        }
    }

    @Test
    fun keepsGoogleOAuthFailureStatusWithoutExposingChallengeContents() {
        ServerSocket(0).use { server ->
            val serverResult = CompletableFuture<Unit>()
            val serverThread = Thread {
                try {
                    server.accept().use { socket ->
                        val input = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
                        val output = socket.getOutputStream()
                        fun sendLine(value: String) {
                            output.write("$value\r\n".toByteArray(StandardCharsets.US_ASCII))
                            output.flush()
                        }
                        sendLine("* OK IMAP ready")
                        assertEquals("K1 CAPABILITY", input.readLine())
                        sendLine("* CAPABILITY IMAP4rev1 AUTH=XOAUTH2")
                        sendLine("K1 OK capability complete")
                        val authCommand = requireNotNull(input.readLine())
                        assertTrue(authCommand.startsWith("K2 AUTHENTICATE XOAUTH2 "))
                        val authPayload = authCommand.substringAfter("XOAUTH2 ")
                        val decodedPayload = String(
                            java.util.Base64.getDecoder().decode(authPayload),
                            StandardCharsets.UTF_8,
                        )
                        assertTrue(decodedPayload.contains("user=user@example.test"))
                        assertTrue(decodedPayload.contains("auth=Bearer access-token"))
                        val challenge = """{"status":"401","schemes":"Bearer","scope":"https://mail.google.com/"}"""
                        sendLine("+ ${java.util.Base64.getEncoder().encodeToString(challenge.toByteArray(StandardCharsets.UTF_8))}")
                        assertEquals("", input.readLine())
                        sendLine("K2 NO [AUTHENTICATIONFAILED] OAuth credentials rejected")
                    }
                    serverResult.complete(Unit)
                } catch (exception: Exception) {
                    serverResult.completeExceptionally(exception)
                }
            }.apply { start() }

            val session = ImapWireSession(
                Socket("127.0.0.1", server.localPort).apply { soTimeout = 5_000 },
                "localhost",
                server.localPort,
            )
            try {
                try {
                    session.initialize(
                        account(server.localPort).copy(authType = MailAuthType.GMAIL_OAUTH),
                        "access-token",
                    )
                    throw AssertionError("Expected OAuth authentication rejection")
                } catch (expected: ImapAuthenticationException) {
                    assertEquals("NO", expected.status)
                    assertEquals("401", expected.googleOAuthStatus)
                    assertTrue(expected.message.orEmpty().contains("Google OAuth status 401"))
                    assertFalse(expected.message.orEmpty().contains("https://mail.google.com/"))
                    assertFalse(expected.message.orEmpty().contains("access-token"))
                }
                serverResult.get(5, TimeUnit.SECONDS)
            } finally {
                session.close()
                serverThread.join(5_000)
            }
        }
    }

    @Test
    fun retriesAnotherResolvedAddressWhenFirstAddressTimesOut() {
        val addresses = arrayOf(InetAddress.getByName("192.0.2.1"), InetAddress.getByName("127.0.0.1"))
        val sockets = Collections.synchronizedList(mutableListOf<FakeConnectSocket>())
        val socketNumber = AtomicInteger()

        val connectedSocket = ImapWireSession.connectToAnyAddress(addresses, 993) {
            FakeConnectSocket(shouldTimeout = socketNumber.getAndIncrement() == 0).also(sockets::add)
        }

        assertSame(sockets[1], connectedSocket)
        assertEquals(addresses[0], sockets[0].connectedAddress)
        assertEquals(addresses[1], sockets[1].connectedAddress)
        assertTrue(sockets[0].isClosed)
        assertTrue(sockets[0].connectTimeoutMillis <= 5_000)
    }

    @Test
    fun connectsToAnotherResolvedAddressWithoutWaitingForFirstAddressTimeout() {
        val addresses = arrayOf(InetAddress.getByName("192.0.2.1"), InetAddress.getByName("127.0.0.1"))
        val reachableAddressConnected = CountDownLatch(1)
        var connectedAddress: InetAddress? = null
        var reachableSocket: Socket? = null
        val startedAtNanos = System.nanoTime()

        val socket = ImapWireSession.connectToAnyAddress(addresses, 993) {
            object : Socket() {
                override fun connect(endpoint: SocketAddress?, timeout: Int) {
                    val address = (endpoint as InetSocketAddress).address
                    if (address == addresses[0]) {
                        reachableAddressConnected.await(2, TimeUnit.SECONDS)
                        throw SocketTimeoutException()
                    } else {
                        connectedAddress = address
                        reachableSocket = this
                        reachableAddressConnected.countDown()
                    }
                }
            }
        }

        val elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAtNanos)
        assertEquals(addresses[1], connectedAddress)
        assertSame(reachableSocket, socket)
        assertTrue("Address race took ${elapsedMillis}ms", elapsedMillis < 1_500)
    }

    @Test
    fun reportsTimeoutWhenAllResolvedAddressesTimeOut() {
        val addresses = arrayOf(InetAddress.getByName("192.0.2.1"), InetAddress.getByName("192.0.2.2"))
        var attempts = 0

        try {
            ImapWireSession.connectToAnyAddress(addresses, 993) {
                attempts++
                FakeConnectSocket(shouldTimeout = true)
            }
            throw AssertionError("Expected socket connection timeout")
        } catch (_: SocketTimeoutException) {
            assertEquals(addresses.size, attempts)
        }
    }
    @Test
    fun authenticatesSelectsMailboxAndFetchesMessageLiteral() {
        ServerSocket(0).use { server ->
            val serverResult = CompletableFuture<String>()
            val serverThread = Thread {
                try {
                    server.accept().use { socket ->
                        serverResult.complete(serveExpectedConversation(socket))
                    }

                } catch (exception: Exception) {
                    serverResult.completeExceptionally(exception)
                }
            }.apply { start() }

            val client = Socket("127.0.0.1", server.localPort).apply { soTimeout = 5_000 }
            val session = ImapWireSession(client, "localhost", server.localPort)
            try {
                session.initialize(account(server.localPort), "secret")
                val mailbox = session.selectMailbox("INBOX")
                assertTrue(session.supportsIdle())
                assertTrue(session.idle(5_000))
                val fetched = session.fetchUidRange(10, 12).single()
                val toHeader = session.fetchToHeader(12)

                assertEquals(ImapSelectedMailbox(uidValidity = 77, uidNext = 13), mailbox)
                assertEquals(12L, fetched.uid)
                assertTrue(fetched.isUnread.not())
                assertTrue(fetched.isDeleted)
                assertTrue(String(fetched.rawMessage, StandardCharsets.UTF_8).contains("Subject: test"))
                assertTrue(String(requireNotNull(toHeader), StandardCharsets.UTF_8).contains("To: alias@example.test"))
                session.setUnread(listOf(12, 13), isUnread = true)
                session.deleteUids(listOf(12, 13))
                assertEquals("secret", serverResult.get(5, TimeUnit.SECONDS))
            } finally {
                session.close()
                serverThread.join(5_000)
            }
        }
    }

    @Test
    fun reportsExistsFromNoopWhenServerDoesNotSupportIdle() {
        ServerSocket(0).use { server ->
            val serverResult = CompletableFuture<Unit>()
            val serverThread = Thread {
                try {
                    server.accept().use { socket ->
                        serveNoIdleConversation(socket)
                        serverResult.complete(Unit)
                    }
                } catch (exception: Exception) {
                    serverResult.completeExceptionally(exception)
                }
            }.apply { start() }

            val client = Socket("127.0.0.1", server.localPort).apply { soTimeout = 5_000 }
            val session = ImapWireSession(client, "localhost", server.localPort)
            try {
                session.initialize(
                    account(server.localPort).copy(username = "user\"name@example.test"),
                    "sec\\ret\"word",
                )
                session.selectMailbox("INBOX")

                assertFalse(session.supportsIdle())
                assertTrue(session.noop())
                session.deleteUid(10)
                serverResult.get(5, TimeUnit.SECONDS)
            } finally {
                session.close()
                serverThread.join(5_000)
            }
        }
    }

    @Test
    fun refusesToAuthenticateWhenStarttlsIsNotAdvertised() {
        ServerSocket(0).use { server ->
            val serverResult = CompletableFuture<Unit>()
            val serverThread = Thread {
                try {
                    server.accept().use { socket ->
                        val input = BufferedReader(
                            InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII),
                        )
                        val output = socket.getOutputStream()
                        fun sendLine(value: String) {
                            output.write("$value\r\n".toByteArray(StandardCharsets.US_ASCII))
                            output.flush()
                        }
                        sendLine("* OK IMAP ready")
                        assertEquals("K1 CAPABILITY", input.readLine())
                        sendLine("* CAPABILITY IMAP4rev1 AUTH=PLAIN")
                        sendLine("K1 OK capability complete")
                        assertEquals(null, input.readLine())
                    }
                    serverResult.complete(Unit)
                } catch (exception: Exception) {
                    serverResult.completeExceptionally(exception)
                }
            }.apply { start() }

            val client = Socket("127.0.0.1", server.localPort).apply { soTimeout = 5_000 }
            val session = ImapWireSession(client, "localhost", server.localPort)
            try {
                try {
                    session.initialize(
                        account(server.localPort).copy(imapSecurity = TransportSecurity.STARTTLS),
                        "secret",
                    )
                    throw AssertionError("Expected missing STARTTLS to be rejected")
                } catch (expected: IOException) {
                    assertTrue(expected.message.orEmpty().contains("STARTTLS"))
                }
                session.close()
                serverResult.get(5, TimeUnit.SECONDS)
            } finally {
                session.close()
                serverThread.join(5_000)
            }
        }
    }

    @Test
    fun listsSpecialUseMailboxesAndDecodesModifiedUtf7Names() {
        ServerSocket(0).use { server ->
            val serverResult = CompletableFuture<Unit>()
            val serverThread = Thread {
                try {
                    server.accept().use { socket ->
                        serveMailboxList(socket)
                    }
                    serverResult.complete(Unit)
                } catch (exception: Exception) {
                    serverResult.completeExceptionally(exception)
                }
            }.apply { start() }

            val session = ImapWireSession(
                Socket("127.0.0.1", server.localPort).apply { soTimeout = 5_000 },
                "localhost",
                server.localPort,
            )
            try {
                session.initialize(account(server.localPort), "secret")
                val folders = session.listMailboxes()

                assertEquals(
                    listOf(
                        "INBOX" to MailFolderRole.INBOX,
                        "Sent Items" to MailFolderRole.SENT,
                        "[Gmail]/Spam" to MailFolderRole.SPAM,
                        "Archive" to MailFolderRole.ARCHIVE,
                        "プロジェクト" to MailFolderRole.OTHER,
                    ),
                    folders.map { it.name to it.role },
                )
                assertFalse(folders.last().selectable)
                serverResult.get(5, TimeUnit.SECONDS)
            } finally {
                session.close()
                serverThread.join(5_000)
            }
        }
    }

    private fun serveExpectedConversation(socket: Socket): String {
        val input = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
        val output = socket.getOutputStream()
        fun sendLine(value: String) {
            output.write("$value\r\n".toByteArray(StandardCharsets.US_ASCII))
            output.flush()
        }
        fun expectLine(expected: String) {
            assertEquals(expected, input.readLine())
        }

        sendLine("* OK IMAP ready")
        expectLine("K1 CAPABILITY")
        sendLine("* CAPABILITY IMAP4rev1 AUTH=PLAIN UIDPLUS IDLE")
        sendLine("K1 OK capability complete")

        expectLine("K2 AUTHENTICATE PLAIN")
        sendLine("+")
        val authPayload = input.readLine()
        val authFields = String(java.util.Base64.getDecoder().decode(authPayload), StandardCharsets.UTF_8)
            .split('\u0000')
        assertEquals(listOf("", "user@example.test", "secret"), authFields)
        sendLine("K2 OK authenticated")

        expectLine("K3 SELECT \"INBOX\"")
        sendLine("* 1 EXISTS")
        sendLine("* OK [UIDVALIDITY 77] stable")
        sendLine("* OK [UIDNEXT 13] next")
        sendLine("K3 OK selected")

        expectLine("K4 IDLE")
        sendLine("+ idling")
        sendLine("* 2 EXISTS")
        expectLine("DONE")
        sendLine("K4 OK IDLE terminated")

        expectLine("K5 UID FETCH 10:12 (UID FLAGS BODY.PEEK[])")
        val rawMessage = (
            "From: sender@example.test\r\n" +
                "Subject: test\r\n" +
                "Content-Type: text/plain; charset=UTF-8\r\n\r\nHello\r\n"
            ).toByteArray(StandardCharsets.UTF_8)
        output.write(
            "* 1 FETCH (UID 12 FLAGS (\\Seen \\Deleted) BODY[] {${rawMessage.size}}\r\n"
                .toByteArray(StandardCharsets.US_ASCII),
        )
        output.write(rawMessage)
        output.write(")\r\nK5 OK fetched\r\n".toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        expectLine("K6 UID FETCH 12 (UID BODY.PEEK[HEADER.FIELDS (TO)])")
        val toHeader = "To: alias@example.test\r\n\r\n".toByteArray(StandardCharsets.UTF_8)
        output.write(
            "* 1 FETCH (UID 12 BODY[HEADER.FIELDS (TO)] {${toHeader.size}}\r\n"
                .toByteArray(StandardCharsets.US_ASCII),
        )
        output.write(toHeader)
        output.write(")\r\nK6 OK fetched headers\r\n".toByteArray(StandardCharsets.US_ASCII))
        output.flush()
        expectLine("K7 UID STORE 12,13 -FLAGS.SILENT (\\Seen)")
        sendLine("K7 OK updated")
        expectLine("K8 UID STORE 12,13 +FLAGS.SILENT (\\Deleted)")
        sendLine("K8 OK marked deleted")
        expectLine("K9 UID EXPUNGE 12,13")
        sendLine("K9 OK expunged")
        return "secret"
    }

    private fun serveNoIdleConversation(socket: Socket) {
        val input = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
        val output = socket.getOutputStream()
        fun sendLine(value: String) {
            output.write("$value\r\n".toByteArray(StandardCharsets.US_ASCII))
            output.flush()
        }
        fun expectLine(expected: String) {
            assertEquals(expected, input.readLine())
        }

        sendLine("* OK IMAP ready")
        expectLine("K1 CAPABILITY")
        sendLine("* CAPABILITY IMAP4rev1")
        sendLine("K1 OK capability complete")
        expectLine("K2 LOGIN \"user\\\"name@example.test\" \"sec\\\\ret\\\"word\"")
        sendLine("K2 OK authenticated")
        expectLine("K3 SELECT \"INBOX\"")
        sendLine("* OK [UIDVALIDITY 77] stable")
        sendLine("* OK [UIDNEXT 13] next")
        sendLine("K3 OK selected")
        expectLine("K4 NOOP")
        sendLine("* 2 EXISTS")
        sendLine("K4 OK no changes")
        expectLine("K5 UID STORE 10 +FLAGS.SILENT (\\Deleted)")
        sendLine("K5 OK marked deleted")
    }

    private fun serveMailboxList(socket: Socket) {
        val input = BufferedReader(InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII))
        val output = socket.getOutputStream()
        fun sendLine(value: String) {
            output.write("$value\r\n".toByteArray(StandardCharsets.US_ASCII))
            output.flush()
        }
        fun expectLine(expected: String) {
            assertEquals(expected, input.readLine())
        }

        sendLine("* OK IMAP ready")
        expectLine("K1 CAPABILITY")
        sendLine("* CAPABILITY IMAP4rev1")
        sendLine("K1 OK capability complete")
        expectLine("K2 LOGIN \"user@example.test\" \"secret\"")
        sendLine("K2 OK authenticated")
        expectLine("K3 LIST \"\" \"*\"")
        sendLine("* LIST (\\HasNoChildren \\Inbox) \"/\" \"INBOX\"")
        sendLine("* LIST (\\HasNoChildren \\Sent) \"/\" \"Sent Items\"")
        sendLine("* LIST (\\HasNoChildren \\Junk) \"/\" \"[Gmail]/Spam\"")
        sendLine("* list (\\HasNoChildren \\Archive) \"/\" \"Archive\"")
        sendLine("* LIST (\\Noselect) \"/\" \"${ImapMailboxCodec.encode("プロジェクト")}\"")
        sendLine("K3 OK list complete")
    }

    private fun account(port: Int) = MailAccountSettings(
        id = "account",
        emailAddress = "user@example.test",
        displayName = "User",
        username = "user@example.test",
        imapHost = "localhost",
        imapPort = port,
        imapSecurity = TransportSecurity.SSL_TLS,
        smtpHost = "smtp.example.test",
        smtpPort = 465,
        smtpSecurity = TransportSecurity.SSL_TLS,
    )

    private class FakeConnectSocket(private val shouldTimeout: Boolean) : Socket() {
        var connectedAddress: InetAddress? = null
        var connectTimeoutMillis: Int = 0

        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            connectedAddress = (endpoint as InetSocketAddress).address
            connectTimeoutMillis = timeout
            if (shouldTimeout) throw SocketTimeoutException()
        }
    }
}
