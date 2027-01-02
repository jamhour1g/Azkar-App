package com.azkar.background

import com.azkar.ui.notifications.AudioPreferences
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationContent
import com.azkar.ui.notifications.NotificationNotice
import com.azkar.ui.notifications.presentation.NotificationPresentationSettings
import com.azkar.updates.UpdateStatus
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.assertj.core.api.Assertions.assertThat
import java.io.ByteArrayOutputStream
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("unused")
val BackgroundLifecycleSuite by testSuite("Background lifecycle") {
    val plan = BackgroundPlan(100, 200, "Fajr", "Open", "Quit", emptyList())

    test("handoff waits for audio to finish and shuts down on commit") {
        runTest {
            val events = mutableListOf<String>()
            attemptBackgroundHandoff(
                isPlaying = { currentTime < 2_600 },
                transfer = {
                    assertThat(currentTime).isEqualTo(3_000)
                    events += "transfer"
                    true
                },
                samePoll = { error("Commit does not require a second check") },
                shutdown = { events += "shutdown" },
                markUnavailable = { error("Commit succeeded") },
            )
            assertThat(events).containsExactly("transfer", "shutdown")
        }
    }

    test("failed handoff is suppressed only if its poll remains current") {
        runTest {
            val outcomes = mutableListOf<String>()
            attemptBackgroundHandoff(
                isPlaying = { false },
                transfer = { error("Helper failed") },
                samePoll = { true },
                shutdown = { error("Helper failed") },
                markUnavailable = { outcomes += "unavailable" },
            )
            attemptBackgroundHandoff(
                isPlaying = { false },
                transfer = { false },
                samePoll = { false },
                shutdown = { error("Helper refused") },
                markUnavailable = { error("A newer poll should get its own attempt") },
            )
            assertThat(outcomes).containsExactly("unavailable")
        }
    }

    test("active notices, audio, and updates block the final idle check") {
        assertThat(desktopIdle(false, false, UpdateStatus.Current)).isTrue()
        assertThat(desktopIdle(true, false, UpdateStatus.Current)).isFalse()
        assertThat(desktopIdle(false, true, UpdateStatus.Current)).isFalse()
        assertThat(desktopIdle(false, false, UpdateStatus.Installing)).isFalse()
        assertThat(desktopIdle(false, false, UpdateStatus.Downloading("1.0", 50.0))).isFalse()
    }

    test("a portable tray wakes on activation, scheduled time, or explicit quit") {
        runTest {
            val dispatcher = StandardTestDispatcher(testScheduler)
            assertThat(
                awaitWake(plan, CompletableDeferred(), dispatcher, now = { 100 }, listen = { open ->
                    delay(50)
                    open()
                }),
            ).isEqualTo(TrayWake.OPEN)
            val before = currentTime
            assertThat(
                awaitWake(
                    plan,
                    CompletableDeferred(),
                    dispatcher,
                    now = { if (currentTime - before >= 2_000) 200 else 100 },
                    listen = {},
                ),
            ).isEqualTo(TrayWake.SCHEDULE)
            assertThat(awaitWake(plan, CompletableDeferred(TrayWake.QUIT), dispatcher, now = { 100 }, listen = {}))
                .isEqualTo(TrayWake.QUIT)
        }
    }

    test("the portable child waits for its parent, consumes commit, then removes the tray before relaunch") {
        runTest {
            val reasons = listOf(null, TrayWake.OPEN, TrayWake.SCHEDULE, TrayWake.QUIT)
            for (reason in reasons) {
                val directory = Files.createTempDirectory("azkar-test-portable-child-")
                val events = mutableListOf<String>()
                try {
                    val before = currentTime
                    finishPortableTray(
                        directory,
                        parentAlive = {
                            assertThat(directory.resolve("ready")).exists()
                            if (reason != null && currentTime == before) Files.createFile(directory.resolve("commit"))
                            currentTime == before
                        },
                        startListener = {
                            assertThat(directory).doesNotExist()
                            events += "listen"
                            true
                        },
                        awaitReason = { checkNotNull(reason) },
                        removeTray = { events += "remove" },
                        launch = { args -> events += "launch ${args.joinToString()}" },
                    )
                    val expected =
                        when (reason) {
                            null -> listOf("remove")
                            TrayWake.OPEN -> listOf("listen", "remove", "launch ")
                            TrayWake.SCHEDULE -> listOf("listen", "remove", "launch --start-hidden")
                            TrayWake.QUIT -> listOf("listen", "remove")
                        }
                    assertThat(events).containsExactlyElementsOf(expected)
                } finally {
                    directory.toFile().deleteRecursively()
                }
            }
        }
    }

    test("background publishing carries full passages, current sound choices, and framed JSON") {
        var audio = AudioPreferences(notificationFile = "reminder.wav", notificationVolume = 0.4f)
        val presentation = NotificationPresentationSettings()
        val publisher = BackgroundPublisher({ audio }, { presentation })
        val remembrance =
            NotificationNotice(
                "Reminder",
                "Short preview",
                NotificationAction.Remembrance(42),
                NotificationContent.Remembrance("Full passage", 1, 2),
            )
        val plain = NotificationNotice("Update", "Available", NotificationAction.OpenApp)
        publisher.publish(remembrance)
        audio = audio.copy(notificationsEnabled = false)
        publisher.publish(remembrance)
        publisher.publish(plain)
        publisher.dispose()
        assertThat(publisher.latestAction).isEqualTo(NotificationAction.OpenApp)
        val spoken =
            BackgroundNotice(
                "Reminder",
                "Full passage",
                42,
                presentation.durationFor(remembrance),
                "reminder.wav",
                0.4f,
            )
        assertThat(publisher.notices).containsExactly(
            spoken,
            spoken.copy(audio = null, volume = 0f),
            BackgroundNotice("Update", "Available", null, presentation.durationFor(plain), null, 0f),
        )

        val published = plan.copy(notices = publisher.notices)
        val output = ByteArrayOutputStream()
        writeBackgroundPlan(published, output)
        val frame = output.toString(Charsets.UTF_8)
        assertThat(frame).startsWith("AZKAR_PLAN ").endsWith("\n")
        assertThat(
            Json.decodeFromString<BackgroundPlan>(frame.removePrefix("AZKAR_PLAN ").trimEnd()),
        ).isEqualTo(published)
    }
}
