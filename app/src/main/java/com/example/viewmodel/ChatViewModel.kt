package com.example.viewmodel

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cloud.CloudSuiteConfig
import com.example.cloud.GeminiInlineMedia
import com.example.cloud.ReasoningEffort
import com.example.cloud.SandboxExecutionResult
import com.example.core.MimoPreferences
import com.example.data.model.ActiveChatTool
import com.example.data.model.AssistantMode
import com.example.data.model.CanvasArtifactDraft
import com.example.data.model.ChatMessage
import com.example.data.model.CloudMediaOutput
import com.example.data.model.Conversation
import com.example.data.model.GeneratedImageItem
import com.example.data.model.MimoLocalSettings
import com.example.data.model.MimoTab
import com.example.data.model.PendingAttachment
import com.example.data.model.ReferencePhoto
import com.example.data.model.ResponseStyle
import com.example.data.model.ThemeStyle
import com.example.data.model.UserProfile
import com.example.data.model.VisualAnswersMode
import com.example.data.model.WebSearchSource
import com.example.data.repository.AiRepository
import com.example.data.repository.ChatStore
import com.example.data.repository.MODEL_UNAVAILABLE
import com.example.data.repository.MimoPluginItem
import com.example.data.repository.MimoProject
import com.example.data.repository.MimoScheduledTask
import com.example.data.repository.MimoWorkspaceSnapshot
import com.example.data.repository.MimoWorkspaceStore
import com.example.data.repository.SpaceCanvasItem
import com.example.tasks.MimoTaskScheduler
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

private const val TAG = "ChatViewModel"

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class LiveAiActivity(
    val thoughtText: String = "",
    val searchQueries: List<String> = emptyList(),
    val webSources: List<WebSearchSource> = emptyList(),
    val referencePhotos: List<ReferencePhoto> = emptyList(),
    val activeCommands: List<String> = emptyList(),
    val isSearching: Boolean = false,
    val thinkingDurationSeconds: Int = 0,
    val work: List<String> = emptyList(),
    val mediaOutputs: List<CloudMediaOutput> = emptyList(),
    val liveBrowserUrl: String? = null,
    val canvasDrafts: List<CanvasArtifactDraft> = emptyList(),
    val followUpSuggestions: List<String> = emptyList(),
    val modelBadge: String = ""
)

