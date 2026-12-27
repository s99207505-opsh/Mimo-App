package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Brightness6
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Security
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import com.example.voice.LiveCamApiKeyStore
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AssistantMode
import com.example.data.model.MimoLocalSettings
import com.example.data.model.ThemeStyle
import com.example.ui.components.IosToggleSwitch
import com.example.ui.components.UserAvatarSquare
import com.example.ui.theme.ErrorSoftRed
import com.example.ui.theme.MimoTextMuted
import com.example.ui.theme.MimoTextPrimary
import com.example.ui.theme.MimoTextSecondary

import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Widgets
import com.example.data.model.VisualAnswersMode
import com.example.data.repository.MemoryItem

private val SettingsCanvasBg = Color(0xFF0B0C0E)
private val SettingsCardBg = Color(0xFF17171A)
private val SettingsSearchBg = Color(0xFF1A1A1E)
private val SettingsDividerColor = Color.White.copy(alpha = 0.06f)

private enum class SettingsSubPage {
    CREDITS,
    CLOUD_APIS,
    MEMORY,
    PROFILE,
    APPEARANCE,
    VOICE,
    LANGUAGE,
    PERSONALIZE,
    MODEL,
    HISTORY
}

/**
 * Clean, organized dark Account & Settings screen (hosted directly in the bottom bar Account tab):
 * - Centered "Configurações" title (no top-left X close button)
 * - Rounded pill search bar ("Pesquisar configurações")
 * - Real user profile card (avatar, name, email) -> opens full-screen Perfil sub-page (IMG_4578)
 * - Grouped dark rounded sections ("APLICATIVO" & "MIMO") -> open full-screen sub-pages (IMG_4579/IMG_4580)
 */
