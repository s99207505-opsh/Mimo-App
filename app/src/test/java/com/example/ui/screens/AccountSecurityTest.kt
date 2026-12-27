package com.example.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AccountSecurityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun exactCode() {
        assertTrue(isAuthenticatorCode("001234"))
        listOf("", "12345", "1234567", "12345x", " 12345", "１２３４５６").forEach {
            assertFalse(isAuthenticatorCode(it))
        }
    }

    @Test fun submitsAndClearsCode() {
        var sent = ""
        compose.setContent { AuthenticatorCode(false) { sent = it } }
        val submit = compose.onNodeWithText("Verificar código")
        submit.assertIsNotEnabled()
        compose.onNode(hasSetTextAction()).performTextInput("001234")
        submit.performClick()
        compose.runOnIdle { assertEquals("001234", sent) }
        submit.assertIsNotEnabled()
    }

    @Test fun guestCannotEnroll() {
        compose.setContent { AccountSecurityDialog {} }
        compose.onNodeWithText("Entre com sua conta Google", substring = true).assertExists()
        compose.onNodeWithText("Configurar autenticador").assertDoesNotExist()
        compose.onNodeWithText("Enviar link de confirmação").assertDoesNotExist()
    }
}
