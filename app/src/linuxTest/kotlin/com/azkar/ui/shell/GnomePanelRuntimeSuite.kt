package com.azkar.ui.shell

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.azkar.domain.notifications.PrayerKey
import com.azkar.ui.home.PrayerRowState
import com.azkar.ui.notifications.GnomePrayerDisplay
import com.azkar.ui.notifications.NotificationPreferencesRepository
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.freedesktop.dbus.connections.AbstractConnection
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.exceptions.DBusException
import org.freedesktop.dbus.exceptions.DBusExecutionException
import org.freedesktop.dbus.interfaces.DBus
import org.freedesktop.dbus.interfaces.Properties
import org.koin.compose.koinInject
import java.io.IOException
import java.nio.file.Files
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val SHELL_PANEL = "com.azkar.PrayerPanel"
private const val EXTENSION_READY = "com.azkar.PrayerPanelExtension.Ready1"
private const val WATCHER = "org.kde.StatusNotifierWatcher"
private const val INDICATOR = "org.kde.StatusNotifierItem"
private const val WAIT_MILLIS = 10_000L

@OptIn(ExperimentalTestApi::class)
@Suppress("unused")
val GnomePanelRuntimeSuite by testSuite("GNOME prayer panel runtime") {
    test("the Shell owner takes over from AppIndicator and losing it restores the fallback") {
        withPrivatePrayerBus { openBus ->
            openBus().use { observer ->
                openBus().use { extension ->
                    val daemon =
                        observer.getRemoteObject(
                            "org.freedesktop.DBus",
                            "/org/freedesktop/DBus",
                            DBus::class.java,
                        )
                    val watcher = TestPrayerWatcher()
                    observer.exportObject(watcher)
                    observer.requestBusName(WATCHER)
                    val provisioned = AtomicBoolean()
                    val panel =
                        GnomePrayerPanel(
                            openBus = openBus,
                            provisionExtension = { provisioned.set(true) },
                            darkMenu = { true },
                        )
                    val app = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
                    val status = mutableStateOf<DesktopPrayerStatus?>(null)
                    val hidden = mutableStateOf(false)
                    val tray = mutableStateOf(gnomeTray())
                    var ownsTray = false
                    lateinit var disablePanel: () -> Unit

                    desktopShellTest(content = {
                        val scope = rememberCoroutineScope()
                        val preferences = observePrayerPreferences()
                        val owns = panel.Mount(status, app, tray.value, hidden.value)
                        SideEffect {
                            ownsTray = owns
                            disablePanel =
                                { scope.launch { preferences.setGnomePrayerDisplay(GnomePrayerDisplay.TRAY) } }
                        }
                    }) {
                        lateinit var fallback: String
                        waitUntil(timeoutMillis = WAIT_MILLIS) {
                            watcher.registrations.poll()?.also { fallback = it } != null
                        }
                        waitUntil(timeoutMillis = WAIT_MILLIS) { provisioned.get() && daemon.NameHasOwner(SHELL_PANEL) }
                        val indicator =
                            observer.getRemoteObject(fallback, "/StatusNotifierItem", Properties::class.java)
                        assertEquals("", indicator.Get<String>(INDICATOR, "XAyatanaLabel"))
                        runOnIdle {
                            assertTrue(ownsTray)
                            status.value = samplePrayerStatus()
                        }
                        waitUntil(timeoutMillis = WAIT_MILLIS) {
                            indicator.Get<String>(INDICATOR, "XAyatanaLabel") == status.value?.panelLabel
                        }

                        observer.releaseBusName(WATCHER)
                        observer.requestBusName(WATCHER)
                        waitUntil(timeoutMillis = WAIT_MILLIS) { watcher.registrations.poll() == fallback }

                        val shell =
                            observer.getRemoteObject(
                                SHELL_PANEL,
                                "/com/azkar/PrayerPanel",
                                GnomeShellPanelService::class.java,
                            )

                        fun snapshot(): ShellPanelSnapshot = Json.decodeFromString(shell.getSnapshot())

                        extension.requestBusName(EXTENSION_READY)
                        waitUntil(timeoutMillis = WAIT_MILLIS) { !daemon.NameHasOwner(fallback) }
                        waitUntil(timeoutMillis = WAIT_MILLIS) { snapshot().schedule.singleOrNull()?.next == true }
                        val light = snapshot()
                        assertEquals("Fajr", light.prayer)
                        assertEquals("05:00", light.schedule.single().time)
                        assertEquals("Hide", light.visibility)
                        assertFalse(light.hidden)
                        assertEquals(
                            listOf("pause-30", "pause-60", "pause-480"),
                            light.pauseMenu?.timedChoices?.map { it.action },
                        )

                        runOnIdle {
                            app.selectTheme(ThemePreference.DARK)
                            hidden.value = true
                            status.value = status.value?.copy(nextIsTomorrow = true)
                            tray.value =
                                tray.value.copy(menu = tray.value.menu.copy(pauseMenu = null, remindersPaused = true))
                        }
                        waitUntil(timeoutMillis = WAIT_MILLIS) {
                            snapshot().let { it.hidden && it.remindersPaused && it.palette != light.palette }
                        }
                        val dark = snapshot()
                        assertNotEquals(light.palette.surface, dark.palette.surface)
                        assertFalse(dark.schedule.single().next)
                        assertEquals(null, dark.pauseMenu)

                        watcher.registrations.clear()
                        extension.releaseBusName(EXTENSION_READY)
                        lateinit var restored: String
                        waitUntil(timeoutMillis = WAIT_MILLIS) {
                            watcher.registrations.poll()?.also { restored = it } != null
                        }
                        assertNotEquals(fallback, restored)
                        val restoredIndicator =
                            observer.getRemoteObject(restored, "/StatusNotifierItem", Properties::class.java)
                        assertEquals("", restoredIndicator.Get<String>(INDICATOR, "XAyatanaLabel"))

                        runOnIdle { disablePanel() }
                        waitUntil(timeoutMillis = WAIT_MILLIS) { !daemon.NameHasOwner(SHELL_PANEL) }
                        val menu = observer.getRemoteObject(restored, "/PrayerMenu", GnomePrayerMenu::class.java)
                        waitUntil(timeoutMillis = WAIT_MILLIS) {
                            menu.getGroupProperties(listOf(4), listOf("label")).isEmpty()
                        }
                    }
                }
            }
        }
    }

    test("display choices persist and reveal the layout setting for the selected surface") {
        val panel = GnomePrayerPanel()
        desktopShellTest(content = {
            AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                Column { PlatformPrayerPanelSetting(panel, observePrayerPreferences()) }
            }
        }) {
            val standardLayout = onNodeWithText("Standard panel menu layout")
            val trayLayout = onNodeWithText("System tray menu layout")

            fun clickChoice(label: String) = onNode(hasText(label) and hasClickAction()).performClick()

            standardLayout.assertDoesNotExist()
            trayLayout.assertDoesNotExist()
            clickChoice("GNOME extension")
            clickChoice("Standard panel")
            waitForLabel("Standard panel menu layout")
            standardLayout.assertIsDisplayed()
            trayLayout.assertDoesNotExist()

            clickChoice("Standard panel")
            clickChoice("System tray only")
            waitForLabel("System tray menu layout")
            trayLayout.assertIsDisplayed()
            standardLayout.assertDoesNotExist()

            clickChoice("System tray only")
            clickChoice("GNOME extension")
            waitForLabel("GNOME extension")
            standardLayout.assertDoesNotExist()
            trayLayout.assertDoesNotExist()
        }
    }

    test("Shell handles transport failures and propagates cancellation before provisioning") {
        val frames = flowOf(shellFrame(gnomeTray().menu))
        val connected = MutableStateFlow(false)

        suspend fun publish(openBus: () -> DBusConnection) =
            publishShellPanel(frames, connected, openBus, { error("No connection was opened") })

        listOf(
            DBusException("connect"),
            DBusExecutionException("disconnected"),
            IOException("transport"),
        ).forEach { failure ->
            publish { throw failure }
            assertFalse(connected.value)
        }
        val cancellation = CancellationException("fixture cancellation")
        val propagated = assertFailsWith<CancellationException> { publish { throw cancellation } }
        assertEquals(cancellation.message, propagated.message)
    }
}

