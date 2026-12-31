package com.azkar.ui.library.data

import com.azkar.domain.model.Remembrance

/**
 * Fold each field once for the lifetime of a catalogue. Keeping the fields separate prevents
 * a match from straddling a source, a tag or two different translations.
 */
class RemembranceSearchIndex(
    remembrances: List<Remembrance>,
) {
    private val byId = remembrances.associateBy({ it.id }, { Entry(it, fieldsOf(it)) })

    fun matching(query: String): Map<Long?, Remembrance> {
        val key = query.trim().searchKey()
        return buildMap {
            for ((id, entry) in byId) {
                if (key.isEmpty() || entry.fields.any { it.contains(key) }) put(id, entry.remembrance)
            }
        }
    }

    private fun fieldsOf(remembrance: Remembrance): List<String> =
        buildList {
            remembrance.source?.let { add(it.searchKey()) }
            for (tag in remembrance.tags) {
                add(tag.name.searchKey())
                tag.translations.values.forEach { add(it.searchKey()) }
            }
            for (translation in remembrance.translations.values) {
                add(translation.translationPair.text.searchKey())
                add(translation.explanationPair.text.searchKey())
            }
        }

    private class Entry(
        val remembrance: Remembrance,
        val fields: List<String>,
    )
}
