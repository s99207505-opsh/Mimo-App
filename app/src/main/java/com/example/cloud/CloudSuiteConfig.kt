package com.example.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import com.example.BuildConfig
import com.example.data.model.AssistantMode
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

enum class CloudProvider(
    val id: String,
    val displayName: String,
    val roleLabel: String,
    val baseUrl: String
) {
    GEMINI(
        id = "gemini",
        displayName = "Gemini (Principal)",
        roleLabel = "Modelos Mimo Flash / Pro / Thinking, Imagens, Multimodal e Voz ao Vivo",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta"
    ),
    GEMINI_BACKUP(
        id = "gemini_backup",
        displayName = "Gemini (Backup)",
        roleLabel = "Failover automático de cota para modelos Gemini",
        baseUrl = "https://generativelanguage.googleapis.com/v1beta"
    ),
    NVIDIA_NIM(
        id = "nvidia_nim",
        displayName = "NVIDIA NIM",
        roleLabel = "Modelos Open-Weight (DeepSeek R1/V3, Llama, Qwen, Nemotron) nos 3 tiers",
        baseUrl = "https://integrate.api.nvidia.com/v1"
    ),
    E2B(
        id = "e2b",
        displayName = "E2B Sandbox",
        roleLabel = "Code Interpreter e Análise Avançada de Dados em microVM Firecracker",
        baseUrl = "https://api.e2b.app"
    ),
    DAYTONA(
        id = "daytona",
        displayName = "Daytona Cloud",
        roleLabel = "Codex Cloud, Terminal Linux, Git e Workspaces persistentes",
        baseUrl = "https://app.daytona.io/api"
    ),
    BROWSERBASE(
        id = "browserbase",
        displayName = "Browserbase",
        roleLabel = "Navegador em Nuvem (Live View), Busca Web e Fetch rápido",
        baseUrl = "https://api.browserbase.com/v1"
    ),
    BROWSERLESS(
        id = "browserless",
        displayName = "Browserless",
        roleLabel = "Smart Scrape, Ações no Navegador, Screenshots e PDFs de sites",
        baseUrl = "https://production-sfo.browserless.io"
    )
}

enum class ModelRoutingEngine(
    val id: String,
    val label: String,
    val description: String
) {
    AUTO_HYBRID(
        id = "auto_hybrid",
        label = "Auto Híbrido (Gemini + NVIDIA NIM)",
        description = "Combina Gemini e NVIDIA NIM conforme o perfil do modelo com failover automático."
    ),
    GEMINI_ONLY(
        id = "gemini_only",
        label = "Somente Gemini",
        description = "Usa Gemini principal com fallback automático para a chave de backup."
    ),
    NVIDIA_NIM_ONLY(
        id = "nvidia_nim_only",
        label = "Somente NVIDIA NIM",
        description = "Roteia Flash, Pro e Thinking diretamente pelos modelos hospedados na NVIDIA NIM."
    );

    companion object {
        fun fromId(raw: String?): ModelRoutingEngine =
            entries.firstOrNull { it.id == raw } ?: AUTO_HYBRID
    }
}

enum class ReasoningEffort(
    val id: String,
    val label: String,
    val shortLabel: String,
    val geminiThinkingLevel: String,
    val thinkingBudgetTokens: Int
) {
    INSTANT(
        id = "instant",
        label = "Instantâneo",
        shortLabel = "Instant",
        geminiThinkingLevel = "LOW",
        thinkingBudgetTokens = 0
    ),
    MEDIUM(
        id = "medium",
        label = "Equilibrado",
        shortLabel = "Médio",
        geminiThinkingLevel = "MEDIUM",
        thinkingBudgetTokens = 2048
    ),
    HIGH(
        id = "high",
        label = "Raciocínio Alto",
        shortLabel = "Alto",
        geminiThinkingLevel = "HIGH",
        thinkingBudgetTokens = 8192
    ),
    DEEP(
        id = "deep",
        label = "Profundo / Max",
        shortLabel = "Profundo",
        geminiThinkingLevel = "HIGH",
        thinkingBudgetTokens = 16384
    );

    companion object {
        fun fromId(raw: String?): ReasoningEffort =
            entries.firstOrNull { it.id == raw } ?: MEDIUM

        fun defaultFor(mode: AssistantMode): ReasoningEffort = when {
            mode.isFlashModel -> INSTANT
            mode.isThinkModel -> DEEP
            else -> MEDIUM
        }
    }
}

