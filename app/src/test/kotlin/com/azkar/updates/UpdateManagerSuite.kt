package com.azkar.updates

import androidx.datastore.preferences.core.stringPreferencesKey
import com.azkar.settings.SettingsStore
import com.azkar.settings.withInMemorySettings
import de.infix.testBalloon.framework.core.testSuite
import dev.nucleusframework.updater.InstallFailure
import dev.nucleusframework.updater.provider.LocalFileProvider
import dev.nucleusframework.updater.testing.UpdateFeedServer
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException
import java.nio.file.Path
import kotlin.test.assertFailsWith

@Suppress("unused")
val UpdateManagerSuite by testSuite("Update manager") {
    test("a retry clears a previous install failure when the offered downgrade is a different version") {
        withLocalFeed { feed, client ->
            feed.publish("2.0.0", "azkar.deb")
            withInMemorySettings { scope, settings, _ ->
                val manager =
                    UpdateManager(
                        settings,
                        client,
                        scope,
                        provider = LocalFileProvider(feed.directory),
                        packageFormat = "deb",
                        initialVersion = "3.0.0",
                        readInstallFailure = { InstallFailure("2.1.0", 1, "installer failed") },
                    )

                manager.checkAutomatically()
                val failed = manager.status.value as UpdateStatus.Failed
                assertThat(failed.previousInstall).isTrue()
                assertThat(failed.retryVersion).isEqualTo("2.1.0")
                assertThat(failed.message).contains("1")
                manager.checkManually()
                assertThat(manager.status.value).isEqualTo(UpdateStatus.Current)
            }
        }
    }

    test("ambiguous Debian artifacts fail before staging and retain the downgrade version for retry") {
        withLocalFeed { feed, client ->
            feed.publish("2.0.0", "azkar-amd64.deb", "azkar-arm64.deb")
            withInMemorySettings { scope, settings, _ ->
                val manager =
                    UpdateManager(
                        settings,
                        client,
                        scope,
                        provider = LocalFileProvider(feed.directory),
                        packageFormat = "deb",
                        initialVersion = "3.0.0-beta.1",
                        onDownloaded = { error("An ambiguous release must not stage an artifact") },
                    )

                manager.selectChannel(UpdateChannel.STABLE)
                val available = manager.status.value as UpdateStatus.Available
                manager.download(available.info)
                assertThat(manager.status.value).isEqualTo(
                    UpdateStatus.Failed("No matching Linux package is available", retryVersion = "2.0.0"),
                )
                manager.checkManually()
                assertThat(manager.status.value).isEqualTo(available)
            }
        }
    }

    test("RPM downgrades stay available for the package manager") {
        withLocalFeed { feed, client ->
            feed.publish("2.0.0", "azkar.rpm")
            withInMemorySettings { scope, settings, _ ->
                val manager =
                    UpdateManager(
                        settings,
                        client,
                        scope,
                        provider = LocalFileProvider(feed.directory),
                        packageFormat = "rpm",
                        initialVersion = "3.0.0-beta.1",
                        onDownloaded = { error("RPM downgrades must use the package manager") },
                    )

                manager.selectChannel(UpdateChannel.STABLE)
                val available = manager.status.value as UpdateStatus.Available
                assertThat(manager.requiresPackageManager(available)).isTrue()
                manager.download(available.info)
                assertThat(manager.status.value).isSameAs(available)
                assertThat(manager.packageManagerCommands(UpdateChannel.STABLE, "2.0.0", downgrade = true))
                    .contains("/rpm/stable/")
                    .endsWith("sudo dnf downgrade azkar")
            }
        }
    }

    for (installError in listOf(IOException(), IllegalStateException("Installer is busy"))) {
        test("a downgrade remains retryable after ${installError.javaClass.simpleName} during installation") {
            withLocalFeed { feed, client ->
                feed.publish("2.0.0", "azkar.deb")
                withInMemorySettings { scope, settings, _ ->
                    var stagedFile: Path? = null
                    val manager =
                        UpdateManager(
                            settings,
                            client,
                            scope,
                            provider = LocalFileProvider(feed.directory),
                            packageFormat = "deb",
                            initialVersion = "3.0.0-beta.1",
                            onDownloaded = { stagedFile = it },
                            install = { _, file, info ->
                                assertThat(file).isEqualTo(stagedFile)
                                assertThat(info.version).isEqualTo("2.0.0")
                                throw installError
                            },
                        )

                    try {
                        manager.selectChannel(UpdateChannel.STABLE)
                        val available = manager.status.value as UpdateStatus.Available
                        manager.download(available.info)
                        val ready = manager.status.value as UpdateStatus.ReadyToInstall
                        assertThat(ready.file).hasContent("test update")
                        manager.installAndRestart(ready.file)
                        val failed =
                            UpdateStatus.Failed(
                                installError.message ?: "Update installation failed",
                                retryVersion = "2.0.0",
                            )
                        assertThat(manager.status.value).isEqualTo(failed)
                        assertThat(manager.currentVersion).isEqualTo("3.0.0-beta.1")
                        manager.checkAutomatically()
                        assertThat(manager.status.value).isEqualTo(failed)
                        manager.checkManually()
                        assertThat(manager.status.value).isEqualTo(available)
                    } finally {
                        stagedFile?.let { file ->
                            java.nio.file.Files
                                .deleteIfExists(file)
                            java.nio.file.Files
                                .deleteIfExists(file.parent)
                        }
                    }
                }
            }
        }
    }

    test("a cancelled download propagates cancellation and never becomes ready to install") {
        withLocalFeed { feed, client ->
            feed.publish("2.0.0", "azkar.appimage")
            withInMemorySettings { scope, settings, _ ->
                var stagedFile: Path? = null
                val manager =
                    UpdateManager(
                        settings,
                        client,
                        scope,
                        provider = LocalFileProvider(feed.directory),
                        packageFormat = "appimage",
                        initialVersion = "1.0.0",
                        onDownloaded = {
                            stagedFile = it
                            throw CancellationException("Cancelled before staging was accepted")
                        },
                    )

                try {
                    manager.checkManually()
                    val available = manager.status.value as UpdateStatus.Available
                    assertFailsWith<CancellationException> { manager.download(available.info) }
                    assertThat(manager.status.value).isInstanceOf(UpdateStatus.Downloading::class.java)
                } finally {
                    stagedFile?.let { file ->
                        java.nio.file.Files
                            .deleteIfExists(file)
                        java.nio.file.Files
                            .deleteIfExists(file.parent)
                    }
                }
            }
        }
    }

    test("automatic checks publish the newest release on the saved track from the GitHub response") {
        val requested = CompletableDeferred<Unit>()
        HttpClient(
            MockEngine { request ->
                assertThat(request.url.encodedPath).isEqualTo("/repos/jamhour1g/Azkar-App/releases")
                assertThat(request.url.parameters["per_page"]).isEqualTo("100")
                requested.complete(Unit)
                respond(
                    """
                    [
                      {"tag_name":"v2.0.0"},
                      {"tag_name":"v1.9.0"},
                      {"tag_name":"v3.0.0-beta.1","prerelease":true},
                      {"tag_name":"v4.0.0","draft":true},
                      {"name":"Untagged"}
                    ]
                    """.trimIndent(),
                )
            },
        ).use { client ->
            withInMemorySettings { scope, settings, _ ->
                settings.edit { this[stringPreferencesKey("updates.channel")] = "STABLE" }
                val manager = unpackagedManager(settings, client, scope)

                manager.checkAutomatically()

                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    withTimeout(5_000) {
                        requested.await()
                        assertThat(manager.latestChannelVersion.first { it != null }).isEqualTo("2.0.0")
                    }
                }
                assertThat(manager.channel.value).isEqualTo(UpdateChannel.STABLE)
                assertThat(manager.status.value).isEqualTo(UpdateStatus.Current)
            }
        }
    }

    test("automatic checks skip a concurrent user action and release the action lock afterward") {
        HttpClient(MockEngine { respond("[]", HttpStatusCode.ServiceUnavailable) }).use { client ->
            withInMemorySettings { scope, settings, _ ->
                val manager = unpackagedManager(settings, client, scope)
                val finish = CompletableDeferred<Unit>()
                manager.launchUpdateAction { finish.await() }
                var concurrentActionRan = false
                manager.launchUpdateAction { concurrentActionRan = true }
                assertThat(concurrentActionRan).isFalse()
                manager.checkAutomatically()
                assertThat(manager.status.value).isEqualTo(UpdateStatus.Idle)

                finish.complete(Unit)
                manager.checkAutomatically()
                assertThat(manager.status.value).isEqualTo(UpdateStatus.Current)
                assertThat(manager.latestChannelVersion.value).isNull()
            }
        }
    }
}

private fun unpackagedManager(
    settings: SettingsStore,
    client: HttpClient,
    scope: CoroutineScope,
): UpdateManager {
    // Nucleus skips the real provider for its development version unless a launch override is set.
    checkNoFeedOverride()
    return UpdateManager(settings, client, scope, packageFormat = "dev", initialVersion = "0.0.0-dev")
}

private fun checkNoFeedOverride() {
    check(System.getProperty("nucleus.updater.feedUrl").isNullOrBlank())
    check(System.getenv("NUCLEUS_UPDATER_FEED_URL").isNullOrBlank())
}

private inline fun withLocalFeed(block: (UpdateFeedServer, HttpClient) -> Unit) {
    checkNoFeedOverride()
    UpdateFeedServer().use { feed ->
        HttpClient(MockEngine { error("Local update tests must not contact GitHub") }).use { client ->
            block(feed, client)
        }
    }
}

private fun UpdateFeedServer.publish(
    version: String,
    vararg artifacts: String,
) {
    publish(version, artifacts.map { directory.resolve(it).apply { writeText("test update") } })
}
