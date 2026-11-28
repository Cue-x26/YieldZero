package com.yieldzero.prototype.sync.network

import com.yieldzero.prototype.sync.crypto.SyncCrypto
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

data class StunReflexiveAddress(
    val ip: String,
    val port: Int
) {
    override fun toString(): String = "$ip:$port"
}

object StunClient {
    private const val STUN_MAGIC_COOKIE = 0x2112A442
    private const val BINDING_REQUEST = 0x0001
    private const val BINDING_RESPONSE = 0x0101
    private const val ATTR_MAPPED_ADDRESS = 0x0001
    private const val ATTR_XOR_MAPPED_ADDRESS = 0x0020

    fun discoverPublicAddress(
        stunServerHost: String = "stun.l.google.com",
        stunServerPort: Int = 19302,
        timeoutMs: Int = 1500
    ): StunReflexiveAddress? {
        return try {
            val socket = DatagramSocket()
            socket.soTimeout = timeoutMs

            val transactionId = SyncCrypto.generateRandomBytes(12)
            val request = ByteArray(20)
            val reqBuf = ByteBuffer.wrap(request)
            reqBuf.putShort(BINDING_REQUEST.toShort())
            reqBuf.putShort(0.toShort()) // Length 0
            reqBuf.putInt(STUN_MAGIC_COOKIE)
            reqBuf.put(transactionId)

            val address = InetAddress.getByName(stunServerHost)
            val packet = DatagramPacket(request, request.size, address, stunServerPort)
            socket.send(packet)

            val responseBuf = ByteArray(512)
            val responsePacket = DatagramPacket(responseBuf, responseBuf.size)
            socket.receive(responsePacket)
            socket.close()

            val resp = ByteBuffer.wrap(responseBuf, 0, responsePacket.length)
            val msgType = resp.short.toInt() and 0xFFFF
            val msgLen = resp.short.toInt() and 0xFFFF
            val magic = resp.int
            val respTxId = ByteArray(12)
            resp.get(respTxId)

            if (msgType != BINDING_RESPONSE || magic != STUN_MAGIC_COOKIE) {
                return null
            }

            var offset = 20
            val limit = 20 + msgLen
            while (offset + 4 <= limit && offset + 4 <= responsePacket.length) {
                val attrType = resp.short.toInt() and 0xFFFF
                val attrLen = resp.short.toInt() and 0xFFFF
                if (attrType == ATTR_XOR_MAPPED_ADDRESS && attrLen >= 8) {
                    resp.get() // Reserved 0
                    val family = resp.get().toInt() and 0xFF
                    val xorPort = resp.short.toInt() and 0xFFFF
                    val port = xorPort xor (STUN_MAGIC_COOKIE shr 16)
                    if (family == 0x01) { // IPv4
                        val xorIp = resp.int
                        val ipInt = xorIp xor STUN_MAGIC_COOKIE
                        val ip = "${(ipInt ushr 24) and 0xFF}.${(ipInt ushr 16) and 0xFF}.${(ipInt ushr 8) and 0xFF}.${ipInt and 0xFF}"
                        return StunReflexiveAddress(ip, port)
                    }
                } else if (attrType == ATTR_MAPPED_ADDRESS && attrLen >= 8) {
                    resp.get()
                    val family = resp.get().toInt() and 0xFF
                    val port = resp.short.toInt() and 0xFFFF
                    if (family == 0x01) {
                        val ip1 = resp.get().toInt() and 0xFF
                        val ip2 = resp.get().toInt() and 0xFF
                        val ip3 = resp.get().toInt() and 0xFF
                        val ip4 = resp.get().toInt() and 0xFF
                        return StunReflexiveAddress("$ip1.$ip2.$ip3.$ip4", port)
                    }
                } else {
                    resp.position(resp.position() + attrLen)
                }
                offset += 4 + attrLen
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
