package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.ForkRight
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ReferencePhoto
import com.example.ui.theme.CodeHeaderDark
import com.example.ui.theme.CodeSurfaceDark
import com.example.ui.theme.CodeTextLight
import com.example.ui.theme.GoogleSansCodeFontFamily
import com.example.ui.theme.LocalMimoPalette
import com.example.ui.theme.MimoAccentCyan
import kotlinx.coroutines.delay
import java.net.URI

private sealed interface MarkdownBlock {
    data class TextBlock(val lines: List<String>) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class WidgetBlock(val html: String) : MarkdownBlock
    data class TableBlock(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class PhotoBlock(val photo: ReferencePhoto) : MarkdownBlock
}

private val PHOTO_REF_TAG_REGEX = Regex("^\\[FOTO_REF:\\s*([^\\]]+)]$", RegexOption.IGNORE_CASE)
private val MARKDOWN_IMAGE_LINE_REGEX = Regex("^!\\[([^\\]]*)]\\((https?://[^)\\s]+)\\)$", RegexOption.IGNORE_CASE)
private val ANY_EMBEDDED_PHOTO_REGEX = Regex("\\[FOTO_REF:\\s*[^\\]]+]|!\\[[^\\]]*]\\(https?://[^)\\s]+\\)", RegexOption.IGNORE_CASE)

internal fun hasEmbeddedReferencePhoto(raw: String): Boolean =
    ANY_EMBEDDED_PHOTO_REGEX.containsMatchIn(raw)

private fun parseReferencePhotoLine(trimmed: String): ReferencePhoto? {
    PHOTO_REF_TAG_REGEX.matchEntire(trimmed)?.let { match ->
        val parts = match.groupValues[1].split("|").map { it.trim() }
        val imageUrl = parts.getOrNull(0).orEmpty()
        if (!imageUrl.startsWith("https://", ignoreCase = true) && !imageUrl.startsWith("http://", ignoreCase = true)) {
            return null
        }
        val caption = parts.getOrNull(1).orEmpty()
        val sourceName = parts.getOrNull(2).orEmpty().ifBlank {
            runCatching { URI(imageUrl).host.orEmpty().removePrefix("www.") }.getOrDefault("")
        }
        val sourceUrl = parts.getOrNull(3).orEmpty().ifBlank { imageUrl }
        return ReferencePhoto(
            imageUrl = imageUrl,
            caption = caption,
            sourceName = sourceName,
            sourceUrl = sourceUrl
        )
    }

    MARKDOWN_IMAGE_LINE_REGEX.matchEntire(trimmed)?.let { match ->
        val caption = match.groupValues[1].trim()
        val imageUrl = match.groupValues[2].trim()
        val domain = runCatching {
            URI(imageUrl).host.orEmpty().removePrefix("www.").substringBefore(".")
                .replaceFirstChar { it.uppercaseChar() }
        }.getOrDefault("Web")
        return ReferencePhoto(
            imageUrl = imageUrl,
            caption = caption,
            sourceName = domain.ifBlank { "Web" },
            sourceUrl = imageUrl
        )
    }

    return null
}

private val ORDERED_LIST_REGEX = Regex("^(\\s*)(\\d+)\\.\\s+(.*)$")
private val HORIZONTAL_RULE_REGEX = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val TABLE_SEPARATOR_REGEX = Regex("^\\s*\\|?[\\s:]*-{3,}[\\s:]*(?:\\|[\\s:]*-{3,}[\\s:]*)*\\|?\\s*$")
private val BARE_URL_REGEX = Regex("(https?://[^\\s<>()\\[\\]\"']+|www\\.[^\\s<>()\\[\\]\"']+)")
private val MARKDOWN_LINK_DETECT_REGEX = Regex("\\[[^\\]]+]\\((https?://[^)]+|www\\.[^)]+)\\)|https?://\\S+|www\\.\\S+")

private fun parseTableRow(line: String): List<String> {
    return line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }
}

