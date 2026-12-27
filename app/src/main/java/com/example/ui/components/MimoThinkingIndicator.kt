package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.WebSearchSource
import com.example.ui.screens.GoogleGLogoIcon
import com.example.ui.theme.LocalMimoPalette
import com.example.viewmodel.LiveAiActivity
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private data class DashPoint(
    val x: Float,
    val y: Float,
    val angle: Float,
    val lengthScale: Float = 1f
)

private enum class LiveIndicatorMode {
    THINKING,
    SEARCHING,
    GENERATING_IMAGE
}

/**
 * Living micro-dash morphing indicator (signature Mimo tiny dashes):
 * - No outer border or box.
 * - THINKING: 24 tiny white dashes morphing Circle -> 4-point Star -> Square -> Circle.
 * - SEARCHING: tiny dashes reform into an animated Magnifying Glass.
 * - GENERATING_IMAGE: tiny dashes reform into an animated Image Frame + Peak/Sparkle.
 * - Disappears cleanly when [isActive] becomes false.
 */
@Composable
fun MimoLiveShapeIndicator(
    isActive: Boolean,
    isSearching: Boolean,
    isGeneratingImage: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Color.White
) {
    val targetMode = when {
        isGeneratingImage -> LiveIndicatorMode.GENERATING_IMAGE
        isSearching -> LiveIndicatorMode.SEARCHING
        else -> LiveIndicatorMode.THINKING
    }

    AnimatedVisibility(
        visible = isActive,
        enter = fadeIn(tween(170)) + scaleIn(
            initialScale = 0.72f,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f)
        ),
        exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.65f, animationSpec = tween(150)),
        modifier = modifier
    ) {
        AnimatedContent(
            targetState = targetMode,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.80f)) togetherWith
                    (fadeOut(tween(130)) + scaleOut(targetScale = 0.80f))
            },
            label = "mimo_micro_dash_mode"
        ) { mode ->
            when (mode) {
                LiveIndicatorMode.GENERATING_IMAGE -> {
                    MimoParticleMatrix(
                        size = size,
                        isActive = true,
                        amplitude = 0.55f,
                        tint = tint,
                        gridCount = 5,
                        includeOutliers = false,
                        modifier = Modifier.testTag("ai_image_gen_animation")
                    )
                }

                LiveIndicatorMode.SEARCHING -> {
                    TinyDashesSearchMagnifier(
                        size = size,
                        tint = tint,
                        modifier = Modifier.testTag("ai_search_magnifier_animation")
                    )
                }

                LiveIndicatorMode.THINKING -> {
                    TinyDashesMorphCircleStarSquare(
                        size = size,
                        tint = tint,
                        modifier = Modifier.testTag("ai_shape_morph_animation")
                    )
                }
            }
        }
    }
}

/**
 * 24 tiny crisp dashes ("riscos minúsculos") that smoothly glide between:
 *   0..1: Circle -> 4-point Star
 *   1..2: 4-point Star -> Normal Square
 *   2..3: Normal Square -> Circle
 */
