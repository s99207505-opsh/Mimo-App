package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class MatrixDash(
    val nx: Float, // Normalized [-0.5 .. 0.5]
    val ny: Float,
    val baseAngle: Float,
    val lengthFactor: Float,
    val baseAlpha: Float,
    val phase: Float,
    val isOutlier: Boolean
)

/**
 * Generates a deterministic ~17x17 square particle-dash cluster matching IMG_4567.jpeg,
 * with organic wave-field dash angles and scattering outlier dashes around the bottom/right edges.
 */
private fun buildParticleDashes(
    gridCount: Int = 17,
    includeOutliers: Boolean = true
): List<MatrixDash> {
    val dashes = mutableListOf<MatrixDash>()
    fun hash(i: Int, j: Int, seed: Int): Float {
        val x = sin((i * 127.1 + j * 311.7 + seed * 74.7)) * 43758.5453
        return (x - kotlin.math.floor(x)).toFloat()
    }

    val half = (gridCount - 1) / 2f
    for (row in 0 until gridCount) {
        for (col in 0 until gridCount) {
            val h1 = hash(row, col, 1)
            val h2 = hash(row, col, 2)
            val h3 = hash(row, col, 3)

            val nx = (col - half) / gridCount
            val ny = (row - half) / gridCount

            // Preserve dense readable grid when gridCount is small; organic missing edges on larger grids
            val edgeDist = maxOf(kotlin.math.abs(nx), kotlin.math.abs(ny))
            if (gridCount >= 11) {
                if (edgeDist > 0.44f && h1 > 0.62f) continue
                if (edgeDist <= 0.44f && h1 > 0.90f) continue
            }

            val jitterScale = if (gridCount <= 7) 0.012f else 0.022f
            val jitterX = (h2 - 0.5f) * jitterScale
            val jitterY = (h3 - 0.5f) * jitterScale

            // Smooth trigonometric flow field angle
            val angle = (sin(nx * 5.2f + ny * 3.1f) * 1.15f + cos(ny * 4.8f - nx * 2.4f) * 0.7f)
            val radial = sqrt(nx * nx + ny * ny)
            val alpha = (0.98f - radial * 0.30f - h2 * 0.12f).coerceIn(0.45f, 1f)
            val length = 0.80f + h3 * 0.42f

            dashes.add(
                MatrixDash(
                    nx = nx + jitterX,
                    ny = ny + jitterY,
                    baseAngle = angle,
                    lengthFactor = length,
                    baseAlpha = alpha,
                    phase = (h1 * 2f * PI).toFloat(),
                    isOutlier = false
                )
            )
        }
    }

    if (includeOutliers) {
        // Scattering outlier dashes below and around the square cluster
        val outliers = listOf(
            Triple(-0.56f, -0.46f, -0.4f), Triple(-0.62f, -0.42f, 0.2f),
            Triple(-0.53f, 0.12f, 0.9f), Triple(-0.58f, 0.48f, -0.3f),
            Triple(-0.62f, 0.66f, 0.45f), Triple(-0.52f, 0.60f, -0.55f),
            Triple(-0.46f, 0.56f, 0.35f), Triple(-0.34f, 0.58f, -0.7f),
            Triple(-0.22f, 0.63f, 0.1f), Triple(-0.10f, 0.54f, 1.0f),
            Triple(0.06f, 0.60f, -0.25f), Triple(0.18f, 0.66f, 0.5f),
            Triple(0.28f, 0.57f, -0.9f), Triple(0.36f, 0.68f, 0.25f),
            Triple(0.44f, 0.61f, -0.35f), Triple(0.51f, 0.50f, 0.8f),
            Triple(0.55f, 0.64f, -0.6f), Triple(0.62f, 0.72f, 0.3f),
            Triple(0.52f, -0.32f, 0.7f), Triple(0.57f, 0.08f, -0.5f),
            Triple(0.59f, 0.28f, 1.1f), Triple(-0.02f, 0.71f, 0.2f),
            Triple(0.31f, 0.74f, -0.4f), Triple(-0.40f, 0.67f, 0.6f),
            Triple(0.14f, 0.53f, -0.1f), Triple(-0.26f, 0.52f, 0.95f)
        )
        val subset = if (gridCount <= 11) outliers.filterIndexed { i, _ -> i % 2 == 0 } else outliers
        subset.forEachIndexed { idx, (ox, oy, ang) ->
            dashes.add(
                MatrixDash(
                    nx = ox,
                    ny = oy,
                    baseAngle = ang,
                    lengthFactor = 0.65f + (idx % 3) * 0.22f,
                    baseAlpha = 0.62f + (idx % 4) * 0.08f,
                    phase = idx * 0.7f,
                    isOutlier = true
                )
            )
        }
    }

    return dashes
}

