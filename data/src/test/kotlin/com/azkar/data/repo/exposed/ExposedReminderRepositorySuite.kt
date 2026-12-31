package com.azkar.data.repo.exposed

import com.azkar.data.transaction.ExposedTransactionRunner
import com.azkar.domain.notifications.QueueSources
import com.azkar.domain.notifications.ReminderQueueConfig
import com.azkar.testUtils.seededCollections
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat

@Suppress("unused")
val ExposedReminderRepositorySuite by testSuite("Reminder queue reads") {
    seededCollections {
        test(
            "selection matches the preview after shelf and passage reordering and an overlapping pick",
        ) { repositories ->
            val reminders = ExposedReminderRepository(ExposedTransactionRunner(repositories.database))
            val collections = repositories.collections
            val names = setOf("Morning Azkar", "Evening Azkar")
            val byName = collections.findAll().associate { it.name to requireNotNull(it.id) }
            val morning = byName.getValue("Morning Azkar")
            val evening = byName.getValue("Evening Azkar")
            val empty = byName.getValue("Travel")
            collections.reorder(listOf(evening, morning))
            collections.moveMember(morning, 0, 1)
            collections.addMembers(evening, listOf(3L))

            assertThat(reminders.findCollectionIds(names)).containsExactly(evening, morning)
            val members = reminders.findMemberIds(setOf(morning, empty, evening, 9999L))
            assertThat(members.keys).containsExactly(evening, morning)
            assertThat(members[evening]).containsExactly(2L, 3L)
            assertThat(members[morning]).containsExactly(3L, 1L)
            val config = ReminderQueueConfig(collectionIds = listOf(morning, empty, 9999L))
            assertThat(QueueSources.fromMemberships(members))
                .isEqualTo(QueueSources.select(collections.findAll(), config, picksCollectionId = evening))
            assertThat(reminders.findMemberIds(setOf(morning))).containsOnlyKeys(morning)
            assertThat(reminders.findMemberIds(emptySet())).isEmpty()
        }

        test("reminder text and stars match the full passage and reflect changes") { repositories ->
            val reminders = ExposedReminderRepository(ExposedTransactionRunner(repositories.database))
            for (passage in repositories.remembrances.findAll()) {
                val reminder = requireNotNull(reminders.findPassage(requireNotNull(passage.id)))
                assertThat(reminder.texts).isEqualTo(passage.translations.mapValues { it.value.translationPair.text })
                assertThat(reminder.isFavorite).isEqualTo(passage.isFavorite)
            }

            repositories.remembrances.markFavorite(2L)
            assertThat(reminders.findPassage(2L)?.isFavorite).isTrue()
            repositories.remembrances.deleteById(2L)
            assertThat(reminders.findPassage(2L)).isNull()
        }
    }
}