private fun parseMarkdownBlocks(raw: String): List<MarkdownBlock> {
    val result = mutableListOf<MarkdownBlock>()
    val lines = raw.lines()
    val textBuffer = mutableListOf<String>()
    var inCode = false
    var codeLang = ""
    val codeBuffer = mutableListOf<String>()

    fun flushText() {
        if (textBuffer.isNotEmpty()) {
            result.add(MarkdownBlock.TextBlock(textBuffer.toList()))
            textBuffer.clear()
        }
    }

    fun emitCode(lang: String, content: String) {
        val cleanLang = lang.trim().lowercase()
        if (cleanLang == "mimo-widget" || cleanLang == "widget") {
            result.add(MarkdownBlock.WidgetBlock(content))
        } else {
            result.add(MarkdownBlock.CodeBlock(lang, content))
        }
    }

    var idx = 0
    while (idx < lines.size) {
        val line = lines[idx]
        val trimmed = line.trimStart()
        if (trimmed.startsWith("```")) {
            if (!inCode) {
                flushText()
                inCode = true
                codeLang = trimmed.removePrefix("```").trim()
                codeBuffer.clear()
            } else {
                emitCode(codeLang, codeBuffer.joinToString("\n"))
                inCode = false
                codeLang = ""
                codeBuffer.clear()
            }
            idx++
            continue
        }

        if (inCode) {
            codeBuffer.add(line)
            idx++
            continue
        }

        // Detect inline reference photo tag ([FOTO_REF: ...]) or Markdown image (![caption](url))
        val parsedPhoto = parseReferencePhotoLine(trimmed)
        if (parsedPhoto != null) {
            flushText()
            result.add(MarkdownBlock.PhotoBlock(parsedPhoto))
            idx++
            continue
        }
        if (trimmed.startsWith("[FOTO_REF", ignoreCase = true) && !trimmed.contains("]")) {
            idx++
            continue
        }

        // Detect Markdown table: header row containing '|' followed by separator row
        if (line.contains("|") && idx + 1 < lines.size && TABLE_SEPARATOR_REGEX.matches(lines[idx + 1])) {
            flushText()
            val headers = parseTableRow(line)
            val rows = mutableListOf<List<String>>()
            idx += 2
            while (idx < lines.size && lines[idx].contains("|") && lines[idx].isNotBlank()) {
                rows.add(parseTableRow(lines[idx]))
                idx++
            }
            result.add(MarkdownBlock.TableBlock(headers, rows))
            continue
        }

        textBuffer.add(line)
        idx++
    }

    if (inCode && codeBuffer.isNotEmpty()) {
        emitCode(codeLang, codeBuffer.joinToString("\n"))
    } else {
        flushText()
    }
    return result
}

/**
 * Creates a smooth horizontal gradient brush that is ~80% crisp white with a ~20% traveling
 * soft colorful impulse (mint-cyan-sky-violet) across links.
 */
internal fun createLinkPulseBrush(phase: Float): Brush {
    val pulseStart = (phase * 1.4f - 0.25f).coerceIn(0f, 0.80f)
    val pulseMid = (pulseStart + 0.10f).coerceIn(0.05f, 0.92f)
    val pulseEnd = (pulseStart + 0.20f).coerceIn(0.10f, 1.0f)

    return Brush.linearGradient(
        colorStops = arrayOf(
            0.0f to Color(0xFFF6F7FA),
            pulseStart to Color(0xFFF6F7FA),
            pulseMid to Color(0xFF47E5B0),
            ((pulseMid + pulseEnd) / 2f).coerceIn(pulseMid, 1f) to Color(0xFF72B4FF),
            pulseEnd to Color(0xFFF6F7FA),
            1.0f to Color(0xFFF6F7FA)
        ),
        start = Offset(0f, 0f),
        end = Offset(420f, 0f)
    )
}

private fun normalizeUrl(rawUrl: String): String {
    val trimmed = rawUrl.trim().trimEnd('.', ',', ';', ')', ']', '!', '?')
    return if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
}