/**
 * Animated square particle-dash matrix (repurposed for compact Gemini image-generation animation).
 */
@Composable
fun MimoParticleMatrix(
    modifier: Modifier = Modifier,
    size: Dp = 92.dp,
    isActive: Boolean = false,
    amplitude: Float = 0f,
    tint: Color = Color.White,
    gridCount: Int = 11,
    includeOutliers: Boolean = true
) {
    val dashes = remember(gridCount, includeOutliers) {
        buildParticleDashes(gridCount = gridCount, includeOutliers = includeOutliers)
    }
    val infiniteTransition = rememberInfiniteTransition(label = "mimo_matrix")

    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isActive) 2200 else 6400,
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "matrix_wave"
    )

    val smoothAmp by animateFloatAsState(
        targetValue = amplitude.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 120),
        label = "matrix_amp"
    )

    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Animação de geração de imagem do Mimo" }
    ) {
        val center = Offset(this.size.width / 2f, this.size.height / 2f)
        val matrixSpan = this.size.minDimension * if (includeOutliers) 0.68f else 0.84f
        val cellSpacing = matrixSpan / gridCount.coerceAtLeast(3)
        val baseDashHalf = (cellSpacing * 0.34f).coerceAtLeast(1.1f)
        val strokeWidth = (cellSpacing * 0.20f).coerceIn(1.15f, 2.2f)
        val activeBoost = if (isActive) 1f + smoothAmp * 0.14f else 1f

        dashes.forEach { d ->
            val driftScale = if (d.isOutlier) 0.016f else 0.010f
            val wave = sin(wavePhase + d.phase)
            val ripple = if (isActive) sin(wavePhase * 2f - sqrt(d.nx * d.nx + d.ny * d.ny) * 10f) * smoothAmp * 0.035f else 0f

            val px = center.x + (d.nx * activeBoost + wave * driftScale + d.nx * ripple) * matrixSpan
            val py = center.y + (d.ny * activeBoost + cos(wavePhase + d.phase) * driftScale + d.ny * ripple) * matrixSpan

            val angle = d.baseAngle + wave * (if (isActive) 0.55f else 0.16f)
            val halfLen = baseDashHalf * d.lengthFactor * (if (isActive) 1f + smoothAmp * 0.22f else 1f)
            val dx = cos(angle) * halfLen
            val dy = sin(angle) * halfLen

            drawLine(
                color = tint.copy(alpha = (d.baseAlpha * (0.82f + 0.18f * wave)).coerceIn(0.28f, 1f)),
                start = Offset(px - dx, py - dy),
                end = Offset(px + dx, py + dy),
                strokeWidth = strokeWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Top-center small white circular user-with-sparkle emblem from IMG_4567.jpeg.
 */
@Composable
fun MimoTopUserBadge(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color.White),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val r = this.size.minDimension / 2f

            // Crisp 4-point star above head matching IMG_4567.jpeg
            val starY = cy - r * 0.50f
            val starOuter = r * 0.20f
            val starInner = r * 0.065f
            val starPath = androidx.compose.ui.graphics.Path().apply {
                moveTo(cx, starY - starOuter)
                lineTo(cx + starInner, starY - starInner)
                lineTo(cx + starOuter, starY)
                lineTo(cx + starInner, starY + starInner)
                lineTo(cx, starY + starOuter)
                lineTo(cx - starInner, starY + starInner)
                lineTo(cx - starOuter, starY)
                lineTo(cx - starInner, starY - starInner)
                close()
            }
            drawPath(path = starPath, color = Color.Black)
            // Head
            drawCircle(
                color = Color.Black,
                radius = r * 0.24f,
                center = Offset(cx, cy - r * 0.03f)
            )
            // Shoulders arc
            drawArc(
                color = Color.Black,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = true,
                topLeft = Offset(cx - r * 0.62f, cy + r * 0.22f),
                size = androidx.compose.ui.geometry.Size(r * 1.24f, r * 0.96f)
            )
        }
    }
}

