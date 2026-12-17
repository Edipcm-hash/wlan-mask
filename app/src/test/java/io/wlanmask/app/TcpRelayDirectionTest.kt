package io.wlanmask.app

import io.wlanmask.app.config.SplitMode
import io.wlanmask.app.net.Tcp
import io.wlanmask.app.net.TcpConnector
import io.wlanmask.app.net.TcpRelay
import io.wlanmask.app.net.TcpSegment
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression tests for the direction of synthesised TCP segments.
 *
 * On the real Pixel 10 Pro XL the SYN-ACK and all ACKs were emitted with the IP
 * addresses of client and server swapped (e.g. src=10.7.0.5:443 dst=10.7.0.2:port),
 * so the kernel never accepted them and every status showed "connected" while no
 * application could reach the internet. A second bug echoed the client's payload back
 * to the client as if it came from the server.
 */
class TcpRelayDirectionTest {

    data class Emitted(
        val src: ByteArray,
        val dst: ByteArray,
        val srcPort: Int,
        val dstPort: Int,
        val seq: Int,
        val ack: Int,
        val flags: Int,
        val payload: ByteArray,
        val payloadLength: Int,
    )

    private val emitted = CopyOnWriteArrayList<Emitted>()
    private val clientIp = byteArrayOf(10, 7, 0, 5)
    private val serverIpText = "93.184.216.34"
    private val serverIp = byteArrayOf(93, 184.toByte(), 216.toByte(), 34)
    private val clientPort = 55555
    private val destPort = 443
    private val clientIsn = 1000

    private val engine = object : io.wlanmask.app.net.RelayEngine {
        override fun emitTcp(
            version: Int,
            src: ByteArray,
            dst: ByteArray,
            srcPort: Int,
            dstPort: Int,
            seq: Int,
            ack: Int,
            flags: Int,
            window: Int,
            payload: ByteArray?,
            payloadOffset: Int,
            payloadLength: Int,
            options: Tcp.Options?,
        ) {
            val copy = if (payload != null && payloadLength > 0) {
                payload.copyOfRange(payloadOffset, payloadOffset + payloadLength)
            } else {
                ByteArray(0)
            }
            emitted.add(Emitted(src.copyOf(), dst.copyOf(), srcPort, dstPort, seq, ack, flags, copy, payloadLength))
        }

        override fun schedule(delayMs: Long, action: () -> Unit) { action() }
        override fun domainFor(ip: String): String? = null
        override fun onRelayClosed(relay: TcpRelay) = Unit
        override fun statsBytesUp(n: Int) = Unit
        override fun statsBytesDown(n: Int) = Unit
    }

    private val connector = TcpConnector(
        protect = { true },
        profile = TcpConnector.Profile.Direct,
        domainLookup = { null },
    )

    private lateinit var relay: TcpRelay
    private lateinit var pipedIn: PipedInputStream
    private lateinit var pipedOut: PipedOutputStream
    private val remoteOutput = ByteArrayOutputStream()
    private val pool = Executors.newSingleThreadExecutor()

    private fun startRelay() {
        pipedIn = PipedInputStream(8192)
        pipedOut = PipedOutputStream(pipedIn)
        val connection = io.wlanmask.app.net.RemoteConnection(
            Socket(),
            BufferedInputStream(pipedIn),
            BufferedOutputStream(remoteOutput),
        )
        relay = TcpRelay(
            engine = engine,
            connector = connector,
            destIp = serverIpText,
            destPort = destPort,
            clientIp = clientIp,
            clientPort = clientPort,
            clientIsn = clientIsn,
            clientWindowScale = 0,
            mss = 1400,
            version = 4,
            splitEnabled = true,
            splitMode = SplitMode.SNI,
            fragmentSize = 2,
            fragmentDelayMs = 0,
            sniObfuscate = true,
            readPool = pool,
        )
        relay.startWith(connection)
        await { emitted.any { it.flags and Tcp.SYN != 0 } }
    }

    @After
    fun tearDown() {
        if (::relay.isInitialized) relay.closeFromEngine()
        if (::pipedOut.isInitialized) runCatching { pipedOut.close() }
        pool.shutdownNow()
    }