data class ModelTierProfile(
    val mode: AssistantMode,
    val geminiCandidates: List<String>,
    val nimCandidates: List<String>,
    val maxOutputTokens: Int,
    val defaultEffort: ReasoningEffort,
    val enableCrossVerification: Boolean,
    val allowAutonomousTools: Boolean
)

object MimoModelCatalog {
    val imageCandidates: List<String> = listOf(
        "gemini-2.5-flash-image",
        "gemini-2.5-flash-image-preview",
        "gemini-2.0-flash-preview-image-generation",
        "gemini-3.1-flash-image",
        "gemini-nano-banana-2.1",
        "gemini-3.1-flash-lite-image",
        "imagen-3.0-generate-002"
    )

    fun profileFor(mode: AssistantMode): ModelTierProfile = when {
        // Mimo Flash — "Respostas rápidas e leves para o dia a dia"
        mode.isFlashModel -> ModelTierProfile(
            mode = mode,
            geminiCandidates = listOf(
                "gemini-2.5-flash",
                "gemini-3.8-flash",
                "gemini-2.5-flash-lite",
                "gemini-3.5-flash-lite",
                "gemini-2.0-flash"
            ),
            nimCandidates = listOf(
                "meta/llama-3.3-70b-instruct",
                "nvidia/llama-3.1-nemotron-nano-8b-v1",
                "mistralai/mistral-small-24b-instruct",
                "qwen/qwen2.5-7b-instruct",
                "meta/llama-3.1-8b-instruct"
            ),
            maxOutputTokens = 2048,
            defaultEffort = ReasoningEffort.INSTANT,
            enableCrossVerification = false,
            allowAutonomousTools = true
        )

        // Mimo Thinking — "Raciocínio profundo passo a passo"
        mode.isThinkModel -> ModelTierProfile(
            mode = mode,
            geminiCandidates = listOf(
                "gemini-2.5-pro",
                "gemini-3.8-flash",
                "gemini-2.5-flash",
                "gemini-2.0-flash-thinking-exp"
            ),
            nimCandidates = listOf(
                "deepseek-ai/deepseek-r1",
                "deepseek-ai/deepseek-r1-0528",
                "nvidia/llama-3.3-nemotron-super-49b-v1.5",
                "nvidia/llama-3.1-nemotron-ultra-253b-v1",
                "qwen/qwq-32b",
                "qwen/qwen3-235b-a22b",
                "deepseek-ai/deepseek-v3.2",
                "meta/llama-3.3-70b-instruct"
            ),
            maxOutputTokens = 8192,
            defaultEffort = ReasoningEffort.DEEP,
            enableCrossVerification = true,
            allowAutonomousTools = true
        )

        // Mimo Pro — "Equilíbrio ideal entre inteligência e fluidez"
        else -> ModelTierProfile(
            mode = mode,
            geminiCandidates = listOf(
                "gemini-2.5-pro",
                "gemini-2.5-flash",
                "gemini-3.8-flash",
                "gemini-2.0-flash"
            ),
            nimCandidates = listOf(
                "deepseek-ai/deepseek-v3.2",
                "deepseek-ai/deepseek-v3.1",
                "meta/llama-4-maverick-17b-128e-instruct",
                "qwen/qwen3-235b-a22b",
                "moonshotai/kimi-k2-instruct",
                "nvidia/llama-3.3-nemotron-super-49b-v1.5",
                "meta/llama-3.3-70b-instruct"
            ),
            maxOutputTokens = 4096,
            defaultEffort = ReasoningEffort.MEDIUM,
            enableCrossVerification = false,
            allowAutonomousTools = true
        )
    }
}

