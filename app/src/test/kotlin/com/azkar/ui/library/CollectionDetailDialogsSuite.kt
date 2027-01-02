package com.azkar.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.azkar.i18n.ENGLISH
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat

/** Exercises the desktop dialog panes through their Compose semantics. */
@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val CollectionDetailDialogsSuite by testSuite("Collection detail dialogs") {
    test("adding search matches keeps a checked row from another search") {
        val detail = detailWith(members = listOf(1L), additional = listOf(2L, 3L, 4L))
        detail.addPicker.open()

        detailDialogTest(content = { if (detail.addPicker.isOpen) AddRemembrancesContent(detail) }) {
            onNode(hasText("Remembrance 1") and isToggleable()).assertDoesNotExist()
            onNodeWithText("Add").assertIsNotEnabled()
            onNode(hasText("Remembrance 2") and isToggleable()).assertIsOff().performClick().assertIsOn()

            onNode(hasSetTextAction()).performTextReplacement("Remembrance 3")
            onNode(hasText("Remembrance 2") and isToggleable()).assertDoesNotExist()
            onNode(hasText("Remembrance 4") and isToggleable()).assertDoesNotExist()
            onNodeWithText("Select matches").performClick().assertIsNotEnabled()
            onNode(hasText("Remembrance 3") and isToggleable()).assertIsOn()
            onNodeWithText("2 selected").assertIsDisplayed()

            onNodeWithText("Add").assertIsEnabled().performClick()
            onNodeWithText("Add to Collection").assertDoesNotExist()
            runOnIdle {
                assertThat(detail.memberTiles().map { it.id }).containsExactly(1L, 2L, 3L)
            }
        }
    }

    test("clearing a selection with no visible matches disables Add and cancel resets the picker") {
        val detail = detailWith(members = listOf(1L), additional = listOf(2L, 3L))
        detail.addPicker.open()

        detailDialogTest(content = { if (detail.addPicker.isOpen) AddRemembrancesContent(detail) }) {
            onNodeWithText("Select All").performClick()
            onNodeWithText("2 selected").assertIsDisplayed()
            onNode(hasSetTextAction()).performTextReplacement("no matching passage")
            onNodeWithText("No remembrances found").assertIsDisplayed()
            onNodeWithText("Add").assertIsEnabled()

            onNodeWithText("Clear all").performClick()
            onNodeWithText("0 selected").assertIsDisplayed()
            onNodeWithText("Add").assertIsNotEnabled()
            onNode(hasSetTextAction()).performTextReplacement("Remembrance 2")
            onNode(hasText("Remembrance 2") and isToggleable()).performClick().assertIsOn()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Add to Collection").assertDoesNotExist()

            runOnIdle {
                assertThat(detail.addPicker.selected).isEmpty()
                assertThat(detail.addPicker.query).isEmpty()
                detail.addPicker.open()
            }
            onNode(hasText("Remembrance 2") and isToggleable()).assertIsOff()
            onNode(hasText("Remembrance 3") and isToggleable()).assertIsOff()
            onNodeWithText("Add").assertIsNotEnabled()
            runOnIdle {
                assertThat(detail.memberTiles().map { it.id }).containsExactly(1L)
            }
        }
    }

    test("the picker explains when the collection already contains the entire library") {
        val detail = detailWith(members = listOf(1L))
        detail.addPicker.open()

        detailDialogTest(content = { AddRemembrancesContent(detail) }) {
            onNodeWithText("Nothing left to add — this collection already holds everything.").assertIsDisplayed()
            onNodeWithText("Select All").assertDoesNotExist()
            onNodeWithText("Add").assertIsNotEnabled()
        }
    }

    test("bulk removal explains that passages stay in the library and cancel only dismisses") {
        var dismissals = 0
        var confirmations = 0

        detailDialogTest(
            content = {
                ConfirmRemovalContent(
                    count = 2,
                    onDismiss = { dismissals++ },
                    onConfirm = { confirmations++ },
                )
            },
        ) {
            onNodeWithText("Remove 2 remembrances from the collection? They will stay in your library.")
                .assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            runOnIdle {
                assertThat(dismissals).isEqualTo(1)
                assertThat(confirmations).isZero()
            }
        }
    }

    test("permanent deletion explains its scope and invokes only confirmation") {
        var dismissals = 0
        var confirmations = 0

        detailDialogTest(
            content = {
                ConfirmDeleteRemembranceContent(
                    onDismiss = { dismissals++ },
                    onConfirm = { confirmations++ },
                )
            },
        ) {
            onNodeWithText(
                "This permanently deletes the remembrance and removes it from every collection. This cannot be undone.",
            ).assertIsDisplayed()
            onNodeWithText("Delete Permanently").performClick()
            runOnIdle {
                assertThat(confirmations).isEqualTo(1)
                assertThat(dismissals).isZero()
            }
        }
    }
}

@OptIn(ExperimentalTestApi::class)
private fun detailDialogTest(
    content: @Composable () -> Unit,
    test: SkikoComposeUiTest.() -> Unit,
) {
    runSkikoComposeUiTest(size = Size(1440f, 900f), density = Density(1f)) {
        setContent { AzkarTheme(darkTheme = false, uiLocale = ENGLISH) { content() } }
        test()
    }
}
