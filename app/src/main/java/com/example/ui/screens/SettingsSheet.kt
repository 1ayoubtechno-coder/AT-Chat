package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.PrivacyPreferences
import com.example.data.UserPrivate
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EncryptionChip
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.DangerCoral
import com.example.ui.theme.OnPrimaryDark
import com.example.ui.theme.PrimaryEmerald
import com.example.ui.theme.SurfaceBright
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    profile: UserPrivate?,
    preferences: PrivacyPreferences,
    onDismiss: () -> Unit,
    onSaveProfile: (String, String, Boolean) -> Unit,
    onToggleReadReceipts: (Boolean) -> Unit,
    onToggleDiscoverable: (Boolean) -> Unit,
    onToggleSoundEffects: (Boolean) -> Unit,
    onCopiedFingerprint: () -> Unit,
    onSignOut: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var displayName by remember(profile?.displayName) { mutableStateOf(profile?.displayName.orEmpty()) }
    var handle by remember(profile?.handle) { mutableStateOf(profile?.handle.orEmpty()) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                EncryptionChip(label = "Dark Vault", verified = true)
            }

            // Profile header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AvatarCircle(
                    name = profile?.displayName ?: "User",
                    photoUrl = profile?.photoUrl.orEmpty(),
                    size = 60.dp,
                    isOnline = true
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = profile?.displayName ?: "ChatAppAT User",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    if (!profile?.email.isNullOrBlank()) {
                        Text(
                            text = profile?.email.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    Text(
                        text = "@${profile?.handle.orEmpty()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = PrimaryEmerald
                    )
                }
            }

            // Fingerprint box
            if (profile != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceBright,
                    border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = PrimaryEmerald,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Device Public Key Fingerprint",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                            Text(
                                text = profile.keyFingerprint,
                                style = MaterialTheme.typography.labelMedium,
                                color = PrimaryEmerald
                            )
                        }
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(profile.keyFingerprint))
                            onCopiedFingerprint()
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy fingerprint",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Editable profile fields
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = PrimaryEmerald,
                unfocusedBorderColor = BorderSubtle,
                focusedLabelColor = PrimaryEmerald,
                unfocusedLabelColor = TextSecondary,
                cursorColor = PrimaryEmerald,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            )
            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it.take(60) },
                label = { Text("Display Name") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_name_input")
            )
            OutlinedTextField(
                value = handle,
                onValueChange = { handle = it.take(32) },
                label = { Text("Public @handle") },
                singleLine = true,
                colors = fieldColors,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_handle_input")
            )

            Button(
                onClick = { onSaveProfile(displayName, handle, preferences.discoverableInDirectory) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryEmerald,
                    contentColor = OnPrimaryDark
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("settings_save_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save Profile", style = MaterialTheme.typography.labelLarge)
            }

            HorizontalDivider(color = BorderSubtle)

            // Privacy toggles
            SettingToggleRow(
                title = "Read Receipts",
                subtitle = "Show double-check read indicators inside encrypted chats.",
                checked = preferences.readReceiptsEnabled,
                onCheckedChange = onToggleReadReceipts,
                testTag = "toggle_read_receipts"
            )
            SettingToggleRow(
                title = "Directory Discoverability",
                subtitle = "Allow other ChatAppAT users to find your @handle and public key.",
                checked = preferences.discoverableInDirectory,
                onCheckedChange = onToggleDiscoverable,
                testTag = "toggle_discoverable"
            )
            SettingToggleRow(
                title = "Voice & Call Haptics",
                subtitle = "Play subtle cues when recording voice notes or handling calls.",
                checked = preferences.soundEffectsEnabled,
                onCheckedChange = onToggleSoundEffects,
                testTag = "toggle_sound_effects"
            )

            HorizontalDivider(color = BorderSubtle)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = PrimaryEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "End-to-end encrypted with ECDH P-256 + AES-256-GCM. Private keys never leave Android Keystore.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, DangerCoral.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerCoral),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out), style = MaterialTheme.typography.labelLarge)
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnPrimaryDark,
                checkedTrackColor = PrimaryEmerald,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceBright
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
