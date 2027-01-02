package com.azkar.updates

import de.infix.testBalloon.framework.core.testSuite
import java.nio.file.Files
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

val LoginScopeSuite by testSuite("Linux update process scope") {
    test("move only login services and verify the scope the process actually joined") {
        val directory = Files.createTempDirectory("login-scope")
        try {
            val groups = directory.resolve("cgroup")
            val command = directory.resolve("busctl")
            val arguments = directory.resolve("args")
            Files.writeString(
                command,
                """
                #!/bin/sh
                cd "$(dirname "$0")" || exit 1
                echo "$@" > args
                echo "0::/user.slice/azkar-update-42.scope" > cgroup
                """.trimIndent(),
            )
            check(command.toFile().setExecutable(true))

            fun detach() = detachFromLoginService(42, "update", groups, command.toString())
            detach()
            Files.writeString(groups, "0::/user.slice/app.scope")
            detach()
            check(Files.notExists(arguments))
            Files.writeString(groups, "0::/user@1000.service/app.slice/azkar.service")
            detach()
            assertEquals(
                "--user --quiet --timeout=5s call org.freedesktop.systemd1 /org/freedesktop/systemd1 " +
                    "org.freedesktop.systemd1.Manager StartTransientUnit ssa(sv)a(sa(sv)) " +
                    "azkar-update-42.scope fail 1 PIDs au 1 42 0",
                Files.readString(arguments).trim(),
            )
            Files.writeString(groups, "0::/user@1000.service/app.slice/azkar.service")
            assertFailsWith<IllegalStateException> { detachFromLoginService(42, "update", groups, "/bin/false") }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
