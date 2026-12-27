package com.example.voice

import android.util.Base64
import org.json.JSONObject

internal object LiveCamProtocol {
    const val endpoint = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    val models = listOf(
        "gemini-2.5-flash-native-audio-preview-09-2025",
        "gemini-live-2.5-flash-preview",
        "gemini-live-1",
        "gemini-4-live"
    )

    fun setup(model: String): String = setup(model = model, voiceName = null, systemInstruction = null)

    fun setup(model: String, voiceName: String?, systemInstruction: String? = null): String {
        val genConfig = JSONObject().put("responseModalities", org.json.JSONArray().put("AUDIO"))
        if (!voiceName.isNullOrBlank()) {
            genConfig.put(
                "speechConfig",
                JSONObject().put(
                    "voiceConfig",
                    JSONObject().put(
                        "prebuiltVoiceConfig",
                        JSONObject().put("voiceName", voiceName)
                    )
                )
            )
        }
        val prompt = systemInstruction?.takeIf { it.isNotBlank() }
            ?: "Você é o Mimo. Converse em português brasileiro, de forma natural e breve. Só descreva o que puder ver nas imagens ou tela recebidas."
        val setupObj = JSONObject()
            .put("model", "models/$model")
            .put("generationConfig", genConfig)
            .put(
                "systemInstruction",
                JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))
            )
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
        return JSONObject().put("setup", setupObj).toString()
    }

    fun media(bytes: ByteArray, video: Boolean = false): String {
        val blob = JSONObject()
            .put("mimeType", if (video) "image/jpeg" else "audio/pcm;rate=16000")
            .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP))
        return JSONObject().put("realtimeInput", JSONObject().put(if (video) "video" else "audio", blob)).toString()
    }

    const val mute = """{"realtimeInput":{"audioStreamEnd":true}}"""

    data class Event(
        val ready: Boolean, val ending: Boolean, val error: Int?,
        val input: String, val caption: String, val audio: List<ByteArray>,
        val interrupted: Boolean, val complete: Boolean
    )

    fun parse(message: String): Event {
        val root = JSONObject(message)
        val content = root.optJSONObject("serverContent") ?: JSONObject()
        val parts = content.optJSONObject("modelTurn")?.optJSONArray("parts")
        val audio = buildList {
            if (parts != null) for (i in 0 until parts.length()) {
                val blob = parts.getJSONObject(i).optJSONObject("inlineData") ?: continue
                if (blob.optString("mimeType").startsWith("audio/pcm")) {
                    add(Base64.decode(blob.getString("data"), Base64.DEFAULT))
                }
            }
        }
        return Event(
            root.has("setupComplete"), root.has("goAway"), root.optJSONObject("error")?.optInt("code"),
            content.optJSONObject("inputTranscription")?.optString("text").orEmpty(),
            content.optJSONObject("outputTranscription")?.optString("text").orEmpty(),
            audio, content.optBoolean("interrupted"), content.optBoolean("turnComplete")
        )
    }
}
