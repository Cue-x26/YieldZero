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
        // Read /proc/net/arp to discover connected hotspot clients (bypasses OEM tetherctrl_INPUT firewall)
        try {
            val arp = File("/proc/net/arp")
            if (arp.exists()) {
                val lines = arp.readLines()
                for (line in lines.drop(1)) {
                    val tokens = line.trim().split("\\s+".toRegex())
                    if (tokens.size >= 4 && tokens[3] != "00:00:00:00:00:00") {
                        val ip = tokens[0]
                        if (ip.startsWith("192.168.") || ip.startsWith("10.") || ip.startsWith("172.")) {
                            candidates.add(ip)
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        // Add typical default hotspot and local client IPs across all local subnets
        val locals = getLocalIpHints()
        for (ip in locals) {
            val base = ip.substringBeforeLast(".")
            candidates.add("$base.1")
            candidates.add("$base.2")
            candidates.add("$base.100")
            candidates.add("$base.47")
            candidates.add("$base.124")
        }

        return candidates.toList()
    }
}
