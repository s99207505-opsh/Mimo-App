package com.example.data.repository

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal enum class ApiSlot(val image: Boolean, val title: String) {
    TEXT_1(false, "Texto 1"), TEXT_2(false, "Texto 2"),
    IMAGE_1(true, "Imagem 1"), IMAGE_2(true, "Imagem 2")
}

internal enum class AiProvider(val title: String, val base: String, val images: Boolean = false) {
    GEMINI("Gemini", "https://generativelanguage.googleapis.com/v1beta", true),
    NVIDIA_NIM("NVIDIA NIM", "https://integrate.api.nvidia.com/v1"),
    OPENAI("OpenAI (GPT)", "https://api.openai.com/v1", true),
    GROQ("Groq", "https://api.groq.com/openai/v1"),
    DEEPSEEK("DeepSeek", "https://api.deepseek.com"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1")
}

internal data class PersonalApi(val provider: AiProvider, val key: String, val model: String) {
    override fun toString() = provider.title + " · " + model
}
internal data class ApiState(
    val saved: Map<ApiSlot, PersonalApi> = emptyMap(),
    val active: Set<ApiSlot> = emptySet()
) {
    fun select(image: Boolean, slot: ApiSlot?): ApiState {
        require(slot == null || (slot.image == image && slot in saved))
        return copy(active = active.filterNot { it.image == image }.toSet() + listOfNotNull(slot))
    }
    fun save(slot: ApiSlot, api: PersonalApi): ApiState =
        copy(saved = saved + (slot to api)).select(slot.image, slot)
    fun remove(slot: ApiSlot) = copy(saved = saved - slot, active = active - slot)
    fun selected(image: Boolean) = active.firstOrNull { it.image == image }?.let { saved.getValue(it) }
}

internal class PersonalApis(context: Context) {
    private val profile = if (FirebaseApp.getApps(context).isEmpty()) "guest"
        else FirebaseAuth.getInstance().currentUser?.uid?.let { "uid:$it" } ?: "guest"
    val guest get() = profile == "guest"
    private val alias = "mimo_api_" + MessageDigest.getInstance("SHA-256")
        .digest(profile.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    private val file = AtomicFile(File(context.noBackupFilesDir, alias))
    private companion object { val lock = Any() }

    private fun secret(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }

    fun read(): ApiState = synchronized(lock) {
        if (!file.baseFile.exists() && !File(file.baseFile.path + ".bak").exists()) return@synchronized ApiState()
        val bytes = file.readFully()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(false), GCMParameterSpec(128, bytes, 0, 12))
        val obj = JSONObject(String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
        val saved = mutableMapOf<ApiSlot, PersonalApi>()
        val active = mutableSetOf<ApiSlot>()
        for (slot in ApiSlot.values()) {
            val item = obj.optJSONObject(slot.name) ?: continue
            saved[slot] = PersonalApi(AiProvider.valueOf(item.getString("provider")), item.getString("key"), item.getString("model"))
            if (item.getBoolean("active")) active.add(slot)
        }
        ApiState(saved, active)
    }

    fun write(state: ApiState) = synchronized(lock) {
        if (state.saved.isEmpty()) {
            file.delete()
            return@synchronized
        }
        val obj = JSONObject()
        state.saved.forEach { (slot, api) ->
            obj.put(slot.name, JSONObject().put("provider", api.provider.name).put("key", api.key).put("model", api.model)
                .put("active", slot in state.active))
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret(true))
        check(cipher.iv.size == 12)
        val encrypted = cipher.iv + cipher.doFinal(obj.toString().toByteArray())
        val stream = file.startWrite()
        try {
            stream.write(encrypted)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }
}
