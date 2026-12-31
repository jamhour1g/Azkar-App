package com.azkar.domain.repo

import com.azkar.domain.model.ReminderPassage

/** Small reads for the reminder queue, independent of library screen state. */
interface ReminderRepository {
    /** Matching shelves in library order for the first-run defaults. */
    suspend fun findCollectionIds(names: Set<String>): List<Long>

    /** Nonempty selected shelves in library order, each with its passage ids in recitation order. */
    suspend fun findMemberIds(collectionIds: Set<Long>): Map<Long, List<Long>>

    /** Read the passage and favorite flag without its explanations and tags. */
    suspend fun findPassage(id: Long): ReminderPassage?
}
