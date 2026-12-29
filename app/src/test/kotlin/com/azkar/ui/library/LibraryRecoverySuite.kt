package com.azkar.ui.library

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.azkar.i18n.ENGLISH
import com.azkar.testing.withDesktopDejavu
import com.azkar.ui.components.SecondaryButton
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import dejavu.resetRecompositionCounts
import dejavu.setTrackedContent
import kotlinx.coroutines.CompletableDeferred
import org.assertj.core.api.Assertions.assertThat

@OptIn(ExperimentalTestApi::class)
private fun recoveryTest(
    scale: Float,
    body: SkikoComposeUiTest.() -> Unit,
) {
    withDesktopDejavu {
        runSkikoComposeUiTest(size = Size(720f, 740f), density = Density(1f, scale)) {
            resetRecompositionCounts()
            body()
        }
    }
}

@OptIn(ExperimentalTestApi::class)
val LibraryRecoverySuite by testSuite("Library keyboard recovery") {
    test("a failed shelf read offers retry instead of claiming the library is empty") {
        recoveryTest(1f) {
            val gateway = FakeCollectionsGateway(collections = listOf(customCollection(50L, "Dawn", emptyList())))
            gateway.failure = IllegalStateException("Read failed")
            setTrackedContent {
                val scope = rememberCoroutineScope()
                val catalogue = remember { CollectionsCatalogue(scope, ENGLISH, gateway, fakeCovers()) }
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    CollectionsScreen(
                        onOpenCollection = {},
                        onOpenRemembrance = {},
                        onManageTags = {},
                        showToast = { _, _, _ -> },
                        catalogue = catalogue,
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Failed to load library data.").assertExists()
            onNodeWithText("No collections yet").assertDoesNotExist()
            gateway.failure = null
            onNodeWithText("Try again").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("Dawn").assertExists()
            onNodeWithText("Try again").assertDoesNotExist()
        }
    }

    test("clearing an unsuccessful tag search returns to the list") {
        recoveryTest(1.45f) {
            setTrackedContent {
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    TagsSearchMissScreenPreview()
                }
            }
            waitForIdle()
            onNodeWithText("Clear search").performScrollTo().performClick()
            waitForIdle()
            onNodeWithText("Clear search").assertDoesNotExist()
            onNodeWithText("Daily").assertExists()
        }
    }

    test("a short empty state can scroll to its recovery action at double text size") {
        recoveryTest(2f) {
            var returned = false
            setTrackedContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    CollectionsEmptyState(
                        title = "Collection unavailable",
                        hint = "Return to your library to select another collection.",
                        modifier = Modifier.height(180.dp),
                    ) {
                        SecondaryButton("Return", onClick = { returned = true })
                    }
                }
            }
            waitForIdle()
            onNodeWithText("Return").performScrollTo().assertIsDisplayed().performClick()
            assertThat(returned).isTrue()
        }
    }

    test("a slow failed collection save restores the retry button and retains the draft") {
        recoveryTest(1.45f) {
            val gate = CompletableDeferred<Unit>()
            val gateway =
                FakeCollectionsGateway().apply {
                    createGate = gate
                    failure = IllegalStateException("disk full")
                }
            val draft =
                CollectionEditorDraft.create().apply {
                    updateName("Dawn")
                    updateDescription("Before sunrise")
                }
            var closed = 0
            setTrackedContent {
                val scope = rememberCoroutineScope()
                val catalogue = remember { CollectionsCatalogue(scope, ENGLISH, gateway, fakeCovers()) }
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    CollectionEditorDialog(
                        draft = draft,
                        environment = CollectionEditorEnvironment(null, emptyList()) { null },
                        initialStep = CollectionEditorStep.COVER,
                        onDismiss = { closed++ },
                        onConfirm = { it.save(catalogue, ENGLISH) { closed++ } },
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Create collection").performClick()
            waitForIdle()
            assertThat(draft.saving).isTrue()
            assertThat(closed).isZero()
            gate.complete(Unit)
            waitForIdle()
            assertThat(draft.description).isEqualTo("Before sunrise")
            gateway.failure = null
            onNodeWithText("Retry save").assertIsDisplayed().assertIsFocused().performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            assertThat(closed).isEqualTo(1)
            assertThat(gateway.collections.map { it.name }).containsExactly("Dawn")
        }
    }

    test("a dirty edit can return to the name field and leave without saving") {
        recoveryTest(1.45f) {
            val draft = CollectionEditorDraft.edit(customCollection(12L, "Dawn"))
            var closed = 0
            setTrackedContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    CollectionEditorDialog(
                        draft = draft,
                        environment = CollectionEditorEnvironment(null, emptyList()) { null },
                        onDismiss = { closed++ },
                        onConfirm = { error("Unexpected write") },
                    )
                }
            }
            waitForIdle()
            onNodeWithText("Dawn").assertIsFocused().performTextReplacement("Sunrise")
            onNodeWithText("Next").performClick()
            waitForIdle()
            onNodeWithText("Back").performClick()
            waitForIdle()
            onNodeWithText("Sunrise").assertIsFocused().performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertThat(closed).isEqualTo(1)
        }
    }

    test("Escape abandons a dirty tag rename at double text size") {
        recoveryTest(2f) {
            var closed = 0
            setTrackedContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    TagNameDialog(
                        title = "Rename tag",
                        initialName = "Morning",
                        confirmLabel = "Save",
                        onSubmit = { _, _ -> error("Unexpected rename") },
                        onDismiss = { closed++ },
                    )
                }
            }
            waitForIdle()
            val name = onNodeWithText("Morning")
            name.assertIsFocused().performTextReplacement("Evening")
            onNodeWithText("Evening").performKeyInput { pressKey(Key.Escape) }
            waitForIdle()
            assertThat(closed).isEqualTo(1)
        }
    }

    test("a short window keeps the reading action available through completion and return") {
        recoveryTest(1.45f) {
            val passages = listOf(remembrance(31L, "Long passage ".repeat(120)), remembrance(32L, "Last passage"))
            val gateway =
                FakeCollectionsGateway(
                    collections = listOf(customCollection(50L, "Dawn", passages)),
                    remembrances = passages,
                )
            var returned = false
            setTrackedContent {
                val scope = rememberCoroutineScope()
                val catalogue = remember { CollectionsCatalogue(scope, ENGLISH, gateway, fakeCovers()) }
                val reminders = remember { CollectionReminderState.empty() }
                AzkarTheme(darkTheme = true, uiLocale = ENGLISH) {
                    CollectionSessionScreen(
                        session = rememberCollectionSessionState(catalogue, 50L, reminders),
                        onBack = { returned = true },
                        onOpenRemembrance = {},
                        showToast = { _, _, _ -> },
                    )
                }
            }
            waitForIdle()
            val action = onNodeWithText("Mark as read")
            val firstBounds = action.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            action.performClick()
            waitForIdle()
            assertThat(action.assertIsDisplayed().fetchSemanticsNode().boundsInRoot).isEqualTo(firstBounds)
            action.performClick()
            waitForIdle()
            onNodeWithText("Finished").assertIsDisplayed()
            onNodeWithText("Back to Collections").performClick()
            assertThat(returned).isTrue()
            assertThat(gateway.progress.getValue(50L)).hasSize(2)
        }
    }

    test("returning from a passage preserves a mixed search and expanded results") {
        recoveryTest(1f) {
            val passages = (1L..12L).map { remembrance(it, "Dawn passage $it") }
            val gateway =
                FakeCollectionsGateway(
                    collections = listOf(customCollection(50L, "Dawn collection", passages)),
                    remembrances = passages,
                )
            var reader by mutableStateOf<Long?>(null)
            setTrackedContent {
                val scope = rememberCoroutineScope()
                val catalogue = remember { CollectionsCatalogue(scope, ENGLISH, gateway, fakeCovers()) }
                val holder = rememberSaveableStateHolder()
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    if (reader == null) {
                        holder.SaveableStateProvider("shelf") {
                            CollectionsScreen(
                                onOpenCollection = {},
                                onOpenRemembrance = { reader = it },
                                onManageTags = {},
                                showToast = { _, _, _ -> },
                                catalogue = catalogue,
                            )
                        }
                    } else {
                        SecondaryButton("Back to shelf", onClick = { reader = null })
                    }
                }
            }
            waitForIdle()
            onNode(hasSetTextAction()).performTextReplacement("Dawn")
            mainClock.advanceTimeBy(1000)
            waitForIdle()
            onNodeWithText("Dawn passage 12").assertDoesNotExist()
            onNodeWithText("Show more results")
                .performScrollTo()
                .performSemanticsAction(SemanticsActions.RequestFocus)
                .assertIsFocused()
                .performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            onNodeWithText("Dawn passage 12")
                .performScrollTo()
                .performSemanticsAction(SemanticsActions.RequestFocus)
                .assertIsFocused()
                .performKeyInput { pressKey(Key.Enter) }
            waitForIdle()
            assertThat(reader).isEqualTo(12L)
            onNodeWithText("Back to shelf").performClick()
            waitForIdle()
            onNodeWithText("Dawn").assertExists()
            onNodeWithText("Dawn passage 12").assertExists()
        }
    }
}
