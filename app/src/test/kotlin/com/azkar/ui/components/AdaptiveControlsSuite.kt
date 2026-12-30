package com.azkar.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.azkar.i18n.ARABIC
import com.azkar.i18n.ENGLISH
import com.azkar.testing.withDesktopDejavu
import com.azkar.ui.library.CollectionsScreenContent
import com.azkar.ui.library.CollectionsState
import com.azkar.ui.library.TagRow
import com.azkar.ui.library.model.CollectionScope
import com.azkar.ui.library.previewTagSummary
import com.azkar.ui.preview.rememberPreviewCatalogue
import com.azkar.ui.theme.AzkarTheme
import com.azkar.ui.theme.LocalWindowSizeClass
import com.azkar.ui.theme.windowSizeClassFor
import de.infix.testBalloon.framework.core.testSuite
import dejavu.resetRecompositionCounts
import dejavu.setTrackedContent
import org.assertj.core.api.Assertions.assertThat

@OptIn(ExperimentalTestApi::class)
private fun compactTest(
    fontScale: Float = 1f,
    block: SkikoComposeUiTest.() -> Unit,
) {
    withDesktopDejavu {
        runSkikoComposeUiTest(size = Size(420f, 540f), density = Density(1f, fontScale)) {
            resetRecompositionCounts()
            block()
        }
    }
}

