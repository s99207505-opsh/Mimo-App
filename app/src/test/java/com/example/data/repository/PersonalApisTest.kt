package com.example.data.repository

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PersonalApisTest {
    @Test fun independentSlotsAndSharedDefaults() {
        val api = PersonalApi(AiProvider.GEMINI,"fake-private-key","gemini-3.8-flash")
        val image = api.copy(model="gemini-3.1-flash-image")
        val state = ApiState().save(ApiSlot.TEXT_1,api).save(ApiSlot.IMAGE_1,image)
            .save(ApiSlot.TEXT_2,api.copy(model="gemini-3.6-flash")).save(ApiSlot.IMAGE_2,image)
        assertEquals(4,state.saved.size)
        assertEquals(setOf(ApiSlot.TEXT_2,ApiSlot.IMAGE_2),state.active)
        assertEquals(api,state.select(false,ApiSlot.TEXT_1).selected(false))
        assertEquals(image,state.select(false,null).selected(true))
        assertNull(state.remove(ApiSlot.TEXT_2).selected(false))
        assertEquals(4,state.select(true,null).saved.size)
        assertTrue(runCatching { state.select(true,ApiSlot.TEXT_2) }.isFailure)
        assertFalse(state.toString().contains(api.key))
    }

    @Test fun supportedTypesAndNoArbitraryHost() {
        assertTrue(PersonalClient.accepts(AiProvider.OPENAI,"gpt-image-1.5",true))
        assertFalse(PersonalClient.accepts(AiProvider.OPENAI,"gpt-image-1.5",false))
        assertTrue(PersonalClient.accepts(AiProvider.OPENROUTER,"openai/gpt-5-mini",false))
        assertFalse(PersonalClient.accepts(AiProvider.GROQ,"gpt-image-1",true))
        assertFalse(PersonalClient.accepts(AiProvider.GEMINI,"gemini-../test",false))
        assertTrue(PersonalClient.accepts(AiProvider.GEMINI,"gemini-3.1-flash-lite-image",true))
    }

    @Test fun renderOnlyVisibleAnswer() {
        val gemini=JSONObject("""{"candidates":[{"content":{"parts":[{"thought":true,"text":"hidden"},{"text":"oi"}]}}]}""")
        val chat=JSONObject("""{"choices":[{"delta":{"content":"oi","reasoning_content":"hidden"}}]}""")
        assertEquals("oi",PersonalClient.visibleText(gemini,true))
        assertEquals("oi",PersonalClient.visibleText(chat,false))
    }
}
