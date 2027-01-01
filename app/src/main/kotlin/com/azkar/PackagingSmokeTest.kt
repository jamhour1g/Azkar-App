package com.azkar

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.use
import com.azkar.data.config.DatabaseManager
import com.azkar.data.config.LibraryBootstrapper
import com.azkar.data.config.dataModule
import com.azkar.ui.notifications.DesktopPlatform
import com.azkar.ui.notifications.StartupRegistration
import com.azkar.ui.shell.AzkarApp
import dev.nucleusframework.autolaunch.AutoLaunch
import dev.nucleusframework.autolaunch.AutoLaunchState
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.nio.file.Files
import java.nio.file.Path

internal suspend fun verifyPackagedRuntime() {
    val profile = Path.of(checkNotNull(System.getProperty("azkar.packaging.smoke.profile")))
    check(Files.isSameFile(profile, Path.of(System.getProperty("user.home"))))
    check(Files.isRegularFile(profile.resolve(".packaging-smoke-test")))
    if (DesktopPlatform.current == DesktopPlatform.LINUX) {
        check(ModuleLayer.boot().findModule("jdk.security.auth").isPresent) {
            "The bundled Linux runtime needs jdk.security.auth for the D-Bus connection"
        }
    }
    if (DesktopPlatform.current == DesktopPlatform.WINDOWS) {
        check(StartupRegistration().state().getOrThrow() != AutoLaunchState.UNSUPPORTED) {
            "Windows startup registration is unavailable in the release runtime: ${AutoLaunch.diagnostic()}"
        }
    }
    DatabaseManager.default.use {
        it.warmUp()
        val application = startKoin { modules(listOf(dataModule, appModule)) }
        try {
            // Home also requests the initial seed. Finish it before disposing the scene and database.
            application.koin.get<LibraryBootstrapper>().bootstrap()
            withContext(Dispatchers.Main) { renderPackagedHome() }
        } finally {
            stopKoin()
        }
    }
    KotlinLogging.logger {}.info { "AZKAR_PACKAGING_SMOKE_OK" }
}

// Load the actual navigation entries and their generated callback classes from the release jars.
@OptIn(ExperimentalComposeUiApi::class)
private fun renderPackagedHome() {
    ImageComposeScene(width = 1024, height = 768) { AzkarApp() }.use { scene ->
        scene.render().use { image -> check(image.width == 1024 && image.height == 768) }
    }
}
