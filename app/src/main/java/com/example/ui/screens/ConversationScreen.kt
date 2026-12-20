package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.CallType
import com.example.data.ConversationPreview
import com.example.data.ConversationType
import com.example.data.DecryptedMessage
import com.example.data.MessageStatus
import com.example.data.MessageType
import com.example.media.EncryptedMediaHelper
import com.example.media.VoicePlaybackState
import com.example.media.VoiceRecorderState
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EncryptionChip
import com.example.ui.components.WaveformBars
import com.example.ui.components.formatBubbleTime
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.IncomingBubble
import com.example.ui.theme.IncomingBubbleBorder
import com.example.ui.theme.OnPrimaryDark
import com.example.ui.theme.OutgoingBubble
import com.example.ui.theme.OutgoingBubbleBorder
import com.example.ui.theme.PrimaryEmerald
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceBright
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBackground
import com.example.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    preview: ConversationPreview,
    currentUserId: String,
    messagesState: UiState<List<DecryptedMessage>>,
    decryptedAttachments: Map<String, ByteArray>,
    recorderState: VoiceRecorderState,
    playbackState: VoicePlaybackState,
    isUploadingAttachment: Boolean,
    showBackButton: Boolean,
    safetyNumber: String,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onStartVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onStopAndSendVoiceNote: () -> Unit,
    onToggleVoicePlayback: (DecryptedMessage) -> Unit,
    onPickPhoto: (android.net.Uri) -> Unit,
    onPickFile: (android.net.Uri) -> Unit,
    onSaveFile: (DecryptedMessage, android.net.Uri) -> Unit,
    onDeleteMessage: (DecryptedMessage) -> Unit,
    onStartCall: (CallType) -> Unit,
    onMarkVerified: () -> Unit,
    onPermissionNotice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    var draft by remember(preview.conversation.id) { mutableStateOf("") }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showVerifySheet by remember { mutableStateOf(false) }
    var fullscreenImageBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingSaveMessage by remember { mutableStateOf<DecryptedMessage?>(null) }
    var messageToDelete by remember { mutableStateOf<DecryptedMessage?>(null) }

    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickPhoto(uri)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickFile(uri)
    }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val msg = pendingSaveMessage
        pendingSaveMessage = null
        if (uri != null && msg != null) onSaveFile(msg, uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceRecording()
        } else {
            onPermissionNotice(context.getString(R.string.mic_permission_needed))
        }
    }

    // Auto-scroll to newest message
    val messageCount = (messagesState as? UiState.Success)?.data?.size ?: 0
    LaunchedEffect(messageCount) {
        if (messageCount > 0) {
            listState.animateScrollToItem(messageCount) // +1 for banner item
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(SurfaceBase, VoidBackground, VoidBackground)
                )
            )
            .imePadding()
    ) {
        // Header bar
        Surface(
            color = SurfaceBase.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (showBackButton) Modifier.windowInsetsPadding(WindowInsets.statusBars) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("conversation_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = TextPrimary
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
                }

                AvatarCircle(
                    name = preview.title,
                    photoUrl = preview.photoUrl,
                    size = 42.dp,
                    isOnline = preview.isOnline,
                    isVault = preview.type == ConversationType.VAULT
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = preview.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (preview.isVerified) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = stringResource(R.string.verified_label),
                                tint = PrimaryEmerald,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Text(
                        text = when {
                            preview.type == ConversationType.VAULT -> "On-device AES-256-GCM"
                            preview.isOnline -> "Online • End-to-end encrypted"
                            else -> "End-to-end encrypted"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (preview.isOnline) PrimaryEmerald else TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = { showVerifySheet = true },
                    modifier = Modifier.testTag("verify_encryption_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = stringResource(R.string.cd_verify_encryption),
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { onStartCall(CallType.VOICE) },
                    modifier = Modifier.testTag("start_voice_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = stringResource(R.string.cd_voice_call),
                        tint = TextPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(
                    onClick = { onStartCall(CallType.VIDEO) },
                    modifier = Modifier.testTag("start_video_call_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Videocam,
                        contentDescription = stringResource(R.string.cd_video_call),
                        tint = SecondaryCyan,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }

        AnimatedVisibility(visible = isUploadingAttachment) {
            LinearProgressIndicator(
                color = PrimaryEmerald,
                trackColor = SurfaceElevated,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Messages list
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (messagesState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = PrimaryEmerald)
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = messagesState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = DangerCoral,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "e2ee_banner") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = PrimaryEmerald.copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.22f)),
                                    modifier = Modifier.widthIn(max = 360.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Lock,
                                            contentDescription = null,
                                            tint = PrimaryEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.e2ee_banner),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }

                        items(messagesState.data, key = { it.message.id }) { dec ->
                            val isMine = dec.message.senderId == currentUserId
                            MessageBubbleItem(
                                item = dec,
                                isMine = isMine,
                                imageBytes = decryptedAttachments[dec.message.attachmentId],
                                isPlayingVoice = playbackState.activeMessageId == dec.message.id && playbackState.isPlaying,
                                voiceProgress = if (playbackState.activeMessageId == dec.message.id) playbackState.progress else 0f,
                                onToggleVoice = { onToggleVoicePlayback(dec) },
                                onOpenImage = { bytes -> fullscreenImageBytes = bytes },
                                onDownloadFile = {
                                    pendingSaveMessage = dec
                                    saveFileLauncher.launch(dec.fileName.ifBlank { "encrypted_file" })
                                },
                                onLongPressDelete = {
                                    if (isMine) messageToDelete = dec
                                }
                            )
                        }
                    }
                }
            }
        }

        // Composer / Live Voice Recorder bar
        Surface(
            color = SurfaceBase,
            border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.65f)),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (showBackButton) Modifier.navigationBarsPadding() else Modifier)
        ) {
            if (recorderState.isRecording) {
                LiveRecordingBar(
                    recorderState = recorderState,
                    onCancel = onCancelVoiceRecording,
                    onStopAndSend = onStopAndSendVoiceNote
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IconButton(
                        onClick = { showAttachSheet = true },
                        modifier = Modifier.testTag("attach_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(SurfaceBright),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_attach),
                                tint = TextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = SurfaceElevated,
                        border = BorderStroke(1.dp, BorderSubtle),
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (draft.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.composer_placeholder),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = TextMuted
                                )
                            }
                            BasicTextField(
                                value = draft,
                                onValueChange = { if (it.length <= 4000) draft = it },
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
                                cursorBrush = SolidColor(PrimaryEmerald),
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("message_input")
                            )
                        }
                    }

                    val hasText = draft.isNotBlank()
                    Surface(
                        onClick = {
                            if (hasText) {
                                val text = draft
                                draft = ""
                                onSendText(text)
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    onStartVoiceRecording()
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        shape = CircleShape,
                        color = PrimaryEmerald,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag(if (hasText) "send_message_button" else "record_voice_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (hasText) Icons.AutoMirrored.Rounded.Send else Icons.Rounded.Mic,
                                contentDescription = stringResource(
                                    if (hasText) R.string.cd_send_message else R.string.cd_record_voice
                                ),
                                tint = OnPrimaryDark,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Attachment Picker Bottom Sheet
    if (showAttachSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAttachSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceElevated,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Share Encrypted Media",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    EncryptionChip(label = "Max 450 KB")
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AttachOptionCard(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = stringResource(R.string.attach_photo),
                        subtitle = "Auto-compressed & encrypted",
                        tint = SecondaryCyan,
                        testTag = "attach_photo_option",
                        onClick = {
                            showAttachSheet = false
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.weight(1f)
                    )
                    AttachOptionCard(
                        icon = Icons.Rounded.FolderOpen,
                        title = stringResource(R.string.attach_file),
                        subtitle = "PDF, doc, txt, zip",
                        tint = PrimaryEmerald,
                        testTag = "attach_file_option",
                        onClick = {
                            showAttachSheet = false
                            filePickerLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    // Safety Number Verification Sheet
    if (showVerifySheet) {
        ModalBottomSheet(
            onDismissRequest = { showVerifySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = SurfaceElevated,
            contentColor = TextPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
                    .padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(PrimaryEmerald.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Text(
                    text = stringResource(R.string.verify_keys_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Compare this 48-digit code derived from both ECDH P-256 public keys. Matching digits confirm end-to-end encryption.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = VoidBackground,
                    border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = safetyNumber,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = com.example.ui.theme.MonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = PrimaryEmerald,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
                if (!preview.isVerified) {
                    Button(
                        onClick = {
                            onMarkVerified()
                            showVerifySheet = false
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryEmerald,
                            contentColor = OnPrimaryDark
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("mark_verified_button")
                    ) {
                        Text(stringResource(R.string.mark_verified), style = MaterialTheme.typography.labelLarge)
                    }
                } else {
                    EncryptionChip(label = "Safety Number Verified", verified = true)
                }
            }
        }
    }

    // Fullscreen Decrypted Image Viewer
    fullscreenImageBytes?.let { bytes ->
        val bmp = remember(bytes) {
            try { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }
            catch (_: Exception) { null }
        }
        if (bmp != null) {
            Dialog(
                onDismissRequest = { fullscreenImageBytes = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                ) {
                    Image(
                        bitmap = bmp,
                        contentDescription = "Decrypted photo preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    IconButton(
                        onClick = { fullscreenImageBytes = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close preview",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    // Delete message confirmation
    messageToDelete?.let { msg ->
        AlertDialog(
            onDismissRequest = { messageToDelete = null },
            containerColor = SurfaceElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Delete encrypted message?") },
            text = { Text("This removes the encrypted envelope and any attached blob from the conversation.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMessage(msg)
                        messageToDelete = null
                    }
                ) {
                    Text("Delete", color = DangerCoral)
                }
            },
            dismissButton = {
                TextButton(onClick = { messageToDelete = null }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun LiveRecordingBar(
    recorderState: VoiceRecorderState,
    onCancel: () -> Unit,
    onStopAndSend: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "rec_pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(520), RepeatMode.Reverse),
        label = "dot_alpha"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier.testTag("cancel_recording_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Delete,
                contentDescription = stringResource(R.string.cd_cancel_recording),
                tint = DangerCoral
            )
        }
        Box(
            modifier = Modifier
                .size(10.dp)
                .alpha(dotAlpha)
                .clip(CircleShape)
                .background(DangerCoral)
        )
        Text(
            text = formatDurationMs(recorderState.elapsedMs),
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary
        )
        WaveformBars(
            samples = if (recorderState.amplitudes.isEmpty()) List(20) { 0.16f } else recorderState.amplitudes,
            progress = 1f,
            activeColor = DangerCoral,
            inactiveColor = BorderSubtle,
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
        )
        Surface(
            onClick = onStopAndSend,
            shape = CircleShape,
            color = PrimaryEmerald,
            modifier = Modifier
                .size(48.dp)
                .testTag("stop_recording_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = stringResource(R.string.cd_stop_recording),
                    tint = OnPrimaryDark,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleItem(
    item: DecryptedMessage,
    isMine: Boolean,
    imageBytes: ByteArray?,
    isPlayingVoice: Boolean,
    voiceProgress: Float,
    onToggleVoice: () -> Unit,
    onOpenImage: (ByteArray) -> Unit,
    onDownloadFile: () -> Unit,
    onLongPressDelete: () -> Unit
) {
    if (item.type == MessageType.CALL_LOG) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = SurfaceBright.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, BorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = null,
                        tint = PrimaryEmerald,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = item.text,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = formatBubbleTime(item.message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
        return
    }

    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMine) 18.dp else 5.dp,
        bottomEnd = if (isMine) 5.dp else 18.dp
    )
    val bubbleBg = if (isMine) OutgoingBubble else IncomingBubble
    val bubbleBorder = if (isMine) OutgoingBubbleBorder else IncomingBubbleBorder

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            shape = bubbleShape,
            color = bubbleBg,
            border = BorderStroke(1.dp, bubbleBorder),
            modifier = Modifier
                .widthIn(min = 96.dp, max = 300.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPressDelete
                )
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = if (item.type == MessageType.IMAGE) 6.dp else 12.dp,
                    vertical = if (item.type == MessageType.IMAGE) 6.dp else 9.dp
                ),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                when (item.type) {
                    MessageType.TEXT -> {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (item.decryptionFailed) TextMuted else TextPrimary
                        )
                    }
                    MessageType.VOICE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.width(220.dp)
                        ) {
                            Surface(
                                onClick = onToggleVoice,
                                shape = CircleShape,
                                color = PrimaryEmerald,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("play_voice_${item.message.id}")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isPlayingVoice) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = stringResource(
                                            if (isPlayingVoice) R.string.cd_pause_voice else R.string.cd_play_voice
                                        ),
                                        tint = OnPrimaryDark,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                WaveformBars(
                                    samples = item.waveformSamples,
                                    progress = if (isPlayingVoice || voiceProgress > 0f) voiceProgress else 0f,
                                    activeColor = PrimaryEmerald,
                                    inactiveColor = TextMuted.copy(alpha = 0.45f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(26.dp)
                                )
                                Text(
                                    text = formatDurationMs(item.message.durationMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                    MessageType.IMAGE -> {
                        val bmp = remember(imageBytes) {
                            imageBytes?.let {
                                try { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                                catch (_: Exception) { null }
                            }
                        }
                        if (bmp != null && imageBytes != null) {
                            Surface(
                                onClick = { onOpenImage(imageBytes) },
                                shape = RoundedCornerShape(13.dp),
                                color = VoidBackground,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                            ) {
                                Image(
                                    bitmap = bmp,
                                    contentDescription = item.fileName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .width(210.dp)
                                    .height(140.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(VoidBackground),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    CircularProgressIndicator(
                                        color = PrimaryEmerald,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Text(
                                        text = "Decrypting photo…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                    MessageType.FILE -> {
                        Surface(
                            onClick = onDownloadFile,
                            shape = RoundedCornerShape(12.dp),
                            color = VoidBackground.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, BorderSubtle),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("file_bubble_${item.message.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(SecondaryCyan.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                        contentDescription = null,
                                        tint = SecondaryCyan,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.fileName.ifBlank { "Encrypted file" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${EncryptedMediaHelper.formatBytes(item.message.fileSizeBytes)} • AES-256",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Decrypt and save file",
                                    tint = PrimaryEmerald,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    else -> Unit
                }

                // Footer timestamp + E2EE lock + delivery ticks
                Row(
                    modifier = Modifier
                        .align(Alignment.End)
                        .padding(horizontal = if (item.type == MessageType.IMAGE) 6.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (isMine) PrimaryEmerald.copy(alpha = 0.7f) else TextMuted,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = formatBubbleTime(item.message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isMine) TextPrimary.copy(alpha = 0.72f) else TextMuted
                    )
                    if (isMine) {
                        Icon(
                            imageVector = if (item.status == MessageStatus.READ) Icons.Rounded.DoneAll else Icons.Rounded.Done,
                            contentDescription = item.status.name,
                            tint = if (item.status == MessageStatus.READ) PrimaryEmerald else TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachOptionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = SurfaceBright,
        border = BorderStroke(1.dp, BorderSubtle),
        modifier = modifier.testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tint.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
            }
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
