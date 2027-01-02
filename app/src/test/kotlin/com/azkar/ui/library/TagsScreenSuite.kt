package com.azkar.ui.library

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import com.azkar.domain.model.CollectionSummary
import com.azkar.domain.model.TagSummary
import com.azkar.domain.model.TagUsage
import com.azkar.domain.model.TagUsageRemembrance
import com.azkar.i18n.ARABIC
import com.azkar.i18n.ENGLISH
import com.azkar.ui.library.data.TagGateway
import com.azkar.ui.library.data.TagSaveResult
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CompletableDeferred
import org.assertj.core.api.Assertions.assertThat
import java.util.Locale

@OptIn(ExperimentalTestApi::class)
val TagsScreenSuite by testSuite("Managing tags on desktop") {
    test("usage shows loading and opens either kind of tagged item") {
        val morning = screenTag(1L, "Morning", collections = 1, remembrances = 2)
        val fake = FakeTagGateway(listOf(morning), emptyList())
        fake.answeringUsage(
            id = morning.id,
            tag = morning,
            collections =
                listOf(
                    CollectionSummary(
                        id = 12L,
                        name = "Early readings",
                        description = "",
                        iconKey = "sunrise",
                        coverImagePath = null,
                        memberCount = 3,
                        homePinnedAt = null,
                    ),
                ),
            remembrances =
                listOf(
                    TagUsageRemembrance(21L, mapOf(ENGLISH to "At first light"), null),
                    TagUsageRemembrance(22L, emptyMap(), null),
                ),
        )
        val usageRead = CompletableDeferred<Unit>()
        val gateway =
            object : TagGateway by fake {
                override suspend fun usage(id: Long): TagUsage? {
                    usageRead.await()
                    return fake.usage(id)
                }
            }
        val openedCollections = mutableListOf<Long>()
        val openedRemembrances = mutableListOf<Long>()

        tagsScreenTest(gateway, { openedCollections.add(it) }, { openedRemembrances.add(it) }) {
            onNodeWithText("View usage").performClick()
            onNodeWithText("Reading what this tag is on…").assertIsDisplayed()
            runOnIdle { usageRead.complete(Unit) }
            onNodeWithText("Early readings").assertIsDisplayed()
            onNodeWithText("3 remembrances").assertIsDisplayed()
            onNodeWithText("At first light").assertIsDisplayed()
            onNodeWithText("Text not available").assertIsDisplayed()
            onNode(hasText("Early readings") and hasClickAction()).performClick()
            onNodeWithText("Where this tag is used").assertDoesNotExist()

            onNodeWithText("View usage").performClick()
            onNode(hasText("At first light") and hasClickAction()).performClick()
            onNodeWithText("Where this tag is used").assertDoesNotExist()
            runOnIdle {
                assertThat(openedCollections).containsExactly(12L)
                assertThat(openedRemembrances).containsExactly(21L)
            }
        }
    }

    test("unused tag usage can be dismissed without navigating") {
        val spare = screenTag(1L, "Spare")
        val gateway =
            FakeTagGateway(listOf(spare), emptyList()).apply {
                answeringUsage(spare.id, spare)
            }

        tagsScreenTest(gateway) {
            onNodeWithText("View usage").performClick()
            onNodeWithText("Nothing carries this tag yet.").assertIsDisplayed()
            onNodeWithContentDescription("Close").performClick()
            onNodeWithText("Where this tag is used").assertDoesNotExist()
            onNodeWithText("Spare").assertIsDisplayed()
        }
    }

    test("new tag validation retains a duplicate name and allows correction") {
        val gateway =
            FakeTagGateway(emptyList(), emptyList()).apply {
                refusedNames = setOf("morning")
            }

        val validatingGateway =
            object : TagGateway by gateway {
                override suspend fun create(
                    name: String,
                    translations: Map<Locale, String>,
                    nameLocale: Locale,
                ): TagSaveResult {
                    if (name.isBlank()) return TagSaveResult.Blank
                    val result = gateway.create(name, translations, nameLocale)
                    if (result == TagSaveResult.Saved) {
                        gateway.tags = listOf(screenTag(1L, name).copy(translations = translations))
                    }
                    return result
                }
            }

        tagsScreenTest(validatingGateway) {
            onNodeWithText("No tags yet").assertIsDisplayed()
            onNode(hasText("New tag") and hasClickAction()).performClick()
            onNodeWithText("Use a tag to group collections and remembrances.").assertIsDisplayed()
            val submit = onNode(hasText("New tag") and hasClickAction() and hasAnyAncestor(isDialog()))
            val name = onNode(hasSetTextAction() and hasAnyAncestor(isDialog()))
            submit.performClick()
            onNodeWithText("A tag needs a name.").assertIsDisplayed()
            name.performTextReplacement("Morning")
            submit.performClick()
            onNodeWithText("Another tag already has this name.").assertIsDisplayed()
            name.performTextReplacement("Sunrise")
            onNode(hasText("Arabic") and hasClickAction()).performClick()
            onNodeWithText("Name in Arabic").assertIsDisplayed()
            onNodeWithContentDescription("Remove this translation").performClick()
            onNodeWithText("Name in Arabic").assertDoesNotExist()
            onNode(hasText("Arabic") and hasClickAction()).performClick()
            onNode(hasSetTextAction() and hasText("Arabic")).performTextReplacement("الشروق")
            submit.performClick()
            onNodeWithText("Use a tag to group collections and remembrances.").assertDoesNotExist()
            onNodeWithText("Sunrise").assertIsDisplayed()
            runOnIdle {
                assertThat(gateway.lastCreated).isEqualTo("Sunrise")
                assertThat(gateway.tags.single().translations).containsEntry(ARABIC, "الشروق")
            }
        }
    }

    test("rename, delete confirmation and restore target the chosen tag") {
        val morning = screenTag(1L, "Morning", collections = 1, remembrances = 2)
        val gateway = FakeTagGateway(listOf(morning), emptyList())
        val changingGateway =
            object : TagGateway by gateway {
                override suspend fun rename(
                    id: Long,
                    newName: String,
                    translations: Map<Locale, String>?,
                    nameLocale: Locale?,
                ): TagSaveResult {
                    val result = gateway.rename(id, newName, translations, nameLocale)
                    if (result == TagSaveResult.Saved) {
                        gateway.tags = gateway.tags.map { if (it.id == id) it.copy(name = newName) else it }
                    }
                    return result
                }

                override suspend fun softDelete(id: Long) {
                    gateway.softDelete(id)
                    gateway.deleted = gateway.tags.filter { it.id == id }.map { it.copy(deletedAt = FixtureInstant) }
                    gateway.tags = gateway.tags.filterNot { it.id == id }
                }

                override suspend fun restore(id: Long) {
                    gateway.restore(id)
                    gateway.tags = gateway.deleted.filter { it.id == id }.map { it.copy(deletedAt = null) }
                    gateway.deleted = gateway.deleted.filterNot { it.id == id }
                }
            }

        tagsScreenTest(changingGateway) {
            onNodeWithContentDescription("Rename").performClick()
            onNodeWithText("Changing this name updates the tag everywhere.").assertIsDisplayed()
            onNode(hasSetTextAction() and hasText("Morning")).performTextReplacement("First light")
            onNodeWithText("Save").performClick()
            onNodeWithText("Rename tag").assertDoesNotExist()
            onNodeWithText("First light").assertIsDisplayed()
            runOnIdle { assertThat(gateway.lastRenamedTo).isEqualTo("First light") }

            onNodeWithContentDescription("Delete").performClick()
            onNodeWithText("You can restore this tag from Deleted tags.").assertIsDisplayed()
            onNodeWithText("Cancel").performClick()
            runOnIdle { assertThat(gateway.softDeleted).isNull() }

            onNodeWithContentDescription("Delete").performClick()
            onNodeWithText("Delete").performClick()
            onNodeWithText("Deleted (1)").performClick()
            onNodeWithText("Restore").performClick()
            onNodeWithText("No deleted tags").assertIsDisplayed()
            runOnIdle {
                assertThat(gateway.softDeleted).isEqualTo(1L)
                assertThat(gateway.restored).isEqualTo(1L)
            }
        }
    }

    test("tag paging stops at the end and a search resets to its first page") {
        val tags = (1L..13L).map { screenTag(it, "Label ${it.toString().padStart(2, '0')}") }

        tagsScreenTest(FakeTagGateway(tags, emptyList())) {
            onNodeWithContentDescription("Previous page").performScrollTo().assertIsNotEnabled()
            onNodeWithContentDescription("Next page").assertIsEnabled().performClick()
            onNodeWithText("2 / 2").assertIsDisplayed()
            onNodeWithText("Label 13").assertIsDisplayed()
            onNodeWithContentDescription("Next page").assertIsNotEnabled()
            onNodeWithContentDescription("Previous page").assertIsEnabled()

            onNode(hasSetTextAction()).performScrollTo().performTextReplacement("Label 02")
            onNode(hasText("Label 02") and !hasSetTextAction()).assertIsDisplayed()
            onNodeWithText("Label 13").assertDoesNotExist()
            onNodeWithContentDescription("Previous page").assertDoesNotExist()
        }
    }
}

