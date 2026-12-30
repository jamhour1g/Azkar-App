package com.azkar

import com.azkar.ui.notifications.DesktopPlatform
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinError
import de.infix.testBalloon.framework.core.testSuite
import org.assertj.core.api.Assertions.assertThat
import java.util.UUID

@Suppress("unused")
val WindowsRelaunchSuite by testSuite("Windows relaunch") {
    test("only interactive launches request the window") {
        assertThat(startedAtLogin(emptyArray())).isFalse()
        assertThat(startedAtLogin(arrayOf("--start-hidden"))).isTrue()
        assertThat(startedAtLogin(arrayOf("--nucleus-autostart"))).isTrue()
    }

    if (DesktopPlatform.current == DesktopPlatform.WINDOWS) {
        test("a second launch signals the owner once and ownership ends on close") {
            val name = "Local\\AzkarTest-${UUID.randomUUID()}"
            val kernel = Kernel32.INSTANCE
            val owner = checkNotNull(claimWindowsEvent(name, hidden = true))
            try {
                assertThat(claimWindowsEvent(name, hidden = true)).isNull()
                assertThat(kernel.WaitForSingleObject(owner, 0)).isEqualTo(WinError.WAIT_TIMEOUT)
                repeat(2) {
                    assertThat(claimWindowsEvent(name, hidden = false)).isNull()
                    assertThat(kernel.WaitForSingleObject(owner, 0)).isEqualTo(WinBase.WAIT_OBJECT_0)
                    assertThat(kernel.WaitForSingleObject(owner, 0)).isEqualTo(WinError.WAIT_TIMEOUT)
                }
            } finally {
                kernel.CloseHandle(owner)
            }
            kernel.CloseHandle(checkNotNull(claimWindowsEvent(name, hidden = false)))
        }
    }
}
