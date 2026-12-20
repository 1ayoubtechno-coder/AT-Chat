package com.example.data

import com.example.crypto.CryptoManager
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONObject
import java.util.UUID
import javax.crypto.SecretKey

class ChatRepository(
    private val db: FirebaseFirestore,
    private val crypto: CryptoManager,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun vaultConversationId(uid: String): String = "vault_$uid"

    fun directConversationId(uidA: String, uidB: String): String {
        val sorted = listOf(uidA, uidB).sorted()
        return "dm_${sorted[0]}_${sorted[1]}"
    }

    suspend fun bootstrapUserAndVault(
        displayNameFallback: String,
        email: String?,
        photoUrl: String?,
        discoverable: Boolean
    ): Result<Unit> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val keyInfo = crypto.ensureIdentityKey()
            val safeDisplayName = displayNameFallback.trim().ifBlank { "ChatAppAT User" }.take(60)
            val safePhoto = photoUrl?.take(500).orEmpty()
            val safeEmail = email?.take(160).orEmpty()

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val existingHandle = userSnap.getString("handle")?.takeIf { it.length in 2..32 }
            val handle = existingHandle ?: generateHandle(safeDisplayName, uid)
            val existingName = userSnap.getString("displayName")?.takeIf { it.isNotBlank() } ?: safeDisplayName

            if (!userSnap.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", uid)
                    if (safeEmail.isNotBlank()) put("email", safeEmail)
                    put("displayName", existingName)
                    put("handle", handle)
                    if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
                    put("publicKeyBase64", keyInfo.publicKeyBase64)
                    put("keyFingerprint", keyInfo.fingerprint)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                userRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    if (safeEmail.isNotBlank()) put("email", safeEmail)
                    if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
                    put("publicKeyBase64", keyInfo.publicKeyBase64)
                    put("keyFingerprint", keyInfo.fingerprint)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                userRef.update(updates).await()
            }

            val pubRef = db.collection("public_profiles").document(uid)
            val pubSnap = pubRef.get().await()
            if (!pubSnap.exists()) {
                val pubPayload = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", existingName)
                    put("handle", handle)
                    if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
                    put("publicKeyBase64", keyInfo.publicKeyBase64)
                    put("keyFingerprint", keyInfo.fingerprint)
                    put("discoverable", discoverable)
                    put("presence", "ONLINE")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                pubRef.set(pubPayload).await()
            } else {
                val pubUpdates = buildMap<String, Any> {
                    if (safePhoto.isNotBlank()) put("photoUrl", safePhoto)
                    put("publicKeyBase64", keyInfo.publicKeyBase64)
                    put("keyFingerprint", keyInfo.fingerprint)
                    put("discoverable", discoverable)
                    put("presence", "ONLINE")
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                pubRef.update(pubUpdates).await()
            }

            // Ensure personal Encrypted Vault exists so single-user sessions are immediately useful
            val vaultId = vaultConversationId(uid)
            val vaultRef = db.collection("conversations").document(vaultId)
            val vaultSnap = vaultRef.get().await()
            if (!vaultSnap.exists()) {
                val convKey = crypto.deriveConversationKey(vaultId, keyInfo.publicKeyBase64)
                val welcomeEnc = crypto.encryptString(
                    convKey,
                    "Welcome to your Encrypted Vault. Notes, voice memos, and files here are secured with AES-256-GCM."
                )
                val vaultPayload = mapOf(
                    "memberUids" to listOf(uid),
                    "type" to ConversationType.VAULT.name,
                    "createdBy" to uid,
                    "title" to "Encrypted Vault",
                    "lastMessageCiphertext" to welcomeEnc.ciphertextBase64,
                    "lastMessageIv" to welcomeEnc.ivBase64,
                    "lastMessageType" to MessageType.TEXT.name,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "verifiedByUids" to listOf(uid),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                vaultRef.set(vaultPayload).await()

                val msgRef = vaultRef.collection("messages").document()
                val welcomeMsgPayload = mapOf(
                    "senderId" to uid,
                    "memberUids" to listOf(uid),
                    "type" to MessageType.TEXT.name,
                    "ciphertext" to welcomeEnc.ciphertextBase64,
                    "iv" to welcomeEnc.ivBase64,
                    "status" to MessageStatus.READ.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                msgRef.set(welcomeMsgPayload).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(displayName: String, handle: String, discoverable: Boolean): Result<Unit> {
        val cleanName = displayName.trim()
        val cleanHandle = handle.trim().removePrefix("@").lowercase()
        if (cleanName.length !in 1..60) {
            return Result.failure(IllegalArgumentException("Display name must be 1 to 60 characters."))
        }
        if (cleanHandle.length !in 2..32 || !cleanHandle.matches(Regex("^[a-z0-9._-]+$"))) {
            return Result.failure(IllegalArgumentException("Handle must be 2–32 chars (letters, numbers, ., _, -)."))
        }
        return try {
            val uid = requireUserId()
            db.collection("users").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "handle" to cleanHandle,
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    suspend fun updatePresence(presence: String): Result<Unit> {
        val valid = if (presence in listOf("ONLINE", "AWAY", "OFFLINE")) presence else "OFFLINE"
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "presence" to valid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/$uid")
            Result.failure(e)
        }
    }

    suspend fun setDiscoverable(discoverable: Boolean): Result<Unit> {
        return try {
            val uid = requireUserId()
            db.collection("public_profiles").document(uid).update(
                mapOf(
                    "discoverable" to discoverable,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "public_profiles/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    fun observeMyProfile(): Flow<UserPrivate?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap -> snap.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    fun observePublicProfiles(): Flow<List<PublicProfile>> = flow {
        val uid = requireUserId()
        val path = "public_profiles"
        emitAll(
            db.collection("public_profiles")
                .whereEqualTo("discoverable", true)
                .limit(50)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeConversations(): Flow<List<Conversation>> = flow {
        val uid = requireUserId()
        val path = "conversations"
        emitAll(
            db.collection("conversations")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<Conversation> { it.type == ConversationType.VAULT.name }
                                .thenByDescending { it.lastMessageAt ?: it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMessages(conversationId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId()
        val path = "conversations/$conversationId/messages"
        emitAll(
            db.collection("conversations").document(conversationId)
                .collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeCalls(): Flow<List<CallRecord>> = flow {
        val uid = requireUserId()
        val path = "calls"
        emitAll(
            db.collection("calls")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfActive(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun getOrCreateDirectConversation(peerUid: String): Result<Conversation> {
        return try {
            val uid = requireUserId()
            if (peerUid == uid) {
                val vaultId = vaultConversationId(uid)
                val snap = db.collection("conversations").document(vaultId).get().await()
                val conv = snap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: error("Vault conversation not found.")
                return Result.success(conv)
            }
            val convId = directConversationId(uid, peerUid)
            val convRef = db.collection("conversations").document(convId)
            val snap = convRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (existing != null) return Result.success(existing)
            }
            val memberUids = listOf(uid, peerUid).sorted()
            val payload = mapOf(
                "memberUids" to memberUids,
                "type" to ConversationType.DIRECT.name,
                "createdBy" to uid,
                "verifiedByUids" to emptyList<String>(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            convRef.set(payload).await()
            val created = convRef.get().await()
                .toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Failed to load created conversation.")
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "conversations")
            Result.failure(e)
        }
    }

    suspend fun sendTextMessage(
        conversation: Conversation,
        sessionKey: SecretKey,
        plaintext: String
    ): Result<Unit> {
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return Result.success(Unit)
        if (trimmed.length > 4000) {
            return Result.failure(IllegalArgumentException("Message must be 4,000 characters or fewer."))
        }
        return sendEnvelope(
            conversation = conversation,
            sessionKey = sessionKey,
            type = MessageType.TEXT,
            plaintextBody = trimmed
        )
    }

    suspend fun sendCallLogMessage(
        conversation: Conversation,
        sessionKey: SecretKey,
        callType: CallType,
        status: CallStatus,
        durationSec: Long
    ): Result<Unit> {
        val label = buildString {
            append(if (callType == CallType.VIDEO) "Video call" else "Voice call")
            append(" • ")
            when (status) {
                CallStatus.DECLINED -> append("Declined")
                CallStatus.MISSED -> append("Missed")
                else -> append(formatDurationSec(durationSec))
            }
        }
        return sendEnvelope(
            conversation = conversation,
            sessionKey = sessionKey,
            type = MessageType.CALL_LOG,
            plaintextBody = label,
            durationMs = durationSec * 1000L
        )
    }

    suspend fun sendEncryptedAttachmentMessage(
        conversation: Conversation,
        sessionKey: SecretKey,
        type: MessageType,
        rawBytes: ByteArray,
        mimeType: String,
        fileName: String,
        durationMs: Long = 0L,
        waveform: String = ""
    ): Result<Unit> {
        if (rawBytes.size > MAX_RAW_ATTACHMENT_BYTES) {
            return Result.failure(IllegalArgumentException("Encrypted inline sharing supports files up to 450 KB."))
        }
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        val convRef = db.collection("conversations").document(conversation.id)
        val attachmentId = "att_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        return try {
            val encBlob = crypto.encryptBytes(sessionKey, rawBytes)
            val attachmentPayload = mapOf(
                "senderId" to uid,
                "memberUids" to conversation.memberUids,
                "ciphertext" to encBlob.ciphertextBase64,
                "iv" to encBlob.ivBase64,
                "mimeType" to mimeType.take(120).ifBlank { "application/octet-stream" },
                "byteSize" to encBlob.ciphertextBase64.length.toLong(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            convRef.collection("attachments").document(attachmentId).set(attachmentPayload).await()

            val metaJson = JSONObject().apply {
                put("fileName", fileName.take(120))
                put("label", when (type) {
                    MessageType.VOICE -> "Voice note (${formatDurationSec(durationMs / 1000L)})"
                    MessageType.IMAGE -> "Encrypted photo"
                    else -> fileName.take(120).ifBlank { "Encrypted file" }
                })
            }.toString()

            sendEnvelope(
                conversation = conversation,
                sessionKey = sessionKey,
                type = type,
                plaintextBody = metaJson,
                attachmentId = attachmentId,
                mimeType = mimeType.take(120),
                fileSizeBytes = rawBytes.size.toLong(),
                durationMs = durationMs,
                waveform = waveform.take(400)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "${convRef.path}/attachments/$attachmentId")
            Result.failure(e)
        }
    }

    suspend fun fetchAndDecryptAttachment(
        conversationId: String,
        attachmentId: String,
        sessionKey: SecretKey
    ): Result<ByteArray> {
        val path = "conversations/$conversationId/attachments/$attachmentId"
        return try {
            requireUserId()
            val snap = db.document(path).get().await()
            val attachment = snap.toObject(EncryptedAttachment::class.java)
                ?: error("Encrypted attachment unavailable.")
            val bytes = crypto.decryptBytes(sessionKey, attachment.ciphertext, attachment.iv)
                ?: error("Unable to decrypt attachment with current session key.")
            Result.success(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    private suspend fun sendEnvelope(
        conversation: Conversation,
        sessionKey: SecretKey,
        type: MessageType,
        plaintextBody: String,
        attachmentId: String? = null,
        mimeType: String? = null,
        fileSizeBytes: Long? = null,
        durationMs: Long? = null,
        waveform: String? = null
    ): Result<Unit> {
        val convRef = db.collection("conversations").document(conversation.id)
        return try {
            val uid = requireUserId()
            val encrypted = crypto.encryptString(sessionKey, plaintextBody)
            val msgRef = convRef.collection("messages").document()

            val msgPayload = buildMap<String, Any> {
                put("senderId", uid)
                put("memberUids", conversation.memberUids)
                put("type", type.name)
                put("ciphertext", encrypted.ciphertextBase64)
                put("iv", encrypted.ivBase64)
                put("status", MessageStatus.SENT.name)
                if (!attachmentId.isNullOrBlank()) put("attachmentId", attachmentId)
                if (!mimeType.isNullOrBlank()) put("mimeType", mimeType)
                if (fileSizeBytes != null && fileSizeBytes >= 0L) put("fileSizeBytes", fileSizeBytes)
                if (durationMs != null && durationMs >= 0L) put("durationMs", durationMs)
                if (!waveform.isNullOrBlank()) put("waveform", waveform)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            // Preview payload strictly <= 8192 chars (encrypted!)
            val previewSource = when (type) {
                MessageType.TEXT -> plaintextBody.take(180)
                MessageType.VOICE -> "Voice note • ${formatDurationSec((durationMs ?: 0L) / 1000L)}"
                MessageType.IMAGE -> "Encrypted photo"
                MessageType.FILE -> {
                    try { JSONObject(plaintextBody).optString("fileName", "Encrypted file") }
                    catch (_: Exception) { "Encrypted file" }
                }
                MessageType.CALL_LOG -> plaintextBody.take(120)
            }
            val encryptedPreview = crypto.encryptString(sessionKey, previewSource)

            val batch = db.batch()
            batch.set(msgRef, msgPayload)
            batch.update(
                convRef,
                mapOf(
                    "lastMessageCiphertext" to encryptedPreview.ciphertextBase64,
                    "lastMessageIv" to encryptedPreview.ivBase64,
                    "lastMessageType" to type.name,
                    "lastMessageSenderId" to uid,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "${convRef.path}/messages")
            Result.failure(e)
        }
    }

    suspend fun markConversationVerified(conversation: Conversation): Result<Unit> {
        return try {
            val uid = requireUserId()
            val updated = (conversation.verifiedByUids + uid).distinct().take(2)
            db.collection("conversations").document(conversation.id).update(
                mapOf(
                    "verifiedByUids" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
            Result.failure(e)
        }
    }

    suspend fun markMessagesRead(conversationId: String, messageIds: List<String>): Result<Unit> {
        if (messageIds.isEmpty()) return Result.success(Unit)
        return try {
            requireUserId()
            val batch = db.batch()
            val col = db.collection("conversations").document(conversationId).collection("messages")
            messageIds.take(25).forEach { id ->
                batch.update(
                    col.document(id),
                    mapOf(
                        "status" to MessageStatus.READ.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$conversationId/messages")
            Result.failure(e)
        }
    }

    suspend fun deleteMessage(conversationId: String, messageId: String, attachmentId: String): Result<Unit> {
        val path = "conversations/$conversationId/messages/$messageId"
        return try {
            requireUserId()
            val convRef = db.collection("conversations").document(conversationId)
            val batch = db.batch()
            batch.delete(convRef.collection("messages").document(messageId))
            if (attachmentId.isNotBlank()) {
                batch.delete(convRef.collection("attachments").document(attachmentId))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun startCall(
        conversation: Conversation,
        calleeId: String,
        callerName: String,
        calleeName: String,
        callType: CallType,
        safetyNumber: String
    ): Result<CallRecord> {
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val path = "calls/$callId"
        return try {
            val uid = requireUserId()
            val members = if (calleeId == uid) listOf(uid) else listOf(uid, calleeId).sorted()
            val payload = buildMap<String, Any> {
                put("conversationId", conversation.id)
                put("callerId", uid)
                put("calleeId", calleeId)
                put("memberUids", members)
                put("callType", callType.name)
                put("status", CallStatus.RINGING.name)
                if (safetyNumber.isNotBlank()) put("safetyNumber", safetyNumber.replace("\n", " ").take(128))
                put("durationSec", 0L)
                put("callerName", callerName.trim().ifBlank { "ChatAppAT User" }.take(60))
                put("calleeName", calleeName.trim().ifBlank { "Contact" }.take(60))
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            val docRef = db.document(path)
            docRef.set(payload).await()
            val created = docRef.get().await()
                .toObject(CallRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: CallRecord(
                    id = callId,
                    conversationId = conversation.id,
                    callerId = uid,
                    calleeId = calleeId,
                    memberUids = members,
                    callType = callType.name,
                    status = CallStatus.RINGING.name,
                    safetyNumber = safetyNumber,
                    durationSec = 0L,
                    callerName = callerName,
                    calleeName = calleeName
                )
            Result.success(created)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: CallStatus, durationSec: Long = 0L): Result<Unit> {
        val path = "calls/$callId"
        return try {
            requireUserId()
            db.document(path).update(
                mapOf(
                    "status" to status.name,
                    "durationSec" to durationSec.coerceIn(0L, 86400L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfActive(
        error: Throwable,
        expectedUid: String,
        operation: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: error
        if (auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, operation, path)
        }
    }

    private fun generateHandle(displayName: String, uid: String): String {
        val base = displayName.lowercase()
            .replace(Regex("[^a-z0-9]+"), "")
            .take(14)
            .ifBlank { "user" }
        val suffix = uid.lowercase().replace(Regex("[^a-z0-9]"), "").take(4).ifBlank { "01" }
        return "${base}_$suffix".take(32)
    }

    companion object {
        const val MAX_RAW_ATTACHMENT_BYTES = 450 * 1024 // 450 KB raw -> ~600 KB base64 ciphertext
        fun formatDurationSec(seconds: Long): String {
            val s = seconds.coerceAtLeast(0L)
            val m = s / 60L
            val r = s % 60L
            return "%d:%02d".format(m, r)
        }
    }
}