private fun screenTag(
    id: Long,
    name: String,
    collections: Int = 0,
    remembrances: Int = 0,
): TagSummary =
    TagSummary(
        id = id,
        name = name,
        createdAt = FixtureInstant,
        updatedAt = FixtureInstant,
        collectionCount = collections,
        remembranceCount = remembrances,
        deletedAt = null,
    )

@OptIn(ExperimentalTestApi::class)
private fun tagsScreenTest(
    gateway: TagGateway,
    onOpenCollection: (Long) -> Unit = { error("Unexpected collection navigation") },
    onOpenRemembrance: (Long) -> Unit = { error("Unexpected remembrance navigation") },
    body: SkikoComposeUiTest.() -> Unit,
) {
    runSkikoComposeUiTest(size = Size(1440f, 1100f), density = Density(1f)) {
        setContent {
            val scope = rememberCoroutineScope()
            val state = remember { TagsState(scope, gateway, onTagsChanged = {}) }
            AzkarTheme(darkTheme = false, uiLocale = ENGLISH) {
                TagsScreen(
                    state = state,
                    onBack = {},
                    showToast = { _, _, _ -> },
                    onOpenCollection = onOpenCollection,
                    onOpenRemembrance = onOpenRemembrance,
                )
            }
        }
        body()
    }
}
