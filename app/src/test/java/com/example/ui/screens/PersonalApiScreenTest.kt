package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.*
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.SideEffect
import com.example.data.model.*
import org.robolectric.annotation.GraphicsMode
import com.example.ui.theme.MimoTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class PersonalApiScreenTest {
    @get:Rule val compose = createComposeRule()

    private lateinit var root: View

    private fun capture(name: String, dialog: Boolean = false) {
        if (!java.lang.Boolean.getBoolean("mimo.previews")) return
        compose.waitForIdle()
        compose.runOnIdle {
            val view: View = if (dialog) checkNotNull(ShadowDialog.getLatestDialog()?.window).decorView else root
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.rgb(13,13,15))
            view.draw(Canvas(bitmap))
            val target = File("build/outputs/mimo-previews/$name.png")
            target.parentFile?.mkdirs()
            target.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) }
        }
    }

    @Test fun guestSeesFourSlotsAndTwoDefaults() {
        compose.setContent {
            val current = LocalView.current
            SideEffect { root = current }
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
        capture("settings")
        row.performClick()
        compose.waitUntil(10000) { compose.onAllNodesWithText("Adicionar").fetchSemanticsNodes().size==4 }
        capture("slots",true)
        compose.onNodeWithText("Texto 1").assertExists()
        compose.onNodeWithText("Texto 2").assertExists()
        compose.onNodeWithText("Imagem 1").assertExists()
        compose.onNodeWithText("Imagem 2").assertExists()
        compose.onAllNodesWithText("Mimo · Gemini").assertCountEquals(2)
    }
}
