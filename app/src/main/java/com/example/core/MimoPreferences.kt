package com.example.core

import android.content.Context
import com.example.data.model.MimoLocalSettings
import com.example.data.model.ResponseStyle
import com.example.data.model.VisualAnswersMode
import com.example.data.model.VoicePersona

private const val PREFS_NAME = "mimo_preferences"
private const val KEY_SHOW_SUGGESTIONS = "show_suggestions"
private const val KEY_DEFAULT_DEEPSEARCH = "default_deepsearch"
private const val KEY_DEFAULT_THINK = "default_think"
private const val KEY_AUTO_SPEAK = "auto_speak_replies"
private const val KEY_HAPTICS = "haptics_enabled"
private const val KEY_VOICE_RATE = "voice_rate"
private const val KEY_RESPONSE_STYLE = "response_style"
private const val KEY_LAST_NAME = "last_name"
private const val KEY_BIRTH_YEAR = "birth_year"
private const val KEY_LOCAL_PHOTO_URI = "local_photo_uri"
private const val KEY_MEMORY_ENABLED = "memory_enabled"
private const val KEY_REF_HISTORY = "reference_chat_history"
private const val KEY_VISUAL_ANSWERS = "visual_answers_mode"
private const val KEY_VOICE_PERSONA = "voice_persona"
private const val KEY_BG_VOICE = "background_voice_enabled"
private const val KEY_COMPOSER_PREDICTIONS = "composer_predictions_enabled"

class MimoPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): MimoLocalSettings = MimoLocalSettings(
        showSuggestions = prefs.getBoolean(KEY_SHOW_SUGGESTIONS, true),
        defaultDeepSearch = prefs.getBoolean(KEY_DEFAULT_DEEPSEARCH, false),
        defaultThink = prefs.getBoolean(KEY_DEFAULT_THINK, false),
        autoSpeakReplies = prefs.getBoolean(KEY_AUTO_SPEAK, false),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
        voiceRate = prefs.getFloat(KEY_VOICE_RATE, 1.04f).coerceIn(0.8f, 1.4f),
        responseStyle = ResponseStyle.fromId(prefs.getString(KEY_RESPONSE_STYLE, ResponseStyle.DEFAULT.id)),
        lastName = prefs.getString(KEY_LAST_NAME, "") ?: "",
        birthYear = prefs.getInt(KEY_BIRTH_YEAR, 2000).coerceIn(1920, 2025),
        localPhotoUri = prefs.getString(KEY_LOCAL_PHOTO_URI, null)?.takeIf { it.isNotBlank() },
        memoryEnabled = prefs.getBoolean(KEY_MEMORY_ENABLED, true),
        referenceChatHistory = prefs.getBoolean(KEY_REF_HISTORY, true),
        visualAnswersMode = VisualAnswersMode.fromId(prefs.getString(KEY_VISUAL_ANSWERS, VisualAnswersMode.RICH.id)),
        voicePersona = VoicePersona.fromId(prefs.getString(KEY_VOICE_PERSONA, VoicePersona.AOEDE.id)),
        backgroundVoiceEnabled = prefs.getBoolean(KEY_BG_VOICE, true),
        composerPredictionsEnabled = prefs.getBoolean(KEY_COMPOSER_PREDICTIONS, true)
    )

    fun save(settings: MimoLocalSettings) {
        prefs.edit()
            .putBoolean(KEY_SHOW_SUGGESTIONS, settings.showSuggestions)
            .putBoolean(KEY_DEFAULT_DEEPSEARCH, settings.defaultDeepSearch)
            .putBoolean(KEY_DEFAULT_THINK, settings.defaultThink)
            .putBoolean(KEY_AUTO_SPEAK, settings.autoSpeakReplies)
            .putBoolean(KEY_HAPTICS, settings.hapticsEnabled)
            .putFloat(KEY_VOICE_RATE, settings.voiceRate.coerceIn(0.8f, 1.4f))
            .putString(KEY_RESPONSE_STYLE, settings.responseStyle.id)
            .putString(KEY_LAST_NAME, settings.lastName)
            .putInt(KEY_BIRTH_YEAR, settings.birthYear.coerceIn(1920, 2025))
            .putString(KEY_LOCAL_PHOTO_URI, settings.localPhotoUri)
            .putBoolean(KEY_MEMORY_ENABLED, settings.memoryEnabled)
            .putBoolean(KEY_REF_HISTORY, settings.referenceChatHistory)
            .putString(KEY_VISUAL_ANSWERS, settings.visualAnswersMode.id)
            .putString(KEY_VOICE_PERSONA, settings.voicePersona.id)
            .putBoolean(KEY_BG_VOICE, settings.backgroundVoiceEnabled)
            .putBoolean(KEY_COMPOSER_PREDICTIONS, settings.composerPredictionsEnabled)
            .apply()
    }
}
