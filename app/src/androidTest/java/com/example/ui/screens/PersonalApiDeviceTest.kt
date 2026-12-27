package com.example.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.model.*
import com.example.data.repository.ApiSlot
import com.example.ui.theme.MimoTheme
import org.junit.Rule
import org.junit.Test

class PersonalApiDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun textAndImageProviderMenus() {
        compose.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                androidx.compose.foundation.layout.Column { ApiEditor(ApiSlot.TEXT_1, null, false) {} }
            }
        }
        compose.onNodeWithText("Buscar modelos").assertIsNotEnabled()
        compose.onNodeWithText("Gemini", substring=true, ignoreCase=false).performClick()
        compose.onNodeWithText("Groq").assertExists()
        compose.onNodeWithText("OpenAI (GPT)").performClick()
        compose.onNodeWithText("https://api.openai.com/v1").assertExists()
    }

    @Test fun imageProviderMenu() {
        compose.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                androidx.compose.foundation.layout.Column { ApiEditor(ApiSlot.IMAGE_1, null, false) {} }
            }
        }
        compose.onNodeWithText("Gemini", substring=true).performClick()
        compose.onNodeWithText("Groq").assertDoesNotExist()
        compose.onNodeWithText("OpenAI (GPT)").assertExists()
    }

    @Test fun guestNavigatesBetweenApiEditors() {
        compose.setContent {
            MimoTheme(themeStyle = ThemeStyle.OBSIDIAN) {
                MimoSettingsScreen(currentName="Visitante",userPhotoUrl=null,
                    userEmail="Modo Prévia local (sem conta)",currentInstructions="",
                    currentMode=AssistantMode.GENERAL,currentTheme=ThemeStyle.OBSIDIAN,
                    localSettings=MimoLocalSettings(),conversationCount=0,
                    onSave={_,_,_,_,_->},onTestVoice={},onClearHistory={},onSignOut={})
            }
        }
        val row = compose.onNodeWithTag("settings_personal_apis")
        row.performScrollTo()
        row.performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Adicionar").fetchSemanticsNodes().size==4 }
        compose.onAllNodesWithText("Adicionar")[0].performClick()
        compose.onNodeWithText("Buscar modelos").assertIsNotEnabled()
        compose.onNodeWithText("Voltar").performClick()
        compose.onAllNodesWithText("Adicionar")[2].performScrollTo().performClick()
        compose.onNodeWithText("Imagem 1").assertExists()
    }
}
