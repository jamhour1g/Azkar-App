package com.azkar

import com.azkar.background.BackgroundHelper
import com.azkar.settings.SettingsStore
import com.azkar.ui.notifications.StartupRegistration
import de.infix.testBalloon.framework.core.testSuite
import dev.nucleusframework.autolaunch.AutoLaunchState
import org.assertj.core.api.Assertions.assertThat
import java.nio.file.Path

val IsolatedProfileSuite by testSuite("Desktop test profile") {
    test("JVM storage and native update directories stay inside the worker profile") {
        val home = Path.of(System.getProperty("user.home")).toRealPath()
        assertThat(home.parent).isEqualTo(Path.of("build", "tmp", "test").toRealPath())
        assertThat(SettingsStore.appDataDirectory()).isEqualTo(home.resolve(".azkar"))
        for (key in listOf("HOME", "USERPROFILE", "APPDATA", "LOCALAPPDATA", "XDG_DATA_HOME", "XDG_CACHE_HOME")) {
            assertThat(Path.of(System.getenv(key)).startsWith(home)).describedAs(key).isTrue()
        }
    }

    test("local launches cannot register at login or delegate reminders to the installed helper") {
        check(isolatedProfile)
        val startup = StartupRegistration()
        assertThat(startup.state().getOrThrow()).isEqualTo(AutoLaunchState.UNSUPPORTED)
        assertThat(startup.setEnabled(true).isFailure).isTrue()
        assertThat(BackgroundHelper.available()).isFalse()
    }
}
