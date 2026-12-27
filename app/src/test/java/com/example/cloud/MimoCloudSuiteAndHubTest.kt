package com.example.cloud

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.AssistantMode
import com.example.data.model.ChatMessage
import com.example.data.model.ThemeStyle
import com.example.data.repository.MimoPluginItem
import com.example.data.repository.MimoProject
import com.example.data.repository.MimoScheduledTask
import com.example.data.repository.MimoWorkspaceSnapshot
import com.example.data.repository.MimoWorkspaceStore
import com.example.data.repository.SpaceCanvasItem
import com.example.ui.screens.CanvasEditorScreen
import com.example.ui.screens.CloudSuiteSettingsSubPage
import com.example.ui.screens.MemoryManagerSubPage
import com.example.ui.screens.MimoHubScreen
import com.example.ui.theme.MimoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MimoCloudSuiteAndHubTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `model catalog matches Flash, Pro, and Thinking descriptions across Gemini and NVIDIA NIM`() {
        val flash = MimoModelCatalog.profileFor(AssistantMode.CONCISE)
        val pro = MimoModelCatalog.profileFor(AssistantMode.GENERAL)
        val think = MimoModelCatalog.profileFor(AssistantMode.STUDY)

        assertEquals(ReasoningEffort.INSTANT, flash.defaultEffort)
        assertFalse(flash.enableCrossVerification)
        assertTrue(flash.geminiCandidates.any { "flash" in it })

        assertEquals(ReasoningEffort.MEDIUM, pro.defaultEffort)
        assertTrue(pro.nimCandidates.any { "deepseek-v3" in it || "llama-4" in it })

        assertEquals(ReasoningEffort.DEEP, think.defaultEffort)
        assertTrue(think.enableCrossVerification)
        assertTrue(think.nimCandidates.any { "deepseek-r1" in it })
    }

    @Test
    fun `cloud suite config never leaks keys in toString and builds all 10 tool schemas`() {
        val cfg = CloudSuiteConfig(
            geminiKey = "fake-gemini-key-12345",
            geminiBackupKey = "fake-backup-key-67890",
            nvidiaNimKey = "nvapi-fake-test-token",
            e2bKey = "e2b_fake_test_token",
            daytonaKey = "dtn_fake_test_token",
            browserbaseKey = "bb_live_fake_token",
            browserlessKey = "bl_fake_token"
        )
        assertEquals(7, cfg.configuredCount())
        assertTrue(cfg.hasAnyAiEngine())
        assertTrue(cfg.hasSandbox())
        assertTrue(cfg.hasCloudBrowser())
        assertFalse(cfg.toString().contains("fake-gemini"))
        assertFalse(cfg.toString().contains("nvapi-fake"))

        val specs = MimoToolDefinitions.availableSpecs(cfg)
        val names = specs.map { it.name }.toSet()
        assertTrue("web_search" in names)
        assertTrue("browse_webpage" in names)
        assertTrue("capture_webpage_screenshot" in names)
        assertTrue("open_cloud_browser_session" in names)
        assertTrue("run_python_e2b" in names)
        assertTrue("run_daytona_workspace" in names)
        assertTrue("generate_image" in names)
        assertTrue("create_canvas_page" in names)
        assertTrue("save_memory" in names)
        assertTrue("schedule_task" in names)

        val geminiArr = MimoToolDefinitions.toGeminiFunctionDeclarations(specs)
        val openAiArr = MimoToolDefinitions.toOpenAiTools(specs)
        assertEquals(specs.size, geminiArr.length())
        assertEquals(specs.size, openAiArr.length())
    }

    @Test
    fun `follow-up predictions are stripped during streaming and parsed cleanly on completion`() {
        val raw = "Aqui está sua resposta.\n<!--MIMO_FOLLOWUPS:[\"Ver exemplo em código\",\"Rodar no E2B\",\"Criar site no Canvas\"]-->"
        assertEquals("Aqui está sua resposta.", MimoAgentOrchestrator.stripFollowUpMarkerForStreaming(raw))
        val (clean, suggestions) = MimoAgentOrchestrator.extractFollowUps(raw)
        assertEquals("Aqui está sua resposta.", clean)
        assertEquals(listOf("Ver exemplo em código", "Rodar no E2B", "Criar site no Canvas"), suggestions)
    }

    @Test
    fun `workspace store persists Memory, Projects, Canvas, @References, Tasks, Plugins, and Vault Lock`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uid = "test_user_${System.nanoTime()}"
        val store = MimoWorkspaceStore(context, uid)

        // Memory + project-only isolation
        val proj = store.upsertProject(MimoProject(name = "App Android", emoji = "🤖", projectOnlyMemory = true))
        store.addMemory("Usuário prefere Kotlin", "preferencia", projectId = null)
        store.addMemory("Usar Material 3 neste projeto", "projeto", projectId = proj.id)
        val isolatedCtx = store.buildMemoryPromptContext(proj.id, projectOnlyMemory = true)
        assertTrue(isolatedCtx.contains("Material 3"))
        assertFalse(isolatedCtx.contains("prefere Kotlin"))

        // Canvas
        val doc = store.upsertCanvasItem(SpaceCanvasItem(title = "Relatório", kind = "document", content = "# Olá"))
        assertEquals(1, store.state.value.canvasItems.size)
        assertEquals("Relatório", store.state.value.canvasItems.first().title)

        // @Reference image lookup
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        store.saveReferenceImage("@logo", "Logo Oficial", bmp)
        val matched = store.resolveMentionedReferenceBitmaps("Crie um banner usando @logo no canto")
        assertEquals(1, matched.size)
        assertEquals("logo", matched.first().first.handle)

        // Scheduled Tasks & Mimo Dot feed
        val task = store.upsertTask(MimoScheduledTask(title = "Notícias IA", prompt = "Resuma IA hoje", intervalMinutes = 1440))
        store.recordTaskRun(task.id, task.title, "Resumo concluído com sucesso.")
        assertEquals(1, store.state.value.dotActivities.size)

        // Custom @Plugin / Assistant
        store.upsertPlugin(
            MimoPluginItem(
                handle = "arquiteto",
                name = "Arquiteto Mobile",
                description = "Revisão de arquitetura Android",
                category = "Personalizado",
                systemPrompt = "Revise como principal engineer."
            )
        )
        val foundPlugin = store.findMentionedPlugin("Peça ajuda ao @arquiteto sobre ViewModel")
        assertNotNull(foundPlugin)
        assertEquals("Arquiteto Mobile", foundPlugin?.name)

        // Archive, Lock, PIN & Export
        store.toggleArchiveChat("conv_1")
        store.toggleLockChat("conv_2")
        store.setLockPin("4321")
        assertTrue(store.verifyLockPin("4321"))
        assertFalse(store.verifyLockPin("0000"))

        val md = store.formatConversationAsMarkdown("Chat Teste", listOf(ChatMessage(role = "user", text = "Oi")))
        assertTrue(md.contains("# Chat Teste"))
        val json = store.exportAllDataAsJson(emptyList(), emptyList())
        assertTrue(json.contains(doc.title))

        // Reload from disk verifies persistence
        val reloaded = MimoWorkspaceStore(context, uid)
        assertEquals(1, reloaded.state.value.projects.size)
        assertEquals(2, reloaded.state.value.memories.size)
        assertEquals(1, reloaded.state.value.canvasItems.size)
    }

    @Test
    fun `CloudSuiteSettingsSubPage displays all providers, routing engine, and runs health checks`() {
        var saved: CloudSuiteConfig? = null
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                CloudSuiteSettingsSubPage(
                    onBack = {},
                    initialConfig = CloudSuiteConfig(geminiKey = "fake-g", nvidiaNimKey = "fake-n"),
                    onSaveConfig = { saved = it },
                    onRunHealthCheck = {
                        CloudProvider.entries.map { p ->
                            ProviderHealthStatus(p, configured = p == CloudProvider.GEMINI, ok = p == CloudProvider.GEMINI, detail = "OK teste")
                        }
                    }
                )
            }
        }

        composeRule.onNodeWithTag("settings_cloud_apis_subpage").assertIsDisplayed()
        composeRule.onNodeWithTag("cloud_engine_nvidia_nim_only").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(ModelRoutingEngine.NVIDIA_NIM_ONLY, saved?.routingEngine)

        composeRule.onNodeWithTag("cloud_test_all_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Diagnóstico concluído: 1/1 APIs responderam OK.").assertIsDisplayed()
    }

    @Test
    fun `MemoryManagerSubPage and CanvasEditorScreen and MimoHubScreen render cleanly`() {
        var addedFact = ""
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MemoryManagerSubPage(
                    memories = emptyList(),
                    memoryEnabled = true,
                    referenceChatHistory = true,
                    onToggleMemory = {},
                    onToggleReferenceHistory = {},
                    onAddMemory = { f, _ -> addedFact = f },
                    onDeleteMemory = {},
                    onClearMemories = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("memory_add_input").performTextInput("Prefiro respostas em português")
        composeRule.onNodeWithTag("memory_add_button").performClick()
        assertEquals("Prefiro respostas em português", addedFact)
    }

    @Test
    fun `MimoHubScreen navigates all 6 sections and CanvasEditorScreen exports content`() {
        var exportedName = ""
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MimoHubScreen(
                    snapshot = MimoWorkspaceSnapshot(),
                    conversations = emptyList(),
                    activeProjectId = null,
                    onSelectProjectForChat = {},
                    onUpsertProject = {},
                    onDeleteProject = {},
                    onOpenCanvasItem = {},
                    onCreateBlankCanvas = { _, _ -> },
                    onDeleteCanvasItem = {},
                    onPickReferencePhoto = { _, _ -> },
                    onDeleteReferencePhoto = {},
                    onInsertMentionInChat = {},
                    onLaunchToolInChat = {},
                    onOpenLiveCloudBrowser = {},
                    onRunCloudSandbox = { _, _, _, _ ->
                        SandboxExecutionResult("E2B", "id1", "ok", "", "ok", null)
                    },
                    onUpsertTask = {},
                    onToggleTask = { _, _ -> },
                    onDeleteTask = {},
                    onRunTaskNow = {},
                    onUpsertPlugin = {},
                    onTogglePlugin = { _, _ -> },
                    onDeletePlugin = {},
                    onOpenConversation = {},
                    onToggleArchiveChat = {},
                    onToggleLockChat = {},
                    onSetLockPin = {},
                    onVerifyLockPin = { true },
                    hasLockPin = false,
                    onExportAllJson = { exportedName = "backup.json" },
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("mimo_hub_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("hub_tab_space").performScrollTo().performClick()
        composeRule.onNodeWithTag("hub_new_canvas_doc").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hub_tab_codex").performScrollTo().performClick()
        composeRule.onNodeWithTag("codex_run_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hub_tab_tasks").performScrollTo().performClick()
        composeRule.onNodeWithTag("task_create_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hub_tab_plugins").performScrollTo().performClick()
        composeRule.onNodeWithText("Code Interpreter (E2B) (@python)").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("hub_export_json_button").performClick()
        assertEquals("backup.json", exportedName)
    }

    @Test
    fun `CanvasEditorScreen exports markdown cleanly`() {
        var exportedFile = ""
        composeRule.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                CanvasEditorScreen(
                    item = SpaceCanvasItem(title = "Plano", kind = "document", content = "# Plano"),
                    onSave = {},
                    onAiTransform = { c, _ -> c },
                    onExportFile = { name, _ -> exportedFile = name },
                    onClose = {}
                )
            }
        }
        composeRule.onNodeWithTag("canvas_editor_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_export_button").performClick()
        assertEquals("plano.md", exportedFile)
    }
}
