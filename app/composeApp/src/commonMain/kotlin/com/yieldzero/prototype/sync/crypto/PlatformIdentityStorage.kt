package com.yieldzero.prototype.sync.crypto

/**
 * Multiplatform identity storage contract.
 */
expect object PlatformIdentityStorage {
    fun getOrCreateDeviceIdentity(customStorageDir: String? = null): LocalDeviceIdentity
}