@Composable
fun MimoSettingsScreen(
    currentName: String,
    userEmail: String? = null,
    userPhotoUrl: String?,
    currentInstructions: String,
    currentMode: AssistantMode,
    currentTheme: ThemeStyle,
    localSettings: MimoLocalSettings,
    conversationCount: Int,
    onSave: (String, String, AssistantMode, ThemeStyle, MimoLocalSettings) -> Unit,
    onTestVoice: (Float) -> Unit,
    onClearHistory: () -> Unit,
    onSwitchGoogleAccount: () -> Unit = {},
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
    memories: List<MemoryItem> = emptyList(),
    onAddMemory: (String, String) -> Unit = { _, _ -> },
    onDeleteMemory: (String) -> Unit = {},
    onClearMemories: () -> Unit = {},
    onOpenHubVault: (() -> Unit)? = null,
    onExportDataJson: (() -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeSubPage by remember { mutableStateOf<SettingsSubPage?>(null) }

    BackHandler(enabled = activeSubPage != null) {
        activeSubPage = null
    }

    val effectivePhotoUrl = localSettings.localPhotoUri ?: userPhotoUrl

    fun persist(
        name: String = currentName,
        instructions: String = currentInstructions,
        mode: AssistantMode = currentMode,
        theme: ThemeStyle = currentTheme,
        prefs: MimoLocalSettings = localSettings
    ) {
        onSave(name.trim().ifBlank { "Usuário" }, instructions.trim(), mode, theme, prefs)
    }

    AnimatedContent(
        targetState = activeSubPage,
        transitionSpec = {
            if (targetState != null) {
                (slideInHorizontally(tween(200)) { it / 4 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(180)) { -it / 6 } + fadeOut(tween(140)))
            } else {
                (slideInHorizontally(tween(200)) { -it / 6 } + fadeIn(tween(180))) togetherWith
                    (slideOutHorizontally(tween(180)) { it / 4 } + fadeOut(tween(140)))
            }
        },
        modifier = modifier.fillMaxSize(),
        label = "settings_subpage_navigation"
    ) { subPage ->
        when (subPage) {
            SettingsSubPage.CREDITS -> CreditsPage(onBack = { activeSubPage = null })

            SettingsSubPage.CLOUD_APIS -> CloudSuiteSettingsSubPage(onBack = { activeSubPage = null })

            SettingsSubPage.MEMORY -> {
                MemoryManagerSubPage(
                    memories = memories,
                    memoryEnabled = localSettings.memoryEnabled,
                    referenceChatHistory = localSettings.referenceChatHistory,
                    onToggleMemory = { enabled ->
                        persist(prefs = localSettings.copy(memoryEnabled = enabled))
                    },
                    onToggleReferenceHistory = { enabled ->
                        persist(prefs = localSettings.copy(referenceChatHistory = enabled))
                    },
                    onAddMemory = onAddMemory,
                    onDeleteMemory = onDeleteMemory,
                    onClearMemories = onClearMemories,
                    onBack = { activeSubPage = null }
                )
            }

            SettingsSubPage.PROFILE -> {
                ProfileSettingsSubPage(
                    currentName = currentName,
                    userEmail = userEmail,
                    userPhotoUrl = effectivePhotoUrl,
                    localSettings = localSettings,
                    onSaveProfile = { firstName, lastName, birthYear, localPhoto ->
                        val combinedName = listOf(firstName, lastName)
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .ifBlank { currentName }
                        persist(
                            name = combinedName,
                            prefs = localSettings.copy(
                                lastName = lastName,
                                birthYear = birthYear,
                                localPhotoUri = localPhoto
                            )
                        )
                    },
                    onManageAccount = onSwitchGoogleAccount,
                    onBack = { activeSubPage = null }
                )
            }

            SettingsSubPage.PERSONALIZE -> {
                PersonalizeMimoSubPage(
                    currentStyle = localSettings.responseStyle,
                    currentInstructions = currentInstructions,
                    onSave = { style, instructions ->
                        persist(
                            instructions = instructions,
                            prefs = localSettings.copy(responseStyle = style)
                        )
                    },
                    onBack = { activeSubPage = null }
                )
            }

            SettingsSubPage.APPEARANCE -> {
                AppearanceSubPage(
                    currentTheme = currentTheme,
                    onSelectTheme = { style ->
                        persist(theme = style)
                    },
                    onBack = { activeSubPage = null }
                )
            }

            SettingsSubPage.VOICE -> {
                VoiceSettingsSubPage(
                    localSettings = localSettings,
                    onSaveVoice = { autoSpeak, rate ->
                        persist(
                            prefs = localSettings.copy(
                                autoSpeakReplies = autoSpeak,
                                voiceRate = rate
                            )
                        )
                    },
                    onTestVoice = onTestVoice,
                    onBack = { activeSubPage = null }
                )
            }

            SettingsSubPage.MODEL -> {
                DefaultModelSubPage(
                    currentMode = currentMode,
                    onSelectModel = { model ->
                        persist(mode = model)
                    },
                    onBack = { activeSubPage = null }
                )
            }

            SettingsSubPage.LANGUAGE -> {
                LanguageSubPage(onBack = { activeSubPage = null })
            }

            SettingsSubPage.HISTORY -> {
                HistoryDataSubPage(
                    conversationCount = conversationCount,
                    onClearHistory = onClearHistory,
                    onBack = { activeSubPage = null }
                )
            }

            null -> {
                SettingsMainListContent(
                    currentName = currentName,
                    userEmail = userEmail,
                    userPhotoUrl = effectivePhotoUrl,
                    currentMode = currentMode,
                    currentTheme = currentTheme,
                    localSettings = localSettings,
                    conversationCount = conversationCount,
                    memoryCount = memories.size,
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onToggleHaptics = { checked ->
                        persist(prefs = localSettings.copy(hapticsEnabled = checked))
                    },
                    onToggleSuggestions = { checked ->
                        persist(prefs = localSettings.copy(showSuggestions = checked))
                    },
                    onToggleVisualAnswers = { rich ->
                        persist(
                            prefs = localSettings.copy(
                                visualAnswersMode = if (rich) VisualAnswersMode.RICH else VisualAnswersMode.SIMPLE
                            )
                        )
                    },
                    onToggleBackgroundVoice = { enabled ->
                        persist(prefs = localSettings.copy(backgroundVoiceEnabled = enabled))
                    },
                    onOpenSubPage = { activeSubPage = it },
                    onOpenHubVault = onOpenHubVault,
                    onExportDataJson = onExportDataJson,
                    onSwitchGoogleAccount = onSwitchGoogleAccount,
                    onSignOut = onSignOut
                )
            }
        }
    }
}

@Composable
private fun SettingsMainListContent(
    currentName: String,
    userEmail: String?,
    userPhotoUrl: String?,
    currentMode: AssistantMode,
    currentTheme: ThemeStyle,
    localSettings: MimoLocalSettings,
    conversationCount: Int,
    memoryCount: Int,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onToggleHaptics: (Boolean) -> Unit,
    onToggleSuggestions: (Boolean) -> Unit,
    onToggleVisualAnswers: (Boolean) -> Unit,
    onToggleBackgroundVoice: (Boolean) -> Unit,
    onOpenSubPage: (SettingsSubPage) -> Unit,
    onOpenHubVault: (() -> Unit)?,
    onExportDataJson: (() -> Unit)?,
    onSwitchGoogleAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    var personalOpen by remember { mutableStateOf(false) }
    if (personalOpen) PersonalApiDialog { personalOpen = false }
    var securityOpen by remember { mutableStateOf(false) }
    if (securityOpen) AccountSecurityDialog { securityOpen = false }

    var editGeminiKey by remember { mutableStateOf(false) }
    if (editGeminiKey) {
        val context = LocalContext.current
        val store = remember(context) { LiveCamApiKeyStore(context) }
        val existing = remember(store) { runCatching { store.key }.getOrDefault("") }
        Dialog(
            onDismissRequest = { editGeminiKey = false },
            properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn)
        ) {
            LiveKeyCard(
                key = existing,
                modifier = Modifier,
                onSave = { value ->
                    runCatching { store.key = value }
                        .onSuccess { editGeminiKey = false }.isSuccess
                },
                onVoice = null,
                onClose = { editGeminiKey = false }
            )
        }
    }

    val q = searchQuery.trim().lowercase()
    fun matches(vararg keywords: String): Boolean =
        q.isEmpty() || keywords.any { it.lowercase().contains(q) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SettingsCanvasBg)
            .testTag("settings_screen_root"),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 108.dp)
        ) {
            // Centered "Configurações" header (no X close button)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 14.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    ),
                    color = MimoTextPrimary
                )
            }

            // Rounded pill search bar
            Surface(
                shape = RoundedCornerShape(50),
                color = SettingsSearchBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_search_bar_container")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 3.dp, bottom = 3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = MimoTextMuted,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 10.dp)
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_search_placeholder),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                                color = MimoTextMuted
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MimoTextPrimary,
                                fontSize = 15.sp
                            ),
                            cursorBrush = SolidColor(Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_search_input")
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchQueryChange("") }) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Limpar pesquisa",
                                        tint = MimoTextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(10.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Generously rounded Profile Card -> opens full-screen Perfil sub-page
            if (matches(currentName, userEmail.orEmpty(), "perfil", "conta", "nome", "email")) {
                Surface(
                    onClick = { onOpenSubPage(SettingsSubPage.PROFILE) },
                    shape = RoundedCornerShape(26.dp),
                    color = SettingsCardBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_profile_card")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        UserAvatarSquare(
                            photoUrl = userPhotoUrl,
                            userName = currentName.ifBlank { "M" },
                            circular = true,
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentName.ifBlank { "Usuário" },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.5.sp
                                ),
                                color = MimoTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = userEmail?.takeIf { it.isNotBlank() } ?: "Modo prévia local",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                                color = MimoTextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MimoTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
            }

            // Section 1: APLICATIVO
            val showAppearance = matches("aparência", "tema", "escuro", "grafite")
            val showHaptics = matches("tátil", "vibração", "haptics")
            val showSuggestions = matches("sugestões", "pílulas", "chat")
            val showVisualAnswers = matches("respostas visuais", "intelligent ui", "widgets", "visual")
            val showVoice = matches("voz", "áudio", "leitura", "velocidade", "segundo plano")
            val showCloudSuite = matches("cloud", "apis", "nvidia", "nim", "e2b", "daytona", "browserbase", "browserless", "gemini", "chaves", "modelos")
            val showPersonal = matches("minhas APIs", "chaves", "texto", "imagem", "gemini", "openai", "chatgpt", "groq", "deepseek", "openrouter")
            val showAccess = matches("créditos", "creditos", "gemini", "api", "chave", "acesso", "saldo")
            val showGemini = matches("gemini", "api", "chave", "live cam", "câmera")
            val showLanguage = matches("idioma", "português", "linguagem")

            if (showAppearance || showHaptics || showSuggestions || showVisualAnswers || showVoice || showCloudSuite || showPersonal || showAccess || showGemini || showLanguage) {
                SettingsSectionHeader("APLICATIVO")
                SettingsGroupedCard {
                    var hasPrev = false

                    if (showAppearance) {
                        SettingsNavRow(
                            icon = Icons.Outlined.Brightness6,
                            title = "Aparência",
                            trailingValue = currentTheme.label,
                            testTag = "settings_row_appearance",
                            onClick = { onOpenSubPage(SettingsSubPage.APPEARANCE) }
                        )
                        hasPrev = true
                    }

                    if (showHaptics) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsInlineSwitchRow(
                            icon = Icons.Outlined.Vibration,
                            title = "Tátil",
                            checked = localSettings.hapticsEnabled,
                            testTag = "settings_haptics",
                            onCheckedChange = onToggleHaptics
                        )
                        hasPrev = true
                    }

                    if (showSuggestions) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsInlineSwitchRow(
                            icon = Icons.Outlined.AutoAwesome,
                            title = "Sugestões rápidas",
                            checked = localSettings.showSuggestions,
                            testTag = "settings_show_suggestions",
                            onCheckedChange = onToggleSuggestions
                        )
                        hasPrev = true
                    }

                    if (showVisualAnswers) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsInlineSwitchRow(
                            icon = Icons.Outlined.Widgets,
                            title = "Respostas visuais (Intelligent UI)",
                            checked = localSettings.visualAnswersMode == VisualAnswersMode.RICH,
                            testTag = "settings_visual_answers",
                            onCheckedChange = onToggleVisualAnswers
                        )
                        hasPrev = true
                    }

                    if (showVoice) {
                        if (hasPrev) SettingsRowDivider()
                        val rateText = when {
                            localSettings.voiceRate < 0.96f -> "0.9x"
                            localSettings.voiceRate > 1.12f -> "1.2x"
                            else -> "1.0x"
                        }
                        SettingsNavRow(
                            icon = Icons.Outlined.GraphicEq,
                            title = "Voz e leitura",
                            trailingValue = "${localSettings.voicePersona.label} · $rateText",
                            testTag = "settings_row_voice",
                            onClick = { onOpenSubPage(SettingsSubPage.VOICE) }
                        )
                        SettingsRowDivider()
                        SettingsInlineSwitchRow(
                            icon = Icons.Outlined.GraphicEq,
                            title = "Voz em segundo plano",
                            checked = localSettings.backgroundVoiceEnabled,
                            testTag = "settings_bg_voice",
                            onCheckedChange = onToggleBackgroundVoice
                        )
                        hasPrev = true
                    }

                    if (showCloudSuite) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Cloud,
                            title = "Cloud & APIs (6 provedores)",
                            trailingValue = "Gemini · NIM · E2B",
                            testTag = "settings_cloud_apis",
                            onClick = { onOpenSubPage(SettingsSubPage.CLOUD_APIS) }
                        )
                        hasPrev = true
                    }

                    if (showPersonal) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Key,
                            title = "Minhas APIs",
                            trailingValue = "Texto e imagem",
                            testTag = "settings_personal_apis",
                            onClick = { personalOpen = true }
                        )
                        hasPrev = true
                    }

                    if (showAccess) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Key,
                            title = "Acesso e créditos",
                            trailingValue = "Gemini",
                            testTag = "settings_test_access",
                            onClick = { onOpenSubPage(SettingsSubPage.CREDITS) }
                        )
                        hasPrev = true
                    }

                    if (showGemini) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Key,
                            title = "Chave pessoal",
                            trailingValue = "Live Cam",
                            testTag = "settings_row_gemini_key",
                            onClick = { editGeminiKey = true }
                        )
                        hasPrev = true
                    }

                    if (showLanguage) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Language,
                            title = "Idioma do aplicativo",
                            trailingValue = "português",
                            testTag = "settings_row_language",
                            onClick = { onOpenSubPage(SettingsSubPage.LANGUAGE) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))
            }

            // Section 2: MIMO
            val showPersonalize = matches("personalizar", "mimo", "instruções", "estilo", "nome")
            val showMemory = matches("memória", "memoria", "lembrar", "contexto", "histórico")
            val showDefaultModel = matches("modelo", "flash", "pro", "think", "padrão")
            val showHistory = matches("histórico", "dados", "conversas", "limpar")
            val showVault = matches("arquivados", "bloqueados", "cofre", "pin", "privacidade")
            val showExport = matches("exportar", "backup", "json", "dados")
            val showSecurity = matches("segurança", "verificação", "duas etapas", "autenticador", "e-mail", "email", "2fa")
            val showSwitchAccount = matches("trocar", "conta", "google")
            val showSignOut = matches("sair", "desconectar", "conta")

            if (showPersonalize || showMemory || showDefaultModel || showHistory || showVault || showExport || showSecurity || showSwitchAccount || showSignOut) {
                SettingsSectionHeader("MIMO")
                SettingsGroupedCard {
                    var hasPrev = false

                    if (showPersonalize) {
                        SettingsNavRow(
                            icon = Icons.Outlined.Tune,
                            title = "Personalizar o Mimo",
                            trailingValue = localSettings.responseStyle.label,
                            testTag = "settings_row_personalize",
                            onClick = { onOpenSubPage(SettingsSubPage.PERSONALIZE) }
                        )
                        hasPrev = true
                    }

                    if (showMemory) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Psychology,
                            title = "Memória",
                            trailingValue = if (localSettings.memoryEnabled) "$memoryCount" else "Desativada",
                            testTag = "settings_row_memory",
                            onClick = { onOpenSubPage(SettingsSubPage.MEMORY) }
                        )
                        hasPrev = true
                    }

                    if (showDefaultModel) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Memory,
                            title = "Modelo padrão",
                            trailingValue = currentMode.label,
                            testTag = "settings_row_model",
                            onClick = { onOpenSubPage(SettingsSubPage.MODEL) }
                        )
                        hasPrev = true
                    }

                    if (showHistory) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.History,
                            title = "Histórico e dados",
                            trailingValue = "$conversationCount",
                            testTag = "settings_row_history",
                            onClick = { onOpenSubPage(SettingsSubPage.HISTORY) }
                        )
                        hasPrev = true
                    }

                    if (showVault && onOpenHubVault != null) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Lock,
                            title = "Arquivados e Cofre",
                            trailingValue = "PIN",
                            testTag = "settings_row_vault",
                            onClick = onOpenHubVault
                        )
                        hasPrev = true
                    }

                    if (showExport && onExportDataJson != null) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Download,
                            title = "Exportar todos os dados",
                            trailingValue = "JSON",
                            testTag = "settings_row_export_data",
                            onClick = onExportDataJson
                        )
                        hasPrev = true
                    }

                    if (showSecurity) {
                        if (hasPrev) SettingsRowDivider()
                        SettingsNavRow(
                            icon = Icons.Outlined.Security,
                            title = "Segurança da conta",
                            testTag = "settings_account_security",
                            onClick = { securityOpen = true }
                        )
                        hasPrev = true
                    }

                    if (showSwitchAccount) {
                        if (hasPrev) SettingsRowDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(onClick = onSwitchGoogleAccount)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_switch_google_button")
                        ) {
                            GoogleGLogoIcon(size = 19.dp, monochromeTint = MimoTextSecondary)
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Trocar conta Google",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                                color = MimoTextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MimoTextMuted,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        hasPrev = true
                    }

                    if (showSignOut) {
                        if (hasPrev) SettingsRowDivider()
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(onClick = onSignOut)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("settings_sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = ErrorSoftRed,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Sair da conta",
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                                color = ErrorSoftRed,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            letterSpacing = 0.7.sp
        ),
        color = MimoTextSecondary,
        modifier = Modifier.padding(start = 12.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsGroupedCard(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = SettingsCardBg,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    HorizontalDivider(
        color = SettingsDividerColor,
        thickness = 0.8.dp,
        modifier = Modifier.padding(start = 52.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    trailingValue: String? = null,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MimoTextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
            color = MimoTextPrimary,
            modifier = Modifier.weight(1f)
        )
        if (!trailingValue.isNullOrBlank()) {
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                color = MimoTextSecondary,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MimoTextMuted,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun SettingsInlineSwitchRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MimoTextSecondary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
            color = MimoTextPrimary,
            modifier = Modifier.weight(1f)
        )
        IosToggleSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
