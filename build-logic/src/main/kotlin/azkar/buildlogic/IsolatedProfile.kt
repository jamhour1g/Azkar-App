package azkar.buildlogic

import org.gradle.process.JavaForkOptions
import java.io.File

/** Native libraries and child processes consult the environment independently of the JVM. */
fun profileEnvironment(home: File): Map<String, String> =
    mapOf(
        "HOME" to home.path,
        "USERPROFILE" to home.path,
        "APPDATA" to home.resolve("AppData/Roaming").path,
        "USER_APPDATA" to home.resolve("AppData/Roaming").path,
        "LOCALAPPDATA" to home.resolve("AppData/Local").path,
        "XDG_CONFIG_HOME" to home.resolve(".config").path,
        "XDG_DATA_HOME" to home.resolve(".local/share").path,
        "XDG_STATE_HOME" to home.resolve(".local/state").path,
        "XDG_CACHE_HOME" to home.resolve(".cache").path,
    )

fun JavaForkOptions.isolateProfile(home: File) {
    systemProperty("user.home", home.path)
    systemProperty("azkar.settings.home", home.resolve(".azkar").path)
    systemProperty("azkar.isolated", "true")
    environment(profileEnvironment(home))
}

/** jpackage starts its own JVM, so it needs the same settings through the launcher environment. */
fun launcherEnvironment(home: File): Map<String, String> =
    profileEnvironment(home) +
        (
            "JAVA_TOOL_OPTIONS" to
                "\"-Duser.home=$home\" \"-Dazkar.settings.home=${home.resolve(".azkar")}\" -Dazkar.isolated=true"
        )
