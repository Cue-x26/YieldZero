package com.yieldzero.prototype.sync.engine

import com.yieldzero.prototype.data.DatabaseService
import com.yieldzero.prototype.gatea.db.Sync_paired_devices
import com.yieldzero.prototype.sync.crypto.SyncCrypto
import java.security.MessageDigest

class SyncEngine(
    val databaseService: DatabaseService
) {

    /**
     * Creates local handshake announcement to send to a remote peer.
     */
    fun createLocalHandshake(peerId: String): SyncHandshake {
        val peer = databaseService.database.appDatabaseQueries.selectPairedDeviceById(peerId).executeAsOneOrNull()
        val local = databaseService.localIdentity
        return SyncHandshake(
            deviceId = local.device_id,
            deviceName = local.device_name,
            currentEpoch = local.current_epoch,
            epochCounter = local.epoch_counter,
            lastKnownPeerEpoch = peer?.last_known_peer_epoch,
            lastReceivedHlc = peer?.last_received_hlc
        )
    }

    /**
     * Evaluates an incoming peer handshake against local pairing record.
     */
    fun evaluateIncomingHandshake(
        peerRecord: Sync_paired_devices?,
        handshake: SyncHandshake
    ): HandshakeDecision {
        if (peerRecord == null) {
            // Not paired yet
            return HandshakeDecision.LOCAL_IS_AUTHORITATIVE
        }

        val storedPeerEpochCounter = peerRecord.last_known_peer_epoch_counter
        return when {
            handshake.epochCounter > storedPeerEpochCounter -> {
                // Peer has undergone an authoritative restore! Normal delta sync must halt.
                HandshakeDecision.AUTHORITATIVE_RESTORE_DETECTED
            }
            handshake.epochCounter < storedPeerEpochCounter -> {
                // Peer is behind our stored epoch counter (local was restored or peer stale)
                HandshakeDecision.LOCAL_IS_AUTHORITATIVE
            }
            else -> {
                // Monotonic epochs match, safe for delta sync
                HandshakeDecision.PROCEED_DELTA_SYNC
            }
        }
    }

    /**
     * Retrieves outbound delta changes since the peer's watermark.
     */
    fun getOutboundDeltas(sinceHlc: String?): List<SyncChangeItem> {
        databaseService.backfillInitialSyncJournalIfNeeded(forceCheck = true)
        val watermark = sinceHlc ?: ""
        val changes = databaseService.database.appDatabaseQueries.selectChangesSinceHlc(watermark).executeAsList()
        return changes.map { row ->
            SyncChangeItem(
                changeId = row.change_id,
                hlc = row.hlc,
                epoch = row.epoch,
                entityType = row.entity_type,
                entityId = row.entity_id,
                operation = row.operation,
                fieldName = row.field_name,
                payloadJson = row.payload_json
            )
        }
    }

    /**
     * Applies an inbound batch of changes using field-level HLC LWW & tombstones.
     * Returns the highest applied HLC, or null if no changes applied.
     */
    fun applyInboundDeltas(
        peerId: String,
        peerEpoch: String,
        peerEpochCounter: Long,
        changes: List<SyncChangeItem>
    ): String? {
        if (changes.isEmpty()) return null

        var highestHlc: HLC? = null

        databaseService.database.transaction {
            for (item in changes) {
                val hlc = HLC.parseOrNull(item.hlc) ?: continue
                val success = if (item.operation == "DELETE") {
                    databaseService.applyRemoteDelete(
                        entityType = item.entityType,
                        entityId = item.entityId,
                        remoteHlc = hlc,
                        remoteEpoch = item.epoch
                    )
                } else {
                    databaseService.applyRemoteFieldUpdate(
                        entityType = item.entityType,
                        entityId = item.entityId,
                        fieldName = item.fieldName ?: "",
                        value = item.payloadJson,
                        remoteHlc = hlc,
                        remoteEpoch = item.epoch
                    )
                }

                if (success) {
                    val prev = highestHlc
                    if (prev == null || hlc > prev) {
                        highestHlc = hlc
                    }
                }
            }

            highestHlc?.let { h ->
                databaseService.updatePeerSyncWatermark(
                    peerId = peerId,
                    lastReceivedHlc = h.toString(),
                    lastKnownPeerEpoch = peerEpoch,
                    lastKnownPeerEpochCounter = peerEpochCounter
                )
            }
        }

        if (highestHlc != null) {
            databaseService.reloadAll()
        }
        return highestHlc?.toString()
    }

    /**
     * Returns hashes of attachments present in SQLite but missing on local disk.
     */
    fun getMissingAttachmentHashes(): List<String> {
        val attachments = databaseService.database.appDatabaseQueries.selectAllActiveAttachments().executeAsList()
        val missing = mutableListOf<String>()
        for (att in attachments) {
            val f = databaseService.getAttachmentFile(att.file_name)
            if (f == null || !f.exists() || f.length() == 0L) {
                missing.add(att.content_hash)
            }
        }
        return missing
    }

    /**
     * Packages attachment binary by its SHA-256 hash.
     */
    fun exportAttachmentByHash(contentHash: String): SyncAttachmentPayload? {
        val att = databaseService.database.appDatabaseQueries.selectAttachmentByHash(contentHash).executeAsOneOrNull()
            ?: return null
        val bytes = databaseService.getAttachmentBytes(att.file_name) ?: return null
        return SyncAttachmentPayload(
            fileName = att.file_name,
            contentHash = att.content_hash,
            byteSize = bytes.size.toLong(),
            mimeType = att.mime_type,
            dataB64 = SyncCrypto.toBase64(bytes)
        )
    }

    /**
     * Imports attachment binary, verifying SHA-256 integrity before writing.
     */
    fun importAttachment(payload: SyncAttachmentPayload): Boolean {
        val bytes = try {
            SyncCrypto.fromBase64(payload.dataB64)
        } catch (_: Exception) {
            return false
        }

        // Verify SHA-256 hash
        val digest = MessageDigest.getInstance("SHA-256")
        val computedHash = digest.digest(bytes).joinToString("") { "%02x".format(it) }
        if (!computedHash.equals(payload.contentHash, ignoreCase = true)) {
            return false // Reject corrupt binary
        }

        databaseService.saveAttachmentBytes(payload.fileName, bytes)
        databaseService.reloadAll()
        return true
    }

    /**
     * Records that peer has acknowledged our sent HLC, allowing garbage collection.
     */
    fun onPeerAcknowledged(peerId: String, acknowledgedHlc: String) {
        databaseService.updatePeerAcknowledgedWatermark(peerId, acknowledgedHlc)
    }
}
