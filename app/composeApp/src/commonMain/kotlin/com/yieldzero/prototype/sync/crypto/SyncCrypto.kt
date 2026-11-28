package com.yieldzero.prototype.sync.crypto

import java.security.SecureRandom
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.SHA256Digest
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.*
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.util.encoders.Base64
import org.bouncycastle.util.encoders.Hex

/**
 * Common cryptographic operations across Android & Desktop using BouncyCastle 1.79.
 */
object SyncCrypto {
    private val secureRandom = SecureRandom()

    fun generateRandomBytes(length: Int): ByteArray {
        val bytes = ByteArray(length)
        secureRandom.nextBytes(bytes)
        return bytes
    }

    fun sha256(data: ByteArray): ByteArray {
        val digest = SHA256Digest()
        digest.update(data, 0, data.size)
        val out = ByteArray(digest.digestSize)
        digest.doFinal(out, 0)
        return out
    }

    // --- Ed25519 ---

    fun generateEd25519KeyPair(): Pair<ByteArray, ByteArray> {
        val gen = Ed25519KeyPairGenerator()
        gen.init(Ed25519KeyGenerationParameters(secureRandom))
        val pair = gen.generateKeyPair()
        val pub = (pair.public as Ed25519PublicKeyParameters).encoded
        val priv = (pair.private as Ed25519PrivateKeyParameters).encoded
        return Pair(pub, priv)
    }

