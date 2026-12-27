package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.firebase.auth.MultiFactorResolver
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.onGoogleSignInClicked
import com.example.core.signOutUser
import com.example.data.model.AssistantMode
import com.example.data.model.MimoTab
import com.example.data.model.PendingAttachment
import com.example.ui.components.ChatMessageList
import androidx.compose.runtime.CompositionLocalProvider
import com.example.ui.components.LocalMimoGlass
import com.example.ui.components.rememberMimoGlassSource
import com.example.ui.components.MimoBottomBar
import com.example.ui.components.MimoChatEmptyHero
import com.example.ui.components.MimoHeaderBar
import com.example.ui.components.MimoModelOverlayMenu
import com.example.ui.components.PromptInputBar
import com.example.ui.theme.LocalMimoPalette
import com.example.viewmodel.ChatViewModel
import com.example.viewmodel.DataUiState
import com.example.viewmodel.GenerationState
import com.example.voice.VoiceController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.math.max

private val PagerTabs = listOf(
    MimoTab.CHAT,
    MimoTab.CHATS,
    MimoTab.ACCOUNT
)

@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    authDisplayName: String,
    userEmail: String? = null,
    userPhotoUrl: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var challenge by remember { mutableStateOf<MultiFactorResolver?>(null) }
    challenge?.let { resolver ->
        SecondFactorDialog(resolver, onDismiss = { challenge = null }, onSuccess = {
            challenge = null
        })
    }
    val voiceController = remember(context) { VoiceController(context) }

    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    val userProfile by viewModel.userProfile.collectAsStateWithLifecycle()
    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val isBottomSearchExpanded by viewModel.isBottomSearchExpanded.collectAsStateWithLifecycle()
    val localSettings by viewModel.localSettings.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val themeStyle by viewModel.themeStyle.collectAsStateWithLifecycle()
    val generationState by viewModel.generationState.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val imageGenMode by viewModel.imageGenMode.collectAsStateWithLifecycle()
    val generatedImages by viewModel.generatedImages.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val workspaceSnapshot by viewModel.workspaceSnapshot.collectAsStateWithLifecycle()
    val activeTool by viewModel.activeTool.collectAsStateWithLifecycle()
    val reasoningEffort by viewModel.reasoningEffort.collectAsStateWithLifecycle()
    val temporaryChatMode by viewModel.temporaryChatMode.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
    val activeCanvasItem by viewModel.activeCanvasItem.collectAsStateWithLifecycle()
    val liveBrowserViewUrl by viewModel.liveBrowserViewUrl.collectAsStateWithLifecycle()
    val followUpSuggestions by viewModel.followUpSuggestions.collectAsStateWithLifecycle()
    var liveCamVisible by remember { mutableStateOf(false) }
    var hubVisible by remember { mutableStateOf(false) }
    var hubInitialSection by remember { mutableStateOf(MimoHubSection.PROJECTS) }
    var pendingRefMeta by remember { mutableStateOf<Pair<String, String>?>(null) }
    var isDictating by remember { mutableStateOf(false) }
    val voiceModeActive by viewModel.voiceOverlayVisible.collectAsStateWithLifecycle()
    val messageActivities by viewModel.messageActivities.collectAsStateWithLifecycle()
    val voiceState by voiceController.state.collectAsStateWithLifecycle()

    LaunchedEffect(localSettings.voiceRate) {
        voiceController.setSpeechRate(localSettings.voiceRate)
    }

    var inputText by remember { mutableStateOf("") }
    var modelPickerExpanded by remember { mutableStateOf(false) }
    var attachMenuExpanded by remember { mutableStateOf(false) }
    var isSpeakerMuted by remember { mutableStateOf(false) }
    var pendingDownloadCode by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingDownloadImage by remember { mutableStateOf<Bitmap?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val isKeyboardOpen = WindowInsets.ime.getBottom(density) > 0

    val displayName = userProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: authDisplayName.ifBlank { "Usuário" }
    val firstName = remember(displayName) {
        displayName.trim().substringBefore(" ").ifBlank { displayName }
    }
    val activeProject = remember(workspaceSnapshot.projects, activeProjectId) {
        workspaceSnapshot.projects.firstOrNull { it.id == activeProjectId }
    }

    val conversationsList = (conversationsState as? DataUiState.Success)?.data ?: emptyList()
    val messages = (messagesState as? DataUiState.Success)?.data ?: emptyList()
    val isConversationActive = activeConversationId != null ||
        messages.isNotEmpty() ||
        generatedImages.isNotEmpty() ||
        generationState !is GenerationState.Idle
    val isGenerating = generationState is GenerationState.Thinking ||
        generationState is GenerationState.Streaming ||
        generationState is GenerationState.GeneratingImage

    LaunchedEffect(messages.size, generationState, generatedImages.size) {
        val total = messages.size + generatedImages.size + if (generationState !is GenerationState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeSnackbar()
        }
    }

    BackHandler(enabled = modelPickerExpanded || attachMenuExpanded) {
        modelPickerExpanded = false
        attachMenuExpanded = false
    }

    BackHandler(enabled = isBottomSearchExpanded) {
        viewModel.closeBottomSearch()
    }

    BackHandler(enabled = !voiceModeActive && !isBottomSearchExpanded && selectedTab != MimoTab.CHAT) {
        viewModel.selectTab(MimoTab.CHAT)
    }

    fun maybeHaptic() {
        if (localSettings.hapticsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    // Continuous real-time voice loop: listens -> sends to Mimo -> speaks reply -> listens again!
    fun startRealTimeVoiceLoop() {
        if (!viewModel.voiceOverlayVisible.value) return
        voiceController.startListening { recognizedText ->
            if (liveCamVisible) return@startListening
            viewModel.sendMessage(
                rawText = recognizedText,
                voiceMode = true,
                onVoiceReplyReady = { reply ->
                    if (!viewModel.voiceOverlayVisible.value) return@sendMessage
                    if (!isSpeakerMuted) {
                        voiceController.speak(
                            text = reply,
                            onDone = {
                                if (viewModel.voiceOverlayVisible.value) {
                                    startRealTimeVoiceLoop()
                                }
                            }
                        )
                    } else {
                        startRealTimeVoiceLoop()
                    }
                }
            )
        }
    }

    // 1. Foto (Zero-permission Android Photo Picker)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bitmap = decodeScaledBitmap(context, uri, maxDimension = 1280)
                if (bitmap != null) {
                    viewModel.setPendingAttachment(
                        PendingAttachment(
                            uriString = uri.toString(),
                            bitmap = bitmap,
                            label = "Foto anexada"
                        )
                    )
                    viewModel.selectTab(MimoTab.CHAT)
                } else {
                    snackbarHostState.showSnackbar("Não foi possível carregar a imagem selecionada.")
                }
            }
        }
    }

    // 2. Câmera (Zero-permission system camera intent returning Bitmap preview)
    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap: Bitmap? ->
        if (bitmap != null) {
            viewModel.setPendingAttachment(
                PendingAttachment(
                    uriString = "camera://${System.currentTimeMillis()}",
                    bitmap = bitmap,
                    label = "Foto da câmera"
                )
            )
            if (voiceModeActive) {
                viewModel.sendMessage(
                    rawText = "Descreva o que você vê nesta imagem capturada agora.",
                    voiceMode = true,
                    onVoiceReplyReady = { reply ->
                        if (viewModel.voiceOverlayVisible.value && !isSpeakerMuted) {
                            voiceController.speak(
                                text = reply,
                                onDone = {
                                    if (viewModel.voiceOverlayVisible.value) {
                                        startRealTimeVoiceLoop()
                                    }
                                }
                            )
                        }
                    }
                )
            } else {
                viewModel.selectTab(MimoTab.CHAT)
            }
        }
    }

    // 3. Arquivo (Zero-permission SAF document picker - texto, código, PDF, áudio, vídeo)
    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val attachment = loadDocumentAttachment(context, uri)
                if (attachment != null) {
                    viewModel.setPendingAttachment(attachment)
                    viewModel.selectTab(MimoTab.CHAT)
                } else {
                    snackbarHostState.showSnackbar("Não foi possível ler o arquivo selecionado.")
                }
            }
        }
    }

    // 3b. Salvar Imagem de Referência (@nome) no Espaço
    val refPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val meta = pendingRefMeta
        pendingRefMeta = null
        if (uri != null && meta != null) {
            scope.launch {
                val bmp = decodeScaledBitmap(context, uri, maxDimension = 1024)
                if (bmp != null) {
                    viewModel.saveReferenceImage(meta.first, meta.second, bmp)
                } else {
                    snackbarHostState.showSnackbar("Não foi possível ler a imagem de referência.")
                }
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.openVoiceOverlay()
            startRealTimeVoiceLoop()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Permissão de microfone necessária para o modo de voz.")
            }
        }
    }

    val dictatePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            isDictating = true
            voiceController.startListening { spoken ->
                isDictating = false
                if (spoken.isNotBlank()) {
                    inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
                }
            }
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Permissão de microfone necessária para ditar texto.")
            }
        }
    }

    fun toggleComposerDictation() {
        if (isDictating) {
            voiceController.stopListening()
            isDictating = false
            return
        }
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            isDictating = true
            voiceController.startListening { spoken ->
                isDictating = false
                if (spoken.isNotBlank()) {
                    inputText = if (inputText.isBlank()) spoken else "$inputText $spoken"
                }
            }
        } else {
            dictatePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun launchVoiceMode() {
        attachMenuExpanded = false
        modelPickerExpanded = false
        val hasAudio = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasAudio) {
            viewModel.openVoiceOverlay()
            startRealTimeVoiceLoop()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // 4. Download Code File (Zero-permission SAF CreateDocument)
    val saveCodeFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri: Uri? ->
        val pending = pendingDownloadCode
        pendingDownloadCode = null
        if (uri != null && pending != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            stream.write(pending.second.toByteArray(Charsets.UTF_8))
                        }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                snackbarHostState.showSnackbar(
                    if (saved) "Arquivo salvo: ${pending.first}"
                    else "Não foi possível salvar o arquivo."
                )
            }
        }
    }

    // 5. Download Generated Image (Zero-permission SAF CreateDocument PNG)
    val saveImageFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri: Uri? ->
        val bitmapToSave = pendingDownloadImage
        pendingDownloadImage = null
        if (uri != null && bitmapToSave != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { stream ->
                            bitmapToSave.compress(Bitmap.CompressFormat.PNG, 100, stream)
                        } ?: false
                    } catch (_: Exception) {
                        false
                    }
                }
                snackbarHostState.showSnackbar(
                    if (saved) "Imagem salva com sucesso!"
                    else "Não foi possível salvar a imagem."
                )
            }
        }
    }

    val performSignOut: () -> Unit = {
        liveCamVisible = false
        voiceController.stopListening()
        voiceController.stopSpeaking()
        viewModel.closeVoiceOverlay()
        viewModel.stopGeneration()
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    val palette = LocalMimoPalette.current
    val showBottomBar = !voiceModeActive && (!isKeyboardOpen || isBottomSearchExpanded)

    val pagerState = rememberPagerState(
        initialPage = PagerTabs.indexOf(selectedTab).coerceAtLeast(0),
        pageCount = { PagerTabs.size }
    )
    val currentSelectedTab by rememberUpdatedState(selectedTab)
    val isPagerUserDragging by pagerState.interactionSource.collectIsDraggedAsState()
    var programmaticTargetPage by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(isPagerUserDragging) {
        if (isPagerUserDragging) {
            modelPickerExpanded = false
            attachMenuExpanded = false
        }
    }

    LaunchedEffect(selectedTab) {
        val targetPage = PagerTabs.indexOf(selectedTab).coerceAtLeast(0)
        if (pagerState.currentPage != targetPage || pagerState.currentPageOffsetFraction != 0f) {
            programmaticTargetPage = targetPage
            try {
                pagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = spring(
                        dampingRatio = 0.86f,
                        stiffness = 380f
                    )
                )
            } finally {
                if (programmaticTargetPage == targetPage) {
                    programmaticTargetPage = null
                }
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress to pagerState.settledPage }
            .distinctUntilChanged()
            .collect { (scrolling, settled) ->
                if (!scrolling && programmaticTargetPage == null) {
                    val settledTab = PagerTabs.getOrNull(settled) ?: return@collect
                    if (settledTab != currentSelectedTab) {
                        modelPickerExpanded = false
                        attachMenuExpanded = false
                        viewModel.selectTab(settledTab)
                    }
                }
            }
    }

    val pagerPositionForBar = if (
        programmaticTargetPage == null && (isPagerUserDragging || pagerState.isScrollInProgress)
    ) {
        (pagerState.currentPage + pagerState.currentPageOffsetFraction)
            .coerceIn(0f, (PagerTabs.size - 1).toFloat())
    } else {
        null
    }

    val glass = rememberMimoGlassSource(palette.canvasBackground)
    val capture = glass?.capture() ?: Modifier
    val chatGlass = selectedTab == MimoTab.CHAT && isConversationActive
    CompositionLocalProvider(LocalMimoGlass provides glass) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvasBackground)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 760.dp)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        userScrollEnabled = !voiceModeActive && !isBottomSearchExpanded,
                        beyondViewportPageCount = 0,
                        key = { page -> PagerTabs[page].name },
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (chatGlass) Modifier else capture)
                            .testTag("mimo_tabs_pager")
                    ) { page ->
                        when (PagerTabs[page]) {
                            MimoTab.CHAT -> {
                                val chatBottomClearance = when {
                                    voiceModeActive -> 196.dp
                                    showBottomBar -> 208.dp
                                    else -> 132.dp
                                }
                                Column(modifier = Modifier.fillMaxSize()) {
                                    MimoHeaderBar(
                                        activeMode = selectedMode,
                                        isConversationActive = isConversationActive,
                                        modelPickerExpanded = modelPickerExpanded,
                                        isTemporaryChat = temporaryChatMode,
                                        activeProjectBadge = activeProject?.let { "${it.emoji} ${it.name}" },
                                        onOpenHub = {
                                            maybeHaptic()
                                            modelPickerExpanded = false
                                            attachMenuExpanded = false
                                            hubInitialSection = MimoHubSection.PROJECTS
                                            hubVisible = true
                                        },
                                        onToggleTemporaryChat = {
                                            maybeHaptic()
                                            viewModel.toggleTemporaryChat()
                                        },
                                        onToggleModelPicker = {
                                            maybeHaptic()
                                            attachMenuExpanded = false
                                            modelPickerExpanded = !modelPickerExpanded
                                        },
                                        onNewChat = {
                                            maybeHaptic()
                                            modelPickerExpanded = false
                                            attachMenuExpanded = false
                                            viewModel.startNewChat()
                                        }
                                    )

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxWidth()
                                    ) {
                                        if (!isConversationActive) {
                                            MimoChatEmptyHero(
                                                firstName = firstName,
                                                activeMode = selectedMode,
                                                modifier = Modifier.padding(
                                                    bottom = if (showBottomBar) 248.dp else 160.dp
                                                )
                                            )
                                        } else {
                                            ChatMessageList(
                                                modifier = if (chatGlass) capture else Modifier,
                                                messages = messages,
                                                generatedImages = generatedImages,
                                                generationState = generationState,
                                                activeMode = selectedMode,
                                                speakingMessageId = voiceState.speakingMessageId,
                                                messageActivities = messageActivities,
                                                listState = listState,
                                                bottomContentPadding = chatBottomClearance,
                                                followUpSuggestions = followUpSuggestions,
                                                onSelectFollowUp = { prompt ->
                                                    maybeHaptic()
                                                    viewModel.sendMessage(
                                                        rawText = prompt,
                                                        onReplyCompleted = { reply -> voiceController.speak(reply) }
                                                    )
                                                },
                                                onOpenInCanvas = { title, content ->
                                                    maybeHaptic()
                                                    viewModel.openTextInCanvas(title, content)
                                                },
                                                onBranchFromMessage = { msgId ->
                                                    maybeHaptic()
                                                    viewModel.branchConversationFrom(msgId)
                                                },
                                                onOpenLiveBrowserUrl = { url ->
                                                    maybeHaptic()
                                                    viewModel.openLiveBrowserUrl(url)
                                                },
                                                onDownloadBitmap = { bmp ->
                                                    maybeHaptic()
                                                    pendingDownloadImage = bmp
                                                    saveImageFileLauncher.launch("mimo_cloud_${System.currentTimeMillis()}.png")
                                                },
                                                onToggleSpeak = { msg ->
                                                    if (voiceState.speakingMessageId == msg.id && voiceState.isSpeaking) {
                                                        voiceController.stopSpeaking()
                                                    } else {
                                                        voiceController.speak(msg.text, messageId = msg.id)
                                                    }
                                                },
                                                onRegenerate = { viewModel.regenerateLastResponse() },
                                                onEditUserMessage = { msg, edited ->
                                                    maybeHaptic()
                                                    viewModel.editAndResendUserMessage(msg, edited)
                                                },
                                                onResendUserMessage = { msg ->
                                                    maybeHaptic()
                                                    viewModel.resendUserMessage(msg)
                                                },
                                                onDownloadCode = { fileName, code ->
                                                    maybeHaptic()
                                                    pendingDownloadCode = fileName to code
                                                    saveCodeFileLauncher.launch(fileName)
                                                },
                                                onDownloadImage = { imageItem ->
                                                    maybeHaptic()
                                                    pendingDownloadImage = imageItem.bitmap
                                                    saveImageFileLauncher.launch("mimo_imagem_${System.currentTimeMillis()}.png")
                                                },
                                                onDismissError = { viewModel.dismissGenerationError() }
                                            )
                                        }

                                        // Floating composer/voice dock over a smooth vertical fade gradient
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .fillMaxWidth()
                                                .background(
                                                    Brush.verticalGradient(
                                                        0.00f to Color.Transparent,
                                                        0.16f to palette.canvasBackground.copy(alpha = 0.28f),
                                                        0.34f to palette.canvasBackground.copy(alpha = 0.72f),
                                                        0.52f to palette.canvasBackground.copy(alpha = 0.94f),
                                                        0.66f to palette.canvasBackground,
                                                        1.00f to palette.canvasBackground
                                                    )
                                                )
                                                .padding(top = 44.dp)
                                                .testTag("chat_bottom_fade_scrim")
                                        ) {
                                            // Smooth morph directly between PromptInputBar and compact InlineVoiceDock
                                            AnimatedContent(
                                                targetState = voiceModeActive,
                                        transitionSpec = {
                                            (fadeIn(tween(190)) + scaleIn(
                                                initialScale = 0.92f,
                                                transformOrigin = TransformOrigin(0.5f, 1f),
                                                animationSpec = spring(dampingRatio = 0.78f, stiffness = 400f)
                                            ) + expandVertically(expandFrom = Alignment.Bottom)) togetherWith
                                                (fadeOut(tween(140)) + scaleOut(
                                                    targetScale = 0.90f,
                                                    transformOrigin = TransformOrigin(0.5f, 1f),
                                                    animationSpec = tween(150)
                                                ) + shrinkVertically(shrinkTowards = Alignment.Bottom))
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .animateContentSize(
                                                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f)
                                            ),
                                        label = "chat_bar_voice_morph"
                                    ) { inVoiceMode ->
                                        if (inVoiceMode) {
                                            InlineVoiceDock(
                                                voiceState = voiceState,
                                                generationState = generationState,
                                                isSpeakerMuted = isSpeakerMuted,
                                                onToggleListen = {
                                                    maybeHaptic()
                                                    if (voiceState.isListening) {
                                                        voiceController.stopListening()
                                                    } else {
                                                        voiceController.clearError()
                                                        startRealTimeVoiceLoop()
                                                    }
                                                },
                                                onToggleSpeakerMute = {
                                                    maybeHaptic()
                                                    isSpeakerMuted = !isSpeakerMuted
                                                    if (isSpeakerMuted) {
                                                        voiceController.stopSpeaking()
                                                    }
                                                },
                                                onOpenCamera = {
                                                    maybeHaptic()
                                                    viewModel.closeVoiceOverlay()
                                                    voiceController.stopListening()
                                                    voiceController.stopSpeaking()
                                                    liveCamVisible = true
                                                },
                                                onOpenAttachPhoto = {
                                                    maybeHaptic()
                                                    photoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                onOpenSettings = {
                                                    maybeHaptic()
                                                    voiceController.stopListening()
                                                    voiceController.stopSpeaking()
                                                    viewModel.closeVoiceOverlay()
                                                    viewModel.selectTab(MimoTab.ACCOUNT)
                                                },
                                                onSendTypedPrompt = { prompt ->
                                                    maybeHaptic()
                                                    voiceController.stopListening()
                                                    viewModel.sendMessage(
                                                        rawText = prompt,
                                                        voiceMode = true,
                                                        onVoiceReplyReady = { reply ->
                                                            if (viewModel.voiceOverlayVisible.value && !isSpeakerMuted) {
                                                                voiceController.speak(
                                                                    text = reply,
                                                                    onDone = {
                                                                        if (viewModel.voiceOverlayVisible.value) {
                                                                            startRealTimeVoiceLoop()
                                                                        }
                                                                    }
                                                                )
                                                            }
                                                        }
                                                    )
                                                },
                                                onClose = {
                                                    maybeHaptic()
                                                    voiceController.stopListening()
                                                    voiceController.stopSpeaking()
                                                    viewModel.closeVoiceOverlay()
                                                }
                                            )
                                        } else {
                                            PromptInputBar(
                                                inputText = inputText,
                                                onInputChange = {
                                                    inputText = it
                                                    if (attachMenuExpanded) attachMenuExpanded = false
                                                },
                                                pendingAttachment = pendingAttachment,
                                                imageGenMode = imageGenMode,
                                                isGenerating = isGenerating,
                                                showSuggestionPills = !isConversationActive && localSettings.showSuggestions,
                                                attachMenuExpanded = attachMenuExpanded,
                                                activeTool = activeTool,
                                                onSelectActiveTool = { tool ->
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    viewModel.setActiveTool(tool)
                                                },
                                                onClearActiveTool = {
                                                    viewModel.setActiveTool(com.example.data.model.ActiveChatTool.NONE)
                                                },
                                                onSelectAudioVideo = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    filePickerLauncher.launch(arrayOf("audio/*", "video/*", "application/pdf"))
                                                },
                                                onOpenHub = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    hubInitialSection = MimoHubSection.PROJECTS
                                                    hubVisible = true
                                                },
                                                isDictating = isDictating,
                                                onToggleDictation = {
                                                    maybeHaptic()
                                                    toggleComposerDictation()
                                                },
                                                onToggleAttachMenu = {
                                                    maybeHaptic()
                                                    modelPickerExpanded = false
                                                    attachMenuExpanded = !attachMenuExpanded
                                                },
                                                onDismissAttachMenu = { attachMenuExpanded = false },
                                                onSelectPhoto = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    photoPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                    )
                                                },
                                                onSelectCamera = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    cameraLauncher.launch(null)
                                                },
                                                onSelectFile = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    filePickerLauncher.launch(arrayOf("*/*"))
                                                },
                                                onSelectImageGen = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    viewModel.toggleImageGenMode(true)
                                                },
                                                onSelectSuggestion = { suggestion ->
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    modelPickerExpanded = false
                                                    viewModel.sendMessage(
                                                        rawText = suggestion.prompt,
                                                        onReplyCompleted = { reply -> voiceController.speak(reply) }
                                                    )
                                                },
                                                onSend = {
                                                    maybeHaptic()
                                                    attachMenuExpanded = false
                                                    modelPickerExpanded = false
                                                    val toSend = inputText
                                                    inputText = ""
                                                    viewModel.sendMessage(
                                                        rawText = toSend,
                                                        onReplyCompleted = { reply -> voiceController.speak(reply) }
                                                    )
                                                },
                                                onStop = {
                                                    maybeHaptic()
                                                    viewModel.stopGeneration()
                                                },
                                                onRemoveAttachment = { viewModel.setPendingAttachment(null) },
                                                onClearImageGenMode = { viewModel.toggleImageGenMode(false) },
                                                onOpenVoiceMode = {
                                                    maybeHaptic()
                                                    launchVoiceMode()
                                                }
                                            )
                                        }
                                    }
                                    if (showBottomBar) {
                                        Spacer(modifier = Modifier.height(82.dp))
                                    }
                                        }
                                    }
                                }
                            }

                            MimoTab.CHATS -> {
                                MimoSearchScreen(
                                    conversationsState = conversationsState,
                                    activeConversationId = activeConversationId,
                                    searchQuery = searchQuery,
                                    onSearchChange = viewModel::updateSearchQuery,
                                    onSelectConversation = { conv ->
                                        maybeHaptic()
                                        viewModel.selectConversation(conv)
                                    },
                                    onRenameConversation = viewModel::renameConversation,
                                    onTogglePinConversation = viewModel::togglePinConversation,
                                    onDeleteConversation = viewModel::deleteConversation,
                                    showInlineSearchBar = !isBottomSearchExpanded,
                                    isExternalSearchActive = isBottomSearchExpanded,
                                    archivedIds = workspaceSnapshot.chatOrg.archivedIds,
                                    lockedIds = workspaceSnapshot.chatOrg.lockedIds,
                                    onToggleArchiveConversation = viewModel::toggleArchiveConversation,
                                    onToggleLockConversation = viewModel::toggleLockConversation
                                )
                            }

                            MimoTab.ACCOUNT -> {
                                MimoSettingsScreen(
                                    currentName = displayName,
                                    userEmail = userEmail,
                                    userPhotoUrl = userPhotoUrl,
                                    currentInstructions = userProfile?.customInstructions ?: "",
                                    currentMode = AssistantMode.fromFirestore(userProfile?.defaultMode),
                                    currentTheme = themeStyle,
                                    localSettings = localSettings,
                                    conversationCount = conversationsList.size,
                                    memories = workspaceSnapshot.memories,
                                    onAddMemory = viewModel::addMemory,
                                    onDeleteMemory = viewModel::deleteMemory,
                                    onClearMemories = viewModel::clearMemories,
                                    onOpenHubVault = {
                                        hubInitialSection = MimoHubSection.VAULT
                                        hubVisible = true
                                    },
                                    onExportDataJson = {
                                        val (fileName, json) = viewModel.exportAllWorkspaceJson()
                                        pendingDownloadCode = fileName to json
                                        saveCodeFileLauncher.launch(fileName)
                                    },
                                    onSave = { name, instructions, mode, style, prefs ->
                                        maybeHaptic()
                                        viewModel.saveUserSettings(name, instructions, mode, style, prefs, showConfirmation = false)
                                    },
                                    onTestVoice = { rate ->
                                        voiceController.setSpeechRate(rate)
                                        voiceController.speak("Olá, $firstName! Eu sou o Mimo, seu assistente de inteligência artificial.")
                                    },
                                    onClearHistory = viewModel::clearAllConversations,
                                    onSwitchGoogleAccount = {
                                        maybeHaptic()
                                        onGoogleSignInClicked(
                                            context = context,
                                            credentialManager = credentialManager,
                                            onAuthSuccess = {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar("Conta Google atualizada.")
                                                }
                                            },
                                            onAuthError = { msg ->
                                                scope.launch { snackbarHostState.showSnackbar(msg) }
                                            },
                                            scope = scope,
                                            onSecondFactor = { challenge = it },
                                            forceAccountPicker = true
                                        )
                                    },
                                    onSignOut = performSignOut
                                )
                            }
                        }
                    }
                }

                // Floating Bottom Bar: on History/Settings tabs, smoothly fade scrolling lists behind the bar
                // (On Chat tab, chat_bottom_fade_scrim already handles the fade cleanly behind PromptInputBar.)
                if (showBottomBar) {
                    val bottomBarScrimModifier = if (selectedTab != MimoTab.CHAT) {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    0.00f to Color.Transparent,
                                    0.24f to palette.canvasBackground.copy(alpha = 0.36f),
                                    0.54f to palette.canvasBackground.copy(alpha = 0.84f),
                                    0.78f to palette.canvasBackground,
                                    1.00f to palette.canvasBackground
                                )
                            )
                            .padding(top = 42.dp)
                            .testTag("bottom_bar_fade_scrim")
                    } else {
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .testTag("bottom_bar_fade_scrim")
                    }
                    Box(
                        contentAlignment = Alignment.BottomCenter,
                        modifier = bottomBarScrimModifier
                    ) {
                        MimoBottomBar(
                            selectedTab = selectedTab,
                            userName = displayName,
                            userPhotoUrl = localSettings.localPhotoUri ?: userPhotoUrl,
                            isSearchExpanded = isBottomSearchExpanded,
                            searchQuery = searchQuery,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            hapticsEnabled = localSettings.hapticsEnabled,
                            pagerScrollPosition = pagerPositionForBar,
                            onSelectTab = { tab ->
                                maybeHaptic()
                                modelPickerExpanded = false
                                attachMenuExpanded = false
                                viewModel.selectTab(tab)
                            },
                            onOpenSearch = {
                                maybeHaptic()
                                modelPickerExpanded = false
                                attachMenuExpanded = false
                                viewModel.openBottomSearch()
                            },
                            onCloseSearch = {
                                maybeHaptic()
                                viewModel.closeBottomSearch()
                            },
                            modifier = Modifier.widthIn(max = 760.dp)
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (showBottomBar) 92.dp else 16.dp)
            )
        }

        // Floating Model Selector Overlay (Mimo Flash / Mimo Pro / Mimo Thinking + Reasoning Effort)
        MimoModelOverlayMenu(
            expanded = modelPickerExpanded && selectedTab == MimoTab.CHAT,
            activeMode = selectedMode,
            reasoningEffort = reasoningEffort,
            routingEngineLabel = viewModel.loadCloudConfig().routingEngine.label,
            onSelectModel = { mode ->
                maybeHaptic()
                viewModel.setAssistantMode(mode)
                modelPickerExpanded = false
            },
            onSelectReasoningEffort = { eff ->
                maybeHaptic()
                viewModel.setReasoningEffort(eff)
            },
            onDismiss = { modelPickerExpanded = false },
            modifier = Modifier.statusBarsPadding()
        )

        // Full-screen Mimo Hub (Projects, Space & Sites, Codex Cloud, Dot & Tasks, Plugins & @, Vault)
        if (hubVisible) {
            MimoHubScreen(
                snapshot = workspaceSnapshot,
                conversations = conversationsList,
                activeProjectId = activeProjectId,
                initialSection = hubInitialSection,
                onSelectProjectForChat = { viewModel.selectProject(it) },
                onUpsertProject = viewModel::upsertProject,
                onDeleteProject = viewModel::deleteProject,
                onOpenCanvasItem = { item ->
                    hubVisible = false
                    viewModel.openCanvasItem(item)
                },
                onCreateBlankCanvas = { title, kind ->
                    hubVisible = false
                    viewModel.createBlankCanvas(title, kind)
                },
                onDeleteCanvasItem = viewModel::deleteCanvasItem,
                onPickReferencePhoto = { handle, label ->
                    pendingRefMeta = handle to label
                    refPhotoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onDeleteReferencePhoto = viewModel::deleteReferenceImage,
                onInsertMentionInChat = { mention ->
                    inputText = if (inputText.isBlank()) mention else "$inputText $mention"
                    viewModel.selectTab(MimoTab.CHAT)
                },
                onLaunchToolInChat = { tool ->
                    viewModel.setActiveTool(tool)
                    viewModel.selectTab(MimoTab.CHAT)
                },
                onOpenLiveCloudBrowser = {
                    hubVisible = false
                    viewModel.launchCloudBrowserSession()
                },
                onRunCloudSandbox = viewModel::runCloudSandboxDirect,
                onUpsertTask = viewModel::upsertScheduledTask,
                onToggleTask = viewModel::toggleScheduledTask,
                onDeleteTask = viewModel::deleteScheduledTask,
                onRunTaskNow = viewModel::runScheduledTaskNow,
                onUpsertPlugin = viewModel::upsertPlugin,
                onTogglePlugin = viewModel::togglePlugin,
                onDeletePlugin = viewModel::deletePlugin,
                onOpenConversation = { conv -> viewModel.selectConversation(conv) },
                onToggleArchiveChat = viewModel::toggleArchiveConversation,
                onToggleLockChat = viewModel::toggleLockConversation,
                onSetLockPin = viewModel::setVaultPin,
                onVerifyLockPin = viewModel::verifyVaultPin,
                hasLockPin = viewModel.hasVaultPin(),
                onExportAllJson = {
                    val (fileName, json) = viewModel.exportAllWorkspaceJson()
                    pendingDownloadCode = fileName to json
                    saveCodeFileLauncher.launch(fileName)
                },
                onClose = { hubVisible = false }
            )
        }

        // Full-screen Canvas & Interactive Sites Editor
        activeCanvasItem?.let { canvasDoc ->
            CanvasEditorScreen(
                item = canvasDoc,
                onSave = viewModel::saveCanvasItem,
                onAiTransform = viewModel::transformCanvasWithAi,
                onExportFile = { fileName, content ->
                    pendingDownloadCode = fileName to content
                    saveCodeFileLauncher.launch(fileName)
                },
                onClose = viewModel::closeCanvas
            )
        }

        // In-app Browserbase Cloud Chromium Live View
        liveBrowserViewUrl?.let { liveUrl ->
            CloudBrowserViewerOverlay(
                url = liveUrl,
                onClose = viewModel::closeLiveBrowser
            )
        }

        AnimatedVisibility(
            visible = liveCamVisible,
            enter = fadeIn(tween(160)),
            exit = androidx.compose.animation.ExitTransition.None
        ) {
            MimoLiveCamOverlay(
                onClose = { liveCamVisible = false },
                onVoice = {
                    liveCamVisible = false
                    launchVoiceMode()
                },
                initialVoicePersona = localSettings.voicePersona,
                backgroundVoiceEnabled = localSettings.backgroundVoiceEnabled,
                onVoicePersonaChanged = { persona ->
                    viewModel.updateLocalSettings(localSettings.copy(voicePersona = persona))
                },
                onTranscriptSaved = { turns ->
                    viewModel.saveLiveVoiceTranscript(turns)
                }
            )
        }
    }
    }
}