@OptIn(ExperimentalTestApi::class)
val AdaptiveControlsSuite by testSuite("Compact layouts and keyboard input") {
    test("a destructive dialog starts on cancel and supports forward and reverse keyboard navigation") {
        compactTest {
            var cancelled = 0
            var deleted = 0
            setTrackedContent {
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    AzkarDialog(onDismissRequest = { cancelled++ }) {
                        ConfirmAction(
                            title = "Delete collection?",
                            message = "Your passages will remain.",
                            confirmLabel = "Delete",
                            onDismiss = { cancelled++ },
                            onConfirm = { deleted++ },
                        )
                    }
                }
            }
            waitForIdle()
            val cancel = onNodeWithText("Cancel")
            val delete = onNodeWithText("Delete")
            cancel.assertIsFocused().performKeyInput { pressKey(Key.Tab) }
            delete.assertIsFocused().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
            cancel.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            assertThat(cancelled).isEqualTo(1)
            assertThat(deleted).isEqualTo(0)
        }
    }

    test("closing a confirmation restores keyboard control to its opener") {
        compactTest {
            var opened by mutableIntStateOf(0)
            setTrackedContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    SecondaryButton(
                        text = "Open confirmation",
                        onClick = { opened++ },
                        modifier = Modifier.dialogInitialFocus(),
                    )
                    if (opened > 0) {
                        AzkarDialog(onDismissRequest = { opened = 0 }) {
                            ConfirmAction(
                                title = "Remove?",
                                message = "Remove this item?",
                                confirmLabel = "Remove",
                                onDismiss = { opened = 0 },
                                onConfirm = { error("Unexpected confirmation") },
                            )
                        }
                    }
                }
            }
            waitForIdle()
            val opener = onNodeWithText("Open confirmation")
            opener.assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            onNodeWithText("Cancel").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            opener.assertIsFocused()
            assertThat(opened).isZero()
        }
    }

    test("an empty shelf can clear hidden filters and keep the passage query") {
        compactTest {
            lateinit var shelf: CollectionsState
            setTrackedContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    val catalogue = rememberPreviewCatalogue()
                    val scope = rememberCoroutineScope()
                    shelf =
                        remember(catalogue, scope) {
                            CollectionsState(scope, catalogue, initialRemembranceQuery = "forgiveness").apply {
                                scopeFilter = CollectionScope.CUSTOM
                                labelFilter = 999L
                            }
                        }
                    CollectionsScreenContent(
                        state = shelf,
                        onOpenCollection = {},
                        onOpenRemembrance = {},
                        onManageTags = {},
                        showToast = { _, _, _ -> },
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Clear filters").performScrollTo().assertIsDisplayed().performClick()
            waitForIdle()
            assertThat(shelf.hasFilters).isFalse()
            assertThat(shelf.collectionQuery).isEqualTo("forgiveness")
            assertThat(shelf.searchGroups).isNotEmpty()
            onNodeWithText("No collections or remembrances found").assertDoesNotExist()
        }
    }

    test("a long dialog scrolls its body while the heading and actions stay in the window") {
        compactTest(fontScale = 1.4f) {
            var saves = 0
            setTrackedContent {
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    DialogFrame(
                        title = "Choose a reminder",
                        icon = AzkarIcons.Clock,
                        step = DialogStep(index = 1, count = 3),
                        actions = {
                            DialogButtons(
                                confirmLabel = "Save changes",
                                onDismiss = {},
                                onConfirm = { saves++ },
                                onBack = {},
                            )
                        },
                    ) {
                        repeat(30) { Text("Reminder $it") }
                    }
                }
            }
            waitForIdle()
            val before = onNodeWithText("Save changes").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            onNodeWithText("Reminder 29").performScrollTo().assertIsDisplayed()
            onNodeWithText("Choose a reminder").assertIsDisplayed()
            onNodeWithText("Back").assertIsDisplayed()
            val save = onNodeWithText("Save changes")
            assertThat(save.fetchSemanticsNode().boundsInRoot).isEqualTo(before)
            save.performClick()
            assertThat(saves).isEqualTo(1)
        }
    }

    test("invalid input shows a hint and leaving the field restores the saved time") {
        compactTest {
            val initial = 8 * 60 + 30
            var minute by mutableIntStateOf(initial)
            setTrackedContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    Column {
                        AzkarTimePicker(minuteOfDay = minute, onMinuteChange = { minute = it })
                        AzkarOutlinedField(
                            value = "",
                            onValueChange = {},
                            placeholder = "Other field",
                            modifier = Modifier.testTag("other"),
                        )
                    }
                }
            }
            waitForIdle()
            val formatted = AzkarClock.format(initial, ENGLISH)
            val field = onNodeWithText(formatted)
            field.performClick().performTextReplacement("29:61")
            waitForIdle()
            onNodeWithText("Enter a time like $formatted.").assertIsDisplayed()
            assertThat(minute).isEqualTo(initial)
            onNodeWithTag("other").performClick()
            waitForIdle()
            onNodeWithText(formatted).assertIsDisplayed().performClick().performTextReplacement("١٨:٤٥")
            waitForIdle()
            assertThat(minute).isEqualTo(18 * 60 + 45)
        }
    }

    test("Escape in keyboard time mode closes the dialog without changing the schedule") {
        compactTest(fontScale = 1.45f) {
            val writes = mutableListOf<Int>()
            setTrackedContent {
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    AzkarTimePicker(minuteOfDay = 8 * 60 + 30, onMinuteChange = { writes.add(it) })
                }
            }
            waitForIdle()
            onNodeWithContentDescription("Open the clock dial").performClick()
            onNodeWithContentDescription("Type time").assertIsDisplayed().performClick()
            waitForIdle()
            onNodeWithContentDescription("Use clock").assertIsDisplayed().performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            onNodeWithText("Choose a time").assertDoesNotExist()
            assertThat(writes).isEmpty()
        }
    }

    test("switching between the dial and keyboard preserves the time until confirmation") {
        compactTest {
            val writes = mutableListOf<Int>()
            setTrackedContent {
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    AzkarTimePicker(minuteOfDay = 8 * 60 + 30, onMinuteChange = { writes.add(it) })
                }
            }
            waitForIdle()
            onNodeWithContentDescription("Open the clock dial").performClick()
            onNodeWithText("Type time").assertIsDisplayed().performClick()
            onNodeWithText("Use clock").assertIsDisplayed().performClick()
            onNodeWithText("Cancel").performClick()
            waitForIdle()
            assertThat(writes).isEmpty()
            onNodeWithContentDescription("Open the clock dial").performClick()
            onNodeWithText("Set time").assertIsDisplayed().performClick()
            assertThat(writes).containsExactly(8 * 60 + 30)
        }
    }

    test("a tag with a date keeps its Arabic name and three reachable actions at narrow widths") {
        compactTest(fontScale = 1.4f) {
            val calls = mutableListOf<String>()
            setTrackedContent {
                AzkarTheme(darkTheme = true, uiLocale = ARABIC) {
                    CompositionLocalProvider(LocalWindowSizeClass provides windowSizeClassFor(420.dp, 540.dp)) {
                        TagRow(
                            tag = previewTagSummary("morning", collections = 1, remembrances = 52, added = true),
                            onRename = { calls.add("rename") },
                            onDelete = { calls.add("delete") },
                            onUsage = { calls.add("usage") },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            waitForIdle()
            val title = onNodeWithText("أذكار الصباح").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val usage = onNodeWithContentDescription("View usage").assertIsDisplayed()
            assertThat(title.left).isGreaterThanOrEqualTo(usage.fetchSemanticsNode().boundsInRoot.right)
            usage.performClick()
            onNodeWithContentDescription("Rename").assertIsDisplayed().performClick()
            onNodeWithContentDescription("Delete").assertIsDisplayed().performClick()
            assertThat(calls).containsExactly("usage", "rename", "delete")
        }
    }
}
