package com.azkar.ui.shell

import androidx.compose.ui.test.ExperimentalTestApi
import com.azkar.ui.notifications.NotificationAction
import com.azkar.ui.notifications.NotificationActionRouter
import com.azkar.ui.notifications.presentation.NotificationPublisher
import com.azkar.ui.preview.previewAzkarAppState
import com.azkar.ui.theme.AzkarTheme
import de.infix.testBalloon.framework.core.testSuite
import dev.nucleusframework.composenativetray.menu.api.TrayMenuBuilder
import dev.nucleusframework.composenativetray.tray.api.NativeTray
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.koin.compose.koinInject
import java.util.Locale
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
val NativeTraySuite by testSuite("Native tray integration") {
    test("the tray receives menu commands and releases its registration when the shell closes") {
        val native = mockk<NativeTray>(relaxed = true)
        val publisher = mockk<NotificationPublisher>()
        every { publisher.latestAction } returns NotificationAction.OpenApp
        val state = previewAzkarAppState(themePreference = ThemePreference.LIGHT)
        val router = NotificationActionRouter()
        val calls = mutableListOf<String>()
        val actions = TrayMenuActions({ calls.add("open") }, { calls.add("quit") }, {})
        val menu = slot<TrayMenuBuilder.() -> Unit>()
        every {
            native.updateComposable(any(), any(), any(), any(), capture(menu))
        } returns Unit
        desktopShellTest(content = {
            AzkarTheme(darkTheme = false, uiLocale = Locale.ENGLISH) {
                DesktopPrayerSurfaces(
                    state,
                    publisher,
                    router,
                    koinInject(),
                    actions,
                    panel = null,
                    createTray = { native },
                )
            }
        }) {
            waitUntil(timeoutMillis = 5000) { menu.isCaptured }
            val builder = mockk<TrayMenuBuilder>(relaxed = true)
            val labels = mutableListOf<String>()
            val clicks = mutableListOf<() -> Unit>()
            every {
                builder.Item(
                    capture(labels),
                    any<androidx.compose.ui.graphics.vector.ImageVector>(),
                    any(),
                    any(),
                    any(),
                    any(),
                    capture(clicks),
                )
            } returns Unit
            val pause = slot<TrayMenuBuilder.() -> Unit>()
            every {
                builder.SubMenu(
                    any(),
                    any<androidx.compose.ui.graphics.vector.ImageVector>(),
                    any(),
                    any(),
                    any(),
                    capture(pause),
                )
            } returns Unit
            runOnIdle {
                menu.captured(builder)
                pause.captured(builder)
                verify { builder.Divider() }
                verify { builder.Item("Pause until I resume", true, null, any()) }
                clicks[labels.lastIndex - 1]()
                clicks.last()()
                assertEquals(listOf("open", "quit"), calls)
            }
        }
        verify(exactly = 1) { native.dispose() }
    }
}
