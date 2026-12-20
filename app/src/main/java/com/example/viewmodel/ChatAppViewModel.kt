package com.example.viewmodel

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.CryptoManager
import com.example.data.CallRecord
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.ChatMessage
import com.example.data.ChatPreferences
import com.example.data.ChatRepository
import com.example.data.Conversation
import com.example.data.ConversationPreview
import com.example.data.ConversationType
import com.example.data.DecryptedMessage
import com.example.data.MessageStatus
import com.example.data.MessageType
import com.example.data.PrivacyPreferences
import com.example.data.PublicProfile
import com.example.data.UserPrivate
import com.example.data.unwrapFirestoreError
import com.example.media.EncryptedMediaHelper
import com.example.media.VoiceNoteManager
import com.example.media.VoicePlaybackState
import com.example.media.VoiceRecorderState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import javax.crypto.SecretKey

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class MainTab { CHATS, CALLS, CONTACTS }

data class ActiveCallUi(
    val record: CallRecord,
    val isOutgoing: Boolean,
    val peerName: String,
    val peerPhotoUrl: String,
    val elapsedSec: Long = 0L,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = false
)

class ChatAppViewModel(
    private val appContext: Context,
    private val repository: ChatRepository,
    private val crypto: CryptoManager,
    private val preferences: ChatPreferences,
    private val voiceManager: VoiceNoteManager,
    val currentUserId: String,
    private val initialDisplayName: String,
    private val initialEmail: String?,
    private val initialPhotoUrl: String?
) : ViewModel() {

    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val _selectedTab = MutableStateFlow(MainTab.CHATS)
    val selectedTab: StateFlow<MainTab> = _selectedTab.asStateFlow()

    private val _chatSearch = MutableStateFlow("")
    val chatSearch: StateFlow<String> = _chatSearch.asStateFlow()

    private val _contactSearch = MutableStateFlow("")
    val contactSearch: StateFlow<String> = _contactSearch.asStateFlow()

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _messagesState = MutableStateFlow<UiState<List<DecryptedMessage>>>(UiState.Success(emptyList()))
    val messagesState: StateFlow<UiState<List<DecryptedMessage>>> = _messagesState.asStateFlow()

    private val _decryptedAttachments = MutableStateFlow<Map<String, ByteArray>>(emptyMap())
    val decryptedAttachments: StateFlow<Map<String, ByteArray>> = _decryptedAttachments.asStateFlow()

    private val _isUploadingAttachment = MutableStateFlow(false)
    val isUploadingAttachment: StateFlow<Boolean> = _isUploadingAttachment.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _activeCall = MutableStateFlow<ActiveCallUi?>(null)
    val activeCall: StateFlow<ActiveCallUi?> = _activeCall.asStateFlow()

    val recorderState: StateFlow<VoiceRecorderState> = voiceManager.recorderState
    val playbackState: StateFlow<VoicePlaybackState> = voiceManager.playbackState

    val privacyPrefs: StateFlow<PrivacyPreferences> = preferences.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PrivacyPreferences())

    val myProfile: StateFlow<UserPrivate?> = repository.observeMyProfile()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing profile", unwrapFirestoreError(error))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    val contactsState: StateFlow<UiState<List<PublicProfile>>> = repository.observePublicProfiles()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .combine(_contactSearch) { list, query ->
            val others = list.filter { it.userId != currentUserId }
            val filtered = if (query.isBlank()) others else {
                val q = query.trim().lowercase()
                others.filter {
                    it.displayName.lowercase().contains(q) || it.handle.lowercase().contains(q)
                }
            }
            UiState.Success(filtered) as UiState<List<PublicProfile>>
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    private val rawProfiles: StateFlow<List<PublicProfile>> = repository.observePublicProfiles()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    private val rawConversations: StateFlow<List<Conversation>> = repository.observeConversations()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing conversations", unwrapFirestoreError(error))
            emit(emptyList())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val conversationsState: StateFlow<UiState<List<ConversationPreview>>> = combine(
        rawConversations,
        rawProfiles,
        _chatSearch,
        myProfile
    ) { conversations, profiles, query, me ->
        val profileMap = profiles.associateBy { it.userId }
        val previews = conversations.map { conv ->
            val type = ConversationType.fromRaw(conv.type)
            val peerId = conv.memberUids.firstOrNull { it != currentUserId }
            val peer = if (peerId != null) profileMap[peerId] else null
            val key = deriveSessionKey(conv, peer?.publicKeyBase64 ?: me?.publicKeyBase64)
            val msgType = MessageType.fromRaw(conv.lastMessageType)
            val decryptedPreview = if (conv.lastMessageCiphertext.isNotBlank() && conv.lastMessageIv.isNotBlank()) {
                crypto.decryptString(key, conv.lastMessageCiphertext, conv.lastMessageIv) ?: "Encrypted message"
            } else {
                if (type == ConversationType.VAULT) "Private encrypted space" else "End-to-end encrypted chat started"
            }
            val title = when {
                type == ConversationType.VAULT -> "Encrypted Vault"
                peer != null -> peer.displayName
                conv.title.isNotBlank() -> conv.title
                else -> "Encrypted Contact"
            }
            ConversationPreview(
                conversation = conv,
                type = type,
                title = title,
                subtitle = decryptedPreview,
                photoUrl = peer?.photoUrl.orEmpty(),
                peerProfile = peer,
                isOnline = type == ConversationType.VAULT || peer?.presence == "ONLINE",
                isVerified = type == ConversationType.VAULT || currentUserId in conv.verifiedByUids,
                lastTimestamp = conv.lastMessageAt ?: conv.updatedAt ?: conv.createdAt,
                lastMessageType = msgType,
                lastFromMe = conv.lastMessageSenderId == currentUserId
            )
        }
        val filtered = if (query.isBlank()) previews else {
            val q = query.trim().lowercase()
            previews.filter {
                it.title.lowercase().contains(q) || it.subtitle.lowercase().contains(q)
            }
        }
        UiState.Success(filtered) as UiState<List<ConversationPreview>>
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val callsState: StateFlow<UiState<List<CallRecord>>> = repository.observeCalls()
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            emit(emptyList())
        }
        .combine(MutableStateFlow(Unit)) { list, _ ->
            UiState.Success(list) as UiState<List<CallRecord>>
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val activeConversationPreview: StateFlow<ConversationPreview?> = combine(
        _activeConversationId,
        conversationsState
    ) { activeId, convState ->
        if (activeId == null) null
        else (convState as? UiState.Success)?.data?.firstOrNull { it.conversation.id == activeId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private var messagesJob: Job? = null
    private var callTimerJob: Job? = null
    private val inFlightAttachments = mutableSetOf<String>()
    private val sessionKeyCache = mutableMapOf<String, Pair<String, SecretKey>>()

    init {
        viewModelScope.launch {
            val result = repository.bootstrapUserAndVault(
                displayNameFallback = initialDisplayName,
                email = initialEmail,
                photoUrl = initialPhotoUrl,
                discoverable = true
            )
            if (result.isFailure) {
                emitToast("Could not sync encryption profile: ${result.exceptionOrNull()?.localizedMessage ?: "Retry later"}")
            }
        }
        observeIncomingAndActiveCalls()
    }

    private fun observeIncomingAndActiveCalls() {
        viewModelScope.launch {
            repository.observeCalls()
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                }
                .collect { calls ->
                    val current = _activeCall.value
                    if (current != null) {
                        val updated = calls.firstOrNull { it.id == current.record.id }
                        if (updated != null) {
                            val newStatus = CallStatus.fromRaw(updated.status)
                            if (newStatus.isTerminal) {
                                stopCallAudioAndTimer()
                                _activeCall.value = null
                                if (newStatus == CallStatus.DECLINED && current.isOutgoing) {
                                    emitToast("${current.peerName} declined the call.")
                                }
                            } else {
                                if (newStatus == CallStatus.ACTIVE && callTimerJob == null) {
                                    startCallTimer()
                                }
                                _activeCall.update { it?.copy(record = updated) }
                            }
                        }
                    } else {
                        val incoming = calls.firstOrNull {
                            it.calleeId == currentUserId &&
                                it.callerId != currentUserId &&
                                CallStatus.fromRaw(it.status) == CallStatus.RINGING
                        }
                        if (incoming != null) {
                            val peer = rawProfiles.value.firstOrNull { it.userId == incoming.callerId }
                            _activeCall.value = ActiveCallUi(
                                record = incoming,
                                isOutgoing = false,
                                peerName = incoming.callerName.ifBlank { peer?.displayName ?: "Contact" },
                                peerPhotoUrl = peer?.photoUrl.orEmpty()
                            )
                        }
                    }
                }
        }
    }

    fun selectTab(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun updateChatSearch(q: String) {
        _chatSearch.value = q
    }

    fun updateContactSearch(q: String) {
        _contactSearch.value = q
    }

    fun openConversationById(conversationId: String) {
        if (_activeConversationId.value == conversationId && messagesJob?.isActive == true) return
        _activeConversationId.value = conversationId
        _messagesState.value = UiState.Loading
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            combine(
                repository.observeMessages(conversationId),
                rawConversations,
                rawProfiles,
                myProfile
            ) { messages, conversations, profiles, me ->
                val conv = conversations.firstOrNull { it.id == conversationId }
                val peerId = conv?.memberUids?.firstOrNull { it != currentUserId }
                val peerPub = if (peerId != null) profiles.firstOrNull { it.userId == peerId }?.publicKeyBase64 else me?.publicKeyBase64
                val key = if (conv != null) deriveSessionKey(conv, peerPub) else crypto.deriveConversationKey(conversationId, peerPub)

                val decrypted = messages.map { msg -> decryptMessage(msg, key) }
                Pair(decrypted, conv)
            }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    val root = unwrapFirestoreError(error)
                    _messagesState.value = UiState.Error(root.message ?: "Failed to load encrypted messages")
                }
                .collect { (decrypted, conv) ->
                    _messagesState.value = UiState.Success(decrypted)
                    if (conv != null) {
                        val unreadIds = decrypted
                            .filter { it.message.senderId != currentUserId && it.status != MessageStatus.READ }
                            .map { it.message.id }
                        if (unreadIds.isNotEmpty() && privacyPrefs.value.readReceiptsEnabled) {
                            launch { repository.markMessagesRead(conv.id, unreadIds) }
                        }
                        // Pre-fetch encrypted inline photos automatically so chat bubbles render smoothly
                        decrypted.filter { it.type == MessageType.IMAGE && it.message.attachmentId.isNotBlank() }
                            .forEach { ensureAttachmentDecrypted(conv.id, it.message.attachmentId, silent = true) }
                    }
                }
        }
    }

    fun closeConversation() {
        voiceManager.stopPlayback()
        _activeConversationId.value = null
        messagesJob?.cancel()
        messagesJob = null
    }

    fun openDirectChat(peer: PublicProfile) {
        viewModelScope.launch {
            val result = repository.getOrCreateDirectConversation(peer.userId)
            result.onSuccess { conv ->
                _selectedTab.value = MainTab.CHATS
                openConversationById(conv.id)
            }.onFailure {
                emitToast("Could not open encrypted chat: ${it.localizedMessage ?: "Error"}")
            }
        }
    }

    fun openVaultChat() {
        openConversationById(repository.vaultConversationId(currentUserId))
    }

    fun startDirectCall(peer: PublicProfile, callType: CallType) {
        viewModelScope.launch {
            val convResult = repository.getOrCreateDirectConversation(peer.userId)
            convResult.onSuccess { conv ->
                val myName = myProfile.value?.displayName ?: initialDisplayName.ifBlank { "ChatAppAT User" }
                val safety = crypto.computeSafetyNumber(conv.id, peer.publicKeyBase64)
                repository.startCall(
                    conversation = conv,
                    calleeId = peer.userId,
                    callerName = myName,
                    calleeName = peer.displayName,
                    callType = callType,
                    safetyNumber = safety
                ).onSuccess { record ->
                    _activeCall.value = ActiveCallUi(
                        record = record,
                        isOutgoing = true,
                        peerName = peer.displayName,
                        peerPhotoUrl = peer.photoUrl
                    )
                }.onFailure {
                    emitToast("Could not start call: ${it.localizedMessage}")
                }
            }.onFailure {
                emitToast("Could not open conversation for call.")
            }
        }
    }

    fun showNotice(message: String) {
        emitToast(message)
    }

    fun sendText(text: String) {
        val preview = activeConversationPreview.value ?: return
        val key = deriveSessionKey(preview.conversation, preview.peerProfile?.publicKeyBase64)
        viewModelScope.launch {
            repository.sendTextMessage(preview.conversation, key, text)
                .onFailure { emitToast(it.localizedMessage ?: "Failed to encrypt and send message.") }
        }
    }

    fun startVoiceRecording() {
        val started = voiceManager.startRecording(viewModelScope)
        if (!started) {
            emitToast("Could not access microphone. Please check permission.")
        }
    }

    fun cancelVoiceRecording() {
        voiceManager.cancelRecording()
    }

    fun stopAndSendVoiceNote() {
        val note = voiceManager.stopAndBuildNote() ?: run {
            emitToast("Voice note was too short — hold or speak a little longer.")
            return
        }
        val preview = activeConversationPreview.value ?: return
        val key = deriveSessionKey(preview.conversation, preview.peerProfile?.publicKeyBase64)
        viewModelScope.launch {
            _isUploadingAttachment.value = true
            repository.sendEncryptedAttachmentMessage(
                conversation = preview.conversation,
                sessionKey = key,
                type = MessageType.VOICE,
                rawBytes = note.bytes,
                mimeType = "audio/mp4",
                fileName = "voice_note_${System.currentTimeMillis()}.m4a",
                durationMs = note.durationMs,
                waveform = note.waveformCsv
            ).onFailure {
                emitToast(it.localizedMessage ?: "Failed to send encrypted voice note.")
            }
            _isUploadingAttachment.value = false
        }
    }

    fun toggleVoicePlayback(msg: DecryptedMessage) {
        val convId = _activeConversationId.value ?: return
        val attId = msg.message.attachmentId
        if (attId.isBlank()) return
        val cached = _decryptedAttachments.value[attId]
        if (cached != null) {
            voiceManager.togglePlayback(viewModelScope, msg.message.id, cached)
            return
        }
        viewModelScope.launch {
            val bytes = ensureAttachmentDecryptedAwait(convId, attId)
            if (bytes != null) {
                voiceManager.togglePlayback(viewModelScope, msg.message.id, bytes)
            } else {
                emitToast("Could not decrypt voice note.")
            }
        }
    }

    fun sendPhotoFromUri(uri: Uri) {
        val preview = activeConversationPreview.value ?: return
        val key = deriveSessionKey(preview.conversation, preview.peerProfile?.publicKeyBase64)
        viewModelScope.launch {
            _isUploadingAttachment.value = true
            val prepared = EncryptedMediaHelper.readCompressedImage(appContext, uri)
            prepared.onSuccess { att ->
                repository.sendEncryptedAttachmentMessage(
                    conversation = preview.conversation,
                    sessionKey = key,
                    type = MessageType.IMAGE,
                    rawBytes = att.bytes,
                    mimeType = att.mimeType,
                    fileName = att.fileName
                ).onFailure {
                    emitToast(it.localizedMessage ?: "Failed to send encrypted photo.")
                }
            }.onFailure {
                emitToast(it.localizedMessage ?: "Could not prepare photo.")
            }
            _isUploadingAttachment.value = false
        }
    }

    fun sendFileFromUri(uri: Uri) {
        val preview = activeConversationPreview.value ?: return
        val key = deriveSessionKey(preview.conversation, preview.peerProfile?.publicKeyBase64)
        viewModelScope.launch {
            _isUploadingAttachment.value = true
            val prepared = EncryptedMediaHelper.readFileForEncryption(appContext, uri)
            prepared.onSuccess { att ->
                repository.sendEncryptedAttachmentMessage(
                    conversation = preview.conversation,
                    sessionKey = key,
                    type = MessageType.FILE,
                    rawBytes = att.bytes,
                    mimeType = att.mimeType,
                    fileName = att.fileName
                ).onFailure {
                    emitToast(it.localizedMessage ?: "Failed to send encrypted file.")
                }
            }.onFailure {
                emitToast(it.localizedMessage ?: "File exceeds 450 KB encrypted inline limit.")
            }
            _isUploadingAttachment.value = false
        }
    }

    fun saveDecryptedFile(message: DecryptedMessage, destinationUri: Uri) {
        val convId = _activeConversationId.value ?: return
        val attId = message.message.attachmentId
        viewModelScope.launch {
            val bytes = _decryptedAttachments.value[attId] ?: ensureAttachmentDecryptedAwait(convId, attId)
            if (bytes == null) {
                emitToast("Could not decrypt attachment.")
                return@launch
            }
            EncryptedMediaHelper.writeBytesToUri(appContext, destinationUri, bytes)
                .onSuccess { emitToast("Decrypted file saved securely.") }
                .onFailure { emitToast("Failed to save file: ${it.localizedMessage}") }
        }
    }

    fun deleteMessage(message: DecryptedMessage) {
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            repository.deleteMessage(convId, message.message.id, message.message.attachmentId)
                .onFailure { emitToast("Could not delete message.") }
        }
    }

    fun getSafetyNumber(preview: ConversationPreview): String {
        val peerPub = preview.peerProfile?.publicKeyBase64 ?: myProfile.value?.publicKeyBase64
        return crypto.computeSafetyNumber(preview.conversation.id, peerPub)
    }

    fun verifyConversation(preview: ConversationPreview) {
        viewModelScope.launch {
            repository.markConversationVerified(preview.conversation)
                .onSuccess { emitToast("Encryption safety number verified.") }
                .onFailure { emitToast("Could not save verification status.") }
        }
    }

    fun startCall(preview: ConversationPreview, callType: CallType) {
        val myName = myProfile.value?.displayName ?: initialDisplayName.ifBlank { "ChatAppAT User" }
        val calleeId = preview.peerProfile?.userId ?: currentUserId
        val calleeName = preview.title
        val safety = getSafetyNumber(preview)
        viewModelScope.launch {
            repository.startCall(
                conversation = preview.conversation,
                calleeId = calleeId,
                callerName = myName,
                calleeName = calleeName,
                callType = callType,
                safetyNumber = safety
            ).onSuccess { record ->
                _activeCall.value = ActiveCallUi(
                    record = record,
                    isOutgoing = true,
                    peerName = calleeName,
                    peerPhotoUrl = preview.photoUrl
                )
                // For personal Vault test call, auto-transition to ACTIVE after a brief ring
                if (calleeId == currentUserId) {
                    delay(1200L)
                    if (_activeCall.value?.record?.id == record.id) {
                        acceptActiveCall()
                    }
                }
            }.onFailure {
                emitToast("Could not start call: ${it.localizedMessage}")
            }
        }
    }

    fun acceptActiveCall() {
        val current = _activeCall.value ?: return
        viewModelScope.launch {
            repository.updateCallStatus(current.record.id, CallStatus.ACTIVE, 0L)
            _activeCall.update { it?.copy(record = it.record.copy(status = CallStatus.ACTIVE.name)) }
            configureAudioForCall(true)
            startCallTimer()
        }
    }

    fun declineActiveCall() {
        val current = _activeCall.value ?: return
        stopCallAudioAndTimer()
        _activeCall.value = null
        viewModelScope.launch {
            repository.updateCallStatus(current.record.id, CallStatus.DECLINED, 0L)
            postCallLogIfPossible(current.record, CallStatus.DECLINED, 0L)
        }
    }

    fun endActiveCall() {
        val current = _activeCall.value ?: return
        val wasActive = CallStatus.fromRaw(current.record.status) == CallStatus.ACTIVE
        val finalStatus = if (wasActive) CallStatus.ENDED else CallStatus.MISSED
        val dur = if (wasActive) current.elapsedSec else 0L
        stopCallAudioAndTimer()
        _activeCall.value = null
        viewModelScope.launch {
            repository.updateCallStatus(current.record.id, finalStatus, dur)
            postCallLogIfPossible(current.record, finalStatus, dur)
        }
    }

    fun toggleMute() {
        val next = !(_activeCall.value?.isMuted ?: false)
        try {
            audioManager?.isMicrophoneMute = next
        } catch (_: Exception) {}
        _activeCall.update { it?.copy(isMuted = next) }
    }

    fun toggleSpeaker() {
        val next = !(_activeCall.value?.isSpeakerOn ?: false)
        try {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = next
        } catch (_: Exception) {}
        _activeCall.update { it?.copy(isSpeakerOn = next) }
    }

    private fun startCallTimer() {
        callTimerJob?.cancel()
        callTimerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000L)
                _activeCall.update { it?.copy(elapsedSec = it.elapsedSec + 1L) }
            }
        }
    }

    private fun configureAudioForCall(active: Boolean) {
        try {
            audioManager?.mode = if (active) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
            if (!active) {
                audioManager?.isMicrophoneMute = false
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = false
            }
        } catch (_: Exception) {}
    }

    private fun stopCallAudioAndTimer() {
        callTimerJob?.cancel()
        callTimerJob = null
        configureAudioForCall(false)
    }

    private suspend fun postCallLogIfPossible(record: CallRecord, finalStatus: CallStatus, durationSec: Long) {
        val conv = rawConversations.value.firstOrNull { it.id == record.conversationId } ?: return
        val peerId = conv.memberUids.firstOrNull { it != currentUserId }
        val peerPub = if (peerId != null) rawProfiles.value.firstOrNull { it.userId == peerId }?.publicKeyBase64 else myProfile.value?.publicKeyBase64
        val key = deriveSessionKey(conv, peerPub)
        repository.sendCallLogMessage(
            conversation = conv,
            sessionKey = key,
            callType = CallType.fromRaw(record.callType),
            status = finalStatus,
            durationSec = durationSec
        )
    }

    fun saveProfile(displayName: String, handle: String, discoverable: Boolean) {
        viewModelScope.launch {
            repository.updateProfile(displayName, handle, discoverable)
                .onSuccess {
                    preferences.setDiscoverable(discoverable)
                    emitToast("Profile updated.")
                }
                .onFailure { emitToast(it.localizedMessage ?: "Failed to update profile.") }
        }
    }

    fun setReadReceipts(enabled: Boolean) {
        viewModelScope.launch { preferences.setReadReceipts(enabled) }
    }

    fun setDiscoverable(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDiscoverable(enabled)
            repository.setDiscoverable(enabled)
        }
    }

    fun setSoundEffects(enabled: Boolean) {
        viewModelScope.launch { preferences.setSoundEffects(enabled) }
    }

    suspend fun prepareSignOut() {
        voiceManager.release()
        stopCallAudioAndTimer()
        messagesJob?.cancel()
        repository.updatePresence("OFFLINE")
    }

    fun ensureAttachmentDecrypted(conversationId: String, attachmentId: String, silent: Boolean = false) {
        if (_decryptedAttachments.value.containsKey(attachmentId) || attachmentId in inFlightAttachments) return
        viewModelScope.launch {
            val bytes = ensureAttachmentDecryptedAwait(conversationId, attachmentId)
            if (bytes == null && !silent) emitToast("Unable to decrypt attachment.")
        }
    }

    private suspend fun ensureAttachmentDecryptedAwait(conversationId: String, attachmentId: String): ByteArray? {
        _decryptedAttachments.value[attachmentId]?.let { return it }
        if (attachmentId in inFlightAttachments) return null
        inFlightAttachments.add(attachmentId)
        return try {
            val conv = rawConversations.value.firstOrNull { it.id == conversationId }
            val peerId = conv?.memberUids?.firstOrNull { it != currentUserId }
            val peerPub = if (peerId != null) rawProfiles.value.firstOrNull { it.userId == peerId }?.publicKeyBase64 else myProfile.value?.publicKeyBase64
            val key = if (conv != null) deriveSessionKey(conv, peerPub) else crypto.deriveConversationKey(conversationId, peerPub)
            val result = repository.fetchAndDecryptAttachment(conversationId, attachmentId, key)
            val bytes = result.getOrNull()
            if (bytes != null) {
                _decryptedAttachments.update { it + (attachmentId to bytes) }
            }
            bytes
        } finally {
            inFlightAttachments.remove(attachmentId)
        }
    }

    private fun deriveSessionKey(conversation: Conversation, peerPubKeyBase64: String?): SecretKey {
        val cacheToken = peerPubKeyBase64.orEmpty()
        val cached = sessionKeyCache[conversation.id]
        if (cached != null && cached.first == cacheToken) return cached.second
        val derived = crypto.deriveConversationKey(conversation.id, peerPubKeyBase64)
        sessionKeyCache[conversation.id] = cacheToken to derived
        return derived
    }

    private fun decryptMessage(msg: ChatMessage, key: SecretKey): DecryptedMessage {
        val type = MessageType.fromRaw(msg.type)
        val status = MessageStatus.fromRaw(msg.status)
        val rawText = crypto.decryptString(key, msg.ciphertext, msg.iv)
        if (rawText == null) {
            return DecryptedMessage(
                message = msg,
                type = type,
                status = status,
                text = "Encrypted with a different device key",
                decryptionFailed = true,
                waveformSamples = VoiceNoteManager.parseWaveformCsv(msg.waveform)
            )
        }
        return when (type) {
            MessageType.VOICE, MessageType.IMAGE, MessageType.FILE -> {
                val (fileName, label) = try {
                    val json = JSONObject(rawText)
                    json.optString("fileName", "attachment") to json.optString("label", "Encrypted attachment")
                } catch (_: Exception) {
                    "attachment" to rawText
                }
                DecryptedMessage(
                    message = msg,
                    type = type,
                    status = status,
                    text = label,
                    fileName = fileName,
                    waveformSamples = VoiceNoteManager.parseWaveformCsv(msg.waveform)
                )
            }
            else -> DecryptedMessage(
                message = msg,
                type = type,
                status = status,
                text = rawText
            )
        }
    }

    private fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
        stopCallAudioAndTimer()
        messagesJob?.cancel()
    }

    companion object {
        private const val TAG = "ChatAppVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
