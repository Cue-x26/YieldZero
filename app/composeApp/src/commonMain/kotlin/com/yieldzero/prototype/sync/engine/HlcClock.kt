package com.yieldzero.prototype.sync.engine

/**
 * Hybrid Logical Clock (HLC) based on Kulkarni et al. (2014).
 * Combines physical time with logical counter and deterministic device-id tie breaking.
 *
 * Tuple: (l, c, d)
 * - l: Logical physical time in milliseconds since UNIX epoch
 * - c: Logical counter for ordering events occurring within the same millisecond
 * - d: Globally unique Device ID string
 */
data class HLC(
    val l: Long,
    val c: Int,
    val d: String
) : Comparable<HLC> {

    override fun compareTo(other: HLC): Int {
        if (this.l != other.l) return this.l.compareTo(other.l)
        if (this.c != other.c) return this.c.compareTo(other.c)
        return this.d.compareTo(other.d)
    }

    override fun toString(): String {
        return "%012x:%04x:%s".format(l, c, d)
    }

    companion object {
        const val MAX_TOLERABLE_DRIFT_MS = 60_000L // 60s max acceptable skew

        fun parse(str: String): HLC {
            val parts = str.split(":")
            require(parts.size >= 3) { "Invalid HLC string format: $str" }
            val l = parts[0].toLong(16)
            val c = parts[1].toInt(16)
            val d = parts.drop(2).joinToString(":")
            return HLC(l, c, d)
        }

        fun parseOrNull(str: String?): HLC? {
            if (str == null) return null
            return try {
                parse(str)
            } catch (_: Exception) {
                null
            }
        }
    }
}

class HlcClock(val deviceId: String) {
    private var latestHlc = HLC(0L, 0, deviceId)

    @Synchronized
    fun getLatest(): HLC = latestHlc

    @Synchronized
    fun setLatest(hlc: HLC) {
        if (hlc > latestHlc) {
            latestHlc = HLC(hlc.l, hlc.c, deviceId)
        }
    }

    @Synchronized
    fun now(physicalTimeMs: Long = System.currentTimeMillis()): HLC {
        val lPrime = maxOf(latestHlc.l, physicalTimeMs)
        val cPrime = if (lPrime == latestHlc.l) latestHlc.c + 1 else 0
        latestHlc = HLC(lPrime, cPrime, deviceId)
        return latestHlc
    }

    @Synchronized
    fun onReceive(remoteHlc: HLC, physicalTimeMs: Long = System.currentTimeMillis()): HLC {
        val drift = remoteHlc.l - physicalTimeMs
        if (drift > HLC.MAX_TOLERABLE_DRIFT_MS) {
            throw IllegalStateException("Clock skew detected ($drift ms > 60000ms max allowed)")
        }

        val lPrime = maxOf(latestHlc.l, maxOf(remoteHlc.l, physicalTimeMs))
        val cPrime = when {
            lPrime == latestHlc.l && lPrime == remoteHlc.l -> maxOf(latestHlc.c, remoteHlc.c) + 1
            lPrime == latestHlc.l -> latestHlc.c + 1
            lPrime == remoteHlc.l -> remoteHlc.c + 1
            else -> 0
        }
        latestHlc = HLC(lPrime, cPrime, deviceId)
        return latestHlc
    }
}
