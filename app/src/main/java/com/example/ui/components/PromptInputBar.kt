package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.R
import com.example.data.model.PendingAttachment
import com.example.ui.theme.LocalMimoPalette
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary
import kotlin.math.roundToInt

data class MimoSuggestionItem(
    val label: String,
    val prompt: String,
    val showWandIcon: Boolean = false
)

val DefaultMimoSuggestions = listOf(
    MimoSuggestionItem(
        label = "Gerar imagem: samurai prateado",
        prompt = "Gera uma imagem cinematográfica de um samurai de cabelos prateados sob cerejeiras à noite.",
        showWandIcon = true
    ),
    MimoSuggestionItem(
        label = "Melhores jogos de 2026",
        prompt = "Quais são os melhores jogos de 2026 até agora e por que eles se destacam?",
        showWandIcon = false
    ),
    MimoSuggestionItem(
        label = "Recomende a melhor série de comédia",
        prompt = "Recomende as melhores séries de comédia inteligentes para maratonar e explique o estilo de cada uma.",
        showWandIcon = false
    )
)

@Composable
fun MimoSuggestionStack(
    suggestions: List<MimoSuggestionItem> = DefaultMimoSuggestions,
    onSelectSuggestion: (MimoSuggestionItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(9.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
    ) {
        suggestions.forEachIndexed { idx, item ->
            Surface(
                onClick = { onSelectSuggestion(item) },
                shape = RoundedCornerShape(50),
                color = Color(0xFF191A1E),
                modifier = Modifier.testTag("suggestion_pill_$idx")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (item.showWandIcon) {
                        MagicWandSparkleIcon(
                            tint = MimoTextPrimary.copy(alpha = 0.88f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Normal
                        ),
                        color = MimoTextPrimary.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Clean dark-mode prompt composer without colored aurora glow, Think/DeepSearch pills,
 * featuring an upward-opening animated pill menu ("Foto", "Câmera", "Arquivo") above the '+' button
 * and smooth collapse animation when transitioning to Voice Mode.
 */
@Composable
fun PromptInputBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    pendingAttachment: PendingAttachment?,
    imageGenMode: Boolean,
    isGenerating: Boolean,
    showSuggestionPills: Boolean,
    attachMenuExpanded: Boolean,
    onToggleAttachMenu: () -> Unit,
    onDismissAttachMenu: (() -> Unit)? = null,
    onSelectPhoto: () -> Unit,
    onSelectCamera: () -> Unit,
    onSelectFile: () -> Unit,
    onSelectImageGen: () -> Unit = {},
    onSelectSuggestion: (MimoSuggestionItem) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    onRemoveAttachment: () -> Unit,
    onClearImageGenMode: () -> Unit,
    onOpenVoiceMode: () -> Unit,
    modifier: Modifier = Modifier,
    activeTool: com.example.data.model.ActiveChatTool = com.example.data.model.ActiveChatTool.NONE,
    onSelectActiveTool: ((com.example.data.model.ActiveChatTool) -> Unit)? = null,
    onClearActiveTool: (() -> Unit)? = null,
    onSelectAudioVideo: (() -> Unit)? = null,
    onOpenHub: (() -> Unit)? = null,
    isDictating: Boolean = false,
    onToggleDictation: (() -> Unit)? = null
) {
    val palette = LocalMimoPalette.current
    val density = LocalDensity.current
    val canSend = inputText.isNotBlank() || pendingAttachment != null
    val dismissAttachMenu: () -> Unit = {
        if (onDismissAttachMenu != null) {
            onDismissAttachMenu()
        } else if (attachMenuExpanded) {
            onToggleAttachMenu()
        }
    }

    val plusRotation by animateFloatAsState(
        targetValue = if (attachMenuExpanded) 45f else 0f,
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = 460f
        ),
        label = "attach_plus_rotation"
    )

    // Keep suggestion stack stability untouched when '+' menu opens so the composer NEVER jumps down!
    val shouldShowSuggestions = showSuggestionPills &&
        inputText.isEmpty() &&
        pendingAttachment == null

    val attachMenuVisibleState = remember { MutableTransitionState(false) }
    attachMenuVisibleState.targetState = attachMenuExpanded

    var composerTopInWindow by remember { mutableStateOf<Int?>(null) }

    val surfaceBg = Color(0xFF17181B)
    val pillBg = Color(0xFF1A1B1E)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        AnimatedVisibility(
            visible = shouldShowSuggestions,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(120))
        ) {
            MimoSuggestionStack(
                onSelectSuggestion = onSelectSuggestion
            )
        }

        // Attached photo/file, image gen, or active cloud tool chip
        AnimatedVisibility(
            visible = pendingAttachment != null || imageGenMode || activeTool != com.example.data.model.ActiveChatTool.NONE,
            enter = fadeIn(tween(150)) + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut(tween(120)) + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
            ) {
                if (pendingAttachment != null) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = pillBg
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 8.dp, top = 4.dp, bottom = 4.dp, end = 2.dp)
                        ) {
                            if (pendingAttachment.bitmap != null) {
                                Image(
                                    bitmap = pendingAttachment.bitmap.asImageBitmap(),
                                    contentDescription = pendingAttachment.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                )
                            } else {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Description,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.88f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = pendingAttachment.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = MimoTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(end = 2.dp)
                            )
                            IconButton(
                                onClick = onRemoveAttachment,
                                modifier = Modifier.testTag("remove_attachment_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.cd_remove_attachment),
                                    tint = MimoTextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (imageGenMode) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = pillBg
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Criar imagem",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White
                            )
                            IconButton(
                                onClick = onClearImageGenMode,
                                modifier = Modifier.testTag("clear_image_gen_mode_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Desativar criação de imagem",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                if (activeTool != com.example.data.model.ActiveChatTool.NONE) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF1D2927),
                        border = BorderStroke(1.dp, Color(0xFF47E5B0).copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("active_tool_chip")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 12.dp, end = 2.dp)
                        ) {
                            Text(
                                text = activeTool.shortLabel,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF47E5B0)
                            )
                            IconButton(
                                onClick = { onClearActiveTool?.invoke() },
                                modifier = Modifier.testTag("clear_active_tool_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Desativar ferramenta",
                                    tint = Color(0xFF47E5B0),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clean borderless dark-mode prompt composer card (never shifts height when '+' menu opens)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    composerTopInWindow = coords.positionInWindow().y.roundToInt()
                }
                .clip(RoundedCornerShape(26.dp))
                .background(surfaceBg)
                .testTag("prompt_composer_container")
        ) {
            // Top Row: Multiline input
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (inputText.isEmpty()) {
                    Text(
                        text = when {
                            imageGenMode -> stringResource(R.string.prompt_image_placeholder)
                            activeTool != com.example.data.model.ActiveChatTool.NONE -> activeTool.subtitle
                            else -> stringResource(R.string.prompt_placeholder)
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                        color = palette.secondaryText.copy(alpha = 0.78f)
                    )
                }
                BasicTextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = palette.primaryText,
                        fontSize = 16.sp
                    ),
                    cursorBrush = SolidColor(Color.White),
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = { if (canSend && !isGenerating) onSend() }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("prompt_input_field")
                )
            }

            // Bottom Action Row: (+) on left, optional Dictate Mic + (■ / ↑ / |||) on right
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
            ) {
                val plusPress = remember { MutableInteractionSource() }
                // Circular borderless '+' attach menu toggle button (48.dp touch target) + anchored glassmorphic Popup
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                if (attachMenuExpanded) Color(0xFF34353C)
                                else Color(0xFF28292E)
                            )
                            .glassPress(plusPress)
                            .clickable(interactionSource = plusPress, onClick = onToggleAttachMenu)
                            .testTag("prompt_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_attach_menu),
                            tint = Color.White.copy(alpha = 0.92f),
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer { rotationZ = plusRotation }
                        )
                    }

                    if (attachMenuVisibleState.currentState || attachMenuVisibleState.targetState) {
                        val positionProvider = remember(density, composerTopInWindow) {
                            object : PopupPositionProvider {
                                override fun calculatePosition(
                                    anchorBounds: IntRect,
                                    windowSize: IntSize,
                                    layoutDirection: LayoutDirection,
                                    popupContentSize: IntSize
                                ): IntOffset {
                                    val gapAboveComposerPx = with(density) { 10.dp.roundToPx() }
                                    val edgeMarginPx = with(density) { 16.dp.roundToPx() }
                                    val horizontalShiftPx = with(density) { 8.dp.roundToPx() }
                                    val anchorTopRef = composerTopInWindow
                                        ?.coerceAtMost(anchorBounds.top)
                                        ?: anchorBounds.top
                                    val rawX = anchorBounds.left - horizontalShiftPx
                                    val rawY = anchorTopRef - popupContentSize.height - gapAboveComposerPx
                                    val maxX = (windowSize.width - popupContentSize.width - edgeMarginPx)
                                        .coerceAtLeast(edgeMarginPx)
                                    val maxY = (windowSize.height - popupContentSize.height - edgeMarginPx)
                                        .coerceAtLeast(edgeMarginPx)
                                    return IntOffset(
                                        x = rawX.coerceIn(edgeMarginPx, maxX),
                                        y = rawY.coerceIn(edgeMarginPx, maxY)
                                    )
                                }
                            }
                        }

                        Popup(
                            popupPositionProvider = positionProvider,
                            onDismissRequest = dismissAttachMenu,
                            properties = PopupProperties(
                                focusable = true,
                                dismissOnBackPress = true,
                                dismissOnClickOutside = true
                            )
                        ) {
                            androidx.compose.animation.AnimatedVisibility(
                                visibleState = attachMenuVisibleState,
                                enter = scaleIn(
                                    initialScale = 0.86f,
                                    transformOrigin = TransformOrigin(0.14f, 1f),
                                    animationSpec = spring(dampingRatio = 0.78f, stiffness = 440f)
                                ) + fadeIn(tween(150)),
                                exit = scaleOut(
                                    targetScale = 0.90f,
                                    transformOrigin = TransformOrigin(0.14f, 1f),
                                    animationSpec = tween(140)
                                ) + fadeOut(tween(120))
                            ) {
                                GlassAttachMenuCard(
                                    onSelectCamera = onSelectCamera,
                                    onSelectPhoto = onSelectPhoto,
                                    onSelectFile = onSelectFile,
                                    onSelectImageGen = onSelectImageGen,
                                    onSelectAudioVideo = onSelectAudioVideo,
                                    onSelectActiveTool = onSelectActiveTool,
                                    onOpenHub = onOpenHub
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (onToggleDictation != null && !isGenerating) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (isDictating) Color(0xFF47E5B0) else Color(0xFF28292E))
                                .clickable(onClick = onToggleDictation)
                                .testTag("prompt_dictate_button")
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Rounded.Mic,
                                contentDescription = if (isDictating) "Parar ditado" else "Ditar texto por voz",
                                tint = if (isDictating) Color.Black else Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Solid White Circular Action Button (Stop ■ / Send ↑ / Voice |||)
                    AnimatedContent(
                        targetState = when {
                            isGenerating -> "stop"
                            canSend -> "send"
                            else -> "voice"
                        },
                        label = "prompt_action_button"
                    ) { state ->
                        val darkGlyph = Color(0xFF0B0C0E)
                        when (state) {
                            "stop" -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .clickable(onClick = onStop)
                                        .testTag("prompt_stop_button")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(darkGlyph)
                                    )
                                }
                            }

                            "send" -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .clickable(onClick = onSend)
                                        .testTag("prompt_send_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowUpward,
                                        contentDescription = stringResource(R.string.cd_send_message),
                                        tint = darkGlyph,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            else -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .clickable(onClick = onOpenVoiceMode)
                                        .testTag("prompt_voice_button")
                                ) {
                                    AudioWaveformIcon(
                                        tint = darkGlyph,
                                        modifier = Modifier.size(19.dp)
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

@Composable
private fun GlassAttachMenuCard(
    onSelectCamera: () -> Unit,
    onSelectPhoto: () -> Unit,
    onSelectFile: () -> Unit,
    onSelectImageGen: () -> Unit,
    onSelectAudioVideo: (() -> Unit)? = null,
    onSelectActiveTool: ((com.example.data.model.ActiveChatTool) -> Unit)? = null,
    onOpenHub: (() -> Unit)? = null
) {
    val menuShape = RoundedCornerShape(32.dp)
    val glassBorderColor = Color.White.copy(alpha = 0.14f)

    Surface(
        shape = menuShape,
        color = Color.Transparent,
        border = BorderStroke(1.dp, glassBorderColor),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = Modifier
            .width(268.dp)
            .heightIn(max = 460.dp)
            .mimoGlass(menuShape)
            .clip(menuShape)
            .testTag("attach_pill_bar")
    ) {
        Box {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                // Keep exact top-4 vertical order: Câmera < Fotos < Arquivos < Criar imagem
                AttachMenuRowOption(
                    icon = Icons.Outlined.PhotoCamera,
                    label = stringResource(R.string.attach_camera),
                    testTag = "attach_option_camera",
                    onClick = onSelectCamera
                )
                AttachMenuRowOption(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = stringResource(R.string.attach_photo),
                    testTag = "attach_option_photo",
                    onClick = onSelectPhoto
                )
                AttachMenuRowOption(
                    icon = Icons.Rounded.AttachFile,
                    label = stringResource(R.string.attach_file),
                    testTag = "attach_option_file",
                    onClick = onSelectFile
                )
                AttachMenuRowOption(
                    icon = Icons.Outlined.AutoAwesome,
                    label = stringResource(R.string.attach_create_image),
                    testTag = "attach_option_create_image",
                    onClick = onSelectImageGen
                )

                if (onSelectAudioVideo != null) {
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.AudioFile,
                        label = "Áudio / Vídeo",
                        testTag = "attach_option_audio_video",
                        onClick = onSelectAudioVideo
                    )
                }

                if (onSelectActiveTool != null) {
                    androidx.compose.material3.HorizontalDivider(color = Color.White.copy(alpha = 0.10f))
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.TravelExplore,
                        label = "Pesquisa Profunda",
                        testTag = "attach_option_deep_research",
                        onClick = { onSelectActiveTool(com.example.data.model.ActiveChatTool.DEEP_RESEARCH) }
                    )
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.Terminal,
                        label = "Code Interpreter (E2B)",
                        testTag = "attach_option_code_interpreter",
                        onClick = { onSelectActiveTool(com.example.data.model.ActiveChatTool.CODE_INTERPRETER) }
                    )
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.Public,
                        label = "Navegador em Nuvem",
                        testTag = "attach_option_cloud_browser",
                        onClick = { onSelectActiveTool(com.example.data.model.ActiveChatTool.CLOUD_BROWSER) }
                    )
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.Code,
                        label = "Codex Cloud (Daytona)",
                        testTag = "attach_option_codex_cloud",
                        onClick = { onSelectActiveTool(com.example.data.model.ActiveChatTool.CODEX_CLOUD) }
                    )
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.DashboardCustomize,
                        label = "Canvas / Criar Site",
                        testTag = "attach_option_canvas",
                        onClick = { onSelectActiveTool(com.example.data.model.ActiveChatTool.CANVAS) }
                    )
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.School,
                        label = "Estudar e Aprender",
                        testTag = "attach_option_study",
                        onClick = { onSelectActiveTool(com.example.data.model.ActiveChatTool.STUDY_MODE) }
                    )
                }

                if (onOpenHub != null) {
                    AttachMenuRowOption(
                        icon = androidx.compose.material.icons.Icons.Rounded.GridView,
                        label = "Projetos, Espaço e Dot",
                        testTag = "attach_option_hub",
                        onClick = onOpenHub
                    )
                }
            }
        }
    }
}

