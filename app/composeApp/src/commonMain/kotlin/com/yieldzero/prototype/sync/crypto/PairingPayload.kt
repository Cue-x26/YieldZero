package com.yieldzero.prototype.sync.crypto

/**
 * Ephemeral pairing payload exchanged via QR code or manual pairing rendezvous.
 * Compact JSON representation.
 * NEVER contains private keys or database contents!
 */
data class PairingPayload(
    val version: Int = 1,
    val deviceId: String,
    val deviceName: String,
    val ed25519PkB64: String,
    val x25519PkB64: String,
    val tokenB64: String,
    val pairingCode: String,
    val expiresAtMs: Long,
    val hints: List<String> = emptyList(),
    val relayUrl: String? = null
) {
    fun toJson(): String {
        val hintsJson = hints.joinToString(separator = ",", prefix = "[", postfix = "]") { "\"$it\"" }
        val relayJson = if (relayUrl != null) "\"$relayUrl\"" else "null"
        return "{" +
                "\"v\":$version," +
                "\"id\":\"$deviceId\"," +
                "\"name\":\"${escapeJson(deviceName)}\"," +
                "\"ed\":\"$ed25519PkB64\"," +
                "\"x\":\"$x25519PkB64\"," +
                "\"tok\":\"$tokenB64\"," +
                "\"code\":\"$pairingCode\"," +
                "\"exp\":$expiresAtMs," +
                "\"hints\":$hintsJson," +
                "\"relay\":$relayJson" +
                "}"
    }

    companion object {
        fun fromJson(json: String): PairingPayload {
            val v = extractInt(json, "\"v\"") ?: 1
            val id = extractString(json, "\"id\"") ?: throw IllegalArgumentException("Missing id")
            val name = extractString(json, "\"name\"") ?: "Device"
            val ed = extractString(json, "\"ed\"") ?: throw IllegalArgumentException("Missing ed")
            val x = extractString(json, "\"x\"") ?: throw IllegalArgumentException("Missing x")
            val tok = extractString(json, "\"tok\"") ?: throw IllegalArgumentException("Missing tok")
            val code = extractString(json, "\"code\"") ?: ""
            val exp = extractLong(json, "\"exp\"") ?: 0L
            val hints = extractStringList(json, "\"hints\"")
            val relay = extractString(json, "\"relay\"")

            return PairingPayload(
                version = v,
                deviceId = id,
                deviceName = name,
                ed25519PkB64 = ed,
                x25519PkB64 = x,
                tokenB64 = tok,
                pairingCode = code,
                expiresAtMs = exp,
                hints = hints,
                relayUrl = relay
            )
        }

        private fun escapeJson(str: String): String {
            return str.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r")
        }

        private fun extractString(json: String, key: String): String? {
            val keyIndex = json.indexOf(key)
            if (keyIndex == -1) return null
            val colonIndex = json.indexOf(':', keyIndex + key.length)
            if (colonIndex == -1) return null
            val quoteStart = json.indexOf('"', colonIndex)
            if (quoteStart == -1) return null
            val quoteEnd = json.indexOf('"', quoteStart + 1)
            if (quoteEnd == -1) return null
            return json.substring(quoteStart + 1, quoteEnd)
        }

        private fun extractInt(json: String, key: String): Int? {
            return extractLong(json, key)?.toInt()
        }

        private fun extractLong(json: String, key: String): Long? {
            val keyIndex = json.indexOf(key)
            if (keyIndex == -1) return null
            val colonIndex = json.indexOf(':', keyIndex + key.length)
            if (colonIndex == -1) return null
            var i = colonIndex + 1
            while (i < json.length && (json[i] == ' ' || json[i] == '\t')) i++
            val sb = java.lang.StringBuilder()
            while (i < json.length && (json[i].isDigit() || json[i] == '-')) {
                sb.append(json[i])
                i++
            }
            return sb.toString().toLongOrNull()
        }

        private fun extractStringList(json: String, key: String): List<String> {
            val keyIndex = json.indexOf(key)
            if (keyIndex == -1) return emptyList()
            val bracketOpen = json.indexOf('[', keyIndex + key.length)
            if (bracketOpen == -1) return emptyList()
            val bracketClose = json.indexOf(']', bracketOpen)
            if (bracketClose == -1) return emptyList()
            val sub = json.substring(bracketOpen + 1, bracketClose)
            if (sub.isBlank()) return emptyList()

            val list = mutableListOf<String>()
            var inQuotes = false
            val current = java.lang.StringBuilder()
            for (c in sub) {
                if (c == '"') {
                    if (inQuotes) {
                        list.add(current.toString())
                        current.setLength(0)
                        inQuotes = false
                    } else {
                        inQuotes = true
                    }
                } else if (inQuotes) {
                    current.append(c)
                }
            }
            return list
        }
    }
}
