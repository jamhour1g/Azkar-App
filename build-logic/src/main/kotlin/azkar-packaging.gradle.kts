import azkar.buildlogic.AzkarInstallerPlatform
import azkar.buildlogic.launcherEnvironment
import azkar.buildlogic.profileEnvironment
import dev.nucleusframework.desktop.application.tasks.AbstractElectronBuilderPackageTask
import dev.nucleusframework.desktop.application.tasks.AbstractRunDistributableTask
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

val installerPlatform = AzkarInstallerPlatform.current()

val verifyJdkShipsJmods =
    tasks.register("verifyJdkShipsJmods") {
        description = "Checks that the JDK contains modules required by ProGuard."
        val javaHome = providers.systemProperty("java.home")
        inputs.property("javaHome", javaHome)
        doLast {
            val home = Path.of(javaHome.get())
            val jmods = home.resolve("jmods")
            val hasModules =
                Files.isDirectory(jmods) &&
                    Files.list(jmods).use { modules ->
                        modules.anyMatch { it.fileName.toString().endsWith(".jmod") }
                    }
            check(hasModules) {
                "The JDK at $home has no usable 'jmods' directory, so ProGuard cannot resolve " +
                    "the JDK's own classes. Temurin 24+ dropped 'jmods' (JEP 493); build with " +
                    "Zulu 25 instead. See docs/releasing.md."
            }
        }
    }

tasks.matching { it.name == "proguardReleaseJars" }.configureEach {
    dependsOn(verifyJdkShipsJmods)
}

val verifyPackagingTools =
    tasks.register("verifyPackagingTools") {
        description = "Checks whether the current platform supports packaging."
        dependsOn(verifyJdkShipsJmods)
        doLast {
            check(installerPlatform.id in setOf("linux-x64", "windows-x64", "macos-x64", "macos-arm64")) {
                "Unsupported installer platform: ${installerPlatform.id}"
            }
        }
    }

val verifyRpmBuildTools =
    tasks.register("verifyRpmBuildTools") {
        description = "Checks that RPM packaging tools are available on Linux."
        onlyIf { installerPlatform.os == "linux" }
        doLast {
            check(
                runCatching {
                    providers
                        .exec { commandLine("rpmbuild", "--version") }
                        .result
                        .get()
                        .exitValue == 0
                }.getOrDefault(false),
            ) {
                "RPM packaging requires rpmbuild. On Ubuntu/Debian, install it with: sudo apt install rpm"
            }
        }
    }

tasks.matching { it.name.startsWith("packageRelease") }.configureEach {
    dependsOn(verifyPackagingTools)
}
tasks.matching { it.name == "packageReleaseRpm" }.configureEach {
    dependsOn(verifyRpmBuildTools)
}

tasks.withType<AbstractElectronBuilderPackageTask>().configureEach {
    doFirst { delete(destinationDir) }
}

afterEvaluate {
    tasks.named<AbstractElectronBuilderPackageTask>("packageReleaseRpm") {
        packageVersion.set(project.version.toString())
    }
}

tasks
    .matching { it.name in setOf("createRuntimeImage", "createReleaseDistributable", "proguardReleaseJars") }
    .configureEach { mustRunAfter(verifyPackagingTools, verifyRpmBuildTools) }

// These environments belong to local launcher tasks only. Never bake a developer path into an installer.
tasks.withType<AbstractRunDistributableTask>().configureEach {
    val home =
        layout.buildDirectory
            .dir("profiles/$name")
            .get()
            .asFile
    environment.putAll(launcherEnvironment(home))
    doFirst { Files.createDirectories(home.toPath()) }
}

val smokeTestPackagedRuntime =
    tasks.register("smokeTestPackagedRuntime") {
        notCompatibleWithConfigurationCache("Launches an external process and manages a temporary profile")
        group = "verification"
        description = "Migrates an isolated database and renders Home using the bundled release runtime."
        dependsOn("createReleaseDistributable")
        doLast {
            val appDir =
                layout.buildDirectory
                    .dir("compose/binaries/main-release/app")
                    .get()
                    .asFile
            val launcher =
                fileTree(appDir) {
                    include("*/bin/azkar", "*.app/Contents/MacOS/*", "*/azkar.exe")
                }.singleFile
            val profile = Files.createTempDirectory("azkar-package-smoke-")
            val log =
                layout.buildDirectory
                    .file("reports/packaging/smoke-test.log")
                    .get()
                    .asFile
            log.parentFile.mkdirs()
            try {
                Files.createFile(profile.resolve(".packaging-smoke-test"))
                val process =
                    ProcessBuilder(launcher.absolutePath, "--packaging-smoke-test")
                        .redirectErrorStream(true)
                        .redirectOutput(log)
                        .apply {
                            environment().putAll(profileEnvironment(profile.toFile()))
                            environment()["JAVA_TOOL_OPTIONS"] =
                                "\"-Duser.home=$profile\" \"-Dazkar.settings.home=$profile/.azkar\" \"-Dazkar.packaging.smoke.profile=$profile\" -Djava.awt.headless=true"
                        }.start()
                try {
                    if (!process.waitFor(90, TimeUnit.SECONDS)) {
                        val threadDump = log.resolveSibling("smoke-thread-dump.log")
                        val jcmd = Path.of(System.getProperty("java.home"), "bin", "jcmd").toFile()
                        val diagnostic =
                            ProcessBuilder(jcmd.absolutePath, process.pid().toString(), "Thread.print", "-l")
                                .redirectErrorStream(true)
                                .redirectOutput(threadDump)
                                .start()
                        try {
                            diagnostic.waitFor(15, TimeUnit.SECONDS)
                        } finally {
                            diagnostic.destroyForcibly().waitFor()
                        }
                        if (installerPlatform.os == "macos") {
                            val nativeDump = log.resolveSibling("smoke-native-sample.log")
                            val sample =
                                ProcessBuilder(
                                    "/usr/bin/sample",
                                    process.pid().toString(),
                                    "1",
                                    "-file",
                                    nativeDump.absolutePath,
                                ).redirectErrorStream(true)
                                    .redirectOutput(log.resolveSibling("smoke-native-sample-tool.log"))
                                    .start()
                            try {
                                sample.waitFor(10, TimeUnit.SECONDS)
                            } finally {
                                sample.destroyForcibly().waitFor()
                            }
                        }
                        logger.error(log.readText())
                        logger.error(threadDump.readText())
                        error("Packaged runtime timed out; see $log and $threadDump")
                    }
                    check(process.exitValue() == 0 && "AZKAR_PACKAGING_SMOKE_OK" in log.readText()) {
                        "Packaged runtime failed; see $log"
                    }
                } finally {
                    process.destroyForcibly().waitFor()
                }
            } finally {
                profile.toFile().deleteRecursively()
            }
        }
    }