private fun AnnotatedString.Builder.appendFormattedInline(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkBrush: Brush
) {
    val linkSpanStyle = SpanStyle(
        brush = linkBrush,
        fontWeight = FontWeight.Medium,
        textDecoration = TextDecoration.Underline
    )
    val textLinkStyles = TextLinkStyles(style = linkSpanStyle)

    var i = 0
    val n = text.length
    while (i < n) {
        when {
            // Markdown link: [label](url)
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket > i + 1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = text.substring(i + 1, closeBracket)
                        val url = normalizeUrl(text.substring(closeBracket + 2, closeParen))
                        withLink(LinkAnnotation.Url(url = url, styles = textLinkStyles)) {
                            append(label)
                        }
                        i = closeParen + 1
                        continue
                    }
                }
                append(text[i])
                i++
            }

            // Bare URL: https://... or http://... or www....
            text.startsWith("https://", i) || text.startsWith("http://", i) || text.startsWith("www.", i) -> {
                val match = BARE_URL_REGEX.matchAt(text, i)
                if (match != null) {
                    val rawMatch = match.value
                    val cleanDisplay = rawMatch.trimEnd('.', ',', ';', ')', ']', '!', '?')
                    val url = normalizeUrl(cleanDisplay)
                    withLink(LinkAnnotation.Url(url = url, styles = textLinkStyles)) {
                        append(cleanDisplay)
                    }
                    i += cleanDisplay.length
                } else {
                    append(text[i])
                    i++
                }
            }

            // Bold + Italic: ***text*** or ___text___
            text.startsWith("***", i) || text.startsWith("___", i) -> {
                val marker = text.substring(i, i + 3)
                val end = text.indexOf(marker, i + 3)
                if (end > i + 3) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic)) {
                        appendFormattedInline(text.substring(i + 3, end), inlineCodeBg, inlineCodeColor, linkBrush)
                    }
                    i = end + 3
                } else {
                    append(text[i])
                    i++
                }
            }

            // Bold: **text** or __text__
            text.startsWith("**", i) || text.startsWith("__", i) -> {
                val marker = text.substring(i, i + 2)
                val end = text.indexOf(marker, i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendFormattedInline(text.substring(i + 2, end), inlineCodeBg, inlineCodeColor, linkBrush)
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            // Strikethrough: ~~text~~
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendFormattedInline(text.substring(i + 2, end), inlineCodeBg, inlineCodeColor, linkBrush)
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }

            // Inline code: `code`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = GoogleSansCodeFontFamily,
                            fontSize = 13.5.sp,
                            background = inlineCodeBg,
                            color = inlineCodeColor
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            // Italic: *text*
            text[i] == '*' && (i + 1 < n && text[i + 1] != ' ') -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1 && text[end - 1] != ' ') {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendFormattedInline(text.substring(i + 1, end), inlineCodeBg, inlineCodeColor, linkBrush)
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            // Italic: _text_ (avoiding snake_case identifiers)
            text[i] == '_' && (i == 0 || !text[i - 1].isLetterOrDigit()) && (i + 1 < n && text[i + 1] != ' ') -> {
                val end = text.indexOf('_', i + 1)
                if (end > i + 1 && text[end - 1] != ' ' && (end + 1 == n || !text[end + 1].isLetterOrDigit())) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendFormattedInline(text.substring(i + 1, end), inlineCodeBg, inlineCodeColor, linkBrush)
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }

            else -> {
                append(text[i])
                i++
            }
        }
    }
}

internal fun buildInlineMarkdown(
    text: String,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkBrush: Brush
): AnnotatedString = buildAnnotatedString {
    appendFormattedInline(
        text = text,
        inlineCodeBg = inlineCodeBg,
        inlineCodeColor = inlineCodeColor,
        linkBrush = linkBrush
    )
}

