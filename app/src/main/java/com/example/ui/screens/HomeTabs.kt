package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CallRecord
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.ChatRepository
import com.example.data.ConversationPreview
import com.example.data.ConversationType
import com.example.data.MessageType
import com.example.data.PublicProfile
import com.example.data.UserPrivate
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EncryptionChip
import com.example.ui.components.SearchBarPill
import com.example.ui.components.formatChatTimestamp
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.PrimaryEmerald
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SurfaceBright
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.viewmodel.UiState

@Composable
fun ChatsTabContent(
    conversationsState: UiState<List<ConversationPreview>>,
    activeConversationId: String?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenConversation: (ConversationPreview) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        SearchBarPill(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = stringResource(R.string.search_chats_hint),
            testTag = "chats_search_input",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        when (conversationsState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = PrimaryEmerald)
                }
            }
            is UiState.Error -> {
                EmptyStateCard(
                    title = "Couldn't sync chats",
                    body = conversationsState.message
                )
            }
            is UiState.Success -> {
                val list = conversationsState.data
                if (list.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.img_empty_chats_1797772261234),
                            contentDescription = stringResource(R.string.empty_chats_title),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(24.dp))
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = stringResource(R.string.empty_chats_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.empty_chats_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(list, key = { it.conversation.id }) { preview ->
                            ConversationRow(
                                preview = preview,
                                isSelected = preview.conversation.id == activeConversationId,
                                onClick = { onOpenConversation(preview) }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(84.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConversationRow(
    preview: ConversationPreview,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isVault = preview.type == ConversationType.VAULT
    val bgColor = when {
        isSelected -> PrimaryEmerald.copy(alpha = 0.14f)
        isVault -> SurfaceElevated
        else -> SurfaceElevated.copy(alpha = 0.58f)
    }
    val borderColor = when {
        isSelected -> PrimaryEmerald.copy(alpha = 0.55f)
        isVault -> PrimaryEmerald.copy(alpha = 0.28f)
        else -> BorderSubtle.copy(alpha = 0.7f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("conversation_row_${preview.conversation.id}"),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarCircle(
                name = preview.title,
                photoUrl = preview.photoUrl,
                size = 52.dp,
                isOnline = preview.isOnline,
                isVault = isVault
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatChatTimestamp(preview.lastTimestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isVault) PrimaryEmerald else TextMuted
                    )
                }
                Spacer(modifier = Modifier.height(5.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (preview.lastFromMe) {
                        Icon(
                            imageVector = Icons.Rounded.DoneAll,
                            contentDescription = null,
                            tint = PrimaryEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    when (preview.lastMessageType) {
                        MessageType.VOICE -> Icon(
                            Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = SecondaryCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        MessageType.IMAGE -> Icon(
                            Icons.Rounded.Image,
                            contentDescription = null,
                            tint = SecondaryCyan,
                            modifier = Modifier.size(15.dp)
                        )
                        MessageType.FILE -> Icon(
                            Icons.Rounded.Folder,
                            contentDescription = null,
                            tint = PrimaryEmerald,
                            modifier = Modifier.size(15.dp)
                        )
                        MessageType.CALL_LOG -> Icon(
                            Icons.Rounded.Call,
                            contentDescription = null,
                            tint = PrimaryEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        else -> Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    Text(
                        text = preview.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun CallsTabContent(
    callsState: UiState<List<CallRecord>>,
    currentUserId: String,
    onRedial: (CallRecord) -> Unit,
    modifier: Modifier = Modifier
) {
    when (callsState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = PrimaryEmerald)
            }
        }
        is UiState.Error -> {
            EmptyStateCard(title = "Calls unavailable", body = callsState.message, modifier = modifier)
        }
        is UiState.Success -> {
            val calls = callsState.data
            if (calls.isEmpty()) {
                EmptyStateCard(
                    title = stringResource(R.string.empty_calls_title),
                    body = stringResource(R.string.empty_calls_body),
                    icon = Icons.Rounded.Call,
                    modifier = modifier
                )
            } else {
                LazyColumn(
                    modifier = modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(calls, key = { it.id }) { call ->
                        val isOutgoing = call.callerId == currentUserId
                        val peerName = if (isOutgoing) call.calleeName else call.callerName
                        val status = CallStatus.fromRaw(call.status)
                        val isVideo = CallType.fromRaw(call.callType) == CallType.VIDEO
                        val isMissed = status == CallStatus.MISSED || status == CallStatus.DECLINED

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("call_row_${call.id}"),
                            shape = RoundedCornerShape(18.dp),
                            color = SurfaceElevated.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, BorderSubtle)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(
                                    name = peerName,
                                    photoUrl = "",
                                    size = 46.dp,
                                    isVault = call.callerId == call.calleeId
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = peerName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (isMissed) DangerCoral else TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isMissed -> Icons.AutoMirrored.Rounded.CallMissed
                                                isOutgoing -> Icons.AutoMirrored.Rounded.CallMade
                                                else -> Icons.AutoMirrored.Rounded.CallReceived
                                            },
                                            contentDescription = null,
                                            tint = if (isMissed) DangerCoral else PrimaryEmerald,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = buildString {
                                                append(if (isVideo) "Video" else "Voice")
                                                append(" • ")
                                                append(
                                                    when (status) {
                                                        CallStatus.MISSED -> "Missed"
                                                        CallStatus.DECLINED -> "Declined"
                                                        CallStatus.RINGING -> "Ringing"
                                                        else -> ChatRepository.formatDurationSec(call.durationSec)
                                                    }
                                                )
                                                append(" • ")
                                                append(formatChatTimestamp(call.createdAt))
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRedial(call) },
                                    modifier = Modifier.testTag("redial_button_${call.id}")
                                ) {
                                    Icon(
                                        imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                                        contentDescription = stringResource(
                                            if (isVideo) R.string.cd_video_call else R.string.cd_voice_call
                                        ),
                                        tint = if (isVideo) SecondaryCyan else PrimaryEmerald,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }
}

@Composable
fun ContactsTabContent(
    myProfile: UserPrivate?,
    contactsState: UiState<List<PublicProfile>>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onStartChat: (PublicProfile) -> Unit,
    onStartCall: (PublicProfile, CallType) -> Unit,
    onOpenVault: () -> Unit,
    onCopiedToast: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current

    Column(modifier = modifier.fillMaxSize()) {
        SearchBarPill(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = stringResource(R.string.search_contacts_hint),
            testTag = "contacts_search_input",
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Personal E2EE identity card
            if (myProfile != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = SurfaceElevated,
                        border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(PrimaryEmerald.copy(alpha = 0.10f), SecondaryCyan.copy(alpha = 0.05f))
                                    )
                                )
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Key,
                                        contentDescription = null,
                                        tint = PrimaryEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "My Encrypted Identity",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                }
                                EncryptionChip(label = "@${myProfile.handle}", verified = true)
                            }
                            Text(
                                text = myProfile.keyFingerprint,
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryEmerald
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    onClick = {
                                        clipboard.setText(AnnotatedString("@${myProfile.handle} | ${myProfile.keyFingerprint}"))
                                        onCopiedToast()
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = SurfaceBright,
                                    border = BorderStroke(1.dp, BorderSubtle),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("copy_identity_button")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "Copy Handle & Key",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary
                                        )
                                    }
                                }
                                Surface(
                                    onClick = onOpenVault,
                                    shape = RoundedCornerShape(12.dp),
                                    color = PrimaryEmerald.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.45f)),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .testTag("open_vault_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Shield,
                                            contentDescription = null,
                                            tint = PrimaryEmerald,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Vault",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PrimaryEmerald
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "DIRECTORY",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
                )
            }

            when (contactsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = PrimaryEmerald)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        EmptyStateCard(title = "Directory error", body = contactsState.message)
                    }
                }
                is UiState.Success -> {
                    val contacts = contactsState.data
                    if (contacts.isEmpty()) {
                        item {
                            EmptyStateCard(
                                title = stringResource(R.string.empty_contacts_title),
                                body = stringResource(R.string.empty_contacts_body),
                                icon = Icons.Rounded.PersonSearch
                            )
                        }
                    } else {
                        items(contacts, key = { it.userId }) { contact ->
                            ContactRow(
                                contact = contact,
                                onChat = { onStartChat(contact) },
                                onVoiceCall = { onStartCall(contact, CallType.VOICE) },
                                onVideoCall = { onStartCall(contact, CallType.VIDEO) }
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

@Composable
private fun ContactRow(
    contact: PublicProfile,
    onChat: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onChat)
            .testTag("contact_row_${contact.userId}"),
        shape = RoundedCornerShape(18.dp),
        color = SurfaceElevated.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, BorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarCircle(
                name = contact.displayName,
                photoUrl = contact.photoUrl,
                size = 46.dp,
                isOnline = contact.presence == "ONLINE"
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = contact.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "@${contact.handle} • ${contact.keyFingerprint.take(9)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onVoiceCall) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = stringResource(R.string.cd_voice_call),
                    tint = PrimaryEmerald,
                    modifier = Modifier.size(20.dp)
                )
            }
            IconButton(onClick = onVideoCall) {
                Icon(
                    imageVector = Icons.Rounded.Videocam,
                    contentDescription = stringResource(R.string.cd_video_call),
                    tint = SecondaryCyan,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyStateCard(
    title: String,
    body: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.ChatBubbleOutline,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(SurfaceBright),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = PrimaryEmerald,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )
    }
}
