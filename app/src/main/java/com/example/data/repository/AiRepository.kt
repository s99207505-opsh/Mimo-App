package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.example.cloud.CloudSuiteConfig
import com.example.cloud.CloudSuiteKeysStore
import com.example.cloud.GeminiInlineMedia
import com.example.cloud.MimoAgentOrchestrator
import com.example.cloud.OrchestrationRequest
import com.example.cloud.ProviderHealthStatus
import com.example.cloud.ReasoningEffort
import com.example.data.model.ActiveChatTool
import com.example.data.model.AssistantMode
import com.example.data.model.CanvasArtifactDraft
import com.example.data.model.ChatMessage
import com.example.data.model.CloudMediaOutput
import com.example.data.model.ReferencePhoto
import com.example.data.model.SavedMemoryDraft
import com.example.data.model.ScheduledTaskDraft
import com.example.data.model.WebSearchSource
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "AiRepository"
private const val FLASH_MODEL = "gemini-3.8-flash"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val IMAGE_MODEL = "gemini-nano-banana-2.1"
private const val IMAGE_FALLBACK_MODEL = "gemini-3.1-flash-lite-image"

private const val FLASH_PRIMARY_TIMEOUT_MS = 24_000L
private const val PRO_PRIMARY_TIMEOUT_MS = 32_000L
private const val THINK_PRIMARY_TIMEOUT_MS = 48_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L
private const val THINK_FALLBACK_TIMEOUT_MS = 28_000L
private const val IMAGE_PRIMARY_TIMEOUT_MS = 55_000L
private const val IMAGE_FALLBACK_TIMEOUT_MS = 45_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class AiStreamUpdate(
    val accumulatedText: String,
    val thoughtSummary: String,
    val searchQueries: List<String>,
    val webSources: List<WebSearchSource> = emptyList(),
    val activeCommands: List<String>,
    val isSearching: Boolean,
    val thinkingDurationSeconds: Int = 0,
    val work: List<String> = emptyList(),
    val mediaOutputs: List<CloudMediaOutput> = emptyList(),
    val liveBrowserUrl: String? = null,
    val canvasDrafts: List<CanvasArtifactDraft> = emptyList(),
    val savedMemories: List<SavedMemoryDraft> = emptyList(),
    val scheduledTasks: List<ScheduledTaskDraft> = emptyList(),
    val followUpSuggestions: List<String> = emptyList(),
    val modelBadge: String = ""
)

data class AiStreamResult(
    val fullText: String,
    val thoughtSummary: String,
    val searchQueries: List<String>,
    val webSources: List<WebSearchSource> = emptyList(),
    val activeCommands: List<String>,
    val thinkingDurationSeconds: Int = 0,
    val work: List<String> = emptyList(),
    val mediaOutputs: List<CloudMediaOutput> = emptyList(),
    val liveBrowserUrl: String? = null,
    val canvasDrafts: List<CanvasArtifactDraft> = emptyList(),
    val savedMemories: List<SavedMemoryDraft> = emptyList(),
    val scheduledTasks: List<ScheduledTaskDraft> = emptyList(),
    val followUpSuggestions: List<String> = emptyList(),
    val modelBadge: String = ""
)

class AiRepository(context: android.content.Context? = null) {
    private val server = context?.let { MimoServer(it.applicationContext) }
    private val cloudKeysStore = context?.let { CloudSuiteKeysStore(it.applicationContext) }
    val orchestrator: MimoAgentOrchestrator = MimoAgentOrchestrator()

    fun loadCloudConfig(): CloudSuiteConfig =
        cloudKeysStore?.load() ?: CloudSuiteConfig.fromBuildConfigDefaults()

    fun saveCloudConfig(config: CloudSuiteConfig) {
        cloudKeysStore?.save(config)
    }

    fun usesCloudSuite(): Boolean = loadCloudConfig().hasAnyAiEngine()

    suspend fun testAllCloudApis(config: CloudSuiteConfig = loadCloudConfig()): List<ProviderHealthStatus> =
        orchestrator.testAllConnections(config)

    val usesSharedServer get() = server != null && !usesCloudSuite()