sealed interface GenerationState {
    data object Idle : GenerationState
    data class Thinking(val activity: LiveAiActivity = LiveAiActivity()) : GenerationState
    data class Streaming(
        val partialText: String,
        val activity: LiveAiActivity = LiveAiActivity()
    ) : GenerationState
    data class GeneratingImage(
        val prompt: String = "",
        val stageLabel: String = "Interpretando pedido para o gerador de imagem...",
        val refinedPrompt: String? = null
    ) : GenerationState
    data class Error(val message: String) : GenerationState
}

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val chatRepository: ChatStore,
    private val aiRepository: AiRepository,
    private val currentUserId: String,
    initialDisplayName: String,
    private val mimoPreferences: MimoPreferences? = null,
    private val appContext: Context? = null
) : ViewModel() {

    private val fallbackName = initialDisplayName.ifBlank { "Usuário" }
    private val initialLocalSettings = mimoPreferences?.load() ?: MimoLocalSettings()
    private val workspaceStore: MimoWorkspaceStore? = appContext?.let { MimoWorkspaceStore(it, currentUserId) }
    private val fallbackWorkspace = MutableStateFlow(MimoWorkspaceSnapshot())
    val workspaceSnapshot: StateFlow<MimoWorkspaceSnapshot> = workspaceStore?.state ?: fallbackWorkspace.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = chatRepository.observeUserProfile(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing user profile", firestoreError ?: error)
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = null
        )

    val conversationsState: StateFlow<DataUiState<List<Conversation>>> =
        chatRepository.observeConversations(currentUserId)
            .map<List<Conversation>, DataUiState<List<Conversation>>> { DataUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing conversations", rootError)
                emit(DataUiState.Error(rootError.message ?: "Erro ao carregar histórico."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = DataUiState.Loading
            )

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _temporaryChatMode = MutableStateFlow(false)
    val temporaryChatMode: StateFlow<Boolean> = _temporaryChatMode.asStateFlow()

    private val _tempMessages = MutableStateFlow<List<ChatMessage>>(emptyList())

    private val persistedMessagesState: StateFlow<DataUiState<List<ChatMessage>>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId.isNullOrBlank()) {
                flowOf(DataUiState.Success(emptyList()))
            } else {
                chatRepository.observeMessages(currentUserId, convId)
                    .map<List<ChatMessage>, DataUiState<List<ChatMessage>>> { DataUiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing messages", rootError)
                        emit(DataUiState.Error(rootError.message ?: "Erro ao carregar mensagens."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DataUiState.Success(emptyList())
        )

    val messagesState: StateFlow<DataUiState<List<ChatMessage>>> = combine(
        _temporaryChatMode,
        _tempMessages,
        persistedMessagesState
    ) { isTemp, tempList, persisted ->
        if (isTemp) DataUiState.Success(tempList) else persisted
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = DataUiState.Success(emptyList())
    )

    private val _selectedTab = MutableStateFlow(MimoTab.CHAT)
    val selectedTab: StateFlow<MimoTab> = _selectedTab.asStateFlow()

    private val _isBottomSearchExpanded = MutableStateFlow(false)
    val isBottomSearchExpanded: StateFlow<Boolean> = _isBottomSearchExpanded.asStateFlow()

    private val _localSettings = MutableStateFlow(initialLocalSettings)
    val localSettings: StateFlow<MimoLocalSettings> = _localSettings.asStateFlow()

    private val _selectedMode = MutableStateFlow(AssistantMode.GENERAL)
    val selectedMode: StateFlow<AssistantMode> = _selectedMode.asStateFlow()

    private val _reasoningEffort = MutableStateFlow(ReasoningEffort.MEDIUM)
    val reasoningEffort: StateFlow<ReasoningEffort> = _reasoningEffort.asStateFlow()

    private val _activeTool = MutableStateFlow(ActiveChatTool.NONE)
    val activeTool: StateFlow<ActiveChatTool> = _activeTool.asStateFlow()

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _activeCanvasItem = MutableStateFlow<SpaceCanvasItem?>(null)
    val activeCanvasItem: StateFlow<SpaceCanvasItem?> = _activeCanvasItem.asStateFlow()

    private val _liveBrowserViewUrl = MutableStateFlow<String?>(null)
    val liveBrowserViewUrl: StateFlow<String?> = _liveBrowserViewUrl.asStateFlow()

    private val _followUpSuggestions = MutableStateFlow<List<String>>(emptyList())
    val followUpSuggestions: StateFlow<List<String>> = _followUpSuggestions.asStateFlow()

    private val _themeStyle = MutableStateFlow(ThemeStyle.OBSIDIAN)
    val themeStyle: StateFlow<ThemeStyle> = _themeStyle.asStateFlow()

    private val _generationState = MutableStateFlow<GenerationState>(GenerationState.Idle)
    val generationState: StateFlow<GenerationState> = _generationState.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingAttachment?>(null)
    val pendingAttachment: StateFlow<PendingAttachment?> = _pendingAttachment.asStateFlow()

    private val _imageGenMode = MutableStateFlow(false)
    val imageGenMode: StateFlow<Boolean> = _imageGenMode.asStateFlow()

    private val _generatedImages = MutableStateFlow<List<GeneratedImageItem>>(emptyList())
    val generatedImages: StateFlow<List<GeneratedImageItem>> = _generatedImages.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _voiceOverlayVisible = MutableStateFlow(false)
    val voiceOverlayVisible: StateFlow<Boolean> = _voiceOverlayVisible.asStateFlow()

    private val _liveVoiceLastReply = MutableStateFlow("")
    val liveVoiceLastReply: StateFlow<String> = _liveVoiceLastReply.asStateFlow()

    // Stores real thought summaries, search queries, E2B charts, screenshots, and Canvas refs by saved message ID
    private val _messageActivities = MutableStateFlow<Map<String, LiveAiActivity>>(emptyMap())
    val messageActivities: StateFlow<Map<String, LiveAiActivity>> = _messageActivities.asStateFlow()

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            chatRepository.ensureUserProfile(currentUserId, fallbackName)
        }
        viewModelScope.launch {
            userProfile.collect { profile ->
                if (profile != null) {
                    _themeStyle.value = ThemeStyle.fromFirestore(profile.themeStyle)
                    if (_activeConversationId.value == null) {
                        val mode = AssistantMode.fromFirestore(profile.defaultMode)
                        _selectedMode.value = mode
                        _reasoningEffort.value = ReasoningEffort.defaultFor(mode)
                    }
                }
            }
        }
    }

    fun selectTab(tab: MimoTab) {
        _selectedTab.value = tab
        if (tab != MimoTab.CHATS) {
            _isBottomSearchExpanded.value = false
        }
    }

    fun openBottomSearch() {
        _selectedTab.value = MimoTab.CHATS
        _isBottomSearchExpanded.value = true
    }

    fun closeBottomSearch() {
        _isBottomSearchExpanded.value = false
        _searchQuery.value = ""
    }

    fun updateLocalSettings(settings: MimoLocalSettings) {
        _localSettings.value = settings
        mimoPreferences?.save(settings)
    }

    fun setActiveTool(tool: ActiveChatTool) {
        _activeTool.value = tool
        if (tool != ActiveChatTool.NONE) {
            _imageGenMode.value = false
        }
    }

    fun setReasoningEffort(effort: ReasoningEffort) {
        _reasoningEffort.value = effort
    }

    fun toggleTemporaryChat() {
        stopGeneration()
        val next = !_temporaryChatMode.value
        _temporaryChatMode.value = next
        _tempMessages.value = emptyList()
        _activeConversationId.value = null
        _generatedImages.value = emptyList()
        _followUpSuggestions.value = emptyList()
        _snackbarMessage.value = if (next) {
            "Chat temporário ativado · Sem histórico nem memória."
        } else {
            "Chat normal restaurado."
        }
    }

    fun selectProject(project: MimoProject?) {
        _activeProjectId.value = project?.id
        startNewChat(keepProject = true)
        if (project != null) {
            _snackbarMessage.value = "Projeto ativo: ${project.emoji} ${project.name}"
        }
    }

    fun startNewChat(keepProject: Boolean = false) {
        stopGeneration()
        _activeConversationId.value = null
        _tempMessages.value = emptyList()
        _pendingAttachment.value = null
        _imageGenMode.value = false
        _activeTool.value = ActiveChatTool.NONE
        _generatedImages.value = emptyList()
        _followUpSuggestions.value = emptyList()
        _generationState.value = GenerationState.Idle
        _isBottomSearchExpanded.value = false
        if (!keepProject) {
            _activeProjectId.value = null
        }
        userProfile.value?.let {
            val mode = AssistantMode.fromFirestore(it.defaultMode)
            _selectedMode.value = mode
            _reasoningEffort.value = ReasoningEffort.defaultFor(mode)
        }
        _selectedTab.value = MimoTab.CHAT
    }

    fun selectConversation(conversation: Conversation) {
        stopGeneration()
        _temporaryChatMode.value = false
        _tempMessages.value = emptyList()
        _activeConversationId.value = conversation.id
        val mode = AssistantMode.fromFirestore(conversation.assistantMode)
        _selectedMode.value = mode
        _reasoningEffort.value = ReasoningEffort.defaultFor(mode)
        _activeProjectId.value = workspaceStore?.projectForConversation(conversation.id)?.id
        _pendingAttachment.value = null
        _imageGenMode.value = false
        _activeTool.value = ActiveChatTool.NONE
        _generatedImages.value = emptyList()
        _followUpSuggestions.value = emptyList()
        _generationState.value = GenerationState.Idle
        _isBottomSearchExpanded.value = false
        _selectedTab.value = MimoTab.CHAT
    }

    fun setAssistantMode(mode: AssistantMode) {
        _selectedMode.value = mode
        _reasoningEffort.value = ReasoningEffort.defaultFor(mode)
        val convId = _activeConversationId.value
        if (!convId.isNullOrBlank() && !_temporaryChatMode.value) {
            viewModelScope.launch {
                chatRepository.updateConversationMode(currentUserId, convId, mode)
            }
        }
    }

    fun saveUserSettings(
        displayName: String,
        customInstructions: String,
        defaultMode: AssistantMode,
        themeStyle: ThemeStyle,
        newLocalSettings: MimoLocalSettings? = null,
        showConfirmation: Boolean = true
    ) {
        _themeStyle.value = themeStyle
        _selectedMode.value = defaultMode
        if (newLocalSettings != null) {
            updateLocalSettings(newLocalSettings)
        }
        viewModelScope.launch {
            val result = chatRepository.updateUserProfile(
                userId = currentUserId,
                displayName = displayName,
                customInstructions = customInstructions,
                defaultMode = defaultMode,
                themeStyle = themeStyle
            )
            if (showConfirmation) {
                _snackbarMessage.value = if (result.isSuccess) {
                    "Preferências atualizadas."
                } else {
                    "Preferências locais salvas; erro ao sincronizar nuvem."
                }
            }
        }
    }

    fun setPendingAttachment(attachment: PendingAttachment?) {
        _pendingAttachment.value = attachment
        if (attachment != null) {
            _imageGenMode.value = false
        }
    }

    fun toggleImageGenMode(enabled: Boolean) {
        _imageGenMode.value = enabled
        if (enabled) {
            _pendingAttachment.value = null
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun openVoiceOverlay() {
        _liveVoiceLastReply.value = ""
        _voiceOverlayVisible.value = true
    }

    fun closeVoiceOverlay() {
        _voiceOverlayVisible.value = false
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    fun dismissGenerationError() {
        if (_generationState.value is GenerationState.Error) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun stopGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        if (_generationState.value is GenerationState.Thinking ||
            _generationState.value is GenerationState.Streaming ||
            _generationState.value is GenerationState.GeneratingImage
        ) {
            _generationState.value = GenerationState.Idle
        }
    }

    fun sendMessage(
        rawText: String,
        voiceMode: Boolean = false,
        onVoiceReplyReady: ((String) -> Unit)? = null,
        onReplyCompleted: ((String) -> Unit)? = null
    ) {
        val text = rawText.trim()
        val attachment = _pendingAttachment.value
        if (text.isEmpty() && attachment == null) return
        if (_generationState.value is GenerationState.Thinking ||
            _generationState.value is GenerationState.Streaming ||
            _generationState.value is GenerationState.GeneratingImage
        ) {
            return
        }

        if (_selectedTab.value != MimoTab.CHAT) {
            _selectedTab.value = MimoTab.CHAT
        }

        val shouldGenerateImage = !voiceMode &&
            _activeTool.value == ActiveChatTool.NONE &&
            (_imageGenMode.value || aiRepository.detectImageGenerationIntent(text, hasAttachedImage = attachment?.bitmap != null))

        val resolvedRefs = workspaceStore?.resolveMentionedReferenceBitmaps(text).orEmpty()
        val refBitmaps = resolvedRefs.map { it.second }

        if (shouldGenerateImage) {
            val inputBitmap = attachment?.bitmap ?: refBitmaps.firstOrNull()
            _pendingAttachment.value = null
            generateAiImage(userRequest = text, inputBitmap = inputBitmap)
            return
        }

        _pendingAttachment.value = null
        _followUpSuggestions.value = emptyList()
        val userTextToStore = text.ifEmpty {
            if (attachment?.isFile == true) "Analise o arquivo ${attachment.label}."
            else "Analise esta imagem com detalhes."
        }
        val existingMessages = (messagesState.value as? DataUiState.Success)?.data ?: emptyList()
        val mode = _selectedMode.value
        val effort = _reasoningEffort.value
        val tool = _activeTool.value
        val isTemp = _temporaryChatMode.value
        val profile = userProfile.value
        val displayName = profile?.displayName ?: fallbackName
        val customInstructions = buildEffectiveInstructions(profile?.customInstructions.orEmpty())
        val activeProject = _activeProjectId.value?.let { pid ->
            workspaceSnapshot.value.projects.firstOrNull { it.id == pid }
        }
        val projectInstructions = buildString {
            if (activeProject != null) {
                appendLine("Projeto: ${activeProject.name}")
                if (activeProject.customInstructions.isNotBlank()) appendLine(activeProject.customInstructions)
                activeProject.files.forEach { (fn, content) ->
                    appendLine("Arquivo do projeto ($fn):\n${content.take(4000)}")
                }
            }
        }
        val memoryContext = if (!isTemp && _localSettings.value.memoryEnabled) {
            workspaceStore?.buildMemoryPromptContext(
                projectId = activeProject?.id,
                projectOnlyMemory = activeProject?.projectOnlyMemory == true
            ).orEmpty()
        } else ""
        val recentHistoryDigest = if (!isTemp && _localSettings.value.referenceChatHistory) {
            val convs = (conversationsState.value as? DataUiState.Success)?.data.orEmpty()
                .filter { it.id != _activeConversationId.value }
                .take(5)
            convs.joinToString("\n") { "- ${it.title}: ${it.preview.take(90)}" }
        } else ""
        val mentionedPlugin = workspaceStore?.findMentionedPlugin(userTextToStore)
        val assistantDirective = mentionedPlugin?.let {
            "Assistente @${it.handle} (${it.name}): ${it.systemPrompt}"
        }.orEmpty()
        val inlineMedia = attachment?.inlineBase64?.takeIf { it.isNotBlank() }?.let { b64 ->
            GeminiInlineMedia(mimeType = attachment.mimeType.orEmpty().ifBlank { "application/octet-stream" }, base64Data = b64)
        }

        val initialSearch = tool == ActiveChatTool.DEEP_RESEARCH ||
            tool == ActiveChatTool.CLOUD_BROWSER ||
            aiRepository.detectSearchIntent(userTextToStore)

        activeGenerationJob = viewModelScope.launch {
            _generationState.value = GenerationState.Thinking(
                LiveAiActivity(
                    activeCommands = buildList {
                        if (initialSearch) add("google_search")
                        if (tool != ActiveChatTool.NONE) add(tool.id)
                        add(mode.label)
                    },
                    isSearching = initialSearch
                )
            )
            try {
                aiRepository.checkAccess(mode)
                var conversationId = _activeConversationId.value
                var nextSequence: Long
                val isNewConversation = conversationId.isNullOrBlank()

                if (isTemp) {
                    val userSeq = (existingMessages.maxOfOrNull { it.sequence } ?: 0L) + 1L
                    _tempMessages.value = _tempMessages.value + ChatMessage(
                        id = "temp_u_${UUID.randomUUID()}",
                        userId = currentUserId,
                        conversationId = "temp",
                        role = "user",
                        text = userTextToStore,
                        hasAttachment = attachment != null,
                        attachmentNote = attachment?.label?.take(120),
                        sequence = userSeq
                    )
                    nextSequence = userSeq + 1L
                } else if (isNewConversation) {
                    val tempTitle = userTextToStore.replace('\n', ' ').take(48)
                    val createResult = chatRepository.createConversationWithFirstMessage(
                        userId = currentUserId,
                        title = tempTitle,
                        assistantMode = mode,
                        firstUserText = userTextToStore,
                        hasAttachment = attachment != null,
                        attachmentNote = attachment?.label?.take(120)
                    )
                    conversationId = createResult.getOrElse { err ->
                        _generationState.value = GenerationState.Error(
                            err.localizedMessage ?: "Não foi possível salvar sua mensagem."
                        )
                        return@launch
                    }
                    _activeConversationId.value = conversationId
                    if (activeProject != null && conversationId != null) {
                        workspaceStore?.attachConversationToProject(activeProject.id, conversationId)
                    }
                    nextSequence = 2L
                } else {
                    val maxSeq = existingMessages.maxOfOrNull { it.sequence } ?: 0L
                    val userSeq = maxSeq + 1L
                    val addUserResult = chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = conversationId!!,
                        role = "user",
                        text = userTextToStore,
                        hasAttachment = attachment != null,
                        attachmentNote = attachment?.label?.take(120),
                        sequence = userSeq
                    )
                    if (addUserResult.isFailure) {
                        _generationState.value = GenerationState.Error(
                            addUserResult.exceptionOrNull()?.localizedMessage
                                ?: "Não foi possível salvar sua mensagem."
                        )
                        return@launch
                    }
                    nextSequence = userSeq + 1L
                }

                val streamResult = aiRepository.streamReply(
                    historyMessages = existingMessages,
                    userPrompt = userTextToStore,
                    attachmentBitmap = attachment?.bitmap,
                    attachmentText = attachment?.extractedText,
                    attachmentName = attachment?.label,
                    mode = mode,
                    customInstructions = customInstructions,
                    userDisplayName = displayName,
                    voiceFriendly = voiceMode,
                    deepSearch = tool == ActiveChatTool.DEEP_RESEARCH,
                    thinkMode = mode.isThinkModel,
                    activeTool = tool,
                    reasoningEffort = effort,
                    extraReferenceBitmaps = refBitmaps,
                    attachmentInlineMedia = inlineMedia,
                    projectInstructions = projectInstructions,
                    memoryContext = memoryContext,
                    recentHistoryDigest = recentHistoryDigest,
                    activeAssistantDirective = assistantDirective,
                    visualAnswersRich = _localSettings.value.visualAnswersMode == VisualAnswersMode.RICH,
                    temporaryChat = isTemp,
                    enableFollowUpSuggestions = _localSettings.value.composerPredictionsEnabled && !voiceMode,
                    onUpdate = { update ->
                        val activity = LiveAiActivity(
                            work = update.work,
                            thoughtText = update.thoughtSummary,
                            searchQueries = update.searchQueries,
                            webSources = update.webSources,
                            activeCommands = update.activeCommands.ifEmpty { listOf(mode.label) },
                            isSearching = update.isSearching,
                            thinkingDurationSeconds = update.thinkingDurationSeconds,
                            mediaOutputs = update.mediaOutputs,
                            liveBrowserUrl = update.liveBrowserUrl,
                            canvasDrafts = update.canvasDrafts,
                            modelBadge = update.modelBadge
                        )
                        val trimmedAccum = update.accumulatedText.trimStart()
                        val isDirectivePrefix = trimmedAccum.startsWith("[GERAR_IMAGEM", ignoreCase = true) ||
                            "[GERAR_IMAGEM:".startsWith(trimmedAccum, ignoreCase = true)
                        if (update.accumulatedText.isBlank() || isDirectivePrefix) {
                            _generationState.value = GenerationState.Thinking(activity)
                        } else {
                            _generationState.value = GenerationState.Streaming(
                                partialText = update.accumulatedText,
                                activity = activity
                            )
                            if (voiceMode) {
                                _liveVoiceLastReply.value = update.accumulatedText
                            }
                        }
                    }
                )

                val fullReply = streamResult.fullText
                val delegatedImagePrompt = if (!voiceMode && !aiRepository.usesSharedServer) {
                    aiRepository.extractImageGenerationDirective(fullReply)
                } else {
                    null
                }
                if (delegatedImagePrompt != null && streamResult.mediaOutputs.isEmpty()) {
                    runImageGenerationForExistingConversation(
                        conversationId = conversationId,
                        userRequest = userTextToStore,
                        preRefinedPrompt = delegatedImagePrompt,
                        inputBitmap = attachment?.bitmap ?: refBitmaps.firstOrNull(),
                        nextSequence = nextSequence,
                        isNewConversation = isNewConversation
                    )
                    return@launch
                }

                if (fullReply.isBlank() && streamResult.mediaOutputs.isEmpty()) {
                    _generationState.value = GenerationState.Error(
                        "O Mimo retornou uma resposta vazia. Tente novamente."
                    )
                    return@launch
                }

                // Persist side-effects returned by Cloud Suite tools (Memory, Canvas, Space Images, Scheduled Tasks)
                if (!isTemp && workspaceStore != null) {
                    streamResult.savedMemories.forEach { mem ->
                        workspaceStore.addMemory(
                            fact = mem.fact,
                            category = mem.category,
                            projectId = if (activeProject?.projectOnlyMemory == true) activeProject.id else null,
                            source = "auto"
                        )
                    }
                    streamResult.canvasDrafts.forEach { draft ->
                        workspaceStore.upsertCanvasItem(
                            SpaceCanvasItem(
                                title = draft.title,
                                kind = draft.kind,
                                content = draft.content,
                                language = draft.language,
                                conversationId = conversationId
                            )
                        )
                    }
                    streamResult.mediaOutputs.forEach { media ->
                        workspaceStore.saveSpaceImage(media.bitmap, media.title, media.sourceLabel)
                    }
                    streamResult.scheduledTasks.forEach { taskDraft ->
                        val created = workspaceStore.upsertTask(
                            MimoScheduledTask(
                                title = taskDraft.title,
                                prompt = taskDraft.prompt,
                                intervalMinutes = taskDraft.intervalMinutes
                            )
                        )
                        appContext?.let { ctx -> MimoTaskScheduler.schedule(ctx, currentUserId, created) }
                    }
                }

                val completedActivity = LiveAiActivity(
                    work = streamResult.work,
                    thoughtText = streamResult.thoughtSummary,
                    searchQueries = streamResult.searchQueries,
                    webSources = streamResult.webSources,
                    activeCommands = streamResult.activeCommands.ifEmpty { listOf(mode.label) },
                    isSearching = false,
                    thinkingDurationSeconds = streamResult.thinkingDurationSeconds,
                    mediaOutputs = streamResult.mediaOutputs,
                    liveBrowserUrl = streamResult.liveBrowserUrl,
                    canvasDrafts = streamResult.canvasDrafts,
                    followUpSuggestions = streamResult.followUpSuggestions,
                    modelBadge = streamResult.modelBadge
                )

                val effectiveReplyText = fullReply.ifBlank { "Concluído! Veja os resultados gerados abaixo." }
                if (isTemp) {
                    val tempReplyId = "temp_m_${UUID.randomUUID()}"
                    _tempMessages.value = _tempMessages.value + ChatMessage(
                        id = tempReplyId,
                        userId = currentUserId,
                        conversationId = "temp",
                        role = "model",
                        text = effectiveReplyText,
                        sequence = nextSequence
                    )
                    _messageActivities.value = _messageActivities.value + (tempReplyId to completedActivity)
                } else {
                    val generatedTitle = if (isNewConversation) {
                        aiRepository.generateConversationTitle(userTextToStore)
                    } else {
                        null
                    }
                    val saveReplyResult = chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = conversationId!!,
                        role = "model",
                        text = effectiveReplyText,
                        hasAttachment = false,
                        attachmentNote = null,
                        sequence = nextSequence,
                        updatedTitle = generatedTitle
                    )
                    saveReplyResult.onSuccess { savedMsgId ->
                        _messageActivities.value = _messageActivities.value + (savedMsgId to completedActivity)
                        if (!voiceMode && streamResult.webSources.isNotEmpty()) {
                            enrichMessageWithReferencePhotos(
                                messageId = savedMsgId,
                                sources = streamResult.webSources,
                                fallbackCaption = streamResult.searchQueries.firstOrNull().orEmpty().ifBlank { userTextToStore }
                            )
                        }
                    }
                    if (saveReplyResult.isFailure) {
                        _snackbarMessage.value = "Resposta recebida, mas houve erro ao sincronizar."
                    }
                }

                _followUpSuggestions.value = streamResult.followUpSuggestions
                if (_activeTool.value == ActiveChatTool.DEEP_RESEARCH) {
                    _activeTool.value = ActiveChatTool.NONE
                }
                _generationState.value = GenerationState.Idle
                if (voiceMode) {
                    _liveVoiceLastReply.value = effectiveReplyText
                    onVoiceReplyReady?.invoke(effectiveReplyText)
                } else if (_localSettings.value.autoSpeakReplies) {
                    onReplyCompleted?.invoke(effectiveReplyText)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Streaming reply timed out", e)
                _generationState.value = GenerationState.Error(
                    MODEL_UNAVAILABLE
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                _generationState.value = GenerationState.Error(
                    e.localizedMessage ?: "Falha ao gerar resposta do Mimo."
                )
            }
        }
    }

    fun regenerateLastResponse() {
        val convId = _activeConversationId.value ?: return
        val messages = (messagesState.value as? DataUiState.Success)?.data ?: return
        if (messages.size < 2) return
        val lastModelMsg = messages.lastOrNull { it.role == "model" } ?: return
        val priorMessages = messages.takeWhile { it.id != lastModelMsg.id }
        val lastUserMsg = priorMessages.lastOrNull { it.role == "user" } ?: return
        val historyBeforeUser = priorMessages.dropLast(1)

        val mode = _selectedMode.value
        val profile = userProfile.value
        val displayName = profile?.displayName ?: fallbackName
        val customInstructions = buildEffectiveInstructions(profile?.customInstructions.orEmpty())

        activeGenerationJob = viewModelScope.launch {
            _generationState.value = GenerationState.Thinking(
                LiveAiActivity(activeCommands = listOf(mode.label))
            )
            try {
                val streamResult = aiRepository.streamReply(
                    historyMessages = historyBeforeUser,
                    userPrompt = lastUserMsg.text,
                    attachmentBitmap = null,
                    mode = mode,
                    customInstructions = customInstructions,
                    userDisplayName = displayName,
                    deepSearch = false,
                    thinkMode = mode.isThinkModel,
                    onUpdate = { update ->
                        val activity = LiveAiActivity(
                            work = update.work,
                            thoughtText = update.thoughtSummary,
                            searchQueries = update.searchQueries,
                            webSources = update.webSources,
                            activeCommands = update.activeCommands.ifEmpty { listOf(mode.label) },
                            isSearching = update.isSearching,
                            thinkingDurationSeconds = update.thinkingDurationSeconds
                        )
                        if (update.accumulatedText.isBlank()) {
                            _generationState.value = GenerationState.Thinking(activity)
                        } else {
                            _generationState.value = GenerationState.Streaming(
                                partialText = update.accumulatedText,
                                activity = activity
                            )
                        }
                    }
                )
                val regenerated = streamResult.fullText
                if (regenerated.isNotBlank()) {
                    chatRepository.updateMessageText(
                        userId = currentUserId,
                        conversationId = convId,
                        messageId = lastModelMsg.id,
                        newText = regenerated
                    )
                    _messageActivities.value = _messageActivities.value + (
                        lastModelMsg.id to LiveAiActivity(
                            work = streamResult.work,
                            thoughtText = streamResult.thoughtSummary,
                            searchQueries = streamResult.searchQueries,
                            webSources = streamResult.webSources,
                            activeCommands = streamResult.activeCommands.ifEmpty { listOf(mode.label) },
                            isSearching = false,
                            thinkingDurationSeconds = streamResult.thinkingDurationSeconds
                        )
                    )
                    if (streamResult.webSources.isNotEmpty()) {
                        enrichMessageWithReferencePhotos(
                            messageId = lastModelMsg.id,
                            sources = streamResult.webSources,
                            fallbackCaption = streamResult.searchQueries.firstOrNull().orEmpty().ifBlank { lastUserMsg.text }
                        )
                    }
                    _generationState.value = GenerationState.Idle
                } else {
                    _generationState.value = GenerationState.Error("Resposta vazia ao regenerar.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Regenerate timed out", e)
                _generationState.value = GenerationState.Error(MODEL_UNAVAILABLE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                _generationState.value = GenerationState.Error(
                    e.localizedMessage ?: "Erro ao regenerar resposta."
                )
            }
        }
    }

    private fun buildEffectiveInstructions(savedCustomInstructions: String): String {
        val style = _localSettings.value.responseStyle
        val trimmed = savedCustomInstructions.trim()
        return when (style) {
            ResponseStyle.DEFAULT -> trimmed
            ResponseStyle.CUSTOM -> trimmed
            else -> listOf(style.promptDirective, trimmed).filter { it.isNotBlank() }.joinToString("\n")
        }
    }

    fun editAndResendUserMessage(message: ChatMessage, editedText: String) {
        val cleaned = editedText.trim()
        if (cleaned.isEmpty()) return
        val convId = _activeConversationId.value ?: return
        val messages = (messagesState.value as? DataUiState.Success)?.data ?: return
        val msgIndex = messages.indexOfFirst { it.id == message.id }
        if (msgIndex < 0) return

        stopGeneration()
        val historyBefore = messages.take(msgIndex)
        val followingModelMsg = messages.getOrNull(msgIndex + 1)?.takeIf { it.role == "model" }
        val mode = _selectedMode.value
        val profile = userProfile.value
        val displayName = profile?.displayName ?: fallbackName
        val customInstructions = buildEffectiveInstructions(profile?.customInstructions.orEmpty())

        activeGenerationJob = viewModelScope.launch {
            _generationState.value = GenerationState.Thinking(
                LiveAiActivity(activeCommands = listOf(mode.label))
            )
            try {
                aiRepository.checkAccess(mode)
                val updateRes = chatRepository.updateMessageText(
                    userId = currentUserId,
                    conversationId = convId,
                    messageId = message.id,
                    newText = cleaned
                )
                if (updateRes.isFailure) {
                    _generationState.value = GenerationState.Error("Não foi possível editar sua mensagem.")
                    return@launch
                }

                val streamResult = aiRepository.streamReply(
                    historyMessages = historyBefore,
                    userPrompt = cleaned,
                    attachmentBitmap = null,
                    mode = mode,
                    customInstructions = customInstructions,
                    userDisplayName = displayName,
                    deepSearch = false,
                    thinkMode = mode.isThinkModel,
                    onUpdate = { update ->
                        val activity = LiveAiActivity(
                            work = update.work,
                            thoughtText = update.thoughtSummary,
                            searchQueries = update.searchQueries,
                            webSources = update.webSources,
                            activeCommands = update.activeCommands.ifEmpty { listOf(mode.label) },
                            isSearching = update.isSearching,
                            thinkingDurationSeconds = update.thinkingDurationSeconds
                        )
                        if (update.accumulatedText.isBlank()) {
                            _generationState.value = GenerationState.Thinking(activity)
                        } else {
                            _generationState.value = GenerationState.Streaming(
                                partialText = update.accumulatedText,
                                activity = activity
                            )
                        }
                    }
                )

                val reply = streamResult.fullText
                if (reply.isBlank()) {
                    _generationState.value = GenerationState.Error("Resposta vazia ao reenviar.")
                    return@launch
                }

                val savedReplyId: String? = if (followingModelMsg != null) {
                    chatRepository.updateMessageText(
                        userId = currentUserId,
                        conversationId = convId,
                        messageId = followingModelMsg.id,
                        newText = reply
                    )
                    followingModelMsg.id
                } else {
                    val nextSeq = (messages.maxOfOrNull { it.sequence } ?: 0L) + 1L
                    chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = convId,
                        role = "model",
                        text = reply,
                        hasAttachment = false,
                        attachmentNote = null,
                        sequence = nextSeq,
                        updatedTitle = null
                    ).getOrNull()
                }

                if (savedReplyId != null) {
                    _messageActivities.value = _messageActivities.value + (
                        savedReplyId to LiveAiActivity(
                            work = streamResult.work,
                            thoughtText = streamResult.thoughtSummary,
                            searchQueries = streamResult.searchQueries,
                            webSources = streamResult.webSources,
                            activeCommands = streamResult.activeCommands.ifEmpty { listOf(mode.label) },
                            isSearching = false,
                            thinkingDurationSeconds = streamResult.thinkingDurationSeconds
                        )
                    )
                    if (streamResult.webSources.isNotEmpty()) {
                        enrichMessageWithReferencePhotos(
                            messageId = savedReplyId,
                            sources = streamResult.webSources,
                            fallbackCaption = streamResult.searchQueries.firstOrNull().orEmpty().ifBlank { cleaned }
                        )
                    }
                }
                _generationState.value = GenerationState.Idle
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Edit & resend timed out", e)
                _generationState.value = GenerationState.Error(MODEL_UNAVAILABLE)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Edit & resend failed", e)
                _generationState.value = GenerationState.Error(
                    e.localizedMessage ?: "Erro ao reenviar mensagem."
                )
            }
        }
    }

    fun resendUserMessage(message: ChatMessage) {
        editAndResendUserMessage(message = message, editedText = message.text)
    }

    private fun generateAiImage(userRequest: String, inputBitmap: Bitmap? = null) {
        val cleanedRequest = userRequest.trim()
        if (cleanedRequest.isBlank()) return
        val existingMessages = (messagesState.value as? DataUiState.Success)?.data ?: emptyList()
        val mode = _selectedMode.value

        activeGenerationJob = viewModelScope.launch {
            _generationState.value = GenerationState.GeneratingImage(
                prompt = cleanedRequest,
                stageLabel = "Preparando seu pedido de imagem…"
            )
            try {
                aiRepository.checkAccess(mode, image = true)
                var conversationId = _activeConversationId.value
                var nextSequence: Long
                val isNewConversation = conversationId.isNullOrBlank()

                if (isNewConversation) {
                    val tempTitle = cleanedRequest.replace('\n', ' ').take(48)
                    val createResult = chatRepository.createConversationWithFirstMessage(
                        userId = currentUserId,
                        title = tempTitle,
                        assistantMode = mode,
                        firstUserText = cleanedRequest,
                        hasAttachment = inputBitmap != null,
                        attachmentNote = if (inputBitmap != null) "Imagem de referência" else null
                    )
                    conversationId = createResult.getOrNull()
                    if (conversationId != null) {
                        _activeConversationId.value = conversationId
                    }
                    nextSequence = 2L
                } else {
                    val maxSeq = existingMessages.maxOfOrNull { it.sequence } ?: 0L
                    val userSeq = maxSeq + 1L
                    chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = conversationId!!,
                        role = "user",
                        text = cleanedRequest,
                        hasAttachment = inputBitmap != null,
                        attachmentNote = if (inputBitmap != null) "Imagem de referência" else null,
                        sequence = userSeq
                    )
                    nextSequence = userSeq + 1L
                }

                runImageGenerationForExistingConversation(
                    conversationId = conversationId,
                    userRequest = cleanedRequest,
                    preRefinedPrompt = null,
                    inputBitmap = inputBitmap,
                    nextSequence = nextSequence,
                    isNewConversation = isNewConversation
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Image generation timed out", e)
                _generationState.value = GenerationState.Error(
                    MODEL_UNAVAILABLE
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _generationState.value = GenerationState.Error(
                    e.localizedMessage ?: "Não foi possível gerar a imagem."
                )
            }
        }
    }

    private suspend fun runImageGenerationForExistingConversation(
        conversationId: String?,
        userRequest: String,
        preRefinedPrompt: String?,
        inputBitmap: Bitmap?,
        nextSequence: Long,
        isNewConversation: Boolean
    ) {
        val refinedPrompt = preRefinedPrompt?.takeIf { it.isNotBlank() }
            ?: aiRepository.refineImagePrompt(userRequest)

        _generationState.value = GenerationState.GeneratingImage(
            prompt = userRequest,
            stageLabel = "Gerando imagem…",
            refinedPrompt = refinedPrompt
        )

        val bitmap: Bitmap = aiRepository.generateImage(
            prompt = refinedPrompt,
            inputBitmap = inputBitmap
        )
        val item = GeneratedImageItem(
            id = UUID.randomUUID().toString(),
            prompt = userRequest,
            bitmap = bitmap
        )
        _generatedImages.value = _generatedImages.value + item

        if (!conversationId.isNullOrBlank()) {
            val generatedTitle = if (isNewConversation) {
                aiRepository.generateConversationTitle(userRequest)
            } else {
                null
            }
            val replyText = "Aqui está a imagem gerada para **\"$userRequest\"**. Toque em **Baixar imagem** abaixo para salvar no seu aparelho."
            val saveReplyResult = chatRepository.addMessageAndUpdateConversation(
                userId = currentUserId,
                conversationId = conversationId,
                role = "model",
                text = replyText,
                hasAttachment = false,
                attachmentNote = null,
                sequence = nextSequence,
                updatedTitle = generatedTitle
            )
            saveReplyResult.onSuccess { savedMsgId ->
                _messageActivities.value = _messageActivities.value + (
                    savedMsgId to LiveAiActivity(
                        thoughtText = "Prompt enviado ao gerador: $refinedPrompt",
                        searchQueries = emptyList(),
                        activeCommands = listOf("gerador_de_imagem"),
                        isSearching = false
                    )
                )
            }
        }

        _generationState.value = GenerationState.Idle
        _imageGenMode.value = false
    }

    fun renameConversation(conversationId: String, newTitle: String) {
        viewModelScope.launch {
            val result = chatRepository.renameConversation(currentUserId, conversationId, newTitle)
            if (result.isFailure) {
                _snackbarMessage.value = "Erro ao renomear conversa."
            }
        }
    }

    fun togglePinConversation(conversation: Conversation) {
        viewModelScope.launch {
            val result = chatRepository.togglePinConversation(
                userId = currentUserId,
                conversationId = conversation.id,
                pinned = !conversation.pinned
            )
            if (result.isFailure) {
                _snackbarMessage.value = "Erro ao fixar conversa."
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            if (_activeConversationId.value == conversationId) {
                startNewChat()
            }
            val result = chatRepository.deleteConversation(currentUserId, conversationId)
            _snackbarMessage.value = if (result.isSuccess) {
                "Conversa removida."
            } else {
                "Erro ao remover conversa."
            }
        }
    }

    private fun enrichMessageWithReferencePhotos(
        messageId: String,
        sources: List<WebSearchSource>,
        fallbackCaption: String
    ) {
        viewModelScope.launch {
            val photos = runCatching {
                aiRepository.fetchReferencePhotosFromSources(
                    sources = sources,
                    fallbackCaption = fallbackCaption
                )
            }.getOrDefault(emptyList())
            if (photos.isEmpty()) return@launch
            val existing = _messageActivities.value[messageId] ?: return@launch
            _messageActivities.value = _messageActivities.value + (
                messageId to existing.copy(referencePhotos = photos)
            )
        }
    }

    fun clearAllConversations() {
        val currentList = (conversationsState.value as? DataUiState.Success)?.data ?: return
        if (currentList.isEmpty()) {
            _snackbarMessage.value = "Nenhuma conversa para limpar."
            return
        }
        viewModelScope.launch {
            stopGeneration()
            _activeConversationId.value = null
            _generatedImages.value = emptyList()
            var failures = 0
            currentList.forEach { conv ->
                val result = chatRepository.deleteConversation(currentUserId, conv.id)
                if (result.isFailure) failures++
            }
            _snackbarMessage.value = if (failures == 0) {
                "Histórico de conversas limpo."
            } else {
                "Algumas conversas não puderam ser removidas ($failures)."
            }
        }
    }

    // ---- CLOUD SUITE, MEMORY, PROJECTS, SPACE/CANVAS, CODEX, TASKS, PLUGINS, VAULT, BRANCH & EXPORT ----

    fun loadCloudConfig(): CloudSuiteConfig = aiRepository.loadCloudConfig()
    fun saveCloudConfig(config: CloudSuiteConfig) {
        aiRepository.saveCloudConfig(config)
        _snackbarMessage.value = "Configurações Cloud & APIs atualizadas."
    }

    fun addMemory(fact: String, category: String = "preferencia") {
        workspaceStore?.addMemory(fact = fact, category = category, source = "manual")
        _snackbarMessage.value = "Memória salva."
    }

    fun deleteMemory(id: String) {
        workspaceStore?.deleteMemory(id)
    }

    fun clearMemories() {
        workspaceStore?.clearMemories()
        _snackbarMessage.value = "Memórias limpas."
    }

    fun upsertProject(project: MimoProject) {
        workspaceStore?.upsertProject(project)
        _snackbarMessage.value = "Projeto '${project.name}' salvo."
    }

    fun deleteProject(projectId: String) {
        if (_activeProjectId.value == projectId) _activeProjectId.value = null
        workspaceStore?.deleteProject(projectId)
    }

    fun openCanvasItem(item: SpaceCanvasItem) {
        _activeCanvasItem.value = item
    }

    fun closeCanvas() {
        _activeCanvasItem.value = null
    }

    fun createBlankCanvas(title: String, kind: String) {
        val defaultContent = if (kind == "site") {
            """
            <!DOCTYPE html>
            <html lang="pt-BR">
            <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{margin:0;padding:24px;background:#0e1015;color:#f2f4f8;font-family:sans-serif;}h1{color:#47e5b0;}</style>
            </head><body><h1>$title</h1><p>Edite este site com o Mimo Canvas ou peça melhorias abaixo.</p></body></html>
            """.trimIndent()
        } else {
            "# $title\n\nComece a escrever ou peça para o Mimo expandir este documento."
        }
        val item = SpaceCanvasItem(
            title = title,
            kind = kind,
            content = defaultContent,
            language = if (kind == "site") "html" else "markdown",
            conversationId = _activeConversationId.value
        )
        val saved = workspaceStore?.upsertCanvasItem(item) ?: item
        _activeCanvasItem.value = saved
    }

    fun openTextInCanvas(title: String, text: String) {
        val isHtml = text.contains("<!DOCTYPE html", ignoreCase = true) || text.contains("<html", ignoreCase = true)
        val item = SpaceCanvasItem(
            title = title.take(48).ifBlank { "Canvas do Mimo" },
            kind = if (isHtml) "site" else "document",
            content = text,
            language = if (isHtml) "html" else "markdown",
            conversationId = _activeConversationId.value
        )
        val saved = workspaceStore?.upsertCanvasItem(item) ?: item
        _activeCanvasItem.value = saved
    }

    fun saveCanvasItem(item: SpaceCanvasItem) {
        val saved = workspaceStore?.upsertCanvasItem(item) ?: item
        _activeCanvasItem.value = saved
    }

    fun deleteCanvasItem(id: String) {
        if (_activeCanvasItem.value?.id == id) _activeCanvasItem.value = null
        workspaceStore?.deleteCanvasItem(id)
    }

    suspend fun transformCanvasWithAi(currentContent: String, instruction: String): String {
        val result = aiRepository.streamReply(
            historyMessages = emptyList(),
            userPrompt = "Instrução: $instruction\n\nConteúdo atual do Canvas:\n$currentContent",
            attachmentBitmap = null,
            mode = AssistantMode.GENERAL,
            customInstructions = "Retorne diretamente o conteúdo atualizado do Canvas sem preâmbulos extras.",
            userDisplayName = fallbackName,
            visualAnswersRich = false,
            temporaryChat = true,
            enableFollowUpSuggestions = false,
            onUpdate = {}
        )
        return result.fullText.trim()
    }

    fun saveReferenceImage(handle: String, label: String, bitmap: Bitmap) {
        val saved = workspaceStore?.saveReferenceImage(handle, label, bitmap)
        if (saved != null) {
            _snackbarMessage.value = "Referência @${saved.handle} salva! Mencione @${saved.handle} no chat."
        }
    }

    fun deleteReferenceImage(id: String) {
        workspaceStore?.deleteReferenceImage(id)
    }

    fun openLiveBrowserUrl(url: String) {
        _liveBrowserViewUrl.value = url
    }

    fun closeLiveBrowser() {
        _liveBrowserViewUrl.value = null
    }

    fun launchCloudBrowserSession() {
        viewModelScope.launch {
            val config = aiRepository.loadCloudConfig()
            if (config.browserbaseKey.isBlank()) {
                _snackbarMessage.value = "Configure a chave Browserbase em Configurações → Cloud & APIs."
                return@launch
            }
            _snackbarMessage.value = "Iniciando navegador Chromium em nuvem (Browserbase)..."
            runCatching {
                aiRepository.orchestrator.browserbaseClient.createLiveSession(config.browserbaseKey)
            }.onSuccess { session ->
                if (session.liveViewUrl.isNotBlank()) {
                    _liveBrowserViewUrl.value = session.liveViewUrl
                } else {
                    _snackbarMessage.value = "Sessão Browserbase criada (${session.id}), mas sem URL Live View."
                }
            }.onFailure { err ->
                _snackbarMessage.value = "Falha Browserbase: ${err.localizedMessage}"
            }
        }
    }

    suspend fun runCloudSandboxDirect(
        provider: String,
        mode: String,
        language: String,
        code: String
    ): SandboxExecutionResult {
        val config = aiRepository.loadCloudConfig()
        return if (provider == "daytona") {
            require(config.daytonaKey.isNotBlank()) { "Configure a chave Daytona em Configurações → Cloud & APIs." }
            val sbx = aiRepository.orchestrator.currentDaytonaSandbox()
                ?: aiRepository.orchestrator.daytonaClient.createSandbox(config.daytonaKey, language)
            if (mode == "shell") {
                aiRepository.orchestrator.daytonaClient.executeCommand(config.daytonaKey, sbx.id, code)
            } else {
                aiRepository.orchestrator.daytonaClient.runCode(config.daytonaKey, sbx.id, code, language)
            }
        } else {
            require(config.e2bKey.isNotBlank()) { "Configure a chave E2B em Configurações → Cloud & APIs." }
            val (_, res) = aiRepository.orchestrator.e2bClient.runCodeOneShot(
                apiKey = config.e2bKey,
                code = code,
                language = language,
                keepAliveSandbox = aiRepository.orchestrator.currentE2bSandbox()
            )
            res.charts.forEach { ch ->
                workspaceStore?.saveSpaceImage(ch.bitmap, ch.title, "E2B Codex Cloud")
            }
            res
        }
    }

    fun upsertScheduledTask(task: MimoScheduledTask) {
        val saved = workspaceStore?.upsertTask(task) ?: task
        appContext?.let { ctx -> MimoTaskScheduler.schedule(ctx, currentUserId, saved) }
        _snackbarMessage.value = "Tarefa '${saved.title}' agendada no Mimo Dot."
    }

    fun toggleScheduledTask(taskId: String, enabled: Boolean) {
        workspaceStore?.toggleTaskEnabled(taskId, enabled)
        val task = workspaceSnapshot.value.scheduledTasks.firstOrNull { it.id == taskId }
        if (task != null && appContext != null) {
            MimoTaskScheduler.schedule(appContext, currentUserId, task.copy(enabled = enabled))
        }
    }

    fun deleteScheduledTask(taskId: String) {
        workspaceStore?.deleteTask(taskId)
        appContext?.let { ctx -> MimoTaskScheduler.cancel(ctx, taskId) }
    }

    fun runScheduledTaskNow(task: MimoScheduledTask) {
        viewModelScope.launch {
            _snackbarMessage.value = "Executando '${task.title}' no Mimo Dot..."
            runCatching {
                val res = aiRepository.streamReply(
                    historyMessages = emptyList(),
                    userPrompt = task.prompt,
                    attachmentBitmap = null,
                    mode = AssistantMode.CONCISE,
                    customInstructions = "Execute esta tarefa agendada do Mimo Dot de forma objetiva e atualizada.",
                    userDisplayName = fallbackName,
                    visualAnswersRich = false,
                    temporaryChat = false,
                    enableFollowUpSuggestions = false,
                    onUpdate = {}
                )
                workspaceStore?.recordTaskRun(task.id, task.title, res.fullText.ifBlank { "Concluído." }, "ok")
                _snackbarMessage.value = "Mimo Dot concluiu '${task.title}'."
            }.onFailure { err ->
                workspaceStore?.recordTaskRun(task.id, task.title, "Erro: ${err.localizedMessage}", "erro")
                _snackbarMessage.value = "Falha na tarefa: ${err.localizedMessage}"
            }
        }
    }

    fun upsertPlugin(plugin: MimoPluginItem) {
        workspaceStore?.upsertPlugin(plugin)
        _snackbarMessage.value = "Assistente @${plugin.handle} salvo."
    }

    fun togglePlugin(pluginId: String, enabled: Boolean) {
        workspaceStore?.togglePlugin(pluginId, enabled)
    }

    fun deletePlugin(pluginId: String) {
        workspaceStore?.deletePlugin(pluginId)
    }

    fun toggleArchiveConversation(conversationId: String) {
        workspaceStore?.toggleArchiveChat(conversationId)
        val isNowArchived = conversationId in workspaceSnapshot.value.chatOrg.archivedIds
        _snackbarMessage.value = if (isNowArchived) "Chat arquivado (veja no Hub → Arquivados)." else "Chat restaurado."
    }

    fun toggleLockConversation(conversationId: String) {
        workspaceStore?.toggleLockChat(conversationId)
        val isNowLocked = conversationId in workspaceSnapshot.value.chatOrg.lockedIds
        _snackbarMessage.value = if (isNowLocked) "Chat bloqueado no Cofre." else "Chat desbloqueado."
    }

    fun setVaultPin(pin: String) {
        workspaceStore?.setLockPin(pin)
        _snackbarMessage.value = if (pin.isBlank()) "PIN do cofre removido." else "PIN do cofre atualizado."
    }

    fun verifyVaultPin(pin: String): Boolean = workspaceStore?.verifyLockPin(pin) ?: true
    fun hasVaultPin(): Boolean = workspaceStore?.hasLockPin() ?: false

    fun branchConversationFrom(messageId: String) {
        val currentMessages = (messagesState.value as? DataUiState.Success)?.data ?: return
        val idx = currentMessages.indexOfFirst { it.id == messageId }
        if (idx < 0) return
        val slice = currentMessages.take(idx + 1)
        if (slice.isEmpty()) return

        viewModelScope.launch {
            val firstUser = slice.firstOrNull { it.role == "user" } ?: slice.first()
            val title = "Ramificação · ${firstUser.text.take(32)}"
            val createdId = chatRepository.createConversationWithFirstMessage(
                userId = currentUserId,
                title = title,
                assistantMode = _selectedMode.value,
                firstUserText = slice.first().text,
                hasAttachment = slice.first().hasAttachment,
                attachmentNote = slice.first().attachmentNote
            ).getOrNull() ?: run {
                _snackbarMessage.value = "Não foi possível ramificar o chat."
                return@launch
            }
            slice.drop(1).forEachIndexed { offset, msg ->
                chatRepository.addMessageAndUpdateConversation(
                    userId = currentUserId,
                    conversationId = createdId,
                    role = msg.role,
                    text = msg.text,
                    hasAttachment = msg.hasAttachment,
                    attachmentNote = msg.attachmentNote,
                    sequence = (offset + 2).toLong()
                )
            }
            _temporaryChatMode.value = false
            _activeConversationId.value = createdId
            _snackbarMessage.value = "Nova ramificação criada a partir desta mensagem."
        }
    }

    fun saveLiveVoiceTranscript(turns: List<Pair<String, String>>) {
        if (turns.isEmpty() || _temporaryChatMode.value) return
        viewModelScope.launch {
            val firstText = turns.first().second
            var convId = _activeConversationId.value
            val existing = (messagesState.value as? DataUiState.Success)?.data ?: emptyList()
            var nextSeq = (existing.maxOfOrNull { it.sequence } ?: 0L) + 1L
            if (convId.isNullOrBlank()) {
                convId = chatRepository.createConversationWithFirstMessage(
                    userId = currentUserId,
                    title = "Voz ao Vivo · ${firstText.take(28)}",
                    assistantMode = _selectedMode.value,
                    firstUserText = firstText,
                    hasAttachment = false,
                    attachmentNote = "Transcrição Voz ao Vivo"
                ).getOrNull() ?: return@launch
                _activeConversationId.value = convId
                nextSeq = 2L
                turns.drop(1).forEach { (role, text) ->
                    chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = convId,
                        role = role,
                        text = text,
                        hasAttachment = false,
                        attachmentNote = null,
                        sequence = nextSeq++
                    )
                }
            } else {
                turns.forEach { (role, text) ->
                    chatRepository.addMessageAndUpdateConversation(
                        userId = currentUserId,
                        conversationId = convId,
                        role = role,
                        text = text,
                        hasAttachment = false,
                        attachmentNote = null,
                        sequence = nextSeq++
                    )
                }
            }
            _snackbarMessage.value = "Transcrição da conversa ao vivo salva no chat."
        }
    }

    fun exportActiveConversationMarkdown(): Pair<String, String> {
        val msgs = (messagesState.value as? DataUiState.Success)?.data ?: emptyList()
        val convs = (conversationsState.value as? DataUiState.Success)?.data ?: emptyList()
        val activeTitle = convs.firstOrNull { it.id == _activeConversationId.value }?.title ?: "conversa_mimo"
        val md = workspaceStore?.formatConversationAsMarkdown(activeTitle, msgs)
            ?: msgs.joinToString("\n\n") { "${it.role}: ${it.text}" }
        val safe = activeTitle.lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "conversa_mimo" }
        return "$safe.md" to md
    }

    fun exportAllWorkspaceJson(): Pair<String, String> {
        val convs = (conversationsState.value as? DataUiState.Success)?.data ?: emptyList()
        val msgs = (messagesState.value as? DataUiState.Success)?.data ?: emptyList()
        val json = workspaceStore?.exportAllDataAsJson(convs, msgs) ?: "{}"
        return "mimo_backup_${System.currentTimeMillis()}.json" to json
    }
}
