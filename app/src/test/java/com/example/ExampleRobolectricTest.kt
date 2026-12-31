package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name matches TaskPilot`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("TaskPilot", context.getString(R.string.app_name))
    }

    @Test
    fun `agent screen handles chat math permission flow and tab navigation`() {
        composeRule.waitForIdle()

        // Verify main Agent screen renders
        composeRule.onNodeWithTag("command_input_field").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tasks").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_routines").assertIsDisplayed()

        // Test live calculation via agent input
        composeRule.onNodeWithTag("command_input_field").performTextInput("25 * 4")
        composeRule.onNodeWithTag("send_command_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Result: 25 * 4 = 100", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Test permission-first task creation ("Haan, Kar Do" button)
        composeRule.onNodeWithTag("command_input_field").performTextInput("Add task: Buy bread")
        composeRule.onNodeWithTag("send_command_button").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Haan, Kar Do").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Haan, Kar Do").performScrollTo().performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Added task: Buy bread", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        // Navigate to Tasks tab and verify the approved task appears
        composeRule.onNodeWithTag("nav_tasks").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Buy bread", substring = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Buy bread", substring = true).assertIsDisplayed()

        // Navigate to Routines tab
        composeRule.onNodeWithTag("nav_routines").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Morning Launch").assertIsDisplayed()
    }
}
