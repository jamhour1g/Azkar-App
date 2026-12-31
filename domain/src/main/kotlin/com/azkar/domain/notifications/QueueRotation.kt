package com.azkar.domain.notifications

import java.time.LocalDateTime
import kotlin.random.Random

/** A fully skipped weighted cycle consumes its slot without publishing a passage. */
data class QueueTurn(
    val passageId: Long?,
    val progress: ReminderQueueProgress,
)

object QueueRotation {
    fun next(
        slot: LocalDateTime,
        config: ReminderQueueConfig,
        progress: ReminderQueueProgress,
        selection: QueueSelection,
        // Only callers working from a separate, partially loaded catalogue need to restrict the selection.
        loadedIds: Set<Long?>? = null,
        random: Random = Random.Default,
    ): QueueTurn? {
        val ids = if (loadedIds == null) selection.orderedIds else selection.orderedIds.filter { it in loadedIds }
        if (ids.isEmpty()) return null
        val fingerprint = fingerprint(config, ids)
        val cycle =
            if (progress.sourceFingerprint == fingerprint &&
                progress.nextIndex in progress.cycleOrder.indices
            ) {
                progress
            } else {
                val order =
                    QueueSchedule.cycleOrder(
                        itemIds = ids,
                        mode = config.mode,
                        random = random,
                        dropChance = { id ->
                            selection.owningCollections[id]
                                ?.mapNotNull { config.collectionDropChances[it.toString()] }
                                ?.minOrNull()
                                ?.coerceIn(0, 100)
                                ?: config.defaultDropChance
                        },
                    )
                ReminderQueueProgress(sourceFingerprint = fingerprint, cycleOrder = order)
            }
        val id = cycle.cycleOrder.getOrNull(cycle.nextIndex)
        val nextIndex = if (id == null) 0 else cycle.nextIndex + 1
        return QueueTurn(id, cycle.copy(nextIndex = nextIndex, lastDeliveredSlot = slot.toString()))
    }

    /**
     * What the current cycle was built from.
     *
     * The ids are joined in order rather than sorted, because the order is part of the source now:
     * rearranging the library changes the sequence the queue recites, and a sorted fingerprint would
     * not notice.
     */
    private fun fingerprint(
        config: ReminderQueueConfig,
        ids: List<Long>,
    ): String =
        listOf(
            ids.joinToString(","),
            config.mode.name,
            config.defaultDropChance,
            config.collectionDropChances.toSortedMap(),
        ).joinToString("|")
}
