package com.example.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MimoAvailabilityTest {
    @Test fun exhaustedBalanceTakesPriorityOverProviderOutage() {
        val balance = CreditBalance(false, false, 0, 0, 0L, providerUnavailable = true)
        assertEquals("Seus créditos acabaram, esperar 24h para reiniciar", balance.limitMessage())
        assertEquals("O modelo está fora de serviço", MODEL_UNAVAILABLE)
    }

    @Test fun imageLimitDoesNotHideRemainingChatCredits() {
        assertTrue(CreditBalance(false, true, 5, 0, 0L).limitMessage().contains("Restam 5 créditos"))
    }
}