@Composable
private fun observePrayerPreferences(): NotificationPreferencesRepository {
    val preferences = koinInject<NotificationPreferencesRepository>()
    LaunchedEffect(preferences) {
        preferences.observe(this)
        awaitCancellation()
    }
    return preferences
}

@OptIn(ExperimentalTestApi::class)
private fun SkikoComposeUiTest.waitForLabel(label: String) {
    waitUntil(timeoutMillis = WAIT_MILLIS) { onAllNodes(hasText(label)).fetchSemanticsNodes().isNotEmpty() }
}

private fun samplePrayerStatus() =
    DesktopPrayerStatus(
        prayerName = "Fajr",
        timeLabel = "05:00",
        remainingLabel = "10 minutes",
        countdownLabel = "Fajr in 10 minutes",
        today =
            listOf(
                PrayerRowState(PrayerKey.FAJR, "Fajr", "05:00", "05:00", isNext = true, notificationsEnabled = true),
            ),
        nextIsTomorrow = false,
    )

internal class TestPrayerWatcher : GnomePrayerWatcher {
    val registrations = LinkedBlockingQueue<String>()

    override fun getObjectPath(): String = "/StatusNotifierWatcher"

    override fun registerStatusNotifierItem(path: String) {
        check(path == "/StatusNotifierItem")
        registrations.add(checkNotNull(AbstractConnection.getCallInfo()?.source))
    }
}

private fun withPrivatePrayerBus(block: (() -> DBusConnection) -> Unit) {
    val config = Files.createTempFile("azkar-prayer-bus-", ".conf")
    try {
        Files.writeString(
            config,
            """
            <!DOCTYPE busconfig PUBLIC "-//freedesktop//DTD D-Bus Bus Configuration 1.0//EN"
             "http://www.freedesktop.org/standards/dbus/1.0/busconfig.dtd">
            <busconfig>
              <type>session</type>
              <listen>unix:tmpdir=/tmp</listen>
              <auth>EXTERNAL</auth>
              <policy context="default">
                <allow send_destination="*"/>
                <allow receive_sender="*"/>
                <allow own="*"/>
              </policy>
            </busconfig>
            """.trimIndent(),
        )
        val daemon =
            ProcessBuilder("dbus-daemon", "--config-file=$config", "--nofork", "--print-address=1")
                .redirectError(ProcessBuilder.Redirect.INHERIT)
                .start()
        try {
            val address =
                assertNotNull(daemon.inputReader().readLine(), "Private D-Bus daemon did not report an address")
            block { DBusConnectionBuilder.forAddress(address).withShared(false).build() }
        } finally {
            daemon.destroy()
            if (!daemon.waitFor(5, TimeUnit.SECONDS)) {
                daemon.destroyForcibly()
                check(daemon.waitFor(5, TimeUnit.SECONDS))
            }
        }
    } finally {
        Files.deleteIfExists(config)
    }
}