val stageInstallers =
    tasks.register<Sync>("stageInstallers") {
        group = "distribution"
        description = "Builds, checks and stages final installers under build/installers/${installerPlatform.id}."
        dependsOn("packageReleaseDistributionForCurrentOS", smokeTestPackagedRuntime)
        val releaseVersion = project.version.toString()
        val channel = if ("-beta." in releaseVersion) "beta" else "latest"
        val formats =
            when (installerPlatform.os) {
                "linux" -> listOf("deb" to "deb", "rpm" to "rpm", "AppImage" to "AppImage")
                "windows" -> listOf("nsis" to "exe")
                else -> listOf("dmg" to "dmg", "zip" to "zip")
            }
        val output = rootProject.layout.buildDirectory.dir("installers/${installerPlatform.id}")
        into(output)
        from(layout.buildDirectory.dir("compose/binaries/main-release")) {
            formats.forEach { (directory, extension) ->
                include("$directory/${installerPlatform.installerName(releaseVersion, extension)}")
                include("$directory/${installerPlatform.installerName(releaseVersion, extension)}.blockmap")
                include("$directory/$channel*.yml")
            }
        }
        doFirst {
            val packaged =
                layout.buildDirectory
                    .dir("compose/binaries/main-release")
                    .get()
                    .asFile
            formats.forEach { (directory, extension) ->
                check(
                    packaged.resolve("$directory/${installerPlatform.installerName(releaseVersion, extension)}").isFile,
                ) {
                    val found =
                        packaged
                            .resolve(directory)
                            .listFiles()
                            .orEmpty()
                            .filter { it.isFile }
                            .map { it.name }
                    "Missing ${installerPlatform.installerName(releaseVersion, extension)}; found $found"
                }
                check(
                    packaged
                        .resolve(directory)
                        .listFiles()
                        .orEmpty()
                        .any { it.extension == "yml" && it.name.startsWith(channel) },
                ) { "Missing update metadata for $directory" }
            }
            if (installerPlatform.os == "linux") {
                fun inspectPackage(vararg arguments: String) =
                    providers
                        .exec { commandLine(*arguments) }
                        .standardOutput.asText
                        .get()
                        .trim()
                val expectedVersion = releaseVersion.replace('-', '~')
                val deb = packaged.resolve("deb/azkar-$releaseVersion-${installerPlatform.id}.deb").absolutePath
                val rpm = packaged.resolve("rpm/azkar-$releaseVersion-${installerPlatform.id}.rpm").absolutePath
                val rpmDatabase =
                    layout.buildDirectory
                        .dir("tmp/rpm-inspection")
                        .get()
                        .asFile
                        .apply { mkdirs() }
                check(inspectPackage("dpkg-deb", "-f", deb, "Version") == expectedVersion) {
                    "Wrong internal DEB version"
                }
                check(inspectPackage("dpkg-deb", "-f", deb, "Architecture") == "amd64") {
                    "Wrong DEB architecture"
                }
                check(
                    inspectPackage("rpm", "--dbpath", rpmDatabase.absolutePath, "-qp", "--qf", "%{VERSION}", rpm) ==
                        expectedVersion,
                ) { "Wrong internal RPM version" }
                check(
                    inspectPackage("rpm", "--dbpath", rpmDatabase.absolutePath, "-qp", "--qf", "%{ARCH}", rpm) ==
                        "x86_64",
                ) { "Wrong RPM architecture" }
            }
        }
        doLast {
            val staged = output.get().asFile
            val hashes =
                staged
                    .walkTopDown()
                    .filter { it.isFile && it.name != "SHA256SUMS" }
                    .sortedBy { it.relativeTo(staged).invariantSeparatorsPath }
                    .map { file ->
                        val digest = MessageDigest.getInstance("SHA-256")
                        file.inputStream().use { stream ->
                            val buffer = ByteArray(64 * 1024)
                            var count = stream.read(buffer)
                            while (count >= 0) {
                                digest.update(buffer, 0, count)
                                count = stream.read(buffer)
                            }
                        }
                        val hash = digest.digest().joinToString("") { "%02x".format(it) }
                        "$hash  ${file.relativeTo(staged).invariantSeparatorsPath}"
                    }.toList()
            staged.resolve("SHA256SUMS").writeText(hashes.joinToString("\n", postfix = "\n"))
            logger.lifecycle("Installers and checksums: $staged")
        }
    }

tasks.register("packageCurrentOS") {
    group = "distribution"
    description = "Builds the configured Nucleus installer formats for this host OS."
    dependsOn(stageInstallers)
}