    // Check before changing history. The database reserves atomically again at generation.
    suspend fun checkAccess(mode: AssistantMode, image: Boolean = false) {
        if (usesCloudSuite()) return
        if (server == null || server.usesPersonal(image)) return
        val balance = server.balance()
        val cost = when {
            image -> 10
            mode.isThinkModel -> 3
            mode.isFlashModel -> 1
            else -> 2
        }
        check(balance.remaining >= cost && (!image || balance.images > 0)) {
            balance.limitMessage()
        }
        check(balance.sharedRemaining >= cost && (!image || balance.sharedImages > 0)) { SHARED_LIMIT }
        check(balance.configured && !balance.providerUnavailable) { MODEL_UNAVAILABLE }
    }

    private val titleModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = generationConfig {
                maxOutputTokens = 64
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val imageGenerationModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
                thinkingConfig = thinkingConfig {
                    // gemini-nano-banana-2.1 supports MINIMAL, MEDIUM, HIGH (never LOW)
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    private val imageFallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = IMAGE_FALLBACK_MODEL,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    private fun buildSystemInstruction(
        mode: AssistantMode,
        customInstructions: String,
        userDisplayName: String,
        voiceFriendly: Boolean,
        deepSearch: Boolean,
        thinkMode: Boolean
    ): Content = content {
        val sb = StringBuilder()
        val todayFormatted = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date())
        sb.append("Seu nome é Mimo, um assistente de IA moderno e inteligente.\n")
        sb.append("Data atual: ").append(todayFormatted).append(".\n")
        sb.append(mode.systemGuidance)
        if (userDisplayName.isNotBlank()) {
            sb.append("\nO nome do usuário é ").append(userDisplayName).append(".")
        }
        sb.append("\nVocê tem acesso em tempo real à ferramenta Google Search. Sempre que o usuário pedir para pesquisar, buscar ou procurar algo na internet, ou perguntar sobre notícias, eventos recentes, jogos, memes, lançamentos, preços, atualizações, sites, links ou fatos verificáveis, USE obrigatoriamente a ferramenta Google Search para obter dados reais e atualizados antes de responder.")
        sb.append("\nQuando houver uma foto de referência real e verificada dos resultados da pesquisa (NUNCA invente URLs de imagem), você pode incluí-la no topo da resposta usando o formato [FOTO_REF: url_https_da_imagem | legenda curta | Nome do Site | url_da_fonte].")
        if (deepSearch) {
            sb.append("\nPesquisa web solicitada explicitamente: execute buscas no Google Search antes de responder e traga detalhes precisos e atualizados das fontes encontradas.")
        }
        if (thinkMode || mode.isThinkModel) {
            sb.append("\nModo Mimo Thinking ativado: raciocine passo a passo com rigor lógico antes de concluir, validando hipóteses e apresentando a solução de forma estruturada e transparente.")
        }
        if (customInstructions.isNotBlank()) {
            sb.append("\nInstruções personalizadas do usuário:\n").append(customInstructions)
        }
        if (voiceFriendly) {
            sb.append("\nVocê está no modo de conversa por voz. Responda de forma fluida, conversacional e natural para leitura em voz alta, evitando tabelas longas ou excesso de símbolos Markdown.")
        } else {
            sb.append("\nVocê tem acesso nativo ao gerador de imagens Gemini. Se o usuário pedir para gerar, criar, desenhar, ilustrar, fazer ou editar uma imagem, foto, arte, logo ou papel de parede, responda EXCLUSIVAMENTE com a tag: [GERAR_IMAGEM: <descrição visual detalhada em inglês>]. Nunca diga que você não pode gerar imagens.")
        }
        text(sb.toString())
    }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: Content,
        enableGoogleSearch: Boolean
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemInstruction,
        tools = if (enableGoogleSearch) listOf(Tool.googleSearch()) else null,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
                includeThoughts = true
            }
        }
    )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        primaryTimeoutMs: Long = PRO_PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${primaryTimeoutMs}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
    }

    suspend fun streamReply(
        historyMessages: List<ChatMessage>,
        userPrompt: String,
        attachmentBitmap: Bitmap?,
        attachmentText: String? = null,
        mode: AssistantMode,
        customInstructions: String,
        userDisplayName: String,
        voiceFriendly: Boolean = false,
        deepSearch: Boolean = false,
        thinkMode: Boolean = false,
        attachmentName: String? = null,
        activeTool: ActiveChatTool = ActiveChatTool.NONE,
        reasoningEffort: ReasoningEffort? = null,
        extraReferenceBitmaps: List<Bitmap> = emptyList(),
        attachmentInlineMedia: GeminiInlineMedia? = null,
        projectInstructions: String = "",
        memoryContext: String = "",
        recentHistoryDigest: String = "",
        activeAssistantDirective: String = "",
        visualAnswersRich: Boolean = true,
        temporaryChat: Boolean = false,
        enableFollowUpSuggestions: Boolean = true,
        onUpdate: (AiStreamUpdate) -> Unit
    ): AiStreamResult {
        val effectiveThink = thinkMode || mode.isThinkModel
        val explicitSearchIntent = deepSearch || detectSearchIntent(userPrompt)
        val cloudConfig = loadCloudConfig()
        val hasPersonalOverride = runCatching { server?.usesPersonal(false) == true }.getOrDefault(false)
        if (cloudConfig.hasAnyAiEngine() && !hasPersonalOverride) {
            val resolvedEffort = reasoningEffort ?: ReasoningEffort.defaultFor(mode)
            val resolvedTool = if (activeTool == ActiveChatTool.NONE && deepSearch) {
                ActiveChatTool.DEEP_RESEARCH
            } else {
                activeTool
            }
            return orchestrator.orchestrateReply(
                request = OrchestrationRequest(
                    config = cloudConfig,
                    history = historyMessages,
                    userPrompt = userPrompt,
                    mode = mode,
                    reasoningEffort = resolvedEffort,
                    activeTool = resolvedTool,
                    attachmentBitmap = attachmentBitmap,
                    extraReferenceBitmaps = extraReferenceBitmaps,
                    attachmentText = attachmentText,
                    attachmentName = attachmentName,
                    attachmentInlineMedia = attachmentInlineMedia,
                    customInstructions = customInstructions,
                    projectInstructions = projectInstructions,
                    memoryContext = memoryContext,
                    recentHistoryDigest = recentHistoryDigest,
                    activeAssistantDirective = activeAssistantDirective,
                    userDisplayName = userDisplayName,
                    voiceFriendly = voiceFriendly,
                    visualAnswersRich = visualAnswersRich,
                    temporaryChat = temporaryChat,
                    enableFollowUpSuggestions = enableFollowUpSuggestions
                ),
                onUpdate = onUpdate
            )
        }
        if (server != null) return server.reply(
            historyMessages, userPrompt, attachmentBitmap, attachmentText, attachmentName, mode,
            customInstructions, voiceFriendly, explicitSearchIntent, onUpdate
        )
        val sysInstruction = buildSystemInstruction(
            mode = mode,
            customInstructions = customInstructions,
            userDisplayName = userDisplayName,
            voiceFriendly = voiceFriendly,
            deepSearch = explicitSearchIntent,
            thinkMode = effectiveThink
        )
        val (primaryName, fallbackName, primaryLevel, fallbackLevel) = when {
            // Mimo Flash -> regular Flash model (gemini-3.8-flash), fallback Flash-Lite (avoid MINIMAL on 3.8-flash / 4-hydrogen)
            mode.isFlashModel -> Quad(FLASH_MODEL, FALLBACK_MODEL, ThinkingLevel.LOW, ThinkingLevel.LOW)
            // Mimo Thinking -> high model (gemini-4-hydrogen) at max SDK thinking effort (HIGH; XHIGH unsupported by Firebase AI Logic SDK)
            effectiveThink -> Quad(PRIMARY_MODEL, FLASH_MODEL, ThinkingLevel.HIGH, ThinkingLevel.HIGH)
            // Mimo Pro -> high model (gemini-4-hydrogen) with balanced deeper reasoning
            else -> Quad(PRIMARY_MODEL, FLASH_MODEL, ThinkingLevel.MEDIUM, ThinkingLevel.LOW)
        }
        val primaryTimeoutMs = when {
            mode.isFlashModel -> FLASH_PRIMARY_TIMEOUT_MS
            effectiveThink -> THINK_PRIMARY_TIMEOUT_MS
            else -> PRO_PRIMARY_TIMEOUT_MS
        }
        val fallbackTimeoutMs = if (effectiveThink) THINK_FALLBACK_TIMEOUT_MS else FALLBACK_TIMEOUT_MS
        val primary = createChatModel(primaryName, primaryLevel, sysInstruction, enableGoogleSearch = true)
        val fallback = createChatModel(fallbackName, fallbackLevel, sysInstruction, enableGoogleSearch = true)
        val noToolsFallback = createChatModel(FALLBACK_MODEL, ThinkingLevel.LOW, sysInstruction, enableGoogleSearch = false)

        val recentHistory = historyMessages
            .takeLast(24)
            .map { msg ->
                val role = if (msg.role == "model") "model" else "user"
                content(role) { text(msg.text) }
            }

        val combinedPrompt = buildString {
            if (!attachmentText.isNullOrBlank()) {
                append("Conteúdo do arquivo anexado:\n")
                append(attachmentText.take(12_000))
                append("\n\n")
            }
            append(
                userPrompt.ifBlank {
                    if (attachmentBitmap != null) "Analise esta imagem com detalhes."
                    else "Analise este arquivo com detalhes."
                }
            )
        }

        val currentTurn = content("user") {
            if (attachmentBitmap != null) {
                image(attachmentBitmap)
            }
            text(combinedPrompt)
        }

        suspend fun executeStream(model: GenerativeModel): AiStreamResult {
            val chat = model.startChat(history = recentHistory)
            val accumulatedText = StringBuilder()
            val accumulatedThoughts = StringBuilder()
            val collectedQueries = linkedSetOf<String>()
            val collectedSources = linkedMapOf<String, WebSearchSource>()
            val collectedCommands = linkedSetOf<String>()
            if (explicitSearchIntent) {
                collectedCommands.add("google_search")
            }
            collectedCommands.add(mode.label)
            var searchingNow = explicitSearchIntent
            val streamStartMs = System.currentTimeMillis()
            var thinkingEndMs: Long? = null

            chat.sendMessageStream(currentTurn).collect { chunk ->
                val thoughtDelta = chunk.thoughtSummary
                if (!thoughtDelta.isNullOrEmpty()) {
                    accumulatedThoughts.append(thoughtDelta)
                }

                val candidate = chunk.candidates.firstOrNull()
                val grounding = candidate?.groundingMetadata
                val webQueries = (
                    grounding?.webSearchQueries.orEmpty() +
                        grounding?.retrievalQueries.orEmpty()
                    ).map { it.trim() }.filter { it.isNotBlank() }
                if (webQueries.isNotEmpty()) {
                    collectedQueries.addAll(webQueries)
                    collectedCommands.add("google_search")
                    if (accumulatedText.isEmpty()) {
                        searchingNow = true
                    }
                }

                grounding?.groundingChunks.orEmpty().forEach { gChunk ->
                    val web = gChunk.web ?: return@forEach
                    val parsed = parseWebSearchSource(
                        rawTitle = web.title,
                        rawDomain = web.domain,
                        rawUri = web.uri
                    )
                    if (parsed != null) {
                        val dedupeKey = parsed.domain.ifBlank { parsed.uri }.lowercase()
                        collectedSources.putIfAbsent(dedupeKey, parsed)
                        collectedCommands.add("google_search")
                    }
                }

                val textDelta = chunk.text
                if (!textDelta.isNullOrEmpty()) {
                    if (thinkingEndMs == null) {
                        thinkingEndMs = System.currentTimeMillis()
                    }
                    accumulatedText.append(textDelta)
                    // Once visible answer tokens start streaming, active search phase is done
                    searchingNow = false
                }

                val elapsedSec = (((thinkingEndMs ?: System.currentTimeMillis()) - streamStartMs) / 1000L)
                    .toInt()
                    .coerceAtLeast(1)

                onUpdate(
                    AiStreamUpdate(
                        accumulatedText = accumulatedText.toString(),
                        thoughtSummary = accumulatedThoughts.toString(),
                        searchQueries = collectedQueries.toList(),
                        webSources = collectedSources.values.toList(),
                        activeCommands = collectedCommands.toList(),
                        isSearching = searchingNow,
                        thinkingDurationSeconds = elapsedSec
                    )
                )
            }

            // Keep google_search command on completed reply only if Gemini actually searched or returned sources
            val finalCommands = if (collectedQueries.isEmpty() && collectedSources.isEmpty()) {
                collectedCommands.filterNot { it == "google_search" }
            } else {
                collectedCommands.toList()
            }

            val finalElapsedSec = (((thinkingEndMs ?: System.currentTimeMillis()) - streamStartMs) / 1000L)
                .toInt()
                .coerceAtLeast(1)

            return AiStreamResult(
                fullText = accumulatedText.toString(),
                thoughtSummary = accumulatedThoughts.toString(),
                searchQueries = collectedQueries.toList(),
                webSources = collectedSources.values.toList(),
                activeCommands = finalCommands,
                thinkingDurationSeconds = finalElapsedSec
            )
        }

        return try {
            runWithFallback(
                primary = primary,
                fallback = fallback,
                primaryTimeoutMs = primaryTimeoutMs,
                fallbackTimeoutMs = fallbackTimeoutMs
            ) { model -> executeStream(model) }
        } catch (e: ServerException) {
            val msg = e.message.orEmpty().lowercase()
            val isSearchToolRejection = ("google_search" in msg || "google search" in msg || "grounding" in msg || "tool" in msg) &&
                ("not supported" in msg || "unsupported" in msg || "invalid" in msg || "400" in msg)
            if (!isSearchToolRejection) throw e
            Log.w(TAG, "Google Search tool rejected by backend; retrying without tools", e)
            withTimeout(FALLBACK_TIMEOUT_MS) { executeStream(noToolsFallback) }
        }
    }

    fun detectSearchIntent(userText: String): Boolean {
        val normalized = userText.trim().lowercase()
        if (normalized.length < 4) return false
        val patterns = listOf(
            Regex("\\b(pesquisa|pesquise|pesquisar|busca|busque|buscar|procura|procure|procurar|google|na internet|na web|online|site|sites|link|links)\\b"),
            Regex("\\b(notícia|noticias|notícias|novidade|novidades|atualização|atualizacao|lançamento|lancamento|lançou|lancou|preço|preco|quanto custa|cotação|cotacao|placar|resultado|quem ganhou|hoje|agora|último|ultimo|últimas|ultimas|2025|2026)\\b"),
            Regex("\\b(search|look up|find online|latest|news|current price|website)\\b")
        )
        return patterns.any { it.containsMatchIn(normalized) }
    }

    fun parseWebSearchSource(
        rawTitle: String?,
        rawDomain: String?,
        rawUri: String?
    ): WebSearchSource? {
        val uri = rawUri.orEmpty().trim()
        val title = rawTitle.orEmpty().trim()
        val domainHint = rawDomain.orEmpty().trim()

        val hostFromUri = runCatching {
            if (uri.isNotBlank()) URI(uri).host.orEmpty() else ""
        }.getOrDefault("")

        val isRedirectHost = hostFromUri.contains("vertexaisearch.cloud.google.com", ignoreCase = true) ||
            hostFromUri.contains("googleapis.com", ignoreCase = true)

        val candidateDomain = when {
            domainHint.isNotBlank() -> domainHint
            hostFromUri.isNotBlank() && !isRedirectHost -> hostFromUri
            looksLikeDomain(title) -> title
            else -> ""
        }
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .removePrefix("www.")
            .trim()

        if (candidateDomain.isBlank() && title.isBlank() && uri.isBlank()) return null

        val cleanTitle = when {
            title.isNotBlank() -> title
            candidateDomain.isNotBlank() -> candidateDomain
            else -> uri
        }

        val faviconUrl = if (candidateDomain.isNotBlank()) {
            "https://www.google.com/s2/favicons?domain=$candidateDomain&sz=64"
        } else {
            ""
        }

        val effectiveUri = when {
            uri.isNotBlank() -> uri
            candidateDomain.isNotBlank() -> "https://$candidateDomain"
            else -> ""
        }

        return WebSearchSource(
            title = cleanTitle,
            domain = candidateDomain,
            uri = effectiveUri,
            faviconUrl = faviconUrl
        )
    }

    private fun looksLikeDomain(value: String): Boolean {
        if (value.isBlank() || value.contains(" ")) return false
        val cleaned = value.removePrefix("https://").removePrefix("http://").substringBefore("/")
        return Regex("^[a-zA-Z0-9-]+(\\.[a-zA-Z0-9-]+)+$").matches(cleaned)
    }

    /**
     * Fetches real og:image / twitter:image reference photo banners from Google Search grounding pages.
     * Follows redirects safely (rejecting non-HTTPS/HTTP schemes and private/loopback hosts) and caps read bytes.
     */
    suspend fun fetchReferencePhotosFromSources(
        sources: List<WebSearchSource>,
        fallbackCaption: String
    ): List<ReferencePhoto> = withContext(Dispatchers.IO) {
        if (sources.isEmpty()) return@withContext emptyList()
        val results = mutableListOf<ReferencePhoto>()
        for (source in sources.take(3)) {
            if (results.size >= 1) break
            val startUrl = source.uri.trim()
            if (!isPublicHttpUrl(startUrl)) continue
            val extracted = runCatching {
                fetchPageOpenGraphPhoto(startUrl, source, fallbackCaption)
            }.getOrNull()
            if (extracted != null) {
                results.add(extracted)
            }
        }
        results
    }

    private fun fetchPageOpenGraphPhoto(
        startUrl: String,
        source: WebSearchSource,
        fallbackCaption: String
    ): ReferencePhoto? {
        var currentUrl = startUrl
        var connection: HttpURLConnection? = null
        try {
            repeat(5) {
                if (!isPublicHttpUrl(currentUrl)) return null
                connection?.disconnect()
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 4500
                    readTimeout = 4500
                    requestMethod = "GET"
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
                    )
                    setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
                    setRequestProperty("Accept-Language", "pt-BR,pt;q=0.9,en;q=0.8")
                }
                connection = conn
                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (location.isBlank()) return null
                    currentUrl = runCatching { URI(currentUrl).resolve(location).toString() }.getOrDefault("")
                } else if (code in 200..299) {
                    val contentType = conn.contentType.orEmpty().lowercase()
                    if (contentType.isNotBlank() && !contentType.contains("html") && !contentType.contains("xml")) {
                        return null
                    }
                    val html = readHeadSnippet(conn, maxBytes = 220_000)
                    return parseReferencePhotoFromHtml(
                        html = html,
                        pageUrl = currentUrl,
                        fallbackSource = source,
                        fallbackCaption = fallbackCaption
                    )
                } else {
                    return null
                }
            }
            return null
        } finally {
            connection?.disconnect()
        }
    }

    private fun readHeadSnippet(conn: HttpURLConnection, maxBytes: Int): String {
        val out = ByteArrayOutputStream()
        conn.inputStream.use { input ->
            val buf = ByteArray(8192)
            var total = 0
            while (total < maxBytes) {
                val read = input.read(buf, 0, minOf(buf.size, maxBytes - total))
                if (read <= 0) break
                out.write(buf, 0, read)
                total += read
                val soFar = out.toString(Charsets.UTF_8.name())
                if (soFar.contains("</head>", ignoreCase = true)) {
                    return soFar
                }
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun parseReferencePhotoFromHtml(
        html: String,
        pageUrl: String,
        fallbackSource: WebSearchSource,
        fallbackCaption: String
    ): ReferencePhoto? {
        if (html.isBlank()) return null

        val rawImage = extractMetaContent(html, "og:image:secure_url")
            ?: extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image:src")
            ?: extractMetaContent(html, "twitter:image")
            ?: return null

        val resolvedImageUrl = runCatching {
            URI(pageUrl).resolve(decodeHtmlEntities(rawImage.trim())).toString()
        }.getOrDefault("").trim()

        if (!isValidReferenceImageUrl(resolvedImageUrl)) return null

        val rawSiteName = extractMetaContent(html, "og:site_name")?.let { decodeHtmlEntities(it).trim() }.orEmpty()
        val rawOgTitle = extractMetaContent(html, "og:title")?.let { decodeHtmlEntities(it).trim() }.orEmpty()

        val sourceName = rawSiteName
            .ifBlank { prettySourceName(fallbackSource.domain.ifBlank { extractDomain(pageUrl) }) }
            .ifBlank { "Web" }

        val cleanCaption = rawOgTitle
            .ifBlank { fallbackSource.title }
            .ifBlank { fallbackCaption }
            .replace(Regex("\\s*[|\\-–—]\\s*${Regex.escape(sourceName)}\\s*$", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(110)
            .ifBlank { fallbackCaption.take(90) }

        return ReferencePhoto(
            imageUrl = resolvedImageUrl,
            caption = cleanCaption,
            sourceName = sourceName.take(40),
            sourceUrl = pageUrl.ifBlank { fallbackSource.uri }
        )
    }

    private fun extractMetaContent(html: String, metaKey: String): String? {
        val escaped = Regex.escape(metaKey)
        val patternA = Regex(
            "<meta[^>]*\\b(?:property|name)\\s*=\\s*[\"']$escaped[\"'][^>]*\\bcontent\\s*=\\s*[\"']([^\"']+)[\"']",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        patternA.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }

        val patternB = Regex(
            "<meta[^>]*\\bcontent\\s*=\\s*[\"']([^\"']+)[\"'][^>]*\\b(?:property|name)\\s*=\\s*[\"']$escaped[\"']",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        return patternB.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun decodeHtmlEntities(value: String): String =
        value
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")

    private fun isValidReferenceImageUrl(url: String): Boolean {
        if (!url.startsWith("https://", ignoreCase = true) && !url.startsWith("http://", ignoreCase = true)) {
            return false
        }
        val lower = url.lowercase()
        val pathOnly = lower.substringBefore("?").substringBefore("#")
        if (pathOnly.endsWith(".svg") || pathOnly.endsWith(".ico") || pathOnly.endsWith(".gif")) {
            return false
        }
        if ("favicon" in lower || "1x1" in lower || "pixel" in lower || "blank." in lower) {
            return false
        }
        return true
    }

    private fun isPublicHttpUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        if (scheme != "https" && scheme != "http") return false
        val host = uri.host?.lowercase() ?: return false
        if (host == "localhost" || host.endsWith(".local") || host == "127.0.0.1" || host == "::1") {
            return false
        }
        // Fast literal IP check without blocking DNS for normal public domains
        val isIpLiteral = Regex("^\\d+\\.\\d+\\.\\d+\\.\\d+$").matches(host)
        if (isIpLiteral) {
            val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
            if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress) {
                return false
            }
        }
        return true
    }

    private fun extractDomain(url: String): String =
        runCatching { URI(url).host.orEmpty() }
            .getOrDefault("")
            .lowercase()
            .removePrefix("www.")

    private fun prettySourceName(domain: String): String {
        val base = domain.lowercase().removePrefix("www.").substringBefore(".").trim()
        if (base.isBlank()) return ""
        return base.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
    }

    suspend fun generateConversationTitle(firstPrompt: String): String {
        val fallback = firstPrompt.replace('\n', ' ').trim().take(48).ifBlank { "Nova conversa" }
        if (usesCloudSuite() || server != null) return fallback
        return try {
            withTimeout(12_000L) {
                val prompt = "Crie um título bem curto em português (entre 2 e 5 palavras, sem aspas e sem pontuação final) que resuma esta mensagem: \"$firstPrompt\""
                val response = titleModel.generateContent(prompt)
                val clean = response.text.orEmpty()
                    .trim()
                    .removeSurrounding("\"")
                    .removeSurrounding("'")
                    .replace("\n", " ")
                    .take(60)
                clean.ifBlank { firstPrompt.take(42) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Title generation fallback used", e)
            firstPrompt.replace('\n', ' ').trim().take(42).ifBlank { "Nova conversa" }
        }
    }

    fun detectImageGenerationIntent(userText: String, hasAttachedImage: Boolean = false): Boolean {
        val normalized = userText.trim().lowercase()
        if (normalized.length < 5) return false
        val questionPrefixes = listOf(
            "como funciona", "como fazer para", "o que é", "explique", "qual modelo",
            "how does", "explain how", "what is"
        )
        if (questionPrefixes.any { normalized.startsWith(it) }) return false

        val intentPatterns = listOf(
            Regex("\\b(gera|gere|gerar|cria|crie|criar|faz|faça|faca|fazer|produz|produza|desenha|desenhe|desenhar|ilustra|ilustre|pinta|pinte|manda|mande|quero|preciso de)\\s+(pra mim\\s+|para mim\\s+|aí\\s+|ai\\s+)?(uma?\\s+)?(imagem|foto|fotografia|ilustração|ilustracao|desenho|arte|logo|logotipo|ícone|icone|papel de parede|wallpaper|retrato|paisagem|cenário|cenario|figura|banner|poster|pôster|avatar)\\b"),
            Regex("^(gera|gere|gerar|cria|crie|desenha|desenhe|faz|faça)\\s+(imagem|foto|desenho|arte|logo|avatar|wallpaper)\\b"),
            Regex("^(desenha|desenhe|ilustra|ilustre|pinta|pinte)\\s+(pra mim\\s+|para mim\\s+)?(um|uma|o|a|os|as)\\s+\\S+"),
            Regex("\\b(generate|create|make|draw|paint|render|illustrate)\\s+(me\\s+)?(an?\\s+)?(image|picture|photo|illustration|drawing|artwork|logo|icon|wallpaper|portrait|avatar)\\b"),
            Regex("^(draw|paint|illustrate)\\s+(me\\s+)?(an?\\s+|the\\s+)?\\S+")
        )
        if (intentPatterns.any { it.containsMatchIn(normalized) }) return true

        if (hasAttachedImage) {
            val editPatterns = listOf(
                Regex("\\b(edita|edite|editar|altera|altere|modifica|modifique|transforma|transforme|muda|mude|troca|troque|coloca|coloque|adiciona|adicione|remove|remova|deixa|deixe|faz|faça|cria|crie)\\b.*\\b(foto|imagem|fundo|cor|estilo|anime|desenho|realista|personagem|roupa|cabelo)\\b"),
                Regex("\\b(edit|transform|change|turn|make|convert)\\s+(this|the)\\s+(image|photo|picture)\\b")
            )
            if (editPatterns.any { it.containsMatchIn(normalized) }) return true
        }
        return false
    }

    fun extractImageGenerationDirective(replyText: String): String? {
        val match = Regex("\\[GERAR_IMAGEM:\\s*([^\\]]+)]", RegexOption.IGNORE_CASE).find(replyText)
        return match?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    suspend fun refineImagePrompt(userRequest: String): String {
        if (usesCloudSuite() || server != null) return userRequest.trim()
        return try {
            withTimeout(10_000L) {
                val instruction = "Transforme o pedido abaixo em um prompt visual claro, detalhado e direto para o gerador de imagens Gemini (em inglês, máximo 45 palavras, sem aspas, sem explicações): \"$userRequest\""
                val response = titleModel.generateContent(instruction)
                val refined = response.text.orEmpty()
                    .trim()
                    .removeSurrounding("\"")
                    .removeSurrounding("'")
                    .replace("\n", " ")
                    .take(280)
                refined.ifBlank { userRequest.trim() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Image prompt refinement fallback used", e)
            userRequest.trim()
        }
    }

    suspend fun generateImage(
        prompt: String,
        inputBitmap: Bitmap? = null,
        extraReferenceBitmaps: List<Bitmap> = emptyList()
    ): Bitmap {
        val cloudConfig = loadCloudConfig()
        val hasPersonalImgOverride = runCatching { server?.usesPersonal(true) == true }.getOrDefault(false)
        if ((cloudConfig.geminiKey.isNotBlank() || cloudConfig.geminiBackupKey.isNotBlank()) && !hasPersonalImgOverride) {
            val refs = buildList {
                inputBitmap?.let { add(it) }
                addAll(extraReferenceBitmaps)
            }
            return orchestrator.generateImage(cloudConfig, prompt, refs)
        }
        if (server != null) return server.image(prompt, inputBitmap)
        val requestContent = content("user") {
            if (inputBitmap != null) {
                image(inputBitmap)
            }
            text(prompt)
        }

        suspend fun runModel(model: GenerativeModel, timeoutMs: Long): Bitmap {
            val response = withTimeout(timeoutMs) {
                model.generateContent(requestContent)
            }
            val imagePart = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
            return imagePart?.image
                ?: throw IllegalStateException("O gerador de imagens Gemini não retornou uma imagem para este pedido.")
        }

        return try {
            runModel(imageGenerationModel, IMAGE_PRIMARY_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary image model timed out; falling back to $IMAGE_FALLBACK_MODEL", e)
            runModel(imageFallbackModel, IMAGE_FALLBACK_TIMEOUT_MS)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary image model hit transient error; falling back to $IMAGE_FALLBACK_MODEL", e)
            runModel(imageFallbackModel, IMAGE_FALLBACK_TIMEOUT_MS)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
