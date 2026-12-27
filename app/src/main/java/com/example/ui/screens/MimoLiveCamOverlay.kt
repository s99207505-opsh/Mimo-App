package com.example.ui.screens

import android.Manifest.permission.CAMERA
import android.Manifest.permission.RECORD_AUDIO
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.R
import com.example.ui.components.MimoParticleMatrix
import com.example.voice.*

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.platform.LocalView
import com.example.cloud.CloudSuiteKeysStore
import com.example.data.model.VoicePersona
import kotlinx.coroutines.delay
import java.io.ByteArrayOutputStream

private val mint = Color(0xFF51E5C0)
private val glass = Color(0xD91C1C1E)

@Composable
internal fun MimoLiveCamOverlay(
    onClose: () -> Unit,
    onVoice: () -> Unit,
    initialVoicePersona: VoicePersona = VoicePersona.AOEDE,
    backgroundVoiceEnabled: Boolean = true,
    onVoicePersonaChanged: (VoicePersona) -> Unit = {},
    onTranscriptSaved: (List<Pair<String, String>>) -> Unit = {}
) {
    val context = LocalContext.current
    val rootView = LocalView.current
    val store = remember { LiveCamApiKeyStore(context) }
    val cloudGeminiKey = remember {
        runCatching { CloudSuiteKeysStore(context).load().let { it.geminiKey.ifBlank { it.geminiBackupKey } } }.getOrDefault("")
    }
    var key by remember {
        mutableStateOf(runCatching { store.key }.getOrDefault("").ifBlank { cloudGeminiKey })
    }
    var voicePersona by remember(initialVoicePersona) { mutableStateOf(initialVoicePersona) }
    var voiceMenuExpanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(key.isEmpty()) }
    var captions by remember { mutableStateOf(store.captions) }
    var camera by remember { mutableStateOf(true) }
    var screenShare by remember { mutableStateOf(false) }
    var front by remember { mutableStateOf(false) }
    var muted by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    var warning by remember { mutableStateOf<String?>(null) }

    fun granted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    var mic by remember { mutableStateOf(granted(RECORD_AUDIO)) }
    var permitted by remember { mutableStateOf(granted(CAMERA)) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        mic = granted(RECORD_AUDIO)
        permitted = granted(CAMERA)
        camera = permitted && !screenShare
        warning = if (!permitted) "Câmera sem permissão. Você pode continuar por voz ou tela." else null
    }
    LaunchedEffect(editing, attempt) {
        if (!editing && (!mic || (camera && !permitted))) {
            permissions.launch(arrayOf(RECORD_AUDIO, CAMERA))
        }
    }
    val session = remember(key, editing, mic, attempt, voicePersona) {
        if (editing || !mic) null else LiveCamController()
    }
    fun finishAndSave() {
        val transcript = session?.exportTranscript().orEmpty()
        if (transcript.isNotEmpty()) {
            onTranscriptSaved(transcript)
        }
        onClose()
    }
    DisposableEffect(session, voicePersona) {
        session?.mute(muted)
        session?.connect(key = key, voiceName = voicePersona.id)
        onDispose { session?.disconnect() }
    }
    // Screen Share frame streaming loop (1 fps downscaled JPEG of the active app screen)
    LaunchedEffect(screenShare, session) {
        if (!screenShare || session == null) return@LaunchedEffect
        while (screenShare) {
            runCatching {
                val w = rootView.width
                val h = rootView.height
                if (w > 0 && h > 0) {
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    rootView.draw(canvas)
                    val scaled = scaleBitmapForLiveFrame(bmp, 0)
                    val out = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 70, out)
                    session.video(out.toByteArray())
                    if (scaled !== bmp) scaled.recycle()
                    bmp.recycle()
                }
            }
            delay(1100L)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!backgroundVoiceEnabled) {
            session?.disconnect()
            finishAndSave()
        }
    }
    BackHandler { finishAndSave() }
    val state = session?.state?.collectAsState()?.value ?: LiveState()
    val error = if (!mic) "Libere o microfone para conversar." else state.error
    val enabled = camera && !screenShare && permitted && session != null && state.stage != LiveStage.Connecting && error == null

    Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
        awaitPointerEventScope { while (true) awaitPointerEvent() }
    }) {
        if (enabled && session != null) {
            LiveCamPreview(front, session) {
                camera = false
                front = false
                warning = "Câmera indisponível. Continuando por voz."
            }
        } else {
            MimoParticleMatrix(Modifier.align(Alignment.Center), size = 144.dp,
                isActive = !editing && error == null, tint = mint,
                amplitude = if (state.stage == LiveStage.Speaking) .9f else .25f)
        }
        Box(Modifier.fillMaxWidth().height(160.dp).background(
            Brush.verticalGradient(listOf(Color.Black.copy(alpha = .8f), Color.Transparent))))
        if (!editing) {
            LiveGlow(state.stage, Modifier.align(Alignment.BottomCenter))
            Column(Modifier.safeDrawingPadding().fillMaxSize().padding(horizontal = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.live_cam_title), Modifier.weight(1f), color = Color.White,
                        style = MaterialTheme.typography.titleMedium)
                    Box {
                        AssistChip(
                            onClick = { voiceMenuExpanded = true },
                            label = { Text(voicePersona.label, color = Color.White) },
                            leadingIcon = { Icon(Icons.Default.GraphicEq, null, tint = mint, modifier = Modifier.size(16.dp)) }
                        )
                        DropdownMenu(expanded = voiceMenuExpanded, onDismissRequest = { voiceMenuExpanded = false }) {
                            VoicePersona.entries.forEach { persona ->
                                DropdownMenuItem(
                                    text = { Text("${persona.label} · ${persona.tone}") },
                                    onClick = {
                                        voicePersona = persona
                                        voiceMenuExpanded = false
                                        onVoicePersonaChanged(persona)
                                    }
                                )
                            }
                        }
                    }
                    IconToggleButton(checked = screenShare, onCheckedChange = {
                        screenShare = it
                        if (it) camera = false
                    }) {
                        Icon(
                            Icons.Default.ScreenShare,
                            "Compartilhar tela",
                            tint = if (screenShare) mint else Color.White
                        )
                    }
                    IconButton(onClick = { editing = true }) { Icon(Icons.Default.Key, "Chave da API", tint = Color.White) }
                    IconToggleButton(checked = captions, onCheckedChange = {
                        captions = it
                        store.captions = it
                    }) {
                        Icon(Icons.Default.ClosedCaption, stringResource(R.string.cd_live_cam_captions),
                            tint = if (captions) mint else Color.White)
                    }
                }
                if (screenShare) {
                    Surface(
                        color = mint.copy(alpha = 0.16f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, mint.copy(alpha = 0.5f)),
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        Text(
                            "Compartilhando tela ao vivo com o Mimo (voz ${voicePersona.label})",
                            color = mint,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
                val message = error ?: warning
                if (message != null) {
                    Row(Modifier.background(glass, RoundedCornerShape(18.dp)).padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(message, Modifier.weight(1f), color = Color.White)
                        TextButton(onClick = {
                            if (error != null) attempt++ else {
                                camera = true
                                warning = null
                                if (!permitted) permissions.launch(arrayOf(CAMERA))
                            }
                        }) { Text(if (error != null) "Reconectar" else "Tentar", color = mint) }
                    }
                }
                Spacer(Modifier.weight(1f))
                LiveControls(if (error == null) state else state.copy(error = error), captions, enabled, muted,
                    onCamera = {
                        warning = null
                        screenShare = false
                        camera = !enabled
                        if (camera && !permitted) permissions.launch(arrayOf(CAMERA))
                    },
                    onFlip = { front = !front },
                    onMute = {
                        muted = !muted
                        session?.mute(muted)
                    },
                    onEnd = ::finishAndSave)
            }
        } else {
            LiveKeyCard(key, Modifier.align(Alignment.Center).imePadding().padding(20.dp),
                onSave = { value ->
                    runCatching { store.key = value }.onSuccess {
                        key = value
                        editing = value.isEmpty()
                    }.isSuccess
                }, onVoice = onVoice, onClose = ::finishAndSave)
        }
    }
}

