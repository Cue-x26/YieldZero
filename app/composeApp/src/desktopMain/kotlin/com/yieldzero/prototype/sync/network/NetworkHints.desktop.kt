package com.yieldzero.prototype.sync.network

import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

actual object NetworkHints {
    actual fun getLocalIpHints(): List<String> {
        val hints = mutableListOf<String>()
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return hints
            for (iface in interfaces) {
                if (iface.isLoopback || !iface.isUp) continue
                for (addr in iface.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        hints.add(addr.hostAddress)
                    }
                }
            }
        } catch (_: Exception) {}
        return hints
    }

    actual fun getGatewayOrPeerHints(): List<String> {
        val candidates = mutableSetOf<String>()
        // 1. Read default route directly from /proc/net/route (zero process fork)
        val routeFile = File("/proc/net/route")
        if (routeFile.exists()) {
            try {
                routeFile.forEachLine { line ->
                    val tokens = line.trim().split("\\s+".toRegex())
                    if (tokens.size >= 3 && tokens[1] == "00000000") {
                        val hex = tokens[2]
                        if (hex != "00000000" && hex.length == 8) {
                            val b1 = hex.substring(6, 8).toInt(16)
                            val b2 = hex.substring(4, 6).toInt(16)
                            val b3 = hex.substring(2, 4).toInt(16)
                            val b4 = hex.substring(0, 2).toInt(16)
                            candidates.add("$b1.$b2.$b3.$b4")
                        }
                    }
                }
            } catch (_: Exception) {}
        }

        // 2. Fallback to `ip route show default` only if /proc/net/route unavailable
        if (candidates.isEmpty() && !routeFile.exists()) {
            try {
                val process = ProcessBuilder("ip", "route", "show", "default").start()
                val text = process.inputStream.bufferedReader().readText()
                process.waitFor()
                val parts = text.trim().split("\\s+".toRegex())
                val viaIdx = parts.indexOf("via")
                if (viaIdx >= 0 && viaIdx + 1 < parts.size) {
                    val gw = parts[viaIdx + 1]
                    if (gw.isNotEmpty()) {
                        candidates.add(gw)
                    }
                }
            } catch (_: Exception) {}
        }

        // 3. Fallback well-known Android hotspot gateways based on local IP subnet
        val localIps = getLocalIpHints()
        for (ip in localIps) {
            when {
                ip.startsWith("192.168.43.") -> candidates.add("192.168.43.1")
                ip.startsWith("192.168.50.") -> candidates.add("192.168.50.1")
                ip.startsWith("192.168.137.") -> candidates.add("192.168.137.1")
            }
        }

        return candidates.toList()
    }
}
