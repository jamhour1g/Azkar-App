package com.azkar.ui.library.data

import com.azkar.domain.model.Remembrance
import java.util.Locale

/** Preserve a regional translation's key and IDs when the editor requests its base language. */
internal fun Remembrance.translationLocale(locale: Locale): Locale =
    if (locale in translations) locale else translations.keys.firstOrNull { it.language == locale.language } ?: locale

internal fun Remembrance.textIn(locale: Locale): String =
    translations[translationLocale(locale)]?.translationPair?.text.orEmpty()

internal data class ReadingPassage(
    val original: String,
    val translation: String,
    val explanation: String,
    val source: String,
) {
    val copyText: String
        get() = listOf(original, translation).filter(String::isNotBlank).joinToString("\n\n")
}
