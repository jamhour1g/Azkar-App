package com.azkar.domain.notifications

import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZonedDateTime

val SchedulingSuite by testSuite("Notification delivery decisions") {
    val now = ZonedDateTime.parse("2026-10-25T02:14:00+01:00[Europe/Berlin]")
    val since = now.minusHours(2).toInstant()
    val slot = now.withMinute(10)
    val empty = ReminderQueueProgress()

    test("after the only active weekday closes, the preview reaches the same day next week") {
        val late = ZonedDateTime.parse("2026-10-16T23:58Z")
        val config = ReminderQueueConfig(cadence = QueueCadence.INTERVAL, activeDays = setOf(DayOfWeek.FRIDAY))
        val opening = LocalDateTime.parse("2026-10-23T08:00")

        assertThat(DeliveryPolicy.nextQueueSlot(late.toInstant(), late.zone, config)).isEqualTo(opening)
        assertThat(DeliveryPolicy.dueQueueSlot(opening.atZone(late.zone), config, late.toInstant(), empty))
            .isEqualTo(opening)
    }

    test("a continuous weekday preview skips the weekend when the next slot crosses midnight") {
        val late = ZonedDateTime.parse("2026-10-16T23:58Z")
        val config = ReminderQueueConfig(activeDays = ReminderQueueConfig.WEEKDAYS)
        val monday = LocalDateTime.parse("2026-10-19T00:00")

        assertThat(DeliveryPolicy.nextQueueSlot(late.toInstant(), late.zone, config)).isEqualTo(monday)
        assertThat(DeliveryPolicy.dueQueueSlot(late.plusMinutes(2), config, late.toInstant(), empty)).isNull()
        assertThat(DeliveryPolicy.dueQueueSlot(monday.atZone(late.zone), config, late.toInstant(), empty))
            .isEqualTo(monday)
    }

    test("a continuous interval that does not divide a day starts over at midnight") {
        val late = LocalDateTime.parse("2026-10-16T23:58")
        val midnight = LocalDateTime.parse("2026-10-17T00:00")
        assertThat(ContinuousSchedule.nextSlot(late, 50)).isEqualTo(midnight)
        assertThat(ContinuousSchedule.dueSlot(midnight, 50)).isEqualTo(midnight)
    }

    test("the preview includes the exact pause deadline") {
        val config = ReminderQueueConfig(pausedUntilEpochMillis = slot.toInstant().toEpochMilli())
        assertThat(DeliveryPolicy.nextQueueSlot(since, now.zone, config)).isEqualTo(slot.toLocalDateTime())
    }

    test("after the final prayer the next occurrence uses tomorrow's calculation") {
        val location = PrayerLocationSettings()
        val late = ZonedDateTime.parse("2026-12-31T23:59:00+02:00[Asia/Hebron]")
        val tomorrow = late.toLocalDate().plusDays(1)
        val fajr = PrayerTimeCalculator.calculate(tomorrow, location).getValue(PrayerKey.FAJR)
        val next = PrayerTimeCalculator.nextPrayer(late, location)
        assertThat(next.key).isEqualTo(PrayerKey.FAJR)
        assertThat(next.at).isEqualTo(tomorrow.atTime(fajr).atZone(late.zone))
        assertThat(PrayerTimeCalculator.nextPrayer(next.at, location)).isEqualTo(next)
    }

    test("a slot at the pause deadline uses the second offset during a clock overlap") {
        val config = ReminderQueueConfig(pausedUntilEpochMillis = slot.toInstant().toEpochMilli())
        assertThat(DeliveryPolicy.dueQueueSlot(now, config, since, empty)).isEqualTo(slot.toLocalDateTime())
    }

    test("resuming between slots never replays the earlier slot") {
        val paused = ReminderQueueConfig().pausedFor(ReminderPauseDuration.ONE_HOUR, slot.toInstant())
        assertThat(DeliveryPolicy.dueQueueSlot(now, paused, since, empty)).isNull()
        val resumed = paused.resumedAt(now.toInstant())
        assertThat(DeliveryPolicy.dueQueueSlot(now, resumed, since, empty)).isNull()
        val next = slot.plusMinutes(10)
        assertThat(DeliveryPolicy.dueQueueSlot(next, resumed, since, empty)).isEqualTo(next.toLocalDateTime())
    }

    test("a shared passage uses its lowest configured drop chance, with the default for unconfigured owners") {
        val selection = QueueSources.fromMemberships(mapOf(4L to listOf(1L, 2L), 9L to listOf(2L), 8L to listOf(3L)))
        val config =
            ReminderQueueConfig(
                mode = QueueMode.WEIGHTED,
                collectionIds = listOf(4L, 9L, -1L, 4L, 8L),
                defaultDropChance = 100,
                collectionDropChances = mapOf("4" to 125, "9" to -5),
            ).validated()

        assertThat(config.collectionIds).containsExactly(4L, 9L, 8L)
        assertThat(config.collectionDropChances).isEqualTo(mapOf("4" to 100, "9" to 0))
        val turn = requireNotNull(QueueRotation.next(slot.toLocalDateTime(), config, empty, selection))
        assertThat(turn.progress.cycleOrder).containsExactly(2L)
        assertThat(turn.passageId).isEqualTo(2L)
    }

    test("a skipped weighted cycle consumes its slot exactly once") {
        val config = ReminderQueueConfig(mode = QueueMode.WEIGHTED, defaultDropChance = 100)
        val selection = QueueSelection(listOf(1L), emptyMap())
        val turn = requireNotNull(QueueRotation.next(slot.toLocalDateTime(), config, empty, selection, setOf(1L)))
        assertThat(turn.passageId).isNull()
        assertThat(DeliveryPolicy.dueQueueSlot(now, config, since, turn.progress)).isNull()
    }

    test("rotation resumes a saved cycle and rebuilds when sources change") {
        val config = ReminderQueueConfig(mode = QueueMode.MANUAL)
        val selection = QueueSelection(listOf(1L, 2L, 3L), emptyMap())
        val at = slot.toLocalDateTime()
        val loaded = setOf(1L, 2L)
        val first = requireNotNull(QueueRotation.next(at, config, empty, selection, loaded))
        assertThat(first.passageId).isEqualTo(1L)
        val next = at.plusMinutes(10)
        assertThat(QueueRotation.next(next, config, first.progress, selection, loaded)?.passageId).isEqualTo(2L)
        assertThat(QueueRotation.next(next, config, first.progress, selection, setOf(3L))?.passageId).isEqualTo(3L)
        assertThat(QueueRotation.next(next, config, first.progress, selection, emptySet())).isNull()
    }

    test("each prayer commit preserves previous deliveries and excludes disabled prayers") {
        val at = LocalDateTime.parse("2026-12-30T18:00")
        val times = PrayerKey.entries.associateWith { at.toLocalTime() }
        val flags = mapOf(PrayerKey.MAGHRIB to true, PrayerKey.ISHA to true, PrayerKey.ASR to false)
        val deliveries = DeliveryPolicy.duePrayers(at, at, times, flags, PrayerNotificationProgress())
        assertThat(deliveries.map { it.key }).containsExactly(PrayerKey.MAGHRIB, PrayerKey.ISHA)
        assertThat(deliveries.first().progress.lastDeliveredLocalDates).containsOnlyKeys("maghrib")
        val saved = deliveries.last().progress
        assertThat(saved.lastDeliveredLocalDates).containsOnlyKeys("maghrib", "isha")
        assertThat(DeliveryPolicy.duePrayers(at, at, times, flags, saved)).isEmpty()
        assertThat(DeliveryPolicy.duePrayers(at.plusDays(1), at, times, flags, saved)).hasSize(2)
    }
}
