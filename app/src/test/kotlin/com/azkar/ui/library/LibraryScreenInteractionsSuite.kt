package com.azkar.ui.library

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.azkar.domain.model.RecitationProgress
import com.azkar.domain.notifications.QueueCadence
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.domain.notifications.ReminderQueueProgress
import com.azkar.i18n.ENGLISH
import com.azkar.ui.library.data.ReminderSources
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CompletableDeferred
import org.assertj.core.api.Assertions.assertThat
import java.time.DayOfWeek

@OptIn(ExperimentalTestApi::class)
val LibraryScreenInteractionsSuite by testSuite("Desktop library screen interactions") {
    test("shelf scope and label filters intersect and clear together") {
        val dawn = tag(10L, "Before sunrise")
        val gateway =
            FakeCollectionsGateway(
                collections =
                    listOf(
                        officialCollection(11L, "Morning readings", tags = setOf(dawn)),
                        customCollection(12L, "Evening readings"),
                    ),
            )
        val opened = mutableListOf<Long>()

        libraryScreenTest(gateway, onOpenCollection = { opened.add(it) }) {
            onNodeWithText("Morning readings").assertIsDisplayed()
            onNodeWithText("Evening readings").assertIsDisplayed()
            onNodeWithContentDescription("Filters and sorting").performClick()
            onNodeWithText("Name").performClick().assertIsSelected()
            onNodeWithText("Yours").performClick().assertIsSelected()
            onNode(hasText("Sort") and hasAnyAncestor(isPopup())).assertIsDisplayed()
            onNodeWithContentDescription("Filters and sorting").performClick()
            onNodeWithText("Morning readings").assertDoesNotExist()
            onNodeWithText("Evening readings").assertIsDisplayed()

            onNodeWithText("Before sunrise").performClick().assertIsSelected()
            onNodeWithText("Evening readings").assertDoesNotExist()
            onNodeWithText("Clear filters").performClick()
            onNode(hasText("Morning readings") and hasClickAction()).performClick()
            runOnIdle { assertThat(opened).containsExactly(11L) }
        }
    }

    test("search results can favorite, open, and schedule a passage") {
        val passage = remembrance(1L, "Dawn recitation")
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Daily readings", listOf(passage))),
                remembrances = listOf(passage),
            )
        val opened = mutableListOf<Long>()

        libraryScreenTest(gateway, onOpenRemembrance = { opened.add(it) }) {
            onNode(hasSetTextAction()).performTextReplacement("Dawn recitation")
            mainClock.advanceTimeBy(1000)
            val result = onNode(hasText("Dawn recitation") and hasClickAction() and !hasSetTextAction())
            result.assertIsDisplayed()
            onNodeWithContentDescription("Add to Favorites").performClick()
            onNodeWithContentDescription("Remove from Favorites").assertIsDisplayed()
            result.performClick()
            onNodeWithContentDescription("Add to reminders").performClick()
            onAllNodesWithContentDescription("Remove from reminders")[0].assertIsDisplayed()
            runOnIdle {
                assertThat(opened).containsExactly(1L)
                assertThat(gateway.favoriteWrites).containsExactly(1L to true)
                assertThat(gateway.reminderPicks).containsExactly(1L)
            }
        }
    }

    test("an empty continuous reminder queue opens from the library and omits the daily window") {
        libraryScreenTest(FakeCollectionsGateway()) {
            val emptyQueue = "Choose remembrances for your reminders"
            onNode(hasText(emptyQueue) and hasClickAction()).performClick()
            onNodeWithText("Upcoming reminders").assertIsDisplayed()
            onNode(hasText(emptyQueue) and hasAnyAncestor(isDialog())).assertIsDisplayed()
            onNodeWithText("Schedule").assertIsDisplayed()
            onNodeWithText("Window").assertDoesNotExist()
            onNodeWithContentDescription("Close").performClick()
            onNodeWithText("Upcoming reminders").assertDoesNotExist()
        }
    }

    test("the reminder dialog follows the active round and shows the interval schedule") {
        val passages = listOf(remembrance(1L, "First passage"), remembrance(2L, "Second passage"))
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Daily readings", passages)),
                remembrances = passages,
            )
        val sources =
            object : ReminderSources by FakeReminderSources(setOf(11L)) {
                override val queueConfig =
                    ReminderQueueConfig(
                        collectionIds = listOf(11L),
                        cadence = QueueCadence.INTERVAL,
                        activeDays = setOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY),
                    )
                override val queueProgress =
                    ReminderQueueProgress(cycleOrder = listOf(1L, 2L), nextIndex = 1)
            }

        libraryScreenTest(gateway, reminders = CollectionReminderState(sources)) {
            onNode(hasText("Next: Second passage") and hasClickAction()).performClick()
            val inDialog = hasAnyAncestor(isDialog())
            val second = onNode(hasText("Second passage") and inDialog).assertIsDisplayed().fetchSemanticsNode()
            val first = onNode(hasText("First passage") and inDialog).assertIsDisplayed().fetchSemanticsNode()
            assertThat(second.boundsInRoot.top).isLessThan(first.boundsInRoot.top)
            onNodeWithText("Mon · Fri").assertIsDisplayed()
            onNodeWithText("Window").assertIsDisplayed()
        }
    }

    test("an empty collection can add a passage and start a reading session") {
        val passage = remembrance(1L)
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Quiet readings")),
                remembrances = listOf(passage),
            )
        val sessions = mutableListOf<Long>()

        collectionDetailTest(gateway, onStartSession = { sessions.add(it) }) {
            onNodeWithText("This collection is empty").assertIsDisplayed()
            // The empty state repeats the header action as its first recovery button.
            onAllNodesWithText("Add to Collection")[1].performClick()
            onNode(hasText("Remembrance 1") and isToggleable()).performClick()
            onNodeWithText("Add").performClick()
            onNodeWithText("This collection is empty").assertDoesNotExist()
            onNodeWithText("Remembrance 1").assertIsDisplayed()
            onNodeWithText("Start").performClick()
            runOnIdle {
                assertThat(
                    gateway.collections
                        .single()
                        .members
                        .map { it.id },
                ).containsExactly(1L)
                assertThat(sessions).containsExactly(11L)
            }
        }
    }

    test("detail overflow cancels or confirms deletion while retaining the passage") {
        val passage = remembrance(1L)
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Quiet readings", members = listOf(passage))),
                remembrances = listOf(passage),
            )
        var backCount = 0

        collectionDetailTest(gateway, onBack = { backCount++ }) {
            val overflow =
                onNode(
                    hasContentDescription("More actions") and !hasAnyAncestor(hasTestTag("member-tile-1")),
                )
            // The detail header and each passage can both expose an overflow menu.
            overflow.performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("“Quiet readings” will be removed from your library. Its remembrances will be kept.")
                .assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Delete Collection?").assertDoesNotExist()
            runOnIdle {
                assertThat(backCount).isZero()
                assertThat(gateway.collections.map { it.id }).containsExactly(11L)
            }

            overflow.performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Delete Collection?").assertDoesNotExist()
            runOnIdle {
                assertThat(backCount).isEqualTo(1)
                assertThat(gateway.collections).isEmpty()
                assertThat(gateway.remembrances.map { it.id }).containsExactly(1L)
            }
        }
    }

    test("the shelf duplicates a collection and can delete the original independently") {
        val passage = remembrance(1L)
        val gateway = FakeCollectionsGateway(listOf(customCollection(11L, "Quiet readings", listOf(passage))))
        libraryScreenTest(gateway) {
            val inDialog = hasAnyAncestor(isDialog())
            onNodeWithContentDescription("More actions").performClick()
            onNodeWithText("Duplicate").performClick()
            onNodeWithText("Duplicate Collection").assertIsDisplayed()
            onNode(hasSetTextAction() and inDialog).performTextReplacement("Copied readings")
            onNodeWithText("Save").performClick()
            onNodeWithText("Copied readings").assertIsDisplayed()

            onNode(hasSetTextAction()).performTextReplacement("Quiet readings")
            mainClock.advanceTimeBy(1000)
            onNodeWithText("Copied readings").assertDoesNotExist()
            onNodeWithContentDescription("More actions").performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Delete Collection?").assertIsDisplayed()
            onNode(hasText("Delete") and inDialog).performClick()
            onNode(hasSetTextAction()).performTextReplacement("")
            onNodeWithText("Quiet readings").assertDoesNotExist()
            onNodeWithText("Copied readings").assertIsDisplayed()
            runOnIdle {
                val copy = gateway.collections.single()
                assertThat(copy.name).isEqualTo("Copied readings")
                assertThat(copy.members.map { it.id }).containsExactly(1L)
            }
        }
    }

    test("detail editing saves the new name and translation and clears existing tags") {
        val collection = customCollection(11L, "Quiet readings", tags = setOf(tag(10L, "Before sunrise")))
        val gateway = FakeCollectionsGateway(listOf(collection))
        collectionDetailTest(gateway) {
            onNodeWithContentDescription("More actions").performClick()
            onNodeWithText("Edit").performClick()
            onNodeWithText("Edit Collection").assertIsDisplayed()
            val fields = onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))
            fields[0].performTextReplacement("Evening readings")
            onNode(hasText("Arabic") and hasClickAction()).performClick()
            onNodeWithText("Name in Arabic").assertExists()
            fields[2].performTextReplacement("أذكار المساء")
            onNodeWithText("Next").performClick()
            onNodeWithText("Clear all").performClick()
            onNodeWithText("Next").performClick()
            onNodeWithText("Save").performClick()
            onNodeWithText("Evening readings").assertIsDisplayed()
            runOnIdle {
                val saved = gateway.collections.single()
                assertThat(saved.name).isEqualTo("Evening readings")
                assertThat(saved.tags).isEmpty()
                assertThat(saved.translations.values.map { it.name }).containsExactly("أذكار المساء")
            }
        }
    }

    test("detail member actions edit text, cancel removal, and distinguish removal from deletion") {
        val passage = remembrance(1L)
        val other = remembrance(2L)
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Quiet readings", listOf(passage, other))),
                remembrances = listOf(passage, other),
            )
        collectionDetailTest(gateway) {
            val first = onNode(hasContentDescription("More actions") and hasAnyAncestor(hasTestTag("member-tile-1")))
            onNode(hasContentDescription("Edit") and hasAnyAncestor(hasTestTag("member-tile-1"))).performClick()
            onNodeWithText("Edit this remembrance").assertIsDisplayed()
            onAllNodes(hasSetTextAction() and hasAnyAncestor(isDialog()))[1]
                .performTextReplacement("Revised passage")
            onNodeWithText("Save").performClick()
            onNodeWithText("Revised passage").assertIsDisplayed()

            first.performClick()
            onNodeWithText("Remove from collection").performClick()
            onNodeWithText("Cancel").performClick()
            onNodeWithText("Revised passage").assertIsDisplayed()
            first.performClick()
            onNodeWithText("Remove from collection").performClick()
            onNodeWithText("Remove").performClick()
            onNodeWithText("Revised passage").assertDoesNotExist()

            onNode(hasContentDescription("More actions") and hasAnyAncestor(hasTestTag("member-tile-2")))
                .performClick()
            onNodeWithText("Delete remembrance").performClick()
            onNodeWithText("Delete Permanently").performClick()
            onNodeWithText("This collection is empty").assertIsDisplayed()
            runOnIdle {
                assertThat(gateway.savedRemembrances.map { it.id }).containsExactly(1L)
                assertThat(gateway.remembrances.map { it.id }).containsExactly(1L)
                assertThat(gateway.collections.single().members).isEmpty()
            }
        }
    }

    test("a weighted collection exposes skip chance and can reset its recitation counts") {
        val passage = remembrance(1L)
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Quiet readings", listOf(passage))),
                remembrances = listOf(passage),
                progress = mapOf(11L to listOf(RecitationProgress(1L, 1, FixtureInstant))),
            )
        val chanceWrites = mutableListOf<Pair<Long, Int>>()
        val sources =
            object : ReminderSources by FakeReminderSources(setOf(11L)) {
                override val isWeighted = true

                override fun setDropChance(
                    collectionId: Long,
                    chance: Int,
                ) {
                    chanceWrites += collectionId to chance
                }
            }
        collectionDetailTest(gateway, reminders = CollectionReminderState(sources)) {
            onNodeWithText("Skip chance").assertIsDisplayed()
            onNodeWithContentDescription("More").performClick()
            onNodeWithContentDescription("Reset progress").performClick()
            onNode(hasText("Reset progress") and hasAnyAncestor(isDialog())).performClick()
            runOnIdle {
                assertThat(chanceWrites).containsExactly(11L to 1)
                assertThat(gateway.progress).isEmpty()
            }
        }
    }

    test("the detail empty state can create a remembrance in the library") {
        val gateway = FakeCollectionsGateway(listOf(customCollection(11L, "Quiet readings")))
        collectionDetailTest(gateway) {
            onAllNodesWithText("Create Remembrance")[1].performClick()
            onNodeWithText("Create New Remembrance").assertIsDisplayed()
            val inDialog = hasAnyAncestor(isDialog())
            onAllNodes(hasSetTextAction() and inDialog)[0].performTextReplacement("الحمد لله")
            onNode(hasText("Next") and inDialog).performClick()
            onNode(hasText("Next") and inDialog).performClick()
            onNode(hasText("Create Remembrance") and inDialog).performClick()
            onNodeWithText("Create New Remembrance").assertDoesNotExist()
            runOnIdle {
                assertThat(gateway.savedRemembrances).hasSize(1)
                assertThat(
                    gateway.remembrances
                        .single()
                        .translations.values
                        .map { it.translationPair.text },
                ).containsExactly("الحمد لله")
            }
        }
    }

    test("the detail menu can favorite and duplicate the current collection") {
        val gateway = FakeCollectionsGateway(listOf(customCollection(11L, "Quiet readings")))
        collectionDetailTest(gateway) {
            val overflow = onNodeWithContentDescription("More actions")
            overflow.performClick()
            onNode(hasText("Favorite") and hasAnyAncestor(isPopup())).performClick()
            overflow.performClick()
            onNodeWithText("Remove Favorite").assertIsDisplayed()
            onNodeWithText("Duplicate").performClick()
            onNodeWithText("Duplicate Collection").assertIsDisplayed()
            onNodeWithText("Save").performClick()
            onNodeWithText("Duplicate Collection").assertDoesNotExist()
            runOnIdle {
                assertThat(gateway.collections).hasSize(2)
                assertThat(gateway.collections.first().isFavorite).isTrue()
                assertThat(gateway.collections.last().isFavorite).isFalse()
            }
        }
    }

    test("the shelf shows loading until its first snapshot arrives") {
        val gateway = FakeCollectionsGateway(listOf(customCollection(11L, "Quiet readings")))
        gateway.readGates[1] = CompletableDeferred()
        libraryScreenTest(gateway) {
            onAllNodesWithText("Loading library...")[0].assertIsDisplayed()
            onNodeWithText("Quiet readings").assertDoesNotExist()
            runOnIdle { gateway.releaseRead(1) }
            onNodeWithText("Quiet readings").assertIsDisplayed()
            onNodeWithText("Loading library...").assertDoesNotExist()
        }
    }

    test("detail shows loading while waiting for its collection") {
        val gateway = FakeCollectionsGateway(listOf(customCollection(11L, "Quiet readings")))
        gateway.readGates[1] = CompletableDeferred()
        collectionDetailTest(gateway) {
            onAllNodesWithText("Loading library...")[0].assertIsDisplayed()
            onNodeWithText("That collection is gone").assertDoesNotExist()
            runOnIdle { gateway.releaseRead(1) }
            onNodeWithText("Quiet readings").assertIsDisplayed()
            onNodeWithText("Loading library...").assertDoesNotExist()
        }
    }

    test("a narrow shelf keeps remembrance search actions available") {
        val passage = remembrance(1L, "Dawn recitation")
        val gateway =
            FakeCollectionsGateway(
                collections = listOf(customCollection(11L, "Daily readings", listOf(passage))),
                remembrances = listOf(passage),
            )
        val opened = mutableListOf<Long>()
        libraryScreenTest(gateway, size = Size(360f, 900f), onOpenRemembrance = { opened.add(it) }) {
            onNode(hasSetTextAction()).performTextReplacement("Dawn recitation")
            mainClock.advanceTimeBy(1000)
            onNode(hasText("Dawn recitation") and hasClickAction() and !hasSetTextAction()).performClick()
            onNodeWithContentDescription("Add to Favorites").performClick()
            runOnIdle {
                assertThat(opened).containsExactly(1L)
                assertThat(gateway.favoriteWrites).containsExactly(1L to true)
            }
        }
    }

    test("canceling a suspended cover selection restores the generated cover controls") {
        val pickerResult = CompletableDeferred<String?>()
        val requestedTitles = mutableListOf<String>()
        libraryUiTest {
            setContent {
                AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                    val draft = remember { CollectionEditorDraft.create() }
                    CollectionEditorDialog(
                        draft = draft,
                        environment =
                            CollectionEditorEnvironment(
                                covers = null,
                                availableTags = emptyList(),
                                onPickCover = { title ->
                                    requestedTitles += title
                                    pickerResult.await()
                                },
                            ),
                        initialStep = CollectionEditorStep.COVER,
                        onDismiss = {},
                        onConfirm = {},
                    )
                }
            }
            onNodeWithText("Choose image…").performClick()
            onNodeWithText("Copying…").assertIsDisplayed()
            runOnIdle { pickerResult.complete(null) }
            onNodeWithText("Generated cover").assertIsDisplayed()
            onNodeWithText("Choose image…").assertIsDisplayed()
            onNodeWithText("Copying…").assertDoesNotExist()
            runOnIdle { assertThat(requestedTitles).containsExactly("Choose a cover image") }
        }
    }
}

