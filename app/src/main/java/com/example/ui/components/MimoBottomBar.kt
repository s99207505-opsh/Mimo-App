package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.MimoTab
import com.example.ui.theme.LocalMimoPalette
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private val CapsuleTabs = listOf(
    MimoTab.CHAT,
    MimoTab.CHATS,
    MimoTab.ACCOUNT
)

private val SubtleGlassBorderColor = Color.White.copy(alpha = 0.10f)
private val PillSnapSpring = spring<Float>(
    dampingRatio = 0.58f,
    stiffness = 390f
)

private const val MAX_OVERSCROLL_UNITS = 0.18f

private fun rubberBandSlot(raw: Float, maxIndex: Float): Float {
    return when {
        raw < 0f -> {
            val over = -raw
            -(MAX_OVERSCROLL_UNITS * over / (over + MAX_OVERSCROLL_UNITS * 2.5f))
        }
        raw > maxIndex -> {
            val over = raw - maxIndex
            maxIndex + (MAX_OVERSCROLL_UNITS * over / (over + MAX_OVERSCROLL_UNITS * 2.5f))
        }
        else -> raw
    }
}

/**
 * Floating dark-mode bottom navigation bar:
 * - Default state: draggable capsule with Chat, Histórico (message box icon), and Account photo bubble
 *   + detached right circular magnifying glass search button.
 * - Expanded search state: morphs smoothly into a full-width rounded dark search bar while
 *   showing the Chat History list above.
 */
