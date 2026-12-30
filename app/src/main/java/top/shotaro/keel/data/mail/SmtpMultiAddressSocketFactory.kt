package top.shotaro.keel.data.mail

import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.SocketFactory
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class SmtpMultiAddressSocketFactory : SocketFactory() {
    override fun createSocket(): Socket = Socket()

    override fun createSocket(host: String, port: Int): Socket =
        connectSmtpToAnyAddress(InetAddress.getAllByName(host), port)

    override fun createSocket(host: String, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        connectSmtpToAnyAddress(
            InetAddress.getAllByName(host),
            port,
            localAddress = localAddress,
            localPort = localPort,
        )

    override fun createSocket(address: InetAddress, port: Int): Socket =
        connectSmtpToAnyAddress(arrayOf(address), port)

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        connectSmtpToAnyAddress(arrayOf(address), port, localAddress = localAddress, localPort = localPort)
}

class SmtpMultiAddressSSLSocketFactory : SSLSocketFactory() {
    private val delegate: SSLSocketFactory
        get() = getDefault() as SSLSocketFactory

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites
    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(): Socket = Socket()

    override fun createSocket(host: String, port: Int): Socket =
        createTlsSocket(host, port)

    override fun createSocket(host: String, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        createTlsSocket(host, port, localAddress, localPort)

    override fun createSocket(address: InetAddress, port: Int): Socket =
        createTlsSocket(address.hostAddress ?: address.hostName, port)

    override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
        createTlsSocket(address.hostAddress ?: address.hostName, port, localAddress, localPort)

    override fun createSocket(socket: Socket, host: String, port: Int, autoClose: Boolean): Socket =
        delegate.createSocket(socket, host, port, autoClose)

    private fun createTlsSocket(
        host: String,
        port: Int,
        localAddress: InetAddress? = null,
        localPort: Int = 0,
    ): Socket {
        val tcpSocket = connectSmtpToAnyAddress(
            InetAddress.getAllByName(host),
            port,
            localAddress = localAddress,
            localPort = localPort,
        )
        try {
            val sslSocket = delegate.createSocket(tcpSocket, host, port, true) as SSLSocket
            val params = sslSocket.sslParameters
            params.endpointIdentificationAlgorithm = "HTTPS"
            sslSocket.sslParameters = params
            sslSocket.startHandshake()
            return sslSocket
        } catch (exception: Exception) {
            try {
                tcpSocket.close()
            } catch (_: IOException) {
            }
            throw exception
        }
    }
}

internal fun interleaveAddresses(addresses: Array<InetAddress>): Array<InetAddress> {
    if (addresses.size <= 1) return addresses
    val v4 = addresses.filterIsInstance<Inet4Address>()
    val v6 = addresses.filterIsInstance<Inet6Address>()
    val other = addresses.filter { it !is Inet4Address && it !is Inet6Address }

    val result = mutableListOf<InetAddress>()
    var i = 0
    var j = 0
    while (i < v4.size || j < v6.size) {
        if (i < v4.size) result.add(v4[i++])
        if (j < v6.size) result.add(v6[j++])
    }
    result.addAll(other)
    return result.toTypedArray()
}

internal fun connectSmtpToAnyAddress(
    addresses: Array<InetAddress>,
    port: Int,
    socketFactory: () -> Socket = ::Socket,
    localAddress: InetAddress? = null,
    localPort: Int = 0,
): Socket {
    if (addresses.isEmpty()) throw SocketTimeoutException("SMTP host resolved to no addresses")

    val orderedAddresses = interleaveAddresses(addresses)
    if (orderedAddresses.size == 1) {
        val address = orderedAddresses[0]
        val socket = socketFactory()
        try {
            if (localAddress != null || localPort != 0) {
                socket.bind(InetSocketAddress(localAddress, localPort))
            }
            socket.connect(InetSocketAddress(address, port), SOCKET_CONNECT_TIMEOUT_MILLIS)
            socket.tcpNoDelay = true
            return socket
        } catch (exception: IOException) {
            try {
                socket.close()
            } catch (closeException: IOException) {
                exception.addSuppressed(closeException)
            }
            throw exception
        }
    }

    val startedAtNanos = System.nanoTime()
    val connected = AtomicBoolean(false)
    val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
    val executor = Executors.newFixedThreadPool(minOf(orderedAddresses.size, MAX_PARALLEL_SOCKET_ATTEMPTS))
    val completion = ExecutorCompletionService<SmtpSocketConnectAttempt>(executor)
    val futures = orderedAddresses.mapIndexed { index, address ->
        completion.submit {
            var candidate: Socket? = null
            try {
                if (index > 0) Thread.sleep(index * SOCKET_ADDRESS_CONNECT_DELAY_MILLIS)
                if (connected.get()) return@submit SmtpSocketConnectAttempt()

                candidate = socketFactory()
                activeSockets.add(candidate)
                if (connected.get()) {
                    activeSockets.remove(candidate)
                    candidate.close()
                    return@submit SmtpSocketConnectAttempt()
                }

                if (localAddress != null || localPort != 0) {
                    candidate.bind(InetSocketAddress(localAddress, localPort))
                }

                val elapsedMillis = (System.nanoTime() - startedAtNanos) / 1_000_000L
                val remainingMillis = (SOCKET_CONNECT_TIMEOUT_MILLIS - elapsedMillis).toInt()
                if (remainingMillis <= 0) throw SocketTimeoutException("SMTP server connection timed out")

                val addressTimeoutMillis = minOf(remainingMillis, SOCKET_ADDRESS_CONNECT_TIMEOUT_MILLIS)
                candidate.connect(InetSocketAddress(address, port), addressTimeoutMillis)
                candidate.tcpNoDelay = true

                if (connected.compareAndSet(false, true)) {
                    activeSockets.remove(candidate)
                    SmtpSocketConnectAttempt(socket = candidate)
                } else {
                    activeSockets.remove(candidate)
                    candidate.close()
                    SmtpSocketConnectAttempt()
                }
            } catch (exception: InterruptedException) {
                Thread.currentThread().interrupt()
                closeSocket(candidate, activeSockets)
                SmtpSocketConnectAttempt(failure = IOException("SMTP connection attempt was interrupted", exception))
            } catch (exception: IOException) {
                closeSocket(candidate, activeSockets)
                SmtpSocketConnectAttempt(failure = exception)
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

        throw timeoutFailure ?: lastFailure ?: SocketTimeoutException("SMTP server connection timed out")
    } catch (exception: InterruptedException) {
        Thread.currentThread().interrupt()
        throw IOException("SMTP server connection was interrupted", exception)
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

private data class SmtpSocketConnectAttempt(
    val socket: Socket? = null,
    val failure: IOException? = null,
)

private const val SOCKET_CONNECT_TIMEOUT_MILLIS = 15_000
private const val SOCKET_ADDRESS_CONNECT_TIMEOUT_MILLIS = 5_000
private const val SOCKET_ADDRESS_CONNECT_DELAY_MILLIS = 250L
private const val MAX_PARALLEL_SOCKET_ATTEMPTS = 8
