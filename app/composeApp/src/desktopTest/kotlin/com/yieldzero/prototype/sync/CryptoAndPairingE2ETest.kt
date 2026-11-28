package com.yieldzero.prototype.sync

import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.ParametersWithIV
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.crypto.agreement.X25519Agreement
import java.security.SecureRandom
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

/**
 * Early BouncyCastle cryptographic primitive validation test.
 * Verifies that X25519 DH, Ed25519 signatures, and ChaCha20-Poly1305 AEAD
 * function identically on desktop JVM with zero external runtime dependencies.
 */
class CryptoAndPairingE2ETest {

    @Test
    fun testEd25519KeyGenerationAndSignature() {
        val random = SecureRandom()
        val keyGen = Ed25519KeyPairGenerator()
        keyGen.init(Ed25519KeyGenerationParameters(random))
        val keyPair = keyGen.generateKeyPair()

        val priv = keyPair.private as Ed25519PrivateKeyParameters
        val pub = keyPair.public as Ed25519PublicKeyParameters

        val message = "YieldZero Milestone 6 Pairing Session".toByteArray(Charsets.UTF_8)
        val signer = Ed25519Signer()
        signer.init(true, priv)
        signer.update(message, 0, message.size)
        val signature = signer.generateSignature()

        val verifier = Ed25519Signer()
        verifier.init(false, pub)
        verifier.update(message, 0, message.size)
        assertTrue(verifier.verifySignature(signature), "Ed25519 signature verification should succeed")

        val tamperedVerifier = Ed25519Signer()
        tamperedVerifier.init(false, pub)
        val tamperedMessage = "YieldZero Milestone 6 Tampered".toByteArray(Charsets.UTF_8)
        tamperedVerifier.update(tamperedMessage, 0, tamperedMessage.size)
        assertFalse(tamperedVerifier.verifySignature(signature), "Ed25519 verification on tampered message should fail")
    }

    @Test
    fun testX25519KeyAgreementAndChaCha20Poly1305() {
        val random = SecureRandom()

        // Peer A
        val kpgA = X25519KeyPairGenerator()
        kpgA.init(X25519KeyGenerationParameters(random))
        val kpA = kpgA.generateKeyPair()
        val privA = kpA.private as X25519PrivateKeyParameters
        val pubA = kpA.public as X25519PublicKeyParameters

        // Peer B
        val kpgB = X25519KeyPairGenerator()
        kpgB.init(X25519KeyGenerationParameters(random))
        val kpB = kpgB.generateKeyPair()
        val privB = kpB.private as X25519PrivateKeyParameters
        val pubB = kpB.public as X25519PublicKeyParameters

        // Agreement A -> B
        val agreeA = X25519Agreement()
        agreeA.init(privA)
        val secretA = ByteArray(agreeA.agreementSize)
        agreeA.calculateAgreement(pubB, secretA, 0)

        // Agreement B -> A
        val agreeB = X25519Agreement()
        agreeB.init(privB)
        val secretB = ByteArray(agreeB.agreementSize)
        agreeB.calculateAgreement(pubA, secretB, 0)

        // Secrets match
        assertTrue(secretA.contentEquals(secretB), "X25519 calculated agreements must be equal")

        // ChaCha20-Poly1305 AEAD using shared secret as key (32 bytes)
        val nonce = ByteArray(12)
        random.nextBytes(nonce)
        val aad = "YieldZero-Frame-AAD".toByteArray(Charsets.UTF_8)
        val plaintext = "Sensitive Task: Finish Milestone 6 Cryptographic Sync".toByteArray(Charsets.UTF_8)

        val cipher = ChaCha20Poly1305()
        val params = ParametersWithIV(KeyParameter(secretA), nonce)
        cipher.init(true, params)
        cipher.processAADBytes(aad, 0, aad.size)
        val ciphertextWithTag = ByteArray(cipher.getOutputSize(plaintext.size))
        val len = cipher.processBytes(plaintext, 0, plaintext.size, ciphertextWithTag, 0)
        cipher.doFinal(ciphertextWithTag, len)

        // Decrypt with Peer B's secret
        val decipher = ChaCha20Poly1305()
        val decipherParams = ParametersWithIV(KeyParameter(secretB), nonce)
        decipher.init(false, decipherParams)
        decipher.processAADBytes(aad, 0, aad.size)
        val decrypted = ByteArray(decipher.getOutputSize(ciphertextWithTag.size))
        val decLen = decipher.processBytes(ciphertextWithTag, 0, ciphertextWithTag.size, decrypted, 0)
        val finalLen = decLen + decipher.doFinal(decrypted, decLen)

        val decryptedString = String(decrypted, 0, finalLen, Charsets.UTF_8)
        assertEquals("Sensitive Task: Finish Milestone 6 Cryptographic Sync", decryptedString)
    }
}