@Composable
fun MimoBottomBar(
    selectedTab: MimoTab,
    onSelectTab: (MimoTab) -> Unit,
    userName: String = "M",
    userPhotoUrl: String? = null,
    isSearchExpanded: Boolean = false,
    searchQuery: String = "",
    onSearchQueryChange: (String) -> Unit = {},
    onOpenSearch: () -> Unit = {},
    onCloseSearch: () -> Unit = {},
    hapticsEnabled: Boolean = true,
    pagerScrollPosition: Float? = null,
    modifier: Modifier = Modifier
) {
    val palette = LocalMimoPalette.current
    val haptic = LocalHapticFeedback.current
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    AnimatedContent(
        targetState = isSearchExpanded,
        transitionSpec = {
            if (targetState) {
                (fadeIn(tween(180)) + scaleIn(
                    initialScale = 0.94f,
                    transformOrigin = TransformOrigin(0.92f, 0.5f),
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)
                )) togetherWith (fadeOut(tween(120)) + scaleOut(
                    targetScale = 0.94f,
                    transformOrigin = TransformOrigin(0.15f, 0.5f),
                    animationSpec = tween(140)
                ))
            } else {
                (fadeIn(tween(180)) + scaleIn(
                    initialScale = 0.94f,
                    transformOrigin = TransformOrigin(0.15f, 0.5f),
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f)
                )) togetherWith (fadeOut(tween(120)) + scaleOut(
                    targetScale = 0.94f,
                    transformOrigin = TransformOrigin(0.92f, 0.5f),
                    animationSpec = tween(140)
                ))
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        label = "bottom_bar_search_morph"
    ) { searchExpanded ->
        if (searchExpanded) {
            ExpandedBottomSearchBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onClose = {
                    if (currentHapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onCloseSearch()
                }
            )
        } else {
            NavigationBottomCapsuleRow(
                selectedTab = selectedTab,
                userName = userName,
                userPhotoUrl = userPhotoUrl,
                hapticsEnabled = currentHapticsEnabled,
                pagerScrollPosition = pagerScrollPosition,
                onSelectTab = onSelectTab,
                onOpenSearch = {
                    if (currentHapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onOpenSearch()
                }
            )
        }
    }
}

@Composable
private fun ExpandedBottomSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val palette = LocalMimoPalette.current
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // Safe no-op in headless test environments
        }
    }

    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xFF1A1B1F),
        border = BorderStroke(1.dp, SubtleGlassBorderColor),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(60.dp)
            .testTag("bottom_search_bar_container")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 18.dp, end = 6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = palette.secondaryText,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.weight(1f)
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_chats),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = palette.secondaryText.copy(alpha = 0.72f),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = palette.primaryText,
                        fontSize = 15.5.sp
                    ),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .testTag("bottom_search_bar_input")
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("bottom_search_close_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_close_search),
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavigationBottomCapsuleRow(
    selectedTab: MimoTab,
    userName: String,
    userPhotoUrl: String?,
    hapticsEnabled: Boolean,
    pagerScrollPosition: Float?,
    onSelectTab: (MimoTab) -> Unit,
    onOpenSearch: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnSelectTab by rememberUpdatedState(onSelectTab)
    val currentHapticsEnabled by rememberUpdatedState(hapticsEnabled)

    val capsuleIndex = CapsuleTabs.indexOf(selectedTab).coerceAtLeast(0)
    val maxIndexFloat = (CapsuleTabs.size - 1).toFloat()

    val indicatorPos = remember { Animatable(capsuleIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var rawDragVelocityBoost by remember { mutableFloatStateOf(0f) }
    var lastHapticSlot by remember { mutableIntStateOf(capsuleIndex) }

    val dragVelocityBoost by animateFloatAsState(
        targetValue = if (isDragging) rawDragVelocityBoost else 0f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 460f
        ),
        label = "pill_velocity_boost"
    )

    LaunchedEffect(capsuleIndex, isDragging, pagerScrollPosition) {
        if (isDragging) return@LaunchedEffect
        if (pagerScrollPosition != null) {
            indicatorPos.snapTo(pagerScrollPosition.coerceIn(0f, maxIndexFloat))
        } else {
            indicatorPos.animateTo(
                targetValue = capsuleIndex.toFloat(),
                animationSpec = PillSnapSpring
            )
        }
    }

    val clampedPos = indicatorPos.value.coerceIn(0f, maxIndexFloat)
    val overscrollSigned = indicatorPos.value - clampedPos
    val overscrollRatio = (abs(overscrollSigned) / MAX_OVERSCROLL_UNITS).coerceIn(0f, 1f)

    val flightAmount = abs(clampedPos - clampedPos.roundToInt()) * 2f
    val rawElasticAmount = when {
        isDragging -> 1f
        pagerScrollPosition != null -> (flightAmount * 0.65f).coerceIn(0f, 1f)
        else -> flightAmount.coerceIn(0f, 1f)
    }
    val elasticIntensity by animateFloatAsState(
        targetValue = rawElasticAmount,
        animationSpec = tween(durationMillis = if (isDragging) 85 else 180),
        label = "elastic_pill_intensity"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        // Left floating capsule containing Chat, Histórico, and User Photo Account tab
        Surface(
            shape = RoundedCornerShape(50),
            color = Color.Transparent,
            border = BorderStroke(1.dp, SubtleGlassBorderColor),
            tonalElevation = 0.dp,
            modifier = Modifier
                .weight(1f)
                .height(62.dp)
                .mimoGlass(RoundedCornerShape(50))
                .testTag("bottom_bar_capsule")
        ) {
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                val density = LocalDensity.current
                val insetDp = 5.dp
                val insetPx = with(density) { insetDp.toPx() }
                val tabCount = CapsuleTabs.size
                val innerWidthDp = (maxWidth - insetDp * 2).coerceAtLeast(1.dp)
                val innerWidthPx = (with(density) { maxWidth.toPx() } - insetPx * 2f).coerceAtLeast(1f)
                val slotWidthDp = innerWidthDp / tabCount
                val slotWidthPx = innerWidthPx / tabCount

                val edgeOverscrollPx = with(density) { 3.5.dp.toPx() }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(tabCount, slotWidthPx, insetPx) {
                            if (slotWidthPx <= 0f) return@pointerInput
                            val touchSlop = viewConfiguration.touchSlop
                            val maxIdx = (tabCount - 1).toFloat()
                            fun xToElasticTarget(x: Float): Float {
                                val raw = ((x - insetPx) / slotWidthPx) - 0.5f
                                return rubberBandSlot(raw, maxIdx)
                            }

                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                val pointerId = down.id
                                var totalDragX = 0f
                                var lastX = down.position.x
                                var latestTarget = xToElasticTarget(down.position.x)
                                var dragActivated = false

                                while (true) {
                                    val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                    if (!change.pressed) {
                                        if (dragActivated) {
                                            change.consume()
                                            isDragging = false
                                            rawDragVelocityBoost = 0f
                                            val snapIndex = latestTarget
                                                .coerceIn(0f, maxIdx)
                                                .roundToInt()
                                                .coerceIn(0, tabCount - 1)
                                            currentOnSelectTab(CapsuleTabs[snapIndex])
                                            scope.launch {
                                                indicatorPos.animateTo(
                                                    targetValue = snapIndex.toFloat(),
                                                    animationSpec = PillSnapSpring
                                                )
                                            }
                                        }
                                        break
                                    }

                                    val dx = change.position.x - lastX
                                    lastX = change.position.x
                                    totalDragX += dx
                                    latestTarget = xToElasticTarget(change.position.x)

                                    if (!dragActivated && abs(totalDragX) > touchSlop) {
                                        dragActivated = true
                                        isDragging = true
                                        lastHapticSlot = xToElasticTarget(down.position.x)
                                            .coerceIn(0f, maxIdx)
                                            .roundToInt()
                                            .coerceIn(0, tabCount - 1)
                                    }

                                    if (dragActivated) {
                                        change.consume()
                                        rawDragVelocityBoost = (abs(dx) / 22f).coerceIn(0f, 1f)
                                        val nearest = latestTarget
                                            .coerceIn(0f, maxIdx)
                                            .roundToInt()
                                            .coerceIn(0, tabCount - 1)
                                        val targetSnapshot = latestTarget
                                        scope.launch {
                                            indicatorPos.snapTo(targetSnapshot)
                                        }
                                        // Only give tactile tick while dragging; switch tab strictly on release
                                        if (nearest != lastHapticSlot) {
                                            lastHapticSlot = nearest
                                            if (currentHapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                    }
                                }

                                if (dragActivated && isDragging) {
                                    isDragging = false
                                    rawDragVelocityBoost = 0f
                                    val snapIndex = latestTarget
                                        .coerceIn(0f, maxIdx)
                                        .roundToInt()
                                        .coerceIn(0, tabCount - 1)
                                    currentOnSelectTab(CapsuleTabs[snapIndex])
                                    scope.launch {
                                        indicatorPos.animateTo(
                                            targetValue = snapIndex.toFloat(),
                                            animationSpec = PillSnapSpring
                                        )
                                    }
                                }
                            }
                        }
                        .padding(horizontal = insetDp, vertical = insetDp)
                ) {
                    val stretchAmount = (
                        elasticIntensity * 0.055f +
                            dragVelocityBoost * 0.075f +
                            overscrollRatio * 0.06f
                        ).coerceIn(0f, 0.14f)
                    val squashAmount = (stretchAmount * 0.72f).coerceIn(0f, 0.10f)
                    val pillScaleX = 1f + stretchAmount
                    val pillScaleY = 1f - squashAmount
                    val pillOrigin = when {
                        overscrollSigned < -0.005f -> TransformOrigin(0f, 0.5f)
                        overscrollSigned > 0.005f -> TransformOrigin(1f, 0.5f)
                        else -> TransformOrigin.Center
                    }
                    val overscrollOffsetPx = when {
                        overscrollSigned < 0f -> -overscrollRatio * edgeOverscrollPx
                        overscrollSigned > 0f -> overscrollRatio * edgeOverscrollPx
                        else -> 0f
                    }

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (clampedPos * slotWidthPx + overscrollOffsetPx).roundToInt(),
                                    y = 0
                                )
                            }
                            .width(slotWidthDp)
                            .fillMaxHeight()
                            .graphicsLayer {
                                transformOrigin = pillOrigin
                                scaleX = pillScaleX
                                scaleY = pillScaleY
                            }
                            .clip(RoundedCornerShape(50))
                            .background(Color.White.copy(alpha = .14f))
                            .border(
                                width = 1.dp,
                                color = SubtleGlassBorderColor,
                                shape = RoundedCornerShape(50)
                            )
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        CapsuleTabs.forEachIndexed { idx, tab ->
                            val isSelected = selectedTab == tab
                            val distance = abs(clampedPos - idx)
                            val proximity = (1f - distance).coerceIn(0f, 1f)
                            val iconScale = 1f + proximity * (0.04f + elasticIntensity * 0.04f)
                            val tintAlpha = 0.66f + proximity * 0.34f

                            val testTag = when (tab) {
                                MimoTab.CHAT -> "tab_chat"
                                MimoTab.CHATS -> "tab_chats"
                                MimoTab.ACCOUNT -> "tab_account"
                            }
                            val cd = when (tab) {
                                MimoTab.CHAT -> stringResource(R.string.cd_tab_chat)
                                MimoTab.CHATS -> stringResource(R.string.cd_tab_chats)
                                MimoTab.ACCOUNT -> stringResource(R.string.cd_tab_account)
                            }

                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Tab,
                                        onClick = {
                                            if (currentHapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                            currentOnSelectTab(tab)
                                        }
                                    )
                                    .semantics {
                                        selected = isSelected
                                        contentDescription = cd
                                    }
                                    .testTag(testTag)
                            ) {
                                val iconTint = Color.White.copy(alpha = tintAlpha)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                                ) {
                                    when (tab) {
                                        MimoTab.CHAT -> {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                                                contentDescription = null,
                                                tint = iconTint,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        MimoTab.CHATS -> {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Rounded.Forum else Icons.Outlined.Forum,
                                                contentDescription = null,
                                                tint = iconTint,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }

                                        MimoTab.ACCOUNT -> {
                                            // Circular bubble with user's Google account photo (replaces gear/account icon)
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (isSelected) Color.White.copy(alpha = 0.18f)
                                                        else Color.Transparent
                                                    )
                                                    .padding(2.dp)
                                                    .testTag("tab_account_avatar_bubble")
                                            ) {
                                                UserAvatarSquare(
                                                    photoUrl = userPhotoUrl,
                                                    userName = userName,
                                                    circular = true,
                                                    modifier = Modifier.fillMaxSize()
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
        }

        Spacer(modifier = Modifier.width(12.dp))

        val searchPress = remember { MutableInteractionSource() }
        // Right detached circular Search button -> morphs entire bottom bar into Search + opens History
        Surface(
            shape = CircleShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, SubtleGlassBorderColor),
            modifier = Modifier
                .size(62.dp)
                .glassPress(searchPress)
                .mimoGlass(CircleShape)
                .clip(CircleShape)
                .clickable(
                    interactionSource = searchPress,
                    role = Role.Button,
                    onClick = onOpenSearch
                )
                .semantics {
                    contentDescription = "Pesquisar histórico de chats"
                }
                .testTag("tab_search")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.90f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}
