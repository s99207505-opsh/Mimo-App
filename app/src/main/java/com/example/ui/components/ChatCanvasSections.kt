package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import com.example.data.model.GeneratedImageItem
import com.example.ui.theme.ErrorSoftRed
import com.example.ui.theme.LocalMimoPalette
import com.example.viewmodel.GenerationState
import com.example.viewmodel.LiveAiActivity

@Composable
fun MimoChatEmptyHero(
    firstName: String,
    activeMode: AssistantMode,
    modifier: Modifier = Modifier
) {
    val palette = LocalMimoPalette.current

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp)
    ) {
        MimoBrandLogo(
            size = 64.dp,
            modifier = Modifier.testTag("empty_hero_brand_logo")
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.greeting_prefix, firstName),
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
            color = palette.secondaryText
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.hero_obsidian_headline),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = 27.sp,
                lineHeight = 33.sp,
                letterSpacing = (-0.5).sp
            ),
            color = palette.primaryText,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
fun ChatMessageList(
    messages: List<ChatMessage>,
    generatedImages: List<GeneratedImageItem>,
    generationState: GenerationState,
    activeMode: AssistantMode,
    speakingMessageId: String?,
    messageActivities: Map<String, LiveAiActivity> = emptyMap(),
    listState: LazyListState,
    onToggleSpeak: (ChatMessage) -> Unit,
    onRegenerate: () -> Unit,
    onEditUserMessage: (ChatMessage, String) -> Unit = { _, _ -> },
    onResendUserMessage: (ChatMessage) -> Unit = {},
    onDownloadCode: (fileName: String, code: String) -> Unit = { _, _ -> },
    onDownloadImage: (GeneratedImageItem) -> Unit = {},
    onDismissError: () -> Unit,
    bottomContentPadding: Dp = 14.dp,
    modifier: Modifier = Modifier,
    followUpSuggestions: List<String> = emptyList(),
    onSelectFollowUp: (String) -> Unit = {},
    onOpenInCanvas: (title: String, content: String) -> Unit = { _, _ -> },
    onBranchFromMessage: (messageId: String) -> Unit = {},
    onOpenLiveBrowserUrl: (String) -> Unit = {},
    onDownloadBitmap: (android.graphics.Bitmap) -> Unit = {}
) {
    val palette = LocalMimoPalette.current
    val lastModelId = messages.lastOrNull { it.role == "model" }?.id
    val isBusy = generationState !is GenerationState.Idle

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 14.dp,
            bottom = bottomContentPadding
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp),
        modifier = modifier.fillMaxSize()
    ) {
        itemsIndexed(messages, key = { _, msg -> msg.id }) { _, message ->
            if (message.role == "user") {
                UserMessageBubble(
                    message = message,
                    actionsEnabled = !isBusy,
                    onEditConfirm = { edited -> onEditUserMessage(message, edited) },
                    onResend = { onResendUserMessage(message) }
                )
            } else {
                AssistantMessageRow(
                    text = message.text,
                    isStreaming = false,
                    isSpeakingThis = speakingMessageId == message.id,
                    showRegenerate = message.id == lastModelId && generationState is GenerationState.Idle,
                    activity = messageActivities[message.id],
                    isThinkModel = activeMode.isThinkModel,
                    onToggleSpeak = { onToggleSpeak(message) },
                    onRegenerate = onRegenerate,
                    onDownloadCode = onDownloadCode,
                    onOpenInCanvas = { title, content -> onOpenInCanvas(title, content) },
                    onBranchChat = { onBranchFromMessage(message.id) },
                    onOpenLiveBrowserUrl = onOpenLiveBrowserUrl,
                    onDownloadBitmap = onDownloadBitmap
                )
            }
        }

        itemsIndexed(generatedImages, key = { _, item -> "img_${item.id}" }) { _, item ->
            GeneratedImageResultCard(
                item = item,
                onDownloadImage = { onDownloadImage(item) }
            )
        }

        when (generationState) {
            is GenerationState.Thinking -> {
                item(key = "state_thinking") {
                    AgentWork(generationState.activity.work, true)
                    AiActivityThinkingCard(
                        activity = generationState.activity,
                        isActive = true,
                        isThinkModel = activeMode.isThinkModel,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            is GenerationState.Streaming -> {
                item(key = "state_streaming") {
                    AssistantMessageRow(
                        text = generationState.partialText,
                        isStreaming = true,
                        isSpeakingThis = false,
                        showRegenerate = false,
                        activity = generationState.activity,
                        isThinkModel = activeMode.isThinkModel,
                        onToggleSpeak = null,
                        onRegenerate = null,
                        onDownloadCode = onDownloadCode,
                        onOpenInCanvas = { title, content -> onOpenInCanvas(title, content) },
                        onBranchChat = null,
                        onOpenLiveBrowserUrl = onOpenLiveBrowserUrl,
                        onDownloadBitmap = onDownloadBitmap
                    )
                }
            }

            is GenerationState.GeneratingImage -> {
                item(key = "state_generating_image") {
                    GeneratingImageMatrixCard(state = generationState)
                }
            }

            is GenerationState.Error -> {
                item(key = "state_error") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ErrorSoftRed.copy(alpha = 0.16f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = ErrorSoftRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = generationState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissError) {
                                Text("OK", color = palette.primaryText)
                            }
                        }
                    }
                }
            }

            is GenerationState.Idle -> {
                if (followUpSuggestions.isNotEmpty() && messages.isNotEmpty()) {
                    item(key = "composer_followup_predictions") {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("composer_predictions_row")
                        ) {
                            Text(
                                text = "Sugestões de continuação",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryText
                            )
                            followUpSuggestions.take(3).forEachIndexed { idx, suggestion ->
                                Surface(
                                    onClick = { onSelectFollowUp(suggestion) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF191B20),
                                    modifier = Modifier.testTag("followup_chip_$idx")
                                ) {
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                        color = palette.primaryText,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserMessageBubble(
    message: ChatMessage,
    actionsEnabled: Boolean = true,
    onEditConfirm: (String) -> Unit = {},
    onResend: () -> Unit = {}
) {
    val palette = LocalMimoPalette.current
    val haptic = LocalHapticFeedback.current
    var showActions by remember(message.id) { mutableStateOf(false) }
    var isEditing by remember(message.id) { mutableStateOf(false) }
    var editDraft by remember(message.id, message.text) { mutableStateOf(message.text) }

    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (message.hasAttachment) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = palette.cardSurface,
                modifier = Modifier.padding(bottom = 6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AttachFile,
                        contentDescription = null,
                        tint = palette.secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = message.attachmentNote ?: "Anexo enviado",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.primaryText
                    )
                }
            }
        }

        if (isEditing) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF1F2127),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    BasicTextField(
                        value = editDraft,
                        onValueChange = { editDraft = it },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = palette.primaryText
                        ),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("user_msg_edit_input")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = {
                                isEditing = false
                                showActions = false
                                editDraft = message.text
                            },
                            shape = RoundedCornerShape(50)
                        ) {
                            Text("Cancelar", color = palette.secondaryText)
                        }
                        Surface(
                            onClick = {
                                val trimmed = editDraft.trim()
                                if (trimmed.isNotEmpty()) {
                                    isEditing = false
                                    showActions = false
                                    onEditConfirm(trimmed)
                                }
                            },
                            shape = RoundedCornerShape(50),
                            color = Color.White,
                            modifier = Modifier.testTag("user_msg_edit_confirm")
                        ) {
                            Text(
                                text = "Enviar",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.Black,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }
        } else {
            val bubbleShape = RoundedCornerShape(
                topStart = 22.dp,
                topEnd = 22.dp,
                bottomStart = 22.dp,
                bottomEnd = 6.dp
            )
            Surface(
                shape = bubbleShape,
                color = Color(0xFF1F2127),
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = {
                            if (showActions) showActions = false
                        },
                        onLongClick = {
                            if (actionsEnabled) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showActions = !showActions
                            }
                        }
                    )
                    .testTag("user_message_bubble")
            ) {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.primaryText,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }

            // Backgroundless ("sem fundo") Editar & Tentar novamente buttons revealed on long press
            AnimatedVisibility(
                visible = showActions && actionsEnabled,
                enter = fadeIn() + expandVertically(expandFrom = Alignment.Top),
                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .padding(top = 2.dp, end = 4.dp)
                        .testTag("user_message_actions_row")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                editDraft = message.text
                                isEditing = true
                                showActions = false
                            }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("user_msg_edit_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "Editar mensagem",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Editar",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.secondaryText
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                showActions = false
                                onResend()
                            }
                            .padding(horizontal = 6.dp, vertical = 8.dp)
                            .testTag("user_msg_resend_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Tentar novamente",
                            tint = palette.secondaryText,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tentar novamente",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = palette.secondaryText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AssistantMessageRow(
    text: String,
    isStreaming: Boolean,
    isSpeakingThis: Boolean,
    showRegenerate: Boolean,
    activity: LiveAiActivity?,
    isThinkModel: Boolean,
    onToggleSpeak: (() -> Unit)?,
    onRegenerate: (() -> Unit)?,
    onDownloadCode: (fileName: String, code: String) -> Unit,
    onOpenInCanvas: (title: String, content: String) -> Unit = { _, _ -> },
    onBranchChat: (() -> Unit)? = null,
    onOpenLiveBrowserUrl: (String) -> Unit = {},
    onDownloadBitmap: (android.graphics.Bitmap) -> Unit = {}
) {
    val palette = LocalMimoPalette.current
    Column(modifier = Modifier.fillMaxWidth()) {
        val effectiveActivity = activity ?: LiveAiActivity()
        AgentWork(effectiveActivity.work, isStreaming)
        val hasActivityDetails = effectiveActivity.thoughtText.isNotBlank() ||
            effectiveActivity.searchQueries.isNotEmpty() ||
            effectiveActivity.webSources.isNotEmpty() ||
            effectiveActivity.referencePhotos.isNotEmpty() ||
            effectiveActivity.activeCommands.isNotEmpty() ||
            effectiveActivity.thinkingDurationSeconds > 0

        if (isStreaming || hasActivityDetails) {
            AiActivityThinkingCard(
                activity = effectiveActivity,
                isActive = isStreaming,
                isThinkModel = isThinkModel,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        if (effectiveActivity.modelBadge.isNotBlank()) {
            Text(
                text = effectiveActivity.modelBadge,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = Color(0xFF47E5B0).copy(alpha = 0.85f),
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        val leadPhoto = effectiveActivity.referencePhotos.firstOrNull()
        if (leadPhoto != null && !hasEmbeddedReferencePhoto(text)) {
            ChatPhotoWithSource(
                imageUrl = leadPhoto.imageUrl,
                caption = leadPhoto.caption,
                sourceName = leadPhoto.sourceName,
                sourceUrl = leadPhoto.sourceUrl,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Inline Cloud Media outputs: E2B matplotlib charts, Browserless screenshots, tool-generated images
        effectiveActivity.mediaOutputs.forEach { media ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = palette.cardSurface,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("cloud_media_output_card")
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Image(
                        bitmap = media.bitmap.asImageBitmap(),
                        contentDescription = media.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(media.title, style = MaterialTheme.typography.labelMedium, color = palette.primaryText, maxLines = 1)
                            Text(media.sourceLabel, style = MaterialTheme.typography.labelSmall, color = Color(0xFF47E5B0))
                        }
                        TextButton(onClick = { onDownloadBitmap(media.bitmap) }) {
                            Text("Baixar", color = Color.White)
                        }
                    }
                }
            }
        }

        // Browserbase Live View pill
        if (!effectiveActivity.liveBrowserUrl.isNullOrBlank()) {
            Surface(
                onClick = { onOpenLiveBrowserUrl(effectiveActivity.liveBrowserUrl) },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF1A2524),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("open_browserbase_live_view_button")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Text(
                        text = "🌐 Abrir Navegador em Nuvem (Browserbase Live View)",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF47E5B0),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Created Canvas Artifacts cards
        effectiveActivity.canvasDrafts.forEach { draft ->
            Surface(
                onClick = { onOpenInCanvas(draft.title, draft.content) },
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF191B22),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp)
                    .testTag("open_canvas_artifact_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(draft.title, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = palette.primaryText)
                        Text("Canvas (${draft.kind.uppercase()}) · Toque para editar ou visualizar ao vivo", style = MaterialTheme.typography.labelSmall, color = Color(0xFF47E5B0))
                    }
                }
            }
        }

        MarkdownAssistantContent(
            text = text,
            isStreaming = isStreaming,
            isSpeakingThis = isSpeakingThis,
            showRegenerate = showRegenerate,
            onToggleSpeak = onToggleSpeak,
            onRegenerate = onRegenerate,
            onDownloadCode = onDownloadCode,
            onOpenInCanvas = if (!isStreaming && text.length >= 40) {
                { onOpenInCanvas(text.lines().firstOrNull { it.isNotBlank() }?.removePrefix("#")?.trim()?.take(44) ?: "Canvas do Mimo", text) }
            } else null,
            onBranchChat = if (!isStreaming) onBranchChat else null,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Live image-generation section:
 * - Timeline header with the tiny-dash icon morphed into Image Generation mode + "Gerando imagem".
 * - Rounded matte preview canvas displaying the animated square block of moving tiny dashes (MimoParticleMatrix).
 */
@Composable
fun GeneratingImageMatrixCard(
    state: GenerationState.GeneratingImage,
    modifier: Modifier = Modifier
) {
    val palette = LocalMimoPalette.current
    val activity = remember(state) {
        val details = buildString {
            append(state.stageLabel)
            if (!state.refinedPrompt.isNullOrBlank()) {
                append("\n")
                append(state.refinedPrompt)
            }
        }
        LiveAiActivity(
            thoughtText = details,
            activeCommands = listOf("gerador_de_imagem"),
            isSearching = false
        )
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("generating_image_matrix_card")
    ) {
        AiActivityThinkingCard(
            activity = activity,
            isActive = true,
            isThinkModel = false,
            isGeneratingImage = true
        )

        // Compact small square of moving tiny dashes ("aqueles riscos em quadrado que tinha antes só que pequeno")
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(start = 36.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF121317))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            MimoParticleMatrix(
                size = 78.dp,
                isActive = true,
                amplitude = 0.62f,
                tint = Color.White,
                gridCount = 10,
                includeOutliers = true,
                modifier = Modifier.testTag("generating_image_particle_matrix")
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Criando imagem com Gemini...",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = palette.primaryText
                )
                Text(
                    text = state.prompt.take(54).ifBlank { "Sintetizando imagem..." },
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                    maxLines = 2
                )
            }
        }
    }
}

/**
 * Generated image result card with crisp rounded preview and zero-permission "Baixar imagem" button.
 */
@Composable
fun GeneratedImageResultCard(
    item: GeneratedImageItem,
    onDownloadImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMimoPalette.current
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.cardSurface,
        modifier = modifier
            .fillMaxWidth()
            .testTag("generated_image_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Image(
                bitmap = item.bitmap.asImageBitmap(),
                contentDescription = item.prompt,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = item.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.secondaryText,
                    maxLines = 2,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp)
                )

                Surface(
                    onClick = onDownloadImage,
                    shape = RoundedCornerShape(50),
                    color = Color.White,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("download_generated_image_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Download,
                            contentDescription = stringResource(R.string.cd_download_image),
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.download_image_label),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.Black
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentWork(steps: List<String>, active: Boolean) {
    if (steps.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    val palette = LocalMimoPalette.current
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(if (expanded) "Ocultar atividade" else if (active) steps.last().substringBefore('\n')
                else "Ver atividade do Mimo (${steps.size})", color = palette.primaryText)
        }
        if (expanded) steps.forEach { step ->
            Text(step, color = palette.secondaryText, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}