@Composable
private fun TinyDashesMorphCircleStarSquare(
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val dashCount = 24
    val shapes = remember {
        val circle = List(dashCount) { i ->
            val theta = (i.toFloat() / dashCount) * (2f * PI.toFloat())
            val x = cos(theta) * 0.78f
            val y = sin(theta) * 0.78f
            DashPoint(x = x, y = y, angle = theta + (PI.toFloat() / 2f), lengthScale = 0.95f)
        }
        val star = List(dashCount) { i ->
            val theta = (i.toFloat() / dashCount) * (2f * PI.toFloat())
            val wave = abs(cos(2f * theta)).pow(1.45f)
            val r = 0.34f + 0.58f * wave
            val x = cos(theta) * r
            val y = sin(theta) * r
            val nextTheta = ((i + 0.5f) / dashCount) * (2f * PI.toFloat())
            val nextR = 0.34f + 0.58f * abs(cos(2f * nextTheta)).pow(1.45f)
            val dx = cos(nextTheta) * nextR - x
            val dy = sin(nextTheta) * nextR - y
            DashPoint(x = x, y = y, angle = atan2(dy, dx), lengthScale = 0.92f)
        }
        val square = List(dashCount) { i ->
            val theta = (i.toFloat() / dashCount) * (2f * PI.toFloat())
            val c = abs(cos(theta))
            val s = abs(sin(theta))
            val r = (c.pow(12) + s.pow(12)).pow(-1f / 12f) * 0.74f
            val x = cos(theta) * r
            val y = sin(theta) * r
            val tangentAngle = if (c > s) (PI.toFloat() / 2f) else 0f
            DashPoint(x = x, y = y, angle = tangentAngle, lengthScale = 0.95f)
        }
        Triple(circle, star, square)
    }

    val infiniteTransition = rememberInfiniteTransition(label = "tiny_dashes_morph_loop")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2700, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tiny_dashes_phase"
    )
    val shimmer by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tiny_dashes_shimmer"
    )

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Animação de pensamento do Mimo" }
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val radius = this.size.minDimension * 0.45f
        val baseHalfLen = (this.size.minDimension * 0.065f).coerceAtLeast(1.3f)
        val strokeW = (this.size.minDimension * 0.055f).coerceAtLeast(1.25f)

        val stage = phase.toInt().coerceIn(0, 2)
        val rawT = (phase - stage).coerceIn(0f, 1f)
        val t = if (rawT < 0.5f) {
            4f * rawT * rawT * rawT
        } else {
            1f - (-2f * rawT + 2f).pow(3) / 2f
        }

        val (fromList, toList) = when (stage) {
            0 -> shapes.first to shapes.second
            1 -> shapes.second to shapes.third
            else -> shapes.third to shapes.first
        }

        val spinRad = when (stage) {
            0 -> t * (PI.toFloat() / 4f)
            1 -> (PI.toFloat() / 4f) + t * (PI.toFloat() / 4f)
            else -> (PI.toFloat() / 2f) + t * (PI.toFloat() / 2f)
        }
        val cosSpin = cos(spinRad)
        val sinSpin = sin(spinRad)

        for (i in 0 until dashCount) {
            val a = fromList[i]
            val b = toList[i]

            val lx = a.x + (b.x - a.x) * t
            val ly = a.y + (b.y - a.y) * t

            val rx = lx * cosSpin - ly * sinSpin
            val ry = lx * sinSpin + ly * cosSpin

            var diff = b.angle - a.angle
            while (diff > PI.toFloat()) diff -= 2f * PI.toFloat()
            while (diff < -PI.toFloat()) diff += 2f * PI.toFloat()
            val dashAngle = a.angle + diff * t + spinRad + sin(shimmer + i * 0.4f) * 0.14f

            val px = cx + rx * radius
            val py = cy + ry * radius
            val halfLen = baseHalfLen * (a.lengthScale + (b.lengthScale - a.lengthScale) * t)
            val dx = cos(dashAngle) * halfLen
            val dy = sin(dashAngle) * halfLen

            val waveAlpha = (0.64f + 0.36f * sin(shimmer + i * 0.45f)).coerceIn(0.42f, 1f)
            drawLine(
                color = tint.copy(alpha = waveAlpha),
                start = Offset(px - dx, py - dy),
                end = Offset(px + dx, py + dy),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Tiny white dashes ("riscos minúsculos") arranged as an animated Magnifying Glass
 * while the AI is actively searching the web.
 */
@Composable
private fun TinyDashesSearchMagnifier(
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier
) {
    val lensDashCount = 14
    val handleDashCount = 4

    val infiniteTransition = rememberInfiniteTransition(label = "tiny_dashes_search_loop")
    val sway by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "magnifier_dash_sway"
    )
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "magnifier_dash_pulse"
    )

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Mimo pesquisando na web" }
    ) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (this.size.minDimension * 0.06f).coerceAtLeast(1.3f)
        val halfLen = (this.size.minDimension * 0.062f).coerceAtLeast(1.3f)

        val lensCenter = Offset(
            x = w * (0.42f + sway * 0.055f),
            y = h * (0.42f - abs(sway) * 0.04f)
        )
        val lensRadius = this.size.minDimension * 0.27f

        for (i in 0 until lensDashCount) {
            val theta = (i.toFloat() / lensDashCount) * (2f * PI.toFloat())
            val px = lensCenter.x + cos(theta) * lensRadius
            val py = lensCenter.y + sin(theta) * lensRadius
            val tangent = theta + (PI.toFloat() / 2f)
            val dx = cos(tangent) * halfLen
            val dy = sin(tangent) * halfLen
            val alpha = (0.68f + 0.32f * sin(pulse + i * 0.5f)).coerceIn(0.48f, 1f)
            drawLine(
                color = tint.copy(alpha = alpha),
                start = Offset(px - dx, py - dy),
                end = Offset(px + dx, py + dy),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }

        val handleAngle = (PI / 4.0).toFloat()
        val cosH = cos(handleAngle)
        val sinH = sin(handleAngle)
        for (i in 0 until handleDashCount) {
            val dist = lensRadius * (1.06f + i * 0.30f)
            val px = lensCenter.x + cosH * dist
            val py = lensCenter.y + sinH * dist
            val dx = cosH * halfLen * 0.95f
            val dy = sinH * halfLen * 0.95f
            drawLine(
                color = tint.copy(alpha = 0.90f),
                start = Offset(px - dx, py - dy),
                end = Offset(px + dx, py + dy),
                strokeWidth = strokeW * 1.1f,
                cap = StrokeCap.Round
            )
        }
    }
}

