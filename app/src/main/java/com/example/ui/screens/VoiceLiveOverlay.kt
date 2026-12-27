package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.MimoBlack
import com.example.ui.theme.MimoTextSecondary
import com.example.viewmodel.GenerationState
import com.example.voice.VoiceUiState
import kotlin.math.sin

private val VoicePillSurface = Color(0xFF1D1D1F)
private val VoicePillActiveSurface = Color(0xFF2B2B2F)
private val VoiceInputSurface = Color(0xFF18181A)
private val VoiceEndCallCoral = Color(0xFFFF5F57)

/**
 * Compact inline real-time voice dock embedded directly where the chat message bar sits
 * (no separate full-screen overlay covering the chat).
 * Keeps the conversation visible above while Mimo listens, streams, and speaks in real time.
 */
@Composable
fun InlineVoiceDock(
    voiceState: VoiceUiState,
    generationState: GenerationState,
    isSpeakerMuted: Boolean,
    onToggleListen: () -> Unit,
    onToggleSpeakerMute: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenAttachPhoto: () -> Unit,
    onOpenSettings: () -> Unit,
    onSendTypedPrompt: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onClose)

    var typedPrompt by remember { mutableStateOf("") }
    val isThinking = generationState is GenerationState.Thinking || generationState is GenerationState.Streaming
    val isAudioActive = voiceState.isListening || voiceState.isSpeaking || isThinking

    val statusLabel = when {
        voiceState.isListening && voiceState.partialTranscript.isNotBlank() -> voiceState.partialTranscript
        voiceState.isListening -> "Ouvindo você..."
        isThinking -> "Mimo respondendo..."
        voiceState.isSpeaking -> "Mimo falando em tempo real..."
        voiceState.error != null -> voiceState.error
        else -> "Toque no microfone para falar"
    }

    val liveAmplitude by animateFloatAsState(
        targetValue = when {
            voiceState.isListening -> voiceState.amplitude.coerceIn(0.28f, 1f)
            voiceState.isSpeaking -> 0.72f
            isThinking -> 0.36f
            else -> 0.08f
        },
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 280f),
        label = "inline_voice_amplitude"
    )

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("inline_voice_dock")
    ) {
        // Subtle live voice status indicator pill (keeps chat visible above!)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF18191D)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    MicLevelDots(
                        isListening = isAudioActive,
                        amplitude = liveAmplitude
                    )
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (isAudioActive) Color.White.copy(alpha = 0.90f) else MimoTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Row 1: 4 dark rounded pill buttons [Camera] [Speaker] [Mic + 5 dots] [Settings] (IMG_4576)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            VoiceActionPill(
                selected = false,
                testTag = "voice_camera_button",
                onClick = onOpenCamera,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Videocam,
                    contentDescription = stringResource(R.string.cd_voice_camera),
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            VoiceActionPill(
                selected = isSpeakerMuted,
                testTag = "voice_speaker_button",
                onClick = onToggleSpeakerMute,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isSpeakerMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = stringResource(R.string.cd_voice_speaker),
                    tint = if (isSpeakerMuted) Color.White.copy(alpha = 0.55f) else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }

            VoiceActionPill(
                selected = voiceState.isListening,
                testTag = "voice_mic_toggle_button",
                onClick = onToggleListen,
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Outlined.Mic else Icons.Outlined.MicOff,
                        contentDescription = stringResource(R.string.cd_voice_mic),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    MicLevelDots(
                        isListening = voiceState.isListening,
                        amplitude = liveAmplitude
                    )
                }
            }

            VoiceActionPill(
                selected = false,
                testTag = "voice_settings_button",
                onClick = onOpenSettings,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_voice_settings),
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }

        // Row 2: [ (+) Pergunte qualquer coisa ]  [ Hang-up Coral Pill ] (IMG_4576)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = VoiceInputSurface,
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 8.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF28282B))
                            .clickable(onClick = onOpenAttachPhoto)
                            .testTag("voice_attach_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_attach_menu),
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (typedPrompt.isEmpty()) {
                            Text(
                                text = stringResource(R.string.voice_ask_anything),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                                color = Color.White.copy(alpha = 0.45f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = typedPrompt,
                            onValueChange = { typedPrompt = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = Color.White,
                                fontSize = 15.sp
                            ),
                            cursorBrush = SolidColor(Color.White),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Sentences,
                                imeAction = ImeAction.Send
                            ),
                            keyboardActions = KeyboardActions(
                                onSend = {
                                    val clean = typedPrompt.trim()
                                    if (clean.isNotEmpty()) {
                                        typedPrompt = ""
                                        onSendTypedPrompt(clean)
                                    }
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_prompt_input")
                        )
                    }

                    if (typedPrompt.isNotBlank()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                                .clickable {
                                    val clean = typedPrompt.trim()
                                    if (clean.isNotEmpty()) {
                                        typedPrompt = ""
                                        onSendTypedPrompt(clean)
                                    }
                                }
                                .testTag("voice_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ArrowUpward,
                                contentDescription = stringResource(R.string.cd_send_message),
                                tint = MimoBlack,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = onClose,
                shape = RoundedCornerShape(50),
                color = VoiceEndCallCoral,
                modifier = Modifier
                    .width(96.dp)
                    .height(54.dp)
                    .testTag("voice_close_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CallEnd,
                        contentDescription = stringResource(R.string.cd_voice_end),
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceActionPill(
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) VoicePillActiveSurface else VoicePillSurface,
        modifier = modifier
            .height(52.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
private fun MicLevelDots(
    isListening: Boolean,
    amplitude: Float
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mic_dots")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mic_dots_phase"
    )

    Canvas(modifier = Modifier.width(24.dp).height(6.dp)) {
        val count = 5
        val spacing = size.width / (count - 1).coerceAtLeast(1)
        val centerY = size.height / 2f
        val baseRadius = 1.5.dp.toPx()

        for (i in 0 until count) {
            val wave = if (isListening) {
                ((sin(phase + i * 0.9f) + 1f) / 2f) * amplitude
            } else {
                0f
            }
            val barHalf = if (isListening) (1.2f + wave * 2.2f).dp.toPx() else baseRadius * 0.7f
            val alpha = if (isListening) (0.48f + wave * 0.52f).coerceIn(0.38f, 1f) else 0.42f
            val x = spacing * i
            drawLine(
                color = Color.White.copy(alpha = alpha),
                start = Offset(x, centerY - barHalf),
                end = Offset(x, centerY + barHalf),
                strokeWidth = 2.1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
