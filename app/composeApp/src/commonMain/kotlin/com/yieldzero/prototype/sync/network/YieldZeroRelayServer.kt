package com.yieldzero.prototype.sync.network

import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Zero-Database, RAM-Only E2EE Relay Server for YieldZero.
 *
 * Guarantees:
 * 1. Zero disk storage, zero SQLite, zero logs of productivity content.
 * 2. Only forwards opaque bytes between paired sockets using 32-byte routing tokens.
 * 3. Supports pairing rendezvous by SHA-256(pairingCode) and sync channels by channel token.
 */
class YieldZeroRelayServer(
    val port: Int = 58422
) {
    private var serverSocket: ServerSocket? = null
    private val isRunning = AtomicBoolean(false)
    private val executor = Executors.newCachedThreadPool()

    // Key: Hex string of 32-byte routing token -> waiting Socket
    private val waitingChannels = ConcurrentHashMap<String, Socket>()

    fun start() {
        if (!isRunning.compareAndSet(false, true)) return
        val ss = ServerSocket(port)
        serverSocket = ss

        executor.execute {
            while (isRunning.get() && !ss.isClosed) {
                try {
                    val clientSocket = ss.accept()
                    clientSocket.tcpNoDelay = true
                    executor.execute { handleClient(clientSocket) }
                } catch (_: Exception) {
                    break
                }
            }
        }
    }

    fun stop() {
        if (!isRunning.compareAndSet(true, false)) return
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        waitingChannels.values.forEach { socket ->
            try { socket.close() } catch (_: Exception) {}
        }
        waitingChannels.clear()
        executor.shutdownNow()
    }

    val actualPort: Int
        get() = serverSocket?.localPort ?: port

    private fun handleClient(socket: Socket) {
        try {
            val inp = socket.getInputStream()
            val out = socket.getOutputStream()

            val mode = inp.read()
            if (mode < 0) {
                socket.close()
                return
            }

            val tokenBytes = ByteArray(32)
            var readTotal = 0
            while (readTotal < 32) {
                val n = inp.read(tokenBytes, readTotal, 32 - readTotal)
                if (n < 0) {
                    socket.close()
                    return
                }
                readTotal += n
            }

            val tokenKey = tokenBytes.joinToString("") { "%02x".format(it) }

            val waitingPeer = waitingChannels.remove(tokenKey)
            if (waitingPeer == null || waitingPeer.isClosed) {
                // Register as waiting peer
                waitingChannels[tokenKey] = socket
                out.write(0x00) // 0x00 = WAITING_FOR_PEER
                out.flush()
            } else {
                // Matched! Notify both and bridge
                val peerOut = waitingPeer.getOutputStream()
                out.write(0x01) // 0x01 = PEER_CONNECTED
                out.flush()

                peerOut.write(0x01)
                peerOut.flush()

                bridgeSockets(socket, waitingPeer)
            }
        } catch (_: Exception) {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun bridgeSockets(a: Socket, b: Socket) {
        val forwardAtoB = Runnable {
            pipeStream(a.getInputStream(), b.getOutputStream(), a, b)
        }
        val forwardBtoA = Runnable {
            pipeStream(b.getInputStream(), a.getOutputStream(), b, a)
        }
        executor.execute(forwardAtoB)
        executor.execute(forwardBtoA)
    }

    private fun pipeStream(inp: InputStream, out: OutputStream, socket1: Socket, socket2: Socket) {
        val buffer = ByteArray(8192)
        try {
            while (isRunning.get() && !socket1.isClosed && !socket2.isClosed) {
                val n = inp.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                out.flush()
            }
        } catch (_: Exception) {}
        finally {
            try { socket1.close() } catch (_: Exception) {}
            try { socket2.close() } catch (_: Exception) {}
        }
    }

    companion object {
        @JvmStatic
        fun main(args: Array<String>) {
            val port = args.firstOrNull()?.toIntOrNull() ?: 58422
            val server = YieldZeroRelayServer(port)
            server.start()
            println("[YieldZeroRelayServer] Listening on port $port (RAM-only, zero persistence, E2EE only)...")
            Runtime.getRuntime().addShutdownHook(Thread {
                println("[YieldZeroRelayServer] Shutting down...")
                server.stop()
            })
            Thread.currentThread().join()
        }
    }
}
