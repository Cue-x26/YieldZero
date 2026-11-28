package com.yieldzero.prototype.sync.network

import com.yieldzero.prototype.sync.crypto.SyncCrypto
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer

/**
 * Encrypted binary frame encoder/decoder using ChaCha20-Poly1305 AEAD + 64-bit anti-replay counter.
 *
 * Wire format:
 * [0..3]   Magic 0x595A5331 ("YZS1")
 * [4..11]  Sequence Counter (Long, Big Endian)
 * [12..15] Length of Ciphertext+Tag (Int, Big Endian)
 * [16..N]  ChaCha20-Poly1305 Ciphertext + 16-byte Poly1305 Tag
 *
 * Nonce: [0, 0, 0, 0] + 8 bytes Sequence Number (12 bytes)
 * AAD: Magic (4 bytes) + Sequence Number (8 bytes) (12 bytes)
 */
object SyncFrameCodec {
    const val MAGIC: Int = 0x595A5331 // "YZS1"
    const val HEADER_SIZE: Int = 16

    fun createNonce(seq: Long): ByteArray {
        val nonce = ByteArray(12)
        val buf = ByteBuffer.wrap(nonce)
        buf.putInt(0)
        buf.putLong(seq)
        return nonce
    }

    fun createAad(seq: Long): ByteArray {
        val aad = ByteArray(12)
        val buf = ByteBuffer.wrap(aad)
        buf.putInt(MAGIC)
        buf.putLong(seq)
        return aad
    }

    fun encodeFrame(key: ByteArray, seq: Long, plaintext: ByteArray): ByteArray {
        val nonce = createNonce(seq)
        val aad = createAad(seq)
        val ciphertextWithTag = SyncCrypto.encryptChaCha20Poly1305(key, nonce, plaintext, aad)

        val frame = ByteArray(HEADER_SIZE + ciphertextWithTag.size)
        val buf = ByteBuffer.wrap(frame)
        buf.putInt(MAGIC)
        buf.putLong(seq)
        buf.putInt(ciphertextWithTag.size)
        buf.put(ciphertextWithTag)
        return frame
    }

    fun writeFramed(out: OutputStream, key: ByteArray, seq: Long, plaintext: ByteArray) {
        val dataOut = DataOutputStream(out)
        val nonce = createNonce(seq)
        val aad = createAad(seq)
        val ciphertextWithTag = SyncCrypto.encryptChaCha20Poly1305(key, nonce, plaintext, aad)

        dataOut.writeInt(MAGIC)
        dataOut.writeLong(seq)
        dataOut.writeInt(ciphertextWithTag.size)
        dataOut.write(ciphertextWithTag)
        dataOut.flush()
    }

    fun readFramed(inp: InputStream, key: ByteArray, lastAcceptedSeq: Long): Pair<Long, ByteArray> {
        val dataIn = DataInputStream(inp)
        val magic = dataIn.readInt()
        if (magic != MAGIC) {
            throw SecurityException("Invalid sync frame magic: 0x${magic.toString(16)}")
        }

        val seq = dataIn.readLong()
        if (seq <= lastAcceptedSeq) {
            throw SecurityException("Anti-replay violation: received seq $seq <= last accepted $lastAcceptedSeq")
        }

        val len = dataIn.readInt()
        if (len < 16 || len > 10 * 1024 * 1024) { // Max 10MB per frame
            throw SecurityException("Invalid sync frame length: $len")
        }

        val ciphertextWithTag = ByteArray(len)
        dataIn.readFully(ciphertextWithTag)

        val nonce = createNonce(seq)
        val aad = createAad(seq)
        val plaintext = SyncCrypto.decryptChaCha20Poly1305(key, nonce, ciphertextWithTag, aad)
        return Pair(seq, plaintext)
    }
}
