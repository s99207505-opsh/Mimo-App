package com.example.data.repository

import com.example.data.model.AssistantMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreviewHistoryTest {
    @Test fun textPersistsAndDeleteCascades() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val first = PreviewHistory(app)
        val id = first.createConversationWithFirstMessage("guest","Teste",AssistantMode.STUDY,"Olá",false,null).getOrThrow()
        first.addMessageAndUpdateConversation("guest",id,"model","Oi",false,null,2,null).getOrThrow()
        val fresh = PreviewHistory(app)
        assertEquals(listOf("Olá","Oi"),fresh.observeMessages("guest",id).first().map { it.text })
        assertEquals(2L, fresh.observeConversations("guest").first().single().messageCount)
        fresh.deleteConversation("guest",id).getOrThrow()
        assertTrue(fresh.observeMessages("guest",id).first().isEmpty())
    }
}
