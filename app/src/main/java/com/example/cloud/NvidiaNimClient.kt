package com.example.cloud

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class NimToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

data class NimTurnResult(
    val text: String,
    val reasoning: String,
    val toolCalls: List<NimToolCall>,
    val modelUsed: String
)

/**
 * OpenAI-compatible client for NVIDIA NIM (https://integrate.api.nvidia.com/v1).
 * Auto-discovers available models for Mimo Flash (fast), Mimo Pro (frontier), and Mimo Thinking (R1/Nemotron reasoning),
 * streams both reasoning_content and visible text, and supports function calling tool loops.
 */
class NvidiaNimClient(
    private val http: OkHttpClient = defaultHttpClient
) {
    companion object {
        const val BASE_URL = "https://integrate.api.nvidia.com/v1"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val modelCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()

        private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .build()
    }

    suspend fun listModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) { "Chave NVIDIA NIM não configurada." }
        val cacheKey = cleanKey.take(12) + "_" + cleanKey.length
        val cached = modelCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.first < 10 * 60_000L) {
            return@withContext cached.second
        }

        val req = Request.Builder()
            .url("$BASE_URL/models")
            .header("Authorization", "Bearer $cleanKey")
            .get()
            .build()

        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("NVIDIA NIM HTTP ${res.code}: ${res.body?.string()?.take(200)}")
            }
            val root = JSONObject(res.body?.string().orEmpty())
            val data = root.optJSONArray("data") ?: JSONArray()
            val ids = buildList {
                for (i in 0 until data.length()) {
                    val id = data.optJSONObject(i)?.optString("id").orEmpty().trim()
                    if (id.isNotBlank()) add(id)
                }
            }
            modelCache[cacheKey] = now to ids
            ids
        }
    }

    suspend fun ping(apiKey: String): Result<String> = runCatching {
        val models = listModels(apiKey)
        val sample = models.firstOrNull { it.contains("deepseek") || it.contains("llama") || it.contains("nemotron") }
            ?: models.firstOrNull().orEmpty()
        "OK (${models.size} modelos · ex: $sample)"
    }

    suspend fun pickBestModel(
        apiKey: String,
        preferredCandidates: List<String>,
        userOverride: String = ""
    ): String {
        val available = runCatching { listModels(apiKey) }.getOrDefault(emptyList())
        if (userOverride.isNotBlank()) {
            if (available.isEmpty() || available.any { it.equals(userOverride, ignoreCase = true) }) {
                return userOverride
            }
        }
        if (available.isEmpty()) return preferredCandidates.first()

        for (candidate in preferredCandidates) {
            val exact = available.firstOrNull { it.equals(candidate, ignoreCase = true) }
            if (exact != null) return exact
            val prefixMatch = available.firstOrNull { it.startsWith(candidate, ignoreCase = true) }
            if (prefixMatch != null) return prefixMatch
        }
        return available.firstOrNull {
            val low = it.lowercase()
            ("instruct" in low || "deepseek" in low || "nemotron" in low || "qwen" in low) &&
                "embed" !in low && "rerank" !in low && "guard" !in low && "ocr" !in low
        } ?: preferredCandidates.first()
    }

    suspend fun streamChat(
        apiKey: String,
        preferredModels: List<String>,
        userOverrideModel: String = "",
        messages: JSONArray,
        tools: JSONArray? = null,
        maxTokens: Int = 4096,
        temperature: Double = 0.6,
        onStreamChunk: (visibleDelta: String, reasoningDelta: String) -> Unit
    ): NimTurnResult = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) { "Chave NVIDIA NIM não configurada." }

        val resolved = pickBestModel(cleanKey, preferredModels, userOverrideModel)
        val attempts = (listOf(resolved) + preferredModels).distinct().take(3)
        var lastError: Throwable? = null

        for (modelId in attempts) {
            ensureActive()
            try {
                return@withContext executeStream(
                    apiKey = cleanKey,
                    modelId = modelId,
                    messages = messages,
                    tools = tools,
                    maxTokens = maxTokens,
                    temperature = temperature,
                    onStreamChunk = onStreamChunk
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                // If tools were rejected by a specific model (e.g. DeepSeek-R1), retry once without tools
                if (tools != null && tools.length() > 0 && e.message.orEmpty().contains("400")) {
                    try {
                        return@withContext executeStream(
                            apiKey = cleanKey,
                            modelId = modelId,
                            messages = messages,
                            tools = null,
                            maxTokens = maxTokens,
                            temperature = temperature,
                            onStreamChunk = onStreamChunk
                        )
                    } catch (inner: Exception) {
                        lastError = inner
                    }
                }
            }
        }
        throw lastError ?: IllegalStateException("Falha ao consultar a API NVIDIA NIM.")
    }

    private fun executeStream(
        apiKey: String,
        modelId: String,
        messages: JSONArray,
        tools: JSONArray?,
        maxTokens: Int,
        temperature: Double,
        onStreamChunk: (String, String) -> Unit
    ): NimTurnResult {
        val body = JSONObject()
            .put("model", modelId)
            .put("messages", messages)
            .put("max_tokens", maxTokens)
            .put("temperature", temperature)
            .put("stream", true)
        if (tools != null && tools.length() > 0) {
            body.put("tools", tools)
            body.put("tool_choice", "auto")
        }

        val req = Request.Builder()
            .url("$BASE_URL/chat/completions")
            .header("Authorization", "Bearer $apiKey")
            .header("Accept", "text/event-stream")
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        val textBuilder = StringBuilder()
        val reasoningBuilder = StringBuilder()
        // Accumulate streamed tool calls by index
        val toolIdByIndex = mutableMapOf<Int, String>()
        val toolNameByIndex = mutableMapOf<Int, StringBuilder>()
        val toolArgsByIndex = mutableMapOf<Int, StringBuilder>()
        var inThinkTag = false

        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val err = res.body?.string().orEmpty().take(300)
                throw IllegalStateException("NVIDIA NIM HTTP ${res.code} ($modelId): $err")
            }
            val source = res.body?.source() ?: throw IllegalStateException("Resposta vazia da NVIDIA NIM.")
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isBlank() || data == "[DONE]") break
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta") ?: continue

                var reasoningDelta = delta.opt("reasoning_content") as? String ?: ""
                var contentDelta = delta.opt("content") as? String ?: ""

                // Handle models that emit <think>...</think> inline inside content
                if (contentDelta.isNotEmpty()) {
                    if ("<think>" in contentDelta) {
                        inThinkTag = true
                        val parts = contentDelta.split("<think>", limit = 2)
                        val before = parts.getOrNull(0).orEmpty()
                        val after = parts.getOrNull(1).orEmpty()
                        contentDelta = before
                        if ("</think>" in after) {
                            val closeParts = after.split("</think>", limit = 2)
                            reasoningDelta += closeParts.getOrNull(0).orEmpty()
                            contentDelta += closeParts.getOrNull(1).orEmpty()
                            inThinkTag = false
                        } else {
                            reasoningDelta += after
                        }
                    } else if (inThinkTag) {
                        if ("</think>" in contentDelta) {
                            val closeParts = contentDelta.split("</think>", limit = 2)
                            reasoningDelta += closeParts.getOrNull(0).orEmpty()
                            contentDelta = closeParts.getOrNull(1).orEmpty()
                            inThinkTag = false
                        } else {
                            reasoningDelta += contentDelta
                            contentDelta = ""
                        }
                    }
                }

                if (reasoningDelta.isNotEmpty()) reasoningBuilder.append(reasoningDelta)
                if (contentDelta.isNotEmpty()) textBuilder.append(contentDelta)
                if (contentDelta.isNotEmpty() || reasoningDelta.isNotEmpty()) {
                    onStreamChunk(contentDelta, reasoningDelta)
                }

                val tcArray = delta.optJSONArray("tool_calls")
                if (tcArray != null) {
                    for (i in 0 until tcArray.length()) {
                        val tc = tcArray.optJSONObject(i) ?: continue
                        val idx = tc.optInt("index", i)
                        val id = tc.optString("id")
                        if (id.isNotBlank()) toolIdByIndex[idx] = id
                        val fn = tc.optJSONObject("function")
                        if (fn != null) {
                            val namePart = fn.optString("name")
                            if (namePart.isNotEmpty()) {
                                toolNameByIndex.getOrPut(idx) { StringBuilder() }.append(namePart)
                            }
                            val argsPart = fn.optString("arguments")
                            if (argsPart.isNotEmpty()) {
                                toolArgsByIndex.getOrPut(idx) { StringBuilder() }.append(argsPart)
                            }
                        }
                    }
                }
            }
        }

        val calls = toolNameByIndex.keys.sorted().mapNotNull { idx ->
            val name = toolNameByIndex[idx]?.toString()?.trim().orEmpty()
            if (name.isBlank()) return@mapNotNull null
            NimToolCall(
                id = toolIdByIndex[idx] ?: "call_$idx",
                name = name,
                argumentsJson = toolArgsByIndex[idx]?.toString().orEmpty().ifBlank { "{}" }
            )
        }

        return NimTurnResult(
            text = textBuilder.toString(),
            reasoning = reasoningBuilder.toString(),
            toolCalls = calls,
            modelUsed = modelId
        )
    }
}
