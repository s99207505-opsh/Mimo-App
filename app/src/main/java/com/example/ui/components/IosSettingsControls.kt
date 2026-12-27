package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MimoTextSecondary
import kotlin.math.roundToInt

private val IosSwitchActiveTrack = Color(0xFF2FB861)
private val IosSwitchInactiveTrack = Color(0xFF2C2D34)
private val IosSwitchThumb = Color(0xFFFAFAFC)

private val IosSegmentedTrackBg = Color(0xFF23242A)
private val IosSegmentedActivePill = Color(0xFFF6F6F8)
private val IosSegmentedActiveText = Color(0xFF0E0E10)

/**
 * Clean, borderless iOS-style toggle switch with:
 * - Softened green active track & muted dark inactive track
 * - Smooth sliding circular thumb that gently stretches while pressed or dragged
 * - Both tap and horizontal drag-to-toggle support
 * - Minimum 48.dp touch target for accessibility
 */
@Composable
fun IosToggleSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val trackWidth = 50.dp
    val trackHeight = 30.dp
    val thumbPadding = 3.dp
    val baseThumbSize = trackHeight - thumbPadding * 2 // 24.dp
    val maxTravelDp = trackWidth - thumbPadding * 2 - baseThumbSize // 20.dp
    val maxTravelPx = with(density) { maxTravelDp.toPx() }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    var crossedMidpointDuringDrag by remember { mutableStateOf(checked) }

    val animatedFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 500f),
        label = "ios_switch_fraction"
    )
    val visualFraction = if (isDragging) dragFraction else animatedFraction

    val stretchExtraDp by animateDpAsState(
        targetValue = if ((isPressed || isDragging) && enabled) 4.dp else 0.dp,
        animationSpec = tween(durationMillis = 120),
        label = "ios_switch_stretch"
    )

    val trackColor = lerp(
        start = IosSwitchInactiveTrack,
        stop = IosSwitchActiveTrack,
        fraction = visualFraction.coerceIn(0f, 1f)
    ).let { if (enabled) it else it.copy(alpha = 0.45f) }

    val thumbWidth = baseThumbSize + stretchExtraDp
    val thumbOffsetX = (trackWidth - thumbPadding * 2 - thumbWidth) * visualFraction.coerceIn(0f, 1f)

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .semantics {
                stateDescription = if (checked) "Ativado" else "Desativado"
            }
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interactionSource,
                indication = null,
                onValueChange = { next ->
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(next)
                }
            )
            .pointerInput(enabled, checked, maxTravelPx) {
                if (!enabled || maxTravelPx <= 0f) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                        dragFraction = if (checked) 1f else 0f
                        crossedMidpointDuringDrag = checked
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (dragFraction + dragAmount / maxTravelPx).coerceIn(0f, 1f)
                        dragFraction = next
                        val nowPastMid = next >= 0.5f
                        if (nowPastMid != crossedMidpointDuringDrag) {
                            crossedMidpointDuringDrag = nowPastMid
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        val target = dragFraction >= 0.5f
                        isDragging = false
                        if (target != checked) {
                            onCheckedChange(target)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                    }
                )
            }
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .background(trackColor)
                .padding(thumbPadding)
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffsetX)
                    .size(width = thumbWidth, height = baseThumbSize)
                    .clip(CircleShape)
                    .background(IosSwitchThumb)
            )
        }
    }
}

/**
 * Clean, borderless iOS-style sliding segmented control:
 * - Single pill track with a sliding elevated capsule thumb centered on the active option
 * - Supports both tapping any segment and horizontal drag-to-select across options
 */
@Composable
fun <T> IosSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    optionTestTag: (T) -> String? = { null }
) {
    if (options.isEmpty()) return

    val haptics = LocalHapticFeedback.current
    val selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val count = options.size
    val trackPadding = 3.dp

    var isDragging by remember { mutableStateOf(false) }
    var dragIndexFloat by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
    var lastHapticIndex by remember { mutableIntStateOf(selectedIndex) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(50))
            .background(IosSegmentedTrackBg)
            .padding(trackPadding)
    ) {
        val segmentWidth = maxWidth / count
        val segmentWidthPx = with(LocalDensity.current) { segmentWidth.toPx() }

        val animatedOffset by animateDpAsState(
            targetValue = segmentWidth * selectedIndex,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = 460f),
            label = "ios_segmented_indicator"
        )
        val indicatorOffset = if (isDragging) {
            segmentWidth * dragIndexFloat.coerceIn(0f, (count - 1).toFloat())
        } else {
            animatedOffset
        }

        // Sliding white capsule indicator sitting behind text labels
        Box(
            modifier = Modifier
                .offset(x = indicatorOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(IosSegmentedActivePill)
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(count, segmentWidthPx, selectedIndex) {
                    if (count <= 1 || segmentWidthPx <= 0f) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = {
                            isDragging = true
                            dragIndexFloat = selectedIndex.toFloat()
                            lastHapticIndex = selectedIndex
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (dragIndexFloat + dragAmount / segmentWidthPx)
                                .coerceIn(0f, (count - 1).toFloat())
                            dragIndexFloat = next
                            val nearest = next.roundToInt().coerceIn(0, count - 1)
                            if (nearest != lastHapticIndex) {
                                lastHapticIndex = nearest
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            val targetIdx = dragIndexFloat.roundToInt().coerceIn(0, count - 1)
                            isDragging = false
                            val targetOption = options[targetIdx].first
                            if (targetOption != selected) {
                                onSelected(targetOption)
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
        ) {
            val activeHighlightIndex = if (isDragging) {
                dragIndexFloat.roundToInt().coerceIn(0, count - 1)
            } else {
                selectedIndex
            }

            options.forEachIndexed { index, (value, label) ->
                val isActive = index == activeHighlightIndex
                val textColor by animateColorAsState(
                    targetValue = if (isActive) IosSegmentedActiveText else MimoTextSecondary,
                    animationSpec = tween(durationMillis = 150),
                    label = "ios_segmented_text_color"
                )
                val tag = optionTestTag(value)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (value != selected) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelected(value)
                            }
                        }
                        .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 14.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
