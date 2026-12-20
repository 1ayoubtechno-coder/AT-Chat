package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CallStatus
import com.example.data.CallType
import com.example.data.ChatRepository
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EncryptionChip
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.OnPrimaryDark
import com.example.ui.theme.PrimaryEmerald
import com.example.ui.theme.SecondaryCyan
import com.example.ui.theme.SurfaceBright
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBackground
import com.example.viewmodel.ActiveCallUi

@Composable
fun CallOverlayScreen(
    callUi: ActiveCallUi,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEnd: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit
) {
    val status = CallStatus.fromRaw(callUi.record.status)
    val isVideo = CallType.fromRaw(callUi.record.callType) == CallType.VIDEO
    val isIncomingRinging = !callUi.isOutgoing && status == CallStatus.RINGING

    val pulse = rememberInfiniteTransition(label = "call_pulse")
    val ringScale by pulse.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.24f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Reverse),
        label = "ring_scale"
    )
    val accent = if (isVideo) SecondaryCyan else PrimaryEmerald

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        accent.copy(alpha = 0.14f),
                        VoidBackground,
                        VoidBackground
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 28.dp, vertical = 28.dp)
    ) {
        // Top encrypted status badge
        Column(
            modifier = Modifier.align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EncryptionChip(
                label = if (isVideo) "E2EE Video • ${stringResource(R.string.call_signaling_note)}" else "E2EE Voice • ${stringResource(R.string.call_signaling_note)}",
                verified = true
            )
            if (callUi.record.safetyNumber.isNotBlank()) {
                Text(
                    text = callUi.record.safetyNumber.take(24),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // Center pulsing avatar + status timer
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(164.dp)
                        .scale(ringScale)
                        .background(accent.copy(alpha = 0.12f), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .size(134.dp)
                        .scale((ringScale + 1f) / 2f)
                        .background(accent.copy(alpha = 0.18f), CircleShape)
                )
                AvatarCircle(
                    name = callUi.peerName,
                    photoUrl = callUi.peerPhotoUrl,
                    size = 112.dp,
                    isOnline = status == CallStatus.ACTIVE
                )
            }

            Text(
                text = callUi.peerName,
                style = MaterialTheme.typography.headlineLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )

            Text(
                text = when {
                    isIncomingRinging -> if (isVideo) "Incoming encrypted video call…" else "Incoming encrypted voice call…"
                    status == CallStatus.RINGING -> "Ringing securely…"
                    else -> ChatRepository.formatDurationSec(callUi.elapsedSec)
                },
                style = if (status == CallStatus.ACTIVE) {
                    MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = com.example.ui.theme.MonoFontFamily,
                        fontWeight = FontWeight.Medium
                    )
                } else {
                    MaterialTheme.typography.titleMedium
                },
                color = accent
            )

            if (isVideo && status == CallStatus.ACTIVE) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, SecondaryCyan.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Videocam,
                            contentDescription = null,
                            tint = SecondaryCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Encrypted video session signaling live",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        // Bottom controls
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (isIncomingRinging) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleControl(
                        icon = Icons.Rounded.CallEnd,
                        label = "Decline",
                        bgColor = DangerCoral,
                        iconTint = Color.White,
                        size = 70.dp,
                        contentDescription = stringResource(R.string.cd_decline_call),
                        testTag = "decline_call_button",
                        onClick = onDecline
                    )
                    CallCircleControl(
                        icon = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                        label = "Accept",
                        bgColor = PrimaryEmerald,
                        iconTint = OnPrimaryDark,
                        size = 70.dp,
                        contentDescription = stringResource(R.string.cd_accept_call),
                        testTag = "accept_call_button",
                        onClick = onAccept
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallCircleControl(
                        icon = if (callUi.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                        label = if (callUi.isMuted) "Muted" else "Mute",
                        bgColor = if (callUi.isMuted) TextPrimary else SurfaceBright,
                        iconTint = if (callUi.isMuted) VoidBackground else TextPrimary,
                        size = 60.dp,
                        contentDescription = stringResource(R.string.cd_mute),
                        testTag = "call_mute_button",
                        onClick = onToggleMute
                    )
                    CallCircleControl(
                        icon = Icons.Rounded.CallEnd,
                        label = "End",
                        bgColor = DangerCoral,
                        iconTint = Color.White,
                        size = 70.dp,
                        contentDescription = stringResource(R.string.cd_end_call),
                        testTag = "end_call_button",
                        onClick = onEnd
                    )
                    CallCircleControl(
                        icon = Icons.Rounded.VolumeUp,
                        label = if (callUi.isSpeakerOn) "Speaker On" else "Speaker",
                        bgColor = if (callUi.isSpeakerOn) PrimaryEmerald else SurfaceBright,
                        iconTint = if (callUi.isSpeakerOn) OnPrimaryDark else TextPrimary,
                        size = 60.dp,
                        contentDescription = stringResource(R.string.cd_speaker),
                        testTag = "call_speaker_button",
                        onClick = onToggleSpeaker
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun CallCircleControl(
    icon: ImageVector,
    label: String,
    bgColor: Color,
    iconTint: Color,
    size: androidx.compose.ui.unit.Dp,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = bgColor,
            border = if (bgColor == SurfaceBright) BorderStroke(1.dp, BorderSubtle) else null,
            modifier = Modifier
                .size(size)
                .testTag(testTag)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = iconTint,
                    modifier = Modifier.size(size * 0.44f)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
