package com.azkar.domain.model

import java.util.Locale

/** The fields a reminder displays, with language selection left to the caller. */
data class ReminderPassage(
    val texts: Map<Locale, String>,
    val isFavorite: Boolean,
)