private sealed interface TimelineNodeGraphic {
    data object None : TimelineNodeGraphic
    data object GoogleLogo : TimelineNodeGraphic
    data class SiteLogo(val source: WebSearchSource) : TimelineNodeGraphic
    data class Vector(val imageVector: ImageVector) : TimelineNodeGraphic
}

private data class TimelineStepItem(
    val text: String,
    val subtitle: String? = null,
    val graphic: TimelineNodeGraphic = TimelineNodeGraphic.None,
    val isHighlighted: Boolean = false,
    val isThoughtText: Boolean = false,
    val clickUri: String? = null,
    val rowTestTag: String? = null
)

internal fun extractThinkingSummaryHeadline(
    activity: LiveAiActivity,
    defaultTitle: String
): String {
    val cleanThought = activity.thoughtText
        .replace("**", "")
        .replace("##", "")
        .replace("#", "")
        .trim()
    if (cleanThought.isNotBlank()) {
        val firstLine = cleanThought
            .lineSequence()
            .map { it.trim().trimStart('-', '*', '•', ' ') }
            .firstOrNull { it.length >= 4 }
            .orEmpty()
        if (firstLine.isNotBlank()) {
            val firstSentence = firstLine.substringBefore(". ").trim().trimEnd('.')
            return if (firstSentence.length in 6..92) "$firstSentence." else firstLine.take(86)
        }
    }
    return when {
        activity.activeCommands.any { it.contains("imagem", ignoreCase = true) } ->
            "Preparou e gerou a imagem solicitada."
        activity.searchQueries.isNotEmpty() ->
            "Pesquisou \"${activity.searchQueries.first().take(48)}\" na web."
        activity.webSources.isNotEmpty() ->
            "Pesquisou em ${activity.webSources.size} ${if (activity.webSources.size == 1) "site" else "sites"} na web."
        activity.thinkingDurationSeconds > 0 ->
            "Pensou por ${activity.thinkingDurationSeconds}s."
        else -> "$defaultTitle."
    }
}

