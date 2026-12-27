package com.example.cloud

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import com.example.data.model.ActiveChatTool
import com.example.data.model.AssistantMode
import com.example.data.model.CanvasArtifactDraft
import com.example.data.model.ChatMessage
import com.example.data.model.CloudMediaOutput
import com.example.data.model.SavedMemoryDraft
import com.example.data.model.ScheduledTaskDraft
import com.example.data.model.WebSearchSource
import com.example.data.repository.AiStreamResult
import com.example.data.repository.AiStreamUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private const val ORCH_TAG = "MimoOrchestrator"
private val FOLLOWUP_MARKER_REGEX = Regex("<!--MIMO_FOLLOWUPS:\\s*(\\[.*?])\\s*-->", RegexOption.DOT_MATCHES_ALL)

data class OrchestrationRequest(
    val config: CloudSuiteConfig,
    val history: List<ChatMessage>,
    val userPrompt: String,
    val mode: AssistantMode,
    val reasoningEffort: ReasoningEffort,
    val activeTool: ActiveChatTool = ActiveChatTool.NONE,
    val attachmentBitmap: Bitmap? = null,
    val extraReferenceBitmaps: List<Bitmap> = emptyList(),
    val attachmentText: String? = null,
    val attachmentName: String? = null,
    val attachmentInlineMedia: GeminiInlineMedia? = null,
    val customInstructions: String = "",
    val projectInstructions: String = "",
    val memoryContext: String = "",
    val recentHistoryDigest: String = "",
    val activeAssistantDirective: String = "",
    val userDisplayName: String = "",
    val voiceFriendly: Boolean = false,
    val visualAnswersRich: Boolean = true,
    val temporaryChat: Boolean = false,
    val enableFollowUpSuggestions: Boolean = true
)

data class ProviderHealthStatus(
    val provider: CloudProvider,
    val configured: Boolean,
    val ok: Boolean,
    val detail: String
)

/**
 * Full ChatGPT-Android-parity autonomous agent orchestrator connecting:
 * - Gemini (Primary + Backup) & NVIDIA NIM across Mimo Flash / Pro / Thinking
 * - E2B Firecracker microVM Code Interpreter (charts, data analysis, Python/JS/Bash/R)
 * - Daytona Cloud Sandboxes (Codex Cloud Linux dev workspaces)
 * - Browserbase (Live Cloud Chromium + Live View + Search + Fetch)
 * - Browserless (Smart Scrape, Actions, Screenshots, PDFs, Search)
 * - Deep Research multi-step pipeline, Canvas, Memory, Intelligent UI, and Scheduled Tasks.
 */
