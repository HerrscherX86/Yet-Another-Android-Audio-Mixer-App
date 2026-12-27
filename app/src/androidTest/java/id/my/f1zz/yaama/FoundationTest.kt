package id.my.f1zz.yaama

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.Test

class FoundationTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchRequiresExplicitConnection() {
        compose.onNodeWithText(compose.activity.getString(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithText(compose.activity.getString(R.string.setup_reason))
            .performScrollTo().assertIsDisplayed()
    }
}
