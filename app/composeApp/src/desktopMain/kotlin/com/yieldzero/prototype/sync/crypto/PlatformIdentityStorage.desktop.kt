package com.yieldzero.prototype.sync.crypto

import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions
import java.util.UUID

actual object PlatformIdentityStorage {
    private var cachedIdentity: LocalDeviceIdentity? = null

    @Synchronized
    actual fun getOrCreateDeviceIdentity(customStorageDir: String?): LocalDeviceIdentity {
        cachedIdentity?.let { return it }

        val baseDir = if (customStorageDir != null) {
            File(customStorageDir)
        } else {
            val userHome = System.getProperty("user.home") ?: "."
            File(userHome, ".local/share/yieldzero")
        }

        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }

        val keyFile = File(baseDir, "identity.key")
        if (keyFile.exists() && keyFile.length() > 0) {
            try {
                val lines = keyFile.readLines()
                if (lines.size >= 6) {
                    val deviceId = lines[0].trim()
                    val deviceName = lines[1].trim()
                    val edPk = SyncCrypto.fromBase64(lines[2].trim())
                    val edSk = SyncCrypto.fromBase64(lines[3].trim())
                    val xPk = SyncCrypto.fromBase64(lines[4].trim())
                    val xSk = SyncCrypto.fromBase64(lines[5].trim())
                    val fp = SyncCrypto.computeFingerprint(edPk)

                    val id = LocalDeviceIdentity(
                        deviceId = deviceId,
                        deviceName = deviceName,
                        fingerprint = fp,
                        ed25519PublicKey = edPk,
                        ed25519PrivateKey = edSk,
                        x25519PublicKey = xPk,
                        x25519PrivateKey = xSk
                    )
                    cachedIdentity = id
                    return id
                }
            } catch (_: Exception) {
                // If corrupted, re-generate below
            }
        }

        // Generate new identity
        val deviceId = UUID.randomUUID().toString()
        val hostname = try {
            java.net.InetAddress.getLocalHost().hostName
        } catch (_: Exception) {
            "Desktop"
        }
        val deviceName = if (hostname.isNotBlank()) "YieldZero ($hostname)" else "YieldZero Desktop"

        val (edPk, edSk) = SyncCrypto.generateEd25519KeyPair()
        val (xPk, xSk) = SyncCrypto.generateX25519KeyPair()
        val fp = SyncCrypto.computeFingerprint(edPk)

        val id = LocalDeviceIdentity(
            deviceId = deviceId,
            deviceName = deviceName,
            fingerprint = fp,
            ed25519PublicKey = edPk,
            ed25519PrivateKey = edSk,
            x25519PublicKey = xPk,
            x25519PrivateKey = xSk
        )

        val fileContent = buildString {
            appendLine(deviceId)
            appendLine(deviceName)
            appendLine(SyncCrypto.toBase64(edPk))
            appendLine(SyncCrypto.toBase64(edSk))
            appendLine(SyncCrypto.toBase64(xPk))
            appendLine(SyncCrypto.toBase64(xSk))
        }

        keyFile.writeText(fileContent)

        // Set POSIX 0600 permissions if supported
        try {
            val perms = setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)
            Files.setPosixFilePermissions(keyFile.toPath(), perms)
        } catch (_: Exception) {
            // Non-posix or fallback
            keyFile.setReadable(false, false)
            keyFile.setReadable(true, true)
            keyFile.setWritable(false, false)
            keyFile.setWritable(true, true)
        }

        cachedIdentity = id
        return id
    }
}