private suspend fun decodeScaledBitmap(
    context: Context,
    uri: Uri,
    maxDimension: Int
): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val maxSide = max(boundsOptions.outWidth, boundsOptions.outHeight)
        if (maxSide <= 0) return@withContext null
        var sampleSize = 1
        while (maxSide / sampleSize > maxDimension) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        }
    } catch (_: Exception) {
        null
    }
}

private suspend fun loadDocumentAttachment(
    context: Context,
    uri: Uri
): PendingAttachment? = withContext(Dispatchers.IO) {
    try {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri).orEmpty()
        var displayName = "Arquivo anexado"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val found = cursor.getString(idx)
                    if (!found.isNullOrBlank()) displayName = found
                }
            }
        }

        if (mimeType.startsWith("image/")) {
            val bitmap = decodeScaledBitmap(context, uri, maxDimension = 1280)
            if (bitmap != null) {
                return@withContext PendingAttachment(
                    uriString = uri.toString(),
                    bitmap = bitmap,
                    label = displayName.take(40),
                    isFile = false,
                    mimeType = mimeType,
                    mediaKind = com.example.data.model.AttachmentMediaKind.IMAGE
                )
            }
        }

        val isPdf = mimeType.equals("application/pdf", ignoreCase = true) || displayName.endsWith(".pdf", ignoreCase = true)
        val isAudio = mimeType.startsWith("audio/", ignoreCase = true) ||
            displayName.endsWith(".mp3", true) || displayName.endsWith(".wav", true) || displayName.endsWith(".m4a", true) || displayName.endsWith(".ogg", true)
        val isVideo = mimeType.startsWith("video/", ignoreCase = true) ||
            displayName.endsWith(".mp4", true) || displayName.endsWith(".webm", true) || displayName.endsWith(".mov", true)

        if (isPdf || isAudio || isVideo) {
            val maxInlineBytes = 14 * 1024 * 1024 // 14 MB cap for Gemini inlineData
            val rawBytes = resolver.openInputStream(uri)?.use { stream ->
                val buf = java.io.ByteArrayOutputStream()
                val chunk = ByteArray(16_384)
                var total = 0
                while (total < maxInlineBytes) {
                    val r = stream.read(chunk, 0, minOf(chunk.size, maxInlineBytes - total))
                    if (r <= 0) break
                    buf.write(chunk, 0, r)
                    total += r
                }
                buf.toByteArray()
            } ?: ByteArray(0)

            val resolvedMime = when {
                mimeType.isNotBlank() -> mimeType
                isPdf -> "application/pdf"
                isAudio -> "audio/mpeg"
                else -> "video/mp4"
            }
            val kind = when {
                isPdf -> com.example.data.model.AttachmentMediaKind.PDF
                isAudio -> com.example.data.model.AttachmentMediaKind.AUDIO
                else -> com.example.data.model.AttachmentMediaKind.VIDEO
            }
            val b64 = if (rawBytes.isNotEmpty()) android.util.Base64.encodeToString(rawBytes, android.util.Base64.NO_WRAP) else null
            return@withContext PendingAttachment(
                uriString = uri.toString(),
                bitmap = null,
                label = displayName.take(40),
                extractedText = "Mídia multimodal anexada: $displayName ($resolvedMime, ${rawBytes.size / 1024} KB)",
                isFile = true,
                mimeType = resolvedMime,
                inlineBase64 = b64,
                mediaKind = kind
            )
        }

        val extracted = resolver.openInputStream(uri)?.use { stream ->
            val isTextLike = mimeType.startsWith("text/") ||
                mimeType.contains("json") ||
                mimeType.contains("xml") ||
                mimeType.contains("csv") ||
                displayName.endsWith(".txt", ignoreCase = true) ||
                displayName.endsWith(".md", ignoreCase = true) ||
                displayName.endsWith(".kt", ignoreCase = true) ||
                displayName.endsWith(".java", ignoreCase = true) ||
                displayName.endsWith(".py", ignoreCase = true) ||
                displayName.endsWith(".js", ignoreCase = true) ||
                displayName.endsWith(".ts", ignoreCase = true) ||
                displayName.endsWith(".html", ignoreCase = true) ||
                displayName.endsWith(".css", ignoreCase = true) ||
                displayName.endsWith(".json", ignoreCase = true) ||
                displayName.endsWith(".csv", ignoreCase = true)

            if (isTextLike) {
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    val buffer = CharArray(16_000)
                    val read = reader.read(buffer)
                    if (read > 0) String(buffer, 0, read) else ""
                }
            } else {
                val sizeBytes = stream.available()
                "Arquivo: $displayName (tipo: ${mimeType.ifBlank { "desconhecido" }}, ~$sizeBytes bytes)"
            }
        }.orEmpty()

        PendingAttachment(
            uriString = uri.toString(),
            bitmap = null,
            label = displayName.take(40),
            extractedText = extracted.ifBlank { "Arquivo anexado: $displayName" },
            isFile = true,
            mimeType = mimeType.ifBlank { "text/plain" },
            mediaKind = com.example.data.model.AttachmentMediaKind.FILE
        )
    } catch (_: Exception) {
        null
    }
}
