package com.example.voice

import android.annotation.SuppressLint
import android.media.*
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import okhttp3.*
import okio.ByteString
import java.util.concurrent.TimeUnit

internal enum class LiveStage(val label: String) {
    Connecting("Conectando…"), Listening("Ouvindo"), Thinking("Pensando…"), Speaking("Falando")
}

internal data class LiveState(
    val stage: LiveStage = LiveStage.Connecting,
    val caption: String = "",
    val error: String? = null
)

internal class LiveCamController {
    private companion object {
        val client = OkHttpClient.Builder().pingInterval(15, TimeUnit.SECONDS).build()
    }

    val state = MutableStateFlow(LiveState())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playback = Channel<Chunk>(256)
    private data class Chunk(val generation: Int, val samples: ByteArray?)
    @Volatile private var generation = 0
    @Volatile private var socket: WebSocket? = null
    @Volatile private var muted = false
    private var timeout: Job? = null
    private var newTurn = true
    private var ready = false
    private val transcript = mutableListOf<Pair<String, String>>()
    private val currentUserTurn = StringBuilder()
    private val currentModelTurn = StringBuilder()

    @Synchronized
    fun exportTranscript(): List<Pair<String, String>> {
        flushCurrentTurns()
        return transcript.toList()
    }

    private fun flushCurrentTurns() {
        val u = currentUserTurn.toString().trim()
        if (u.isNotBlank()) {
            transcript.add("user" to u)
            currentUserTurn.clear()
        }
        val m = currentModelTurn.toString().trim()
        if (m.isNotBlank()) {
            transcript.add("model" to m)
            currentModelTurn.clear()
        }
    }

    @Synchronized
    fun connect(key: String, model: Int = 0, voiceName: String = "Aoede", systemInstruction: String? = null) {
        if (!scope.isActive) return
        val request = runCatching {
            Request.Builder().url(LiveCamProtocol.endpoint).header("x-goog-api-key", key).build()
        }.getOrNull() ?: return fail("Confira a chave da API Gemini.")
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(LiveCamProtocol.setup(LiveCamProtocol.models[model], voiceName, systemInstruction))
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) =
                onMessage(webSocket, bytes.utf8())

