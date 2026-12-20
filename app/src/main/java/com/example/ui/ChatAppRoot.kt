package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.performGoogleSignOut
import com.example.crypto.CryptoManager
import com.example.data.CallType
import com.example.data.ChatPreferences
import com.example.data.ChatRepository
import com.example.data.ConversationType
import com.example.media.VoiceNoteManager
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EncryptionChip
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallOverlayScreen
import com.example.ui.screens.CallsTabContent
import com.example.ui.screens.ChatsTabContent
import com.example.ui.screens.ContactsTabContent
import com.example.ui.screens.ConversationScreen
import com.example.ui.screens.SettingsSheet
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.OnPrimaryDark
import com.example.ui.theme.PrimaryEmerald
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidBackground
import com.example.viewmodel.ChatAppViewModel
import com.example.viewmodel.MainTab
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

@Composable
fun ChatAppRoot() {
    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedChatApp(
                currentUserId = user.uid,
                initialDisplayName = user.displayName.orEmpty(),
                initialEmail = user.email,
                initialPhotoUrl = user.photoUrl?.toString()
            )
        }
    }
}

@Composable
private fun AuthenticatedChatApp(
    currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?,
    initialPhotoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val vm: ChatAppViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val crypto = CryptoManager(app, currentUserId)
                val repo = ChatRepository(db, crypto)
                val prefs = ChatPreferences(app)
                val voice = VoiceNoteManager(app)
                ChatAppViewModel(
                    appContext = app,
                    repository = repo,
                    crypto = crypto,
                    preferences = prefs,
                    voiceManager = voice,
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                    initialEmail = initialEmail,
                    initialPhotoUrl = initialPhotoUrl
                )
            }
        }
    )

    val selectedTab by vm.selectedTab.collectAsStateWithLifecycle()
    val myProfile by vm.myProfile.collectAsStateWithLifecycle()
    val chatSearch by vm.chatSearch.collectAsStateWithLifecycle()
    val contactSearch by vm.contactSearch.collectAsStateWithLifecycle()
    val conversationsState by vm.conversationsState.collectAsStateWithLifecycle()
    val contactsState by vm.contactsState.collectAsStateWithLifecycle()
    val callsState by vm.callsState.collectAsStateWithLifecycle()
    val activePreview by vm.activeConversationPreview.collectAsStateWithLifecycle()
    val messagesState by vm.messagesState.collectAsStateWithLifecycle()
    val decryptedAttachments by vm.decryptedAttachments.collectAsStateWithLifecycle()
    val recorderState by vm.recorderState.collectAsStateWithLifecycle()
    val playbackState by vm.playbackState.collectAsStateWithLifecycle()
    val isUploading by vm.isUploadingAttachment.collectAsStateWithLifecycle()
    val activeCall by vm.activeCall.collectAsStateWithLifecycle()
    val privacyPrefs by vm.privacyPrefs.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showSettingsSheet by remember { mutableStateOf(false) }

    LaunchedEffect(vm) {
        vm.toastEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(VoidBackground)
    ) {
        val isWide = maxWidth >= 680.dp

        if (!isWide && activePreview != null) {
            // Phone: push full-screen encrypted conversation view
            val preview = activePreview!!
            Scaffold(
                containerColor = VoidBackground,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = SurfaceElevated,
                            contentColor = TextPrimary
                        )
                    }
                }
            ) { _ ->
                ConversationScreen(
                    preview = preview,
                    currentUserId = currentUserId,
                    messagesState = messagesState,
                    decryptedAttachments = decryptedAttachments,
                    recorderState = recorderState,
                    playbackState = playbackState,
                    isUploadingAttachment = isUploading,
                    showBackButton = true,
                    safetyNumber = vm.getSafetyNumber(preview),
                    onBack = vm::closeConversation,
                    onSendText = vm::sendText,
                    onStartVoiceRecording = vm::startVoiceRecording,
                    onCancelVoiceRecording = vm::cancelVoiceRecording,
                    onStopAndSendVoiceNote = vm::stopAndSendVoiceNote,
                    onToggleVoicePlayback = vm::toggleVoicePlayback,
                    onPickPhoto = vm::sendPhotoFromUri,
                    onPickFile = vm::sendFileFromUri,
                    onSaveFile = vm::saveDecryptedFile,
                    onDeleteMessage = vm::deleteMessage,
                    onStartCall = { type -> vm.startCall(preview, type) },
                    onMarkVerified = { vm.verifyConversation(preview) },
                    onPermissionNotice = { msg ->
                        vm.cancelVoiceRecording()
                        vm.showNotice(msg)
                    }
                )
            }
        } else if (isWide) {
            // Tablet / Foldable: NavigationRail + Canonical List-Detail Layout
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                NavigationRail(
                    containerColor = SurfaceBase,
                    contentColor = TextPrimary,
                    header = {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = stringResource(R.string.cd_app_logo),
                            tint = PrimaryEmerald,
                            modifier = Modifier
                                .padding(top = 12.dp, bottom = 16.dp)
                                .size(28.dp)
                        )
                    },
                    modifier = Modifier.fillMaxHeight()
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { vm.selectTab(tab) },
                            icon = {
                                Icon(
                                    imageVector = tabIcon(tab, selected),
                                    contentDescription = tabLabel(tab)
                                )
                            },
                            label = { Text(tabLabel(tab)) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = OnPrimaryDark,
                                selectedTextColor = PrimaryEmerald,
                                indicatorColor = PrimaryEmerald,
                                unselectedIconColor = TextSecondary,
                                unselectedTextColor = TextSecondary
                            )
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .padding(bottom = 16.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable { showSettingsSheet = true }
                            .padding(4.dp)
                            .testTag("open_settings_rail")
                    ) {
                        AvatarCircle(
                            name = myProfile?.displayName ?: initialDisplayName,
                            photoUrl = myProfile?.photoUrl ?: initialPhotoUrl.orEmpty(),
                            size = 40.dp,
                            isOnline = true
                        )
                    }
                }
                VerticalDivider(color = BorderSubtle)

                // Left pane: Tab list
                Column(
                    modifier = Modifier
                        .width(340.dp)
                        .fillMaxHeight()
                        .background(VoidBackground)
                ) {
                    AppHomeTopBar(
                        title = tabHeaderTitle(selectedTab),
                        displayName = myProfile?.displayName ?: initialDisplayName,
                        photoUrl = myProfile?.photoUrl ?: initialPhotoUrl.orEmpty(),
                        showAvatar = false,
                        onOpenSettings = { showSettingsSheet = true }
                    )
                    TabBodySwitch(
                        selectedTab = selectedTab,
                        myProfile = myProfile,
                        chatSearch = chatSearch,
                        contactSearch = contactSearch,
                        conversationsState = conversationsState,
                        callsState = callsState,
                        contactsState = contactsState,
                        activeConversationId = activePreview?.conversation?.id,
                        currentUserId = currentUserId,
                        onChatSearchChange = vm::updateChatSearch,
                        onContactSearchChange = vm::updateContactSearch,
                        onOpenConversation = { vm.openConversationById(it.conversation.id) },
                        onOpenDirectChat = vm::openDirectChat,
                        onOpenVault = vm::openVaultChat,
                        onStartContactCall = { peer, callType ->
                            vm.startDirectCall(peer, callType)
                        },
                        onRedial = { record ->
                            val match = (conversationsState as? UiState.Success)?.data
                                ?.firstOrNull { it.conversation.id == record.conversationId }
                            if (match != null) {
                                vm.startCall(match, CallType.fromRaw(record.callType))
                            }
                        },
                        onCopiedToast = { vm.showNotice("Copied handle & public key fingerprint.") }
                    )
                }

                VerticalDivider(color = BorderSubtle)

                // Right detail pane
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    val preview = activePreview
                    if (preview != null) {
                        ConversationScreen(
                            preview = preview,
                            currentUserId = currentUserId,
                            messagesState = messagesState,
                            decryptedAttachments = decryptedAttachments,
                            recorderState = recorderState,
                            playbackState = playbackState,
                            isUploadingAttachment = isUploading,
                            showBackButton = false,
                            safetyNumber = vm.getSafetyNumber(preview),
                            onBack = vm::closeConversation,
                            onSendText = vm::sendText,
                            onStartVoiceRecording = vm::startVoiceRecording,
                            onCancelVoiceRecording = vm::cancelVoiceRecording,
                            onStopAndSendVoiceNote = vm::stopAndSendVoiceNote,
                            onToggleVoicePlayback = vm::toggleVoicePlayback,
                            onPickPhoto = vm::sendPhotoFromUri,
                            onPickFile = vm::sendFileFromUri,
                            onSaveFile = vm::saveDecryptedFile,
                            onDeleteMessage = vm::deleteMessage,
                            onStartCall = { type -> vm.startCall(preview, type) },
                            onMarkVerified = { vm.verifyConversation(preview) },
                            onPermissionNotice = { msg ->
                                vm.cancelVoiceRecording()
                                vm.showNotice(msg)
                            }
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = PrimaryEmerald.copy(alpha = 0.7f),
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Select an encrypted chat",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Messages, voice notes, and shared files stay end-to-end encrypted.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }
        } else {
            // Compact Phone layout with NavigationBar & FAB
            Scaffold(
                containerColor = VoidBackground,
                snackbarHost = {
                    SnackbarHost(snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = SurfaceElevated,
                            contentColor = TextPrimary
                        )
                    }
                },
                topBar = {
                    Box(modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                        AppHomeTopBar(
                            title = tabHeaderTitle(selectedTab),
                            displayName = myProfile?.displayName ?: initialDisplayName,
                            photoUrl = myProfile?.photoUrl ?: initialPhotoUrl.orEmpty(),
                            showAvatar = true,
                            onOpenSettings = { showSettingsSheet = true }
                        )
                    }
                },
                floatingActionButton = {
                    if (selectedTab == MainTab.CHATS) {
                        FloatingActionButton(
                            onClick = { vm.selectTab(MainTab.CONTACTS) },
                            containerColor = PrimaryEmerald,
                            contentColor = OnPrimaryDark,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.testTag("new_chat_fab")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddComment,
                                contentDescription = stringResource(R.string.cd_new_chat)
                            )
                        }
                    }
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = SurfaceBase,
                        tonalElevation = 0.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tabLabel(tab)
                                    )
                                },
                                label = { Text(tabLabel(tab)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = OnPrimaryDark,
                                    selectedTextColor = PrimaryEmerald,
                                    indicatorColor = PrimaryEmerald,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextMuted
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                TabBodySwitch(
                    selectedTab = selectedTab,
                    myProfile = myProfile,
                    chatSearch = chatSearch,
                    contactSearch = contactSearch,
                    conversationsState = conversationsState,
                    callsState = callsState,
                    contactsState = contactsState,
                    activeConversationId = activePreview?.conversation?.id,
                    currentUserId = currentUserId,
                    onChatSearchChange = vm::updateChatSearch,
                    onContactSearchChange = vm::updateContactSearch,
                    onOpenConversation = { vm.openConversationById(it.conversation.id) },
                    onOpenDirectChat = vm::openDirectChat,
                    onOpenVault = vm::openVaultChat,
                    onStartContactCall = { peer, callType ->
                        vm.startDirectCall(peer, callType)
                    },
                    onRedial = { record ->
                        val match = (conversationsState as? UiState.Success)?.data
                            ?.firstOrNull { it.conversation.id == record.conversationId }
                        if (match != null) {
                            vm.startCall(match, CallType.fromRaw(record.callType))
                        }
                    },
                    onCopiedToast = { vm.showNotice("Copied handle & public key fingerprint.") },
                    modifier = Modifier.padding(innerPadding)
                )
            }
        }

        // Full-screen Incoming / Active Call Overlay
        AnimatedVisibility(
            visible = activeCall != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            activeCall?.let { callUi ->
                CallOverlayScreen(
                    callUi = callUi,
                    onAccept = vm::acceptActiveCall,
                    onDecline = vm::declineActiveCall,
                    onEnd = vm::endActiveCall,
                    onToggleMute = vm::toggleMute,
                    onToggleSpeaker = vm::toggleSpeaker
                )
            }
        }
    }

    if (showSettingsSheet) {
        SettingsSheet(
            profile = myProfile,
            preferences = privacyPrefs,
            onDismiss = { showSettingsSheet = false },
            onSaveProfile = { name, handle, discoverable ->
                vm.saveProfile(name, handle, discoverable)
            },
            onToggleReadReceipts = vm::setReadReceipts,
            onToggleDiscoverable = vm::setDiscoverable,
            onToggleSoundEffects = vm::setSoundEffects,
            onCopiedFingerprint = {
                vm.showNotice("Copied public key fingerprint.")
                showSettingsSheet = false
            },
            onSignOut = {
                showSettingsSheet = false
                performGoogleSignOut(
                    credentialManager = credentialManager,
                    scope = scope,
                    beforeSignOut = { vm.prepareSignOut() }
                )
            }
        )
    }
}

