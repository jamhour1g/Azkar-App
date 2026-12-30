package com.azkar

import com.sun.jna.Native
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.Win32Exception
import com.sun.jna.platform.win32.WinBase
import com.sun.jna.platform.win32.WinError
import com.sun.jna.platform.win32.WinNT
import kotlin.concurrent.thread

internal object WindowsRelaunch {
    fun start(hidden: Boolean): Boolean {
        val event = claimWindowsEvent("Local\\com.azkar.app.ShowWindow", hidden) ?: return false
        // The event belongs to the process, including while the window is hidden.
        // Windows releases the handle on exit, even after a crash.
        thread(name = "Azkar window activation", isDaemon = true) {
            val kernel = Kernel32.INSTANCE
            while (kernel.WaitForSingleObject(event, WinBase.INFINITE) == WinBase.WAIT_OBJECT_0) {
                DesktopRelaunch.requestWindow()
            }
            throw Win32Exception(Native.getLastError())
        }
        return true
    }
}

// CreateEvent atomically elects the first launch. An auto-reset event remembers a
// request even when the second launch arrives before the first starts waiting.
internal fun claimWindowsEvent(
    name: String,
    hidden: Boolean,
): WinNT.HANDLE? {
    val kernel = Kernel32.INSTANCE
    val event = kernel.CreateEvent(null, false, false, name)
    val error = Native.getLastError()
    if (event == null) throw Win32Exception(error)
    if (error != WinError.ERROR_ALREADY_EXISTS) return event
    try {
        if (!hidden && !kernel.SetEvent(event)) throw Win32Exception(Native.getLastError())
    } finally {
        kernel.CloseHandle(event)
    }
    return null
}
