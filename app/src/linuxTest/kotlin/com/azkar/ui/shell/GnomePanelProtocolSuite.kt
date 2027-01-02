package com.azkar.ui.shell

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.ui.graphics.Color
import com.azkar.domain.notifications.ReminderPauseDuration
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.notifications.PrayerMenuLayout
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.UInt32
import org.freedesktop.dbus.types.Variant
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("unused")
val GnomePanelProtocolSuite by testSuite("GNOME prayer panel protocols") {
    test("Shell publishes the extension snapshot and signals only changes to serialized data") {
        val initial = shellFrame(gnomeTray().menu)
        val service = ShellPanelService(initial) { null }
        val signals = mutableListOf<Properties.PropertiesChanged>()
        val snapshot = Json.parseToJsonElement(service.getSnapshot()).jsonObject
        assertEquals("/com/azkar/PrayerPanel", service.getObjectPath())
        assertEquals("الفجر", snapshot.getValue("prayer").jsonPrimitive.content)
        assertEquals("true", snapshot.getValue("hidden").jsonPrimitive.content)
        assertEquals(
            "#000000",
            snapshot
                .getValue("palette")
                .jsonObject
                .getValue("surface")
                .jsonPrimitive.content,
        )
        val schedule =
            snapshot
                .getValue("schedule")
                .jsonArray
                .single()
                .jsonObject
        assertEquals("fajr", schedule.getValue("key").jsonPrimitive.content)
        assertEquals("true", schedule.getValue("next").jsonPrimitive.content)
        val choices =
            snapshot
                .getValue("pauseMenu")
                .jsonObject
                .getValue("timedChoices")
                .jsonArray
        assertEquals(
            listOf("pause-30", "pause-60", "pause-480"),
            choices.map {
                it.jsonObject
                    .getValue("action")
                    .jsonPrimitive.content
            },
        )

        service.update(initial.copy(menu = gnomeTray().menu), signals::add)
        assertTrue(signals.isEmpty())
        service.update(initial.copy(snapshot = initial.snapshot.copy(hidden = false, pauseMenu = null)), signals::add)
        val signal = signals.single()
        assertEquals(service.getObjectPath(), signal.path)
        assertEquals("com.azkar.PrayerPanel1", signal.parameters[0])
        val changed = signal.parameters[1] as Map<*, *>
        assertEquals(service.getSnapshot(), (changed["Snapshot"] as Variant<*>).value)
        assertNull(Json.parseToJsonElement(service.getSnapshot()).jsonObject["pauseMenu"])
    }

    test("Shell accepts only the current extension owner and dispatches only enabled actions") {
        val clicks = mutableListOf<String>()
        val initial = shellFrame(gnomeTray(clicks).menu)
        var source: String? = ":1.10"
        val service = ShellPanelService(initial) { source }

        service.runAction("open")
        service.logEvent("info", "no owner")
        service.extensionOwner = ":1.11"
        service.runAction("quit")
        service.logEvent("error", "wrong sender")
        assertTrue(clicks.isEmpty())

        source = ":1.11"
        listOf("open", "visibility", "reminders", "pause-30", "pause-60", "pause-480", "quit", "unknown")
            .forEach(service::runAction)
        service.logEvent("info", "ready\n" + "x".repeat(1_024))
        service.logEvent("error", "failed\u0000")
        service.logEvent("unknown", "ignored")
        assertEquals(listOf("Open", "Hide", "Pause indefinitely", "HALF_HOUR", "EIGHT_HOURS", "Quit"), clicks)

        val replacement = mutableListOf<String>()
        val updated = gnomeTray(replacement).menu.copy(panelVisibility = null, pauseMenu = null)
        service.update(initial.copy(menu = updated)) { error("Menu callbacks are outside the wire snapshot") }
        listOf("visibility", "pause-30", "open").forEach(service::runAction)
        assertEquals(listOf("Open"), replacement)
    }

    test("AppIndicator publishes label and pixmap changes independently") {
        val clicks = mutableListOf<String>()
        val tray = gnomeTray(clicks)
        var renderCount = 0
        val item =
            GnomePrayerItem(gnomeContent(tray)) {
                renderCount++
                GnomePrayerPixmap(1, 1, byteArrayOf(if (it.menu.remindersPaused) 1 else 0, 2, 3, 4))
            }
        val labels = mutableListOf<Properties.PropertiesChanged>()
        val icons = mutableListOf<GnomePrayerIndicator.NewIcon>()
        assertEquals("/StatusNotifierItem", item.getObjectPath())
        assertEquals("azkar-prayer", item.getId())
        assertEquals("Azkar", item.getTitle())
        assertEquals("Active", item.getStatus())
        assertEquals("/PrayerMenu", item.getMenu().path)
        assertContentEquals(byteArrayOf(0, 2, 3, 4), item.getIconPixmap().single().pixels)
        item.activate(10, 20)
        assertEquals(listOf("primary"), clicks)

        item.publishLabel("Fajr", labels::add)
        item.publishPause(tray, icons::add)
        assertTrue(labels.isEmpty())
        assertTrue(icons.isEmpty())
        assertEquals(1, renderCount)

        item.publishLabel("", labels::add)
        val label = labels.single()
        assertEquals(item.getObjectPath(), label.path)
        assertEquals("org.kde.StatusNotifierItem", label.parameters[0])
        val changed = label.parameters[1] as Map<*, *>
        assertEquals("", (changed["XAyatanaLabel"] as Variant<*>).value)
        assertEquals("", item.getLabel())

        val paused = tray.copy(menu = tray.menu.copy(remindersPaused = true))
        item.publishPause(paused, icons::add)
        item.publishPause(paused, icons::add)
        assertEquals(item.getObjectPath(), icons.single().path)
        assertEquals(2, renderCount)
        assertContentEquals(byteArrayOf(1, 2, 3, 4), item.getIconPixmap().single().pixels)
    }

    test("AppIndicator menu preserves wire IDs, submenu depth, and action availability across revisions") {
        val clicks = mutableListOf<String>()
        val content = gnomeContent(gnomeTray(clicks))
        var renders = 0
        val menu =
            GnomePrayerMenuItem(content) { _, _, _ ->
                renders++
                byteArrayOf(9)
            }
        val signals = mutableListOf<GnomePrayerMenu.LayoutUpdated>()
        assertEquals(UInt32(3), menu.getVersion())
        assertFalse(menu.aboutToShow(0))
        assertEquals(UInt32(1), menu.getLayout(0, 0, emptyList()).revision)
        assertTrue(
            menu
                .getLayout(0, 0, emptyList())
                .item.children
                .isEmpty(),
        )
        val topLevel = menu.getLayout(0, 1, emptyList()).item.nodes()
        assertEquals(listOf(1, 2, 3, 4, 100, 6, 7), topLevel.map { it.id })
        assertTrue(topLevel.single { it.id == 100 }.children.isEmpty())
        assertEquals(
            "separator",
            topLevel
                .single { it.id == 2 }
                .properties
                .getValue("type")
                .value,
        )
        val submenu =
            menu
                .getLayout(0, -1, emptyList())
                .item
                .nodes()
                .single { it.id == 100 }
        assertEquals("submenu", submenu.properties.getValue("children-display").value)
        assertContentEquals(byteArrayOf(9), submenu.properties.getValue("icon-data").value as ByteArray)
        assertEquals(listOf(130, 160, 580, 101), submenu.nodes().map { it.id })
        assertTrue(submenu.nodes().none { "icon-data" in it.properties })
        assertTrue(
            menu
                .getLayout(100, 0, emptyList())
                .item.children
                .isEmpty(),
        )
        assertEquals(
            4,
            menu
                .getLayout(100, 1, emptyList())
                .item.children.size,
        )
        assertTrue(
            menu
                .getLayout(999, -1, emptyList())
                .item.properties
                .isEmpty(),
        )
        assertEquals(1, renders)

        val group = menu.getGroupProperties(listOf(0, 160, 999), listOf("enabled", "children-display"))
        assertEquals(listOf(0, 160), group.map { it.id })
        assertEquals(setOf("children-display"), group.first().properties.keys)
        assertEquals(
            false,
            group
                .last()
                .properties
                .getValue("enabled")
                .value,
        )
        assertEquals(12, menu.getGroupProperties(emptyList(), emptyList()).size)

        fun click(id: Int) = menu.event(id, "clicked", Variant(""), UInt32(0))
        menu.event(3, "hovered", Variant(""), UInt32(0))
        listOf(0, 1, 2, 3, 4, 5, 100, 130, 160, 580, 101, 7, 999).forEach(::click)
        assertEquals(listOf("Open", "Hide", "HALF_HOUR", "EIGHT_HOURS", "Pause indefinitely", "Quit"), clicks)

        menu.publish(content, signals::add)
        assertTrue(signals.isEmpty())
        val resumed = content.tray.menu.copy(pauseMenu = null, remindersPaused = true)
        val updated =
            content.copy(
                tray = content.tray.copy(menu = resumed),
                panelVisible = true,
                menuTint = Color.White,
            )
        menu.publish(updated, signals::add)
        val update = signals.single()
        assertEquals(menu.getObjectPath(), update.path)
        assertEquals(listOf(UInt32(2), 0), update.parameters.toList())
        val layout = menu.getLayout(0, -1, emptyList())
        assertEquals(UInt32(2), layout.revision)
        assertEquals(listOf(3, 5, 6, 7), layout.item.nodes().map { it.id })
        assertEquals(2, renders)
        click(130)
        click(5)
        assertEquals(listOf("Quit", "Pause indefinitely"), clicks.takeLast(2))
    }

    test("AppIndicator uses the visible surface's layout and retains schedule IDs") {
        val tray = gnomeTray()
        val schedule = listOf(tray.menu.countdown.copy(label = "Fajr"), tray.menu.countdown.copy(label = "Maghrib"))
        val extendedTray = tray.copy(menu = tray.menu.copy(schedule = schedule, trayLayout = PrayerMenuLayout.EXTENDED))
        val hidden = gnomeContent(extendedTray)
        assertEquals(listOf(9, 10, 8, 3, 4, 5, 6, 7), hidden.menuEntries().map { it.first })
        assertEquals(schedule, hidden.menuEntries().take(2).map { it.second })
        assertEquals(listOf(3, 5, 6, 7), hidden.copy(panelVisible = true).menuEntries().map { it.first })
        val extendedPanel = hidden.copy(panelVisible = true, panelLayout = PrayerMenuLayout.EXTENDED)
        assertEquals(listOf(9, 10, 8, 3, 4, 5, 6, 7), extendedPanel.menuEntries().map { it.first })
    }
}