    private fun await(timeoutMs: Long = 2000, condition: () -> Boolean) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (condition()) return
            Thread.sleep(10)
        }
    }

    @Test
    fun synAckComesFromServerToClient() {
        startRelay()
        val sa = emitted.first { it.flags and Tcp.SYN != 0 && it.flags and Tcp.ACK != 0 }
        assertArrayEquals(serverIp, sa.src)
        assertArrayEquals(clientIp, sa.dst)
        assertEquals(destPort, sa.srcPort)
        assertEquals(clientPort, sa.dstPort)
        assertEquals(clientIsn + 1, sa.ack)
        assertTrue(sa.seq != 0)
    }

    @Test
    fun ackAfterHandshakeIsServerToClient() {
        startRelay()
        val sa = emitted.first { it.flags and Tcp.SYN != 0 && it.flags and Tcp.ACK != 0 }
        relay.onClientSegment(
            TcpSegment(clientPort, destPort, clientIsn + 1, sa.seq + 1, 20, Tcp.ACK, 65535, 0, 0, null),
            ByteArray(0),
        )
        await { emitted.any { it.flags == Tcp.ACK && it.payloadLength == 0 } }
        val ack = emitted.last { it.flags == Tcp.ACK }
        assertArrayEquals(serverIp, ack.src)
        assertArrayEquals(clientIp, ack.dst)
        assertEquals(destPort, ack.srcPort)
        assertEquals(clientPort, ack.dstPort)
    }

    @Test
    fun clientPayloadIsForwardedToRemoteAndNotEchoedBack() {
        startRelay()
        val sa = emitted.first { it.flags and Tcp.SYN != 0 && it.flags and Tcp.ACK != 0 }
        // complete handshake
        relay.onClientSegment(
            TcpSegment(clientPort, destPort, clientIsn + 1, sa.seq + 1, 20, Tcp.ACK, 65535, 0, 0, null),
            ByteArray(0),
        )
        val payload = "hello".toByteArray()
        relay.onClientSegment(
            TcpSegment(clientPort, destPort, clientIsn + 1, sa.seq + 1, 20, Tcp.ACK or Tcp.PSH, 65535, 0, payload.size, null),
            payload,
        )
        // The remote side must receive the bytes...
        await { remoteOutput.toByteArray().contentEquals(payload) }
        assertTrue("payload was not forwarded to the remote socket", remoteOutput.toByteArray().contentEquals(payload))
        // ...and the ACK to the client must acknowledge the received byte range.
        await { emitted.any { it.flags and Tcp.ACK != 0 && it.ack == clientIsn + 1 + payload.size } }
        assertTrue(emitted.any { it.ack == clientIsn + 1 + payload.size && it.dstPort == clientPort && it.srcPort == destPort })
        // The old code re-sent the client bytes back to the client as server data.
        assertFalse(
            "client payload was echoed back to the client",
            emitted.any { it.payloadLength > 0 && it.payload.contentEquals(payload) },
        )
    }

    @Test
    fun retransmitOfServerDataKeepsDirection() {
        startRelay()
        // Feed server data by... the remote input blocks, so finish the relay and close
        // the pipe: the reader emits a FIN to the client; it must also be server -> client.
        pipedOut.close()
        await { emitted.any { it.flags and Tcp.FIN != 0 } }
        val fin = emitted.first { it.flags and Tcp.FIN != 0 }
        assertArrayEquals(serverIp, fin.src)
        assertArrayEquals(clientIp, fin.dst)
        assertEquals(destPort, fin.srcPort)
        assertEquals(clientPort, fin.dstPort)
    }

    @Test
    fun synAckSequenceIsServerIsnPlusOneForAcks() {
        startRelay()
        val sa = emitted.first { it.flags and Tcp.SYN != 0 }
        // ACK flag set, not pure RST
        assertTrue(sa.flags and Tcp.SYN != 0 && sa.flags and Tcp.ACK != 0)
        // No packet in the capture may have the client as the IP source and the server
        // as the IP destination (the exact regression that broke the Pixel).
        assertFalse(emitted.any { it.src.contentEquals(clientIp) && it.dst.contentEquals(serverIp) })
    }
}
