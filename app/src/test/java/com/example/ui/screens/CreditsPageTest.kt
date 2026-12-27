package com.example.ui.screens

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.example.data.repository.CreditBalance
import com.example.data.model.ThemeStyle
import com.example.ui.theme.MimoTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w390dp-h800dp-xhdpi")
class CreditsPageTest {
    @get:Rule val compose = createComposeRule()

    @Test fun offlinePageStaysVisibleAndCanRecoverWithoutCode() {
        var calls=0
        var back=false
        compose.setContent {
            MimoTheme(themeStyle=ThemeStyle.OBSIDIAN) {
                CreditsPage(onBack={back=true},loadBalance={
                    if (++calls==1) error("offline")
                    CreditBalance(false,true,17,1,0)
                })
            }
        }
        compose.onNodeWithTag("credits_page").assertIsDisplayed()
        compose.onNodeWithText("Convite").assertDoesNotExist()
        compose.onNodeWithText("Tentar novamente").assertIsDisplayed().performClick()
        compose.onNodeWithText("17 de 20 créditos").assertIsDisplayed()
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.runOnIdle { check(back) }
    }
}
