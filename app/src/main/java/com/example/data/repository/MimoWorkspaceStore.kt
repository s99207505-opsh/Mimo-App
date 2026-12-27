package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class MemoryItem(
    val id: String = UUID.randomUUID().toString(),
    val fact: String,
    val category: String = "contexto",
    val projectId: String? = null,
    val source: String = "auto",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class MimoProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String = "",
    val emoji: String = "📁",
    val customInstructions: String = "",
    val projectOnlyMemory: Boolean = false,
    val files: Map<String, String> = emptyMap(),
    val conversationIds: List<String> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SpaceCanvasItem(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val kind: String = "document", // document, code, site, slides
    val content: String,
    val language: String = "markdown",
    val conversationId: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class SavedReferenceImage(
    val id: String = UUID.randomUUID().toString(),
    val handle: String, // e.g. "logo" -> invoked via @logo
    val label: String,
    val filePath: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class SpaceImageEntry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val sourceLabel: String,
    val filePath: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class MimoScheduledTask(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val prompt: String,
    val intervalMinutes: Int = 1440, // 0 = one-time, 60 = hourly, 1440 = daily, 10080 = weekly
    val enabled: Boolean = true,
    val lastRunAtMs: Long = 0L,
    val lastSummary: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class DotActivityEntry(
    val id: String = UUID.randomUUID().toString(),
    val taskId: String,
    val title: String,
    val summary: String,
    val status: String = "ok",
    val timestampMs: Long = System.currentTimeMillis()
)

data class MimoPluginItem(
    val id: String = UUID.randomUUID().toString(),
    val handle: String, // invoked via @handle
    val name: String,
    val description: String,
    val category: String,
    val systemPrompt: String,
    val defaultMode: String = AssistantMode.GENERAL.firestoreValue,
    val enabled: Boolean = true,
    val isBuiltIn: Boolean = false,
    val webhookUrl: String = ""
)

data class ChatOrganizationMeta(
    val archivedIds: Set<String> = emptySet(),
    val lockedIds: Set<String> = emptySet(),
    val lockPinHash: String = ""
)

data class MimoWorkspaceSnapshot(
    val memories: List<MemoryItem> = emptyList(),
    val projects: List<MimoProject> = emptyList(),
    val canvasItems: List<SpaceCanvasItem> = emptyList(),
    val referenceImages: List<SavedReferenceImage> = emptyList(),
    val spaceImages: List<SpaceImageEntry> = emptyList(),
    val scheduledTasks: List<MimoScheduledTask> = emptyList(),
    val dotActivities: List<DotActivityEntry> = emptyList(),
    val plugins: List<MimoPluginItem> = defaultBuiltInPlugins(),
    val chatOrg: ChatOrganizationMeta = ChatOrganizationMeta()
)

fun defaultBuiltInPlugins(): List<MimoPluginItem> = listOf(
    MimoPluginItem(
        id = "builtin_e2b",
        handle = "python",
        name = "Code Interpreter (E2B)",
        description = "Executa Python, JavaScript, Bash e gráficos matplotlib em microVM Firecracker.",
        category = "Nuvem & Código",
        systemPrompt = "Use a ferramenta run_python_e2b para resolver com código real, tabelas e gráficos verificados.",
        defaultMode = AssistantMode.GENERAL.firestoreValue,
        isBuiltIn = true
    ),
    MimoPluginItem(
        id = "builtin_daytona",
        handle = "codex",
        name = "Codex Cloud (Daytona)",
        description = "Workspace Linux persistente para desenvolvimento, terminal, Git e testes automatizados.",
        category = "Nuvem & Código",
        systemPrompt = "Atue como engenheiro de software autônomo usando run_daytona_workspace para criar, executar e validar código.",
        defaultMode = AssistantMode.STUDY.firestoreValue,
        isBuiltIn = true
    ),
    MimoPluginItem(
        id = "builtin_browser",
        handle = "navegador",
        name = "Navegador em Nuvem",
        description = "Browserbase Live View + Browserless Smart Scrape, screenshots e extração web.",
        category = "Web & Pesquisa",
        systemPrompt = "Use web_search, browse_webpage, capture_webpage_screenshot e open_cloud_browser_session para navegar ao vivo.",
        defaultMode = AssistantMode.GENERAL.firestoreValue,
        isBuiltIn = true
    ),
    MimoPluginItem(
        id = "builtin_research",
        handle = "pesquisa",
        name = "Pesquisa Profunda",
        description = "Agente multi-etapas com planejamento de consultas, leitura integral e relatório citado.",
        category = "Web & Pesquisa",
        systemPrompt = "Realize pesquisa aprofundada com múltiplas consultas, leitura de fontes primárias e relatório estruturado com citações.",
        defaultMode = AssistantMode.STUDY.firestoreValue,
        isBuiltIn = true
    ),
    MimoPluginItem(
        id = "builtin_canvas",
        handle = "site",
        name = "Criador de Sites & Canvas",
        description = "Cria páginas HTML/CSS/JS interativas, dashboards, slides e documentos editáveis no Espaço.",
        category = "Criação",
        systemPrompt = "Use create_canvas_page com kind='site' ou 'document' para entregar artefatos completos, bonitos e interativos.",
        defaultMode = AssistantMode.GENERAL.firestoreValue,
        isBuiltIn = true
    ),
    MimoPluginItem(
        id = "builtin_tutor",
        handle = "tutor",
        name = "Tutor Socrático & Estudo",
        description = "Explica passo a passo, faz perguntas guiadas e cria flashcards e quizzes interativos.",
        category = "Aprendizagem",
        systemPrompt = "Atue como tutor socrático paciente: explique passo a passo, cheque o entendimento e ofereça flashcards/quizzes interativos em blocos mimo-widget.",
        defaultMode = AssistantMode.STUDY.firestoreValue,
        isBuiltIn = true
    )
)

/**
 * Local per-user workspace store implementing full ChatGPT Android persistence:
 * Persistent Memory, Projects, Space/Canvas, @Reference Images, Image Library,
 * Mimo Dot / Scheduled Tasks, Plugins & Custom @Assistants, and Archived/Locked chats.
 * Kept strictly local so Firestore's locked schema remains 100% untouched.
 */
class MimoWorkspaceStore(context: Context, userId: String) {
    private val appContext = context.applicationContext
    private val safeUserKey = sha256(userId.ifBlank { "local" }).take(24)
    private val storeFile = AtomicFile(File(appContext.filesDir, "mimo_workspace_$safeUserKey.json"))
    private val imagesDir = File(appContext.filesDir, "mimo_space_images_$safeUserKey").apply { mkdirs() }

    private companion object {
        val lock = Any()
        fun sha256(raw: String): String =
            MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
                .joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    private val _state = MutableStateFlow(loadInternal())
    val state: StateFlow<MimoWorkspaceSnapshot> = _state.asStateFlow()

    fun reload() {
        _state.value = loadInternal()
    }

    // ---- MEMORY ----
    fun addMemory(fact: String, category: String = "contexto", projectId: String? = null, source: String = "manual"): MemoryItem? {
        val cleaned = fact.trim().take(320)
        if (cleaned.isBlank()) return null
        val exists = _state.value.memories.any { it.fact.equals(cleaned, ignoreCase = true) && it.projectId == projectId }
        if (exists) return null
        val item = MemoryItem(fact = cleaned, category = category.ifBlank { "contexto" }, projectId = projectId, source = source)
        mutate { it.copy(memories = listOf(item) + it.memories) }
        return item
    }

    fun deleteMemory(id: String) = mutate { it.copy(memories = it.memories.filterNot { m -> m.id == id }) }
    fun clearMemories() = mutate { it.copy(memories = emptyList()) }

    fun buildMemoryPromptContext(projectId: String?, projectOnlyMemory: Boolean): String {
        val items = _state.value.memories.filter { mem ->
            if (projectOnlyMemory && projectId != null) mem.projectId == projectId
            else mem.projectId == null || mem.projectId == projectId
        }.take(30)
        if (items.isEmpty()) return ""
        return items.joinToString("\n") { "- [${it.category}] ${it.fact}" }
    }

    // ---- PROJECTS ----
    fun upsertProject(project: MimoProject): MimoProject {
        val updated = project.copy(updatedAtMs = System.currentTimeMillis())
        mutate { snap ->
            val rest = snap.projects.filterNot { it.id == updated.id }
            snap.copy(projects = listOf(updated) + rest)
        }
        return updated
    }

    fun deleteProject(projectId: String) = mutate { snap ->
        snap.copy(
            projects = snap.projects.filterNot { it.id == projectId },
            memories = snap.memories.filterNot { it.projectId == projectId }
        )
    }

    fun attachConversationToProject(projectId: String, conversationId: String) = mutate { snap ->
        snap.copy(
            projects = snap.projects.map { p ->
                val cleaned = p.conversationIds.filterNot { it == conversationId }
                if (p.id == projectId) p.copy(conversationIds = (listOf(conversationId) + cleaned).distinct(), updatedAtMs = System.currentTimeMillis())
                else p.copy(conversationIds = cleaned)
            }
        )
    }

    fun addProjectFile(projectId: String, fileName: String, content: String) = mutate { snap ->
        snap.copy(
            projects = snap.projects.map { p ->
                if (p.id == projectId) {
                    p.copy(files = p.files + (fileName.take(80) to content.take(20_000)), updatedAtMs = System.currentTimeMillis())
                } else p
            }
        )
    }

    fun removeProjectFile(projectId: String, fileName: String) = mutate { snap ->
        snap.copy(
            projects = snap.projects.map { p ->
                if (p.id == projectId) p.copy(files = p.files - fileName, updatedAtMs = System.currentTimeMillis())
                else p
            }
        )
    }

    fun projectForConversation(conversationId: String?): MimoProject? {
        if (conversationId.isNullOrBlank()) return null
        return _state.value.projects.firstOrNull { conversationId in it.conversationIds }
    }

    // ---- CANVAS & SPACE ----
    fun upsertCanvasItem(item: SpaceCanvasItem): SpaceCanvasItem {
        val updated = item.copy(updatedAtMs = System.currentTimeMillis())
        mutate { snap ->
            val rest = snap.canvasItems.filterNot { it.id == updated.id }
            snap.copy(canvasItems = listOf(updated) + rest)
        }
        return updated
    }

    fun deleteCanvasItem(id: String) = mutate { snap ->
        snap.copy(canvasItems = snap.canvasItems.filterNot { it.id == id })
    }

    fun saveSpaceImage(bitmap: Bitmap, title: String, sourceLabel: String): SpaceImageEntry {
        val id = UUID.randomUUID().toString()
        val file = File(imagesDir, "img_$id.png")
        runCatching {
            file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 92, out) }
        }
        val entry = SpaceImageEntry(
            id = id,
            title = title.ifBlank { "Imagem do Mimo" }.take(80),
            sourceLabel = sourceLabel.ifBlank { "Mimo" }.take(40),
            filePath = file.absolutePath
        )
        mutate { snap ->
            snap.copy(spaceImages = (listOf(entry) + snap.spaceImages).take(80))
        }
        return entry
    }

    fun deleteSpaceImage(id: String) = mutate { snap ->
        snap.spaceImages.firstOrNull { it.id == id }?.let { runCatching { File(it.filePath).delete() } }
        snap.copy(spaceImages = snap.spaceImages.filterNot { it.id == id })
    }

    fun saveReferenceImage(handleRaw: String, label: String, bitmap: Bitmap): SavedReferenceImage {
        val cleanHandle = handleRaw.trim().removePrefix("@").lowercase()
            .replace(Regex("[^a-z0-9_-]"), "").ifBlank { "ref${System.currentTimeMillis() % 1000}" }
        val id = UUID.randomUUID().toString()
        val file = File(imagesDir, "ref_${cleanHandle}_$id.png")
        runCatching {
            file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 92, out) }
        }
        val ref = SavedReferenceImage(
            id = id,
            handle = cleanHandle,
            label = label.ifBlank { "@$cleanHandle" }.take(60),
            filePath = file.absolutePath
        )
        mutate { snap ->
            val rest = snap.referenceImages.filterNot { it.handle.equals(cleanHandle, ignoreCase = true) }
            snap.copy(referenceImages = listOf(ref) + rest)
        }
        return ref
    }

    fun deleteReferenceImage(id: String) = mutate { snap ->
        snap.referenceImages.firstOrNull { it.id == id }?.let { runCatching { File(it.filePath).delete() } }
        snap.copy(referenceImages = snap.referenceImages.filterNot { it.id == id })
    }

    fun resolveMentionedReferenceBitmaps(prompt: String): List<Pair<SavedReferenceImage, Bitmap>> {
        val mentions = Regex("@([a-zA-Z0-9_-]{2,32})").findAll(prompt).map { it.groupValues[1].lowercase() }.toSet()
        if (mentions.isEmpty()) return emptyList()
        return _state.value.referenceImages
            .filter { it.handle.lowercase() in mentions }
            .take(3)
            .mapNotNull { ref ->
                val bmp = runCatching { BitmapFactory.decodeFile(ref.filePath) }.getOrNull()
                if (bmp != null) ref to bmp else null
            }
    }

    // ---- MIMO DOT & SCHEDULED TASKS ----
    fun upsertTask(task: MimoScheduledTask): MimoScheduledTask {
        mutate { snap ->
            val rest = snap.scheduledTasks.filterNot { it.id == task.id }
            snap.copy(scheduledTasks = listOf(task) + rest)
        }
        return task
    }

    fun toggleTaskEnabled(taskId: String, enabled: Boolean) = mutate { snap ->
        snap.copy(scheduledTasks = snap.scheduledTasks.map { if (it.id == taskId) it.copy(enabled = enabled) else it })
    }

    fun deleteTask(taskId: String) = mutate { snap ->
        snap.copy(scheduledTasks = snap.scheduledTasks.filterNot { it.id == taskId })
    }

    fun recordTaskRun(taskId: String, title: String, summary: String, status: String = "ok") {
        val now = System.currentTimeMillis()
        val entry = DotActivityEntry(taskId = taskId, title = title, summary = summary.take(1500), status = status, timestampMs = now)
        mutate { snap ->
            snap.copy(
                scheduledTasks = snap.scheduledTasks.map {
                    if (it.id == taskId) it.copy(lastRunAtMs = now, lastSummary = summary.take(400)) else it
                },
                dotActivities = (listOf(entry) + snap.dotActivities).take(50)
            )
        }
    }

    // ---- PLUGINS & CUSTOM @ASSISTANTS ----
    fun upsertPlugin(plugin: MimoPluginItem): MimoPluginItem {
        val cleanHandle = plugin.handle.trim().removePrefix("@").lowercase()
            .replace(Regex("[^a-z0-9_-]"), "").ifBlank { "assistente" }
        val normalized = plugin.copy(handle = cleanHandle)
        mutate { snap ->
            val rest = snap.plugins.filterNot { it.id == normalized.id }
            snap.copy(plugins = rest + normalized)
        }
        return normalized
    }

    fun togglePlugin(pluginId: String, enabled: Boolean) = mutate { snap ->
        snap.copy(plugins = snap.plugins.map { if (it.id == pluginId) it.copy(enabled = enabled) else it })
    }

    fun deletePlugin(pluginId: String) = mutate { snap ->
        snap.copy(plugins = snap.plugins.filterNot { it.id == pluginId && !it.isBuiltIn })
    }

    fun findMentionedPlugin(prompt: String): MimoPluginItem? {
        val mentions = Regex("@([a-zA-Z0-9_-]{2,32})").findAll(prompt).map { it.groupValues[1].lowercase() }.toList()
        if (mentions.isEmpty()) return null
        return _state.value.plugins.firstOrNull { it.enabled && it.handle.lowercase() in mentions }
    }

    // ---- ARCHIVED & LOCKED CHATS ----
    fun toggleArchiveChat(conversationId: String) = mutate { snap ->
        val next = if (conversationId in snap.chatOrg.archivedIds) {
            snap.chatOrg.archivedIds - conversationId
        } else {
            snap.chatOrg.archivedIds + conversationId
        }
        snap.copy(chatOrg = snap.chatOrg.copy(archivedIds = next))
    }

    fun toggleLockChat(conversationId: String) = mutate { snap ->
        val next = if (conversationId in snap.chatOrg.lockedIds) {
            snap.chatOrg.lockedIds - conversationId
        } else {
            snap.chatOrg.lockedIds + conversationId
        }
        snap.copy(chatOrg = snap.chatOrg.copy(lockedIds = next))
    }

    fun setLockPin(pin: String) {
        val clean = pin.trim()
        mutate { snap ->
            snap.copy(chatOrg = snap.chatOrg.copy(lockPinHash = if (clean.isBlank()) "" else sha256("mimo_pin:$clean")))
        }
    }

    fun hasLockPin(): Boolean = _state.value.chatOrg.lockPinHash.isNotBlank()

    fun verifyLockPin(pin: String): Boolean {
        val saved = _state.value.chatOrg.lockPinHash
        if (saved.isBlank()) return true
        return saved == sha256("mimo_pin:${pin.trim()}")
    }

    // ---- DATA EXPORT ----
    fun formatConversationAsMarkdown(title: String, messages: List<ChatMessage>): String = buildString {
        val df = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("pt", "BR"))
        appendLine("# ${title.ifBlank { "Conversa Mimo" }}")
        appendLine("_Exportado do Mimo em ${df.format(Date())}_")
        appendLine()
        messages.forEach { msg ->
            val speaker = if (msg.role == "model") "**Mimo**" else "**Você**"
            appendLine("### $speaker")
            if (!msg.attachmentNote.isNullOrBlank()) {
                appendLine("> Anexo: ${msg.attachmentNote}")
            }
            appendLine(msg.text)
            appendLine()
        }
    }

    fun exportAllDataAsJson(conversations: List<Conversation>, activeMessages: List<ChatMessage>): String {
        val snap = _state.value
        val root = serializeSnapshot(snap)
        val convArr = JSONArray()
        conversations.forEach { c ->
            convArr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("title", c.title)
                    .put("preview", c.preview)
                    .put("assistantMode", c.assistantMode)
                    .put("pinned", c.pinned)
                    .put("messageCount", c.messageCount)
            )
        }
        val msgArr = JSONArray()
        activeMessages.forEach { m ->
            msgArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("role", m.role)
                    .put("text", m.text)
                    .put("sequence", m.sequence)
            )
        }
        root.put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).format(Date()))
        root.put("conversations", convArr)
        root.put("activeConversationMessages", msgArr)
        return root.toString(2)
    }

    // ---- INTERNAL PERSISTENCE ----
    private fun mutate(transform: (MimoWorkspaceSnapshot) -> MimoWorkspaceSnapshot) {
        synchronized(lock) {
            val next = transform(_state.value)
            _state.value = next
            writeInternal(next)
        }
    }

    private fun writeInternal(snapshot: MimoWorkspaceSnapshot) {
        val bytes = serializeSnapshot(snapshot).toString().toByteArray(Charsets.UTF_8)
        val stream = storeFile.startWrite()
        try {
            stream.write(bytes)
            storeFile.finishWrite(stream)
        } catch (e: Exception) {
            storeFile.failWrite(stream)
        }
    }

    private fun loadInternal(): MimoWorkspaceSnapshot = synchronized(lock) {
        if (!storeFile.baseFile.exists() && !File(storeFile.baseFile.path + ".bak").exists()) {
            return@synchronized MimoWorkspaceSnapshot()
        }
        runCatching {
            val raw = String(storeFile.readFully(), Charsets.UTF_8)
            deserializeSnapshot(JSONObject(raw))
        }.getOrDefault(MimoWorkspaceSnapshot())
    }

    private fun serializeSnapshot(s: MimoWorkspaceSnapshot): JSONObject {
        val root = JSONObject()
        root.put("memories", JSONArray().also { arr ->
            s.memories.forEach { m ->
                arr.put(
                    JSONObject()
                        .put("id", m.id).put("fact", m.fact).put("category", m.category)
                        .put("projectId", m.projectId ?: JSONObject.NULL)
                        .put("source", m.source).put("createdAtMs", m.createdAtMs)
                )
            }
        })
        root.put("projects", JSONArray().also { arr ->
            s.projects.forEach { p ->
                val filesObj = JSONObject()
                p.files.forEach { (k, v) -> filesObj.put(k, v) }
                val convIds = JSONArray().also { ca -> p.conversationIds.forEach { ca.put(it) } }
                arr.put(
                    JSONObject()
                        .put("id", p.id).put("name", p.name).put("description", p.description)
                        .put("emoji", p.emoji).put("customInstructions", p.customInstructions)
                        .put("projectOnlyMemory", p.projectOnlyMemory)
                        .put("files", filesObj).put("conversationIds", convIds)
                        .put("updatedAtMs", p.updatedAtMs)
                )
            }
        })
        root.put("canvasItems", JSONArray().also { arr ->
            s.canvasItems.forEach { c ->
                arr.put(
                    JSONObject()
                        .put("id", c.id).put("title", c.title).put("kind", c.kind)
                        .put("content", c.content).put("language", c.language)
                        .put("conversationId", c.conversationId ?: JSONObject.NULL)
                        .put("updatedAtMs", c.updatedAtMs)
                )
            }
        })
        root.put("referenceImages", JSONArray().also { arr ->
            s.referenceImages.forEach { r ->
                arr.put(
                    JSONObject()
                        .put("id", r.id).put("handle", r.handle).put("label", r.label)
                        .put("filePath", r.filePath).put("createdAtMs", r.createdAtMs)
                )
            }
        })
        root.put("spaceImages", JSONArray().also { arr ->
            s.spaceImages.forEach { i ->
                arr.put(
                    JSONObject()
                        .put("id", i.id).put("title", i.title).put("sourceLabel", i.sourceLabel)
                        .put("filePath", i.filePath).put("createdAtMs", i.createdAtMs)
                )
            }
        })
        root.put("scheduledTasks", JSONArray().also { arr ->
            s.scheduledTasks.forEach { t ->
                arr.put(
                    JSONObject()
                        .put("id", t.id).put("title", t.title).put("prompt", t.prompt)
                        .put("intervalMinutes", t.intervalMinutes).put("enabled", t.enabled)
                        .put("lastRunAtMs", t.lastRunAtMs).put("lastSummary", t.lastSummary)
                        .put("createdAtMs", t.createdAtMs)
                )
            }
        })
        root.put("dotActivities", JSONArray().also { arr ->
            s.dotActivities.forEach { d ->
                arr.put(
                    JSONObject()
                        .put("id", d.id).put("taskId", d.taskId).put("title", d.title)
                        .put("summary", d.summary).put("status", d.status).put("timestampMs", d.timestampMs)
                )
            }
        })
        root.put("plugins", JSONArray().also { arr ->
            s.plugins.forEach { p ->
                arr.put(
                    JSONObject()
                        .put("id", p.id).put("handle", p.handle).put("name", p.name)
                        .put("description", p.description).put("category", p.category)
                        .put("systemPrompt", p.systemPrompt).put("defaultMode", p.defaultMode)
                        .put("enabled", p.enabled).put("isBuiltIn", p.isBuiltIn)
                        .put("webhookUrl", p.webhookUrl)
                )
            }
        })
        root.put(
            "chatOrg",
            JSONObject()
                .put("archivedIds", JSONArray().also { a -> s.chatOrg.archivedIds.forEach { a.put(it) } })
                .put("lockedIds", JSONArray().also { a -> s.chatOrg.lockedIds.forEach { a.put(it) } })
                .put("lockPinHash", s.chatOrg.lockPinHash)
        )
        return root
    }

    private fun deserializeSnapshot(root: JSONObject): MimoWorkspaceSnapshot {
        val memories = buildList {
            val arr = root.optJSONArray("memories") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    MemoryItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        fact = o.optString("fact"),
                        category = o.optString("category", "contexto"),
                        projectId = o.optString("projectId").takeIf { it.isNotBlank() && it != "null" },
                        source = o.optString("source", "auto"),
                        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val projects = buildList {
            val arr = root.optJSONArray("projects") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val filesMap = mutableMapOf<String, String>()
                o.optJSONObject("files")?.let { fObj ->
                    val keys = fObj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        filesMap[k] = fObj.optString(k)
                    }
                }
                val convs = buildList {
                    val ca = o.optJSONArray("conversationIds") ?: JSONArray()
                    for (j in 0 until ca.length()) add(ca.optString(j))
                }.filter { it.isNotBlank() }
                add(
                    MimoProject(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.optString("name", "Projeto"),
                        description = o.optString("description"),
                        emoji = o.optString("emoji", "📁"),
                        customInstructions = o.optString("customInstructions"),
                        projectOnlyMemory = o.optBoolean("projectOnlyMemory", false),
                        files = filesMap,
                        conversationIds = convs,
                        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val canvasItems = buildList {
            val arr = root.optJSONArray("canvasItems") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SpaceCanvasItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title", "Canvas"),
                        kind = o.optString("kind", "document"),
                        content = o.optString("content"),
                        language = o.optString("language", "markdown"),
                        conversationId = o.optString("conversationId").takeIf { it.isNotBlank() && it != "null" },
                        updatedAtMs = o.optLong("updatedAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val refs = buildList {
            val arr = root.optJSONArray("referenceImages") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SavedReferenceImage(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        handle = o.optString("handle"),
                        label = o.optString("label"),
                        filePath = o.optString("filePath"),
                        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val spaceImgs = buildList {
            val arr = root.optJSONArray("spaceImages") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    SpaceImageEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title"),
                        sourceLabel = o.optString("sourceLabel", "Mimo"),
                        filePath = o.optString("filePath"),
                        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val tasks = buildList {
            val arr = root.optJSONArray("scheduledTasks") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    MimoScheduledTask(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title"),
                        prompt = o.optString("prompt"),
                        intervalMinutes = o.optInt("intervalMinutes", 1440),
                        enabled = o.optBoolean("enabled", true),
                        lastRunAtMs = o.optLong("lastRunAtMs", 0L),
                        lastSummary = o.optString("lastSummary"),
                        createdAtMs = o.optLong("createdAtMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val dots = buildList {
            val arr = root.optJSONArray("dotActivities") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    DotActivityEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        taskId = o.optString("taskId"),
                        title = o.optString("title"),
                        summary = o.optString("summary"),
                        status = o.optString("status", "ok"),
                        timestampMs = o.optLong("timestampMs", System.currentTimeMillis())
                    )
                )
            }
        }
        val loadedPlugins = buildList {
            val arr = root.optJSONArray("plugins") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                add(
                    MimoPluginItem(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        handle = o.optString("handle"),
                        name = o.optString("name"),
                        description = o.optString("description"),
                        category = o.optString("category", "Personalizado"),
                        systemPrompt = o.optString("systemPrompt"),
                        defaultMode = o.optString("defaultMode", AssistantMode.GENERAL.firestoreValue),
                        enabled = o.optBoolean("enabled", true),
                        isBuiltIn = o.optBoolean("isBuiltIn", false),
                        webhookUrl = o.optString("webhookUrl")
                    )
                )
            }
        }
        val mergedPlugins = if (loadedPlugins.isEmpty()) {
            defaultBuiltInPlugins()
        } else {
            val existingIds = loadedPlugins.map { it.id }.toSet()
            loadedPlugins + defaultBuiltInPlugins().filterNot { it.id in existingIds }
        }
        val orgObj = root.optJSONObject("chatOrg")
        val archived = buildSet {
            val a = orgObj?.optJSONArray("archivedIds") ?: JSONArray()
            for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
        }
        val locked = buildSet {
            val a = orgObj?.optJSONArray("lockedIds") ?: JSONArray()
            for (i in 0 until a.length()) a.optString(i).takeIf { it.isNotBlank() }?.let { add(it) }
        }
        return MimoWorkspaceSnapshot(
            memories = memories,
            projects = projects,
            canvasItems = canvasItems,
            referenceImages = refs,
            spaceImages = spaceImgs,
            scheduledTasks = tasks,
            dotActivities = dots,
            plugins = mergedPlugins,
            chatOrg = ChatOrganizationMeta(
                archivedIds = archived,
                lockedIds = locked,
                lockPinHash = orgObj?.optString("lockPinHash").orEmpty()
            )
        )
    }
}
