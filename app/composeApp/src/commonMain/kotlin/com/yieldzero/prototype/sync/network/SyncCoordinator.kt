package com.yieldzero.prototype.sync.network

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.sync.crypto.LocalDeviceIdentity
import com.yieldzero.prototype.sync.crypto.PlatformIdentityStorage
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import com.yieldzero.prototype.sync.engine.SyncEngine
import com.yieldzero.prototype.sync.pairing.PairingSessionManager
import com.yieldzero.prototype.ui.PairedDeviceItem
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class SyncCoordinator(
    val databaseService: DatabaseService,
    val localIdentity: LocalDeviceIdentity = PlatformIdentityStorage.getOrCreateDeviceIdentity(),
    val scope: CoroutineScope = CoroutineScope(Dispatchers.Default + SupervisorJob())
) {
    val syncEngine: SyncEngine = SyncEngine(databaseService)

    private val _relayUrl = MutableStateFlow(databaseService.getPreference("e2ee_relay_url") ?: "")
    val relayUrl: StateFlow<String> = _relayUrl.asStateFlow()

    val sessionManager: PairingSessionManager
    val transportLayer: SyncTransportLayer

    val syncStatus: StateFlow<String>
    val lastSyncTimeText: StateFlow<String?>

    init {
        var tlRef: SyncTransportLayer? = null
        val sm = PairingSessionManager(
            localIdentity = localIdentity,
            scope = scope,
            onPersistPairedPeer = { peerId, peerName, peerKey ->
                databaseService.registerPairedDevice(peerId, peerName, peerKey)
                tlRef?.updateSyncStateBasedOnPairedDevices()
            },
            onStartAdvertising = { payload ->
                tlRef?.onStartPairingAdvertisement(payload)
            },
            onStopAdvertising = {
                tlRef?.onStopPairingAdvertisement()
            },
            onConnectPeer = { payload ->
                tlRef?.connectAndPair(payload) ?: false
            }
        )
        sessionManager = sm

        val tl = SyncTransportLayer(
            localIdentity = localIdentity,
            databaseService = databaseService,
            syncEngine = syncEngine,
            pairingSessionManager = sm,
            scope = scope
        )
        tlRef = tl
        transportLayer = tl
        transportLayer.configuredRelayUrl = _relayUrl.value
        transportLayer.start()

        syncStatus = transportLayer.syncState
            .map { state: SyncState -> state.displayText }
            .stateIn(scope, SharingStarted.Eagerly, transportLayer.syncState.value.displayText)

        lastSyncTimeText = transportLayer.lastSyncTimestamp.map { ts ->
            if (ts != null) {
                val elapsedSec = (System.currentTimeMillis() - ts) / 1000
                when {
                    elapsedSec < 10 -> "Just now"
                    elapsedSec < 60 -> "${elapsedSec}s ago"
                    elapsedSec < 3600 -> "${elapsedSec / 60}m ago"
                    else -> "${elapsedSec / 3600}h ago"
                }
            } else {
                val paired = databaseService.getPairedDevices().firstOrNull()
                paired?.last_connected_at?.let { "Previously" }
            }
        }.stateIn(scope, SharingStarted.Eagerly, null)
    }

    fun setRelayUrl(url: String) {
        val trimmed = url.trim()
        _relayUrl.value = trimmed
        databaseService.setPreference("e2ee_relay_url", trimmed, isSyncable = false)
        transportLayer.configuredRelayUrl = trimmed
    }

    fun triggerSync() {
        scope.launch {
            transportLayer.probeAndSyncNow()
        }
    }

    fun unpairDevice(peerId: String) {
        databaseService.unpairDevice(peerId)
        transportLayer.updateSyncStateBasedOnPairedDevices()
    }

    fun getPairedDeviceItems(): List<PairedDeviceItem> {
        val devices = databaseService.getPairedDevices()
        return devices.map { dev ->
            val fp = SyncCrypto.computeFingerprint(dev.public_key)
            val lastSynced = if (dev.last_connected_at != null) {
                val elapsed = (System.currentTimeMillis() - dev.last_connected_at) / 1000
                when {
                    elapsed < 60 -> "Just now"
                    elapsed < 3600 -> "${elapsed / 60}m ago"
                    else -> "${elapsed / 3600}h ago"
                }
            } else "Never"
            PairedDeviceItem(
                peerId = dev.peer_id,
                peerName = dev.peer_name,
                peerFingerprint = fp,
                lastSyncedText = lastSynced
            )
        }
    }

    companion object {
        @kotlin.jvm.Volatile
        private var instance: SyncCoordinator? = null

        fun getOrCreate(databaseService: DatabaseService): SyncCoordinator {
            val existing = instance
            if (existing != null && existing.databaseService === databaseService) {
                return existing
            }
            return synchronized(this) {
                val current = instance
                if (current != null && current.databaseService === databaseService) {
                    current
                } else {
                    databaseService.backfillInitialSyncJournalIfNeeded()
                    SyncCoordinator(databaseService = databaseService).also { instance = it }
                }
            }
        }
    }
}
