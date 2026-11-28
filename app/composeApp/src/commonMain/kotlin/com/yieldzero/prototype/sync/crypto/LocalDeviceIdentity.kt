package com.yieldzero.prototype.sync.crypto

/**
 * Local device identity keypair and metadata.
 */
data class LocalDeviceIdentity(
    val deviceId: String,
    val deviceName: String,
    val fingerprint: String,
    val ed25519PublicKey: ByteArray,
    val ed25519PrivateKey: ByteArray,
    val x25519PublicKey: ByteArray,
    val x25519PrivateKey: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is LocalDeviceIdentity) return false
        return deviceId == other.deviceId &&
                deviceName == other.deviceName &&
                fingerprint == other.fingerprint &&
                ed25519PublicKey.contentEquals(other.ed25519PublicKey) &&
                ed25519PrivateKey.contentEquals(other.ed25519PrivateKey) &&
                x25519PublicKey.contentEquals(other.x25519PublicKey) &&
                x25519PrivateKey.contentEquals(other.x25519PrivateKey)
    }

    override fun hashCode(): Int {
        var result = deviceId.hashCode()
        result = 31 * result + deviceName.hashCode()
        result = 31 * result + fingerprint.hashCode()
        result = 31 * result + ed25519PublicKey.contentHashCode()
        result = 31 * result + ed25519PrivateKey.contentHashCode()
        result = 31 * result + x25519PublicKey.contentHashCode()
        result = 31 * result + x25519PrivateKey.contentHashCode()
        return result
    }
}
