package top.shotaro.keel.data.mail

import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SmtpMultiAddressSocketFactoryTest {
    @Test
    fun interleavesIPv4AndIPv6Addresses() {
        val v61 = InetAddress.getByName("2001:db8::1")
        val v62 = InetAddress.getByName("2001:db8::2")
        val v41 = InetAddress.getByName("192.0.2.1")
        val v42 = InetAddress.getByName("192.0.2.2")

        val input = arrayOf(v61, v62, v41, v42)
        val interleaved = interleaveAddresses(input)

        assertEquals(listOf(v41, v61, v42, v62), interleaved.toList())
    }

    @Test
    fun retriesAnotherResolvedAddressWhenFirstAddressTimesOut() {
        val addresses = arrayOf(InetAddress.getByName("192.0.2.1"), InetAddress.getByName("127.0.0.1"))
        val sockets = mutableListOf<FakeConnectSocket>()

        val connectedSocket = connectSmtpToAnyAddress(addresses, 465, {
            FakeConnectSocket(shouldTimeout = sockets.isEmpty()).also(sockets::add)
        })

        assertSame(sockets[1], connectedSocket)
        assertEquals(addresses[0], sockets[0].connectedAddress)
        assertEquals(addresses[1], sockets[1].connectedAddress)
        assertTrue(sockets[0].isClosedByFake)
        assertTrue(sockets[0].connectTimeoutMillis <= 5_000)
    }

    @Test
    fun reportsTimeoutWhenAllResolvedAddressesTimeOut() {
        val addresses = arrayOf(InetAddress.getByName("192.0.2.1"), InetAddress.getByName("192.0.2.2"))
        var attempts = 0

        try {
            connectSmtpToAnyAddress(addresses, 465, socketFactory = {
                attempts++
                FakeConnectSocket(shouldTimeout = true)
            })
            throw AssertionError("Expected socket connection timeout")
        } catch (_: SocketTimeoutException) {
            assertEquals(addresses.size, attempts)
        }
    }

    private class FakeConnectSocket(private val shouldTimeout: Boolean) : Socket() {
        var connectedAddress: InetAddress? = null
        var connectTimeoutMillis: Int = 0
        var isClosedByFake: Boolean = false

        override fun connect(endpoint: SocketAddress?, timeout: Int) {
            connectedAddress = (endpoint as InetSocketAddress).address
            connectTimeoutMillis = timeout
            if (shouldTimeout) throw SocketTimeoutException()
        }

        override fun close() {
            isClosedByFake = true
        }
    }
}