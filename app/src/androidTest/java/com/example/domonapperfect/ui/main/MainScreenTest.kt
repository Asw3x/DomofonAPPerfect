package com.example.domonapperfect.ui.main

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.domonapperfect.data.network.KeyResponse
import com.example.domonapperfect.theme.DomonapPerfectTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MainScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun doorCard_displaysCustomAndOriginalName_andHandlesOpenClick() {
        var opened = false
        val key = KeyResponse(
            id = "key-1",
            name = "Подъезд 1",
            doorId = "door-1"
        )

        composeTestRule.setContent {
            DomonapPerfectTheme {
                DoorCard(
                    key = key,
                    customName = "Главный вход",
                    isOpening = false,
                    isOpenButtonOnLeft = false,
                    onOpen = { opened = true },
                    onEdit = {},
                    onMoveUp = {},
                    onMoveDown = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Главный вход").assertIsDisplayed()
        composeTestRule.onNodeWithText("Оригинал: Подъезд 1").assertIsDisplayed()
        composeTestRule.onNodeWithText("Открыть").performClick()
        assertTrue(opened)
    }

    @Test
    fun doorCard_disablesOpenButtonWhileOpening() {
        val key = KeyResponse(
            id = "key-2",
            name = "Калитка",
            doorId = "door-2"
        )

        composeTestRule.setContent {
            DomonapPerfectTheme {
                DoorCard(
                    key = key,
                    customName = null,
                    isOpening = true,
                    isOpenButtonOnLeft = true,
                    onOpen = {},
                    onEdit = {},
                    onMoveUp = {},
                    onMoveDown = {}
                )
            }
        }

        composeTestRule.onNodeWithText("Калитка").assertIsDisplayed()
        composeTestRule.onNodeWithText("Открыть").assertDoesNotExist()
    }
}
