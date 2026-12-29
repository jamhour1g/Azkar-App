package com.azkar.ui.shell

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat

@OptIn(ExperimentalTestApi::class)
// TestBalloon generates the test entry point, but the IDE does not see that usage.
@Suppress("unused")
val ToastHostSuite by testSuite("The app toast") {
    test("simultaneous messages occupy separate rows and keep their own actions") {
        val state = previewAzkarAppState()
        val clicks = mutableListOf<Long>()
        listOf(1L, 2L).forEach { id ->
            state.toasts += ToastMessage(id, "Event $id", "Open details", NotificationPriority.LOW) { clicks.add(id) }
        }
        runSkikoComposeUiTest {
            setContent { AzkarTheme { ToastHost(state) } }
            waitForIdle()
            val first = onNodeWithText("Event 1").assertIsDisplayed()
            val second = onNodeWithText("Event 2").assertIsDisplayed()
            val firstBottom = first.fetchSemanticsNode().boundsInRoot.bottom
            assertThat(firstBottom).isLessThan(second.fetchSemanticsNode().boundsInRoot.top)
            second.performClick()
            waitForIdle()
            first.assertIsDisplayed().performClick()
        }
        assertThat(clicks).containsExactly(2L, 1L)
    }

    test("clicking an actionable toast invokes its action") {
        var clicks = 0
        val state = previewAzkarAppState()
        state.toasts +=
            ToastMessage(
                id = 1L,
                title = "Update available",
                message = "Open Settings to review the update.",
                priority = NotificationPriority.HIGH,
                onClick = { clicks++ },
            )

        runSkikoComposeUiTest {
            setContent {
                AzkarTheme {
                    ToastHost(state)
                }
            }
            waitForIdle()
            onNodeWithText("Update available").assertIsDisplayed().performClick()
        }

        assertThat(clicks).isEqualTo(1)
    }
}