    fun sign(privateKey: ByteArray, message: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(privateKey, 0))
        signer.update(message, 0, message.size)
        return signer.generateSignature()
    }

    fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        return try {
            val signer = Ed25519Signer()
            signer.init(false, Ed25519PublicKeyParameters(publicKey, 0))
            signer.update(message, 0, message.size)
            signer.verifySignature(signature)
        } catch (_: Exception) {
            false
        }
    }

    // --- X25519 ---

    fun generateX25519KeyPair(): Pair<ByteArray, ByteArray> {
        val gen = X25519KeyPairGenerator()
        gen.init(X25519KeyGenerationParameters(secureRandom))
        val pair = gen.generateKeyPair()
        val pub = (pair.public as X25519PublicKeyParameters).encoded
        val priv = (pair.private as X25519PrivateKeyParameters).encoded
        return Pair(pub, priv)
    }

    fun diffieHellman(privateKey: ByteArray, remotePublicKey: ByteArray): ByteArray {
        val agreement = X25519Agreement()
        agreement.init(X25519PrivateKeyParameters(privateKey, 0))
        val sharedSecret = ByteArray(agreement.agreementSize)
        agreement.calculateAgreement(X25519PublicKeyParameters(remotePublicKey, 0), sharedSecret, 0)
        return sharedSecret
    }

    // --- HKDF-SHA256 ---

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray?, info: ByteArray, length: Int): ByteArray {
        val hkdf = HKDFBytesGenerator(SHA256Digest())
        hkdf.init(HKDFParameters(ikm, salt, info))
        val out = ByteArray(length)
        hkdf.generateBytes(out, 0, length)
        return out
    }

    // --- ChaCha20-Poly1305 ---

    /**
     * Encrypts plaintext with 32-byte key and 12-byte nonce.
     * Returns ciphertext + 16-byte MAC tag concatenated.
     */
    fun encryptChaCha20Poly1305(
        key: ByteArray,
        nonce: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0)
    ): ByteArray {
        require(key.size == 32) { "ChaCha20-Poly1305 requires a 32-byte key" }
        require(nonce.size == 12) { "ChaCha20-Poly1305 requires a 12-byte nonce" }

        val cipher = ChaCha20Poly1305()
        val params = AEADParameters(KeyParameter(key), 128, nonce, aad)
        cipher.init(true, params)

        val out = ByteArray(cipher.getOutputSize(plaintext.size))
        val len1 = cipher.processBytes(plaintext, 0, plaintext.size, out, 0)
        cipher.doFinal(out, len1)
        return out
    }

    /**
     * Decrypts ciphertext + 16-byte MAC tag with 32-byte key and 12-byte nonce.
     */
    fun decryptChaCha20Poly1305(
        key: ByteArray,
        nonce: ByteArray,
        ciphertextWithTag: ByteArray,
        aad: ByteArray = ByteArray(0)
    ): ByteArray {
        require(key.size == 32) { "ChaCha20-Poly1305 requires a 32-byte key" }
        require(nonce.size == 12) { "ChaCha20-Poly1305 requires a 12-byte nonce" }

        val cipher = ChaCha20Poly1305()
        val params = AEADParameters(KeyParameter(key), 128, nonce, aad)
        cipher.init(false, params)

        val out = ByteArray(cipher.getOutputSize(ciphertextWithTag.size))
        val len1 = cipher.processBytes(ciphertextWithTag, 0, ciphertextWithTag.size, out, 0)
        val len2 = cipher.doFinal(out, len1)
        val result = ByteArray(len1 + len2)
        System.arraycopy(out, 0, result, 0, result.size)
        return result
    }

    // --- Helpers: Fingerprint & SAS ---

    /**
     * Formats Ed25519 public key as human-readable fingerprint "YZ-XXXX-XXXX-XXXX"
     */
    fun computeFingerprint(ed25519Pk: ByteArray): String {
        val hash = sha256(ed25519Pk)
        val hex = Hex.toHexString(hash).uppercase()
        val part1 = hex.substring(0, 4)
        val part2 = hex.substring(4, 8)
        val part3 = hex.substring(8, 12)
        return "YZ-$part1-$part2-$part3"
    }

    /**
     * Computes 6-digit visual Safety Verification Code (SAS) from handshake transcript.
     */
    fun computeSasCode(transcript: ByteArray): String {
        val hash = sha256(transcript)
        // Take first 4 bytes as unsigned int modulo 1,000,000
        val num = ((hash[0].toLong() and 0xFF) shl 24) or
                ((hash[1].toLong() and 0xFF) shl 16) or
                ((hash[2].toLong() and 0xFF) shl 8) or
                (hash[3].toLong() and 0xFF)
        val code = (num % 1000000).toString().padStart(6, '0')
        return code
    }

    // --- Crockford Base32 Manual Pairing Code ---
    // Standard Crockford Base32: 32 symbols (0123456789ABCDEFGHJKMNPQRSTVWXYZ) avoiding I, L, O, U
    private const val CROCKFORD_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun generatePairingCode(): String {
        // 10 chars = 50 bits entropy
        val randomBytes = generateRandomBytes(8)
        val sb = StringBuilder()
        var bitBuffer = 0L
        var bitsCount = 0

        for (b in randomBytes) {
            bitBuffer = (bitBuffer shl 8) or (b.toLong() and 0xFF)
            bitsCount += 8
            while (bitsCount >= 5 && sb.length < 10) {
                bitsCount -= 5
                val index = ((bitBuffer shr bitsCount) and 0x1F).toInt()
                sb.append(CROCKFORD_ALPHABET[index])
            }
        }
        while (sb.length < 10) {
            val r = secureRandom.nextInt(CROCKFORD_ALPHABET.length)
            sb.append(CROCKFORD_ALPHABET[r])
        }

        // Format: YZ-XXXX-XXXX-XX (4-4-2)
        val c = sb.toString()
        return "YZ-${c.substring(0, 4)}-${c.substring(4, 8)}-${c.substring(8, 10)}"
    }

    fun normalizePairingCode(raw: String): String {
        val cleaned = raw.uppercase()
            .replace(" ", "")
            .replace("-", "")
            .replace("O", "0") // In strict Crockford O->0, I/L->1
            .replace("I", "1")
            .replace("L", "1")

        val withoutPrefix = if (cleaned.startsWith("YZ") && cleaned.length == 12) cleaned.substring(2) else cleaned
        return withoutPrefix
    }

    fun isValidPairingCode(raw: String): Boolean {
        val normalized = normalizePairingCode(raw)
        if (normalized.length != 10) return false
        return normalized.all { it in CROCKFORD_ALPHABET || it in "01" }
    }

    fun formatPairingCode(normalized10: String): String {
        if (normalized10.length != 10) return normalized10
        return "YZ-${normalized10.substring(0, 4)}-${normalized10.substring(4, 8)}-${normalized10.substring(8, 10)}"
    }

    // Base64 helpers
    fun toBase64(bytes: ByteArray): String = Base64.toBase64String(bytes)
    fun fromBase64(b64: String): ByteArray = Base64.decode(b64)
}
