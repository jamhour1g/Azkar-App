package com.azkar.domain.model

import com.azkar.domain.model.impl.RemembranceCollectionImpl
import com.azkar.domain.model.impl.RemembranceImpl
import com.azkar.domain.model.impl.TagImpl
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatIllegalArgumentException
import java.time.Instant
import java.util.Locale

val CollectionEditsSuite by testSuite("Editing a library collection") {
    val arabic = Locale.forLanguageTag("ar")
    val first = RemembranceImpl(id = 8L)
    val second = RemembranceImpl(id = 3L)
    val saved =
        RemembranceCollectionImpl(
            id = 47L,
            name = "الصباح",
            nameLocale = arabic,
            description = "أذكار الصباح",
            kind = CollectionKind.OFFICIAL,
            iconKey = "sunrise",
            coverImagePath = "dawn.webp",
            tags = setOf(TagImpl(name = "morning")),
            pinnedAt = Instant.ofEpochSecond(30),
            createdAt = Instant.ofEpochSecond(10),
            updatedAt = Instant.ofEpochSecond(20),
            lastOpenedAt = Instant.ofEpochSecond(50),
            homePinnedAt = Instant.ofEpochSecond(40),
            isFavorite = true,
            members = listOf(first, second),
            translations = mapOf(Locale.ENGLISH to LocalizedPair("Morning")),
            position = 6,
        )

    test("a rename preserves manual ordering, labels, membership, timestamps and translations") {
        val edited = saved.renamed("  الفجر  ")

        assertThat(edited.name).isEqualTo("الفجر")
        assertThat(edited).usingRecursiveComparison().ignoringFields("name").isEqualTo(saved)
        assertThat(edited.displayName(Locale.UK)).isEqualTo("Morning")
        assertThat(edited.displayDescription(Locale.UK)).isNull()
        assertThat(edited.displayDescription(arabic)).isEqualTo(saved.description)
    }

    test("the editor can clear a description and remove translations in the same edit") {
        val edited = saved.renamed("Dawn", "  ", emptyMap(), Locale.ENGLISH)

        assertThat(edited.nameLocale).isEqualTo(Locale.ENGLISH)
        assertThat(edited.displayName(arabic)).isEqualTo("Dawn")
        assertThat(edited.description).isNull()
        assertThat(edited.translations).isEmpty()
        assertThatIllegalArgumentException().isThrownBy { saved.renamed("  ") }
    }

    test("membership changes preserve the original order and leave the original snapshot untouched") {
        val added = RemembranceImpl(id = 2L)
        val edited = saved.withMember(added).withoutMember(8L)
        assertThat(edited.members).containsExactly(second, added)
        assertThat(edited.position).isEqualTo(saved.position)
        assertThat(saved.members).containsExactly(first, second)
    }

    test("adding an existing id or removing a missing one keeps the current snapshot") {
        assertThat(saved.withMember(RemembranceImpl(id = second.id, isFavorite = true))).isSameAs(saved)
        assertThat(saved.withoutMember(999L)).isSameAs(saved)
    }

    test("replacing the list keeps the caller's order and captures the member edits") {
        val starred = RemembranceImpl(id = second.id, isFavorite = true)
        val replacement = mutableListOf(starred, first)
        val edited = saved.withMembers(replacement)
        replacement.clear()

        assertThat(edited.members).containsExactly(starred, first)
        assertThat(edited).usingRecursiveComparison().ignoringFields("members").isEqualTo(saved)
    }

    test("a new collection owns its tags and translations and discards blank optional fields") {
        val tags = mutableSetOf(TagImpl(name = "travel"))
        val translations = mutableMapOf(arabic to LocalizedPair("السفر"))
        val shelf =
            RemembranceCollectionImpl(
                name = "  Travel  ",
                iconKey = "  ",
                coverImagePath = " ",
                tags = tags,
                translations = translations,
            )
        tags.clear()
        translations.clear()

        assertThat(shelf.name).isEqualTo("Travel")
        assertThat(shelf.iconKey).isNull()
        assertThat(shelf.coverImagePath).isNull()
        assertThat(shelf.tags.map { it.name }).containsExactly("travel")
        assertThat(shelf.displayName(arabic)).isEqualTo("السفر")
        assertThat(shelf.isPinned).isFalse()
        assertThat(shelf.isOnHome).isFalse()
    }
}