private fun buildTimelineSteps(
    activity: LiveAiActivity,
    isActive: Boolean
): List<TimelineStepItem> {
    val steps = mutableListOf<TimelineStepItem>()
    val usedGoogleSearch = activity.searchQueries.isNotEmpty() ||
        activity.webSources.isNotEmpty() ||
        activity.activeCommands.any { it.contains("google_search", ignoreCase = true) }

    // 1. First search query directly on the vertical timeline line (matching IMG_4591)
    val firstQuery = activity.searchQueries.firstOrNull()
    if (!firstQuery.isNullOrBlank()) {
        steps.add(
            TimelineStepItem(
                text = "Buscando online por $firstQuery",
                graphic = TimelineNodeGraphic.None,
                isHighlighted = isActive && activity.isSearching
            )
        )
    }

    // 2. Colored Google "G" + "Google Search" row (matching IMG_4591)
    if (usedGoogleSearch) {
        steps.add(
            TimelineStepItem(
                text = "Google Search",
                graphic = TimelineNodeGraphic.GoogleLogo,
                isHighlighted = isActive && activity.isSearching,
                rowTestTag = "ai_google_search_row"
            )
        )
    }

    // 3. Any additional search queries
    activity.searchQueries.drop(1).forEach { query ->
        steps.add(
            TimelineStepItem(
                text = "Buscando online por $query",
                graphic = TimelineNodeGraphic.None,
                isHighlighted = isActive && activity.isSearching
            )
        )
    }

    // 4. Consulted websites with real site logos (favicons) on the timeline rail
    activity.webSources.take(6).forEach { source ->
        val displayTitle = source.title.ifBlank { source.domain }
        val subtitle = source.domain.takeIf { it.isNotBlank() && !displayTitle.equals(it, ignoreCase = true) }
        steps.add(
            TimelineStepItem(
                text = displayTitle,
                subtitle = subtitle,
                graphic = TimelineNodeGraphic.SiteLogo(source),
                isHighlighted = false,
                clickUri = source.uri.takeIf { it.isNotBlank() },
                rowTestTag = "ai_web_source_row"
            )
        )
    }

    // 5. Non-search skill commands (e.g., image generator or model skill)
    activity.activeCommands
        .filterNot { it.contains("google_search", ignoreCase = true) }
        .forEach { cmd ->
            if (usedGoogleSearch && !cmd.contains("imagem", ignoreCase = true)) {
                // Keep search timelines clean like IMG_4591 without redundant "Using skill: Mimo Pro" noise
                return@forEach
            }
            val (icon, label) = when {
                cmd.contains("imagem", ignoreCase = true) ->
                    Icons.Outlined.Image to "Using skill: gerador de imagem"
                else ->
                    Icons.Outlined.Terminal to "Using skill: $cmd"
            }
            steps.add(
                TimelineStepItem(
                    text = label,
                    graphic = TimelineNodeGraphic.Vector(icon),
                    isHighlighted = false
                )
            )
        }

    // 6. Real model thoughts
    val cleanedThought = activity.thoughtText
        .replace("**", "")
        .trim()
    if (cleanedThought.isNotBlank()) {
        val paragraphs = cleanedThought
            .split(Regex("\\n\\s*\\n|\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (paragraphs.isEmpty()) {
            steps.add(TimelineStepItem(text = cleanedThought, isThoughtText = true))
        } else {
            paragraphs.forEach { para ->
                steps.add(TimelineStepItem(text = para, isThoughtText = true))
            }
        }
    } else if (!isActive && !usedGoogleSearch) {
        val durationSec = activity.thinkingDurationSeconds.coerceAtLeast(1)
        steps.add(
            TimelineStepItem(
                text = "Resposta gerada diretamente em ${durationSec}s sem etapas intermediárias adicionais.",
                isThoughtText = true
            )
        )
    }

    return steps
}

/**
 * Clean, borderless Timeline-style AI Thinking & Reasoning section (matching IMG_4584..IMG_4587):
 * - Active state (IMG_4586): animated tiny-dash morphing indicator (Circle -> Star -> Square,
 *   Magnifier during search, Image Frame during image gen) + "Pensando" in white + vertical left
 *   timeline line connecting live thought steps and active tools.
 * - Completed collapsed state (IMG_4585): concise muted summary line with trailing ">" chevron,
 *   no active morphing animation.
 * - Completed expanded state (IMG_4584 / IMG_4587): summary line with "v" chevron + vertical
 *   timeline line connecting each real thought/tool step, ending with circled check + "Tarefa concluída".
 */
@Composable
fun AiActivityThinkingCard(
    activity: LiveAiActivity,
    isActive: Boolean,
    isThinkModel: Boolean,
    isGeneratingImage: Boolean = false,
    modifier: Modifier = Modifier
) {
    val palette = LocalMimoPalette.current
    val uriHandler = LocalUriHandler.current
    val hasDetails = activity.thoughtText.isNotBlank() ||
        activity.searchQueries.isNotEmpty() ||
        activity.webSources.isNotEmpty() ||
        activity.activeCommands.isNotEmpty() ||
        activity.thinkingDurationSeconds > 0

    var userExpandedOverride by remember { mutableStateOf<Boolean?>(null) }
    val isExpanded = userExpandedOverride ?: isActive

    if (!isActive && !hasDetails) return

    val defaultCompletedTitle = stringResource(R.string.ai_thought_process_title)
    val summaryHeadline = remember(activity, defaultCompletedTitle) {
        extractThinkingSummaryHeadline(activity, defaultCompletedTitle)
    }

    val activeTitle = when {
        isGeneratingImage -> stringResource(R.string.ai_generating_image_label)
        activity.isSearching -> stringResource(R.string.ai_searching_label)
        isThinkModel -> stringResource(R.string.ai_thinking_label)
        else -> stringResource(R.string.ai_thinking_label)
    }

    val steps = remember(activity, isActive) { buildTimelineSteps(activity, isActive) }
    val lineColor = Color.White.copy(alpha = 0.24f)
    val mutedStepColor = Color.White.copy(alpha = 0.76f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f))
            .testTag("ai_activity_thinking_card")
    ) {
        // Header row: active morphing indicator + "Pensando"/"Pesquisando...", OR completed summary + chevron
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !isActive || steps.isNotEmpty()) {
                    userExpandedOverride = !isExpanded
                }
                .padding(vertical = 6.dp)
                .testTag("ai_thinking_header_row")
        ) {
            if (isActive) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.width(24.dp)
                ) {
                    MimoLiveShapeIndicator(
                        isActive = true,
                        isSearching = activity.isSearching,
                        isGeneratingImage = isGeneratingImage,
                        size = 22.dp,
                        tint = Color.White
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = activeTitle,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = FontWeight.Normal,
                        fontSize = 15.5.sp
                    ),
                    color = palette.primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            } else {
                // Hidden live animation when finished (IMG_4585 collapsed / IMG_4584 & IMG_4591 expanded)
                MimoLiveShapeIndicator(
                    isActive = false,
                    isSearching = false,
                    isGeneratingImage = false,
                    size = 0.dp
                )
                Text(
                    text = summaryHeadline,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.Normal,
                        fontSize = 14.5.sp,
                        lineHeight = 20.sp
                    ),
                    color = Color.White.copy(alpha = 0.74f),
                    maxLines = if (isExpanded) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .testTag("ai_thinking_summary_text")
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.ChevronRight,
                    contentDescription = if (isExpanded) "Recolher pensamento" else "Expandir pensamento",
                    tint = Color.White.copy(alpha = 0.70f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        // Compact site-logo strip visible even when collapsed after a Google Search
        if (!isExpanded && !isActive && activity.webSources.isNotEmpty()) {
            WebSourcesFaviconStrip(
                sources = activity.webSources,
                onClick = { userExpandedOverride = true },
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Expandable vertical timeline matching IMG_4584, IMG_4586, IMG_4587, and IMG_4591
        AnimatedVisibility(
            visible = isExpanded && (steps.isNotEmpty() || !isActive),
            enter = fadeIn(tween(150)) + expandVertically(),
            exit = fadeOut(tween(120)) + shrinkVertically()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .testTag("ai_thinking_timeline_body")
            ) {
                var thoughtTagAssigned = false

                steps.forEachIndexed { index, step ->
                    val isLastStep = index == steps.lastIndex && isActive
                    val textMod = if (step.isThoughtText && !thoughtTagAssigned) {
                        thoughtTagAssigned = true
                        Modifier.testTag("ai_real_thought_text")
                    } else {
                        Modifier
                    }
                    val rowModifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .then(
                            if (!step.clickUri.isNullOrBlank()) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        runCatching { uriHandler.openUri(step.clickUri) }
                                    }
                            } else {
                                Modifier
                            }
                        )
                        .then(if (step.rowTestTag != null) Modifier.testTag(step.rowTestTag) else Modifier)

                    Row(modifier = rowModifier) {
                        // Left timeline rail (24.dp column matching top indicator alignment)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(24.dp)
                                .fillMaxHeight()
                        ) {
                            when (val graphic = step.graphic) {
                                TimelineNodeGraphic.None -> {
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .fillMaxHeight()
                                            .background(lineColor)
                                    )
                                }

                                TimelineNodeGraphic.GoogleLogo -> {
                                    if (index > 0) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(5.dp)
                                                .background(lineColor)
                                        )
                                    }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(vertical = 3.dp)
                                    ) {
                                        GoogleGLogoIcon(size = 16.dp)
                                    }
                                    if (!isLastStep) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .weight(1f)
                                                .background(lineColor)
                                        )
                                    }
                                }

                                is TimelineNodeGraphic.SiteLogo -> {
                                    if (index > 0) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(5.dp)
                                                .background(lineColor)
                                        )
                                    }
                                    SiteFaviconBadge(
                                        source = graphic.source,
                                        size = 18.dp,
                                        modifier = Modifier.padding(vertical = 2.dp)
                                    )
                                    if (!isLastStep) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .weight(1f)
                                                .background(lineColor)
                                        )
                                    }
                                }

                                is TimelineNodeGraphic.Vector -> {
                                    if (index > 0) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .height(6.dp)
                                                .background(lineColor)
                                        )
                                    }
                                    Icon(
                                        imageVector = graphic.imageVector,
                                        contentDescription = null,
                                        tint = if (step.isHighlighted) Color.White else Color.White.copy(alpha = 0.62f),
                                        modifier = Modifier
                                            .padding(vertical = 2.dp)
                                            .size(16.dp)
                                    )
                                    if (!isLastStep) {
                                        Box(
                                            modifier = Modifier
                                                .width(1.dp)
                                                .weight(1f)
                                                .background(lineColor)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .weight(1f)
                                .padding(top = 2.dp, bottom = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.text,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.Normal
                                    ),
                                    color = if (step.isHighlighted) palette.primaryText else mutedStepColor,
                                    maxLines = if (step.clickUri != null) 2 else Int.MAX_VALUE,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = textMod
                                )
                                if (!step.subtitle.isNullOrBlank()) {
                                    Text(
                                        text = step.subtitle,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        color = Color.White.copy(alpha = 0.48f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!step.clickUri.isNullOrBlank()) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = "Abrir site",
                                    tint = Color.White.copy(alpha = 0.42f),
                                    modifier = Modifier
                                        .padding(top = 3.dp)
                                        .size(14.dp)
                                )
                            }
                        }
                    }
                }

                // Completed footer node: circled checkmark + "Tarefa concluída" (IMG_4584, IMG_4587 & IMG_4591)
                if (!isActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp)
                            .testTag("ai_task_completed_row")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.width(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.ai_task_completed),
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            color = Color.White.copy(alpha = 0.68f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SiteFaviconBadge(
    source: WebSearchSource,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val fallbackInitial = source.domain
        .ifBlank { source.title }
        .firstOrNull { it.isLetterOrDigit() }
        ?.uppercaseChar()
        ?.toString()

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF1E2027))
    ) {
        if (source.faviconUrl.isNotBlank()) {
            SubcomposeAsyncImage(
                model = source.faviconUrl,
                contentDescription = "Logo ${source.domain.ifBlank { source.title }}",
                contentScale = ContentScale.Crop,
                loading = {
                    SiteFaviconFallback(initial = fallbackInitial, size = size)
                },
                error = {
                    SiteFaviconFallback(initial = fallbackInitial, size = size)
                },
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        } else {
            SiteFaviconFallback(initial = fallbackInitial, size = size)
        }
    }
}

@Composable
private fun SiteFaviconFallback(
    initial: String?,
    size: Dp
) {
    if (!initial.isNullOrBlank()) {
        Text(
            text = initial,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = (size.value * 0.56f).sp,
                fontWeight = FontWeight.SemiBold
            ),
            color = Color.White.copy(alpha = 0.85f)
        )
    } else {
        Icon(
            imageVector = Icons.Outlined.Language,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.72f),
            modifier = Modifier.size(size * 0.68f)
        )
    }
}

@Composable
private fun WebSourcesFaviconStrip(
    sources: List<WebSearchSource>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("ai_web_source_favicons_strip")
    ) {
        Surface(
            shape = RoundedCornerShape(50),
            color = Color(0xFF17181D)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                GoogleGLogoIcon(size = 14.dp)
                Row(
                    horizontalArrangement = Arrangement.spacedBy((-4).dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    sources.take(5).forEach { source ->
                        SiteFaviconBadge(source = source, size = 18.dp)
                    }
                }
                Text(
                    text = if (sources.size == 1) {
                        sources.first().domain.ifBlank { "1 fonte" }
                    } else {
                        "${sources.size} fontes"
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