private fun GnomePrayerMenuNode.nodes(): List<GnomePrayerMenuNode> = children.map { it.value as GnomePrayerMenuNode }

private fun gnomeContent(tray: ReminderTrayContent): GnomePrayerContent =
    GnomePrayerContent("Fajr", tray, Color.Black, panelVisible = false, panelLayout = PrayerMenuLayout.COMPACT)

internal fun gnomeTray(clicks: MutableList<String> = mutableListOf()): ReminderTrayContent {
    val icon = Icons.Default.Home

    fun entry(
        label: String,
        enabled: Boolean = true,
    ) = TrayMenuEntry(label, icon, { clicks += label }, enabled)
    return ReminderTrayContent(
        tooltip = "Azkar",
        icon = icon,
        primaryAction = { clicks += "primary" },
        menu =
            PrayerTrayMenuContent(
                countdown = entry("Fajr in 10 minutes", enabled = false),
                openApp = entry("Open"),
                reminders = entry("Pause indefinitely"),
                quit = entry("Quit"),
                iconRenderProperties = trayIconRenderProperties(DesktopPlatform.LINUX),
                panelVisibility = entry("Hide"),
                pauseMenu =
                    ReminderPauseMenu(
                        "Pause reminders",
                        ReminderPauseDuration.entries.associateWith { entry(it.name, enabled = it.minutes != 60) },
                    ),
            ),
    )
}

internal fun shellFrame(menu: PrayerTrayMenuContent): ShellPanelFrame =
    ShellPanelFrame(
        snapshot =
            ShellPanelSnapshot(
                palette = ShellPalette("#000000", "#ffffff", "#333333", "#111111", "#00ff00"),
                hidden = true,
                appName = "Azkar",
                prayer = "الفجر",
                time = "05:00",
                remaining = "10 minutes",
                scheduleTitle = "Today's Prayer Times",
                schedule = listOf(ShellScheduleRow("fajr", "الفجر", "05:00", next = true)),
                open = menu.openApp.label,
                visibility = menu.panelVisibility?.label.orEmpty(),
                reminders = menu.reminders.label,
                remindersPaused = false,
                pauseMenu =
                    menu.pauseMenu?.let { pause ->
                        ShellPauseMenu(
                            pause.label,
                            pause.timedChoices.map { (duration, entry) ->
                                ShellTimedPause("pause-${duration.minutes}", entry.label)
                            },
                        )
                    },
                quit = menu.quit.label,
                close = "Close",
                automatic = "Automatic",
                manual = "Manual",
                dragHint = "Drag to move",
            ),
        menu = menu,
    )
