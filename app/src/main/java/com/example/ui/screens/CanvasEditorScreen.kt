package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Preview
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.repository.SpaceCanvasItem
import com.example.ui.theme.GoogleSansCodeFontFamily
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary
import kotlinx.coroutines.launch

/**
 * Full-screen ChatGPT Canvas & Space/Sites collaborative editor:
 * - Live Editor for Markdown documents, Code files, Slides, and Interactive HTML/CSS/JS Sites
 * - Live sandboxed WebView Preview tab
 * - AI quick-edit actions ("Melhorar", "Resumir", "Corrigir bugs", "Virar Site HTML", custom prompt)
 * - Copy & Export to device storage via SAF
 */
@Composable
fun CanvasEditorScreen(
    item: SpaceCanvasItem,
    onSave: (SpaceCanvasItem) -> Unit,
    onAiTransform: suspend (currentContent: String, instruction: String) -> String,
    onExportFile: (fileName: String, content: String) -> Unit,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var title by remember(item.id) { mutableStateOf(item.title) }
    var content by remember(item.id) { mutableStateOf(item.content) }
    var kind by remember(item.id) { mutableStateOf(item.kind) }
    var showPreview by remember(item.id) {
        mutableStateOf(item.kind.equals("site", ignoreCase = true) || item.content.contains("<html", ignoreCase = true))
    }
    var customEditPrompt by remember { mutableStateOf("") }
    var isTransforming by remember { mutableStateOf(false) }
    var banner by remember { mutableStateOf<String?>(null) }

    BackHandler { onClose() }

    fun runAiEdit(instruction: String, nextKind: String = kind) {
        if (isTransforming) return
        isTransforming = true
        banner = null
        scope.launch {
            runCatching { onAiTransform(content, instruction) }
                .onSuccess { updated ->
                    if (updated.isNotBlank()) {
                        content = updated
                        kind = nextKind
                        onSave(item.copy(title = title.ifBlank { "Canvas" }, content = updated, kind = nextKind))
                        if (nextKind == "site") showPreview = true
                        banner = "Canvas atualizado pela IA."
                    }
                }
                .onFailure { err ->
                    banner = err.localizedMessage ?: "Falha ao editar com IA."
                }
            isTransforming = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0B0C0E))
            .statusBarsPadding()
            .imePadding()
            .testTag("canvas_editor_screen")
    ) {
        // Top Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF141519))
                .padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            IconButton(onClick = onClose, modifier = Modifier.testTag("canvas_close_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Fechar Canvas", tint = MimoTextPrimary)
            }
            BasicTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    color = MimoTextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                ),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp)
                    .testTag("canvas_title_input")
            )
            IconButton(
                onClick = { showPreview = !showPreview },
                modifier = Modifier.testTag("canvas_toggle_preview_button")
            ) {
                Icon(
                    imageVector = if (showPreview) Icons.Rounded.Code else Icons.Rounded.Preview,
                    contentDescription = if (showPreview) "Editar código" else "Visualizar ao vivo",
                    tint = Color(0xFF47E5B0)
                )
            }
            IconButton(
                onClick = {
                    clipboard.setText(AnnotatedString(content))
                    banner = "Conteúdo copiado."
                }
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copiar", tint = MimoTextSecondary)
            }
            IconButton(
                onClick = {
                    val ext = when {
                        kind == "site" || content.contains("<html", ignoreCase = true) -> "html"
                        item.language.equals("python", true) -> "py"
                        item.language.equals("kotlin", true) -> "kt"
                        item.language.equals("javascript", true) -> "js"
                        else -> "md"
                    }
                    val safeName = title.lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "mimo_canvas" }
                    onExportFile("$safeName.$ext", content)
                },
                modifier = Modifier.testTag("canvas_export_button")
            ) {
                Icon(Icons.Outlined.Download, contentDescription = "Baixar", tint = MimoTextSecondary)
            }
            IconButton(
                onClick = {
                    onSave(item.copy(title = title.ifBlank { "Canvas" }, content = content, kind = kind))
                    banner = "Salvo no Espaço."
                },
                modifier = Modifier.testTag("canvas_save_button")
            ) {
                Icon(Icons.Rounded.Save, contentDescription = "Salvar", tint = Color.White)
            }
        }

        // AI Quick-Edit Pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (isTransforming) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF47E5B0))
            }
            AssistChip(
                onClick = { runAiEdit("Melhore a clareza, estrutura e qualidade mantendo o idioma. Retorne apenas o conteúdo atualizado.") },
                label = { Text("Melhorar") },
                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(15.dp)) }
            )
            AssistChip(
                onClick = { runAiEdit("Resuma de forma executiva mantendo os pontos mais importantes. Retorne apenas o texto atualizado.") },
                label = { Text("Resumir") }
            )
            AssistChip(
                onClick = { runAiEdit("Revise cuidadosamente, corrija bugs, erros de sintaxe ou inconsistências e otimize. Retorne apenas o conteúdo corrigido.") },
                label = { Text("Corrigir bugs") }
            )
            AssistChip(
                onClick = {
                    runAiEdit(
                        "Transforme este conteúdo em uma página HTML/CSS/JS moderna, responsiva, interativa e completa em tema escuro. Retorne APENAS o código HTML completo começando com <!DOCTYPE html>.",
                        nextKind = "site"
                    )
                },
                label = { Text("Virar Site HTML") }
            )
        }

        if (banner != null) {
            Text(
                text = banner.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF47E5B0),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // Main Editor or Live WebView Preview
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
        ) {
            if (showPreview) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF111318),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("canvas_live_preview")
                ) {
                    CanvasHtmlWebView(htmlContent = wrapForCanvasPreview(content, kind))
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF12141A),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp)
                    ) {
                        BasicTextField(
                            value = content,
                            onValueChange = { content = it },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = if (kind == "code" || kind == "site") GoogleSansCodeFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                                color = MimoTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 21.sp
                            ),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("canvas_content_editor")
                        )
                    }
                }
            }
        }

        // Bottom Custom AI Edit Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            OutlinedTextField(
                value = customEditPrompt,
                onValueChange = { customEditPrompt = it },
                singleLine = true,
                placeholder = { Text("Pedir alteração no Canvas para o Mimo...", color = MimoTextMuted) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = MimoTextPrimary,
                    unfocusedTextColor = MimoTextPrimary,
                    focusedBorderColor = Color(0xFF47E5B0),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f)
                ),
                modifier = Modifier.weight(1f)
            )
            Surface(
                onClick = {
                    if (customEditPrompt.isNotBlank() && !isTransforming) {
                        val req = customEditPrompt.trim()
                        customEditPrompt = ""
                        runAiEdit("$req\nRetorne apenas o conteúdo final atualizado.")
                    }
                },
                shape = RoundedCornerShape(14.dp),
                color = Color.White
            ) {
                Text(
                    text = "Aplicar",
                    color = Color.Black,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                )
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CanvasHtmlWebView(
    htmlContent: String,
    modifier: Modifier = Modifier.fillMaxSize()
) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.parseColor("#111318"))
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    cacheMode = WebSettings.LOAD_NO_CACHE
                }
            }
        },
        update = { webView ->
            webView.loadDataWithBaseURL("https://mimo.local/", htmlContent, "text/html", "UTF-8", null)
        },
        modifier = modifier
    )
}

internal fun wrapForCanvasPreview(raw: String, kind: String): String {
    val trimmed = raw.trim()
    if (trimmed.contains("<html", ignoreCase = true) || trimmed.contains("<!doctype html", ignoreCase = true)) {
        return trimmed
    }
    if (kind.equals("site", ignoreCase = true) || (trimmed.startsWith("<") && trimmed.endsWith(">"))) {
        return """
            <!DOCTYPE html>
            <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <style>body{margin:0;padding:16px;background:#111318;color:#F2F4F8;font-family:-apple-system,Roboto,sans-serif;line-height:1.5;}</style>
            </head><body>$trimmed</body></html>
        """.trimIndent()
    }
    val escaped = trimmed
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\n", "<br/>")
    return """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <style>body{margin:0;padding:18px;background:#111318;color:#E9EDF5;font-family:-apple-system,Roboto,sans-serif;font-size:15px;line-height:1.65;}</style>
        </head><body>$escaped</body></html>
    """.trimIndent()
}
