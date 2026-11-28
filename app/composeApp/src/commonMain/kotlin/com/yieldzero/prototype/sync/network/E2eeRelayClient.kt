package com.yieldzero.prototype.sync.network

import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket

data class RelayConnection(
    val socket: Socket,
    val isFirstWaiter: Boolean
)

class E2eeRelayClient(
    val relayHost: String,
    val relayPort: Int,
    val connectTimeoutMs: Int = 3000
) {
    /**
     * Connects to YieldZeroRelayServer using an opaque 32-byte routing token.
     * Mode: 0x01 = Register Rendezvous (Initiator), 0x02 = Join Rendezvous (Follower), 0x03 = Peer Sync Channel
     */
    fun openRelayChannel(mode: Byte, routingToken32: ByteArray): RelayConnection {
        require(routingToken32.size == 32) { "Routing token must be exactly 32 bytes (e.g. SHA-256)" }
        val socket = Socket()
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(relayHost, relayPort), connectTimeoutMs)

        val out = socket.getOutputStream()
        out.write(mode.toInt())
        out.write(routingToken32)
        out.flush()

        val inp = socket.getInputStream()
        val status = inp.read()
        if (status < 0) {
            socket.close()
            throw IllegalStateException("Relay server closed connection before rendezvous was established")
        }

        return when (status) {
            0x00 -> {
                // First waiter! Block reading until 0x01 arrives (peer joined)
                val peerStatus = inp.read()
                if (peerStatus != 0x01) {
                    socket.close()
                    throw IllegalStateException("Expected 0x01 when peer joined, but got $peerStatus")
                }
                RelayConnection(socket, isFirstWaiter = true)
            }
            0x01 -> {
                // Peer is already waiting and matched!
                RelayConnection(socket, isFirstWaiter = false)
            }
            else -> {
                socket.close()
                throw IllegalStateException("Unexpected relay status: $status")
            }
        }
    }
}
