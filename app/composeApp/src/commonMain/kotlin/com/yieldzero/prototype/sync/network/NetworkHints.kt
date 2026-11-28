package com.yieldzero.prototype.sync.network

expect object NetworkHints {
    /**
     * Enumerates local IPv4 addresses across active interfaces (Wi-Fi, SoftAP ap0, Ethernet).
     */
    fun getLocalIpHints(): List<String>

    /**
     * Enumerates probable peer or gateway IP addresses (default gateway on client, ARP leases on hotspot).
     */
    fun getGatewayOrPeerHints(): List<String>
}
