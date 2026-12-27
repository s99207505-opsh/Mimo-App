package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cloud.SandboxExecutionResult
import com.example.data.model.ActiveChatTool
import com.example.data.model.Conversation
import com.example.data.repository.MimoPluginItem
import com.example.data.repository.MimoProject
import com.example.data.repository.MimoScheduledTask
import com.example.data.repository.MimoWorkspaceSnapshot
import com.example.data.repository.SpaceCanvasItem
import com.example.ui.components.IosToggleSwitch
import com.example.ui.theme.ErrorSoftRed
import com.example.ui.theme.GoogleSansCodeFontFamily
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HubBg = Color(0xFF0B0C0E)
private val HubCard = Color(0xFF17181D)
private val HubAccent = Color(0xFF47E5B0)

enum class MimoHubSection(val id: String, val label: String) {
    PROJECTS("projects", "Projetos"),
    SPACE("space", "Espaço & Sites"),
    CODEX("codex", "Codex Cloud"),
    DOT_TASKS("tasks", "Dot & Tarefas"),
    PLUGINS("plugins", "Plugins & @"),
    VAULT("vault", "Arquivados & Cofre")
}

@Composable
fun MimoHubScreen(
    snapshot: MimoWorkspaceSnapshot,
    conversations: List<Conversation>,
    activeProjectId: String?,
    initialSection: MimoHubSection = MimoHubSection.PROJECTS,
    onSelectProjectForChat: (MimoProject?) -> Unit,
    onUpsertProject: (MimoProject) -> Unit,
    onDeleteProject: (String) -> Unit,
    onOpenCanvasItem: (SpaceCanvasItem) -> Unit,
    onCreateBlankCanvas: (title: String, kind: String) -> Unit,
    onDeleteCanvasItem: (String) -> Unit,
    onPickReferencePhoto: (handle: String, label: String) -> Unit,
    onDeleteReferencePhoto: (String) -> Unit,
    onInsertMentionInChat: (String) -> Unit,
    onLaunchToolInChat: (ActiveChatTool) -> Unit,
    onOpenLiveCloudBrowser: () -> Unit,
    onRunCloudSandbox: suspend (provider: String, mode: String, language: String, code: String) -> SandboxExecutionResult,
    onUpsertTask: (MimoScheduledTask) -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onRunTaskNow: (MimoScheduledTask) -> Unit,
    onUpsertPlugin: (MimoPluginItem) -> Unit,
    onTogglePlugin: (String, Boolean) -> Unit,
    onDeletePlugin: (String) -> Unit,
    onOpenConversation: (Conversation) -> Unit,
    onToggleArchiveChat: (String) -> Unit,
    onToggleLockChat: (String) -> Unit,
    onSetLockPin: (String) -> Unit,
    onVerifyLockPin: (String) -> Boolean,
    hasLockPin: Boolean,
    onExportAllJson: () -> Unit,
    onClose: () -> Unit
) {
    var section by remember(initialSection) { mutableStateOf(initialSection) }
    BackHandler { onClose() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubBg)
            .statusBarsPadding()
            .testTag("mimo_hub_screen")
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("hub_close_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Voltar ao chat", tint = MimoTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Mimo Hub & Ferramentas",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
                    color = MimoTextPrimary
                )
                Text(
                    text = "Projetos · Espaço · Codex Cloud · Dot · Plugins",
                    style = MaterialTheme.typography.labelSmall,
                    color = MimoTextSecondary
                )
            }
            IconButton(onClick = onExportAllJson, modifier = Modifier.testTag("hub_export_json_button")) {
                Icon(Icons.Rounded.Download, contentDescription = "Exportar dados JSON", tint = MimoTextSecondary)
            }
        }

        // Quick-launch cloud actions strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            AssistChip(
                onClick = { onLaunchToolInChat(ActiveChatTool.DEEP_RESEARCH); onClose() },
                label = { Text("Pesquisa Profunda") },
                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, tint = HubAccent, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = { onLaunchToolInChat(ActiveChatTool.STUDY_MODE); onClose() },
                label = { Text("Estudar e Aprender") },
                leadingIcon = { Icon(Icons.Rounded.School, null, tint = HubAccent, modifier = Modifier.size(16.dp)) }
            )
            AssistChip(
                onClick = { onOpenLiveCloudBrowser() },
                label = { Text("Navegador Live View") },
                leadingIcon = { Icon(Icons.Rounded.Public, null, tint = HubAccent, modifier = Modifier.size(16.dp)) }
            )
        }

        // Section tabs
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp)
        ) {
            MimoHubSection.entries.forEach { tab ->
                FilterChip(
                    selected = section == tab,
                    onClick = { section = tab },
                    label = { Text(tab.label) },
                    modifier = Modifier.testTag("hub_tab_${tab.id}")
                )
            }
        }

        // Active section body
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (section) {
                MimoHubSection.PROJECTS -> ProjectsSection(
                    projects = snapshot.projects,
                    activeProjectId = activeProjectId,
                    onSelect = { proj -> onSelectProjectForChat(proj); onClose() },
                    onUpsert = onUpsertProject,
                    onDelete = onDeleteProject
                )

                MimoHubSection.SPACE -> SpaceSection(
                    snapshot = snapshot,
                    onOpenCanvas = onOpenCanvasItem,
                    onCreateCanvas = onCreateBlankCanvas,
                    onDeleteCanvas = onDeleteCanvasItem,
                    onPickReferencePhoto = onPickReferencePhoto,
                    onDeleteReferencePhoto = onDeleteReferencePhoto,
                    onInsertMention = { handle -> onInsertMentionInChat("@$handle "); onClose() }
                )

                MimoHubSection.CODEX -> CodexCloudSection(
                    onRunSandbox = onRunCloudSandbox
                )

                MimoHubSection.DOT_TASKS -> DotTasksSection(
                    snapshot = snapshot,
                    onUpsertTask = onUpsertTask,
                    onToggleTask = onToggleTask,
                    onDeleteTask = onDeleteTask,
                    onRunNow = onRunTaskNow
                )

                MimoHubSection.PLUGINS -> PluginsSection(
                    plugins = snapshot.plugins,
                    onUpsertPlugin = onUpsertPlugin,
                    onTogglePlugin = onTogglePlugin,
                    onDeletePlugin = onDeletePlugin,
                    onUsePlugin = { handle -> onInsertMentionInChat("@$handle "); onClose() }
                )

                MimoHubSection.VAULT -> VaultSection(
                    conversations = conversations,
                    archivedIds = snapshot.chatOrg.archivedIds,
                    lockedIds = snapshot.chatOrg.lockedIds,
                    hasLockPin = hasLockPin,
                    onSetLockPin = onSetLockPin,
                    onVerifyLockPin = onVerifyLockPin,
                    onOpenConversation = { conv -> onOpenConversation(conv); onClose() },
                    onToggleArchive = onToggleArchiveChat,
                    onToggleLock = onToggleLockChat,
                    onExportAllJson = onExportAllJson
                )
            }
        }
    }
}

