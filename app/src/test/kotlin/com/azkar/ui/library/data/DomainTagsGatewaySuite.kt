package com.azkar.ui.library.data

import com.azkar.domain.model.impl.TagImpl
import com.azkar.domain.service.TagService
import com.azkar.domain.service.TransactionRunner
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CancellationException
import org.assertj.core.api.Assertions.assertThat

val DomainTagsGatewaySuite by testSuite("Domain tags gateway") {
    test("validates create and rename against live names and translations") {
        withGatewayTestLibrary {
            assertThat(tags.create("  ")).isEqualTo(TagSaveResult.Blank)
            assertThat(tags.create("Daily", mapOf(gatewayArabic to "يومي"))).isEqualTo(TagSaveResult.Saved)
            assertThat(tags.create("DAILY")).isEqualTo(TagSaveResult.NameTaken)
            assertThat(tags.create("يومي", nameLocale = gatewayArabic)).isEqualTo(TagSaveResult.NameTaken)
            assertThat(tags.create("Evening")).isEqualTo(TagSaveResult.Saved)

            val evening = tags.fetchSummaries().single { it.name == "evening" }
            assertThat(tags.rename(Long.MAX_VALUE, "Missing")).isEqualTo(TagSaveResult.Missing)
            assertThat(tags.rename(evening.id, " ")).isEqualTo(TagSaveResult.Blank)
            assertThat(tags.rename(evening.id, "Evening", mapOf(gatewayArabic to "يومي")))
                .isEqualTo(TagSaveResult.NameTaken)
            assertThat(tags.rename(evening.id, "Night", mapOf(gatewayArabic to "ليل")))
                .isEqualTo(TagSaveResult.Saved)

            val summaries = tags.fetchSummaries()
            assertThat(summaries.map { it.name }).containsExactlyInAnyOrder("daily", "night")
            val renamed = summaries.single { it.id == evening.id }
            assertThat(renamed.displayName(gatewayArabic)).isEqualTo("ليل")
        }
    }

    test("deleting and restoring a tag preserves its collection and passage attachments") {
        withGatewayTestLibrary {
            assertThat(tags.create("Daily")).isEqualTo(TagSaveResult.Saved)
            val collection = collections.createCollection("My shelf", null, listOf("Daily"), null)
            val passage = addPassage("سبحان الله", "Glory be to God", setOf(TagImpl(name = "Daily")))
            val tag = tags.fetchSummaries().single()
            assertThat(tag.collectionCount).isEqualTo(1)
            assertThat(tag.remembranceCount).isEqualTo(1)
            assertThat(tags.fetchDeleted()).isEmpty()

            tags.softDelete(tag.id)

            assertThat(tags.fetchSummaries()).isEmpty()
            assertThat(tags.usage(tag.id)).isNull()
            val deleted = tags.fetchDeleted().single()
            assertThat(deleted.id).isEqualTo(tag.id)
            assertThat(deleted.isDeleted).isTrue()

            tags.restore(tag.id)

            assertThat(tags.fetchDeleted()).isEmpty()
            val usage = checkNotNull(tags.usage(tag.id))
            assertThat(usage.tag.usageCount).isEqualTo(2)
            assertThat(usage.collections.map { it.id }).containsExactly(checkNotNull(collection.id))
            assertThat(usage.remembrances.map { it.id }).containsExactly(checkNotNull(passage.id))
        }
    }

    test("rename propagates cancellation to its caller") {
        withGatewayTestLibrary {
            val cancellation = CancellationException("rename cancelled")
            val runner =
                object : TransactionRunner {
                    override suspend fun <T> run(block: suspend () -> T): T = throw cancellation
                }
            val gateway = DomainTagsGateway(TagService(tagRepository, runner))

            val failure = runCatching { gateway.rename(1, "Daily") }.exceptionOrNull()
            assertThat(failure).isSameAs(cancellation)
        }
    }
}
