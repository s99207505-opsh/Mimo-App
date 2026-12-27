package com.example

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import android.graphics.Bitmap
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.GeneratedImageItem
import com.example.data.model.MimoLocalSettings
import com.example.data.model.MimoTab
import com.example.data.model.ResponseStyle
import com.example.data.model.ThemeStyle
import com.example.data.model.WebSearchSource
import com.example.data.repository.AiRepository
import com.example.ui.components.AiActivityThinkingCard
import com.example.ui.components.ChatPhotoWithSource
import com.example.ui.components.GeneratedImageResultCard
import com.example.ui.components.GeneratingImageMatrixCard
import com.example.ui.components.MarkdownAssistantContent
import com.example.ui.components.MimoBottomBar
import com.example.ui.components.MimoHeaderBar
import com.example.ui.components.MimoModelOverlayMenu
import com.example.ui.components.PromptInputBar
import com.example.ui.components.UserMessageBubble
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.InlineVoiceDock
import com.example.ui.screens.MimoSearchScreen
import com.example.ui.screens.MimoSettingsScreen
import com.example.ui.theme.MimoTheme
import com.example.viewmodel.DataUiState
import com.example.viewmodel.GenerationState
import com.example.viewmodel.LiveAiActivity
import com.example.voice.VoiceUiState
import com.google.firebase.Timestamp
import java.util.Date
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MimoUiDesignTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `app_name is Mimo`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("Mimo", context.getString(R.string.app_name))
    }

    @Test
    fun `welcome screen renders ChatGPT-style Mimo logo, title, Google sign in without guest access`() {
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                AuthScreen(
                    onAuthSuccess = {},
                )
            }
        }

        composeRule.onNodeWithTag("mimo_brand_logo").assertIsDisplayed()
        composeRule.onNodeWithTag("auth_brand_title").assertIsDisplayed().assertTextContains("Mimo")
        composeRule.onNodeWithText("Continuar com o Google").assertIsDisplayed()
        composeRule.onNodeWithText("Usar outra conta Google").assertDoesNotExist()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("guest_preview_button").assertDoesNotExist()
    }

    @Test
    fun `bottom bar has Chat, Historico, Account photo bubble, no Mangas, and morphs to Search bar`() {
        var activeTab = MimoTab.CHAT
        var searchExpandedState = false
        var currentQuery = ""

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var tab by remember { mutableStateOf(MimoTab.CHAT) }
                var searchOpen by remember { mutableStateOf(false) }
                var query by remember { mutableStateOf("") }

                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f))
                    MimoBottomBar(
                        selectedTab = tab,
                        userName = "Murilo",
                        userPhotoUrl = null,
                        isSearchExpanded = searchOpen,
                        searchQuery = query,
                        onSearchQueryChange = {
                            query = it
                            currentQuery = it
                        },
                        onSelectTab = {
                            tab = it
                            activeTab = it
                        },
                        onOpenSearch = {
                            tab = MimoTab.CHATS
                            activeTab = MimoTab.CHATS
                            searchOpen = true
                            searchExpandedState = true
                        },
                        onCloseSearch = {
                            searchOpen = false
                            searchExpandedState = false
                            query = ""
                        }
                    )
                }
            }
        }

        // Mangás removed; icon-only tabs present (no visible tab name labels)
        composeRule.onNodeWithTag("tab_mangas").assertDoesNotExist()
        composeRule.onNodeWithTag("tab_chat").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_chats").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_account").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_account_avatar_bubble", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("tab_search").assertIsDisplayed()
        composeRule.onNodeWithText("Chat").assertDoesNotExist()
        composeRule.onNodeWithText("Histórico").assertDoesNotExist()

        // Tap Account photo bubble switches to ACCOUNT tab
        composeRule.onNodeWithTag("tab_account").performClick()
        composeRule.waitForIdle()
        assertEquals(MimoTab.ACCOUNT, activeTab)

        // Tap Search magnifying glass morphs bottom bar into Search input & opens CHATS history
        composeRule.onNodeWithTag("tab_search").performClick()
        composeRule.waitForIdle()
        assertTrue(searchExpandedState)
        assertEquals(MimoTab.CHATS, activeTab)
        composeRule.onNodeWithTag("bottom_search_bar_input").assertIsDisplayed().performTextInput("Kotlin")
        composeRule.waitForIdle()
        assertEquals("Kotlin", currentQuery)

        // Closing search morphs back to navigation capsule
        composeRule.onNodeWithTag("bottom_search_close_button").performClick()
        composeRule.waitForIdle()
        assertTrue(!searchExpandedState)
        composeRule.onNodeWithTag("bottom_bar_capsule").assertIsDisplayed()
    }

    @Test
    fun `prompt bar opens upward vertical attach menu card above composer`() {
        var photoPicked = false
        var cameraPicked = false
        var filePicked = false
        var imageGenPicked = false

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var input by remember { mutableStateOf("") }
                var attachExpanded by remember { mutableStateOf(false) }

                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.weight(1f))
                    PromptInputBar(
                        inputText = input,
                        onInputChange = { input = it },
                        pendingAttachment = null,
                        imageGenMode = false,
                        isGenerating = false,
                        showSuggestionPills = true,
                        attachMenuExpanded = attachExpanded,
                        onToggleAttachMenu = { attachExpanded = !attachExpanded },
                        onSelectPhoto = { photoPicked = true; attachExpanded = false },
                        onSelectCamera = { cameraPicked = true; attachExpanded = false },
                        onSelectFile = { filePicked = true; attachExpanded = false },
                        onSelectImageGen = { imageGenPicked = true; attachExpanded = false },
                        onSelectSuggestion = { input = it.prompt },
                        onSend = {},
                        onStop = {},
                        onRemoveAttachment = {},
                        onClearImageGenMode = {},
                        onOpenVoiceMode = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("prompt_deepsearch_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("prompt_think_toggle").assertDoesNotExist()

        val composerBefore = composeRule.onNodeWithTag("prompt_composer_container").getUnclippedBoundsInRoot()

        composeRule.onNodeWithTag("prompt_attach_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("attach_pill_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("attach_option_camera").assertIsDisplayed()
        composeRule.onNodeWithTag("attach_option_photo").assertIsDisplayed()
        composeRule.onNodeWithTag("attach_option_file").assertIsDisplayed()
        composeRule.onNodeWithTag("attach_option_create_image").assertIsDisplayed()

        val composerAfter = composeRule.onNodeWithTag("prompt_composer_container").getUnclippedBoundsInRoot()
        assertEquals(
            "Opening attach popup must NOT push or shift composer bar vertically",
            composerBefore.top,
            composerAfter.top
        )
        assertEquals(composerBefore.bottom, composerAfter.bottom)

        val pillBounds = composeRule.onNodeWithTag("attach_pill_bar").getUnclippedBoundsInRoot()
        assertTrue("Expected attach menu card above composer", pillBounds.bottom <= composerAfter.top + 4.dp)

        val cameraBounds = composeRule.onNodeWithTag("attach_option_camera").getUnclippedBoundsInRoot()
        val photoBounds = composeRule.onNodeWithTag("attach_option_photo").getUnclippedBoundsInRoot()
        val fileBounds = composeRule.onNodeWithTag("attach_option_file").getUnclippedBoundsInRoot()
        val createImageBounds = composeRule.onNodeWithTag("attach_option_create_image").getUnclippedBoundsInRoot()
        assertTrue("Expected vertical menu order: Câmera above Fotos", cameraBounds.top < photoBounds.top)
        assertTrue("Expected vertical menu order: Fotos above Arquivos", photoBounds.top < fileBounds.top)
        assertTrue("Expected vertical menu order: Arquivos above Criar imagem", fileBounds.top < createImageBounds.top)

        composeRule.onNodeWithTag("attach_option_photo").performClick()
        assertTrue(photoPicked)

        composeRule.onNodeWithTag("prompt_attach_button").performClick()
        composeRule.onNodeWithTag("attach_option_camera").performClick()
        assertTrue(cameraPicked)

        composeRule.onNodeWithTag("prompt_attach_button").performClick()
        composeRule.onNodeWithTag("attach_option_file").performClick()
        assertTrue(filePicked)

        composeRule.onNodeWithTag("prompt_attach_button").performClick()
        composeRule.onNodeWithTag("attach_option_create_image").performClick()
        assertTrue(imageGenPicked)

        composeRule.onNodeWithTag("prompt_input_field").performTextInput("Olá Mimo")
        composeRule.onNodeWithTag("prompt_send_button").assertIsDisplayed()
    }

    @Test
    fun `model selector floats as overlay without pushing content below and lists Mimo Flash, Mimo Pro, Mimo Thinking`() {
        var selectedModel = AssistantMode.GENERAL
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var model by remember { mutableStateOf(AssistantMode.GENERAL) }
                var expanded by remember { mutableStateOf(false) }

                Box(modifier = Modifier.fillMaxSize()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        MimoHeaderBar(
                            activeMode = model,
                            isConversationActive = false,
                            modelPickerExpanded = expanded,
                            onToggleModelPicker = { expanded = !expanded },
                            onNewChat = {}
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("below_header_anchor")
                        )
                    }

                    MimoModelOverlayMenu(
                        expanded = expanded,
                        activeMode = model,
                        onSelectModel = {
                            model = it
                            selectedModel = it
                            expanded = false
                        },
                        onDismiss = { expanded = false }
                    )
                }
            }
        }

        val anchorTopBefore = composeRule.onNodeWithTag("below_header_anchor").getUnclippedBoundsInRoot().top

        composeRule.onNodeWithTag("header_mode_selector").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        val anchorTopAfter = composeRule.onNodeWithTag("below_header_anchor").getUnclippedBoundsInRoot().top
        assertEquals("Opening model selector must not push content below", anchorTopBefore, anchorTopAfter)

        composeRule.onNodeWithTag("header_model_picker_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("model_option_flash").assertIsDisplayed().assertTextContains("Mimo Flash")
        composeRule.onNodeWithTag("model_option_pro").assertIsDisplayed().assertTextContains("Mimo Pro")
        composeRule.onNodeWithTag("model_option_think").assertIsDisplayed().assertTextContains("Mimo Thinking")

        composeRule.onNodeWithTag("model_option_think").performClick()
        composeRule.waitForIdle()
        assertEquals(AssistantMode.STUDY, selectedModel)
    }

    @Test
    fun `inline voice dock renders compact IMG_4576 voice controls without blocking chat`() {
        var closed = false
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                InlineVoiceDock(
                    voiceState = VoiceUiState(isListening = true, amplitude = 0.6f),
                    generationState = GenerationState.Idle,
                    isSpeakerMuted = false,
                    onToggleListen = {},
                    onToggleSpeakerMute = {},
                    onOpenCamera = {},
                    onOpenAttachPhoto = {},
                    onOpenSettings = {},
                    onSendTypedPrompt = {},
                    onClose = { closed = true }
                )
            }
        }

        composeRule.onNodeWithTag("inline_voice_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_camera_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_speaker_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_mic_toggle_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_settings_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_attach_button").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_prompt_input").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_close_button").assertIsDisplayed().performClick()
        assertTrue(closed)
    }

    @Test
    fun `assistant message displays rounded icon pills for copy, speak, and regenerate`() {
        var spoke = false
        var regenerated = false

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MarkdownAssistantContent(
                    text = "Olá! Aqui está uma resposta do Mimo.",
                    isStreaming = false,
                    isSpeakingThis = false,
                    showRegenerate = true,
                    onToggleSpeak = { spoke = true },
                    onRegenerate = { regenerated = true }
                )
            }
        }

        composeRule.onNodeWithTag("copy_message_button").assertIsDisplayed()
        composeRule.onNodeWithTag("speak_message_button").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("regenerate_message_button").assertIsDisplayed().performClick()
        assertTrue(spoke)
        assertTrue(regenerated)
    }

    @Test
    fun `history search screen groups by Hoje and Ontem and switches to clean search mode on focus`() {
        val nowMs = System.currentTimeMillis()
        val yesterdayMs = nowMs - 24L * 60L * 60L * 1000L
        val sampleConversations = listOf(
            Conversation(
                id = "c1",
                title = "Receita de café gelado",
                preview = "Passo a passo rápido",
                updatedAt = Timestamp(Date(nowMs))
            ),
            Conversation(
                id = "c2",
                title = "Estudo de Kotlin",
                preview = "Coroutines e Flow",
                updatedAt = Timestamp(Date(yesterdayMs))
            )
        )
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var query by remember { mutableStateOf("") }
                MimoSearchScreen(
                    conversationsState = DataUiState.Success(sampleConversations),
                    activeConversationId = "c2",
                    searchQuery = query,
                    onSearchChange = { query = it },
                    onSelectConversation = {},
                    onRenameConversation = { _, _ -> },
                    onTogglePinConversation = {},
                    onDeleteConversation = {}
                )
            }
        }

        // Idle History view shows centered title, date pills, and clean rows
        composeRule.onNodeWithTag("history_new_chat_button").assertDoesNotExist()
        composeRule.onNodeWithTag("history_header_title").assertIsDisplayed()
        composeRule.onNodeWithTag("history_search_bar_container").assertIsDisplayed()
        composeRule.onNodeWithTag("history_date_pill_Hoje").assertIsDisplayed()
        composeRule.onNodeWithTag("history_date_pill_Ontem").assertIsDisplayed()
        composeRule.onNodeWithText("Receita de café gelado").assertIsDisplayed()
        composeRule.onNodeWithText("Estudo de Kotlin").assertIsDisplayed()

        // Typing in search switches to focused search mode: hides title & date pills, shows circular X button
        composeRule.onNodeWithTag("global_search_input").performTextInput("Kotlin")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_header_title").assertDoesNotExist()
        composeRule.onNodeWithTag("history_search_close_button").assertIsDisplayed()
        composeRule.onNodeWithTag("history_date_pill_Hoje").assertDoesNotExist()
        composeRule.onNodeWithText("Estudo de Kotlin").assertIsDisplayed()
        composeRule.onNodeWithText("Receita de café gelado").assertDoesNotExist()

        // Closing search clears query and restores idle History view with date pills
        composeRule.onNodeWithTag("history_search_close_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("history_header_title").assertIsDisplayed()
        composeRule.onNodeWithTag("history_date_pill_Hoje").assertIsDisplayed()
    }

    @Test
    fun `settings screen has no top-left X close button and keeps user profile and working controls`() {
        var hapticsState = true
        var suggestionsState = true

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var prefs by remember { mutableStateOf(MimoLocalSettings()) }
                MimoSettingsScreen(
                    currentName = "Murilo",
                    userEmail = "murilo@gmail.com",
                    userPhotoUrl = null,
                    currentInstructions = "Seja objetivo",
                    currentMode = AssistantMode.GENERAL,
                    currentTheme = ThemeStyle.OBSIDIAN,
                    localSettings = prefs,
                    conversationCount = 4,
                    onSave = { _, _, _, _, updated ->
                        prefs = updated
                        hapticsState = updated.hapticsEnabled
                        suggestionsState = updated.showSuggestions
                    },
                    onTestVoice = {},
                    onClearHistory = {},
                    onSwitchGoogleAccount = {},
                    onSignOut = {}
                )
            }
        }

        composeRule.onNodeWithTag("settings_close_button").assertDoesNotExist()
        composeRule.onNodeWithTag("settings_search_input").assertIsDisplayed()
        composeRule.onNodeWithText("Murilo").assertIsDisplayed()
        composeRule.onNodeWithText("murilo@gmail.com").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_row_appearance").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_haptics").performClick()
        composeRule.onNodeWithTag("settings_show_suggestions").performClick()
        composeRule.onNodeWithTag("settings_row_personalize").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_switch_google_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_sign_out_button").performScrollTo().assertIsDisplayed()

        assertTrue(!hapticsState)
        assertTrue(!suggestionsState)
    }

    @Test
    fun `ai activity timeline card shows shape morph, magnifier during search, and completed collapsible timeline with Tarefa concluida`() {
        val isActiveState = mutableStateOf(true)
        val isSearchingState = mutableStateOf(false)

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                AiActivityThinkingCard(
                    activity = LiveAiActivity(
                        thoughtText = "Analisando requisitos do usuário passo a passo.",
                        searchQueries = if (isSearchingState.value) listOf("melhores jogos 2026") else emptyList(),
                        activeCommands = if (isSearchingState.value) listOf("google_search") else emptyList(),
                        isSearching = isSearchingState.value
                    ),
                    isActive = isActiveState.value,
                    isThinkModel = true
                )
            }
        }

        // Thinking mode shows morphing Circle -> Star -> Square animation + "Pensando" + real thought text
        composeRule.onNodeWithTag("ai_shape_morph_animation", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Pensando").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_real_thought_text").assertIsDisplayed()

        // Switching to Searching morphs animation into Magnifying Glass & displays search query
        isSearchingState.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_search_magnifier_animation", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Buscando online por melhores jogos 2026").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_google_search_row").assertIsDisplayed()

        // Stopping generation hides active animations and collapses into clean summary line (IMG_4585)
        isActiveState.value = false
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_search_magnifier_animation", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("ai_shape_morph_animation", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithTag("ai_thinking_summary_text", useUnmergedTree = true).assertIsDisplayed()

        // Expanding completed summary reveals timeline steps and "Tarefa concluída" (IMG_4584 / IMG_4587)
        composeRule.onNodeWithTag("ai_thinking_header_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_task_completed_row").assertIsDisplayed()
        composeRule.onNodeWithText("Tarefa concluída").assertIsDisplayed()
    }

    @Test
    fun `completed ai activity card stays visible and expandable even on direct replies without thought prose`() {
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                AiActivityThinkingCard(
                    activity = LiveAiActivity(
                        thoughtText = "",
                        activeCommands = listOf("Mimo Pro"),
                        thinkingDurationSeconds = 2
                    ),
                    isActive = false,
                    isThinkModel = false
                )
            }
        }

        composeRule.onNodeWithTag("ai_thinking_summary_text", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextContains("Pensou por 2s.")

        composeRule.onNodeWithTag("ai_thinking_header_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Using skill: Mimo Pro").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_task_completed_row").assertIsDisplayed()
        composeRule.onNodeWithText("Tarefa concluída").assertIsDisplayed()
    }

    @Test
    fun `html and large code blocks show copy and download buttons and pass suggested filename`() {
        var downloadedFileName = ""
        var downloadedCode = ""

        val htmlSample = """
            Aqui está a página HTML:
            ```html
            <!DOCTYPE html>
            <html><body><h1>Olá Mimo</h1></body></html>
            ```
        """.trimIndent()

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MarkdownAssistantContent(
                    text = htmlSample,
                    isStreaming = false,
                    onDownloadCode = { name, code ->
                        downloadedFileName = name
                        downloadedCode = code
                    }
                )
            }
        }

        composeRule.onNodeWithTag("code_block_card").assertIsDisplayed()
        composeRule.onNodeWithTag("copy_code_button").assertIsDisplayed()
        composeRule.onNodeWithTag("download_code_button").assertIsDisplayed().performClick()
        assertEquals("mimo_codigo.html", downloadedFileName)
        assertTrue(downloadedCode.contains("<h1>Olá Mimo</h1>"))
    }

    @Test
    fun `long pressing user message reveals backgroundless Editar and Tentar novamente actions`() {
        var resent = false
        var editedValue = ""

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                UserMessageBubble(
                    message = ChatMessage(id = "u1", role = "user", text = "Explique Kotlin"),
                    actionsEnabled = true,
                    onEditConfirm = { editedValue = it },
                    onResend = { resent = true }
                )
            }
        }

        composeRule.onNodeWithTag("user_msg_edit_button").assertDoesNotExist()
        composeRule.onNodeWithTag("user_msg_resend_button").assertDoesNotExist()

        // Long press reveals Editar & Tentar novamente
        composeRule.onNodeWithTag("user_message_bubble").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_msg_edit_button").assertIsDisplayed()
        composeRule.onNodeWithTag("user_msg_resend_button").assertIsDisplayed().performClick()
        assertTrue(resent)

        // Long press again -> tap Editar -> submit edited text
        composeRule.onNodeWithTag("user_message_bubble").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_msg_edit_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("user_msg_edit_input").performTextReplacement("Explique Kotlin rápido")
        composeRule.onNodeWithTag("user_msg_edit_confirm").performClick()
        assertEquals("Explique Kotlin rápido", editedValue)
    }

    @Test
    fun `settings Perfil and Personalizar o Mimo open full-screen sub-pages matching reference layouts`() {
        var savedStyle = ResponseStyle.DEFAULT

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var prefs by remember { mutableStateOf(MimoLocalSettings()) }
                MimoSettingsScreen(
                    currentName = "Murilo",
                    userEmail = "murilo@gmail.com",
                    userPhotoUrl = null,
                    currentInstructions = "",
                    currentMode = AssistantMode.GENERAL,
                    currentTheme = ThemeStyle.OBSIDIAN,
                    localSettings = prefs,
                    conversationCount = 3,
                    onSave = { _, _, _, _, updated ->
                        prefs = updated
                        savedStyle = updated.responseStyle
                    },
                    onTestVoice = {},
                    onClearHistory = {},
                    onSwitchGoogleAccount = {},
                    onSignOut = {}
                )
            }
        }

        // Open Perfil full-screen sub-page (IMG_4578)
        composeRule.onNodeWithTag("settings_profile_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_profile_subpage").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_edit_photo_button").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_name_input").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_lastname_input").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_birth_year_row").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("profile_manage_account_row").performScrollTo().assertIsDisplayed()

        // Navigate back to main settings
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()

        // Open Personalizar o Mimo full-screen sub-page (IMG_4579 & IMG_4580)
        composeRule.onNodeWithTag("settings_row_personalize").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_personalize_subpage").assertIsDisplayed()
        composeRule.onNodeWithTag("personalize_style_selector").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // All 6 styles from IMG_4580 are shown
        composeRule.onNodeWithTag("style_option_default").assertIsDisplayed()
        composeRule.onNodeWithTag("style_option_custom").assertIsDisplayed()
        composeRule.onNodeWithTag("style_option_concise").assertIsDisplayed()
        composeRule.onNodeWithTag("style_option_formal").assertIsDisplayed()
        composeRule.onNodeWithTag("style_option_tutor").assertIsDisplayed()
        composeRule.onNodeWithTag("style_option_comprehensive").assertIsDisplayed()

        // Pick Tutor and save
        composeRule.onNodeWithTag("style_option_tutor").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("personalize_save_button").performClick()
        composeRule.waitForIdle()
        assertEquals(ResponseStyle.TUTOR, savedStyle)
    }

    @Test
    fun `markdown supports bold, italic, strikethrough, numbered lists, tables, and clickable links`() {
        val richSample = """
            ## Guia Rápido
            Texto **em negrito**, *em itálico*, ***negrito itálico*** e ~~riscado~~.
            1. Primeiro item com link [Android Docs](https://developer.android.com)
            2. Segundo item com link direto https://kotlinlang.org

            | Recurso | Status |
            | --- | --- |
            | Markdown | Ativo |
        """.trimIndent()

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MarkdownAssistantContent(
                    text = richSample,
                    isStreaming = false
                )
            }
        }

        composeRule.onNodeWithText("Guia Rápido").assertIsDisplayed()
        composeRule.onNodeWithText("Texto em negrito, em itálico, negrito itálico e riscado.").assertIsDisplayed()
        composeRule.onNodeWithText("Primeiro item com link Android Docs").assertIsDisplayed()
        composeRule.onNodeWithText("Segundo item com link direto https://kotlinlang.org").assertIsDisplayed()
        composeRule.onNodeWithTag("markdown_table_card").assertIsDisplayed()
    }

    @Test
    fun `image generation shows particle matrix animation card and generated image card includes Baixar imagem button`() {
        var downloaded = false
        val sampleBitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val generatedItem = GeneratedImageItem(
            id = "img1",
            prompt = "Gera imagem de um gato astronauta",
            bitmap = sampleBitmap
        )

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    GeneratingImageMatrixCard(
                        state = GenerationState.GeneratingImage(
                            prompt = "Gera imagem de um gato astronauta",
                            stageLabel = "Gerando imagem em alta qualidade..."
                        )
                    )
                    GeneratedImageResultCard(
                        item = generatedItem,
                        onDownloadImage = { downloaded = true }
                    )
                }
            }
        }

        composeRule.onNodeWithTag("generating_image_matrix_card").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_image_gen_animation", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithTag("generating_image_particle_matrix").assertIsDisplayed()
        composeRule.onNodeWithTag("generated_image_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("download_generated_image_button").performScrollTo().assertIsDisplayed().performClick()
        assertTrue(downloaded)
    }

    @Test
    fun `ai repository detects natural language image generation, editing, and Gemini directives accurately`() {
        val repo = AiRepository()
        assertTrue(repo.detectImageGenerationIntent("Gera imagem de um castelo futurista"))
        assertTrue(repo.detectImageGenerationIntent("Crie uma foto realista de café gelado"))
        assertTrue(repo.detectImageGenerationIntent("Quero uma imagem de um gato astronauta"))
        assertTrue(repo.detectImageGenerationIntent("Desenha um dragão neon"))
        assertTrue(repo.detectImageGenerationIntent("Generate an image of a sunset mountain"))
        assertTrue(repo.detectImageGenerationIntent("Transforma essa foto em estilo anime", hasAttachedImage = true))
        assertFalse(repo.detectImageGenerationIntent("Como funciona gerar imagem com IA?"))
        assertFalse(repo.detectImageGenerationIntent("Me ajude a estudar Kotlin"))
        assertEquals(
            "a cinematic silver-haired samurai under cherry blossoms",
            repo.extractImageGenerationDirective("[GERAR_IMAGEM: a cinematic silver-haired samurai under cherry blossoms]")
        )
    }

    @Test
    fun `settings sub-pages use iOS toggle switch and sliding segmented controls cleanly`() {
        var savedTheme = ThemeStyle.OBSIDIAN
        var savedMode = AssistantMode.GENERAL
        var savedRate = 1.04f
        var savedAutoSpeak = false

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                var mode by remember { mutableStateOf(AssistantMode.GENERAL) }
                var theme by remember { mutableStateOf(ThemeStyle.OBSIDIAN) }
                var prefs by remember { mutableStateOf(MimoLocalSettings()) }
                MimoSettingsScreen(
                    currentName = "Murilo",
                    userEmail = "murilo@gmail.com",
                    userPhotoUrl = null,
                    currentInstructions = "",
                    currentMode = mode,
                    currentTheme = theme,
                    localSettings = prefs,
                    conversationCount = 2,
                    onSave = { _, _, newMode, newTheme, updated ->
                        mode = newMode
                        theme = newTheme
                        prefs = updated
                        savedTheme = newTheme
                        savedMode = newMode
                        savedRate = updated.voiceRate
                        savedAutoSpeak = updated.autoSpeakReplies
                    },
                    onTestVoice = {},
                    onClearHistory = {},
                    onSwitchGoogleAccount = {},
                    onSignOut = {}
                )
            }
        }

        // Appearance iOS segmented control
        composeRule.onNodeWithTag("settings_row_appearance").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("appearance_segmented_control").assertIsDisplayed()
        composeRule.onNodeWithTag("theme_cobalt_card").performClick()
        composeRule.waitForIdle()
        assertEquals(ThemeStyle.COBALT, savedTheme)
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()

        // Voice iOS toggle switch + speed segmented control
        composeRule.onNodeWithTag("settings_row_voice").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_auto_speak").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("voice_rate_segmented_control").assertIsDisplayed()
        composeRule.onNodeWithTag("voice_rate_1_2x").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Salvar voz").assertDoesNotExist() // Icon-only button
        composeRule.onNodeWithTag("settings_test_voice").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_subpage_back").performClick()
        composeRule.waitForIdle()

        // Default model iOS segmented control
        composeRule.onNodeWithTag("settings_row_model").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("default_model_segmented_control").assertIsDisplayed()
        composeRule.onNodeWithTag("default_model_option_study").performClick()
        composeRule.waitForIdle()
        assertEquals(AssistantMode.STUDY, savedMode)
        // Voice rate/autoSpeak untouched on back without tapping check, so assert saved defaults remain accessible
        assertEquals(1.04f, savedRate, 0.01f)
        assertFalse(savedAutoSpeak)
    }

    @Test
    fun `ai repository parses Google Search grounding site domains and favicons including vertex redirect URIs`() {
        val repo = AiRepository()
        assertTrue(repo.detectSearchIntent("Pesquisa jogos de Nextbot no Roblox"))
        assertTrue(repo.detectSearchIntent("Quais as notícias de hoje?"))
        assertFalse(repo.detectSearchIntent("Oi tudo bem"))

        val redirectSource = repo.parseWebSearchSource(
            rawTitle = "roblox.com",
            rawDomain = null,
            rawUri = "https://vertexaisearch.cloud.google.com/grounding-api-redirect/abc123"
        )
        assertEquals("roblox.com", redirectSource?.domain)
        assertEquals("https://www.google.com/s2/favicons?domain=roblox.com&sz=64", redirectSource?.faviconUrl)

        val domainHintSource = repo.parseWebSearchSource(
            rawTitle = "Nextbots Brasil Wiki",
            rawDomain = "www.fandom.com",
            rawUri = "https://vertexaisearch.cloud.google.com/grounding-api-redirect/xyz"
        )
        assertEquals("fandom.com", domainHintSource?.domain)
        assertEquals("Nextbots Brasil Wiki", domainHintSource?.title)
        assertEquals("https://www.google.com/s2/favicons?domain=fandom.com&sz=64", domainHintSource?.faviconUrl)
    }

    @Test
    fun `ai activity timeline shows Google Search row, site logos strip when collapsed, and site source rows when expanded`() {
        val sources = listOf(
            WebSearchSource(
                title = "Nextbots Brasil - Roblox",
                domain = "roblox.com",
                uri = "https://www.roblox.com",
                faviconUrl = "https://www.google.com/s2/favicons?domain=roblox.com&sz=64"
            ),
            WebSearchSource(
                title = "Fandom Wiki",
                domain = "fandom.com",
                uri = "https://www.fandom.com",
                faviconUrl = "https://www.google.com/s2/favicons?domain=fandom.com&sz=64"
            )
        )

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                AiActivityThinkingCard(
                    activity = LiveAiActivity(
                        thoughtText = "Pesquisei jogos de Nextbot baseados em memes brasileiros.",
                        searchQueries = listOf("Nextbot Brasil"),
                        webSources = sources,
                        activeCommands = listOf("google_search"),
                        isSearching = false,
                        thinkingDurationSeconds = 3
                    ),
                    isActive = false,
                    isThinkModel = false
                )
            }
        }

        // Collapsed completed search still shows the site favicon strip ("2 fontes")
        composeRule.onNodeWithTag("ai_web_source_favicons_strip").assertIsDisplayed()
        composeRule.onNodeWithText("2 fontes").assertIsDisplayed()

        // Tapping the strip expands the timeline with Google Search & consulted websites
        composeRule.onNodeWithTag("ai_web_source_favicons_strip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Buscando online por Nextbot Brasil").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_google_search_row").assertIsDisplayed()
        composeRule.onNodeWithText("Nextbots Brasil - Roblox").assertIsDisplayed()
        composeRule.onNodeWithText("Fandom Wiki").assertIsDisplayed()
        composeRule.onNodeWithTag("ai_task_completed_row").assertIsDisplayed()
    }

    @Test
    fun `ai repository extracts og_image and twitter_image reference photos cleanly from HTML`() {
        val repo = AiRepository()
        val fallbackSource = WebSearchSource(
            title = "Nextbots Brasil",
            domain = "roblox.com",
            uri = "https://www.roblox.com/games/123/Nextbots-Brasil",
            faviconUrl = "https://www.google.com/s2/favicons?domain=roblox.com&sz=64"
        )

        val htmlOg = """
            <html><head>
              <meta property="og:site_name" content="Roblox" />
              <meta property="og:title" content="Nextbots Brasil no Roblox | Roblox" />
              <meta property="og:image" content="https://tr.rbxcdn.com/banner.jpg?w=768&amp;h=432" />
            </head></html>
        """.trimIndent()

        val photo = repo.parseReferencePhotoFromHtml(
            html = htmlOg,
            pageUrl = "https://www.roblox.com/pt/games/100095010102847/Nextbots-Brasil",
            fallbackSource = fallbackSource,
            fallbackCaption = "Nextbots Brasil"
        )
        assertEquals("https://tr.rbxcdn.com/banner.jpg?w=768&h=432", photo?.imageUrl)
        assertEquals("Nextbots Brasil no Roblox", photo?.caption)
        assertEquals("Roblox", photo?.sourceName)
        assertEquals("https://www.roblox.com/pt/games/100095010102847/Nextbots-Brasil", photo?.sourceUrl)

        val htmlTwitterReversed = """
            <html><head>
              <meta content="/assets/hero.png" name="twitter:image" />
            </head></html>
        """.trimIndent()
        val twitterPhoto = repo.parseReferencePhotoFromHtml(
            html = htmlTwitterReversed,
            pageUrl = "https://www.fandom.com/wiki/Nextbots",
            fallbackSource = fallbackSource.copy(domain = "fandom.com", title = "Nextbots Wiki"),
            fallbackCaption = "Nextbots"
        )
        assertEquals("https://www.fandom.com/assets/hero.png", twitterPhoto?.imageUrl)
        assertEquals("Fandom", twitterPhoto?.sourceName)
    }

    @Test
    fun `chat photo with source renders rounded banner and centered italic caption with clickable source`() {
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                ChatPhotoWithSource(
                    imageUrl = "https://tr.rbxcdn.com/sample-banner.jpg",
                    caption = "Nextbots Brasil no Roblox",
                    sourceName = "Roblox",
                    sourceUrl = "https://www.roblox.com/pt/games/100095010102847/Nextbots-Brasil"
                )
            }
        }

        composeRule.onNodeWithTag("chat_photo_with_source").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_photo_caption")
            .assertIsDisplayed()
            .assertTextContains("Nextbots Brasil no Roblox. Fonte: Roblox")
    }

    @Test
    fun `markdown renders inline FOTO_REF tag as ChatPhotoWithSource above answer prose`() {
        val sample = """
            [FOTO_REF: https://tr.rbxcdn.com/banner.jpg | Nextbots Brasil no Roblox | Roblox | https://www.roblox.com/pt/games/100095010102847/Nextbots-Brasil]
            **Nextbots Brasil** é um jogo de sobrevivência inspirado em memes brasileiros.
        """.trimIndent()

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MarkdownAssistantContent(text = sample, isStreaming = false)
            }
        }

        composeRule.onNodeWithTag("chat_photo_with_source").assertIsDisplayed()
        composeRule.onNodeWithTag("chat_photo_caption")
            .assertIsDisplayed()
            .assertTextContains("Nextbots Brasil no Roblox. Fonte: Roblox")
        composeRule.onNodeWithText("Nextbots Brasil é um jogo de sobrevivência inspirado em memes brasileiros.").assertIsDisplayed()
    }

    @Test
    fun `bottom bar elastic pill drag does not switch tab until finger release`() {
        val selectedEvents = mutableListOf<MimoTab>()
        var currentTab by mutableStateOf(MimoTab.CHAT)

        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MimoBottomBar(
                    selectedTab = currentTab,
                    onSelectTab = {
                        selectedEvents.add(it)
                        currentTab = it
                    }
                )
            }
        }

        // Press on Home (left), drag smoothly across Chats to Account (right) WITHOUT lifting
        composeRule.onNodeWithTag("bottom_bar_capsule").performTouchInput {
            val y = centerY
            down(Offset(width * 0.16f, y))
            moveTo(Offset(width * 0.50f, y))
            moveTo(Offset(width * 0.84f, y))
        }
        composeRule.waitForIdle()
        // Tab must NOT change while the finger is still down dragging the pill
        assertEquals(emptyList<MimoTab>(), selectedEvents)
        assertEquals(MimoTab.CHAT, currentTab)

        // Now lift finger -> snaps and selects ACCOUNT
        composeRule.onNodeWithTag("bottom_bar_capsule").performTouchInput {
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(MimoTab.ACCOUNT), selectedEvents)
        assertEquals(MimoTab.ACCOUNT, currentTab)
    }
}
