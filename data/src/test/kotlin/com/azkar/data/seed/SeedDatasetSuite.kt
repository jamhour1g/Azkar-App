package com.azkar.data.seed

import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy

// TestBalloon generates the test entry point, but the IDE does not see that usage.
@Suppress("unused")
val SeedDatasetSuite by testSuite("Reviewed seed library") {
    test("unknown formats and empty libraries cannot replace the bundled library") {
        val dataset = SeedDataset.bundled
        dataset.copy(version = 99).assertRejected("Unsupported seed format")
        dataset.copy(remembrances = emptyList()).assertRejected("Seed library must not be empty")
        dataset.copy(collections = emptyList()).assertRejected("Seed library must not be empty")
    }

    test("a new label must have a distinct folded name and valid localized wording") {
        val dataset = SeedDataset.bundled
        val tag = dataset.tags.first().copy(key = "extra", name = "Extra")

        fun withTag(extra: SeedTag) = dataset.copy(tags = dataset.tags + extra)

        val duplicate = tag.copy(name = "  ${dataset.tags.first().name.uppercase()}  ")
        withTag(duplicate).assertRejected("Duplicate seed tag name")
        withTag(tag.copy(name = " ")).assertRejected("Blank seed tag name")
        withTag(tag.copy(nameLocale = "zz")).assertRejected("Missing canonical tag language")
        withTag(tag.copy(translations = tag.translations + ("fr" to " "))).assertRejected("Blank tag translation")
        withTag(tag.copy(translations = tag.translations + ("fr_FR" to "Nom"))).assertRejected("Invalid seed locale")
    }

    test("invalid passage wording and tag links are rejected before the database write") {
        val dataset = SeedDataset.bundled
        val first = dataset.remembrances.first()

        fun withPassage(item: SeedRemembrance) =
            dataset.copy(remembrances = listOf(item) + dataset.remembrances.drop(1))

        withPassage(first.copy(key = " ")).assertRejected("Blank or duplicate seed key")
        withPassage(first.copy(source = " ")).assertRejected("Blank source")
        val blank = first.translations + ("ar" to SeedTranslation(" "))
        withPassage(first.copy(translations = blank)).assertRejected("Blank remembrance text")
        withPassage(first.copy(tags = listOf("unknown-tag"))).assertRejected("Duplicate or dangling seed link")
    }

    test("a new shelf may reuse a passage but cannot duplicate it or omit its own wording") {
        val dataset = SeedDataset.bundled
        val shelf = dataset.collections.first().copy(key = "extra")

        fun withShelf(extra: SeedCollection) = dataset.copy(collections = dataset.collections + extra)

        withShelf(shelf).validate()
        withShelf(shelf.copy(members = emptyList())).assertRejected("Empty seed collection")
        withShelf(shelf.copy(members = shelf.members + shelf.members.first())).assertRejected("Duplicate or dangling")
        withShelf(shelf.copy(tag = "unknown-tag")).assertRejected("Unknown collection tag")
        withShelf(shelf.copy(name = " ")).assertRejected("Blank collection name")
        withShelf(shelf.copy(nameLocale = "zz")).assertRejected("Missing canonical collection language")
        val blank = shelf.translations + ("ar" to SeedCollectionTranslation(" "))
        withShelf(shelf.copy(translations = blank)).assertRejected("Blank collection translation")
    }

    test("timed collections use explicit contexts and post-prayer excludes prayer-internal text") {
        val dataset = SeedDataset.bundled

        fun members(key: String) = dataset.collections.single { it.key == key }.members

        assertThat(members("morning")).containsExactlyElementsOf((75..97).map { "muslim-data:$it" })
        assertThat(members("evening")).containsExactlyElementsOf((98..118).map { "muslim-data:$it" })
        assertThat(members("prayer")).containsExactlyElementsOf((66..73).map { "muslim-data:$it" })
        assertThat(members("morning-evening")).hasSize(13).doesNotHaveDuplicates()
        assertThat(members("morning")).doesNotContain("muslim-data:1", "muslim-data:119")
    }

    test("shared wording keeps distinct references and occasion context") {
        val rows = SeedDataset.bundled.remembrances.associateBy { it.key }
        val morning = rows.getValue("muslim-data:75")
        val evening = rows.getValue("muslim-data:98")
        assertThat(morning.translations.getValue("ar").text).isEqualTo(evening.translations.getValue("ar").text)
        assertThat(morning.translations.getValue("en").explanation).isEqualTo("Remembrance In the morning")
        assertThat(evening.translations.getValue("en").explanation).isEqualTo("Remembrance In the evening")
        assertThat(rows).hasSize(287)
    }

    test("rejects duplicate keys and dangling collection members before seeding") {
        val dataset = SeedDataset.bundled
        assertThatThrownBy {
            dataset.copy(remembrances = dataset.remembrances + dataset.remembrances.first()).validate()
        }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy {
            dataset.copy(collections = listOf(dataset.collections.first().copy(members = listOf("missing")))).validate()
        }.isInstanceOf(IllegalArgumentException::class.java)
    }

    test("rejects missing wording and unsupported grades but allows an absent explanation") {
        val dataset = SeedDataset.bundled
        val first = dataset.remembrances.first()
        assertThatThrownBy {
            dataset.copy(remembrances = listOf(first.copy(translations = emptyMap()))).validate()
        }.isInstanceOf(IllegalArgumentException::class.java)
        assertThatThrownBy {
            dataset.copy(remembrances = listOf(first.copy(grade = "INFERRED"))).validate()
        }.isInstanceOf(IllegalArgumentException::class.java)
        val withoutExplanations =
            first.copy(
                translations = first.translations.mapValues { it.value.copy(explanation = null) },
            )
        dataset.copy(remembrances = listOf(withoutExplanations) + dataset.remembrances.drop(1)).validate()
    }
}

private fun SeedDataset.assertRejected(reason: String) {
    assertThatThrownBy { validate() }
        .isInstanceOf(IllegalArgumentException::class.java)
        .hasMessageContaining(reason)
}