@Composable
private fun AttachMenuRowOption(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    val press = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(18.dp))
            .glassPress(press)
            .clickable(interactionSource = press, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 17.sp,
                fontWeight = FontWeight.Normal
            ),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MagicWandSparkleIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = 1.6.dp.toPx()

        drawLine(
            color = tint,
            start = Offset(w * 0.16f, h * 0.18f),
            end = Offset(w * 0.82f, h * 0.84f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = tint,
            start = Offset(w * 0.16f, h * 0.18f),
            end = Offset(w * 0.30f, h * 0.32f),
            strokeWidth = stroke * 1.45f,
            cap = StrokeCap.Round
        )
        drawCircle(color = tint, radius = w * 0.06f, center = Offset(w * 0.56f, h * 0.22f))
        drawCircle(color = tint, radius = w * 0.048f, center = Offset(w * 0.22f, h * 0.60f))
        drawCircle(color = tint, radius = w * 0.045f, center = Offset(w * 0.78f, h * 0.42f))
    }
}

@Composable
fun AudioWaveformIcon(
    tint: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val barHeights = listOf(0.32f, 0.72f, 0.96f, 0.58f, 0.28f)
        val strokeWidth = 2.dp.toPx()
        val spacing = size.width / (barHeights.size + 1)
        val centerY = size.height / 2f

        barHeights.forEachIndexed { index, ratio ->
            val x = spacing * (index + 1)
            val halfH = (size.height * ratio) / 2.2f
            drawLine(
                color = tint,
                start = Offset(x, centerY - halfH),
                end = Offset(x, centerY + halfH),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}
