package com.azkar.domain.service

import com.azkar.domain.exception.RemembranceNotFoundException
import com.azkar.domain.model.impl.RemembranceImpl
import com.azkar.domain.repo.RemembranceRepository
import de.infix.testBalloon.framework.core.testSuite
import io.mockk.coEvery
import io.mockk.coVerifySequence
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import java.util.Locale

val RemembranceServiceSuite by testSuite("Remembrance service boundaries") {
    val passage = RemembranceImpl(id = 42L)

    test("day and localized search reads preserve their inputs without opening a transaction") {
        val repository = mockk<RemembranceRepository>()
        val arabic = Locale.forLanguageTag("ar-PS")
        coEvery { repository.findForDay(-1L) } returns passage
        coEvery { repository.search(arabic, "الفجر") } returns listOf(passage)
        coEvery { repository.findById(99L) } returns null
        coEvery { repository.findFirst() } returns null
        val service = RemembranceService(repository, mockk())

        assertThat(service.findForDay(-1L)).isSameAs(passage)
        assertThat(service.search(arabic, "الفجر")).containsExactly(passage)
        assertThat(service.findById(99L)).isNull()
        assertThat(service.findFirst()).isNull()
    }

    test("saving and editing stars use separate transactions while reading favourites is free") {
        val repository = mockk<RemembranceRepository>(relaxUnitFun = true)
        val draft = RemembranceImpl()
        val starred = RemembranceImpl(id = 42L, isFavorite = true)
        coEvery { repository.save(draft) } returns passage
        coEvery { repository.findFavorites() } returns listOf(starred)
        val transactions = RecordingTransactions()
        val service = RemembranceService(repository, transactions)

        assertThat(service.save(draft)).isSameAs(passage)
        service.markFavorite(42L)
        assertThat(service.findFavorites()).containsExactly(starred)
        service.unmarkFavorite(42L)

        assertThat(transactions.count).isEqualTo(3)
        coVerifySequence {
            repository.save(draft)
            repository.markFavorite(42L)
            repository.findFavorites()
            repository.unmarkFavorite(42L)
        }
    }

    test("a missing favourite reaches the caller with the original identifier") {
        val repository = mockk<RemembranceRepository>()
        coEvery { repository.markFavorite(99L) } throws RemembranceNotFoundException(99L)
        val service = RemembranceService(repository, RecordingTransactions())

        assertThatThrownBy { runTest { service.markFavorite(99L) } }
            .isInstanceOfSatisfying(RemembranceNotFoundException::class.java) {
                assertThat(it.remembranceId).isEqualTo(99L)
            }
    }
}
