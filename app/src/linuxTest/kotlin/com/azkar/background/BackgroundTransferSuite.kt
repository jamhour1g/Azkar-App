package com.azkar.background

import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.assertj.core.api.Assertions.assertThat
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

private val plan = BackgroundPlan(100, 200, "Fajr", "Open", "Quit", emptyList())
private val shell = Path.of("/bin/sh")

@Suppress("unused")
val BackgroundTransferSuite by testSuite("Background helper handoff") {
    test("the Linux helper probe checks availability and handles a missing executable") {
        assertThat(BackgroundHelper.available(command = { null }, portable = false)).isFalse()
        assertThat(BackgroundHelper.available(portable = true, portableAvailable = { true })).isTrue()
        assertThat(BackgroundHelper.available(portable = true, portableAvailable = { false })).isFalse()
        withFakeHelper(
            "test \"\$1\" = --check",
        ) { directory, command ->
            assertThat(BackgroundHelper.available(command = command, portable = false)).isTrue()
            assertThat(
                BackgroundHelper.available(command = { command().appendArgument("unexpected") }, portable = false),
            ).isFalse()
            assertThat(
                BackgroundHelper.available(command = {
                    ProcessBuilder(directory.resolve("missing").toString())
                }, portable = false),
            ).isFalse()
        }
    }

    test("the Linux helper kills a probe that never exits") {
        withFakeHelper("read -r ignored") { _, command ->
            assertThat(BackgroundHelper.available(command = command, portable = false, timeoutMillis = 100)).isFalse()
        }
    }

    test("Linux handoff writes the plan and commits only after READY and an idle recheck") {
        withFakeHelper(
            """
            IFS= read -r plan || exit 1
            printf '%s' "${'$'}plan" > plan.json
            printf '%s\n' READY
            IFS= read -r decision || exit 1
            printf '%s' "${'$'}decision" > decision
            : > finished
            """.trimIndent(),
        ) { directory, command ->
            val detached = mutableListOf<Long>()
            assertThat(
                BackgroundHelper.transfer(
                    plan,
                    command = command,
                    detach = { detached.add(it) },
                    portable = false,
                ) { true },
            ).isTrue()
            withTimeout(5_000) {
                while (!directory.resolve("finished").exists()) delay(10)
            }
            assertThat(detached.single()).isPositive()
            assertThat(Json.decodeFromString<BackgroundPlan>(directory.resolve("plan.json").readText())).isEqualTo(plan)
            assertThat(directory.resolve("decision").readText()).isEqualTo("COMMIT")
        }
    }

    test("Linux handoff stops after refusal, loss of idleness, timeout, or early exit") {
        val cases =
            listOf(
                Triple("IFS= read -r plan; echo REFUSED; read -r decision", false, 5_000L),
                Triple("IFS= read -r plan; echo READY; read -r decision", true, 5_000L),
                Triple("IFS= read -r plan; read -r decision", false, 250L),
                Triple("IFS= read -r plan; exit 1", false, 5_000L),
            )
        for ((script, expectsRecheck, timeoutMillis) in cases) {
            withFakeHelper(script) { _, command ->
                var rechecked = false
                var process: ProcessHandle? = null
                val transferred =
                    BackgroundHelper.transfer(
                        plan,
                        command = command,
                        detach = { process = ProcessHandle.of(it).orElse(null) },
                        portable = false,
                        timeoutMillis = timeoutMillis,
                    ) {
                        rechecked = true
                        false
                    }
                assertThat(transferred).isFalse()
                assertThat(rechecked).isEqualTo(expectsRecheck)
                withTimeout(5_000) {
                    while (process?.isAlive == true) delay(10)
                }
            }
        }
        assertThat(
            BackgroundHelper.transfer(plan, command = {
                null
            }, portable = false) { error("No helper started") },
        ).isFalse()
    }

    test("portable handoff passes the plan and creates the commit marker after readiness") {
        withFakeHelper(
            """
            printf '%s' "${'$'}AZKAR_TRAY_PLAN" > plan.json
            printf '%s\n%s\n%s\n' "${'$'}AZKAR_RESUME_SINCE" "${'$'}AZKAR_TRAY_PARENT" "${'$'}1" > environment
            : > "${'$'}AZKAR_TRAY_DIR/ready"
            attempts=0
            while [ ! -f "${'$'}AZKAR_TRAY_DIR/commit" ] && [ "${'$'}attempts" -lt 500 ]; do
                attempts=${'$'}((attempts + 1))
                sleep .01
            done
            [ -f "${'$'}AZKAR_TRAY_DIR/commit" ] && : > finished
            """.trimIndent(),
        ) { directory, command ->
            val exchange = directory.resolve("exchange")
            val transferred =
                transferToTray(
                    plan,
                    this,
                    createDirectory = { Files.createDirectory(exchange) },
                    command = { command().appendArgument(TRAY_FLAG) },
                ) {
                    assertThat(exchange.resolve("ready")).exists()
                    assertThat(exchange.resolve("commit")).doesNotExist()
                    true
                }
            assertThat(transferred).isTrue()
            assertThat(exchange.resolve("commit")).exists()
            withTimeout(5_000) {
                while (!directory.resolve("finished").exists()) delay(10)
            }
            assertThat(Json.decodeFromString<BackgroundPlan>(directory.resolve("plan.json").readText())).isEqualTo(plan)
            assertThat(
                directory
                    .resolve("environment")
                    .readText()
                    .lines()
                    .dropLast(1),
            ).containsExactly("100", ProcessHandle.current().pid().toString(), TRAY_FLAG)
        }
    }

    test("portable handoff cleans up the exchange on refusal, timeout, or early exit") {
        val cases =
            listOf(
                ": > \"\$AZKAR_TRAY_DIR/ready\"; read -r decision" to true,
                "read -r decision" to false,
                "exit 1" to false,
            )
        for ((script, expectsRecheck) in cases) {
            withFakeHelper(script) { directory, command ->
                val exchange = directory.resolve("exchange")
                var rechecked = false
                val transferred =
                    transferToTray(
                        plan,
                        this,
                        createDirectory = { Files.createDirectory(exchange) },
                        command = command,
                        timeoutMillis = if (script == "read -r decision") 250 else 5_000,
                    ) {
                        rechecked = true
                        false
                    }
                assertThat(transferred).isFalse()
                assertThat(rechecked).isEqualTo(expectsRecheck)
                assertThat(exchange).doesNotExist()
            }
        }
    }
}

private fun ProcessBuilder.appendArgument(argument: String): ProcessBuilder = apply { command().add(argument) }

private suspend fun withFakeHelper(
    script: String,
    io: CoroutineDispatcher = Dispatchers.IO,
    test: suspend CoroutineDispatcher.(Path, () -> ProcessBuilder) -> Unit,
) {
    // TestBalloon uses a virtual clock. Keep deadlines for real subprocesses on the IO dispatcher.
    withContext(io) {
        val directory = Files.createTempDirectory("azkar-fake-helper-")
        try {
            val helper = directory.resolve("helper.sh")
            helper.writeText(script)
            io.test(directory) { ProcessBuilder(shell.toString(), helper.toString()).directory(directory.toFile()) }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