@Composable
private fun LiveGlow(stage: LiveStage, modifier: Modifier) {
    val pulse = rememberInfiniteTransition(label = "live")
    val alpha by pulse.animateFloat(.16f, if (stage == LiveStage.Speaking) .81f else .48f,
        infiniteRepeatable(tween(when (stage) {
            LiveStage.Speaking -> 350
            LiveStage.Thinking -> 650
            else -> 1250
        }), RepeatMode.Reverse), label = "brilho")
    Box(modifier.fillMaxWidth().height(240.dp).drawBehind {
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(.54f), mint.copy(alpha))))
    })
}

@Composable
internal fun LiveControls(state: LiveState, captions: Boolean, camera: Boolean, muted: Boolean,
    onCamera: () -> Unit, onFlip: () -> Unit, onMute: () -> Unit, onEnd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (captions && state.caption.isNotBlank()) {
            Text(state.caption, Modifier.background(glass, RoundedCornerShape(16.dp)).padding(12.dp),
                color = Color.White, maxLines = 4)
        }
        if (state.error == null) {
            Text(if (muted && state.stage == LiveStage.Listening) "Microfone pausado" else state.stage.label,
                Modifier.background(glass, CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                color = mint, style = MaterialTheme.typography.labelLarge)
        }
        Surface(shape = CircleShape, color = glass, border = BorderStroke(1.dp, Color.White.copy(.14f))) {
            Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiveButton(if (camera) Icons.Default.Videocam else Icons.Default.VideocamOff,
                    R.string.cd_live_cam_toggle, onCamera, active = camera)
                LiveButton(Icons.Default.Cameraswitch, R.string.cd_live_cam_flip, onFlip, enabled = camera)
                LiveButton(if (muted) Icons.Default.MicOff else Icons.Default.Mic,
                    R.string.cd_live_cam_mic, onMute, active = !muted)
                LiveButton(Icons.Default.CallEnd, R.string.cd_live_cam_end, onEnd, end = true)
            }
        }
    }
}

