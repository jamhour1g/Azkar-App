package com.azkar.data.repo.exposed

import com.azkar.data.table.CollectionMemberTable
import com.azkar.data.table.CollectionTable
import com.azkar.data.table.RemembranceTable
import com.azkar.data.table.RemembranceTranslationTable
import com.azkar.domain.model.ReminderPassage
import com.azkar.domain.repo.ReminderRepository
import com.azkar.domain.service.TransactionRunner
import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import org.jetbrains.exposed.v1.core.SortOrder
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.core.inList
import org.jetbrains.exposed.v1.jdbc.select
import java.util.Locale

class ExposedReminderRepository(
    private val transactions: TransactionRunner,
    private val logger: KLogger = KotlinLogging.logger {},
) : ReminderRepository {
    override suspend fun findCollectionIds(names: Set<String>): List<Long> =
        transactions.tx(logger, "Failed to read default reminder collections") {
            CollectionTable
                .select(CollectionTable.id)
                .where { CollectionTable.name inList names }
                .orderBy(CollectionTable.position to SortOrder.ASC_NULLS_LAST, CollectionTable.id to SortOrder.ASC)
                .map { it[CollectionTable.id].value }
        }

    override suspend fun findMemberIds(collectionIds: Set<Long>): Map<Long, List<Long>> {
        if (collectionIds.isEmpty()) return emptyMap()
        return transactions.tx(logger, "Failed to read collection membership") {
            (CollectionTable innerJoin CollectionMemberTable)
                .select(CollectionMemberTable.collectionId, CollectionMemberTable.remembranceId)
                .where { CollectionTable.id inList collectionIds }
                .orderBy(
                    CollectionTable.position to SortOrder.ASC_NULLS_LAST,
                    CollectionTable.id to SortOrder.ASC,
                    CollectionMemberTable.position to SortOrder.ASC,
                ).groupBy(
                    { it[CollectionMemberTable.collectionId].value },
                    { it[CollectionMemberTable.remembranceId].value },
                )
        }
    }

    override suspend fun findPassage(id: Long): ReminderPassage? =
        transactions.tx(logger, "Failed to read reminder passage id=$id") {
            val translations = RemembranceTranslationTable
            val rows =
                (RemembranceTable innerJoin translations)
                    .select(RemembranceTable.isFavorite, translations.localeCode, translations.text)
                    .where { RemembranceTable.id eq id }
                    .toList()
            val first = rows.firstOrNull() ?: return@tx null
            ReminderPassage(
                texts = rows.associate { Locale.forLanguageTag(it[translations.localeCode]) to it[translations.text] },
                isFavorite = first[RemembranceTable.isFavorite],
            )
        }
}
