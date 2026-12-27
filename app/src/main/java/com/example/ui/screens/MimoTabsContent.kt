package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Conversation
import com.example.ui.theme.LocalMimoPalette
import com.example.viewmodel.DataUiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val HistorySearchPillBg = Color(0xFF16171A)
private val HistorySelectedRowBg = Color(0xFF1B1C20)
private val HistoryCloseCircleBg = Color(0xFF1A1B1F)

/**
 * Modern minimalist Chat History & Search screen matching the two reference layouts:
 * - Idle state: Centered "Histórico de chat" title, pill "Pesquisa" bar, outlined date pills
 *   ("Hoje", "Ontem", "dd/MM/yyyy"), and clean single-line chat titles (with subtle dark pill
 *   highlight on the active conversation).
 * - Focused/searching state: Collapses the title, reveals detached circular X button next to
 *   the pill search bar, and displays a clean flat filtered list of matching chats directly below.
 */
@Composable
fun MimoSearchScreen(
    conversationsState: DataUiState<List<Conversation>>,
    activeConversationId: String?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onSelectConversation: (Conversation) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onTogglePinConversation: (Conversation) -> Unit,
    onDeleteConversation: (String) -> Unit,
    showInlineSearchBar: Boolean = true,
    isExternalSearchActive: Boolean = false,
    modifier: Modifier = Modifier,
    archivedIds: Set<String> = emptySet(),
    lockedIds: Set<String> = emptySet(),
    onToggleArchiveConversation: ((String) -> Unit)? = null,
    onToggleLockConversation: ((String) -> Unit)? = null
) {
    val palette = LocalMimoPalette.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchInteractionSource = remember { MutableInteractionSource() }
    var isSearchActive by remember { mutableStateOf(false) }
    var renamingConv by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }

    LaunchedEffect(searchInteractionSource) {
        searchInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Press) {
                isSearchActive = true
            }
        }
    }

    val isSearchingMode = isSearchActive || searchQuery.isNotEmpty() || isExternalSearchActive

    fun exitSearchFocus() {
        onSearchChange("")
        isSearchActive = false
        keyboardController?.hide()
        focusManager.clearFocus(force = true)
    }

    BackHandler(enabled = showInlineSearchBar && (isSearchActive || searchQuery.isNotEmpty())) {
        exitSearchFocus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Centered "Histórico de chat" title — collapses smoothly when user focuses search (IMG_4582)
        AnimatedVisibility(
            visible = !isSearchingMode,
            enter = fadeIn(tween(160)) + expandVertically(
                animationSpec = tween(160),
                expandFrom = Alignment.Top
            ),
            exit = fadeOut(tween(120)) + shrinkVertically(
                animationSpec = tween(120),
                shrinkTowards = Alignment.Top
            )
        ) {
            Text(
                text = "Histórico de chat",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp
                ),
                color = palette.primaryText,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 14.dp)
                    .testTag("history_header_title")
            )
        }

        if (showInlineSearchBar) {
            if (isSearchingMode) {
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Pill search bar + animated circular X button on the right when focused/searching
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = HistorySearchPillBg,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("history_search_bar_container")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = palette.secondaryText.copy(alpha = 0.82f),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Pesquisa",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                    color = palette.secondaryText.copy(alpha = 0.68f),
                                    maxLines = 1
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = {
                                    isSearchActive = true
                                    onSearchChange(it)
                                },
                                singleLine = true,
                                interactionSource = searchInteractionSource,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    color = palette.primaryText,
                                    fontSize = 16.sp
                                ),
                                cursorBrush = SolidColor(Color(0xFF4B9BFF)),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("global_search_input")
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = isSearchingMode,
                    enter = fadeIn(tween(150)) + expandHorizontally(expandFrom = Alignment.End),
                    exit = fadeOut(tween(120)) + shrinkHorizontally(shrinkTowards = Alignment.End)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            onClick = { exitSearchFocus() },
                            shape = CircleShape,
                            color = HistoryCloseCircleBg,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("history_search_close_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Fechar pesquisa",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Box(modifier = Modifier.weight(1f)) {
            when (conversationsState) {
                is DataUiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                    }
                }

                is DataUiState.Error -> {
                    Text(
                        text = conversationsState.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(16.dp)
                    )
                }

                is DataUiState.Success -> {
                    val query = searchQuery.trim().lowercase()
                    val visibleBase = remember(conversationsState.data, archivedIds, lockedIds) {
                        conversationsState.data.filterNot { it.id in archivedIds || it.id in lockedIds }
                    }
                    val filtered = remember(visibleBase, query) {
                        if (query.isEmpty()) {
                            visibleBase
                        } else {
                            visibleBase.filter { conv ->
                                conv.title.lowercase().contains(query) ||
                                    conv.preview.lowercase().contains(query)
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF17181B),
                                modifier = Modifier.size(56.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (query.isNotEmpty()) Icons.Rounded.Search else Icons.Rounded.ChatBubbleOutline,
                                        contentDescription = null,
                                        tint = palette.secondaryText,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (query.isNotEmpty()) {
                                    "Nenhuma conversa encontrada"
                                } else {
                                    "Seu histórico aparecerá aqui"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.primaryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (query.isNotEmpty()) {
                                    "Tente buscar por outra palavra."
                                } else {
                                    "Comece uma conversa com o Mimo na aba Chat."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.secondaryText
                            )
                        }
                    } else if (isSearchingMode) {
                        // Flat clean search list (IMG_4582): no date badges while focused/searching
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = 108.dp),
                            modifier = Modifier.testTag("history_search_results_list")
                        ) {
                            items(filtered, key = { it.id }) { conv ->
                                HistoryMinimalChatRow(
                                    conversation = conv,
                                    isSelected = conv.id == activeConversationId,
                                    onClick = { onSelectConversation(conv) },
                                    onRename = {
                                        renamingConv = conv
                                        renameText = conv.title
                                    },
                                    onTogglePin = { onTogglePinConversation(conv) },
                                    onDelete = { onDeleteConversation(conv.id) },
                                    onToggleArchive = onToggleArchiveConversation?.let { fn -> { fn(conv.id) } },
                                    onToggleLock = onToggleLockConversation?.let { fn -> { fn(conv.id) } }
                                )
                            }
                        }
                    } else {
                        // Grouped by date pills ("Hoje", "Ontem", "dd/MM/yyyy") matching screenshot 2
                        val groupedSections = remember(filtered) {
                            groupConversationsByDate(filtered)
                        }
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            contentPadding = PaddingValues(bottom = 108.dp),
                            modifier = Modifier.testTag("history_grouped_list")
                        ) {
                            groupedSections.forEachIndexed { sectionIndex, (dateLabel, itemsInGroup) ->
                                item(key = "date_header_$dateLabel") {
                                    HistoryDateBadgePill(
                                        label = dateLabel,
                                        modifier = Modifier.padding(
                                            top = if (sectionIndex == 0) 4.dp else 16.dp,
                                            bottom = 8.dp
                                        )
                                    )
                                }
                                items(itemsInGroup, key = { it.id }) { conv ->
                                    HistoryMinimalChatRow(
                                        conversation = conv,
                                        isSelected = conv.id == activeConversationId,
                                        onClick = { onSelectConversation(conv) },
                                        onRename = {
                                            renamingConv = conv
                                            renameText = conv.title
                                        },
                                        onTogglePin = { onTogglePinConversation(conv) },
                                        onDelete = { onDeleteConversation(conv.id) },
                                        onToggleArchive = onToggleArchiveConversation?.let { fn -> { fn(conv.id) } },
                                        onToggleLock = onToggleLockConversation?.let { fn -> { fn(conv.id) } }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (renamingConv != null) {
        AlertDialog(
            onDismissRequest = { renamingConv = null },
            shape = RoundedCornerShape(28.dp),
            containerColor = Color(0xFF1A1B1F),
            title = { Text("Renomear conversa", color = palette.primaryText) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it.take(120) },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = renamingConv
                        if (target != null && renameText.isNotBlank()) {
                            onRenameConversation(target.id, renameText.trim())
                        }
                        renamingConv = null
                    },
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Salvar", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { renamingConv = null },
                    shape = RoundedCornerShape(50)
                ) {
                    Text("Cancelar", color = palette.secondaryText)
                }
            }
        )
    }
}

@Composable
private fun HistoryDateBadgePill(
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color(0xFF1A1B1F),
        modifier = modifier.testTag("history_date_pill_$label")
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Normal,
                fontSize = 13.5.sp
            ),
            color = Color.White.copy(alpha = 0.90f),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HistoryMinimalChatRow(
    conversation: Conversation,
    isSelected: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    onToggleArchive: (() -> Unit)? = null,
    onToggleLock: (() -> Unit)? = null
) {
    val palette = LocalMimoPalette.current
    val haptic = LocalHapticFeedback.current
    var menuExpanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 50.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (isSelected) HistorySelectedRowBg else Color.Transparent)
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuExpanded = true
                    }
                )
                .padding(horizontal = 14.dp, vertical = 13.dp)
                .testTag("history_conversation_card")
        ) {
            if (conversation.pinned) {
                Icon(
                    imageVector = Icons.Rounded.PushPin,
                    contentDescription = "Conversa fixada",
                    tint = palette.secondaryText,
                    modifier = Modifier
                        .size(15.dp)
                        .padding(end = 2.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = conversation.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = FontWeight.Normal,
                    fontSize = 16.sp
                ),
                color = palette.primaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        Box(modifier = Modifier.align(Alignment.BottomEnd)) {
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                offset = DpOffset(0.dp, 4.dp),
                shape = RoundedCornerShape(20.dp),
                containerColor = Color(0xFF232427)
            ) {
                DropdownMenuItem(
                    text = { Text(if (conversation.pinned) "Desafixar" else "Fixar no topo", color = palette.primaryText) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = null,
                            tint = palette.secondaryText
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onTogglePin()
                    }
                )
                HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 0.7.dp)
                DropdownMenuItem(
                    text = { Text("Renomear", color = palette.primaryText) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DriveFileRenameOutline,
                            contentDescription = null,
                            tint = palette.secondaryText
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onRename()
                    }
                )
                if (onToggleArchive != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 0.7.dp)
                    DropdownMenuItem(
                        text = { Text("Arquivar", color = palette.primaryText) },
                        onClick = {
                            menuExpanded = false
                            onToggleArchive()
                        }
                    )
                }
                if (onToggleLock != null) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 0.7.dp)
                    DropdownMenuItem(
                        text = { Text("Bloquear no Cofre", color = palette.primaryText) },
                        onClick = {
                            menuExpanded = false
                            onToggleLock()
                        }
                    )
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.07f), thickness = 0.7.dp)
                DropdownMenuItem(
                    text = { Text("Excluir", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    }
                )
            }
        }
    }
}

internal fun formatConversationDateLabel(date: Date?, nowMillis: Long = System.currentTimeMillis()): String {
    if (date == null) return "Hoje"

    val todayCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val targetCal = Calendar.getInstance().apply { time = date }

    if (todayCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
        todayCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Hoje"
    }

    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMillis
        add(Calendar.DAY_OF_YEAR, -1)
    }
    if (yesterdayCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
        yesterdayCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Ontem"
    }

    return SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).format(date)
}

private fun groupConversationsByDate(
    conversations: List<Conversation>,
    nowMillis: Long = System.currentTimeMillis()
): List<Pair<String, List<Conversation>>> {
    val grouped = LinkedHashMap<String, MutableList<Conversation>>()
    conversations.forEach { conv ->
        val date = (conv.updatedAt ?: conv.createdAt)?.toDate()
        val label = formatConversationDateLabel(date, nowMillis)
        grouped.getOrPut(label) { mutableListOf() }.add(conv)
    }
    return grouped.entries.map { it.key to it.value }
}
