package com.yieldzero.prototype.sync.pairing

/**
 * Details displayed in the approval dialog for mutual verification.
 */
data class PendingPairingConfirmation(
    val peerId: String,
    val peerName: String,
    val peerFingerprint: String,
    val sasVerificationCode: String,
    val peerPublicKey: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PendingPairingConfirmation) return false
        return peerId == other.peerId &&
                peerName == other.peerName &&
                peerFingerprint == other.peerFingerprint &&
                sasVerificationCode == other.sasVerificationCode &&
                peerPublicKey.contentEquals(other.peerPublicKey)
    }

    override fun hashCode(): Int {
        var result = peerId.hashCode()
        result = 31 * result + peerName.hashCode()
        result = 31 * result + peerFingerprint.hashCode()
        result = 31 * result + sasVerificationCode.hashCode()
        result = 31 * result + peerPublicKey.contentHashCode()
        return result
    }
}

sealed class PairingSessionUiState {
    object Idle : PairingSessionUiState()
    data class GeneratingCode(val pairingPayload: com.yieldzero.prototype.sync.crypto.PairingPayload) : PairingSessionUiState()
    data class Connecting(val status: String) : PairingSessionUiState()
    data class AwaitingUserApproval(val confirmation: PendingPairingConfirmation) : PairingSessionUiState()
    data class PairedSuccess(val peerName: String, val peerFingerprint: String) : PairingSessionUiState()
    data class Error(val message: String, val canRetry: Boolean = true) : PairingSessionUiState()
    object Lockout : PairingSessionUiState()
}
