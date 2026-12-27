package com.example.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.data.model.WebSearchSource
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
import java.io.ByteArrayOutputStream
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class GeminiInlineMedia(
    val mimeType: String,
    val base64Data: String
)

data class GeminiToolCall(
    val name: String,
    val args: JSONObject
)

data class GeminiTurnResult(
    val text: String,
    val thoughts: String,
    val toolCalls: List<GeminiToolCall>,
    val searchQueries: List<String>,
    val webSources: List<WebSearchSource>,
    val modelUsed: String,
    val rawModelParts: JSONArray
)

/**
 * Direct REST client for Google Gemini API (supports both AQ.* and AIza* keys via x-goog-api-key).
 * Handles automatic key failover (primary -> backup), dynamic model discovery, streaming SSE,
 * native Google Search grounding, multimodal attachments (Image/PDF/Audio/Video),
 * function calling (agentic tool loops), and native image generation/editing.
 */
class GeminiDirectClient(
    private val http: OkHttpClient = defaultHttpClient
) {
    companion object {
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val modelCache = ConcurrentHashMap<String, Pair<Long, List<String>>>()

        private val defaultHttpClient: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(150, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .callTimeout(180, TimeUnit.SECONDS)
            .build()

        fun encodeBitmapJpeg(bitmap: Bitmap, quality: Int = 84): String {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }
    }

    suspend fun listModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) { "Chave Gemini não configurada." }
        val cacheKey = cleanKey.take(12) + "_" + cleanKey.length
        val cached = modelCache[cacheKey]
        val now = System.currentTimeMillis()
        if (cached != null && now - cached.first < 10 * 60_000L) {
            return@withContext cached.second
        }

        val req = Request.Builder()
            .url("$BASE_URL/models?pageSize=1000")
            .header("x-goog-api-key", cleanKey)
            .get()
            .build()

        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw GeminiHttpException(res.code, "Gemini HTTP ${res.code}: ${res.body?.string()?.take(240)}")
            }
            val root = JSONObject(res.body?.string().orEmpty())
            val models = root.optJSONArray("models") ?: JSONArray()
            val names = buildList {
                for (i in 0 until models.length()) {
                    val item = models.optJSONObject(i) ?: continue
                    val methods = item.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                    if (!methods.contains("generateContent")) continue
                    val id = item.optString("name").removePrefix("models/").trim()
                    if (id.isNotBlank()) add(id)
                }
            }
            modelCache[cacheKey] = now to names
            names
        }
    }

    suspend fun ping(apiKey: String): Result<String> = runCatching {
        val models = listModels(apiKey)
        val count = models.size
        val sample = models.firstOrNull { it.contains("gemini") } ?: models.firstOrNull().orEmpty()
        "OK ($count modelos · ex: $sample)"
    }

    suspend fun pickBestModel(
        apiKey: String,
        preferredCandidates: List<String>,
        forImage: Boolean = false
    ): String {
        val available = runCatching { listModels(apiKey) }.getOrDefault(emptyList())
        if (available.isEmpty()) return preferredCandidates.first()

        for (candidate in preferredCandidates) {
            if (available.any { it.equals(candidate, ignoreCase = true) }) {
                return available.first { it.equals(candidate, ignoreCase = true) }
            }
        }
        return if (forImage) {
            available.firstOrNull { it.contains("image", ignoreCase = true) || it.contains("nano-banana", ignoreCase = true) }
                ?: preferredCandidates.first()
        } else {
            available.firstOrNull {
                it.startsWith("gemini-", ignoreCase = true) &&
                    !it.contains("embedding") &&
                    !it.contains("image") &&
                    !it.contains("tts") &&
                    !it.contains("live")
            } ?: preferredCandidates.first()
        }
    }

    suspend fun generateTurnWithTools(
        apiKeys: List<String>,
        preferredModels: List<String>,
        systemInstruction: String,
        contents: JSONArray,
        functionDeclarations: JSONArray?,
        enableGoogleSearch: Boolean,
        effort: ReasoningEffort,
        maxOutputTokens: Int,
        onStreamChunk: (visibleDelta: String, thoughtDelta: String, queries: List<String>, sources: List<WebSearchSource>) -> Unit
    ): GeminiTurnResult = withContext(Dispatchers.IO) {
        val validKeys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        require(validKeys.isNotEmpty()) { "Nenhuma chave Gemini configurada." }

        var lastError: Throwable? = null
        for (key in validKeys) {
            val resolvedModel = pickBestModel(key, preferredModels, forImage = false)
            val attemptModels = (listOf(resolvedModel) + preferredModels).distinct().take(3)
            for (modelName in attemptModels) {
                ensureActive()
                try {
                    return@withContext executeStreamOrUnary(
                        apiKey = key,
                        modelName = modelName,
                        systemInstruction = systemInstruction,
                        contents = contents,
                        functionDeclarations = functionDeclarations,
                        enableGoogleSearch = enableGoogleSearch,
                        effort = effort,
                        maxOutputTokens = maxOutputTokens,
                        onStreamChunk = onStreamChunk
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GeminiHttpException) {
                    lastError = e
                    // Retry next model/key on 404 (model not found), 429 (quota), 500/503 (transient), or 401/403 (bad key)
                    if (e.code == 400 && (functionDeclarations != null || enableGoogleSearch)) {
                        // Some models reject combining Google Search + custom functionDeclarations in the same call.
                        // Retry with functionDeclarations only (our web_search tool handles browsing!)
                        try {
                            return@withContext executeStreamOrUnary(
                                apiKey = key,
                                modelName = modelName,
                                systemInstruction = systemInstruction,
                                contents = contents,
                                functionDeclarations = functionDeclarations,
                                enableGoogleSearch = false,
                                effort = effort,
                                maxOutputTokens = maxOutputTokens,
                                onStreamChunk = onStreamChunk
                            )
                        } catch (inner: Exception) {
                            lastError = inner
                        }
                    }
                    if (e.code == 429 || e.code == 401 || e.code == 403) break // Switch to backup key
                } catch (e: Exception) {
                    lastError = e
                }
            }
        }
        throw lastError ?: IllegalStateException("Não foi possível obter resposta da API Gemini.")
    }

    private fun executeStreamOrUnary(
        apiKey: String,
        modelName: String,
        systemInstruction: String,
        contents: JSONArray,
        functionDeclarations: JSONArray?,
        enableGoogleSearch: Boolean,
        effort: ReasoningEffort,
        maxOutputTokens: Int,
        onStreamChunk: (String, String, List<String>, List<WebSearchSource>) -> Unit
    ): GeminiTurnResult {
        val genConfig = JSONObject().put("maxOutputTokens", maxOutputTokens)
        if (effort != ReasoningEffort.INSTANT) {
            val thinkingObj = JSONObject().put("includeThoughts", true)
            if (effort.thinkingBudgetTokens > 0) {
                thinkingObj.put("thinkingBudget", effort.thinkingBudgetTokens)
            }
            genConfig.put("thinkingConfig", thinkingObj)
        }

        val tools = JSONArray()
        if (functionDeclarations != null && functionDeclarations.length() > 0) {
            tools.put(JSONObject().put("functionDeclarations", functionDeclarations))
        }
        if (enableGoogleSearch && (functionDeclarations == null || functionDeclarations.length() == 0)) {
            tools.put(JSONObject().put("googleSearch", JSONObject()))
        }

        val payload = JSONObject()
            .put("contents", contents)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction))))
            .put("generationConfig", genConfig)
        if (tools.length() > 0) {
            payload.put("tools", tools)
        }

        val req = Request.Builder()
            .url("$BASE_URL/models/$modelName:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val textBuilder = StringBuilder()
        val thoughtsBuilder = StringBuilder()
        val toolCalls = mutableListOf<GeminiToolCall>()
        val queries = linkedSetOf<String>()
        val sources = linkedMapOf<String, WebSearchSource>()
        val rawParts = JSONArray()

        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty().take(360)
                throw GeminiHttpException(res.code, "Gemini HTTP ${res.code} ($modelName): $errBody")
            }
            val source = res.body?.source() ?: throw IllegalStateException("Resposta vazia do Gemini.")
            while (true) {
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isBlank() || data == "[DONE]") continue
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                obj.optJSONObject("error")?.let { err ->
                    throw GeminiHttpException(err.optInt("code", 500), err.optString("message", "Erro Gemini"))
                }
                val candidate = obj.optJSONArray("candidates")?.optJSONObject(0) ?: continue
                val parts = candidate.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()

                var visibleDelta = ""
                var thoughtDelta = ""
                for (i in 0 until parts.length()) {
                    val part = parts.optJSONObject(i) ?: continue
                    rawParts.put(part)
                    val fnCall = part.optJSONObject("functionCall")
                    if (fnCall != null) {
                        val fnName = fnCall.optString("name").trim()
                        val fnArgs = fnCall.optJSONObject("args") ?: JSONObject()
                        if (fnName.isNotBlank()) {
                            toolCalls.add(GeminiToolCall(name = fnName, args = fnArgs))
                        }
                        continue
                    }
                    val t = part.optString("text", "")
                    if (t.isNotEmpty()) {
                        if (part.optBoolean("thought", false)) {
                            thoughtDelta += t
                            thoughtsBuilder.append(t)
                        } else {
                            visibleDelta += t
                            textBuilder.append(t)
                        }
                    }
                }

                val grounding = candidate.optJSONObject("groundingMetadata")
                if (grounding != null) {
                    val wq = grounding.optJSONArray("webSearchQueries")
                    if (wq != null) {
                        for (i in 0 until wq.length()) {
                            val q = wq.optString(i).trim()
                            if (q.isNotBlank()) queries.add(q)
                        }
                    }
                    val chunks = grounding.optJSONArray("groundingChunks")
                    if (chunks != null) {
                        for (i in 0 until chunks.length()) {
                            val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                            val parsed = parseGroundingWebSource(
                                title = web.optString("title"),
                                uri = web.optString("uri"),
                                domain = web.optString("domain")
                            )
                            if (parsed != null) {
                                sources.putIfAbsent(parsed.domain.ifBlank { parsed.uri }.lowercase(), parsed)
                            }
                        }
                    }
                }

                if (visibleDelta.isNotEmpty() || thoughtDelta.isNotEmpty() || queries.isNotEmpty() || sources.isNotEmpty()) {
                    onStreamChunk(visibleDelta, thoughtDelta, queries.toList(), sources.values.toList())
                }
            }
        }

        return GeminiTurnResult(
            text = textBuilder.toString(),
            thoughts = thoughtsBuilder.toString(),
            toolCalls = toolCalls,
            searchQueries = queries.toList(),
            webSources = sources.values.toList(),
            modelUsed = modelName,
            rawModelParts = rawParts
        )
    }

    suspend fun generateImage(
        apiKeys: List<String>,
        prompt: String,
        referenceBitmaps: List<Bitmap> = emptyList()
    ): Bitmap = withContext(Dispatchers.IO) {
        val validKeys = apiKeys.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        require(validKeys.isNotEmpty()) { "Configure uma chave Gemini para gerar imagens." }

        val parts = JSONArray().put(JSONObject().put("text", prompt))
        referenceBitmaps.take(3).forEach { bmp ->
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", encodeBitmapJpeg(bmp, 86))
                )
            )
        }

        var lastErr: Throwable? = null
        for (key in validKeys) {
            val bestImageModel = pickBestModel(key, MimoModelCatalog.imageCandidates, forImage = true)
            val candidates = (listOf(bestImageModel) + MimoModelCatalog.imageCandidates).distinct().take(4)
            for (model in candidates) {
                ensureActive()
                if (model.startsWith("imagen-")) {
                    // Imagen predict endpoint
                    try {
                        val body = JSONObject()
                            .put("instances", JSONArray().put(JSONObject().put("prompt", prompt)))
                            .put("parameters", JSONObject().put("sampleCount", 1))
                        val req = Request.Builder()
                            .url("$BASE_URL/models/$model:predict")
                            .header("x-goog-api-key", key)
                            .post(body.toString().toRequestBody(JSON_MEDIA))
                            .build()
                        http.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) throw GeminiHttpException(res.code, "Imagen HTTP ${res.code}")
                            val obj = JSONObject(res.body?.string().orEmpty())
                            val b64 = obj.optJSONArray("predictions")?.optJSONObject(0)
                                ?.optString("bytesBase64Encoded").orEmpty()
                            if (b64.isNotBlank()) {
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { return@withContext it }
                            }
                        }
                    } catch (e: Exception) {
                        lastErr = e
                    }
                    continue
                }
                try {
                    val body = JSONObject()
                        .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                        .put(
                            "generationConfig",
                            JSONObject()
                                .put("responseModalities", JSONArray().put("IMAGE").put("TEXT"))
                                .put("candidateCount", 1)
                        )
                    val req = Request.Builder()
                        .url("$BASE_URL/models/$model:generateContent")
                        .header("x-goog-api-key", key)
                        .post(body.toString().toRequestBody(JSON_MEDIA))
                        .build()
                    http.newCall(req).execute().use { res ->
                        if (!res.isSuccessful) {
                            throw GeminiHttpException(res.code, "Gemini Image HTTP ${res.code} ($model)")
                        }
                        val obj = JSONObject(res.body?.string().orEmpty())
                        val outParts = obj.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                        for (i in 0 until outParts.length()) {
                            val p = outParts.optJSONObject(i) ?: continue
                            if (p.optBoolean("thought", false)) continue
                            val inline = p.optJSONObject("inlineData") ?: continue
                            if (inline.optString("mimeType").startsWith("image/")) {
                                val bytes = Base64.decode(inline.getString("data"), Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { return@withContext it }
                            }
                        }
                        throw IllegalStateException("O modelo $model não retornou imagem.")
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GeminiHttpException) {
                    lastErr = e
                    if (e.code == 429 || e.code == 401 || e.code == 403) break
                } catch (e: Exception) {
                    lastErr = e
                }
            }
        }
        throw lastErr ?: IllegalStateException("Não foi possível gerar a imagem com a API Gemini.")
    }

    private fun parseGroundingWebSource(title: String?, uri: String?, domain: String?): WebSearchSource? {
        val cleanUri = uri.orEmpty().trim()
        val cleanTitle = title.orEmpty().trim()
        val host = runCatching { if (cleanUri.isNotBlank()) URI(cleanUri).host.orEmpty() else "" }.getOrDefault("")
        val isRedirect = host.contains("vertexaisearch.cloud.google.com", ignoreCase = true) ||
            host.contains("googleapis.com", ignoreCase = true)
        val cleanDomain = when {
            !domain.isNullOrBlank() -> domain
            host.isNotBlank() && !isRedirect -> host
            cleanTitle.contains(".") && !cleanTitle.contains(" ") -> cleanTitle
            else -> ""
        }.lowercase().removePrefix("https://").removePrefix("http://").substringBefore("/").removePrefix("www.").trim()

        if (cleanDomain.isBlank() && cleanTitle.isBlank() && cleanUri.isBlank()) return null
        return WebSearchSource(
            title = cleanTitle.ifBlank { cleanDomain.ifBlank { cleanUri } },
            domain = cleanDomain,
            uri = cleanUri.ifBlank { if (cleanDomain.isNotBlank()) "https://$cleanDomain" else "" },
            faviconUrl = if (cleanDomain.isNotBlank()) "https://www.google.com/s2/favicons?domain=$cleanDomain&sz=64" else ""
        )
    }
}

class GeminiHttpException(val code: Int, message: String) : IllegalStateException(message)