class MimoAgentOrchestrator(
    val geminiClient: GeminiDirectClient = GeminiDirectClient(),
    val nimClient: NvidiaNimClient = NvidiaNimClient(),
    val e2bClient: E2bSandboxClient = E2bSandboxClient(),
    val daytonaClient: DaytonaSandboxClient = DaytonaSandboxClient(),
    val browserbaseClient: BrowserbaseClient = BrowserbaseClient(),
    val browserlessClient: BrowserlessClient = BrowserlessClient()
) {
    @Volatile
    private var reusableE2bSandbox: E2bSandboxInfo? = null

    @Volatile
    private var reusableDaytonaSandbox: DaytonaSandboxInfo? = null

    fun currentE2bSandbox(): E2bSandboxInfo? = reusableE2bSandbox
    fun currentDaytonaSandbox(): DaytonaSandboxInfo? = reusableDaytonaSandbox

    fun resetSandboxes() {
        reusableE2bSandbox = null
        reusableDaytonaSandbox = null
    }

    suspend fun testAllConnections(config: CloudSuiteConfig): List<ProviderHealthStatus> = coroutineScope {
        CloudProvider.entries.map { provider ->
            async(Dispatchers.IO) {
                val key = config.keyFor(provider)
                if (key.isBlank()) {
                    return@async ProviderHealthStatus(provider, configured = false, ok = false, detail = "Não configurada")
                }
                val result = when (provider) {
                    CloudProvider.GEMINI, CloudProvider.GEMINI_BACKUP -> geminiClient.ping(key)
                    CloudProvider.NVIDIA_NIM -> nimClient.ping(key)
                    CloudProvider.E2B -> e2bClient.ping(key)
                    CloudProvider.DAYTONA -> daytonaClient.ping(key)
                    CloudProvider.BROWSERBASE -> browserbaseClient.ping(key)
                    CloudProvider.BROWSERLESS -> browserlessClient.ping(key)
                }
                ProviderHealthStatus(
                    provider = provider,
                    configured = true,
                    ok = result.isSuccess,
                    detail = result.getOrElse { it.localizedMessage ?: "Erro de conexão" }
                )
            }
        }.awaitAll()
    }

    suspend fun generateImage(
        config: CloudSuiteConfig,
        prompt: String,
        referenceBitmaps: List<Bitmap> = emptyList()
    ): Bitmap {
        val keys = listOf(config.geminiKey, config.geminiBackupKey).filter { it.isNotBlank() }
        require(keys.isNotEmpty()) { "Configure uma chave Gemini em Configurações → Cloud & APIs para gerar imagens." }
        return geminiClient.generateImage(keys, prompt, referenceBitmaps)
    }

    suspend fun orchestrateReply(
        request: OrchestrationRequest,
        onUpdate: (AiStreamUpdate) -> Unit
    ): AiStreamResult = withContext(Dispatchers.IO) {
        val config = request.config
        require(config.hasAnyAiEngine()) {
            "Configure ao menos uma chave Gemini ou NVIDIA NIM em Configurações → Cloud & APIs."
        }

        if (request.activeTool == ActiveChatTool.DEEP_RESEARCH) {
            return@withContext runDeepResearchPipeline(request, onUpdate)
        }

        val startMs = SystemClock.elapsedRealtime()
        fun elapsedSec(): Int = ((SystemClock.elapsedRealtime() - startMs) / 1000L).toInt().coerceAtLeast(1)

        val workLog = mutableListOf<String>()
        val thoughtBuffer = StringBuilder()
        val searchQueries = linkedSetOf<String>()
        val webSources = linkedMapOf<String, WebSearchSource>()
        val activeCommands = linkedSetOf(request.mode.label)
        val mediaOutputs = mutableListOf<CloudMediaOutput>()
        val canvasDrafts = mutableListOf<CanvasArtifactDraft>()
        val savedMemories = mutableListOf<SavedMemoryDraft>()
        val scheduledTasks = mutableListOf<ScheduledTaskDraft>()
        var liveBrowserUrl: String? = null
        var modelBadge = ""
        var searchingNow = false

        fun emitState(rawVisibleText: String, isSearching: Boolean = searchingNow) {
            val cleaned = stripFollowUpMarkerForStreaming(rawVisibleText)
            onUpdate(
                AiStreamUpdate(
                    accumulatedText = cleaned,
                    thoughtSummary = thoughtBuffer.toString(),
                    searchQueries = searchQueries.toList(),
                    webSources = webSources.values.toList(),
                    activeCommands = activeCommands.toList(),
                    isSearching = isSearching,
                    thinkingDurationSeconds = elapsedSec(),
                    work = workLog.toList(),
                    mediaOutputs = mediaOutputs.toList(),
                    liveBrowserUrl = liveBrowserUrl,
                    canvasDrafts = canvasDrafts.toList(),
                    savedMemories = savedMemories.toList(),
                    scheduledTasks = scheduledTasks.toList(),
                    modelBadge = modelBadge
                )
            )
        }

        val tierProfile = MimoModelCatalog.profileFor(request.mode)
        val hasGemini = config.geminiKey.isNotBlank() || config.geminiBackupKey.isNotBlank()
        val hasNim = config.nvidiaNimKey.isNotBlank()
        val hasMultimodalBinary = request.attachmentBitmap != null ||
            request.extraReferenceBitmaps.isNotEmpty() ||
            request.attachmentInlineMedia != null

        // Determine primary engine strictly respecting user routing & model tier capabilities
        val preferNimPrimary = when (config.routingEngine) {
            ModelRoutingEngine.NVIDIA_NIM_ONLY -> hasNim && !hasMultimodalBinary
            ModelRoutingEngine.GEMINI_ONLY -> false
            ModelRoutingEngine.AUTO_HYBRID -> !hasGemini && hasNim
        }

        // For Mimo Thinking in AUTO_HYBRID with BOTH Gemini & NVIDIA NIM configured:
        // run a real NVIDIA NIM reasoning cross-check pass (DeepSeek-R1 / Nemotron) before Gemini tool synthesis
        var nimCrossReasoningNote = ""
        if (config.routingEngine == ModelRoutingEngine.AUTO_HYBRID &&
            tierProfile.enableCrossVerification &&
            hasGemini && hasNim &&
            !request.voiceFriendly &&
            !hasMultimodalBinary &&
            request.reasoningEffort in setOf(ReasoningEffort.HIGH, ReasoningEffort.DEEP) &&
            request.userPrompt.length >= 24
        ) {
            workLog.add("Raciocínio híbrido · Consultando NVIDIA NIM (DeepSeek R1 / Nemotron)")
            activeCommands.add("nvidia_nim_reasoning")
            emitState("")
            runCatching {
                val nimMessages = JSONArray()
                    .put(
                        JSONObject().put("role", "system").put(
                            "content",
                            "Você é o motor de raciocínio lógico do Mimo Thinking. Analise o problema do usuário de forma concisa em tópicos (hipóteses, armadilhas, plano de resposta ou ferramentas recomendadas) em português. Máximo 220 palavras."
                        )
                    )
                    .put(JSONObject().put("role", "user").put("content", request.userPrompt.take(4000)))
                val nimPass = nimClient.streamChat(
                    apiKey = config.nvidiaNimKey,
                    preferredModels = tierProfile.nimCandidates,
                    userOverrideModel = config.preferredThinkNimModel,
                    messages = nimMessages,
                    tools = null,
                    maxTokens = 700,
                    temperature = 0.4
                ) { _, reasoningDelta ->
                    if (reasoningDelta.isNotEmpty()) {
                        thoughtBuffer.append(reasoningDelta)
                        emitState("")
                    }
                }
                nimCrossReasoningNote = nimPass.text.trim()
                if (nimCrossReasoningNote.isNotBlank()) {
                    if (thoughtBuffer.isNotEmpty()) thoughtBuffer.append("\n\n")
                    thoughtBuffer.append("[NVIDIA NIM · ${nimPass.modelUsed}]\n").append(nimCrossReasoningNote)
                    workLog.add("Verificação lógica concluída · ${nimPass.modelUsed}")
                    emitState("")
                }
            }.onFailure { err ->
                Log.w(ORCH_TAG, "Optional NIM cross-reasoning skipped: ${err.message}")
            }
        }

        val systemInstruction = buildSystemPrompt(
            request = request,
            nimReasoningHint = nimCrossReasoningNote
        )

        val toolSpecs = if (request.voiceFriendly) {
            emptyList()
        } else {
            MimoToolDefinitions.availableSpecs(
                config = config,
                allowMemory = !request.temporaryChat,
                allowImageGen = !request.voiceFriendly
            )
        }

        // Execute tool call helper shared across Gemini & NVIDIA NIM loops
        suspend fun executeToolCall(name: String, args: JSONObject): String {
            ensureActive()
            return when (name) {
                "web_search" -> {
                    val q = args.optString("query").trim().ifBlank { request.userPrompt }
                    val num = args.optInt("num_results", 5).coerceIn(1, 8)
                    val deepScrape = args.optBoolean("deep_scrape", false)
                    searchQueries.add(q)
                    activeCommands.add("google_search")
                    searchingNow = true
                    workLog.add("Pesquisando na web · \"$q\"")
                    emitState("", isSearching = true)
                    val hits = runCloudSearch(config, q, num, deepScrape)
                    hits.forEach { hit ->
                        val src = hit.toWebSource()
                        webSources.putIfAbsent(src.domain.ifBlank { src.uri }.lowercase(), src)
                    }
                    searchingNow = false
                    workLog.add("Encontradas ${hits.size} fonte(s) para \"$q\"")
                    emitState("", isSearching = false)
                    if (hits.isEmpty()) {
                        "Nenhum resultado direto retornado pelas APIs de busca. Use seu conhecimento ou tente outra consulta."
                    } else {
                        hits.mapIndexed { idx, hit ->
                            buildString {
                                appendLine("[${idx + 1}] ${hit.title}")
                                appendLine("URL: ${hit.url}")
                                if (hit.snippet.isNotBlank()) appendLine("Trecho: ${hit.snippet}")
                                if (hit.markdown.isNotBlank()) appendLine("Conteúdo:\n${hit.markdown.take(2800)}")
                            }
                        }.joinToString("\n---\n")
                    }
                }

                "browse_webpage" -> {
                    val url = args.optString("url").trim()
                    val takeShot = args.optBoolean("take_screenshot", false)
                    activeCommands.add("cloud_browser")
                    searchingNow = true
                    workLog.add("Abrindo página em nuvem · $url")
                    emitState("", isSearching = true)
                    val scraped = runCloudScrape(config, url, takeShot)
                    searchingNow = false
                    if (scraped.ok) {
                        val src = CloudSearchHit(scraped.title, scraped.url, "").toWebSource()
                        webSources.putIfAbsent(src.domain.ifBlank { src.uri }.lowercase(), src)
                        scraped.screenshotBitmap?.let { bmp ->
                            mediaOutputs.add(
                                CloudMediaOutput(
                                    id = UUID.randomUUID().toString(),
                                    title = scraped.title.take(60),
                                    sourceLabel = "Browserless Screenshot",
                                    bitmap = bmp
                                )
                            )
                        }
                        workLog.add("Página lida (${scraped.strategy}) · ${scraped.title.take(45)}")
                        emitState("", isSearching = false)
                        buildString {
                            appendLine("Título: ${scraped.title}")
                            appendLine("URL: ${scraped.url}")
                            appendLine("Estratégia: ${scraped.strategy}")
                            appendLine("\nConteúdo Markdown:\n${scraped.markdown.take(12_000)}")
                            if (scraped.links.isNotEmpty()) {
                                appendLine("\nPrincipais links:\n" + scraped.links.take(12).joinToString("\n"))
                            }
                        }
                    } else {
                        workLog.add("Falha ao abrir página · ${scraped.error}")
                        emitState("", isSearching = false)
                        "Erro ao ler $url: ${scraped.error}"
                    }
                }

                "capture_webpage_screenshot" -> {
                    val url = args.optString("url").trim()
                    val fullPage = args.optBoolean("full_page", false)
                    activeCommands.add("browserless_screenshot")
                    workLog.add("Capturando screenshot via Browserless · $url")
                    emitState("")
                    runCatching {
                        val bmp = browserlessClient.captureScreenshot(config.browserlessKey, url, fullPage)
                        mediaOutputs.add(
                            CloudMediaOutput(
                                id = UUID.randomUUID().toString(),
                                title = url.removePrefix("https://").removePrefix("http://").take(50),
                                sourceLabel = "Browserless Live Capture",
                                bitmap = bmp
                            )
                        )
                        workLog.add("Screenshot capturado com sucesso")
                        emitState("")
                        "Screenshot PNG da página $url capturado e exibido com sucesso para o usuário."
                    }.getOrElse { err ->
                        "Erro ao capturar screenshot: ${err.localizedMessage}"
                    }
                }

                "open_cloud_browser_session" -> {
                    val purpose = args.optString("purpose", "Navegação em nuvem")
                    activeCommands.add("browserbase_live")
                    workLog.add("Iniciando Chromium em nuvem (Browserbase) · $purpose")
                    emitState("")
                    runCatching {
                        val session = browserbaseClient.createLiveSession(config.browserbaseKey)
                        if (session.liveViewUrl.isNotBlank()) {
                            liveBrowserUrl = session.liveViewUrl
                        }
                        workLog.add("Sessão Browserbase pronta (${session.id.take(10)})")
                        emitState("")
                        "Sessão Browserbase iniciada (ID: ${session.id}). Link Live View disponibilizado no app para o usuário acompanhar ao vivo."
                    }.getOrElse { err ->
                        "Falha ao criar sessão Browserbase: ${err.localizedMessage}"
                    }
                }

                "run_python_e2b" -> {
                    val code = args.optString("code")
                    val lang = args.optString("language", "python").ifBlank { "python" }
                    activeCommands.add("e2b_code_interpreter")
                    workLog.add("Executando $lang na microVM Firecracker (E2B)...")
                    emitState("")
                    runCatching {
                        val files = buildMap<String, String> {
                            if (!request.attachmentText.isNullOrBlank()) {
                                val fname = request.attachmentName.orEmpty().ifBlank { "arquivo_anexo.txt" }
                                put(fname, request.attachmentText)
                            }
                        }
                        val (sbx, result) = e2bClient.runCodeOneShot(
                            apiKey = config.e2bKey,
                            code = code,
                            language = lang,
                            attachedFiles = files,
                            keepAliveSandbox = reusableE2bSandbox
                        )
                        reusableE2bSandbox = sbx
                        result.charts.forEachIndexed { idx, chart ->
                            mediaOutputs.add(
                                CloudMediaOutput(
                                    id = UUID.randomUUID().toString(),
                                    title = "${chart.title} #${idx + 1}",
                                    sourceLabel = "E2B Code Interpreter",
                                    bitmap = chart.bitmap
                                )
                            )
                        }
                        result.htmlOutputs.firstOrNull()?.let { html ->
                            canvasDrafts.add(
                                CanvasArtifactDraft(
                                    title = "Visualização E2B",
                                    kind = "site",
                                    content = html,
                                    language = "html"
                                )
                            )
                        }
                        workLog.add(
                            if (result.error == null) "Código executado na E2B (${result.charts.size} gráfico(s))"
                            else "E2B retornou erro de execução"
                        )
                        emitState("")
                        result.toToolSummary()
                    }.getOrElse { err ->
                        // Fallback automatically to Daytona if E2B fails and Daytona is available
                        if (config.daytonaKey.isNotBlank()) {
                            workLog.add("E2B indisponível; alternando para Daytona Cloud...")
                            emitState("")
                            runDaytonaSafe(config.daytonaKey, "code", code, lang)
                        } else {
                            "Erro no sandbox E2B: ${err.localizedMessage}"
                        }
                    }
                }

                "run_daytona_workspace" -> {
                    val modeArg = args.optString("mode", "code")
                    val contentArg = args.optString("content")
                    val lang = args.optString("language", "python")
                    activeCommands.add("daytona_codex_cloud")
                    workLog.add("Executando no Daytona Codex Cloud ($modeArg)...")
                    emitState("")
                    val out = runDaytonaSafe(config.daytonaKey, modeArg, contentArg, lang)
                    workLog.add("Execução Daytona concluída")
                    emitState("")
                    out
                }

                "generate_image" -> {
                    val imgPrompt = args.optString("prompt").trim().ifBlank { request.userPrompt }
                    activeCommands.add("image_generation")
                    workLog.add("Gerando imagem com Gemini · ${imgPrompt.take(48)}")
                    emitState("")
                    runCatching {
                        val refs = buildList {
                            request.attachmentBitmap?.let { add(it) }
                            addAll(request.extraReferenceBitmaps)
                        }
                        val bmp = generateImage(config, imgPrompt, refs)
                        mediaOutputs.add(
                            CloudMediaOutput(
                                id = UUID.randomUUID().toString(),
                                title = imgPrompt.take(60),
                                sourceLabel = "Gemini Image",
                                bitmap = bmp
                            )
                        )
                        workLog.add("Imagem gerada com sucesso")
                        emitState("")
                        "Imagem gerada com sucesso e exibida inline no chat para o usuário."
                    }.getOrElse { err ->
                        "Falha ao gerar imagem: ${err.localizedMessage}"
                    }
                }

                "create_canvas_page" -> {
                    val title = args.optString("title", "Documento Canvas").trim()
                    val kind = args.optString("kind", "document").trim().lowercase()
                    val content = args.optString("content", "")
                    val lang = args.optString("language", if (kind == "site") "html" else "markdown")
                    activeCommands.add("canvas_space")
                    canvasDrafts.add(CanvasArtifactDraft(title = title, kind = kind, content = content, language = lang))
                    workLog.add("Artefato salvo no Canvas · $title ($kind)")
                    emitState("")
                    "Canvas '$title' ($kind) criado e disponibilizado para edição e visualização ao vivo no Espaço."
                }

                "save_memory" -> {
                    val fact = args.optString("fact").trim()
                    val category = args.optString("category", "contexto").trim()
                    if (fact.isNotBlank() && !request.temporaryChat) {
                        savedMemories.add(SavedMemoryDraft(fact = fact, category = category))
                        activeCommands.add("memory_saved")
                        workLog.add("Memória atualizada · ${fact.take(45)}")
                        emitState("")
                        "Memória persistente salva com sucesso."
                    } else {
                        "Chat temporário ativo: memória não foi salva."
                    }
                }

                "schedule_task" -> {
                    val title = args.optString("title", "Tarefa agendada").trim()
                    val prompt = args.optString("prompt", "").trim()
                    val interval = args.optInt("interval_minutes", 1440).coerceAtLeast(0)
                    if (prompt.isNotBlank()) {
                        scheduledTasks.add(ScheduledTaskDraft(title = title, prompt = prompt, intervalMinutes = interval))
                        activeCommands.add("mimo_dot_task")
                        workLog.add("Tarefa agendada no Mimo Dot · $title")
                        emitState("")
                        "Tarefa '$title' agendada com sucesso no Mimo Dot (WorkManager)."
                    } else {
                        "Prompt vazio; tarefa não agendada."
                    }
                }

                else -> "Ferramenta desconhecida: $name"
            }
        }

        // Primary execution + cross-provider automatic failover!
        val finalRawText = try {
            if (preferNimPrimary) {
                val (text, usedModel) = runNvidiaNimLoop(
                    request = request,
                    tierProfile = tierProfile,
                    systemInstruction = systemInstruction,
                    toolSpecs = toolSpecs,
                    onToolCall = ::executeToolCall,
                    onDelta = { visibleSoFar, reasoningDelta ->
                        if (reasoningDelta.isNotEmpty()) thoughtBuffer.append(reasoningDelta)
                        emitState(visibleSoFar)
                    },
                    onStage = { stage, used ->
                        if (used.isNotBlank()) modelBadge = "NVIDIA NIM · $used"
                        workLog.add(stage)
                        emitState("")
                    }
                )
                modelBadge = "NVIDIA NIM · $usedModel"
                text
            } else {
                val (text, usedModel) = runGeminiLoop(
                    request = request,
                    tierProfile = tierProfile,
                    systemInstruction = systemInstruction,
                    toolSpecs = toolSpecs,
                    onToolCall = ::executeToolCall,
                    onDelta = { visibleSoFar, thoughtDelta, qList, sList ->
                        if (thoughtDelta.isNotEmpty()) thoughtBuffer.append(thoughtDelta)
                        if (qList.isNotEmpty()) {
                            searchQueries.addAll(qList)
                            activeCommands.add("google_search")
                        }
                        sList.forEach { src ->
                            webSources.putIfAbsent(src.domain.ifBlank { src.uri }.lowercase(), src)
                        }
                        emitState(visibleSoFar)
                    },
                    onStage = { stage, used ->
                        if (used.isNotBlank()) modelBadge = "Gemini · $used"
                        workLog.add(stage)
                        emitState("")
                    }
                )
                modelBadge = "Gemini · $usedModel"
                text
            }
        } catch (e: CancellationException) {
            throw e
        } catch (primaryErr: Exception) {
            Log.w(ORCH_TAG, "Primary engine failed (${primaryErr.message}); attempting failover")
            val canFallbackToNim = !preferNimPrimary && hasNim && config.routingEngine != ModelRoutingEngine.GEMINI_ONLY
            val canFallbackToGemini = preferNimPrimary && hasGemini && config.routingEngine != ModelRoutingEngine.NVIDIA_NIM_ONLY
            when {
                canFallbackToNim -> {
                    workLog.add("Failover automático · Alternando para NVIDIA NIM")
                    emitState("")
                    val (text, usedModel) = runNvidiaNimLoop(
                        request = request,
                        tierProfile = tierProfile,
                        systemInstruction = systemInstruction,
                        toolSpecs = toolSpecs,
                        onToolCall = ::executeToolCall,
                        onDelta = { visibleSoFar, reasoningDelta ->
                            if (reasoningDelta.isNotEmpty()) thoughtBuffer.append(reasoningDelta)
                            emitState(visibleSoFar)
                        },
                        onStage = { stage, used ->
                            if (used.isNotBlank()) modelBadge = "NVIDIA NIM · $used"
                            workLog.add(stage)
                            emitState("")
                        }
                    )
                    modelBadge = "NVIDIA NIM · $usedModel"
                    text
                }
                canFallbackToGemini -> {
                    workLog.add("Failover automático · Alternando para Gemini")
                    emitState("")
                    val (text, usedModel) = runGeminiLoop(
                        request = request,
                        tierProfile = tierProfile,
                        systemInstruction = systemInstruction,
                        toolSpecs = toolSpecs,
                        onToolCall = ::executeToolCall,
                        onDelta = { visibleSoFar, thoughtDelta, qList, sList ->
                            if (thoughtDelta.isNotEmpty()) thoughtBuffer.append(thoughtDelta)
                            qList.forEach { searchQueries.add(it) }
                            sList.forEach { webSources.putIfAbsent(it.domain.ifBlank { it.uri }.lowercase(), it) }
                            emitState(visibleSoFar)
                        },
                        onStage = { stage, used ->
                            if (used.isNotBlank()) modelBadge = "Gemini · $used"
                            workLog.add(stage)
                            emitState("")
                        }
                    )
                    modelBadge = "Gemini · $usedModel"
                    text
                }
                else -> throw primaryErr
            }
        }

        val (cleanReply, followUps) = extractFollowUps(finalRawText)
        // If user explicitly picked Canvas mode and no create_canvas_page tool was fired, auto-promote the output!
        if (request.activeTool == ActiveChatTool.CANVAS && canvasDrafts.isEmpty() && cleanReply.isNotBlank()) {
            val isHtml = cleanReply.contains("```html", ignoreCase = true) || cleanReply.contains("<!DOCTYPE html", ignoreCase = true)
            val extractedCode = Regex("```(?:html|markdown|kotlin|python|javascript|typescript)?\\s*\\n([\\s\\S]*?)```")
                .find(cleanReply)?.groupValues?.getOrNull(1)?.trim() ?: cleanReply
            canvasDrafts.add(
                CanvasArtifactDraft(
                    title = request.userPrompt.take(44).ifBlank { "Canvas do Mimo" },
                    kind = if (isHtml) "site" else "document",
                    content = extractedCode,
                    language = if (isHtml) "html" else "markdown"
                )
            )
        }

        AiStreamResult(
            fullText = cleanReply,
            thoughtSummary = thoughtBuffer.toString(),
            searchQueries = searchQueries.toList(),
            webSources = webSources.values.toList(),
            activeCommands = activeCommands.toList(),
            thinkingDurationSeconds = elapsedSec(),
            work = workLog.toList(),
            mediaOutputs = mediaOutputs.toList(),
            liveBrowserUrl = liveBrowserUrl,
            canvasDrafts = canvasDrafts.toList(),
            savedMemories = savedMemories.toList(),
            scheduledTasks = scheduledTasks.toList(),
            followUpSuggestions = if (request.enableFollowUpSuggestions) followUps else emptyList(),
            modelBadge = modelBadge
        )
    }

    private suspend fun runDeepResearchPipeline(
        request: OrchestrationRequest,
        onUpdate: (AiStreamUpdate) -> Unit
    ): AiStreamResult {
        val config = request.config
        val startMs = SystemClock.elapsedRealtime()
        fun elapsedSec() = ((SystemClock.elapsedRealtime() - startMs) / 1000L).toInt().coerceAtLeast(1)

        val workLog = mutableListOf("Pesquisa Profunda iniciada · Planejando sub-consultas...")
        val thoughts = StringBuilder()
        val queries = linkedSetOf<String>()
        val sources = linkedMapOf<String, WebSearchSource>()
        val commands = linkedSetOf("deep_research", "google_search", request.mode.label)
        var badge = "Deep Research"

        fun emit(text: String, searching: Boolean = true) {
            onUpdate(
                AiStreamUpdate(
                    accumulatedText = stripFollowUpMarkerForStreaming(text),
                    thoughtSummary = thoughts.toString(),
                    searchQueries = queries.toList(),
                    webSources = sources.values.toList(),
                    activeCommands = commands.toList(),
                    isSearching = searching,
                    thinkingDurationSeconds = elapsedSec(),
                    work = workLog.toList(),
                    modelBadge = badge
                )
            )
        }
        emit("", searching = true)

        // Step 1: Plan 3 focused research queries
        val plannedQueries = planResearchQueries(config, request.userPrompt)
        queries.addAll(plannedQueries)
        thoughts.append("Plano de Pesquisa Profunda:\n")
        plannedQueries.forEachIndexed { idx, q -> thoughts.append("${idx + 1}. $q\n") }
        workLog.add("Plano pronto · ${plannedQueries.size} frentes de investigação")
        emit("", searching = true)

        // Step 2: Parallel search across Browserbase / Browserless
        val allHits = coroutineScope {
            plannedQueries.map { q ->
                async(Dispatchers.IO) { runCloudSearch(config, q, numResults = 4, deepScrape = false) }
            }.awaitAll().flatten()
        }.distinctBy { it.url.lowercase() }

        allHits.forEach { hit ->
            val src = hit.toWebSource()
            sources.putIfAbsent(src.domain.ifBlank { src.uri }.lowercase(), src)
        }
        workLog.add("Busca concluída · ${sources.size} fonte(s) coletadas")
        emit("", searching = true)

        // Step 3: Deep Smart Scrape top 3 distinct pages
        val topUrls = allHits.map { it.url }.distinct().take(3)
        val scrapedPages = if (topUrls.isNotEmpty() && config.hasCloudBrowser()) {
            workLog.add("Lendo conteúdo integral de ${topUrls.size} páginas (Smart Scrape)...")
            emit("", searching = true)
            coroutineScope {
                topUrls.map { url ->
                    async(Dispatchers.IO) { runCloudScrape(config, url, takeScreenshot = false) }
                }.awaitAll().filter { it.ok && it.markdown.isNotBlank() }
            }
        } else emptyList()

        workLog.add("Síntese em andamento · Gerando relatório completo com citações")
        emit("", searching = false)

        // Step 4: Synthesize comprehensive cited report
        val evidenceContext = buildString {
            appendLine("=== EVIDÊNCIAS COLETADAS EM TEMPO REAL ===")
            allHits.take(10).forEachIndexed { idx, h ->
                appendLine("[${idx + 1}] ${h.title} (${h.url})")
                if (h.snippet.isNotBlank()) appendLine("Resumo: ${h.snippet.take(500)}")
            }
            if (scrapedPages.isNotEmpty()) {
                appendLine("\n=== PÁGINAS LIDAS INTEGRALMENTE ===")
                scrapedPages.forEach { page ->
                    appendLine("## ${page.title} (${page.url})")
                    appendLine(page.markdown.take(4500))
                    appendLine()
                }
            }
        }

        val synthPrompt = """
            Você está executando o modo **Pesquisa Profunda (Deep Research)** do Mimo.
            Tema solicitado pelo usuário: "${request.userPrompt}"

            Com base nas evidências coletadas abaixo, escreva um relatório completo, aprofundado, bem estruturado em português do Brasil contendo:
            1. **Resumo Executivo** direto ao ponto
            2. **Análise Detalhada por Frentes** com fatos, números, datas e citações inline [1], [2]
            3. **Tabela Comparativa ou Cronologia** (quando útil)
            4. **Conclusões e Próximos Passos**
            5. **Fontes Consultadas** com links clicáveis em Markdown

            Ao final, inclua uma linha oculta com 3 sugestões de acompanhamento:
            <!--MIMO_FOLLOWUPS:["pergunta 1","pergunta 2","pergunta 3"]-->

            $evidenceContext
        """.trimIndent()

        val synthProfile = MimoModelCatalog.profileFor(AssistantMode.STUDY)
        val geminiKeys = listOf(config.geminiKey, config.geminiBackupKey).filter { it.isNotBlank() }
        val rawReport = StringBuilder()

        if (geminiKeys.isNotEmpty() && config.routingEngine != ModelRoutingEngine.NVIDIA_NIM_ONLY) {
            val contents = JSONArray().put(
                JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", synthPrompt)))
            )
            val turn = geminiClient.generateTurnWithTools(
                apiKeys = geminiKeys,
                preferredModels = synthProfile.geminiCandidates,
                systemInstruction = "Você é um pesquisador sênior do Mimo Deep Research. Entregue relatórios precisos, verificáveis e ricos em Markdown.",
                contents = contents,
                functionDeclarations = null,
                enableGoogleSearch = allHits.isEmpty(),
                effort = ReasoningEffort.HIGH,
                maxOutputTokens = 8192
            ) { vis, thought, qL, sL ->
                if (thought.isNotEmpty()) thoughts.append(thought)
                qL.forEach { queries.add(it) }
                sL.forEach { sources.putIfAbsent(it.domain.ifBlank { it.uri }.lowercase(), it) }
                if (vis.isNotEmpty()) {
                    rawReport.append(vis)
                    emit(rawReport.toString(), searching = false)
                }
            }
            badge = "Deep Research · Gemini ${turn.modelUsed}"
        } else {
            val msgs = JSONArray()
                .put(JSONObject().put("role", "system").put("content", "Você é um pesquisador sênior do Mimo Deep Research."))
                .put(JSONObject().put("role", "user").put("content", synthPrompt))
            val turn = nimClient.streamChat(
                apiKey = config.nvidiaNimKey,
                preferredModels = synthProfile.nimCandidates,
                userOverrideModel = config.preferredThinkNimModel,
                messages = msgs,
                maxTokens = 6000
            ) { vis, thought ->
                if (thought.isNotEmpty()) thoughts.append(thought)
                if (vis.isNotEmpty()) {
                    rawReport.append(vis)
                    emit(rawReport.toString(), searching = false)
                }
            }
            badge = "Deep Research · NIM ${turn.modelUsed}"
        }

        val (cleanReport, followUps) = extractFollowUps(rawReport.toString())
        val canvasDoc = CanvasArtifactDraft(
            title = "Pesquisa: ${request.userPrompt.take(40)}",
            kind = "document",
            content = cleanReport,
            language = "markdown"
        )
        workLog.add("Relatório salvo automaticamente no Canvas")

        return AiStreamResult(
            fullText = cleanReport,
            thoughtSummary = thoughts.toString(),
            searchQueries = queries.toList(),
            webSources = sources.values.toList(),
            activeCommands = commands.toList(),
            thinkingDurationSeconds = elapsedSec(),
            work = workLog.toList(),
            canvasDrafts = listOf(canvasDoc),
            followUpSuggestions = followUps,
            modelBadge = badge
        )
    }

    private suspend fun planResearchQueries(config: CloudSuiteConfig, topic: String): List<String> {
        val fallback = listOf(
            topic.take(160),
            "$topic análise completa dados 2026",
            "$topic comparativo fontes oficiais"
        )
        val prompt = "Gere um JSON array com exatamente 3 consultas de busca curtas e complementares para pesquisar profundamente: \"$topic\". Responda SOMENTE o JSON array, sem explicação."
        return runCatching {
            val geminiKeys = listOf(config.geminiKey, config.geminiBackupKey).filter { it.isNotBlank() }
            val raw = if (geminiKeys.isNotEmpty() && config.routingEngine != ModelRoutingEngine.NVIDIA_NIM_ONLY) {
                val contents = JSONArray().put(
                    JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
                geminiClient.generateTurnWithTools(
                    apiKeys = geminiKeys,
                    preferredModels = MimoModelCatalog.profileFor(AssistantMode.CONCISE).geminiCandidates,
                    systemInstruction = "Responda apenas um JSON array de strings.",
                    contents = contents,
                    functionDeclarations = null,
                    enableGoogleSearch = false,
                    effort = ReasoningEffort.INSTANT,
                    maxOutputTokens = 256
                ) { _, _, _, _ -> }.text
            } else if (config.nvidiaNimKey.isNotBlank()) {
                val msgs = JSONArray().put(JSONObject().put("role", "user").put("content", prompt))
                nimClient.streamChat(
                    apiKey = config.nvidiaNimKey,
                    preferredModels = MimoModelCatalog.profileFor(AssistantMode.CONCISE).nimCandidates,
                    messages = msgs,
                    maxTokens = 256
                ) { _, _ -> }.text
            } else ""

            val startIdx = raw.indexOf('[')
            val endIdx = raw.lastIndexOf(']')
            if (startIdx >= 0 && endIdx > startIdx) {
                val arr = JSONArray(raw.substring(startIdx, endIdx + 1))
                (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotBlank() }.take(4)
                    .ifEmpty { fallback }
            } else fallback
        }.getOrDefault(fallback)
    }

    private suspend fun runGeminiLoop(
        request: OrchestrationRequest,
        tierProfile: ModelTierProfile,
        systemInstruction: String,
        toolSpecs: List<MimoToolDefinitions.ToolSpec>,
        onToolCall: suspend (String, JSONObject) -> String,
        onDelta: (String, String, List<String>, List<WebSearchSource>) -> Unit,
        onStage: (String, String) -> Unit
    ): Pair<String, String> {
        val keys = listOf(request.config.geminiKey, request.config.geminiBackupKey).filter { it.isNotBlank() }
        val contents = JSONArray()
        request.history.takeLast(24).forEach { msg ->
            val role = if (msg.role == "model") "model" else "user"
            if (msg.text.isNotBlank()) {
                contents.put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", msg.text.take(6000))))
                )
            }
        }

        val userParts = JSONArray()
        request.attachmentBitmap?.let { bmp ->
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().put("mimeType", "image/jpeg").put("data", GeminiDirectClient.encodeBitmapJpeg(bmp))
                )
            )
        }
        request.extraReferenceBitmaps.take(3).forEach { bmp ->
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().put("mimeType", "image/jpeg").put("data", GeminiDirectClient.encodeBitmapJpeg(bmp))
                )
            )
        }
        request.attachmentInlineMedia?.let { media ->
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().put("mimeType", media.mimeType).put("data", media.base64Data)
                )
            )
        }
        val combinedUserText = buildString {
            if (!request.attachmentText.isNullOrBlank()) {
                appendLine("Arquivo anexado (${request.attachmentName.orEmpty().ifBlank { "anexo.txt" }}):")
                appendLine(request.attachmentText.take(14_000))
                appendLine()
            }
            append(request.userPrompt)
        }
        userParts.put(JSONObject().put("text", combinedUserText))
        contents.put(JSONObject().put("role", "user").put("parts", userParts))

        val fnDecls = if (toolSpecs.isNotEmpty()) MimoToolDefinitions.toGeminiFunctionDeclarations(toolSpecs) else null
        val maxIterations = when {
            request.mode.isFlashModel -> 3
            request.mode.isThinkModel -> 7
            else -> 5
        }

        var lastModel = tierProfile.geminiCandidates.first()
        val finalText = StringBuilder()

        for (step in 0 until maxIterations) {
            val stepText = StringBuilder()
            val turn = geminiClient.generateTurnWithTools(
                apiKeys = keys,
                preferredModels = tierProfile.geminiCandidates,
                systemInstruction = systemInstruction,
                contents = contents,
                functionDeclarations = fnDecls,
                enableGoogleSearch = fnDecls == null,
                effort = request.reasoningEffort,
                maxOutputTokens = tierProfile.maxOutputTokens
            ) { vis, thought, qL, sL ->
                if (vis.isNotEmpty()) stepText.append(vis)
                onDelta(finalText.toString() + stepText.toString(), thought, qL, sL)
            }
            lastModel = turn.modelUsed
            if (step == 0) {
                onStage("Modelo ativo · Gemini $lastModel", lastModel)
            }

            if (turn.toolCalls.isEmpty()) {
                finalText.append(turn.text)
                break
            }

            // Append model's functionCall turn to conversation
            val modelTurnParts = JSONArray()
            if (turn.text.isNotBlank()) {
                modelTurnParts.put(JSONObject().put("text", turn.text))
            }
            turn.toolCalls.forEach { tc ->
                modelTurnParts.put(
                    JSONObject().put(
                        "functionCall",
                        JSONObject().put("name", tc.name).put("args", tc.args)
                    )
                )
            }
            contents.put(JSONObject().put("role", "model").put("parts", modelTurnParts))

            // Execute every requested tool & feed functionResponse back to Gemini
            val responseParts = JSONArray()
            for (tc in turn.toolCalls) {
                val resultText = onToolCall(tc.name, tc.args)
                responseParts.put(
                    JSONObject().put(
                        "functionResponse",
                        JSONObject()
                            .put("name", tc.name)
                            .put("response", JSONObject().put("result", resultText.take(14_000)))
                    )
                )
            }
            contents.put(JSONObject().put("role", "user").put("parts", responseParts))
        }

        return finalText.toString() to lastModel
    }

    private suspend fun runNvidiaNimLoop(
        request: OrchestrationRequest,
        tierProfile: ModelTierProfile,
        systemInstruction: String,
        toolSpecs: List<MimoToolDefinitions.ToolSpec>,
        onToolCall: suspend (String, JSONObject) -> String,
        onDelta: (String, String) -> Unit,
        onStage: (String, String) -> Unit
    ): Pair<String, String> {
        val messages = JSONArray().put(
            JSONObject().put("role", "system").put("content", systemInstruction)
        )
        request.history.takeLast(20).forEach { msg ->
            val role = if (msg.role == "model") "assistant" else "user"
            if (msg.text.isNotBlank()) {
                messages.put(JSONObject().put("role", role).put("content", msg.text.take(5000)))
            }
        }
        val combinedPrompt = buildString {
            if (!request.attachmentText.isNullOrBlank()) {
                appendLine("Arquivo anexado (${request.attachmentName.orEmpty().ifBlank { "anexo.txt" }}):")
                appendLine(request.attachmentText.take(12_000))
                appendLine()
            }
            append(request.userPrompt)
        }
        messages.put(JSONObject().put("role", "user").put("content", combinedPrompt))

        val overrideModel = when {
            request.mode.isFlashModel -> request.config.preferredFlashNimModel
            request.mode.isThinkModel -> request.config.preferredThinkNimModel
            else -> request.config.preferredProNimModel
        }
        val openAiTools = if (toolSpecs.isNotEmpty()) MimoToolDefinitions.toOpenAiTools(toolSpecs) else null
        val maxIterations = if (request.mode.isFlashModel) 3 else 6
        val finalText = StringBuilder()
        var lastModel = tierProfile.nimCandidates.first()

        for (step in 0 until maxIterations) {
            val stepText = StringBuilder()
            val turn = nimClient.streamChat(
                apiKey = request.config.nvidiaNimKey,
                preferredModels = tierProfile.nimCandidates,
                userOverrideModel = overrideModel,
                messages = messages,
                tools = openAiTools,
                maxTokens = tierProfile.maxOutputTokens,
                temperature = if (request.mode.isThinkModel) 0.5 else 0.7
            ) { vis, reasoning ->
                if (vis.isNotEmpty()) stepText.append(vis)
                onDelta(finalText.toString() + stepText.toString(), reasoning)
            }
            lastModel = turn.modelUsed
            if (step == 0) {
                onStage("Modelo ativo · NVIDIA NIM ($lastModel)", lastModel)
            }

            if (turn.toolCalls.isEmpty()) {
                finalText.append(turn.text)
                break
            }

            val assistantMsg = JSONObject()
                .put("role", "assistant")
                .put("content", turn.text)
            val tcArr = JSONArray()
            turn.toolCalls.forEach { tc ->
                tcArr.put(
                    JSONObject()
                        .put("id", tc.id)
                        .put("type", "function")
                        .put(
                            "function",
                            JSONObject().put("name", tc.name).put("arguments", tc.argumentsJson)
                        )
                )
            }
            assistantMsg.put("tool_calls", tcArr)
            messages.put(assistantMsg)

            for (tc in turn.toolCalls) {
                val parsedArgs = runCatching { JSONObject(tc.argumentsJson) }.getOrDefault(JSONObject())
                val resultText = onToolCall(tc.name, parsedArgs)
                messages.put(
                    JSONObject()
                        .put("role", "tool")
                        .put("tool_call_id", tc.id)
                        .put("name", tc.name)
                        .put("content", resultText.take(14_000))
                )
            }
        }

        return finalText.toString() to lastModel
    }

    private suspend fun runCloudSearch(
        config: CloudSuiteConfig,
        query: String,
        numResults: Int,
        deepScrape: Boolean
    ): List<CloudSearchHit> {
        if (config.browserbaseKey.isNotBlank() && !deepScrape) {
            val bb = runCatching { browserbaseClient.search(config.browserbaseKey, query, numResults) }.getOrNull()
            if (!bb.isNullOrEmpty()) return bb
        }
        if (config.browserlessKey.isNotBlank()) {
            val bl = runCatching {
                browserlessClient.search(config.browserlessKey, query, limit = numResults.coerceAtMost(5), scrapeMarkdown = deepScrape)
            }.getOrNull()
            if (!bl.isNullOrEmpty()) return bl
        }
        if (config.browserbaseKey.isNotBlank()) {
            val bb = runCatching { browserbaseClient.search(config.browserbaseKey, query, numResults) }.getOrNull()
            if (!bb.isNullOrEmpty()) return bb
        }
        return emptyList()
    }

    private suspend fun runCloudScrape(
        config: CloudSuiteConfig,
        url: String,
        takeScreenshot: Boolean
    ): SmartScrapeResult {
        if (config.browserlessKey.isNotBlank()) {
            val formats = if (takeScreenshot) listOf("markdown", "links", "screenshot") else listOf("markdown", "links")
            val bl = runCatching { browserlessClient.smartScrape(config.browserlessKey, url, formats = formats) }.getOrNull()
            if (bl != null && bl.ok) return bl
        }
        if (config.browserbaseKey.isNotBlank()) {
            val bb = runCatching { browserbaseClient.fetchMarkdown(config.browserbaseKey, url) }.getOrNull()
            if (bb != null && bb.ok) return bb
        }
        return SmartScrapeResult(
            ok = false, url = url, title = url, markdown = "", links = emptyList(),
            strategy = "none", error = "Nenhum provedor de navegador em nuvem disponível."
        )
    }

    private suspend fun runDaytonaSafe(
        apiKey: String,
        mode: String,
        content: String,
        language: String
    ): String = runCatching {
        val sandbox = reusableDaytonaSandbox ?: daytonaClient.createSandbox(apiKey, language).also {
            reusableDaytonaSandbox = it
        }
        val res = if (mode.equals("shell", ignoreCase = true) || mode.equals("bash", ignoreCase = true)) {
            daytonaClient.executeCommand(apiKey, sandbox.id, content)
        } else {
            daytonaClient.runCode(apiKey, sandbox.id, content, language)
        }
        res.toToolSummary()
    }.getOrElse { err ->
        reusableDaytonaSandbox = null
        "Erro no Daytona Cloud Sandbox: ${err.localizedMessage}"
    }

    private fun buildSystemPrompt(
        request: OrchestrationRequest,
        nimReasoningHint: String
    ): String = buildString {
        val today = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date())
        appendLine("Você é o Mimo, assistente de IA completo com capacidades de nuvem de nível ChatGPT.")
        appendLine("Data atual: $today.")
        appendLine(request.mode.systemGuidance)

        if (request.userDisplayName.isNotBlank()) {
            appendLine("Nome do usuário: ${request.userDisplayName}.")
        }
        if (request.activeAssistantDirective.isNotBlank()) {
            appendLine("\n[Assistente / Skill Ativo]\n${request.activeAssistantDirective}")
        }
        if (request.projectInstructions.isNotBlank()) {
            appendLine("\n[Instruções do Projeto Atual]\n${request.projectInstructions}")
        }
        if (request.customInstructions.isNotBlank()) {
            appendLine("\n[Instruções Personalizadas do Usuário]\n${request.customInstructions}")
        }
        if (!request.temporaryChat && request.memoryContext.isNotBlank()) {
            appendLine("\n[Memória Persistente do Usuário]\n${request.memoryContext}")
        }
        if (!request.temporaryChat && request.recentHistoryDigest.isNotBlank()) {
            appendLine("\n[Contexto de Conversas Recentes]\n${request.recentHistoryDigest}")
        }
        if (nimReasoningHint.isNotBlank()) {
            appendLine("\n[Análise Prévia do Motor NVIDIA NIM Raciocínio]\n$nimReasoningHint")
        }

        when (request.activeTool) {
            ActiveChatTool.CODE_INTERPRETER -> appendLine(
                "\n[MODO ATIVO: CODE INTERPRETER (E2B)] Use a ferramenta `run_python_e2b` para executar código Python real, analisar dados e gerar gráficos matplotlib sempre que houver cálculos, dados ou visualização."
            )
            ActiveChatTool.CLOUD_BROWSER -> appendLine(
                "\n[MODO ATIVO: NAVEGADOR EM NUVEM] Use `web_search`, `browse_webpage`, `capture_webpage_screenshot` ou `open_cloud_browser_session` para navegar e inspecionar sites ao vivo."
            )
            ActiveChatTool.CODEX_CLOUD -> appendLine(
                "\n[MODO ATIVO: CODEX CLOUD (DAYTONA)] Use `run_daytona_workspace` para rodar comandos Linux, scripts, testes e engenharia de software no sandbox persistente na nuvem."
            )
            ActiveChatTool.CANVAS -> appendLine(
                "\n[MODO ATIVO: CANVAS / ESPAÇO] Use `create_canvas_page` para criar documentos longos, código completo, apresentações ou sites HTML/CSS/JS interativos."
            )
            ActiveChatTool.STUDY_MODE -> appendLine(
                "\n[MODO ATIVO: ESTUDAR E APRENDER] Atue como tutor socrático passo a passo: verifique o entendimento do aluno, divida em etapas claras, forneça analogias, e quando útil inclua flashcards/quiz interativos em um bloco ```mimo-widget```."
            )
            else -> appendLine(
                "\nVocê possui ferramentas reais em nuvem (busca web, navegador stealth, screenshots, Live View, E2B Code Interpreter, Daytona Codex Cloud, geração de imagem, Canvas, Memória e Tarefas Agendadas). Use-as proativamente sempre que entregarem um resultado real, verificado ou executável."
            )
        }

        if (request.visualAnswersRich && !request.voiceFriendly) {
            appendLine(
                "\n[RESPOSTAS VISUAIS / INTELLIGENT UI] Quando uma explicação ficar muito melhor com um widget interativo (calculadora, simulador, quiz, flashcards, comparador visual ou gráfico interativo), você pode incluir um bloco de código ```mimo-widget contendo HTML+CSS+JS autocontido em tema escuro (#111318, texto #F2F4F8, destaque #6C8CFF)."
            )
        }
        if (request.voiceFriendly) {
            appendLine("\n[MODO VOZ] Responda de forma natural, fluida e concisa para leitura em voz alta, sem tabelas longas ou blocos extensos.")
        } else if (request.enableFollowUpSuggestions) {
            appendLine("\nAo final da resposta (apenas na resposta final ao usuário), adicione discretamente 3 sugestões curtas de continuação no formato exato: <!--MIMO_FOLLOWUPS:[\"Sugestão 1\",\"Sugestão 2\",\"Sugestão 3\"]-->")
        }
    }

    companion object {
        fun stripFollowUpMarkerForStreaming(raw: String): String {
            val markerIdx = raw.indexOf("<!--MIMO_FOLLOWUPS")
            return if (markerIdx >= 0) raw.substring(0, markerIdx).trimEnd() else raw
        }

        fun extractFollowUps(raw: String): Pair<String, List<String>> {
            val match = FOLLOWUP_MARKER_REGEX.find(raw) ?: return stripFollowUpMarkerForStreaming(raw).trim() to emptyList()
            val cleaned = raw.removeRange(match.range).trim()
            val list = runCatching {
                val arr = JSONArray(match.groupValues[1])
                (0 until arr.length()).map { arr.optString(it).trim() }.filter { it.isNotBlank() }.take(3)
            }.getOrDefault(emptyList())
            return cleaned to list
        }
    }
}