@Composable
private fun LiveButton(icon: ImageVector, description: Int, click: () -> Unit,
    active: Boolean = true, enabled: Boolean = true, end: Boolean = false) {
    IconButton(onClick = click, enabled = enabled, modifier = Modifier.background(
        when {
            end -> Color(0xFFE53E48)
            !active -> Color.White
            else -> Color.White.copy(.1f)
        }, CircleShape)) {
        Icon(icon, stringResource(description), tint = when {
            !enabled -> Color.Gray
            active -> Color.White
            else -> Color.Black
        })
    }
}

@Composable
internal fun LiveKeyCard(key: String, modifier: Modifier, onSave: (String) -> Boolean,
    onVoice: (() -> Unit)?, onClose: () -> Unit) {
    var draft by remember(key) { mutableStateOf(key) }
    var failed by remember { mutableStateOf(false) }
    Surface(modifier.widthIn(max = 420.dp), color = glass, contentColor = Color.White,
        shape = RoundedCornerShape(32.dp), border = BorderStroke(1.dp, Color.White.copy(.14f))) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Mimo Live Cam", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Fechar") }
            }
            Text("Sua chave fica neste aparelho. Ao conectar, o Mimo envia áudio e imagens ao Gemini. O uso pode gerar cobranças na sua conta.")
            OutlinedTextField(draft, { draft = it }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text("Chave da API Gemini") },
                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White, focusedLabelColor = mint,
                    unfocusedLabelColor = Color.LightGray, focusedBorderColor = mint, cursorColor = mint))
            if (failed) Text("Não foi possível salvar a alteração.", color = Color(0xFFFF9999))
            Button(onClick = { failed = !onSave(draft.trim()) }, enabled = draft.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = mint, contentColor = Color.Black)) {
                Text(if (onVoice == null) "Salvar" else "Salvar e conectar")
            }
            if (key.isNotEmpty()) TextButton(onClick = { failed = !onSave("") }) {
                Text("Apagar chave", color = Color.LightGray)
            }
            if (onVoice != null) TextButton(onClick = onVoice) { Text("Usar voz normal", color = mint) }
        }
    }
}
