# Programmatic chaining

Reuse one application and MCP connection across dependent calls to avoid repeated
startup and agent round trips. Pass structured results between calls and return the
relevant state, errors and artifact paths. Each call can fail independently.

Native clients can chain calls directly. Shell-only clients can use a persistent
[mcpc bridge](mcpc.md) and the [Bash or PowerShell examples](shell-capture.md).

## Combining Gradle, shell commands and MCP

- **Build preparation.** Group independent Gradle tasks in one invocation. Omit
  prerequisites already covered by the selected task. In Bash or PowerShell 7,
  `&&` can start the next command after a successful build.
- **Server lifetime.** A foreground `./gradlew :app:hotMcpServer && ...` waits for
  the server to exit. Let the client own stdio. Run the app alongside the script.
  Keep dependent calls in one CI job on one host. Release owned resources on failure.
- **Concurrency.** Serialize input, reloads and builds against the same app.
  Independent work like processing completed PNGs can run in parallel.

## Direct MCP calls

For an owned app with a ready window, a host can run this pseudocode in one block.
`call` below means the host's tool invocation with MCP errors checked and the returned
content decoded. An agent with individual tool calls can follow the same dependencies.

```text
window = unique match by expected title in call("list_windows")
target = {window_id: window.id}
require call("get_ui_error", target).hasError == false
before = call("take_screenshot", target + {save_to: beforePath})
control = unique actionable match in call("get_semantic_tree", target)
require call("click", target + {nodeId: control.id}).success
poll call("get_semantic_tree", target) until expected content appears or fail on timeout
require call("get_ui_error", target).hasError == false
after = call("take_screenshot", target + {save_to: afterPath})
```

Here `+` merges argument fields. If the click opens a dialog, resolve the new
window or dialog root inside the polling loop. Use that target for the error check
and capture. A [readiness check](../live-app.md#checking-a-state-change) should
identify the content the screenshot needs to prove.

An edit can replace the click with a shell command followed by `reload` or
`await_reload`, according to the [build mode](../live-app.md#reload). Wait for completion and
check UI errors again. Inspect both images before drawing a visual conclusion.

[Gradle command line](https://docs.gradle.org/current/userguide/command_line_interface.html)
