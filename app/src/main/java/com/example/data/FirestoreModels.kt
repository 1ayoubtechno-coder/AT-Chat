package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MessageType {
    TEXT, VOICE, IMAGE, FILE, CALL_LOG;

    companion object {
        fun fromRaw(raw: String?): MessageType =
            entries.firstOrNull { it.name == raw } ?: TEXT
    }
}

enum class MessageStatus {
    SENT, DELIVERED, READ;

    companion object {
        fun fromRaw(raw: String?): MessageStatus =
            entries.firstOrNull { it.name == raw } ?: SENT
    }
}

enum class ConversationType {
    DIRECT, VAULT;

    companion object {
        fun fromRaw(raw: String?): ConversationType =
            entries.firstOrNull { it.name == raw } ?: DIRECT
    }
}

enum class CallType {
    VOICE, VIDEO;

    companion object {
        fun fromRaw(raw: String?): CallType =
            entries.firstOrNull { it.name == raw } ?: VOICE
    }
}

enum class CallStatus {
    RINGING, ACTIVE, ENDED, DECLINED, MISSED;

    val isTerminal: Boolean get() = this == ENDED || this == DECLINED || this == MISSED

    companion object {
        fun fromRaw(raw: String?): CallStatus =
            entries.firstOrNull { it.name == raw } ?: ENDED
    }
}

@Keep
@IgnoreExtraProperties
data class UserPrivate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val displayName: String = "",
    val handle: String = "",
    val photoUrl: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val photoUrl: String = "",
    val publicKeyBase64: String = "",
    val keyFingerprint: String = "",
    val discoverable: Boolean = true,
    val presence: String = "ONLINE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = ConversationType.DIRECT.name,
    val createdBy: String = "",
    val title: String = "",
    val lastMessageCiphertext: String = "",
    val lastMessageIv: String = "",
    val lastMessageType: String = MessageType.TEXT.name,
    val lastMessageSenderId: String = "",
    val lastMessageAt: Timestamp? = null,
    val verifiedByUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = MessageType.TEXT.name,
    val ciphertext: String = "",
    val iv: String = "",
    val status: String = MessageStatus.SENT.name,
    val attachmentId: String = "",
    val mimeType: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val waveform: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EncryptedAttachment(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val ciphertext: String = "",
    val iv: String = "",
    val mimeType: String = "",
    val byteSize: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallRecord(
    @DocumentId val id: String = "",
    val conversationId: String = "",
    val callerId: String = "",
    val calleeId: String = "",
    val memberUids: List<String> = emptyList(),
    val callType: String = CallType.VOICE.name,
    val status: String = CallStatus.RINGING.name,
    val safetyNumber: String = "",
    val durationSec: Long = 0L,
    val callerName: String = "",
    val calleeName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/** Decrypted presentation model for UI rendering. */
data class DecryptedMessage(
    val message: ChatMessage,
    val type: MessageType,
    val status: MessageStatus,
    val text: String,
    val fileName: String = "",
    val decryptionFailed: Boolean = false,
    val waveformSamples: List<Float> = emptyList()
)

/** Conversation list row with resolved peer profile and decrypted preview. */
data class ConversationPreview(
    val conversation: Conversation,
    val type: ConversationType,
    val title: String,
    val subtitle: String,
    val photoUrl: String,
    val peerProfile: PublicProfile?,
    val isOnline: Boolean,
    val isVerified: Boolean,
    val lastTimestamp: Timestamp?,
    val lastMessageType: MessageType,
    val lastFromMe: Boolean
)