data class CloudSuiteConfig(
    val geminiKey: String = "",
    val geminiBackupKey: String = "",
    val nvidiaNimKey: String = "",
    val e2bKey: String = "",
    val daytonaKey: String = "",
    val browserbaseKey: String = "",
    val browserlessKey: String = "",
    val routingEngine: ModelRoutingEngine = ModelRoutingEngine.AUTO_HYBRID,
    val preferredFlashNimModel: String = "",
    val preferredProNimModel: String = "",
    val preferredThinkNimModel: String = ""
) {
    fun keyFor(provider: CloudProvider): String = when (provider) {
        CloudProvider.GEMINI -> geminiKey
        CloudProvider.GEMINI_BACKUP -> geminiBackupKey
        CloudProvider.NVIDIA_NIM -> nvidiaNimKey
        CloudProvider.E2B -> e2bKey
        CloudProvider.DAYTONA -> daytonaKey
        CloudProvider.BROWSERBASE -> browserbaseKey
        CloudProvider.BROWSERLESS -> browserlessKey
    }.trim()

    fun hasAnyAiEngine(): Boolean =
        geminiKey.isNotBlank() || geminiBackupKey.isNotBlank() || nvidiaNimKey.isNotBlank()

    fun hasSandbox(): Boolean = e2bKey.isNotBlank() || daytonaKey.isNotBlank()
    fun hasCloudBrowser(): Boolean = browserbaseKey.isNotBlank() || browserlessKey.isNotBlank()

    fun configuredCount(): Int = CloudProvider.entries.count { keyFor(it).isNotBlank() }

    fun withKey(provider: CloudProvider, value: String): CloudSuiteConfig {
        val cleaned = value.trim()
        return when (provider) {
            CloudProvider.GEMINI -> copy(geminiKey = cleaned)
            CloudProvider.GEMINI_BACKUP -> copy(geminiBackupKey = cleaned)
            CloudProvider.NVIDIA_NIM -> copy(nvidiaNimKey = cleaned)
            CloudProvider.E2B -> copy(e2bKey = cleaned)
            CloudProvider.DAYTONA -> copy(daytonaKey = cleaned)
            CloudProvider.BROWSERBASE -> copy(browserbaseKey = cleaned)
            CloudProvider.BROWSERLESS -> copy(browserlessKey = cleaned)
        }
    }

    override fun toString(): String =
        "CloudSuiteConfig(configured=${configuredCount()}/${CloudProvider.entries.size}, engine=${routingEngine.id})"

    companion object {
        fun fromBuildConfigDefaults(): CloudSuiteConfig = CloudSuiteConfig(
            geminiKey = readBuildField("GEMINI_API_KEY"),
            geminiBackupKey = readBuildField("GEMINI_API_KEY_BACKUP"),
            nvidiaNimKey = readBuildField("NVIDIA_NIM_API_KEY"),
            e2bKey = readBuildField("E2B_API_KEY"),
            daytonaKey = readBuildField("DAYTONA_API_KEY"),
            browserbaseKey = readBuildField("BROWSERBASE_API_KEY"),
            browserlessKey = readBuildField("BROWSERLESS_API_KEY")
        )

        private fun readBuildField(name: String): String = runCatching {
            val field = BuildConfig::class.java.getDeclaredField(name)
            (field.get(null) as? String).orEmpty().trim()
        }.getOrDefault("")
    }
}

/**
 * Hardware-backed AES-256-GCM encrypted store for Mimo's 6-provider Cloud Suite keys.
 * Falls back gracefully to BuildConfig defaults (from gitignored .env / CI Secrets) for any unset field
 * and falls back cleanly in JVM/Robolectric tests where AndroidKeyStore is unavailable.
 */