@Composable
fun MarkdownAssistantContent(
    text: String,
    isStreaming: Boolean = false,
    isSpeakingThis: Boolean = false,
    showRegenerate: Boolean = false,
    onToggleSpeak: (() -> Unit)? = null,
    onRegenerate: (() -> Unit)? = null,
    onDownloadCode: ((fileName: String, code: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    onOpenInCanvas: (() -> Unit)? = null,
    onBranchChat: (() -> Unit)? = null
) {
    val palette = LocalMimoPalette.current
    val clipboardManager = LocalClipboardManager.current
    var copiedMessage by remember { mutableStateOf(false) }

    LaunchedEffect(copiedMessage) {
        if (copiedMessage) {
            delay(1800)
            copiedMessage = false
        }
    }

    val blocks = remember(text) { parseMarkdownBlocks(text) }
    val containsLink = remember(text) { MARKDOWN_LINK_DETECT_REGEX.containsMatchIn(text) }
    val inlineCodeBg = Color(0xFF1A2233)
    val inlineCodeColor = Color(0xFF8BE5DE)

    // Smooth 80% white / 20% soft colorful pulse brush activated only when links exist
    val linkPulseBrush: Brush = if (containsLink) {
        val infiniteTransition = rememberInfiniteTransition(label = "mimo_link_color_pulse")
        val phase by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2800, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "link_pulse_phase"
        )
        createLinkPulseBrush(phase)
    } else {
        remember { createLinkPulseBrush(0.35f) }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SelectionContainer {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                blocks.forEach { block ->
                    when (block) {
                        is MarkdownBlock.CodeBlock -> {
                            CodeBlockCard(
                                language = block.language,
                                code = block.code,
                                onDownloadCode = onDownloadCode
                            )
                        }

                        is MarkdownBlock.WidgetBlock -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = Color(0xFF111318),
                                border = BorderStroke(1.dp, Color(0xFF47E5B0).copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("intelligent_ui_widget_card")
                            ) {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(Color(0xFF181B22))
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "Intelligent UI · Widget Interativo",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = Color(0xFF47E5B0),
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (onOpenInCanvas != null) {
                                            Text(
                                                text = "Abrir no Canvas",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(onClick = onOpenInCanvas)
                                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    com.example.ui.screens.CanvasHtmlWebView(
                                        htmlContent = com.example.ui.screens.wrapForCanvasPreview(block.html, "site"),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(260.dp)
                                    )
                                }
                            }
                        }

                        is MarkdownBlock.TableBlock -> {
                            MarkdownTableCard(
                                headers = block.headers,
                                rows = block.rows,
                                inlineCodeBg = inlineCodeBg,
                                inlineCodeColor = inlineCodeColor,
                                linkBrush = linkPulseBrush
                            )
                        }

                        is MarkdownBlock.PhotoBlock -> {
                            ChatPhotoWithSource(
                                imageUrl = block.photo.imageUrl,
                                caption = block.photo.caption,
                                sourceName = block.photo.sourceName,
                                sourceUrl = block.photo.sourceUrl
                            )
                        }

                        is MarkdownBlock.TextBlock -> {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                block.lines.forEach { rawLine ->
                                    val line = rawLine.trimEnd()
                                    val trimmedStart = line.trimStart()
                                    val orderedMatch = ORDERED_LIST_REGEX.matchEntire(line)
                                    when {
                                        line.isBlank() -> Spacer(modifier = Modifier.height(2.dp))

                                        HORIZONTAL_RULE_REGEX.matches(line) -> {
                                            HorizontalDivider(
                                                color = Color.White.copy(alpha = 0.12f),
                                                thickness = 1.dp,
                                                modifier = Modifier.padding(vertical = 6.dp)
                                            )
                                        }

                                        trimmedStart.startsWith("#### ") -> {
                                            Text(
                                                text = buildInlineMarkdown(
                                                    trimmedStart.removePrefix("#### "),
                                                    inlineCodeBg,
                                                    inlineCodeColor,
                                                    linkPulseBrush
                                                ),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 15.5.sp
                                                ),
                                                color = palette.primaryText,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }

                                        trimmedStart.startsWith("### ") -> {
                                            Text(
                                                text = buildInlineMarkdown(
                                                    trimmedStart.removePrefix("### "),
                                                    inlineCodeBg,
                                                    inlineCodeColor,
                                                    linkPulseBrush
                                                ),
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = palette.primaryText,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }

                                        trimmedStart.startsWith("## ") -> {
                                            Text(
                                                text = buildInlineMarkdown(
                                                    trimmedStart.removePrefix("## "),
                                                    inlineCodeBg,
                                                    inlineCodeColor,
                                                    linkPulseBrush
                                                ),
                                                style = MaterialTheme.typography.titleLarge.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = palette.primaryText,
                                                modifier = Modifier.padding(top = 6.dp)
                                            )
                                        }

                                        trimmedStart.startsWith("# ") -> {
                                            Text(
                                                text = buildInlineMarkdown(
                                                    trimmedStart.removePrefix("# "),
                                                    inlineCodeBg,
                                                    inlineCodeColor,
                                                    linkPulseBrush
                                                ),
                                                style = MaterialTheme.typography.headlineMedium.copy(
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = palette.primaryText,
                                                modifier = Modifier.padding(top = 6.dp)
                                            )
                                        }

                                        trimmedStart.startsWith("> ") -> {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min)
                                                    .padding(vertical = 2.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .width(3.dp)
                                                        .fillMaxHeight()
                                                        .background(
                                                            MimoAccentCyan.copy(alpha = 0.78f),
                                                            RoundedCornerShape(2.dp)
                                                        )
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(
                                                    text = buildInlineMarkdown(
                                                        trimmedStart.removePrefix("> "),
                                                        inlineCodeBg,
                                                        inlineCodeColor,
                                                        linkPulseBrush
                                                    ),
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontStyle = FontStyle.Italic
                                                    ),
                                                    color = palette.secondaryText
                                                )
                                            }
                                        }

                                        orderedMatch != null -> {
                                            val indentSpaces = orderedMatch.groupValues[1].length
                                            val numLabel = orderedMatch.groupValues[2]
                                            val content = orderedMatch.groupValues[3]
                                            val startPad = (4 + (indentSpaces / 2) * 14).coerceAtMost(36).dp
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = startPad)
                                            ) {
                                                Text(
                                                    text = "$numLabel.",
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontWeight = FontWeight.SemiBold
                                                    ),
                                                    color = palette.secondaryText,
                                                    modifier = Modifier.padding(end = 8.dp)
                                                )
                                                Text(
                                                    text = buildInlineMarkdown(
                                                        content,
                                                        inlineCodeBg,
                                                        inlineCodeColor,
                                                        linkPulseBrush
                                                    ),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = palette.primaryText,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }

                                        trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ") || trimmedStart.startsWith("• ") -> {
                                            val indentSpaces = line.length - trimmedStart.length
                                            val startPad = (4 + (indentSpaces / 2) * 14).coerceAtMost(36).dp
                                            val bulletContent = trimmedStart.drop(2)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = startPad)
                                            ) {
                                                Text(
                                                    text = "•",
                                                    style = MaterialTheme.typography.bodyLarge.copy(
                                                        fontWeight = FontWeight.Bold
                                                    ),
                                                    color = MimoAccentCyan,
                                                    modifier = Modifier.padding(end = 10.dp)
                                                )
                                                Text(
                                                    text = buildInlineMarkdown(
                                                        bulletContent,
                                                        inlineCodeBg,
                                                        inlineCodeColor,
                                                        linkPulseBrush
                                                    ),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = palette.primaryText,
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }

                                        else -> {
                                            Text(
                                                text = buildInlineMarkdown(
                                                    line,
                                                    inlineCodeBg,
                                                    inlineCodeColor,
                                                    linkPulseBrush
                                                ),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = palette.primaryText
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (!isStreaming) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 8.dp)
            ) {
                MessageActionPillIcon(
                    icon = if (copiedMessage) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_message),
                    isActive = copiedMessage,
                    testTag = "copy_message_button",
                    onClick = {
                        clipboardManager.setText(AnnotatedString(text))
                        copiedMessage = true
                    }
                )

                if (onToggleSpeak != null) {
                    MessageActionPillIcon(
                        icon = if (isSpeakingThis) Icons.Rounded.Stop else Icons.AutoMirrored.Outlined.VolumeUp,
                        contentDescription = stringResource(R.string.cd_speak_message),
                        isActive = isSpeakingThis,
                        testTag = "speak_message_button",
                        onClick = onToggleSpeak
                    )
                }

                if (showRegenerate && onRegenerate != null) {
                    MessageActionPillIcon(
                        icon = Icons.Rounded.Autorenew,
                        contentDescription = stringResource(R.string.cd_regenerate_message),
                        isActive = false,
                        testTag = "regenerate_message_button",
                        onClick = onRegenerate
                    )
                }

                if (onOpenInCanvas != null) {
                    MessageActionPillIcon(
                        icon = androidx.compose.material.icons.Icons.Rounded.DashboardCustomize,
                        contentDescription = "Abrir no Canvas",
                        isActive = false,
                        testTag = "open_canvas_message_button",
                        onClick = onOpenInCanvas
                    )
                }

                if (onBranchChat != null) {
                    MessageActionPillIcon(
                        icon = androidx.compose.material.icons.Icons.Rounded.ForkRight,
                        contentDescription = "Ramificar conversa",
                        isActive = false,
                        testTag = "branch_message_button",
                        onClick = onBranchChat
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownTableCard(
    headers: List<String>,
    rows: List<List<String>>,
    inlineCodeBg: Color,
    inlineCodeColor: Color,
    linkBrush: Brush
) {
    val palette = LocalMimoPalette.current
    val columnCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF14161B),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("markdown_table_card")
    ) {
        Box(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            Column {
                Row(
                    modifier = Modifier
                        .background(Color(0xFF1C1F26))
                        .padding(vertical = 10.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    for (c in 0 until columnCount) {
                        Text(
                            text = buildInlineMarkdown(
                                headers.getOrElse(c) { "" },
                                inlineCodeBg,
                                inlineCodeColor,
                                linkBrush
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.primaryText,
                            modifier = Modifier.widthIn(min = 96.dp, max = 220.dp)
                        )
                    }
                }
                rows.forEachIndexed { idx, row ->
                    if (idx > 0) {
                        HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 1.dp)
                    }
                    Row(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        for (c in 0 until columnCount) {
                            Text(
                                text = buildInlineMarkdown(
                                    row.getOrElse(c) { "" },
                                    inlineCodeBg,
                                    inlineCodeColor,
                                    linkBrush
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondaryText,
                                modifier = Modifier.widthIn(min = 96.dp, max = 220.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MessageActionPillIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .size(34.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(
                if (isActive) Color.White.copy(alpha = 0.16f) else Color(0xFF1B1C21)
            )
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) Color.White else Color.White.copy(alpha = 0.78f),
            modifier = Modifier.size(16.dp)
        )
    }
}

internal fun shouldShowCodeDownloadButton(language: String, code: String): Boolean {
    val lang = language.trim().lowercase()
    val isWebMarkup = lang == "html" || lang == "htm" || lang == "svg" || lang == "xml" ||
        code.contains("<!doctype html", ignoreCase = true) ||
        code.contains("<html", ignoreCase = true)
    val isLargeBlock = code.length >= 420 || code.lines().size >= 14
    return isWebMarkup || isLargeBlock
}

internal fun suggestCodeFileName(language: String, code: String): String {
    val lang = language.trim().lowercase()
    val ext = when {
        lang == "html" || lang == "htm" || code.contains("<!doctype html", ignoreCase = true) || code.contains("<html", ignoreCase = true) -> "html"
        lang == "css" -> "css"
        lang == "js" || lang == "javascript" -> "js"
        lang == "ts" || lang == "typescript" -> "ts"
        lang == "tsx" -> "tsx"
        lang == "jsx" -> "jsx"
        lang == "kt" || lang == "kotlin" -> "kt"
        lang == "java" -> "java"
        lang == "py" || lang == "python" -> "py"
        lang == "json" -> "json"
        lang == "xml" -> "xml"
        lang == "svg" -> "svg"
        lang == "sql" -> "sql"
        lang == "sh" || lang == "bash" || lang == "shell" -> "sh"
        lang == "yaml" || lang == "yml" -> "yml"
        lang == "md" || lang == "markdown" -> "md"
        lang == "c" -> "c"
        lang == "cpp" || lang == "c++" -> "cpp"
        lang == "cs" || lang == "csharp" -> "cs"
        lang == "go" -> "go"
        lang == "rs" || lang == "rust" -> "rs"
        lang == "dart" -> "dart"
        lang == "php" -> "php"
        else -> "txt"
    }
    return "mimo_codigo.$ext"
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String,
    onDownloadCode: ((fileName: String, code: String) -> Unit)? = null
) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val showDownload = remember(language, code) { shouldShowCodeDownloadButton(language, code) }
    val suggestedName = remember(language, code) { suggestCodeFileName(language, code) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CodeSurfaceDark,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("code_block_card")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CodeHeaderDark)
                    .padding(start = 14.dp, end = 4.dp)
            ) {
                Text(
                    text = language.ifBlank { "código" },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = GoogleSansCodeFontFamily,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color(0xFFAAB8D0)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showDownload && onDownloadCode != null) {
                        IconButton(
                            onClick = { onDownloadCode(suggestedName, code) },
                            modifier = Modifier.testTag("download_code_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = stringResource(R.string.cd_download_code),
                                tint = Color(0xFFB4C4E0),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(code))
                            copied = true
                        },
                        modifier = Modifier.testTag("copy_code_button")
                    ) {
                        Icon(
                            imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = stringResource(R.string.cd_copy_code),
                            tint = if (copied) Color.White else Color(0xFFB4C4E0),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(14.dp)
            ) {
                Text(
                    text = code,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = GoogleSansCodeFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    ),
                    color = CodeTextLight,
                    modifier = Modifier.testTag("code_block_content")
                )
            }
        }
    }
}
