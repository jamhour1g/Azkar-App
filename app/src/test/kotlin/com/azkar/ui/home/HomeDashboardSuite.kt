package com.azkar.ui.home

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.azkar.ui.preview.PREVIEW_COLLECTION_ID
import com.azkar.ui.preview.PreviewHomeGateway
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.preview.previewRailCards
import com.azkar.ui.shell.AzkarApp
import com.azkar.ui.shell.ThemePreference
import com.azkar.ui.shell.desktopShellTest
import de.infix.testBalloon.framework.core.testSuite

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val HomeDashboardSuite by testSuite("Home dashboard journeys") {
    test("a pinned collection opens in detail and View all opens the shelf from home") {
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        val morning = previewRailCards().first().copy(id = PREVIEW_COLLECTION_ID)
        desktopShellTest(
            homeGateway = PreviewHomeGateway(homeCollections = listOf(morning)),
            content = { AzkarApp(state) },
        ) {
            onNode(hasText("Morning Azkar") and hasClickAction()).performClick()

            onNodeWithText("All Collections").assertIsDisplayed().performClick()
            onNodeWithText("Today's Azkar").assertIsDisplayed()
            onNodeWithText("View all").performClick()

            onNodeWithText("My night route").assertIsDisplayed()
        }
    }

    test("the compact dashboard opens and dismisses fallback hadith details without a passage") {
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        val emptyHome = PreviewHomeGateway(favorites = emptyList(), dailyHadith = null, homeCollections = emptyList())
        desktopShellTest(homeGateway = emptyHome, size = Size(440f, 900f), content = { AzkarApp(state) }) {
            onNode(hasText("Today's Azkar") and hasClickAction()).performClick()

            onNodeWithText("Daily hadith details").assertIsDisplayed()
            onNodeWithContentDescription("Close").performClick()

            onNodeWithText("Daily hadith details").assertDoesNotExist()
            onNodeWithText("Today's Azkar").assertIsDisplayed()
        }
    }
}
