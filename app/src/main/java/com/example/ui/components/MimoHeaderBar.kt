package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AssistantMode
import com.example.ui.theme.LocalMimoPalette

import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.VisibilityOff
import com.example.cloud.ReasoningEffort

/**
 * Slim fixed-height top header bar.
 * The model selector menu floats as an overlay (MimoModelOverlayMenu) so opening it
 * NEVER shifts or pushes content below.
 */
@Composable
fun MimoHeaderBar(
    activeMode: AssistantMode,
    isConversationActive: Boolean,
    modelPickerExpanded: Boolean,
    onToggleModelPicker: () -> Unit,
    onNewChat: () -> Unit,
    modifier: Modifier = Modifier,
    isTemporaryChat: Boolean = false,
    activeProjectBadge: String? = null,
    onOpenHub: (() -> Unit)? = null,
    onToggleTemporaryChat: (() -> Unit)? = null
) {
    val palette = LocalMimoPalette.current
    val chevronRotation by animateFloatAsState(
        targetValue = if (modelPickerExpanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 430f),
        label = "model_chevron_rotation"
    )

    val pillSurface = Color(0xFF1A1B1F)
    val pillActiveSurface = Color(0xFF24262C)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onOpenHub != null) {
            IconButton(
                onClick = onOpenHub,
                modifier = Modifier.testTag("header_hub_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = pillSurface,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.GridView,
                            contentDescription = "Abrir Mimo Hub",
                            tint = palette.primaryText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }

        // Center: Active model pill ("Mimo Flash" / "Mimo Pro" / "Mimo Thinking")
        Surface(
            onClick = onToggleModelPicker,
            shape = RoundedCornerShape(50),
            color = when {
                isTemporaryChat -> Color(0xFF1E2A2B)
                modelPickerExpanded -> pillActiveSurface
                else -> pillSurface
            },
            modifier = Modifier.testTag("header_mode_selector")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 9.dp)
            ) {
                Text(
                    text = when {
                        isTemporaryChat -> "${activeMode.label} · Temp"
                        !activeProjectBadge.isNullOrBlank() -> "${activeMode.label} · ${activeProjectBadge.take(12)}"
                        else -> activeMode.label
                    },
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.5.sp
                    ),
                    color = if (isTemporaryChat) Color(0xFF47E5B0) else palette.primaryText
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = palette.secondaryText,
                    modifier = Modifier
                        .size(17.dp)
                        .graphicsLayer { rotationZ = chevronRotation }
                )
            }
        }

        // Right: New Chat button when a conversation is active; Temporary Chat toggle otherwise
        if (isConversationActive) {
            IconButton(
                onClick = onNewChat,
                modifier = Modifier.testTag("header_new_chat_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = pillSurface,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.EditNote,
                            contentDescription = stringResource(R.string.new_chat),
                            tint = palette.primaryText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        } else if (onToggleTemporaryChat != null) {
            IconButton(
                onClick = onToggleTemporaryChat,
                modifier = Modifier.testTag("header_temp_chat_button")
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (isTemporaryChat) Color(0xFF47E5B0).copy(alpha = 0.2f) else pillSurface,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.VisibilityOff,
                            contentDescription = "Chat temporário",
                            tint = if (isTemporaryChat) Color(0xFF47E5B0) else palette.primaryText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.size(48.dp))
        }
    }
}

/**
 * Floating model picker card overlaid on top of the screen content without pushing anything below.
 * Lists: Mimo Flash, Mimo Pro, Mimo Thinking + optional Reasoning Effort slider chips.
 */
@Composable
fun MimoModelOverlayMenu(
    expanded: Boolean,
    activeMode: AssistantMode,
    onSelectModel: (AssistantMode) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    reasoningEffort: ReasoningEffort? = null,
    onSelectReasoningEffort: ((ReasoningEffort) -> Unit)? = null,
    routingEngineLabel: String? = null
) {
    val palette = LocalMimoPalette.current

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(140)),
        exit = fadeOut(tween(120)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.30f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = expanded,
                enter = scaleIn(
                    initialScale = 0.90f,
                    transformOrigin = TransformOrigin(0.5f, 0f),
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = 460f)
                ) + fadeIn(tween(140)),
                exit = scaleOut(
                    targetScale = 0.92f,
                    transformOrigin = TransformOrigin(0.5f, 0f),
                    animationSpec = tween(120)
                ) + fadeOut(tween(110)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 60.dp, start = 24.dp, end = 24.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF1A1B1F),
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .width(284.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("header_model_picker_bar")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        AssistantMode.primaryModels.forEachIndexed { index, model ->
                            val isSelected = model == activeMode ||
                                (activeMode !in AssistantMode.primaryModels && model == AssistantMode.GENERAL)
                            val tag = when (model) {
                                AssistantMode.CONCISE -> "model_option_flash"
                                AssistantMode.GENERAL -> "model_option_pro"
                                AssistantMode.STUDY -> "model_option_think"
                                else -> "model_option_${model.firestoreValue}"
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (isSelected) Color.White.copy(alpha = 0.06f)
                                        else Color.Transparent
                                    )
                                    .clickable { onSelectModel(model) }
                                    .padding(horizontal = 16.dp, vertical = 13.dp)
                                    .testTag(tag)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = model.label,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 15.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = palette.primaryText
                                    )
                                    Text(
                                        text = model.shortDescription,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                                        color = palette.secondaryText
                                    )
                                }
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selecionado",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (index < AssistantMode.primaryModels.lastIndex) {
                                HorizontalDivider(
                                    color = Color.White.copy(alpha = 0.06f),
                                    thickness = 0.8.dp,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )
                            }
                        }

                        if (reasoningEffort != null && onSelectReasoningEffort != null) {
                            HorizontalDivider(
                                color = Color.White.copy(alpha = 0.08f),
                                thickness = 0.8.dp,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            )
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                                Text(
                                    text = "Esforço de raciocínio",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.secondaryText
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp)
                                ) {
                                    ReasoningEffort.entries.forEach { eff ->
                                        val selected = eff == reasoningEffort
                                        Surface(
                                            onClick = { onSelectReasoningEffort(eff) },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) Color.White else Color.White.copy(alpha = 0.07f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("effort_option_${eff.id}")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = eff.shortLabel,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                        fontSize = 11.sp
                                                    ),
                                                    color = if (selected) Color.Black else palette.primaryText,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                                if (!routingEngineLabel.isNullOrBlank()) {
                                    Text(
                                        text = routingEngineLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = Color(0xFF47E5B0),
                                        modifier = Modifier.padding(top = 7.dp)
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

@Composable
fun UserAvatarSquare(
    photoUrl: String?,
    userName: String,
    modifier: Modifier = Modifier,
    circular: Boolean = false
) {
    val initials = userName
        .trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifEmpty { "M" }

    val shape = if (circular) CircleShape else RoundedCornerShape(14.dp)

    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF282A30)),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = stringResource(R.string.cd_user_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Text(
                text = initials,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }
    }
}
