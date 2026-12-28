package id.my.f1zz.yaama

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class FoundationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun mediaAndSettingsAvailableAtLaunch() {
        compose.onNodeWithContentDescription("Android media volume").assertIsDisplayed()
        compose.onNodeWithText("Settings").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("System").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Light").assertExists()
        compose.onNodeWithText("Dark").assertExists()
        compose.onNodeWithText("Playback diagnostics").performScrollTo().performClick()
        compose.onNodeWithText("Refresh").performScrollTo().assertIsDisplayed()
    }
}
