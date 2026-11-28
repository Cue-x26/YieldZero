package com.yieldzero.prototype.sync.pairing

import com.yieldzero.prototype.sync.crypto.LocalDeviceIdentity
import com.yieldzero.prototype.sync.crypto.PairingPayload
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import com.yieldzero.prototype.sync.network.NetworkHints
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages active pairing session lifecycle, countdown, wrong attempts lockout,
 * authenticated cryptographic handshake, and explicit user approval before DB persistence.
 *
 * STRICT INVARIANT: ZERO mock handshakes, ZERO fake peer pairing.
 * Requires genuine transport connection across LAN/Hotspot/Relay.
 */
class PairingSessionManager(
    val localIdentity: LocalDeviceIdentity,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
    private val onPersistPairedPeer: suspend (peerId: String, peerName: String, peerPublicKey: ByteArray) -> Unit = { _, _, _ -> },
    private val onStartAdvertising: (suspend (payload: PairingPayload) -> Unit)? = null,
    private val onStopAdvertising: (suspend () -> Unit)? = null,
    private val onConnectPeer: (suspend (payload: PairingPayload) -> Boolean)? = null
) {
    constructor(
        localIdentity: LocalDeviceIdentity,
        onPersistPairedPeer: suspend (peerId: String, peerName: String, peerPublicKey: ByteArray) -> Unit
    ) : this(
        localIdentity = localIdentity,
        scope = CoroutineScope(Dispatchers.Default + SupervisorJob()),
        onPersistPairedPeer = onPersistPairedPeer
    )

    private val _uiState = MutableStateFlow<PairingSessionUiState>(PairingSessionUiState.Idle)
    val uiState: StateFlow<PairingSessionUiState> = _uiState.asStateFlow()

    private val _remainingSeconds = MutableStateFlow(180)
    val remainingSeconds: StateFlow<Int> = _remainingSeconds.asStateFlow()

    private var countdownJob: Job? = null
    var activePairingPayload: PairingPayload? = null
        private set

    private var wrongAttemptsCount = 0
    private var pendingConfirmation: PendingPairingConfirmation? = null

    // For handshake completion callback
    private var pendingApprovalContinuation: CompletableDeferred<Boolean>? = null

    companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val SESSION_TIMEOUT_SECONDS = 180
    }

    /**
     * Starts generating code / QR payload for local device and registers listener on transport.
     */
    fun startHostingPairing(
        hints: List<String> = emptyList(),
        relayUrl: String? = null
    ): PairingPayload {
        if (wrongAttemptsCount >= MAX_FAILED_ATTEMPTS) {
            _uiState.value = PairingSessionUiState.Lockout
            throw IllegalStateException("Too many failed pairing attempts. Session locked.")
        }

        cancelSession()

        val tokenBytes = SyncCrypto.generateRandomBytes(16)
        val tokenB64 = SyncCrypto.toBase64(tokenBytes)
        val pairingCode = SyncCrypto.generatePairingCode()
        val expiresAt = System.currentTimeMillis() + (SESSION_TIMEOUT_SECONDS * 1000L)

        val effectiveHints = if (hints.isNotEmpty()) {
            hints
        } else {
            NetworkHints.getLocalIpHints().map { "$it:58420" }
        }

        val payload = PairingPayload(
            version = 1,
            deviceId = localIdentity.deviceId,
            deviceName = localIdentity.deviceName,
            ed25519PkB64 = SyncCrypto.toBase64(localIdentity.ed25519PublicKey),
            x25519PkB64 = SyncCrypto.toBase64(localIdentity.x25519PublicKey),
            tokenB64 = tokenB64,
            pairingCode = pairingCode,
            expiresAtMs = expiresAt,
            hints = effectiveHints,
            relayUrl = relayUrl
        )

        activePairingPayload = payload
        _uiState.value = PairingSessionUiState.GeneratingCode(payload)
        startCountdown(SESSION_TIMEOUT_SECONDS)

        if (onStartAdvertising != null) {
            scope.launch {
                try {
                    onStartAdvertising.invoke(payload)
                } catch (e: Exception) {
                    _uiState.value = PairingSessionUiState.Error("Failed to advertise pairing session: ${e.message}")
                }
            }
        }

        return payload
    }

    /**
     * Called when user enters a manual pairing code or scans QR payload string.
     */
    suspend fun initiatePairingFromInput(
        rawCodeOrPayload: String,
        customTransportConnect: (suspend (payload: PairingPayload) -> Boolean)? = null
    ) {
        if (wrongAttemptsCount >= MAX_FAILED_ATTEMPTS) {
            _uiState.value = PairingSessionUiState.Lockout
            return
        }

        val trimmed = rawCodeOrPayload.trim()
        val connector = customTransportConnect ?: onConnectPeer

        // 1. Try parsing as JSON PairingPayload (from QR)
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val payload = try {
                PairingPayload.fromJson(trimmed)
            } catch (e: Exception) {
                recordFailedAttempt("Invalid QR code format: ${e.message}")
                return
            }

            processScannedPayload(payload, connector)
            return
        }

        // 2. Otherwise treat as manual pairing code (e.g. YZ-A7K9-M2P4-X8)
        if (SyncCrypto.isValidPairingCode(trimmed)) {
            val normalized = SyncCrypto.normalizePairingCode(trimmed)
            val formatted = SyncCrypto.formatPairingCode(normalized)
            _uiState.value = PairingSessionUiState.Connecting("Connecting with code $formatted...")

            if (connector != null) {
                val lookupPayload = PairingPayload(
                    version = 1,
                    deviceId = "",
                    deviceName = "",
                    ed25519PkB64 = "",
                    x25519PkB64 = "",
                    tokenB64 = "",
                    pairingCode = formatted,
                    expiresAtMs = System.currentTimeMillis() + (SESSION_TIMEOUT_SECONDS * 1000L)
                )

                try {
                    val success = connector.invoke(lookupPayload)
                    if (!success && _uiState.value !is PairingSessionUiState.AwaitingUserApproval && _uiState.value !is PairingSessionUiState.PairedSuccess) {
                        recordFailedAttempt("Unable to reach peer with code $formatted — ensure both devices are active or relay is configured.")
                    }
                } catch (e: Exception) {
                    recordFailedAttempt("Connection error: ${e.message}")
                }
            } else {
                recordFailedAttempt("Sync transport is not available. Please verify network or relay settings.")
            }
        } else {
            recordFailedAttempt("Invalid pairing code format. Expected 10 characters (e.g. YZ-A7K9-M2P4-X8).")
        }
    }

    private suspend fun processScannedPayload(
        payload: PairingPayload,
        connector: (suspend (payload: PairingPayload) -> Boolean)?
    ) {
        if (payload.expiresAtMs < System.currentTimeMillis()) {
            recordFailedAttempt("Pairing session expired. Please generate a new code on the host device.")
            return
        }
        if (payload.deviceId == localIdentity.deviceId) {
            recordFailedAttempt("Cannot pair a device with itself.")
            return
        }

        _uiState.value = PairingSessionUiState.Connecting("Connecting to ${payload.deviceName}...")

        if (connector != null) {
            try {
                val success = connector.invoke(payload)
                if (!success && _uiState.value !is PairingSessionUiState.AwaitingUserApproval && _uiState.value !is PairingSessionUiState.PairedSuccess) {
                    recordFailedAttempt("Unable to reach ${payload.deviceName}. Verify both devices are on the same Wi-Fi/Hotspot or have relay configured.")
                }
            } catch (e: Exception) {
                recordFailedAttempt("Connection error to ${payload.deviceName}: ${e.message}")
            }
        } else {
            recordFailedAttempt("Sync transport is not available. Please check network connection.")
        }
    }

    /**
     * Called by host transport when incoming pairing connection presents a pairingCode or token proof.
     * Returns true if proof matches active session, or false if invalid (incrementing lockout counter).
     */
    fun verifyIncomingPairingProof(candidateCodeOrToken: String): Boolean {
        val active = activePairingPayload
        if (active == null || active.expiresAtMs < System.currentTimeMillis()) {
            recordFailedAttempt("Pairing session expired or inactive.")
            return false
        }

        val normCandidate = SyncCrypto.normalizePairingCode(candidateCodeOrToken)
        val normActive = SyncCrypto.normalizePairingCode(active.pairingCode)

        val matches = normCandidate == normActive || candidateCodeOrToken == active.tokenB64

        if (!matches) {
            recordFailedAttempt("Incorrect pairing code or challenge proof.")
            return false
        }

        return true
    }

    /**
     * Executes authenticated handshake transcript verification.
     * Computes X25519 DH + HKDF + SAS code and pauses in AwaitingUserApproval
     * until the user explicitly taps Approve on both devices!
     *
     * Note: sas is passed into onReceivePeerDecision so remote decision frame verification
     * uses the exact handshake transcript SAS without recalculating without DH secret!
     */
    suspend fun executeAuthenticatedHandshake(
        peerDeviceId: String,
        peerDeviceName: String,
        peerEd25519Pk: ByteArray,
        peerX25519Pk: ByteArray,
        token: ByteArray,
        isInitiator: Boolean,
        onSendPairDecision: (suspend (approved: Boolean, signature: ByteArray) -> Unit)? = null,
        onReceivePeerDecision: (suspend (sas: String) -> Boolean)? = null
    ): Boolean {
        // 1. Compute DH shared secret
        val dhSecret = SyncCrypto.diffieHellman(localIdentity.x25519PrivateKey, peerX25519Pk)

        // 2. Transcript for authentication proof
        val transcript = buildTranscript(
            initiatorEdPk = if (isInitiator) localIdentity.ed25519PublicKey else peerEd25519Pk,
            responderEdPk = if (isInitiator) peerEd25519Pk else localIdentity.ed25519PublicKey,
            token = token,
            dhSecret = dhSecret
        )

        // 3. 6-digit visual SAS code
        val sas = SyncCrypto.computeSasCode(transcript)
        val peerFingerprint = SyncCrypto.computeFingerprint(peerEd25519Pk)

        val confirmation = PendingPairingConfirmation(
            peerId = peerDeviceId,
            peerName = peerDeviceName,
            peerFingerprint = peerFingerprint,
            sasVerificationCode = sas,
            peerPublicKey = peerEd25519Pk
        )
        pendingConfirmation = confirmation

        val deferred = CompletableDeferred<Boolean>()
        pendingApprovalContinuation = deferred

        _uiState.value = PairingSessionUiState.AwaitingUserApproval(confirmation)

        // Concurrently listen for remote peer's decision or socket disconnect so we abort immediately if peer declines
        var peerApprovedResult: Boolean? = null
        val peerListenerJob = scope.launch(Dispatchers.IO) {
            if (onReceivePeerDecision != null) {
                val approved = try {
                    onReceivePeerDecision.invoke(sas)
                } catch (_: Exception) {
                    false
                }
                peerApprovedResult = approved
                if (!approved && deferred.isActive) {
                    deferred.complete(false)
                }
            } else {
                peerApprovedResult = true
            }
        }

        val localApproved = try {
            deferred.await()
        } catch (_: Exception) {
            false
        }

        // Signed decision frame
        val decisionMsg = ("PAIR_DECISION:" + (if (localApproved) "ACCEPT:" else "DECLINE:") + sas).encodeToByteArray()
        val signature = SyncCrypto.sign(localIdentity.ed25519PrivateKey, decisionMsg)

        if (onSendPairDecision != null) {
            try {
                onSendPairDecision.invoke(localApproved, signature)
            } catch (_: Exception) {}
        }

        if (!localApproved) {
            _uiState.value = PairingSessionUiState.Error("Pairing declined.", canRetry = true)
            cancelSession()
            peerListenerJob.cancel()
            return false
        }

        // Wait for remote peer's decision if callback provided and not already finished
        _uiState.value = PairingSessionUiState.Connecting("Awaiting peer confirmation...")
        peerListenerJob.join()

        val peerApproved = peerApprovedResult ?: false
        if (!peerApproved) {
            _uiState.value = PairingSessionUiState.Error("Pairing declined by peer device.", canRetry = true)
            cancelSession()
            return false
        }

        onPersistPairedPeer(peerDeviceId, peerDeviceName, peerEd25519Pk)
        _uiState.value = PairingSessionUiState.PairedSuccess(peerDeviceName, peerFingerprint)
        cancelSession()
        return true
    }

    fun approvePendingPairing() {
        val conf = pendingConfirmation
        val cont = pendingApprovalContinuation
        if (conf != null && cont != null && cont.isActive) {
            cont.complete(true)
        }
    }

    fun declinePendingPairing() {
        val cont = pendingApprovalContinuation
        if (cont != null && cont.isActive) {
            cont.complete(false)
        }
        cancelSession()
    }

    private fun buildTranscript(
        initiatorEdPk: ByteArray,
        responderEdPk: ByteArray,
        token: ByteArray,
        dhSecret: ByteArray
    ): ByteArray {
        val out = ByteArray(initiatorEdPk.size + responderEdPk.size + token.size + dhSecret.size)
        var offset = 0
        System.arraycopy(initiatorEdPk, 0, out, offset, initiatorEdPk.size)
        offset += initiatorEdPk.size
        System.arraycopy(responderEdPk, 0, out, offset, responderEdPk.size)
        offset += responderEdPk.size
        System.arraycopy(token, 0, out, offset, token.size)
        offset += token.size
        System.arraycopy(dhSecret, 0, out, offset, dhSecret.size)
        return out
    }

    fun recordFailedAttempt(error: String) {
        wrongAttemptsCount++
        if (wrongAttemptsCount >= MAX_FAILED_ATTEMPTS) {
            _uiState.value = PairingSessionUiState.Lockout
        } else {
            val remaining = MAX_FAILED_ATTEMPTS - wrongAttemptsCount
            _uiState.value = PairingSessionUiState.Error("$error ($remaining attempts remaining)", canRetry = true)
        }
    }

    fun resetLockoutForTest() {
        wrongAttemptsCount = 0
        _uiState.value = PairingSessionUiState.Idle
    }

    fun cancelSession() {
        val cont = pendingApprovalContinuation
        if (cont != null && cont.isActive) {
            cont.complete(false)
        }
        pendingApprovalContinuation = null
        countdownJob?.cancel()
        countdownJob = null
        activePairingPayload = null
        pendingConfirmation = null
        _remainingSeconds.value = SESSION_TIMEOUT_SECONDS

        if (onStopAdvertising != null) {
            scope.launch {
                try {
                    onStopAdvertising.invoke()
                } catch (_: Exception) {}
            }
        }
    }

    private fun startCountdown(totalSeconds: Int) {
        countdownJob?.cancel()
        _remainingSeconds.value = totalSeconds
        countdownJob = scope.launch {
            for (sec in totalSeconds downTo 0) {
                _remainingSeconds.value = sec
                delay(1000L)
            }
            if (_uiState.value is PairingSessionUiState.GeneratingCode) {
                _uiState.value = PairingSessionUiState.Error("Pairing session expired. Please generate a new code.", canRetry = true)
                activePairingPayload = null
            }
        }
    }
}