@Composable
private fun ProjectsSection(
    projects: List<MimoProject>,
    activeProjectId: String?,
    onSelect: (MimoProject?) -> Unit,
    onUpsert: (MimoProject) -> Unit,
    onDelete: (String) -> Unit
) {
    var showCreate by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf("🚀") }
    var instructions by remember { mutableStateOf("") }
    var projectOnlyMemory by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Projetos persistentes", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Button(
            onClick = { showCreate = !showCreate },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.testTag("hub_new_project_button")
        ) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Novo")
        }
    }

    if (activeProjectId != null) {
        OutlinedButton(onClick = { onSelect(null) }, shape = RoundedCornerShape(14.dp)) {
            Text("Sair do projeto ativo (voltar ao chat geral)", color = MimoTextPrimary)
        }
    }

    if (showCreate) {
        Surface(shape = RoundedCornerShape(20.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Criar projeto", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emoji, onValueChange = { emoji = it.take(4) }, singleLine = true,
                        label = { Text("Ícone") }, modifier = Modifier.width(72.dp),
                        colors = hubTextFieldColors()
                    )
                    OutlinedTextField(
                        value = name, onValueChange = { name = it }, singleLine = true,
                        label = { Text("Nome do projeto") }, modifier = Modifier.weight(1f).testTag("project_name_input"),
                        colors = hubTextFieldColors()
                    )
                }
                OutlinedTextField(
                    value = instructions, onValueChange = { instructions = it }, minLines = 2,
                    label = { Text("Instruções personalizadas do projeto") }, modifier = Modifier.fillMaxWidth(),
                    colors = hubTextFieldColors()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Memória isolada somente neste projeto", color = MimoTextSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    IosToggleSwitch(checked = projectOnlyMemory, onCheckedChange = { projectOnlyMemory = it })
                }
                Button(
                    onClick = {
                        if (name.isNotBlank()) {
                            onUpsert(
                                MimoProject(
                                    name = name.trim(),
                                    emoji = emoji.ifBlank { "📁" },
                                    customInstructions = instructions.trim(),
                                    projectOnlyMemory = projectOnlyMemory
                                )
                            )
                            name = ""; instructions = ""; showCreate = false
                        }
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = HubAccent, contentColor = Color.Black),
                    modifier = Modifier.testTag("project_save_button")
                ) { Text("Salvar projeto", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    if (projects.isEmpty()) {
        HubEmptyCard("Agrupe chats, instruções e arquivos em Projetos — igual ao ChatGPT.")
    } else {
        projects.forEach { project ->
            val isActive = project.id == activeProjectId
            Surface(
                onClick = { onSelect(project) },
                shape = RoundedCornerShape(18.dp),
                color = if (isActive) HubAccent.copy(alpha = 0.14f) else HubCard,
                border = if (isActive) BorderStroke(1.dp, HubAccent) else null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    Text(project.emoji, fontSize = 24.sp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(project.name, color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "${project.conversationIds.size} chat(s) · ${project.files.size} arquivo(s)" +
                                if (project.projectOnlyMemory) " · Memória isolada" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MimoTextSecondary
                        )
                        if (project.customInstructions.isNotBlank()) {
                            Text(project.customInstructions, style = MaterialTheme.typography.bodySmall, color = MimoTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    IconButton(onClick = { onDelete(project.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir projeto", tint = MimoTextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpaceSection(
    snapshot: MimoWorkspaceSnapshot,
    onOpenCanvas: (SpaceCanvasItem) -> Unit,
    onCreateCanvas: (String, String) -> Unit,
    onDeleteCanvas: (String) -> Unit,
    onPickReferencePhoto: (String, String) -> Unit,
    onDeleteReferencePhoto: (String) -> Unit,
    onInsertMention: (String) -> Unit
) {
    var refHandle by remember { mutableStateOf("") }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Button(
            onClick = { onCreateCanvas("Novo Documento", "document") },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("hub_new_canvas_doc")
        ) { Text("+ Documento Canvas") }
        OutlinedButton(
            onClick = { onCreateCanvas("Novo Site Interativo", "site") },
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.weight(1f).testTag("hub_new_canvas_site")
        ) { Text("+ Site HTML", color = MimoTextPrimary) }
    }

    Text("Canvas & Sites (${snapshot.canvasItems.size})", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
    if (snapshot.canvasItems.isEmpty()) {
        HubEmptyCard("Seus documentos Canvas, relatórios de Pesquisa Profunda e Sites HTML interativos aparecerão aqui.")
    } else {
        snapshot.canvasItems.forEach { item ->
            Surface(
                onClick = { onOpenCanvas(item) },
                shape = RoundedCornerShape(18.dp),
                color = HubCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    Icon(Icons.Outlined.Folder, contentDescription = null, tint = HubAccent, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = MimoTextPrimary, fontWeight = FontWeight.Medium)
                        Text("${item.kind.uppercase()} · ${item.content.length} caracteres", style = MaterialTheme.typography.labelSmall, color = MimoTextSecondary)
                    }
                    IconButton(onClick = { onDeleteCanvas(item.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover", tint = MimoTextSecondary)
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text("Imagens de Referência (@nome)", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
    Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(12.dp)) {
            OutlinedTextField(
                value = refHandle,
                onValueChange = { refHandle = it },
                singleLine = true,
                placeholder = { Text("apelido (ex: logo, rosto)", color = MimoTextMuted) },
                colors = hubTextFieldColors(),
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val h = refHandle.trim().ifBlank { "ref${snapshot.referenceImages.size + 1}" }
                    refHandle = ""
                    onPickReferencePhoto(h, "@$h")
                },
                colors = ButtonDefaults.buttonColors(containerColor = HubAccent, contentColor = Color.Black),
                shape = RoundedCornerShape(12.dp)
            ) { Text("Escolher foto") }
        }
    }
    if (snapshot.referenceImages.isNotEmpty()) {
        snapshot.referenceImages.forEach { ref ->
            val bmp = remember(ref.filePath) { runCatching { BitmapFactory.decodeFile(ref.filePath) }.getOrNull() }
            Surface(
                onClick = { onInsertMention(ref.handle) },
                shape = RoundedCornerShape(16.dp),
                color = HubCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(10.dp)) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(), contentDescription = ref.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text("@${ref.handle}", color = HubAccent, fontWeight = FontWeight.SemiBold)
                        Text("Toque para mencionar no chat", style = MaterialTheme.typography.labelSmall, color = MimoTextSecondary)
                    }
                    IconButton(onClick = { onDeleteReferencePhoto(ref.id) }) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir", tint = MimoTextSecondary)
                    }
                }
            }
        }
    }

    if (snapshot.spaceImages.isNotEmpty()) {
        Spacer(modifier = Modifier.height(6.dp))
        Text("Biblioteca de Imagens, Gráficos e Screenshots (${snapshot.spaceImages.size})", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
        ) {
            snapshot.spaceImages.take(15).forEach { entry ->
                val bmp = remember(entry.filePath) {
                    if (File(entry.filePath).exists()) runCatching { BitmapFactory.decodeFile(entry.filePath) }.getOrNull() else null
                }
                if (bmp != null) {
                    Surface(shape = RoundedCornerShape(16.dp), color = HubCard, modifier = Modifier.width(160.dp)) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Image(
                                bitmap = bmp.asImageBitmap(), contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(entry.title, color = MimoTextPrimary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(entry.sourceLabel, color = MimoTextMuted, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodexCloudSection(
    onRunSandbox: suspend (provider: String, mode: String, language: String, code: String) -> SandboxExecutionResult
) {
    val scope = rememberCoroutineScope()
    var provider by remember { mutableStateOf("e2b") } // "e2b" or "daytona"
    var mode by remember { mutableStateOf("code") } // "code" or "shell"
    var language by remember { mutableStateOf("python") }
    var code by remember { mutableStateOf("import platform, math\nprint('Mimo Cloud Sandbox ativo!', platform.platform())\nprint('Pi^2 =', round(math.pi ** 2, 6))") }
    var running by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf<SandboxExecutionResult?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Text("Codex Cloud & Code Interpreter", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
    Text(
        "Execute Python, JS, Bash e comandos Linux em tempo real nas suas microVMs E2B ou Workspaces Daytona.",
        style = MaterialTheme.typography.bodySmall,
        color = MimoTextSecondary
    )

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = provider == "e2b", onClick = { provider = "e2b"; mode = "code" }, label = { Text("E2B Firecracker") })
        FilterChip(selected = provider == "daytona", onClick = { provider = "daytona" }, label = { Text("Daytona Cloud") })
        if (provider == "daytona") {
            FilterChip(selected = mode == "shell", onClick = { mode = if (mode == "shell") "code" else "shell" }, label = { Text(if (mode == "shell") "Shell Linux" else "Código") })
        }
    }

    if (mode != "shell") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("python", "javascript", "bash").forEach { lang ->
                FilterChip(selected = language == lang, onClick = { language = lang }, label = { Text(lang) })
            }
        }
    }

    OutlinedTextField(
        value = code,
        onValueChange = { code = it },
        minLines = 5,
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = GoogleSansCodeFontFamily, color = MimoTextPrimary),
        label = { Text(if (mode == "shell") "Comando Linux" else "Código ($language)") },
        colors = hubTextFieldColors(),
        modifier = Modifier.fillMaxWidth().testTag("codex_code_input")
    )

    Button(
        onClick = {
            if (running || code.isBlank()) return@Button
            running = true
            errorMsg = null
            scope.launch {
                runCatching { onRunSandbox(provider, mode, language, code) }
                    .onSuccess { lastResult = it }
                    .onFailure { errorMsg = it.localizedMessage ?: "Falha na execução em nuvem." }
                running = false
            }
        },
        enabled = !running && code.isNotBlank(),
        colors = ButtonDefaults.buttonColors(containerColor = HubAccent, contentColor = Color.Black),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().testTag("codex_run_button")
    ) {
        if (running) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.Black)
        } else {
            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (running) "Executando na nuvem..." else "Executar agora", fontWeight = FontWeight.SemiBold)
    }

    if (errorMsg != null) {
        Surface(shape = RoundedCornerShape(14.dp), color = ErrorSoftRed.copy(alpha = 0.14f), modifier = Modifier.fillMaxWidth()) {
            Text(errorMsg.orEmpty(), color = ErrorSoftRed, modifier = Modifier.padding(12.dp))
        }
    }

    lastResult?.let { res ->
        Surface(shape = RoundedCornerShape(18.dp), color = Color(0xFF111319), border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Terminal, null, tint = HubAccent, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${res.provider} · ${res.sandboxId.take(12)}", color = HubAccent, style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = res.toToolSummary(),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = GoogleSansCodeFontFamily),
                    color = MimoTextPrimary
                )
                res.charts.forEach { chart ->
                    Image(
                        bitmap = chart.bitmap.asImageBitmap(),
                        contentDescription = chart.title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    )
                }
            }
        }
    }
}

@Composable
private fun DotTasksSection(
    snapshot: MimoWorkspaceSnapshot,
    onUpsertTask: (MimoScheduledTask) -> Unit,
    onToggleTask: (String, Boolean) -> Unit,
    onDeleteTask: (String) -> Unit,
    onRunNow: (MimoScheduledTask) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var intervalMin by remember { mutableStateOf(1440) }
    val df = remember { SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")) }

    Text("Agendar nova tarefa (Mimo Dot)", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
    Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = title, onValueChange = { title = it }, singleLine = true,
                label = { Text("Título (ex: Resumo de notícias IA)") },
                colors = hubTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("task_title_input")
            )
            OutlinedTextField(
                value = prompt, onValueChange = { prompt = it }, minLines = 2,
                label = { Text("O que o Mimo deve pesquisar ou fazer?") },
                colors = hubTextFieldColors(), modifier = Modifier.fillMaxWidth().testTag("task_prompt_input")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to "Uma vez", 60 to "1h", 1440 to "Diário", 10080 to "Semanal").forEach { (mins, label) ->
                    FilterChip(selected = intervalMin == mins, onClick = { intervalMin = mins }, label = { Text(label) })
                }
            }
            Button(
                onClick = {
                    if (title.isNotBlank() && prompt.isNotBlank()) {
                        onUpsertTask(MimoScheduledTask(title = title.trim(), prompt = prompt.trim(), intervalMinutes = intervalMin))
                        title = ""; prompt = ""
                    }
                },
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                modifier = Modifier.testTag("task_create_button")
            ) { Text("Agendar tarefa", fontWeight = FontWeight.SemiBold) }
        }
    }

    Text("Tarefas agendadas (${snapshot.scheduledTasks.size})", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
    if (snapshot.scheduledTasks.isEmpty()) {
        HubEmptyCard("Agende rotinas diárias, monitoramentos web ou lembretes automáticos via WorkManager.")
    } else {
        snapshot.scheduledTasks.forEach { task ->
            Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Schedule, null, tint = HubAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(task.title, color = MimoTextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        IosToggleSwitch(checked = task.enabled, onCheckedChange = { onToggleTask(task.id, it) })
                    }
                    Text(task.prompt, style = MaterialTheme.typography.bodySmall, color = MimoTextSecondary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onRunNow(task) }) { Text("Executar agora", color = HubAccent) }
                        Spacer(modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteTask(task.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Excluir tarefa", tint = MimoTextSecondary)
                        }
                    }
                }
            }
        }
    }

    if (snapshot.dotActivities.isNotEmpty()) {
        Text("Mimo Dot · Feed de Atividades", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
        snapshot.dotActivities.take(10).forEach { act ->
            Surface(shape = RoundedCornerShape(16.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(act.title, color = HubAccent, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(df.format(Date(act.timestampMs)), style = MaterialTheme.typography.labelSmall, color = MimoTextMuted)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(act.summary, style = MaterialTheme.typography.bodySmall, color = MimoTextPrimary, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PluginsSection(
    plugins: List<MimoPluginItem>,
    onUpsertPlugin: (MimoPluginItem) -> Unit,
    onTogglePlugin: (String, Boolean) -> Unit,
    onDeletePlugin: (String) -> Unit,
    onUsePlugin: (String) -> Unit
) {
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Plugins, Apps e Assistentes (@)", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        Button(
            onClick = { creating = !creating },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
            shape = RoundedCornerShape(14.dp)
        ) { Text("+ Criar @") }
    }

    if (creating) {
        Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("Nome do Assistente / Skill") }, colors = hubTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = handle, onValueChange = { handle = it }, singleLine = true, label = { Text("Menção @handle (ex: designer)") }, colors = hubTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, singleLine = true, label = { Text("Descrição curta") }, colors = hubTextFieldColors(), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = prompt, onValueChange = { prompt = it }, minLines = 2, label = { Text("Instruções do sistema") }, colors = hubTextFieldColors(), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        if (name.isNotBlank() && prompt.isNotBlank()) {
                            onUpsertPlugin(
                                MimoPluginItem(
                                    handle = handle.ifBlank { name },
                                    name = name.trim(),
                                    description = description.ifBlank { "Assistente personalizado" },
                                    category = "Personalizado",
                                    systemPrompt = prompt.trim(),
                                    isBuiltIn = false
                                )
                            )
                            name = ""; handle = ""; description = ""; prompt = ""; creating = false
                        }
                    },
                    enabled = name.isNotBlank() && prompt.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = HubAccent, contentColor = Color.Black)
                ) { Text("Salvar Assistente", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    plugins.forEach { plugin ->
        Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Extension, null, tint = HubAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${plugin.name} (@${plugin.handle})", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(plugin.category, style = MaterialTheme.typography.labelSmall, color = MimoTextMuted)
                    }
                    IosToggleSwitch(checked = plugin.enabled, onCheckedChange = { onTogglePlugin(plugin.id, it) })
                }
                Text(plugin.description, style = MaterialTheme.typography.bodySmall, color = MimoTextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onUsePlugin(plugin.handle) }) { Text("Usar @${plugin.handle} no chat", color = HubAccent) }
                    Spacer(modifier = Modifier.weight(1f))
                    if (!plugin.isBuiltIn) {
                        IconButton(onClick = { onDeletePlugin(plugin.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remover", tint = MimoTextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultSection(
    conversations: List<Conversation>,
    archivedIds: Set<String>,
    lockedIds: Set<String>,
    hasLockPin: Boolean,
    onSetLockPin: (String) -> Unit,
    onVerifyLockPin: (String) -> Boolean,
    onOpenConversation: (Conversation) -> Unit,
    onToggleArchive: (String) -> Unit,
    onToggleLock: (String) -> Unit,
    onExportAllJson: () -> Unit
) {
    var unlocked by remember { mutableStateOf(!hasLockPin) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var showPinDialog by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }

    val archivedChats = remember(conversations, archivedIds) { conversations.filter { it.id in archivedIds } }
    val lockedChats = remember(conversations, lockedIds) { conversations.filter { it.id in lockedIds } }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Definir PIN do Cofre") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it.take(8) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    label = { Text("Novo PIN (deixe vazio para remover)") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSetLockPin(newPin)
                    unlocked = newPin.isBlank()
                    newPin = ""
                    showPinDialog = false
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancelar") } }
        )
    }

    OutlinedButton(onClick = onExportAllJson, shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Download, null, tint = HubAccent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text("Exportar todos os dados (Backup JSON)", color = MimoTextPrimary)
    }

    Text("Chats Arquivados (${archivedChats.size})", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold)
    if (archivedChats.isEmpty()) {
        HubEmptyCard("Nenhum chat arquivado. Segure um chat no Histórico para arquivar.")
    } else {
        archivedChats.forEach { conv ->
            Surface(onClick = { onOpenConversation(conv) }, shape = RoundedCornerShape(16.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                    Icon(Icons.Outlined.Archive, null, tint = MimoTextSecondary, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(conv.title.ifBlank { "Conversa" }, color = MimoTextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { onToggleArchive(conv.id) }) { Text("Desarquivar", color = HubAccent) }
                }
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("Chats Bloqueados (${lockedChats.size})", color = MimoTextPrimary, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        TextButton(onClick = { showPinDialog = true }) { Text(if (hasLockPin) "Alterar PIN" else "Definir PIN", color = HubAccent) }
    }

    if (!unlocked && hasLockPin) {
        Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Digite o PIN para ver conversas bloqueadas", color = MimoTextPrimary)
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it; pinError = false },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    isError = pinError,
                    colors = hubTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (onVerifyLockPin(pinInput)) {
                            unlocked = true
                            pinInput = ""
                        } else pinError = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) { Text("Desbloquear") }
            }
        }
    } else if (lockedChats.isEmpty()) {
        HubEmptyCard("Nenhum chat bloqueado. Segure um chat no Histórico para trancar no cofre.")
    } else {
        lockedChats.forEach { conv ->
            Surface(onClick = { onOpenConversation(conv) }, shape = RoundedCornerShape(16.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                    Icon(Icons.Outlined.Lock, null, tint = HubAccent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(conv.title.ifBlank { "Conversa" }, color = MimoTextPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = { onToggleLock(conv.id) }) { Text("Destrancar", color = HubAccent) }
                }
            }
        }
    }
}

@Composable
private fun HubEmptyCard(text: String) {
    Surface(shape = RoundedCornerShape(18.dp), color = HubCard, modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MimoTextSecondary, modifier = Modifier.padding(16.dp))
    }
}

@Composable
private fun hubTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MimoTextPrimary,
    unfocusedTextColor = MimoTextPrimary,
    focusedBorderColor = HubAccent,
    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
    focusedLabelColor = HubAccent,
    unfocusedLabelColor = MimoTextMuted
)
