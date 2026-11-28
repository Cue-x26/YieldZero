package com.yieldzero.prototype.sync.network

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.Sync_paired_devices
import com.yieldzero.prototype.sync.crypto.LocalDeviceIdentity
import com.yieldzero.prototype.sync.crypto.PairingPayload
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import com.yieldzero.prototype.sync.engine.*
import com.yieldzero.prototype.sync.pairing.PairingSessionManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.*
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

sealed class SyncState(val displayText: String) {
    object NotPaired : SyncState("Not paired")
    object WaitingForPeer : SyncState("Waiting for peer")
    object Connecting : SyncState("Connecting")
    object Authenticating : SyncState("Authenticating")
    object Connected : SyncState("Connected")
    object Synchronising : SyncState("Synchronising")
    object Synced : SyncState("Synced")
    class PeerUnavailable(val detail: String = "configure relay for cross-network sync") :
        SyncState("Peer unavailable ($detail)")
    class Error(val message: String) : SyncState("Sync error: $message")
}

data class SyncSession(val sessionKey: ByteArray, val peerId: String)

class SyncTransportLayer(
    val localIdentity: LocalDeviceIdentity,
    val databaseService: DatabaseService,
    val syncEngine: SyncEngine,
    val localTcpPort: Int = 58420,
    val localUdpPort: Int = 58421,
    var pairingSessionManager: PairingSessionManager? = null,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
) {
    private val _syncState = MutableStateFlow<SyncState>(SyncState.NotPaired)
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private val _lastSyncTimestamp = MutableStateFlow<Long?>(null)
    val lastSyncTimestamp: StateFlow<Long?> = _lastSyncTimestamp.asStateFlow()

    private val isRunning = AtomicBoolean(false)
    private var tcpServerSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null

    private var relayRendezvousJob: Job? = null
    private var relayRendezvousSocket: Socket? = null
    private var periodicSyncJob: Job? = null

    var configuredRelayUrl: String = ""

    companion object {
        const val PROTOCOL_SYNC_MAGIC: Int = 0x595A5331    // "YZS1"
        const val PROTOCOL_PAIR_MAGIC: Int = 0x595A5031    // "YZP1"
        const val MSG_PAIR_OK: Byte = 0x00
        const val MSG_PAIR_WRONG_CODE: Byte = 0x21
    }

    fun start() {
        if (!isRunning.compareAndSet(false, true)) return
        updateSyncStateBasedOnPairedDevices()
        startTcpListener()
        startUdpDiscoveryResponder()
        startPeriodicSync()
    }

    fun stop() {
        if (!isRunning.compareAndSet(true, false)) return
        onStopPairingAdvertisement()
        periodicSyncJob?.cancel()
        periodicSyncJob = null
        try { tcpServerSocket?.close() } catch (_: Exception) {}
        try { udpSocket?.close() } catch (_: Exception) {}
        scope.cancel()
    }

    @kotlin.jvm.Volatile
    private var pollBackoffMs: Long = 15_000L

    private fun startPeriodicSync() {
        periodicSyncJob?.cancel()
        pollBackoffMs = 15_000L
        periodicSyncJob = scope.launch(Dispatchers.IO) {
            while (isRunning.get()) {
                val paired = databaseService.getPairedDevices()
                if (paired.isEmpty()) {
                    delay(60_000L)
                    continue
                }
                delay(pollBackoffMs)
                if (!isRunning.get()) break
                val state = _syncState.value
                if (state !is SyncState.Synchronising && state !is SyncState.Authenticating) {
                    val synced = try {
                        probeAndSyncNow(isBackgroundPoll = true)
                    } catch (_: Exception) {
                        false
                    }
                    pollBackoffMs = if (synced) {
                        15_000L
                    } else {
                        (pollBackoffMs * 2L).coerceAtMost(120_000L)
                    }
                }
            }
        }
    }

    fun updateSyncStateBasedOnPairedDevices() {
        val paired = databaseService.getPairedDevices()
        if (paired.isEmpty()) {
            _syncState.value = SyncState.NotPaired
        } else {
            _syncState.value = SyncState.WaitingForPeer
        }
    }

    // -------------------------------------------------------------------------
    // 1. Local TCP Listener: Multiplexes Pairing (YZP1) and Sync (YZS1)
    // -------------------------------------------------------------------------

    private fun startTcpListener() {
        scope.launch(Dispatchers.IO) {
            try {
                val ss = ServerSocket()
                ss.reuseAddress = true
                ss.bind(InetSocketAddress("0.0.0.0", localTcpPort))
                tcpServerSocket = ss

                while (isRunning.get() && !ss.isClosed) {
                    val client = try {
                        ss.accept()
                    } catch (_: Exception) {
                        break
                    }
                    client.tcpNoDelay = true
                    scope.launch(Dispatchers.IO) {
                        handleInboundClient(client)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    fun handleInboundClient(socket: Socket) {
        try {
            val din = DataInputStream(socket.getInputStream())
            val magic = din.readInt()
            when (magic) {
                PROTOCOL_PAIR_MAGIC -> handleInboundPairing(socket, din)
                PROTOCOL_SYNC_MAGIC -> handleInboundSync(socket, din)
                else -> socket.close()
            }
        } catch (_: Exception) {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    // -------------------------------------------------------------------------
    // 2. Real Two-Way Authenticated Pairing Bridge (YZP1)
    // -------------------------------------------------------------------------

    fun onStartPairingAdvertisement(payload: PairingPayload) {
        val relayTarget = payload.relayUrl?.ifBlank { null } ?: configuredRelayUrl.ifBlank { null }
        if (relayTarget.isNullOrBlank()) return

        relayRendezvousJob?.cancel()
        relayRendezvousJob = scope.launch(Dispatchers.IO) {
            try {
                val uri = URI(if (!relayTarget.contains("://")) "tcp://$relayTarget" else relayTarget)
                val host = uri.host ?: "127.0.0.1"
                val port = if (uri.port > 0) uri.port else 58422
                val codeNormalized = SyncCrypto.normalizePairingCode(payload.pairingCode)
                val codeHash = SyncCrypto.sha256(codeNormalized.encodeToByteArray())
                val client = E2eeRelayClient(host, port, connectTimeoutMs = 5000)
                val conn = client.openRelayChannel(mode = 0x01, routingToken32 = codeHash)
                relayRendezvousSocket = conn.socket
                handleInboundClient(conn.socket)
            } catch (_: Exception) {}
        }
    }

    fun onStopPairingAdvertisement() {
        relayRendezvousJob?.cancel()
        relayRendezvousJob = null
        try { relayRendezvousSocket?.close() } catch (_: Exception) {}
        relayRendezvousSocket = null
    }

    suspend fun connectAndPair(payload: PairingPayload): Boolean = withContext(Dispatchers.IO) {
        val codeNormalized = SyncCrypto.normalizePairingCode(payload.pairingCode)

        // 1. Try hints from payload
        for (hint in payload.hints) {
            val host = hint.substringBefore(":")
            val port = hint.substringAfter(":", "58420").toIntOrNull() ?: localTcpPort
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, port), 800)
                val success = executeOutboundPairing(socket, payload)
                if (success) return@withContext true
            } catch (_: Exception) {}
        }

        // 2. Try default gateway / local subnet hints
        val gatewayHints = NetworkHints.getGatewayOrPeerHints()
        for (host in gatewayHints) {
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, localTcpPort), 600)
                val success = executeOutboundPairing(socket, payload)
                if (success) return@withContext true
            } catch (_: Exception) {}
        }

        // 2b. Sweep local subnets for any active YieldZero instance
        val localIps = NetworkHints.getLocalIpHints()
        for (localIp in localIps) {
            val base = localIp.substringBeforeLast(".")
            val foundIps = scanSubnetForYieldZero(base, localIp)
            for (host in foundIps) {
                if (host in gatewayHints) continue
                try {
                    val socket = Socket()
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress(host, localTcpPort), 600)
                    val success = executeOutboundPairing(socket, payload)
                    if (success) return@withContext true
                } catch (_: Exception) {}
            }
        }

        // 3. Try Relay Server
        val relayTarget = payload.relayUrl?.ifBlank { null } ?: configuredRelayUrl.ifBlank { null }
        if (relayTarget != null) {
            try {
                val uri = URI(if (!relayTarget.contains("://")) "tcp://$relayTarget" else relayTarget)
                val host = uri.host ?: "127.0.0.1"
                val port = if (uri.port > 0) uri.port else 58422
                val codeHash = SyncCrypto.sha256(codeNormalized.encodeToByteArray())
                val client = E2eeRelayClient(host, port, connectTimeoutMs = 2000)
                val conn = client.openRelayChannel(mode = 0x02, routingToken32 = codeHash)
                val success = executeOutboundPairing(conn.socket, payload)
                if (success) return@withContext true
            } catch (_: Exception) {}
        }

        return@withContext false
    }

    private suspend fun executeOutboundPairing(
        socket: Socket,
        payload: PairingPayload
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            socket.soTimeout = 15000
            val dout = DataOutputStream(socket.getOutputStream())
            val din = DataInputStream(socket.getInputStream())

            // Protocol marker
            dout.writeInt(PROTOCOL_PAIR_MAGIC)

            val codeNormalized = SyncCrypto.normalizePairingCode(payload.pairingCode)
            val isManual = payload.tokenB64.isEmpty()
            val codeOrToken = if (isManual) codeNormalized else payload.tokenB64

            // Challenge signature proving ownership of private key
            val initChallenge = ("PAIR_INIT:" + localIdentity.deviceId + ":" + codeOrToken).encodeToByteArray()
            val initSig = SyncCrypto.sign(localIdentity.ed25519PrivateKey, initChallenge)

            dout.writeUTF(localIdentity.deviceId)
            dout.writeUTF(localIdentity.deviceName)
            dout.write(localIdentity.ed25519PublicKey)
            dout.write(localIdentity.x25519PublicKey)
            dout.writeBoolean(isManual)
            dout.writeUTF(codeOrToken)
            dout.write(initSig)
            dout.flush()

            val respCode = din.readByte()
            if (respCode == MSG_PAIR_WRONG_CODE) {
                pairingSessionManager?.recordFailedAttempt("Pairing code rejected by peer")
                return@withContext false
            }

            val remoteDeviceId = din.readUTF()
            val remoteDeviceName = din.readUTF()
            val remoteEdPub = ByteArray(32)
            din.readFully(remoteEdPub)
            val remoteXPub = ByteArray(32)
            din.readFully(remoteXPub)
            val respSig = ByteArray(64)
            din.readFully(respSig)

            // Verify responder challenge signature
            val respChallenge = ("PAIR_RESP:" + remoteDeviceId + ":" + codeOrToken).encodeToByteArray()
            if (!SyncCrypto.verify(remoteEdPub, respChallenge, respSig)) {
                pairingSessionManager?.recordFailedAttempt("Responder challenge signature invalid")
                return@withContext false
            }

            // If QR payload scanned, verify peer public keys match QR payload
            if (payload.ed25519PkB64.isNotEmpty()) {
                val expectedEdPub = SyncCrypto.fromBase64(payload.ed25519PkB64)
                if (!expectedEdPub.contentEquals(remoteEdPub)) {
                    pairingSessionManager?.recordFailedAttempt("Peer Ed25519 public key does not match QR payload")
                    return@withContext false
                }
            }
            if (payload.x25519PkB64.isNotEmpty()) {
                val expectedXPub = SyncCrypto.fromBase64(payload.x25519PkB64)
                if (!expectedXPub.contentEquals(remoteXPub)) {
                    pairingSessionManager?.recordFailedAttempt("Peer X25519 public key does not match QR payload")
                    return@withContext false
                }
            }

            val mgr = pairingSessionManager ?: return@withContext false
            val tokenBytes = if (payload.tokenB64.isNotEmpty()) {
                SyncCrypto.fromBase64(payload.tokenB64)
            } else {
                SyncCrypto.sha256(codeNormalized.encodeToByteArray())
            }

            val paired = mgr.executeAuthenticatedHandshake(
                peerDeviceId = remoteDeviceId,
                peerDeviceName = remoteDeviceName,
                peerEd25519Pk = remoteEdPub,
                peerX25519Pk = remoteXPub,
                token = tokenBytes,
                isInitiator = true,
                onSendPairDecision = { approved, signature ->
                    dout.writeBoolean(approved)
                    dout.write(signature)
                    dout.flush()
                },
                onReceivePeerDecision = { sas ->
                    val peerApproved = din.readBoolean()
                    val peerSig = ByteArray(64)
                    din.readFully(peerSig)
                    val expectedMsg = ("PAIR_DECISION:" + (if (peerApproved) "ACCEPT:" else "DECLINE:") + sas).encodeToByteArray()
                    val valid = SyncCrypto.verify(remoteEdPub, expectedMsg, peerSig)
                    peerApproved && valid
                }
            )

            if (paired) {
                val remoteIp = (socket.remoteSocketAddress as? InetSocketAddress)?.address?.hostAddress
                    ?: socket.inetAddress?.hostAddress
                if (!remoteIp.isNullOrBlank()) {
                    databaseService.setPeerLastKnownIp(remoteDeviceId, remoteIp)
                }
                updateSyncStateBasedOnPairedDevices()
            }
            return@withContext paired
        } catch (e: Exception) {
            pairingSessionManager?.recordFailedAttempt("Pairing error: ${e.message}")
            return@withContext false
        }
    }

    private fun handleInboundPairing(socket: Socket, din: DataInputStream) {
        scope.launch(Dispatchers.IO) {
            try {
                socket.soTimeout = 15000
                val dout = DataOutputStream(socket.getOutputStream())

                val mgr = pairingSessionManager
                if (mgr == null) {
                    dout.writeByte(MSG_PAIR_WRONG_CODE.toInt())
                    dout.flush()
                    socket.close()
                    return@launch
                }

                // Read initiator handshake
                val remoteDeviceId = din.readUTF()
                val remoteDeviceName = din.readUTF()
                val remoteEdPub = ByteArray(32)
                din.readFully(remoteEdPub)
                val remoteXPub = ByteArray(32)
                din.readFully(remoteXPub)
                val isManual = din.readBoolean()
                val candidateCode = din.readUTF()
                val initSig = ByteArray(64)
                din.readFully(initSig)

                // Verify initiator challenge signature
                val initChallenge = ("PAIR_INIT:" + remoteDeviceId + ":" + candidateCode).encodeToByteArray()
                if (!SyncCrypto.verify(remoteEdPub, initChallenge, initSig)) {
                    dout.writeByte(MSG_PAIR_WRONG_CODE.toInt())
                    dout.flush()
                    socket.close()
                    return@launch
                }

                // Verify code proof against active session
                val validCode = mgr.verifyIncomingPairingProof(candidateCode)
                if (!validCode) {
                    dout.writeByte(MSG_PAIR_WRONG_CODE.toInt())
                    dout.flush()
                    socket.close()
                    return@launch
                }

                // Accept code and send responder handshake
                dout.writeByte(MSG_PAIR_OK.toInt())
                dout.writeUTF(localIdentity.deviceId)
                dout.writeUTF(localIdentity.deviceName)
                dout.write(localIdentity.ed25519PublicKey)
                dout.write(localIdentity.x25519PublicKey)

                val respChallenge = ("PAIR_RESP:" + localIdentity.deviceId + ":" + candidateCode).encodeToByteArray()
                val respSig = SyncCrypto.sign(localIdentity.ed25519PrivateKey, respChallenge)
                dout.write(respSig)
                dout.flush()

                val activePayload = mgr.activePairingPayload
                val tokenBytes = if (!isManual && activePayload?.tokenB64?.isNotEmpty() == true) {
                    SyncCrypto.fromBase64(activePayload.tokenB64)
                } else {
                    SyncCrypto.sha256(SyncCrypto.normalizePairingCode(candidateCode).encodeToByteArray())
                }

                val paired = mgr.executeAuthenticatedHandshake(
                    peerDeviceId = remoteDeviceId,
                    peerDeviceName = remoteDeviceName,
                    peerEd25519Pk = remoteEdPub,
                    peerX25519Pk = remoteXPub,
                    token = tokenBytes,
                    isInitiator = false,
                    onSendPairDecision = { approved, signature ->
                        dout.writeBoolean(approved)
                        dout.write(signature)
                        dout.flush()
                    },
                    onReceivePeerDecision = { sas ->
                        val peerApproved = din.readBoolean()
                        val peerSig = ByteArray(64)
                        din.readFully(peerSig)
                        val expectedMsg = ("PAIR_DECISION:" + (if (peerApproved) "ACCEPT:" else "DECLINE:") + sas).encodeToByteArray()
                        val valid = SyncCrypto.verify(remoteEdPub, expectedMsg, peerSig)
                        peerApproved && valid
                    }
                )

                if (paired) {
                    val remoteIp = (socket.remoteSocketAddress as? InetSocketAddress)?.address?.hostAddress
                        ?: socket.inetAddress?.hostAddress
                    if (!remoteIp.isNullOrBlank()) {
                        databaseService.setPeerLastKnownIp(remoteDeviceId, remoteIp)
                    }
                    updateSyncStateBasedOnPairedDevices()
                }
            } catch (e: Exception) {
                pairingSessionManager?.recordFailedAttempt("Inbound pairing error: ${e.message}")
            } finally {
                try { socket.close() } catch (_: Exception) {}
            }
        }
    }

    // -------------------------------------------------------------------------
    // 3. UDP Discovery
    // -------------------------------------------------------------------------

    private fun startUdpDiscoveryResponder() {
        scope.launch(Dispatchers.IO) {
            try {
                val socket = DatagramSocket(null)
                socket.reuseAddress = true
                socket.bind(InetSocketAddress("0.0.0.0", localUdpPort))
                udpSocket = socket

                val buf = ByteArray(512)
                while (isRunning.get() && !socket.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                    } catch (_: Exception) {
                        break
                    }

                    val msg = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    if (msg.startsWith("YZ-DISCOVER")) {
                        val reply = "YZ-DISCOVER-ACK:${localIdentity.deviceId}:$localTcpPort:${localIdentity.deviceName}"
                        val replyBytes = reply.toByteArray(Charsets.UTF_8)
                        val replyPacket = DatagramPacket(replyBytes, replyBytes.size, packet.address, packet.port)
                        socket.send(replyPacket)
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun probeUdpDiscovery(): List<String> {
        val found = mutableListOf<String>()
        try {
            val s = DatagramSocket()
            s.soTimeout = 500
            s.broadcast = true
            val ping = "YZ-DISCOVER:${localIdentity.deviceId}".toByteArray(Charsets.UTF_8)
            val packet = DatagramPacket(ping, ping.size, InetAddress.getByName("255.255.255.255"), localUdpPort)
            s.send(packet)

            val buf = ByteArray(256)
            val deadline = System.currentTimeMillis() + 500
            while (System.currentTimeMillis() < deadline) {
                try {
                    val resp = DatagramPacket(buf, buf.size)
                    s.receive(resp)
                    val text = String(resp.data, 0, resp.length, Charsets.UTF_8)
                    if (text.startsWith("YZ-DISCOVER-ACK")) {
                        val senderIp = resp.address.hostAddress ?: ""
                        if (senderIp.isNotEmpty()) {
                            found.add(senderIp)
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    break
                }
            }
            s.close()
        } catch (_: Exception) {}
        return found
    }

    // -------------------------------------------------------------------------
    // 4. Probing Peers & Hotspot Gateway
    // -------------------------------------------------------------------------

    private suspend fun scanSubnetForYieldZero(baseSubnet: String, localIp: String): List<String> = withContext(Dispatchers.IO) {
        val found = java.util.concurrent.CopyOnWriteArrayList<String>()
        val octets = (1..254).filter { "$baseSubnet.$it" != localIp }
        for (chunk in octets.chunked(32)) {
            val jobs = chunk.map { octet ->
                val target = "$baseSubnet.$octet"
                async {
                    try {
                        val s = Socket()
                        s.tcpNoDelay = true
                        s.connect(InetSocketAddress(target, localTcpPort), 120)
                        s.close()
                        found.add(target)
                    } catch (_: Exception) {}
                }
            }
            jobs.awaitAll()
            if (found.isNotEmpty()) break // Stop early on first discovered peer!
        }
        found
    }

    suspend fun probeAndSyncNow(isBackgroundPoll: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val pairedDevices = databaseService.getPairedDevices()
        if (pairedDevices.isEmpty()) {
            _syncState.value = SyncState.NotPaired
            return@withContext false
        }

        if (!isBackgroundPoll) {
            pollBackoffMs = 15_000L
            _syncState.value = SyncState.Connecting
        }

        val candidates = linkedSetOf<String>()

        // 1. Highest Priority: Peer's last known IP address
        for (paired in pairedDevices) {
            val lastIp = databaseService.getPeerLastKnownIp(paired.peer_id)
            if (!lastIp.isNullOrBlank()) {
                candidates.add(lastIp)
            }
        }

        // 2. Gateway and hotspot / subnet hints
        candidates.addAll(NetworkHints.getGatewayOrPeerHints())
        val localIps = NetworkHints.getLocalIpHints()
        for (ip in localIps) {
            val base = ip.substringBeforeLast(".")
            candidates.add("$base.1")
            candidates.add("$base.2")
            candidates.add("$base.100")
            candidates.add("$base.124")
        }

        // Try direct candidates first (350ms timeout per host)
        for (host in candidates) {
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, localTcpPort), 350)
                val success = executeOutboundSync(socket, null)
                if (success) return@withContext true
            } catch (_: Exception) {}
        }

        // 3. Parallel local /24 subnet sweep for port 58420 on explicit sync/pairing
        // (Avoids spawning 254-socket idle sweeps during routine background polling)
        if (!isBackgroundPoll) {
            for (localIp in localIps) {
                val base = localIp.substringBeforeLast(".")
                val foundIps = scanSubnetForYieldZero(base, localIp)
                for (host in foundIps) {
                    if (host in candidates) continue
                    try {
                        val socket = Socket()
                        socket.tcpNoDelay = true
                        socket.connect(InetSocketAddress(host, localTcpPort), 400)
                        val success = executeOutboundSync(socket, null)
                        if (success) return@withContext true
                    } catch (_: Exception) {}
                }
            }
        }

        // 4. Try UDP broadcast ping on local subnets
        val discoveredIps = probeUdpDiscovery()
        for (host in discoveredIps) {
            if (host in candidates) continue
            try {
                val socket = Socket()
                socket.tcpNoDelay = true
                socket.connect(InetSocketAddress(host, localTcpPort), 600)
                val success = executeOutboundSync(socket, null)
                if (success) return@withContext true
            } catch (_: Exception) {}
        }

        // 5. Try E2EE Relay Server if configured
        if (configuredRelayUrl.isNotBlank()) {
            val relaySuccess = tryConnectViaRelay(configuredRelayUrl)
            if (relaySuccess) return@withContext true
        }

        // 6. Honest reporting: If direct and relay both unavailable
        _syncState.value = SyncState.PeerUnavailable("configure relay for cross-network sync")
        return@withContext false
    }

    private suspend fun tryConnectViaRelay(relayUrlStr: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = URI(if (!relayUrlStr.contains("://")) "tcp://$relayUrlStr" else relayUrlStr)
            val host = uri.host ?: "127.0.0.1"
            val port = if (uri.port > 0) uri.port else 58422

            val paired = databaseService.getPairedDevices().firstOrNull() ?: return@withContext false
            val ids = listOf(localIdentity.deviceId, paired.peer_id).sorted()
            val tokenBytes = SyncCrypto.sha256((ids[0] + ":" + ids[1]).encodeToByteArray())

            val client = E2eeRelayClient(host, port, connectTimeoutMs = 1500)
            val conn = client.openRelayChannel(mode = 0x03, routingToken32 = tokenBytes)
            return@withContext if (conn.isFirstWaiter) {
                handleInboundClient(conn.socket)
                true
            } else {
                executeOutboundSync(conn.socket, paired.peer_id)
            }
        } catch (_: Exception) {
            return@withContext false
        }
    }

    // -------------------------------------------------------------------------
    // 5. Authenticated Sync Handshake & Protocol
    // -------------------------------------------------------------------------

    private fun handleInboundSync(socket: Socket, din: DataInputStream) {
        try {
            _syncState.value = SyncState.Authenticating
            val session = performSyncKeyAgreement(socket, din, isInitiator = false)
            val remoteIp = (socket.remoteSocketAddress as? InetSocketAddress)?.address?.hostAddress
                ?: socket.inetAddress?.hostAddress
            if (!remoteIp.isNullOrBlank()) {
                databaseService.setPeerLastKnownIp(session.peerId, remoteIp)
            }
            runSyncProtocol(socket, session.sessionKey, isInitiator = false, session.peerId)
        } catch (e: Exception) {
            _syncState.value = SyncState.Error(e.message ?: "Sync handshake failed")
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun executeOutboundSync(socket: Socket, targetPeerId: String?): Boolean {
        return try {
            _syncState.value = SyncState.Authenticating
            val dout = DataOutputStream(socket.getOutputStream())
            dout.writeInt(PROTOCOL_SYNC_MAGIC)
            dout.flush()

            val din = DataInputStream(socket.getInputStream())
            val session = performSyncKeyAgreement(socket, din, isInitiator = true)
            val remoteIp = (socket.remoteSocketAddress as? InetSocketAddress)?.address?.hostAddress
                ?: socket.inetAddress?.hostAddress
            if (!remoteIp.isNullOrBlank()) {
                databaseService.setPeerLastKnownIp(session.peerId, remoteIp)
            }
            runSyncProtocol(socket, session.sessionKey, isInitiator = true, session.peerId)
            true
        } catch (e: Exception) {
            _syncState.value = SyncState.Error(e.message ?: "Sync connection failed")
            false
        } finally {
            try { socket.close() } catch (_: Exception) {}
        }
    }

    private fun performSyncKeyAgreement(socket: Socket, din: DataInputStream, isInitiator: Boolean): SyncSession {
        val dout = DataOutputStream(socket.getOutputStream())

        val (ephemPub, ephemPriv) = SyncCrypto.generateX25519KeyPair()
        val signature = SyncCrypto.sign(localIdentity.ed25519PrivateKey, ephemPub)

        dout.writeUTF(localIdentity.deviceId)
        dout.write(ephemPub)
        dout.write(signature)
        dout.flush()

        val remoteDeviceId = din.readUTF()
        val remoteEphemPub = ByteArray(32)
        din.readFully(remoteEphemPub)
        val remoteSignature = ByteArray(64)
        din.readFully(remoteSignature)

        val peerRecord = databaseService.database.appDatabaseQueries.selectPairedDeviceById(remoteDeviceId).executeAsOneOrNull()
            ?: throw SecurityException("Connection from unpaired peer: $remoteDeviceId")

        val validSig = SyncCrypto.verify(peerRecord.public_key, remoteEphemPub, remoteSignature)
        if (!validSig) {
            throw SecurityException("Ed25519 signature verification failed for peer $remoteDeviceId")
        }

        val dhShared = SyncCrypto.diffieHellman(ephemPriv, remoteEphemPub)
        val initId = if (isInitiator) localIdentity.deviceId else remoteDeviceId
        val respId = if (isInitiator) remoteDeviceId else localIdentity.deviceId
        val transcript = dhShared + initId.encodeToByteArray() + respId.encodeToByteArray()

        val sessionKey = SyncCrypto.hkdfSha256(
            ikm = dhShared,
            salt = "YieldZeroSyncSessionV1".encodeToByteArray(),
            info = transcript,
            length = 32
        )

        return SyncSession(sessionKey, remoteDeviceId)
    }

    private fun runSyncProtocol(
        socket: Socket,
        sessionKey: ByteArray,
        isInitiator: Boolean,
        remoteDeviceId: String
    ) {
        val inp = socket.getInputStream()
        val out = socket.getOutputStream()
        val sendSeq = AtomicLong(0)
        var lastAcceptedRecvSeq = -1L

        fun sendJson(json: String) {
            SyncFrameCodec.writeFramed(out, sessionKey, sendSeq.getAndIncrement(), json.encodeToByteArray())
        }

        fun recvJson(): String {
            val (seq, plaintext) = SyncFrameCodec.readFramed(inp, sessionKey, lastAcceptedRecvSeq)
            lastAcceptedRecvSeq = seq
            return plaintext.decodeToString()
        }

        val peer = databaseService.database.appDatabaseQueries.selectPairedDeviceById(remoteDeviceId).executeAsOneOrNull() ?: return
        val peerId = peer.peer_id

        if (isInitiator) {
            val handshake = syncEngine.createLocalHandshake(peerId)
            sendJson(serializeHandshakeMsg(handshake))

            val replyJson = recvJson()
            val decision = parseHandshakeDecision(replyJson)
            val replyEpoch = extractField(replyJson, "epoch") ?: ""
            val replyCounter = extractLongField(replyJson, "epochCounter") ?: 0L

            if (decision == HandshakeDecision.AUTHORITATIVE_RESTORE_DETECTED) {
                // Peer performed authoritative restore: accept peer epoch & reconcile cursors
                databaseService.database.appDatabaseQueries.clearPeerSyncWatermarks()
                databaseService.updatePeerSyncWatermark(peerId, null, replyEpoch, replyCounter)
            }

            _syncState.value = SyncState.Synchronising

            val effectiveSentWatermark = if (decision == HandshakeDecision.LOCAL_IS_AUTHORITATIVE) null else peer.last_sent_hlc
            val outboundChanges = syncEngine.getOutboundDeltas(effectiveSentWatermark)
            sendJson(serializeDeltasMsg(localIdentity.deviceId, outboundChanges))

            val peerDeltasJson = recvJson()
            val (peerSenderId, peerChanges) = parseDeltasMsg(peerDeltasJson)
            val highestHlc = syncEngine.applyInboundDeltas(
                peerId = peerId,
                peerEpoch = if (decision == HandshakeDecision.AUTHORITATIVE_RESTORE_DETECTED) replyEpoch else (peer.last_known_peer_epoch ?: ""),
                peerEpochCounter = if (decision == HandshakeDecision.AUTHORITATIVE_RESTORE_DETECTED) replyCounter else peer.last_known_peer_epoch_counter,
                changes = peerChanges
            )

            if (highestHlc != null) {
                sendJson(serializeAckMsg(highestHlc))
            } else {
                sendJson(serializeAckMsg(""))
            }

            val peerAckJson = recvJson()
            val peerAckHlc = parseAckMsg(peerAckJson)
            if (peerAckHlc.isNotEmpty()) {
                syncEngine.onPeerAcknowledged(peerId, peerAckHlc)
                databaseService.updatePeerSentWatermark(peerId, peerAckHlc)
            }

            val missingHashes = syncEngine.getMissingAttachmentHashes()
            sendJson(serializeAttachmentReqMsg(missingHashes))

            val peerAttReqJson = recvJson()
            val peerNeededHashes = parseAttachmentReqMsg(peerAttReqJson)

            val toSend = peerNeededHashes.mapNotNull { syncEngine.exportAttachmentByHash(it) }
            sendJson(serializeAttachmentRespMsg(toSend))

            val attRespJson = recvJson()
            val receivedAtts = parseAttachmentRespMsg(attRespJson)
            for (att in receivedAtts) {
                syncEngine.importAttachment(att)
            }

            _syncState.value = SyncState.Synced
            _lastSyncTimestamp.value = System.currentTimeMillis()
        } else {
            val handshakeJson = recvJson()
            val remoteHandshake = parseHandshakeMsg(handshakeJson)
            val decision = syncEngine.evaluateIncomingHandshake(peer, remoteHandshake)

            val localDbIdentity = databaseService.localIdentity
            sendJson(serializeHandshakeReplyMsg(decision, localDbIdentity.current_epoch, localDbIdentity.epoch_counter))

            if (decision == HandshakeDecision.AUTHORITATIVE_RESTORE_DETECTED) {
                // Peer performed authoritative restore: reset peer watermarks
                databaseService.database.appDatabaseQueries.clearPeerSyncWatermarks()
                databaseService.updatePeerSyncWatermark(peerId, null, remoteHandshake.currentEpoch, remoteHandshake.epochCounter)
            }

            _syncState.value = SyncState.Synchronising

            val peerDeltasJson = recvJson()
            val (peerSenderId, peerChanges) = parseDeltasMsg(peerDeltasJson)
            val highestHlc = syncEngine.applyInboundDeltas(
                peerId = peerId,
                peerEpoch = remoteHandshake.currentEpoch,
                peerEpochCounter = remoteHandshake.epochCounter,
                changes = peerChanges
            )

            val effectiveSentWatermark = if (decision == HandshakeDecision.LOCAL_IS_AUTHORITATIVE) null else peer.last_sent_hlc
            val outboundChanges = syncEngine.getOutboundDeltas(effectiveSentWatermark)
            sendJson(serializeDeltasMsg(localIdentity.deviceId, outboundChanges))

            val peerAckJson = recvJson()
            val peerAckHlc = parseAckMsg(peerAckJson)
            if (peerAckHlc.isNotEmpty()) {
                syncEngine.onPeerAcknowledged(peerId, peerAckHlc)
                databaseService.updatePeerSentWatermark(peerId, peerAckHlc)
            }

            if (highestHlc != null) {
                sendJson(serializeAckMsg(highestHlc))
            } else {
                sendJson(serializeAckMsg(""))
            }

            val peerAttReqJson = recvJson()
            val peerNeededHashes = parseAttachmentReqMsg(peerAttReqJson)

            val missingHashes = syncEngine.getMissingAttachmentHashes()
            sendJson(serializeAttachmentReqMsg(missingHashes))

            val attRespJson = recvJson()
            val receivedAtts = parseAttachmentRespMsg(attRespJson)
            for (att in receivedAtts) {
                syncEngine.importAttachment(att)
            }

            val toSend = peerNeededHashes.mapNotNull { syncEngine.exportAttachmentByHash(it) }
            sendJson(serializeAttachmentRespMsg(toSend))

            _syncState.value = SyncState.Synced
            _lastSyncTimestamp.value = System.currentTimeMillis()
        }
    }

    // -------------------------------------------------------------------------
    // 6. JSON Encoders / Decoders (Clean string-aware character scanner)
    // -------------------------------------------------------------------------

    private fun serializeHandshakeMsg(h: SyncHandshake): String {
        return """{"type":"HANDSHAKE","deviceId":"${escape(h.deviceId)}","deviceName":"${escape(h.deviceName)}","currentEpoch":"${escape(h.currentEpoch)}","epochCounter":${h.epochCounter},"lastKnownPeerEpoch":${h.lastKnownPeerEpoch?.let { "\"${escape(it)}\"" } ?: "null"},"lastReceivedHlc":${h.lastReceivedHlc?.let { "\"${escape(it)}\"" } ?: "null"}}"""
    }

    private fun parseHandshakeMsg(json: String): SyncHandshake {
        return SyncHandshake(
            deviceId = extractField(json, "deviceId") ?: "",
            deviceName = extractField(json, "deviceName") ?: "",
            currentEpoch = extractField(json, "currentEpoch") ?: "",
            epochCounter = extractLongField(json, "epochCounter") ?: 0L,
            lastKnownPeerEpoch = extractField(json, "lastKnownPeerEpoch"),
            lastReceivedHlc = extractField(json, "lastReceivedHlc")
        )
    }

    private fun serializeHandshakeReplyMsg(decision: HandshakeDecision, epoch: String, epochCounter: Long): String {
        return """{"type":"HANDSHAKE_REPLY","decision":"${decision.name}","epoch":"${escape(epoch)}","epochCounter":$epochCounter}"""
    }

    private fun parseHandshakeDecision(json: String): HandshakeDecision {
        val decStr = extractField(json, "decision") ?: return HandshakeDecision.PROCEED_DELTA_SYNC
        return try {
            HandshakeDecision.valueOf(decStr)
        } catch (_: Exception) {
            HandshakeDecision.PROCEED_DELTA_SYNC
        }
    }

    private fun serializeDeltasMsg(senderDeviceId: String, changes: List<SyncChangeItem>): String {
        val changesJson = changes.joinToString(",") { c ->
            """{"changeId":${c.changeId},"hlc":"${escape(c.hlc)}","epoch":"${escape(c.epoch)}","entityType":"${escape(c.entityType)}","entityId":"${escape(c.entityId)}","operation":"${escape(c.operation)}","fieldName":${c.fieldName?.let { "\"${escape(it)}\"" } ?: "null"},"payloadJson":${c.payloadJson?.let { "\"${escape(it)}\"" } ?: "null"}}"""
        }
        return """{"type":"DELTAS","senderDeviceId":"${escape(senderDeviceId)}","changes":[$changesJson]}"""
    }

    private fun parseDeltasMsg(json: String): Pair<String, List<SyncChangeItem>> {
        val senderId = extractField(json, "senderDeviceId") ?: ""
        val changesIdx = json.indexOf("\"changes\":[")
        if (changesIdx < 0) return Pair(senderId, emptyList())
        val content = json.substring(changesIdx + 11).substringBeforeLast("]")
        if (content.isBlank()) return Pair(senderId, emptyList())

        val parts = splitJsonObjects(content)
        val items = mutableListOf<SyncChangeItem>()
        for (p in parts) {
            val cid = extractLongField(p, "changeId") ?: 0L
            val hlc = extractField(p, "hlc") ?: continue
            val epoch = extractField(p, "epoch") ?: ""
            val entityType = extractField(p, "entityType") ?: ""
            val entityId = extractField(p, "entityId") ?: ""
            val op = extractField(p, "operation") ?: "FIELD_UPDATE"
            val fn = extractField(p, "fieldName")
            val payload = extractField(p, "payloadJson")
            items.add(SyncChangeItem(cid, hlc, epoch, entityType, entityId, op, fn, payload))
        }
        return Pair(senderId, items)
    }

    private fun serializeAckMsg(hlc: String): String {
        return """{"type":"ACK","acknowledgedHlc":"${escape(hlc)}"}"""
    }

    private fun parseAckMsg(json: String): String {
        return extractField(json, "acknowledgedHlc") ?: ""
    }

    private fun serializeAttachmentReqMsg(hashes: List<String>): String {
        val hJson = hashes.joinToString(",") { "\"${escape(it)}\"" }
        return """{"type":"ATT_REQ","hashes":[$hJson]}"""
    }

    private fun parseAttachmentReqMsg(json: String): List<String> {
        val idx = json.indexOf("\"hashes\":[")
        if (idx < 0) return emptyList()
        val content = json.substring(idx + 10).substringBeforeLast("]")
        if (content.isBlank()) return emptyList()
        return content.split(",").map { it.trim().trim('"') }.filter { it.isNotBlank() }
    }

    private fun serializeAttachmentRespMsg(atts: List<SyncAttachmentPayload>): String {
        val attsJson = atts.joinToString(",") { a ->
            """{"fileName":"${escape(a.fileName)}","contentHash":"${escape(a.contentHash)}","byteSize":${a.byteSize},"mimeType":"${escape(a.mimeType)}","dataB64":"${a.dataB64}"}"""
        }
        return """{"type":"ATT_RESP","attachments":[$attsJson]}"""
    }

    private fun parseAttachmentRespMsg(json: String): List<SyncAttachmentPayload> {
        val attsIdx = json.indexOf("\"attachments\":[")
        if (attsIdx < 0) return emptyList()
        val content = json.substring(attsIdx + 15).substringBeforeLast("]")
        if (content.isBlank()) return emptyList()
        val parts = splitJsonObjects(content)
        val result = mutableListOf<SyncAttachmentPayload>()
        for (p in parts) {
            val fn = extractField(p, "fileName") ?: continue
            val hash = extractField(p, "contentHash") ?: continue
            val size = extractLongField(p, "byteSize") ?: 0L
            val mime = extractField(p, "mimeType") ?: "image/jpeg"
            val b64 = extractField(p, "dataB64") ?: ""
            result.add(SyncAttachmentPayload(fn, hash, size, mime, b64))
        }
        return result
    }

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r")

    private fun extractField(json: String, name: String): String? {
        val key = "\"$name\""
        var idx = 0
        while (idx < json.length) {
            val keyIdx = json.indexOf(key, idx)
            if (keyIdx < 0) return null
            var colonIdx = keyIdx + key.length
            while (colonIdx < json.length && json[colonIdx].isWhitespace()) colonIdx++
            if (colonIdx >= json.length || json[colonIdx] != ':') {
                idx = keyIdx + key.length
                continue
            }
            var valStart = colonIdx + 1
            while (valStart < json.length && json[valStart].isWhitespace()) valStart++
            if (valStart >= json.length) return null

            if (json.startsWith("null", valStart)) return null

            if (json[valStart] == '"') {
                val sb = StringBuilder()
                var i = valStart + 1
                var esc = false
                while (i < json.length) {
                    val c = json[i]
                    if (esc) {
                        when (c) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            else -> sb.append(c)
                        }
                        esc = false
                    } else if (c == '\\') {
                        esc = true
                    } else if (c == '"') {
                        return sb.toString()
                    } else {
                        sb.append(c)
                    }
                    i++
                }
                return sb.toString()
            } else {
                var end = valStart
                while (end < json.length && json[end] != ',' && json[end] != '}' && !json[end].isWhitespace()) {
                    end++
                }
                return json.substring(valStart, end)
            }
        }
        return null
    }

    private fun extractLongField(json: String, name: String): Long? {
        val s = extractField(json, name) ?: return null
        return s.trim().toLongOrNull()
    }

    private fun splitJsonObjects(arrayContent: String): List<String> {
        val items = mutableListOf<String>()
        var depth = 0
        var start = -1
        var inString = false
        var escape = false

        for (i in arrayContent.indices) {
            val c = arrayContent[i]
            if (escape) {
                escape = false
                continue
            }
            if (c == '\\') {
                escape = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') {
                    if (depth == 0) start = i
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0 && start >= 0) {
                        items.add(arrayContent.substring(start, i + 1))
                        start = -1
                    }
                }
            }
        }
        return items
    }
}
