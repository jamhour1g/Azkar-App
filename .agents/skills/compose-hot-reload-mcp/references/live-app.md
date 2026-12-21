# Live app interaction

A running app can reach states through its own controls without adding preview code.
For background desktop interaction, use a private graphical session on
[Linux](platforms/linux.md), [Windows](platforms/windows.md) or [macOS](platforms/macos.md).
A private display still shares account data unless the profile is isolated too.

## Selecting the right UI

- **Process.** The app and MCP server need the same checkout and [target](setup.md).
  Confirm the connected app is the intended test instance before input or reload.
  A familiar title alone cannot establish ownership. See [parallel sessions](troubleshooting.md#parallel-sessions).
- **Window.** `status` can report a connection before `list_windows` returns a window.
  Pass the intended `window_id` when supported. A dialog may open another window or
  add a semantic root inside the current one.
- **Control.** `get_semantic_tree` exposes labels, values, bounds and actions. Match
  the intended control in context. A text label may belong to a clickable parent.
  Recheck IDs after navigation, scrolling or reload.

## Checking a state change

Common actions include `click`, `long_click`, `type_text`, `scroll`, `scroll_to_index`
and `resize_window`. Check their schemas and the actions exposed by the selected node.
Text input may replace the whole value. A successful action alone cannot confirm the result.

For a filter, compare the original items, matching subset and restored items after
clearing the query. For a dialog, check the field value and validation message after
leaving and returning. Wait for the expected content with a timeout. A heading may
appear before rows load. An empty result needs a visible empty state. If the UI
animates, semantic changes may precede the final frame. For a settled screenshot,
check that the relevant bounds or image region have stabilized across samples.
Ignore unrelated moving elements such as clocks and cursors.

Capture distinct states with `take_screenshot` and a fresh absolute `save_to` path
on the server. Compare like-for-like window size, locale and theme unless one is
the variable under test. Inspect the images for clipping, overlap and stale content.
Report which behavior was observed and what remains unverified.

## Reload

When advertised, `status.buildContinuous` distinguishes continuous builds
(`await_reload`) from explicit recompilation (`reload`). A pending reload, a build
with no changed classes and a runtime UI exception are distinct outcomes. Check
completion, `get_ui_error` and the rendered state. Consult `get_logs` on failure.

`reset_ui` can discard remembered state. `restart` can replace the process. Either
can invalidate the state being checked. Reconfirm the target after reconnecting.

[JetBrains tool reference](https://github.com/JetBrains/compose-hot-reload#mcp-server-for-ai-agents)
· [Input and capture limitations](troubleshooting.md)