            override fun onMessage(webSocket: WebSocket, text: String) {
                synchronized(this@LiveCamController) {
                    if (socket !== webSocket) return
                    val event = runCatching { LiveCamProtocol.parse(text) }.getOrNull()
                        ?: return fail("Resposta inválida do Gemini.")
                    when {
                        event.error != null -> ended(webSocket, event.error)
                        event.ending -> fail("Sessão encerrando. Reconecte para continuar.")
                        event.ready && !ready -> {
                            timeout?.cancel()
                            ready = true
                            state.value = LiveState(LiveStage.Listening)
                            worker { play() }
                            worker { record() }
                        }
                        ready -> receive(event)
                    }
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) = ended(webSocket, code)
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                ended(webSocket, response?.code)

            private fun ended(ws: WebSocket, code: Int?) {
                synchronized(this@LiveCamController) {
                    if (socket !== ws) return
                    if (!ready && model + 1 < LiveCamProtocol.models.size && code in listOf(400, 404, 1008)) {
                        timeout?.cancel()
                        ws.cancel()
                        connect(key, model + 1, voiceName, systemInstruction)
                    } else fail(when (code) {
                        400, 401, 403, 1008 -> "Confira a chave e o acesso ao Gemini Live."
                        429 -> "Limite de uso da API atingido."
                        else -> "Conexão encerrada. Verifique a rede e tente novamente."
                    })
                }
            }
        })
        timeout = scope.launch {
            delay(20000)
            synchronized(this@LiveCamController) {
                if (!ready && isActive) fail("Tempo de conexão esgotado.")
            }
        }
    }

    private fun worker(block: suspend () -> Unit) = scope.launch {
        try {
            block()
        } catch (e: Exception) {
            if (isActive) fail("Não foi possível usar o áudio. Verifique o microfone e reconecte.")
        }
    }

    private fun receive(event: LiveCamProtocol.Event) {
        if (event.interrupted) {
            flushCurrentTurns()
            generation++
            newTurn = true
            state.value = LiveState(LiveStage.Listening)
            return
        }
        if (event.input.isNotBlank()) {
            if (currentModelTurn.isNotEmpty()) {
                transcript.add("model" to currentModelTurn.toString().trim())
                currentModelTurn.clear()
            }
            currentUserTurn.append(event.input)
            newTurn = true
            state.value = LiveState(LiveStage.Thinking)
        }
        if (event.caption.isNotEmpty()) {
            if (currentUserTurn.isNotEmpty()) {
                transcript.add("user" to currentUserTurn.toString().trim())
                currentUserTurn.clear()
            }
            currentModelTurn.append(event.caption)
            val previous = if (newTurn) "" else state.value.caption
            state.update { it.copy(caption = (previous + event.caption).takeLast(260)) }
            newTurn = false
        }
        for (pcm in event.audio) {
            if (!playback.trySend(Chunk(generation, pcm)).isSuccess) return fail("Áudio atrasado. Reconecte.")
        }
        if (event.complete) {
            flushCurrentTurns()
            newTurn = true
            if (!playback.trySend(Chunk(generation, null)).isSuccess) fail("Áudio atrasado. Reconecte.")
        }
    }

    @Synchronized
    fun mute(value: Boolean) {
        muted = value
        if (value && ready) socket?.send(LiveCamProtocol.mute)
    }

    fun video(jpeg: ByteArray) {
        val ws = socket ?: return
        if (ws.queueSize() < 64000) ws.send(LiveCamProtocol.media(jpeg, true))
    }

    @SuppressLint("MissingPermission")
    private suspend fun record() {
        val channel = AudioFormat.CHANNEL_IN_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val mic = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000, channel,
            format, maxOf(6400, AudioRecord.getMinBufferSize(16000, channel, format)))
        val echo = runCatching { AcousticEchoCanceler.create(mic.audioSessionId)?.apply { enabled = true } }.getOrNull()
        val noise = runCatching { NoiseSuppressor.create(mic.audioSessionId)?.apply { enabled = true } }.getOrNull()
        try {
            val buffer = ByteArray(1280)
            while (currentCoroutineContext().isActive) {
                if (muted) {
                    if (mic.recordingState == AudioRecord.RECORDSTATE_RECORDING) mic.stop()
                    delay(40)
                    continue
                }
                if (mic.recordingState != AudioRecord.RECORDSTATE_RECORDING) mic.startRecording()
                val count = mic.read(buffer, 0, buffer.size)
                check(count > 0)
                synchronized(this) {
                    val ws = socket
                    if (!muted && ws != null && ws.queueSize() < 128000) {
                        ws.send(LiveCamProtocol.media(buffer.copyOf(count)))
                    }
                }
            }
        } finally {
            echo?.release()
            noise?.release()
            mic.release()
        }
    }

    private suspend fun play() {
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(24000)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
            .setBufferSizeInBytes(maxOf(5760, AudioTrack.getMinBufferSize(24000,
                AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))).build()
        try {
            track.play()
            var current = generation
            var frames = 0L
            while (currentCoroutineContext().isActive) {
                if (current != generation) {
                    track.pause()
                    track.flush()
                    track.play()
                    frames = 0
                    current = generation
                }
                val chunk = withTimeoutOrNull(20) { playback.receive() } ?: continue
                if (chunk.generation != current) continue
                val pcm = chunk.samples
                if (pcm == null) {
                    while (generation == current && track.playbackHeadPosition.toLong() < frames) delay(10)
                    if (generation == current) state.update { it.copy(stage = LiveStage.Listening) }
                    continue
                }
                state.update { it.copy(stage = LiveStage.Speaking) }
                var offset = 0
                while (current == generation && offset < pcm.size && currentCoroutineContext().isActive) {
                    val n = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_NON_BLOCKING)
                    check(n >= 0)
                    if (n == 0) delay(8)
                    offset += n
                    frames += n / 2
                }
            }
        } finally {
            track.release()
        }
    }

    @Synchronized private fun fail(reason: String) {
        disconnect()
        state.value = LiveState(error = reason)
    }

    @Synchronized fun disconnect() {
        val ws = socket
        socket = null
        scope.cancel()
        playback.cancel()
        ws?.cancel()
    }
}