@Composable
private fun AppHomeTopBar(
    title: String,
    displayName: String,
    photoUrl: String,
    showAvatar: Boolean,
    onOpenSettings: () -> Unit
) {
    Surface(
        color = VoidBackground,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, PrimaryEmerald.copy(alpha = 0.35f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = stringResource(R.string.cd_app_logo),
                        tint = PrimaryEmerald,
                        modifier = Modifier
                            .padding(7.dp)
                            .size(18.dp)
                    )
                }
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.labelSmall,
                        color = PrimaryEmerald
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EncryptionChip(label = "E2EE", verified = true)
                if (showAvatar) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenSettings)
                            .testTag("open_settings_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        AvatarCircle(
                            name = displayName.ifBlank { "A" },
                            photoUrl = photoUrl,
                            size = 38.dp,
                            isOnline = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TabBodySwitch(
    selectedTab: MainTab,
    myProfile: com.example.data.UserPrivate?,
    chatSearch: String,
    contactSearch: String,
    conversationsState: UiState<List<com.example.data.ConversationPreview>>,
    callsState: UiState<List<com.example.data.CallRecord>>,
    contactsState: UiState<List<com.example.data.PublicProfile>>,
    activeConversationId: String?,
    currentUserId: String,
    onChatSearchChange: (String) -> Unit,
    onContactSearchChange: (String) -> Unit,
    onOpenConversation: (com.example.data.ConversationPreview) -> Unit,
    onOpenDirectChat: (com.example.data.PublicProfile) -> Unit,
    onOpenVault: () -> Unit,
    onStartContactCall: (com.example.data.PublicProfile, CallType) -> Unit,
    onRedial: (com.example.data.CallRecord) -> Unit,
    onCopiedToast: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (selectedTab) {
        MainTab.CHATS -> ChatsTabContent(
            conversationsState = conversationsState,
            activeConversationId = activeConversationId,
            searchQuery = chatSearch,
            onSearchChange = onChatSearchChange,
            onOpenConversation = onOpenConversation,
            modifier = modifier
        )
        MainTab.CALLS -> CallsTabContent(
            callsState = callsState,
            currentUserId = currentUserId,
            onRedial = onRedial,
            modifier = modifier
        )
        MainTab.CONTACTS -> ContactsTabContent(
            myProfile = myProfile,
            contactsState = contactsState,
            searchQuery = contactSearch,
            onSearchChange = onContactSearchChange,
            onStartChat = onOpenDirectChat,
            onStartCall = onStartContactCall,
            onOpenVault = onOpenVault,
            onCopiedToast = onCopiedToast,
            modifier = modifier
        )
    }
}

private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.CHATS -> "Chats"
    MainTab.CALLS -> "Calls"
    MainTab.CONTACTS -> "Contacts"
}

private fun tabHeaderTitle(tab: MainTab): String = when (tab) {
    MainTab.CHATS -> "Chats"
    MainTab.CALLS -> "Calls"
    MainTab.CONTACTS -> "Contacts"
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.CHATS -> if (selected) Icons.Rounded.ChatBubble else Icons.Outlined.ChatBubbleOutline
    MainTab.CALLS -> if (selected) Icons.Rounded.Call else Icons.Outlined.Call
    MainTab.CONTACTS -> if (selected) Icons.Rounded.Group else Icons.Outlined.Group
}
