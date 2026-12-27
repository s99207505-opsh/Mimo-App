package com.example.voice

import android.graphics.Bitmap
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.ui.screens.LiveControls
import com.example.ui.screens.LiveKeyCard
import com.example.ui.screens.scaleBitmapForLiveFrame
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveCamTest {
    @get:Rule val compose = createComposeRule()

    @Test fun setupAndMedia() {
        val setup = JSONObject(LiveCamProtocol.setup("test")).getJSONObject("setup")
        assertEquals("models/test", setup.getString("model"))
        assertTrue(setup.has("outputAudioTranscription"))
        val bytes = byteArrayOf(1, 2, 3)
        fun input(video: Boolean) = JSONObject(LiveCamProtocol.media(bytes, video)).getJSONObject("realtimeInput")
        assertEquals("audio/pcm;rate=16000", input(false).getJSONObject("audio").getString("mimeType"))
        assertEquals("image/jpeg", input(true).getJSONObject("video").getString("mimeType"))
        assertEquals("AQID", input(true).getJSONObject("video").getString("data"))
    }

    @Test fun serverEvents() {
        assertTrue(LiveCamProtocol.parse("""{"setupComplete":{}}""").ready)
        assertTrue(LiveCamProtocol.parse("""{"goAway":{}}""").ending)
        assertTrue(LiveCamProtocol.parse("""{"serverContent":{"interrupted":true}}""").interrupted)
        val event = LiveCamProtocol.parse("""{"serverContent":{
            "modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AQID"}}]},
            "outputTranscription":{"text":"Oi"},"turnComplete":true}}""")
        assertEquals("Oi", event.caption)
        assertTrue(event.complete)
        assertArrayEquals(byteArrayOf(1, 2, 3), event.audio.single())
    }

    @Test fun rotatedFramesRespectWidth() {
        val source = Bitmap.createBitmap(1280, 960, Bitmap.Config.ARGB_8888)
        val scaled = scaleBitmapForLiveFrame(source, 90)
        assertEquals(720, scaled.width)
        assertEquals(960, scaled.height)
    }

    @Test fun keyAndCaptionPreferences() {
        val context = RuntimeEnvironment.getApplication()
        val store = LiveCamApiKeyStore(context)
        store.key = " sample "
        store.captions = true
        assertEquals("sample", LiveCamApiKeyStore(context).key)
        assertTrue(LiveCamApiKeyStore(context).captions)
        store.key = ""
        assertEquals("", store.key)
    }

    @Test fun keyForm() {
        var saved by mutableStateOf("")
        var voice = false
        compose.setContent {
            LiveKeyCard(saved, Modifier, { saved = it; true }, { voice = true }, {})
        }
        compose.onNodeWithText("Salvar e conectar").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("sample")
        compose.onNodeWithText("Salvar e conectar").performClick()
        compose.runOnIdle { assertEquals("sample", saved) }
        compose.onNodeWithText("Apagar chave").performScrollTo().performClick()
        compose.onNodeWithText("Usar voz normal").performScrollTo().performClick()
        compose.runOnIdle { assertTrue(voice && saved.isEmpty()) }
    }

    @Test fun settingsCanSaveWithoutStartingVoice() {
        var saved = ""
        compose.setContent {
            LiveKeyCard("", Modifier, { saved = it; true }, null, {})
        }
        compose.onNodeWithText("Usar voz normal").assertDoesNotExist()
        compose.onNodeWithText("Salvar e conectar").assertDoesNotExist()
        compose.onNodeWithText("Salvar").assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("sample")
        compose.onNodeWithText("Salvar").performScrollTo().performClick()
        compose.runOnIdle { assertEquals("sample", saved) }
    }

    @Test fun controlsAndCaptions() {
        var show by mutableStateOf(false)
        val actions = mutableListOf<Int>()
        compose.setContent {
            LiveControls(LiveState(LiveStage.Speaking, "Olá"), show, true, false,
                { actions.add(1) }, { actions.add(2) }, { actions.add(3) }, { actions.add(4) })
        }
        compose.onNodeWithText("Olá").assertDoesNotExist()
        compose.runOnIdle { show = true }
        compose.onNodeWithText("Olá").assertIsDisplayed()
        listOf("Ligar ou desligar câmera", "Alternar câmera frontal ou traseira",
            "Pausar ou ativar microfone", "Encerrar Live Cam").forEach {
            compose.onNodeWithContentDescription(it).performClick()
        }
        compose.runOnIdle { assertEquals(listOf(1, 2, 3, 4), actions) }
    }
}
