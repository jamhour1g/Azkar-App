# Server setup and upgrades

An existing MCP connection can expose the tools without another Gradle process.
If the agent has no server, check the application module and target. A shared
library may have no runnable entry point.

## Match the server to the app

List actual tasks with `./gradlew :app:tasks --all` or, on Windows,
`.\gradlew.bat :app:tasks --all`. Replace `app` with the module name.
Fully qualified tasks disambiguate multiple targets.

| Example target | Server task | Live app task |
| --- | --- | --- |
| Kotlin/JVM | `:app:hotMcpServer` | `:app:hotRun` |
| Multiplatform JVM | `:app:hotMcpServerJvm` | `:app:hotRunJvm` |
| JVM named desktop | `:app:hotMcpServerDesktop` | `:app:hotRunDesktop` |

Check that the module applies `org.jetbrains.compose.hot-reload`. A root
`apply false` declaration alone leaves it unapplied. JVM Hot Reload needs a
compatible JetBrains Runtime. See [plugin and toolchain setup](https://github.com/JetBrains/compose-hot-reload#apply-the-gradle-plugin-to-your-project).

Hot Reload support on another target does not imply MCP support. Check that
target's server, launch and capture capabilities. A desktop render of shared
Compose code verifies only desktop rendering.

## Local stdio configuration

Example for a client reading `.mcp.json` from the checkout root on macOS or Linux.
[Windows](platforms/windows.md) uses the batch wrapper.

```json
{
  "mcpServers": {
    "compose-hot-reload": {
      "command": "./gradlew",
      "args": ["--quiet", "--console=plain", ":app:hotMcpServer"]
    }
  }
}
```

The MCP client owns this long-running process. Keep stdout free of banners and
other non-protocol output. Starting the task alone in a terminal leaves it waiting
for messages. The [live app](live-app.md) launches separately in the same checkout.
Allow for a cold Gradle build when setting the client's startup timeout.

## Offscreen tools

Where supported, add `-Pcompose.reload.mcp.headlessToolsEnabled=true` before the
server task in `args`. Check the tools after reconnecting. If `run_headless` is
absent, check the target, launch configuration and [release support](https://github.com/JetBrains/compose-hot-reload/releases?q=headless).

## After an upgrade

The usual tag is `v<resolved-plugin-version>`. Resolve the Hot Reload plugin
version from the build, version catalog, plugin management or convention plugin.
Compare it with MCP initialization's `serverInfo.version` when available. Kotlin,
Compose Multiplatform and the MCP protocol have separate versions.

Use the actual tag from [JetBrains releases](https://github.com/JetBrains/compose-hot-reload/releases)
in `https://github.com/JetBrains/compose-hot-reload/blob/<tag>/README.md`.
A persistent client may still hold the old server or cached schemas. Refresh that
connection and inspect the advertised tools before relying on a new feature.
The [current guide](https://kotlinlang.org/docs/multiplatform/compose-hot-reload.html#mcp-server-for-ai-agents)
may describe a different release.
