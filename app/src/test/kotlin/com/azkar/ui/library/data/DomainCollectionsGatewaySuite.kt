package com.azkar.ui.library.data

import com.azkar.domain.model.LocalizedPair
import com.azkar.domain.model.RemembranceCollection
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.ui.library.model.CollectionsSnapshot
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import java.nio.file.Files
import java.util.Locale

val DomainCollectionsGatewaySuite by testSuite("Domain collections gateway") {
    test("persists localized collection edits and manages the lifecycle of their covers") {
        withGatewayTestLibrary {
            startWithSmallCatalogue()
            collections.fetchSnapshot() // Bootstrap before importing covers.
            val source = Files.writeString(directory.resolve("cover.png"), "cover fixture")
            val first = collections.storeCoverImage(source)
            val created =
                collections.createCollection(
                    "Daily",
                    "First description",
                    listOf("Morning", "  "),
                    first,
                    translations = mapOf(gatewayArabic to LocalizedPair("يومي")),
                )
            val id = checkNotNull(created.id)
            assertThat(created.tags.map { it.name }).containsExactly("morning")
            assertThat(created.translations.getValue(gatewayArabic).name).isEqualTo("يومي")
            assertThat(Files.mismatch(source, covers.resolve(first))).isEqualTo(-1L)

            collections.editCollection(id, "Daily", null, emptyList(), first)
            assertThat(covers.resolve(first)).exists()

            val replacement = collections.storeCoverImage(source)
            val edited =
                collections.editCollection(
                    id,
                    "Night",
                    "Updated description",
                    listOf("ليل"),
                    replacement,
                    nameLocale = Locale.ENGLISH,
                    tagLocale = gatewayArabic,
                )
            assertThat(edited.name).isEqualTo("Night")
            assertThat(edited.description).isEqualTo("Updated description")
            assertThat(edited.coverImagePath).isEqualTo(replacement)
            assertThat(edited.tags.single().nameLocale).isEqualTo(gatewayArabic)
            assertThat(covers.resolve(first)).doesNotExist()

            val passageId =
                checkNotNull(
                    collections
                        .fetchSnapshot()
                        .remembrances
                        .single()
                        .id,
                )
            collections.addMembers(id, listOf(passageId))
            val copy = collections.duplicateCollection(id, "Copy")
            val copyId = checkNotNull(copy.id)
            assertThat(copyId).isNotEqualTo(id)
            assertThat(copy.members.map { it.id }).containsExactly(passageId)
            assertThat(copy.coverImagePath).isNull()

            collections.deleteCollection(id)
            collections.deleteCollection(copyId)
            assertThat(covers.resolve(replacement)).doesNotExist()
            assertThat(source).exists()
            assertThat(collections.fetchSnapshot().collections.map { it.id }).doesNotContain(id, copyId)
        }
    }

    test("round trips shelf controls, member order and recitation progress on Home") {
        withGatewayTestLibrary {
            startWithSmallCatalogue()
            val a =
                checkNotNull(
                    collections
                        .fetchSnapshot()
                        .remembrances
                        .single()
                        .id,
                )
            val b = checkNotNull(addPassage("سبحان الله", "Glory be to God").id)
            val first = checkNotNull(collections.createCollection("First", null, emptyList(), null).id)
            val second = checkNotNull(collections.createCollection("Second", null, emptyList(), null).id)
            assertThat(collections.addMembers(first, listOf(a, b, a))).isEqualTo(2)
            assertThat(collections.addMembers(first, listOf(a))).isZero()
            collections.moveMember(first, fromIndex = 1, toIndex = 0)
            assertThat(
                collections
                    .fetchSnapshot()
                    .shelf(first)
                    .members
                    .map { it.id },
            ).containsExactly(b, a)
            assertThat(collections.removeMembers(first, listOf(a))).isEqualTo(1)

            assertThat(collections.setCollectionPinned(first, true).isPinned).isTrue()
            assertThat(collections.setCollectionFavorite(first, true).isFavorite).isTrue()
            assertThat(collections.setCollectionOnHome(first, true).isOnHome).isTrue()
            collections.touchCollectionOpened(first)
            collections.reorderCollections(listOf(second, Long.MAX_VALUE, first))
            assertThat(collections.recordRecitation(first, mapOf(b to 2))).isEqualTo(1)
            assertThat(collections.recordRecitation(first, mapOf(b to 1))).isEqualTo(1)
            val progress = collections.fetchProgress(first).single()
            assertThat(progress.remembranceId).isEqualTo(b)
            assertThat(progress.repeatCount).isEqualTo(3)

            val snapshot = collections.fetchSnapshot()
            assertThat(snapshot.shelf(first).lastOpenedAt).isNotNull()
            assertThat(snapshot.shelf(second).position).isEqualTo(0)
            assertThat(snapshot.shelf(first).position).isEqualTo(1)
            assertThat(snapshot.recitedCounts[first]).isEqualTo(1)
            val home = collections.fetchHomeCollections()
            val card = home.single { it.id == first }
            assertThat(card.memberCount).isEqualTo(1)
            assertThat(card.recitedCount).isEqualTo(1)
            assertThat(card.pinnedAt).isNotNull()
            assertThat(card.lastRecitedAt).isEqualTo(progress.lastRecitedAt)
            assertThat(home.single { it.id == second }.recitedCount).isZero()

            assertThat(collections.resetProgress(first)).isEqualTo(1)
            assertThat(collections.fetchProgress(first)).isEmpty()
            assertThat(collections.setCollectionOnHome(first, false).isOnHome).isFalse()
            assertThat(collections.setCollectionPinned(first, false).isPinned).isFalse()
            assertThat(collections.setCollectionFavorite(first, false).isFavorite).isFalse()
        }
    }

    test("reconciles Uncategorized before queue selection and mirrors passage favorites") {
        withGatewayTestLibrary {
            startWithSmallCatalogue()
            val snapshot = collections.fetchSnapshot()
            val passage = snapshot.remembrances.single()
            val id = checkNotNull(passage.id)
            val uncategorized = checkNotNull(snapshot.uncategorizedCollectionId)
            val favorites = checkNotNull(collections.createCollection("Favorites", null, emptyList(), null).id)
            val config = ReminderQueueConfig(collectionIds = listOf(uncategorized))
            assertThat(collections.defaultReminderIds(setOf("Uncategorized"))).containsExactly(uncategorized)
            assertThat(collections.fetchQueueSelection(config).orderedIds).containsExactly(id)

            // With no recorded favorites shelf, the passage flag can still be saved.
            collections.setFavorite(id, true)
            val starred = checkNotNull(collections.fetchQueuePassage(id))
            assertThat(starred.isFavorite).isTrue()
            assertThat(starred.texts[Locale.ENGLISH]).isEqualTo("Praise be to God")
            assertThat(collections.fetchQueueSelection(config).orderedIds).isEmpty()

            seedState.setFavoritesCollectionId(favorites)
            assertThat(collections.defaultReminderIds(setOf("Uncategorized"))).containsExactly(uncategorized, favorites)
            collections.setFavorite(id, true)
            assertThat(
                collections
                    .fetchSnapshot()
                    .shelf(favorites)
                    .members
                    .map { it.id },
            ).containsExactly(id)
            collections.setFavorite(id, false)
            assertThat(collections.fetchSnapshot().shelf(favorites).members).isEmpty()
            assertThat(collections.fetchQueueSelection(config).orderedIds).containsExactly(id)

            val edited = collections.saveRemembrance(passage.withTexts("الحمد لله رب العالمين", null))
            assertThat(edited.id).isEqualTo(id)
            val updated = checkNotNull(collections.fetchQueuePassage(id))
            assertThat(updated.texts[gatewayArabic]).isEqualTo("الحمد لله رب العالمين")
            assertThat(updated.texts[Locale.ENGLISH]).isEqualTo("Praise be to God")
            assertThat(updated.isFavorite).isFalse()
            collections.deleteRemembrance(id)
            assertThat(collections.fetchQueuePassage(id)).isNull()
            assertThat(collections.fetchQueueSelection(config).orderedIds).isEmpty()
        }
    }

    test("adds picked passages to the queue and removes the shelf after the last unpick") {
        withGatewayTestLibrary {
            startWithSmallCatalogue()
            val first =
                checkNotNull(
                    collections
                        .fetchSnapshot()
                        .remembrances
                        .single()
                        .id,
                )
            val second = checkNotNull(addPassage("سبحان الله", "Glory be to God").id)
            val other = checkNotNull(collections.createCollection("Daily", null, emptyList(), null).id)
            collections.addMembers(other, listOf(first))
            val config = ReminderQueueConfig(collectionIds = listOf(other))

            assertThat(collections.setReminderPick(first, false)).isFalse()
            assertThat(collections.setReminderPick(first, true)).isTrue()
            val picks = checkNotNull(collections.fetchSnapshot().reminderPicksCollectionId)
            assertThat(collections.setReminderPick(second, true)).isTrue()
            assertThat(collections.fetchSnapshot().reminderPicksCollectionId).isEqualTo(picks)

            val selection = collections.fetchQueueSelection(config)
            assertThat(selection.orderedIds).containsExactly(first, second)
            assertThat(selection.owningCollections.getValue(first)).containsExactlyInAnyOrder(other, picks)
            assertThat(selection.owningCollections.getValue(second)).containsExactly(picks)

            assertThat(collections.setReminderPick(first, false)).isFalse()
            assertThat(
                collections
                    .fetchSnapshot()
                    .shelf(picks)
                    .members
                    .map { it.id },
            ).containsExactly(second)
            assertThat(collections.setReminderPick(second, false)).isFalse()
            val snapshot = collections.fetchSnapshot()
            assertThat(snapshot.reminderPicksCollectionId).isNull()
            assertThat(snapshot.collections.map { it.id }).doesNotContain(picks)
            assertThat(collections.fetchQueueSelection(config).orderedIds).containsExactly(first)
        }
    }

    test("reconciles stale reminder picks after passages or shelves are deleted") {
        withGatewayTestLibrary {
            startWithSmallCatalogue()
            val first =
                checkNotNull(
                    collections
                        .fetchSnapshot()
                        .remembrances
                        .single()
                        .id,
                )
            val second = checkNotNull(addPassage("سبحان الله", "Glory be to God").id)

            collections.setReminderPick(first, true)
            val emptyShelf = checkNotNull(seedState.reminderPicksCollectionId())
            collections.deleteRemembrance(first)
            assertThat(collections.fetchQueueSelection(ReminderQueueConfig()).orderedIds).isEmpty()
            assertThat(seedState.reminderPicksCollectionId()).isNull()
            assertThat(collections.fetchSnapshot().collections.map { it.id }).doesNotContain(emptyShelf)

            collections.setReminderPick(second, true)
            val deletedShelf = checkNotNull(seedState.reminderPicksCollectionId())
            collections.deleteCollection(deletedShelf)
            assertThat(collections.fetchSnapshot().reminderPicksCollectionId).isNull()
            assertThat(seedState.reminderPicksCollectionId()).isNull()

            seedState.setReminderPicksCollectionId(deletedShelf)
            assertThat(collections.setReminderPick(second, true)).isTrue()
            val recreated = checkNotNull(collections.fetchSnapshot().reminderPicksCollectionId)
            assertThat(recreated).isNotEqualTo(deletedShelf)
            assertThat(collections.fetchQueueSelection(ReminderQueueConfig()).orderedIds).containsExactly(second)
        }
    }
}

private fun CollectionsSnapshot.shelf(id: Long): RemembranceCollection = collections.single { it.id == id }
