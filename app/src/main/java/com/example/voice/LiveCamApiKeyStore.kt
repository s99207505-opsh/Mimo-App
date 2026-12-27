package com.example.voice

import android.content.Context
import java.io.File

internal class LiveCamApiKeyStore(context: Context) {
    private val prefs = context.getSharedPreferences("mimo_live_cam_prefs", Context.MODE_PRIVATE)
    // Keep credentials out of Android backups, including device-to-device transfers.
    private val file = File(context.noBackupFilesDir, "mimo_live_cam_key")

    var key: String
        get() = if (file.exists()) file.readText().trim() else ""
        set(value) {
            if (value.isBlank()) check(!file.exists() || file.delete())
            else file.writeText(value.trim())
        }

    var captions: Boolean
        get() = prefs.getBoolean("captions", false)
        set(value) { prefs.edit().putBoolean("captions", value).apply() }
}
