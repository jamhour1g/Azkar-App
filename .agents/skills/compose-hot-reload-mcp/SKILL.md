---
name: compose-hot-reload-mcp
description: Use for Compose UI automation and visual verification in desktop and multiplatform projects. Run the app in the background, capture headless previews or before-and-after screenshots, and test search, text input, navigation, dialogs and other UI state changes. Also covers JetBrains Compose Hot Reload MCP setup, semantic inspection, reload errors and chaining tools with Gradle, Bash, PowerShell or mcpc in CI.
---

# Compose Hot Reload MCP

Look for the `compose-hot-reload` server or tools such as `mcp__compose_hot_reload__status`.
The active target's tool list and input schemas determine what is available. The skill
itself does not register a server.

## Choose the surface

| Goal | Reference | Typical tools |
| --- | --- | --- |
| Render a composable without opening the app | [Offscreen capture](references/offscreen.md) | `run_headless`, `take_screenshot`, `close_headless` |
| Reproduce a flow or inspect a dialog | [Live app](references/live-app.md) | `list_windows`, `get_semantic_tree`, `click`, `type_text` |
| Verify a source change in the current state | [Live reload](references/live-app.md#reload) | `status`, `reload`, `await_reload`, `get_ui_error` |

**Check what each call targets.** If only capture and close accept a scene ID, input
can affect the attached app. A live window on a private display supports background
interaction. Clients attached to the same app share state.

## As needed

- Missing tools, Gradle tasks or a plugin upgrade — [server setup](references/setup.md).
- Private desktop — [Linux and Xvfb](references/platforms/linux.md), [Windows](references/platforms/windows.md) or [macOS](references/platforms/macos.md).
- Missing windows, stale nodes, parallel agents or cleanup — [troubleshooting](references/troubleshooting.md).
- Repeated checks and CI — [chain native MCP calls and Gradle tasks](references/automation/chaining.md).
- Shell access — [optional Apify mcpc bridge](references/automation/mcpc.md) and [Bash or PowerShell examples](references/automation/shell-capture.md).