/**
 * Compact Mimo assistant avatar shown beside AI messages.
 */
@Composable
fun MimoMiniAvatar(
    isActive: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mimo_mini")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 1200 else 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "mini_pulse"
    )

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Color(0xFF1A1D24)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.68f)) {
            drawMiniSparkleMatrix(pulse = pulse, isActive = isActive)
        }
    }
}

private fun DrawScope.drawMiniSparkleMatrix(pulse: Float, isActive: Boolean) {
    val stroke = 1.6.dp.toPx()
    val coords = listOf(
        0.22f to 0.24f, 0.50f to 0.22f, 0.78f to 0.25f,
        0.24f to 0.50f, 0.50f to 0.50f, 0.76f to 0.52f,
        0.25f to 0.78f, 0.52f to 0.76f, 0.78f to 0.78f
    )
    coords.forEachIndexed { idx, (fx, fy) ->
        val cx = size.width * fx
        val cy = size.height * fy
        val angle = idx * 0.7f + sin(pulse + idx) * (if (isActive) 0.8f else 0.15f)
        val half = size.minDimension * 0.10f
        val dx = cos(angle) * half
        val dy = sin(angle) * half
        val alpha = if (isActive) (0.55f + 0.45f * sin(pulse + idx * 0.6f)).coerceIn(0.35f, 1f) else 0.92f
        drawLine(
            color = Color.White.copy(alpha = alpha),
            start = Offset(cx - dx, cy - dy),
            end = Offset(cx + dx, cy + dy),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Signature Mimo brand emblem: smooth rounded 8-petal organic flower starburst
 * with a vibrant emerald-mint to icy-cyan gradient (matching IMG_4589.jpeg and launcher icon).
 */
@Composable
fun MimoBrandLogo(
    size: Dp = 64.dp,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .size(size)
            .semantics { contentDescription = "Logo do Mimo" }
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxR = this.size.minDimension * 0.48f
        val innerR = maxR * 0.56f
        val petals = 8
        val rotationOffset = -0.32f // Subtle organic tilt matching reference emblem

        val path = androidx.compose.ui.graphics.Path()
        val steps = 256
        for (s in 0..steps) {
            val theta = (s.toFloat() / steps) * (2f * PI.toFloat())
            // Smooth rounded-petal polar curve (soft valleys, plump rounded lobes)
            val lobe = (cos(petals * (theta + rotationOffset)) + 1f) * 0.5f
            val smoothLobe = lobe * lobe * (3f - 2f * lobe)
            // Gentle organic asymmetry like IMG_4589
            val organic = 1f + 0.045f * sin(theta * 2f + 0.6f)
            val r = (innerR + (maxR - innerR) * smoothLobe) * organic
            val x = cx + cos(theta) * r
            val y = cy + sin(theta) * r
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()

        val gradientBrush = androidx.compose.ui.graphics.Brush.linearGradient(
            colors = listOf(
                Color(0xFF15D864),
                Color(0xFF39D292),
                Color(0xFF7BE0CE),
                Color(0xFFAEEAF0)
            ),
            start = Offset(cx - maxR * 0.85f, cy - maxR * 0.65f),
            end = Offset(cx + maxR * 0.78f, cy + maxR * 0.85f)
        )
        drawPath(path = path, brush = gradientBrush)
    }
}

