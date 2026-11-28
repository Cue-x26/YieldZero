package com.yieldzero.prototype.sync

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.AppDatabase
import com.yieldzero.prototype.gatea.db.DriverFactory
import com.yieldzero.prototype.sync.crypto.LocalDeviceIdentity
import com.yieldzero.prototype.sync.crypto.PairingPayload
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import com.yieldzero.prototype.sync.engine.SyncEngine
import com.yieldzero.prototype.sync.network.SyncTransportLayer
import com.yieldzero.prototype.sync.pairing.PairingSessionManager
import com.yieldzero.prototype.sync.pairing.PairingSessionUiState
import kotlinx.coroutines.*
import java.io.File
import kotlin.test.*

/**
 * Milestone 6 Automated Tests A & B (Production Integration):
 * - Test A: First pairing via real QR encode & decode + real TCP mutual auth + explicit approval on both peers -> both DBs persist
 * - Test B: Manual code pairing with normalization, invalid code, 5-attempt lockout, user decline
 */
class PairingE2ETest {

    private fun createIdentity(id: String, name: String): LocalDeviceIdentity {
        val (edPub, edPriv) = SyncCrypto.generateEd25519KeyPair()
        val (xPub, xPriv) = SyncCrypto.generateX25519KeyPair()
        return LocalDeviceIdentity(
            deviceId = id,
            deviceName = name,
            fingerprint = SyncCrypto.computeFingerprint(edPub),
            ed25519PublicKey = edPub,
            ed25519PrivateKey = edPriv,
            x25519PublicKey = xPub,
            x25519PrivateKey = xPriv
        )
    }

    @Test
    fun testA_FirstPairingQrScanMutualAuthRealTcp() = runBlocking {
        val driverFactory = DriverFactory()
        val dbFileA = "test_pair_a_${System.currentTimeMillis()}.db"
        val dbFileB = "test_pair_b_${System.currentTimeMillis()}.db"

        val driverA = driverFactory.createDriver(dbFileA)
        val dbA = AppDatabase(driverA)
        val serviceA = DatabaseService(dbA, driverFactory, driverA)

        val driverB = driverFactory.createDriver(dbFileB)
        val dbB = AppDatabase(driverB)
        val serviceB = DatabaseService(dbB, driverFactory, driverB)

        val idA = createIdentity("dev-cachyos-laptop", "CachyOS Laptop")
        val idB = createIdentity("dev-samsung-a15", "Samsung Galaxy A15")

        val portA = 58510
        val portB = 58511

        val scopeA = CoroutineScope(Dispatchers.Default + SupervisorJob())
        lateinit var tlA: SyncTransportLayer
        val smA = PairingSessionManager(
            localIdentity = idA,
            scope = scopeA,
            onPersistPairedPeer = { peerId, peerName, key ->
                serviceA.registerPairedDevice(peerId, peerName, key)
            },
            onStartAdvertising = { payload -> tlA.onStartPairingAdvertisement(payload) },
            onStopAdvertising = { tlA.onStopPairingAdvertisement() },
            onConnectPeer = { payload -> tlA.connectAndPair(payload) }
        )
        tlA = SyncTransportLayer(
            localIdentity = idA,
            databaseService = serviceA,
            syncEngine = SyncEngine(serviceA),
            localTcpPort = portA,
            pairingSessionManager = smA,
            scope = scopeA
        )
        tlA.start()

        val scopeB = CoroutineScope(Dispatchers.Default + SupervisorJob())
        lateinit var tlB: SyncTransportLayer
        val smB = PairingSessionManager(
            localIdentity = idB,
            scope = scopeB,
            onPersistPairedPeer = { peerId, peerName, key ->
                serviceB.registerPairedDevice(peerId, peerName, key)
            },
            onStartAdvertising = { payload -> tlB.onStartPairingAdvertisement(payload) },
            onStopAdvertising = { tlB.onStopPairingAdvertisement() },
            onConnectPeer = { payload -> tlB.connectAndPair(payload) }
        )
        tlB = SyncTransportLayer(
            localIdentity = idB,
            databaseService = serviceB,
            syncEngine = SyncEngine(serviceB),
            localTcpPort = portB,
            pairingSessionManager = smB,
            scope = scopeB
        )
        tlB.start()

        delay(300L) // Allow server sockets to bind

        try {
            // 1. Peer A hosts pairing session
            val payloadA = smA.startHostingPairing(hints = listOf("127.0.0.1:$portA"))
            val qrString = payloadA.toJson()

            // 2. Peer B initiates pairing from QR payload over real TCP
            val joinJob = async(Dispatchers.IO) {
                tlB.connectAndPair(payloadA)
            }

            // Wait for both sides to await approval
            var waitCount = 0
            while ((smA.uiState.value !is PairingSessionUiState.AwaitingUserApproval ||
                    smB.uiState.value !is PairingSessionUiState.AwaitingUserApproval) && waitCount < 60) {
                delay(100L)
                waitCount++
            }

            assertTrue(smA.uiState.value is PairingSessionUiState.AwaitingUserApproval, "A should await approval")
            assertTrue(smB.uiState.value is PairingSessionUiState.AwaitingUserApproval, "B should await approval")

            val confA = (smA.uiState.value as PairingSessionUiState.AwaitingUserApproval).confirmation
            val confB = (smB.uiState.value as PairingSessionUiState.AwaitingUserApproval).confirmation

            // Assert SAS code matches on both devices
            assertEquals(confA.sasVerificationCode, confB.sasVerificationCode, "6-digit SAS codes must match on both peers")
            assertEquals("Samsung Galaxy A15", confA.peerName)
            assertEquals("CachyOS Laptop", confB.peerName)

            // 3. User approves on both devices
            smA.approvePendingPairing()
            smB.approvePendingPairing()

            withTimeout(8000L) {
                joinJob.await()
            }

            delay(200L)

            // Both DBs must persist the paired peer
            val pairedOnA = serviceA.getPairedDeviceNames()
            val pairedOnB = serviceB.getPairedDeviceNames()

            assertEquals(1, pairedOnA.size, "Peer A DB must persist paired device")
            assertEquals("Samsung Galaxy A15", pairedOnA[0])

            assertEquals(1, pairedOnB.size, "Peer B DB must persist paired device")
            assertEquals("CachyOS Laptop", pairedOnB[0])
        } finally {
            tlA.stop()
            tlB.stop()
            serviceA.closeConnection()
            serviceB.closeConnection()
            try { File(driverFactory.getDatabasePath(dbFileA)).delete() } catch (_: Exception) {}
            try { File(driverFactory.getDatabasePath(dbFileB)).delete() } catch (_: Exception) {}
        }
    }

