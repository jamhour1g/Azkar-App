package com.azkar.domain.model

import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatIllegalArgumentException
import java.time.Instant
import java.util.Locale

val LibrarySummarySuite by testSuite("Library summaries") {
    val arabic = Locale.forLanguageTag("ar")
    val palestine = Locale.forLanguageTag("ar-PS")
    val collection =
        CollectionSummary(
            id = 2L,
            name = "Morning",
            description = "",
            iconKey = "sunrise",
            coverImagePath = null,
            memberCount = 0,
            homePinnedAt = null,
            translations = mapOf(arabic to LocalizedPair("الصباح")),
        )
    val tag =
        TagSummary(
            id = 7L,
            name = "travel",
            createdAt = null,
            updatedAt = null,
            collectionCount = 1,
            remembranceCount = 2,
            deletedAt = null,
            translations = mapOf(arabic to "السفر"),
        )

    test("deleting a label keeps both kinds of usage and its localized name") {
        val deleted = tag.copy(deletedAt = Instant.EPOCH)
        assertThat(tag.isDeleted).isFalse()
        assertThat(deleted.isDeleted).isTrue()
        assertThat(deleted.usageCount).isEqualTo(3)
        assertThat(deleted.displayName(palestine)).isEqualTo("السفر")
        assertThat(deleted.displayName(Locale.ENGLISH)).isEqualTo("Travel")
    }

    test("the usage list chooses exact translations before another region of the same language") {
        val text = mapOf(Locale.ENGLISH to "Morning", arabic to "صباح", palestine to "الصباح")
        val member = TagUsageRemembrance(3L, text, "reference")
        val usage = TagUsage(tag, listOf(collection), listOf(member, member.copy(id = 4L)))

        assertThat(usage.collections.single().displayName(palestine)).isEqualTo("الصباح")
        assertThat(usage.remembrances.first().displayText(palestine)).isEqualTo("الصباح")
        assertThat(usage.remembrances.first().displayText(Locale.forLanguageTag("ar-EG"))).isEqualTo("صباح")
    }

    test("a missing language falls back to readable text, then the source, then nothing") {
        val member = TagUsageRemembrance(3L, mapOf(arabic to " ", Locale.ENGLISH to "Travel"), "reference")
        assertThat(member.displayText(Locale.FRENCH)).isEqualTo("Travel")
        val noText = member.copy(texts = mapOf(arabic to "  "))
        assertThat(noText.displayText(Locale.FRENCH)).isEqualTo("reference")
        assertThat(noText.copy(source = " ").displayText(Locale.FRENCH)).isNull()
        assertThat(noText.copy(source = null).displayText(Locale.FRENCH)).isNull()
    }

    test("summaries reject missing row ids and negative usage counts") {
        assertThatIllegalArgumentException().isThrownBy { collection.copy(id = 0L) }
        assertThatIllegalArgumentException().isThrownBy { collection.copy(memberCount = -1) }
        assertThatIllegalArgumentException().isThrownBy { TagUsageRemembrance(-1L, emptyMap(), null) }
        assertThatIllegalArgumentException().isThrownBy { tag.copy(name = "  ") }
        assertThatIllegalArgumentException().isThrownBy { tag.copy(collectionCount = -1) }
        assertThatIllegalArgumentException().isThrownBy { tag.copy(remembranceCount = -1) }
    }

    test("recitation allows an unstarted member but never negative progress or an unassigned id") {
        val progress = RecitationProgress(3L, 0)
        val summary = RecitationSummary(2L, 0, null)
        assertThat(progress.lastRecitedAt).isNull()
        assertThatIllegalArgumentException().isThrownBy { progress.copy(remembranceId = 0L) }
        assertThatIllegalArgumentException().isThrownBy { progress.copy(repeatCount = -1) }
        assertThatIllegalArgumentException().isThrownBy { summary.copy(collectionId = 0L) }
        assertThatIllegalArgumentException().isThrownBy { summary.copy(recitedCount = -1) }
    }
}