@Composable
private fun LibraryFixture(
    gateway: FakeCollectionsGateway,
    content: @Composable (CollectionsCatalogue) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val catalogue = remember { CollectionsCatalogue(scope, ENGLISH, gateway, fakeCovers()) }
    AzkarTheme(darkTheme = false, uiLocale = ENGLISH) { content(catalogue) }
}

@OptIn(ExperimentalTestApi::class)
private fun libraryScreenTest(
    gateway: FakeCollectionsGateway,
    reminders: CollectionReminderState = CollectionReminderState.empty(),
    onOpenCollection: (Long) -> Unit = {},
    onOpenRemembrance: (Long) -> Unit = {},
    size: Size = Size(1440f, 900f),
    body: SkikoComposeUiTest.() -> Unit,
) {
    libraryUiTest(size) {
        setContent {
            LibraryFixture(gateway) { catalogue ->
                CollectionsScreen(
                    catalogue = catalogue,
                    reminders = reminders,
                    onOpenCollection = onOpenCollection,
                    onOpenRemembrance = onOpenRemembrance,
                    onManageTags = {},
                    showToast = { _, _, _ -> },
                )
            }
        }
        body()
    }
}

@OptIn(ExperimentalTestApi::class)
private fun collectionDetailTest(
    gateway: FakeCollectionsGateway,
    onBack: () -> Unit = {},
    onStartSession: (Long) -> Unit = {},
    reminders: CollectionReminderState = CollectionReminderState.empty(),
    body: SkikoComposeUiTest.() -> Unit,
) {
    libraryUiTest {
        setContent {
            LibraryFixture(gateway) { catalogue ->
                CollectionDetailScreen(
                    detail = rememberCollectionDetailState(catalogue, 11L, reminders),
                    onBack = onBack,
                    onStartSession = onStartSession,
                    onOpenRemembrance = {},
                    showToast = { _, _, _ -> },
                )
            }
        }
        body()
    }
}

@OptIn(ExperimentalTestApi::class)
private fun libraryUiTest(
    size: Size = Size(1440f, 900f),
    body: SkikoComposeUiTest.() -> Unit,
) {
    runSkikoComposeUiTest(size = size, density = Density(1f)) { body() }
}