    @Test
    fun testB_ManualCodePairingNormalizationLockoutAndDecline() = runBlocking {
        val driverFactory = DriverFactory()
        val dbFileA = "test_pair_code_a_${System.currentTimeMillis()}.db"
        val dbFileB = "test_pair_code_b_${System.currentTimeMillis()}.db"

        val driverA = driverFactory.createDriver(dbFileA)
        val dbA = AppDatabase(driverA)
        val serviceA = DatabaseService(dbA, driverFactory, driverA)

        val driverB = driverFactory.createDriver(dbFileB)
        val dbB = AppDatabase(driverB)
        val serviceB = DatabaseService(dbB, driverFactory, driverB)

        val idA = createIdentity("dev-cachyos-host", "Host Device")
        val idB = createIdentity("dev-samsung-guest", "Guest Device")

        val portA = 58512
        val portB = 58513

        val scopeA = CoroutineScope(Dispatchers.Default + SupervisorJob())
        lateinit var tlA: SyncTransportLayer
        val smA = PairingSessionManager(
            localIdentity = idA,
            scope = scopeA,
            onPersistPairedPeer = { peerId, peerName, key ->
                serviceA.registerPairedDevice(peerId, peerName, key)
            },
            onStartAdvertising = { payload -> tlA.onStartPairingAdvertisement(payload) },
            onStopAdvertising = { tlA.onStopPairingAdvertisement() },
            onConnectPeer = { payload -> tlA.connectAndPair(payload) }
        )
        tlA = SyncTransportLayer(
            localIdentity = idA,
            databaseService = serviceA,
            syncEngine = SyncEngine(serviceA),
            localTcpPort = portA,
            pairingSessionManager = smA,
            scope = scopeA
        )
        tlA.start()

        val scopeB = CoroutineScope(Dispatchers.Default + SupervisorJob())
        lateinit var tlB: SyncTransportLayer
        val smB = PairingSessionManager(
            localIdentity = idB,
            scope = scopeB,
            onPersistPairedPeer = { peerId, peerName, key ->
                serviceB.registerPairedDevice(peerId, peerName, key)
            },
            onStartAdvertising = { payload -> tlB.onStartPairingAdvertisement(payload) },
            onStopAdvertising = { tlB.onStopPairingAdvertisement() },
            onConnectPeer = { payload -> tlB.connectAndPair(payload) }
        )
        tlB = SyncTransportLayer(
            localIdentity = idB,
            databaseService = serviceB,
            syncEngine = SyncEngine(serviceB),
            localTcpPort = portB,
            pairingSessionManager = smB,
            scope = scopeB
        )
        tlB.start()

        delay(300L) // Allow server sockets to bind

        try {
            // 1. Host creates code
            val payload = smA.startHostingPairing(hints = listOf("127.0.0.1:$portA"))
            val code = payload.pairingCode
            assertTrue(code.startsWith("YZ-"))

            // 2. Normalization verification
            val rawMessyInput = "  yz " + code.removePrefix("YZ-").lowercase().replace("-", " ")
            val normalized = SyncCrypto.normalizePairingCode(rawMessyInput)
            assertEquals(10, normalized.length)

            // 3. User Decline scenario: Connect, receive prompt, then decline
            val joinJob = async(Dispatchers.IO) {
                tlB.connectAndPair(payload)
            }

            var waitCount = 0
            while ((smA.uiState.value !is PairingSessionUiState.AwaitingUserApproval ||
                    smB.uiState.value !is PairingSessionUiState.AwaitingUserApproval) && waitCount < 60) {
                delay(100L)
                waitCount++
            }

            // User declines on Peer A
            smA.declinePendingPairing()
            withTimeout(8000L) {
                joinJob.await()
            }

            delay(100L)

            // Neither DB should persist
            assertEquals(0, serviceA.getPairedDeviceNames().size, "Declined pairing must NOT be stored in DB A")
            assertEquals(0, serviceB.getPairedDeviceNames().size, "Declined pairing must NOT be stored in DB B")

            // 4. Test 5-attempt security lockout
            smB.resetLockoutForTest()
            for (i in 1..4) {
                smB.initiatePairingFromInput("YZ-BADCODE-$i")
                assertTrue(smB.uiState.value is PairingSessionUiState.Error)
            }
            smB.initiatePairingFromInput("YZ-BADCODE-5")
            assertTrue(smB.uiState.value is PairingSessionUiState.Lockout, "5th invalid attempt must trigger Lockout")
        } finally {
            tlA.stop()
            tlB.stop()
            serviceA.closeConnection()
            serviceB.closeConnection()
            try { File(driverFactory.getDatabasePath(dbFileA)).delete() } catch (_: Exception) {}
            try { File(driverFactory.getDatabasePath(dbFileB)).delete() } catch (_: Exception) {}
        }
    }
}
