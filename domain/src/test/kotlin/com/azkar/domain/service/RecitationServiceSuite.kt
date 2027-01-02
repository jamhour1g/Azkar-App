package com.azkar.domain.service

import com.azkar.domain.exception.CollectionNotFoundException
import com.azkar.domain.model.RecitationProgress
import com.azkar.domain.model.RecitationSummary
import com.azkar.domain.repo.CollectionRepository
import com.azkar.domain.repo.RecitationRepository
import de.infix.testBalloon.framework.core.testSuite
import io.mockk.coEvery
import io.mockk.coVerifySequence
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import java.time.Instant

val RecitationServiceSuite by testSuite("Recitation progress") {
    test("record drops zero deltas but preserves undos and returns the number actually changed") {
        val collections = mockk<CollectionRepository>()
        val progress = mockk<RecitationRepository>()
        val transactions = RecordingTransactions()
        coEvery { collections.exists(5L) } returns true
        coEvery { progress.bump(5L, mapOf(2L to 4, 9L to -1)) } returns 1
        val service = RecitationService(progress, collections, transactions)

        val count = service.record(5L, mapOf(2L to 4, 7L to 0, 9L to -1))

        assertThat(count).isOne()
        assertThat(transactions.count).isOne()
        coVerifySequence {
            collections.exists(5L)
            progress.bump(5L, mapOf(2L to 4, 9L to -1))
        }
    }

    test("neither recording nor resetting an unknown collection can reach the progress store") {
        val collections = mockk<CollectionRepository>()
        coEvery { collections.exists(71L) } returns false
        val service = RecitationService(mockk(), collections, RecordingTransactions())

        assertThatThrownBy { runTest { service.record(71L, mapOf(1L to 1)) } }
            .isInstanceOfSatisfying(CollectionNotFoundException::class.java) {
                assertThat(it.collectionId).isEqualTo(71L)
            }
        assertThatThrownBy { runTest { service.reset(71L) } }
            .isInstanceOfSatisfying(CollectionNotFoundException::class.java) {
                assertThat(it.collectionId).isEqualTo(71L)
            }
    }

    test("reset checks the collection without loading members and returns the discarded row count") {
        val collections = mockk<CollectionRepository>()
        val progress = mockk<RecitationRepository>()
        coEvery { collections.exists(5L) } returns true
        coEvery { progress.reset(5L) } returns 4
        val transactions = RecordingTransactions()

        assertThat(RecitationService(progress, collections, transactions).reset(5L)).isEqualTo(4)
        assertThat(transactions.count).isOne()
        coVerifySequence {
            collections.exists(5L)
            progress.reset(5L)
        }
    }

    test("reads keep missing summaries absent and do not load or mutate the collection") {
        val progress = mockk<RecitationRepository>()
        val rows = listOf(RecitationProgress(3L, 4, Instant.EPOCH))
        val totals = mapOf(5L to RecitationSummary(5L, 1, Instant.EPOCH))
        coEvery { progress.findByCollection(5L) } returns rows
        coEvery { progress.findSummaries(listOf(5L, 71L)) } returns totals
        val service = RecitationService(progress, mockk(), mockk())

        assertThat(service.findByCollection(5L)).isEqualTo(rows)
        assertThat(service.findSummaries(listOf(5L, 71L))).isEqualTo(totals)
    }
}