class CloudSuiteKeysStore(context: Context) {
    private val appContext = context.applicationContext
    private val profile = if (FirebaseApp.getApps(appContext).isEmpty()) "local"
    else FirebaseAuth.getInstance().currentUser?.uid?.let { "uid:$it" } ?: "local"

    private val alias = "mimo_cloud_" + MessageDigest.getInstance("SHA-256")
        .digest(profile.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 255) }
    private val encryptedFile = AtomicFile(File(appContext.noBackupFilesDir, "$alias.enc"))
    private val plainFallbackPrefs = appContext.getSharedPreferences("mimo_cloud_suite_meta", Context.MODE_PRIVATE)

    private companion object {
        val lock = Any()
    }

    private fun secretKey(create: Boolean): SecretKey? = runCatching {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        if (!create) return null
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }.getOrNull()

    fun load(): CloudSuiteConfig = synchronized(lock) {
        val defaults = CloudSuiteConfig.fromBuildConfigDefaults()
        val storedJson = readRawJson() ?: return@synchronized defaults
        val obj = runCatching { JSONObject(storedJson) }.getOrNull() ?: return@synchronized defaults

        fun pick(field: String, fallback: String): String {
            return if (obj.has(field)) obj.optString(field, "").trim() else fallback
        }

        CloudSuiteConfig(
            geminiKey = pick("geminiKey", defaults.geminiKey),
            geminiBackupKey = pick("geminiBackupKey", defaults.geminiBackupKey),
            nvidiaNimKey = pick("nvidiaNimKey", defaults.nvidiaNimKey),
            e2bKey = pick("e2bKey", defaults.e2bKey),
            daytonaKey = pick("daytonaKey", defaults.daytonaKey),
            browserbaseKey = pick("browserbaseKey", defaults.browserbaseKey),
            browserlessKey = pick("browserlessKey", defaults.browserlessKey),
            routingEngine = ModelRoutingEngine.fromId(obj.optString("routingEngine", defaults.routingEngine.id)),
            preferredFlashNimModel = obj.optString("preferredFlashNimModel", ""),
            preferredProNimModel = obj.optString("preferredProNimModel", ""),
            preferredThinkNimModel = obj.optString("preferredThinkNimModel", "")
        )
    }

    fun save(config: CloudSuiteConfig) = synchronized(lock) {
        val obj = JSONObject()
            .put("geminiKey", config.geminiKey.trim())
            .put("geminiBackupKey", config.geminiBackupKey.trim())
            .put("nvidiaNimKey", config.nvidiaNimKey.trim())
            .put("e2bKey", config.e2bKey.trim())
            .put("daytonaKey", config.daytonaKey.trim())
            .put("browserbaseKey", config.browserbaseKey.trim())
            .put("browserlessKey", config.browserlessKey.trim())
            .put("routingEngine", config.routingEngine.id)
            .put("preferredFlashNimModel", config.preferredFlashNimModel.trim())
            .put("preferredProNimModel", config.preferredProNimModel.trim())
            .put("preferredThinkNimModel", config.preferredThinkNimModel.trim())

        val payload = obj.toString().toByteArray(Charsets.UTF_8)
        val key = secretKey(create = true)
        if (key != null) {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encrypted = cipher.iv + cipher.doFinal(payload)
            val stream = encryptedFile.startWrite()
            try {
                stream.write(encrypted)
                encryptedFile.finishWrite(stream)
            } catch (e: Exception) {
                encryptedFile.failWrite(stream)
                throw e
            }
        } else {
            // Test/Robolectric fallback where AndroidKeyStore is absent
            plainFallbackPrefs.edit().putString(alias, obj.toString()).apply()
        }
    }

    private fun readRawJson(): String? {
        val key = secretKey(create = false)
        if (key != null && (encryptedFile.baseFile.exists() || File(encryptedFile.baseFile.path + ".bak").exists())) {
            return runCatching {
                val bytes = encryptedFile.readFully()
                if (bytes.size <= 12) return null
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
                String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
            }.getOrNull()
        }
        return plainFallbackPrefs.getString(alias, null)
    }
}
