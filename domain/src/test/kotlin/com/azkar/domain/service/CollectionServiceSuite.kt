package com.azkar.domain.service

import com.azkar.domain.exception.CollectionNotFoundException
import com.azkar.domain.exception.PersistenceFailureException
import com.azkar.domain.model.CollectionKind
import com.azkar.domain.model.LocalizedPair
import com.azkar.domain.model.RemembranceCollection
import com.azkar.domain.model.impl.RemembranceCollectionImpl
import com.azkar.domain.model.impl.RemembranceImpl
import com.azkar.domain.model.impl.TagImpl
import com.azkar.domain.repo.CollectionRepository
import com.azkar.domain.repo.LibraryContents
import de.infix.testBalloon.framework.core.testSuite
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifySequence
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import java.time.Instant
import java.util.Locale

val CollectionServiceSuite by testSuite("Collection service") {
    val arabic = Locale.forLanguageTag("ar")
    val labels = setOf(TagImpl(name = "morning"))
    val members = listOf(RemembranceImpl(id = 8L), RemembranceImpl(id = 3L))
    val shelf =
        RemembranceCollectionImpl(
            id = 5L,
            name = "الصباح",
            nameLocale = arabic,
            kind = CollectionKind.OFFICIAL,
            translations = mapOf(Locale.ENGLISH to LocalizedPair("Morning")),
            description = "أذكار الصباح",
            coverImagePath = "sunrise.webp",
            pinnedAt = Instant.EPOCH,
            members = members,
            tags = labels,
            position = 2,
        )

    test("creation links the selected labels to the assigned id before reading the stored collection") {
        val repository = mockk<CollectionRepository>()
        val transactions = RecordingTransactions()
        val row = RemembranceCollectionImpl(id = 9L, name = "Dawn")
        val loaded = RemembranceCollectionImpl(id = 9L, name = "Dawn", tags = labels)
        coEvery { repository.save(any()) } returns row
        coEvery { repository.setTags(9L, labels) } returns Unit
        coEvery { repository.findById(9L) } returns loaded

        val created = CollectionService(repository, transactions).create("Dawn", tags = labels)

        assertThat(created).isSameAs(loaded)
        assertThat(transactions.count).isOne()
        coVerifySequence {
            repository.save(match { it.id == null && it.name == "Dawn" && it.members.isEmpty() })
            repository.setTags(9L, labels)
            repository.findById(9L)
        }
    }

    test("a label-free creation needs only the parent write") {
        val repository = mockk<CollectionRepository>()
        val row = RemembranceCollectionImpl(id = 9L, name = "Dawn")
        coEvery { repository.save(any()) } returns row

        assertThat(CollectionService(repository, RecordingTransactions()).create("Dawn")).isSameAs(row)
        coVerifySequence { repository.save(any()) }
    }

    test("failed label assignment aborts creation without returning a partial parent") {
        val repository = mockk<CollectionRepository>()
        val failure = PersistenceFailureException("Could not link labels")
        coEvery { repository.save(any()) } returns RemembranceCollectionImpl(id = 9L, name = "Dawn")
        coEvery { repository.setTags(9L, labels) } throws failure
        val service = CollectionService(repository, RecordingTransactions())

        assertThatThrownBy { runTest { service.create("Dawn", tags = labels) } }.isSameAs(failure)
        coVerify(exactly = 0) { repository.findById(any()) }
    }

    test("renaming a shipped collection retains its locale unless the editor explicitly replaces it") {
        val repository = mockk<CollectionRepository>()
        coEvery { repository.findById(5L) } returns shelf
        coEvery { repository.save(any()) } answers { firstArg() }
        val service = CollectionService(repository, RecordingTransactions())

        val kept = service.rename(5L, "  الفجر ", "  ذكر  ")
        assertThat(kept.name).isEqualTo("الفجر")
        assertThat(kept.description).isEqualTo("ذكر")
        assertThat(kept.nameLocale).isEqualTo(arabic)
        assertThat(kept.translations).isEqualTo(shelf.translations)
        assertThat(kept.position).isEqualTo(2)

        val replaced = service.rename(5L, "Dawn", translations = emptyMap(), nameLocale = Locale.ENGLISH)
        assertThat(replaced.nameLocale).isEqualTo(Locale.ENGLISH)
        assertThat(replaced.translations).isEmpty()
    }

    test("duplicating a shipped collection copies ordered members without sharing its cover or pins") {
        val repository = mockk<CollectionRepository>()
        val transactions = RecordingTransactions()
        val draft = slot<RemembranceCollection>()
        val copy = RemembranceCollectionImpl(id = 9L, name = "Dawn")
        val loaded = RemembranceCollectionImpl(id = 9L, name = "Dawn", members = members)
        coEvery { repository.findById(5L) } returns shelf
        coEvery { repository.save(capture(draft)) } returns copy
        coEvery { repository.addMembers(9L, listOf(8L, 3L)) } returns 2
        coEvery { repository.findById(9L) } returns loaded

        val result = CollectionService(repository, transactions).duplicate(5L, "Dawn")

        assertThat(result).isSameAs(loaded)
        assertThat(draft.captured.id).isNull()
        assertThat(draft.captured.name).isEqualTo("Dawn")
        assertThat(draft.captured.kind).isEqualTo(CollectionKind.CUSTOM)
        assertThat(draft.captured.coverImagePath).isNull()
        assertThat(draft.captured.isPinned).isFalse()
        assertThat(draft.captured.position).isNull()
        assertThat(transactions.count).isOne()
        coVerifySequence {
            repository.findById(5L)
            repository.save(any())
            repository.addMembers(9L, listOf(8L, 3L))
            repository.findById(9L)
        }
    }

    test("a missing collection is a normal read but an edit must identify the stale id") {
        val repository = mockk<CollectionRepository>()
        coEvery { repository.findById(77L) } returns null
        val service = CollectionService(repository, RecordingTransactions())

        assertThat(service.findById(77L)).isNull()
        assertThatThrownBy { runTest { service.rename(77L, "Dawn") } }
            .isInstanceOfSatisfying(CollectionNotFoundException::class.java) {
                assertThat(it.collectionId).isEqualTo(77L)
            }
        coVerify(exactly = 0) { repository.save(any()) }
    }

    test("reapplying shelf state skips all writes so timestamps cannot move") {
        val repository = mockk<CollectionRepository>()
        coEvery { repository.findById(5L) } returns shelf
        val service = CollectionService(repository, RecordingTransactions())

        service.setTags(5L, labels)
        service.setPinned(5L, true)
        service.setHomePinned(5L, false)
        service.setFavorite(5L, false)
        service.setCoverImage(5L, "sunrise.webp")

        coVerifySequence { repeat(5) { repository.findById(5L) } }
    }

    test("shelf pinning, Home, favourites, labels and cover changes stay independent") {
        val repository = mockk<CollectionRepository>(relaxUnitFun = true)
        coEvery { repository.findById(5L) } returns shelf
        val transactions = RecordingTransactions()
        val service = CollectionService(repository, transactions)

        service.setPinned(5L, false)
        service.setHomePinned(5L, true)
        service.setFavorite(5L, true)
        service.setTags(5L, emptySet())
        service.setCoverImage(5L, null)

        assertThat(transactions.count).isEqualTo(5)
        coVerify(exactly = 1) {
            repository.setPinned(5L, false)
            repository.setHomePinned(5L, true)
            repository.setFavorite(5L, true)
            repository.setTags(5L, emptySet())
            repository.setCoverImage(5L, null)
        }
    }

    test("membership edits return actual row counts and keep move direction") {
        val repository = mockk<CollectionRepository>()
        coEvery { repository.addMembers(5L, listOf(3L, 2L)) } returns 1
        coEvery { repository.removeMembers(5L, listOf(77L)) } returns 0
        coEvery { repository.moveMember(5L, 2, 0) } returns Unit
        val transactions = RecordingTransactions()
        val service = CollectionService(repository, transactions)

        assertThat(service.addMembers(5L, listOf(3L, 2L))).isOne()
        assertThat(service.removeMembers(5L, listOf(77L))).isZero()
        service.moveMember(5L, 2, 0)

        assertThat(transactions.count).isEqualTo(3)
        coVerify { repository.moveMember(5L, 2, 0) }
    }

    test("library reads retain unfiled passages without a write transaction") {
        val repository = mockk<CollectionRepository>()
        val library = LibraryContents(listOf(shelf), members + RemembranceImpl(id = 14L))
        coEvery { repository.findLibrary() } returns library
        val service = CollectionService(repository, mockk())

        assertThat(service.findLibrary()).isSameAs(library)
    }

    test("only a nonempty reorder opens a transaction and it preserves the caller's order") {
        val repository = mockk<CollectionRepository>()
        val transactions = RecordingTransactions()
        val service = CollectionOrderService(repository, transactions)
        val order = listOf(5L, 17L, 9L)
        coEvery { repository.reorder(order) } returns Unit

        service.reorderCollections(emptyList())
        assertThat(transactions.count).isZero()
        service.reorderCollections(order)
        assertThat(transactions.count).isOne()
        coVerifySequence { repository.reorder(order) }
    }
}
