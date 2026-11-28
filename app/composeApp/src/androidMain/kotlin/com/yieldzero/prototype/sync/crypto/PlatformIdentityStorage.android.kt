package com.yieldzero.prototype.sync.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

actual object PlatformIdentityStorage {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val MASTER_KEY_ALIAS = "yieldzero_identity_master_key"
    private var appContext: Context? = null
    private var cachedIdentity: LocalDeviceIdentity? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
        keyStore.load(null)

        if (keyStore.containsAlias(MASTER_KEY_ALIAS)) {
            val entry = keyStore.getEntry(MASTER_KEY_ALIAS, null) as KeyStore.SecretKeyEntry
            return entry.secretKey
        }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    @Synchronized
    actual fun getOrCreateDeviceIdentity(customStorageDir: String?): LocalDeviceIdentity {
        cachedIdentity?.let { return it }

        val context = appContext
        val baseDir = if (customStorageDir != null) {
            File(customStorageDir)
        } else if (context != null) {
            context.filesDir
        } else {
            File(System.getProperty("java.io.tmpdir") ?: ".", "yieldzero_id")
        }

        if (!baseDir.exists()) {
            baseDir.mkdirs()
        }

        val keyFile = File(baseDir, "identity_enc.dat")
        if (keyFile.exists() && keyFile.length() > 28) {
            try {
                val encryptedBytes = keyFile.readBytes()
                val masterKey = getOrCreateMasterKey()

                // Format: 12-byte IV + ciphertext (with GCM tag)
                val iv = encryptedBytes.copyOfRange(0, 12)
                val cipherText = encryptedBytes.copyOfRange(12, encryptedBytes.size)

                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                val spec = GCMParameterSpec(128, iv)
                cipher.init(Cipher.DECRYPT_MODE, masterKey, spec)

                val decryptedBytes = cipher.doFinal(cipherText)
                val lines = decryptedBytes.decodeToString().lines()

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
                // Decryption error or corruption, regenerate below
            }
        }

        // Generate fresh identity
        val deviceId = UUID.randomUUID().toString()
        val model = Build.MODEL ?: "Android"
        val manufacturer = Build.MANUFACTURER ?: ""
        val deviceName = if (manufacturer.isNotBlank() && !model.startsWith(manufacturer, ignoreCase = true)) {
            "YieldZero ($manufacturer $model)"
        } else {
            "YieldZero ($model)"
        }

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

        val plainText = buildString {
            appendLine(deviceId)
            appendLine(deviceName)
            appendLine(SyncCrypto.toBase64(edPk))
            appendLine(SyncCrypto.toBase64(edSk))
            appendLine(SyncCrypto.toBase64(xPk))
            appendLine(SyncCrypto.toBase64(xSk))
        }

        try {
            val masterKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, masterKey)
            val iv = cipher.iv
            val cipherText = cipher.doFinal(plainText.encodeToByteArray())

            val combined = ByteArray(iv.size + cipherText.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherText, 0, combined, iv.size, cipherText.size)

            keyFile.writeBytes(combined)
        } catch (_: Exception) {
            // Fallback for mock/test environments without AndroidKeyStore
            keyFile.writeText(plainText)
        }

        cachedIdentity = id
        return id
    }
}
