package com.azkar.ui.notifications

import com.azkar.domain.notifications.PrayerCalculationMethod
import com.azkar.domain.notifications.PrayerKey
import com.azkar.domain.notifications.QueueMode
import com.azkar.domain.notifications.ReminderQueueProgress
import com.azkar.settings.withInMemorySettings
import de.infix.testBalloon.framework.core.testSuite
import dev.nucleusframework.autolaunch.AutoLaunchResult
import dev.nucleusframework.autolaunch.AutoLaunchState
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

val NotificationSettingsStateSuite by testSuite("Notification settings writes") {
    test("manual coordinates are validated before writing and reseeded after saving") {
        runTest {
            withInMemorySettings { scope, store, _ ->
                val preferences = NotificationPreferencesRepository(store)
                val state = NotificationSettingsState(scope, preferences)
                val original = preferences.prayerLocation.value
                val prayer = state.prayer

                prayer.editDraft { it.with(city = "  Hebron ", latitude = "north", longitude = " 35.1 ") }
                prayer.saveLocation()
                assertEquals(LocationNotice.InvalidCoordinates, prayer.notice)
                assertEquals(original, preferences.prayerLocation.value)

                prayer.editDraft { it.with(latitude = " 31.5 ", zoneId = "Invalid/Zone") }
                prayer.saveLocation()
                assertEquals(LocationNotice.InvalidTimeZone, prayer.notice)
                assertEquals(original, preferences.prayerLocation.value)

                prayer.editDraft { it.with(zoneId = " Asia/Hebron ") }
                prayer.saveLocation()

                val expected =
                    original.copy(
                        city = "Hebron",
                        latitude = 31.5,
                        longitude = 35.1,
                        zoneId = "Asia/Hebron",
                        autoDetect = false,
                    )
                assertEquals(LocationNotice.Saved, prayer.notice)
                assertEquals(expected, preferences.prayerLocation.value)
                assertEquals(PrayerLocationDraft.of(expected), state.locationDraft)
            }
        }
    }

    test("detecting a location updates the draft and preserves the selected method") {
        runTest {
            val engine =
                jsonEngine(
                    """
                    {
                        "latitude": 31.5,
                        "longitude": 35.1,
                        "city": "Hebron",
                        "country_name": "Palestine",
                        "timezone": "Asia/Hebron"
                    }
                    """.trimIndent(),
                )
            engine.use {
                LocationDetector(testHttpClient(engine)).use { detector ->
                    withInMemorySettings { _, store, _ ->
                        val preferences = NotificationPreferencesRepository(store)
                        val original = preferences.prayerLocation.value.copy(method = PrayerCalculationMethod.KARACHI)
                        preferences.savePrayerLocation(original)
                        val state =
                            coroutineScope {
                                NotificationSettingsState(this, preferences, locationDetector = detector).also {
                                    it.prayer.detectLocation()
                                }
                            }

                        val saved = preferences.prayerLocation.value
                        assertEquals(LocationNotice.Detected("Hebron, Palestine"), state.prayer.notice)
                        assertEquals(PrayerCalculationMethod.KARACHI, saved.method)
                        assertTrue(saved.autoDetect)
                        assertEquals("Asia/Hebron", saved.zoneId)
                        assertEquals(PrayerLocationDraft.of(saved), state.locationDraft)
                    }
                }
            }
        }
    }

    test("a refused location lookup leaves the saved coordinates and unsaved draft intact") {
        runTest {
            jsonEngine("""{"error":true}""", HttpStatusCode.ServiceUnavailable).use { engine ->
                LocationDetector(testHttpClient(engine)).use { detector ->
                    withInMemorySettings { _, store, _ ->
                        val preferences = NotificationPreferencesRepository(store)
                        val original = preferences.prayerLocation.value
                        val draft = PrayerLocationDraft.of(original).with(city = "Unsaved city")
                        val state =
                            coroutineScope {
                                NotificationSettingsState(this, preferences, locationDetector = detector).also {
                                    it.prayer.editDraft { draft }
                                    it.prayer.detectLocation()
                                }
                            }

                        assertEquals(LocationNotice.Unavailable("Location lookup failed (503)"), state.prayer.notice)
                        assertEquals(original, preferences.prayerLocation.value)
                        assertEquals(draft, state.locationDraft)
                    }
                }
            }
        }
    }

    test("search without a provider settles the busy state and explains the missing results") {
        runTest {
            withInMemorySettings { _, store, _ ->
                val preferences = NotificationPreferencesRepository(store)
                val state = NotificationSettingsState(this, preferences)
                state.prayer.updateSearchQuery("  Hebron  ")
                testScheduler.advanceUntilIdle()

                assertEquals("  Hebron  ", state.prayer.searchQuery)
                assertEquals(LocationNotice.SearchFailed(null), state.prayer.notice)
                assertTrue(state.prayer.suggestions.isEmpty())
                assertFalse(state.prayer.isSearching)
            }
        }
    }

    test("missing desktop capabilities report notices on their own editors") {
        runTest {
            withInMemorySettings { scope, store, _ ->
                val preferences = NotificationPreferencesRepository(store)
                val state = NotificationSettingsState(scope, preferences)

                state.prayer.detectLocation()
                state.notifications.refreshStartOnLogin()
                assertEquals(LocationNotice.Unavailable(null), state.prayer.notice)
                assertEquals(StartupNotice.Unsupported, state.notifications.notice)
                assertFalse(state.notifications.canChangeStartup)

                state.notifications.openStartupSystemSettings()
                assertEquals(StartupNotice.Unavailable(null), state.notifications.notice)
                state.notifications.setStartOnLogin(true)
                assertEquals(StartupNotice.Unsupported, state.notifications.notice)
                assertFalse(state.notifications.isUpdatingStartup)
                assertFalse(preferences.startOnLogin.value)
                assertEquals(LocationNotice.Unavailable(null), state.prayer.notice)
            }
        }
    }

    test("startup failures are reported and a second change is ignored while the first is queued") {
        runTest {
            withInMemorySettings { _, store, _ ->
                val preferences = NotificationPreferencesRepository(store)
                var reads = 0
                val changes = mutableListOf<Boolean>()
                val registration =
                    StartupRegistration(
                        readState = {
                            if (++reads == 1) error("login manager unavailable")
                            AutoLaunchState.DISABLED
                        },
                        changeEnabled = {
                            changes += it
                            AutoLaunchResult.BLOCKED_BY_POLICY
                        },
                        legacyPaths = emptyList(),
                        packaged = true,
                        ioDispatcher = StandardTestDispatcher(testScheduler),
                    )
                val state = NotificationSettingsState(this, preferences, startupRegistration = registration)
                val editor = state.notifications

                editor.refreshStartOnLogin()
                assertEquals(StartupNotice.Unavailable("login manager unavailable"), editor.notice)
                assertFalse(editor.canChangeStartup)
                editor.refreshStartOnLogin()
                assertNull(editor.notice)
                assertTrue(editor.canChangeStartup)

                editor.setStartOnLogin(true)
                editor.setStartOnLogin(false)
                editor.refreshStartOnLogin()
                assertTrue(editor.isUpdatingStartup)
                assertFalse(editor.canChangeStartup)
                testScheduler.advanceUntilIdle()

                assertEquals(listOf(true), changes)
                assertEquals(3, reads)
                assertEquals(StartupNotice.ManagedByPolicy, editor.notice)
                assertFalse(editor.isUpdatingStartup)
                assertFalse(preferences.startOnLogin.value)
            }
        }
    }

    test("prayer sound controls preserve the independent reminder audio settings") {
        runTest {
            withInMemorySettings { scope, store, _ ->
                val preferences = NotificationPreferencesRepository(store)
                val state = NotificationSettingsState(scope, preferences)

                state.updateAudio { it.copy(notificationsEnabled = false, notificationVolume = 0.2f) }
                state.setAllPrayerSoundsEnabled(false)
                val muted = preferences.audio.value
                assertFalse(muted.prayerEnabled)
                assertTrue(PrayerKey.entries.none(muted::isPrayerSoundEnabled))

                state.setAllPrayerSoundsEnabled(true)
                val restored = preferences.audio.value
                assertTrue(restored.prayerEnabled)
                assertTrue(PrayerKey.entries.all(restored::isPrayerSoundEnabled))
                assertFalse(restored.notificationsEnabled)
                assertEquals(0.2f, restored.notificationVolume)
            }
        }
    }

    test("library reminder sources mirror schedule edits and committed progress") {
        runTest {
            withInMemorySettings { scope, store, _ ->
                val preferences = NotificationPreferencesRepository(store)
                val sources = QueueReminderSources(preferences, scope)
                preferences.updateQueue { it.copy(enabled = true, mode = QueueMode.WEIGHTED) }

                sources.setEnabled(42L, true)
                assertEquals(setOf(42L), sources.enabledCollectionIds)
                assertTrue(sources.isWeighted)
                sources.setDropChance(42L, -10)
                assertEquals(0, sources.queueConfig.collectionDropChances["42"])
                sources.setDropChance(42L, 120)
                assertEquals(100, sources.queueConfig.collectionDropChances["42"])

                val progress = ReminderQueueProgress(cycleOrder = listOf(7L), nextIndex = 1)
                val committed = preferences.commitQueueSlot(sources.queueConfig, progress)
                assertTrue(committed)
                assertEquals(progress, sources.queueProgress)

                sources.setEnabled(42L, false)
                assertTrue(sources.enabledCollectionIds.isEmpty())
                assertEquals(preferences.queue.value, sources.queueConfig)
            }
        }
    }
}
