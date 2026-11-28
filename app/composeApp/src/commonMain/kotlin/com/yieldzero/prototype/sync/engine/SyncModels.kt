package com.yieldzero.prototype.sync.engine

enum class HandshakeDecision {
    PROCEED_DELTA_SYNC,
    AUTHORITATIVE_RESTORE_DETECTED,
    LOCAL_IS_AUTHORITATIVE
}

data class SyncHandshake(
    val deviceId: String,
    val deviceName: String,
    val currentEpoch: String,
    val epochCounter: Long,
    val lastKnownPeerEpoch: String? = null,
    val lastReceivedHlc: String? = null
)

data class SyncChangeItem(
    val changeId: Long = 0L,
    val hlc: String,
    val epoch: String,
    val entityType: String,
    val entityId: String,
    val operation: String, // "FIELD_UPDATE" or "DELETE"
    val fieldName: String? = null,
    val payloadJson: String? = null
)

data class SyncDeltaBatch(
    val senderDeviceId: String,
    val changes: List<SyncChangeItem>,
    val highestHlc: String?,
    val hasMore: Boolean = false
)

data class SyncAttachmentPayload(
    val fileName: String,
    val contentHash: String,
    val byteSize: Long,
    val mimeType: String,
    val dataB64: String
)

data class SyncAck(
    val acknowledgedHlc: String
)

sealed class SyncMessage {
    data class Handshake(val payload: SyncHandshake) : SyncMessage()
    data class HandshakeReply(
        val decision: HandshakeDecision,
        val localEpoch: String,
        val localEpochCounter: Long,
        val reason: String? = null
    ) : SyncMessage()
    data class Deltas(val batch: SyncDeltaBatch) : SyncMessage()
    data class Ack(val ack: SyncAck) : SyncMessage()
    data class AttachmentRequest(val neededContentHashes: List<String>) : SyncMessage()
    data class AttachmentResponse(val attachments: List<SyncAttachmentPayload>) : SyncMessage()
    data class SyncComplete(val summary: String) : SyncMessage()
    data class SyncError(val message: String) : SyncMessage()
}
