# Troubleshooting and limitations

Observed behavior varies with the [plugin release and target](setup.md#after-an-upgrade).

## Connection, input and capture

| Symptom | What to check |
| --- | --- |
| Agent has no tools | A skill and a Gradle task can both exist without a [registered MCP client connection](setup.md#local-stdio-configuration). |
| `status.connected=false` | Check the live app's checkout and compilation. An [offscreen scene](offscreen.md) can still render. |
| Connected but no windows | Check startup logs, display access and whether the app opens only in the tray. In a desktop test, disabling `compose.reload.devToolsEnabled` prevented registration. Restoring generated defaults resolved it. |
| Input goes to the wrong window | The default can be the first registered window even when another has focus. Check the current window ID. |
| Dialog missing from the tree | Inspect all roots. The result may be one object or an array. A dialog marker may appear on a descendant. |
| Empty field lacks `editableText` | In a live test, `type_text` worked on the node showing the placeholder. Confirm the field's identity from its surroundings and verify the resulting value. A placeholder alone does not establish editability. |
| Control ID went stale | Read the current tree after navigation, scrolling or reload. Match the label and supported action in the intended container. |
| Custom gesture has no action | Check advertised alternatives. Raw keys, coordinates and dragging may be unavailable. Identify what remains unverified. |
| Screenshot omits part of the desktop | Compose capture may exclude native decorations, OS dialogs and other windows. Still images document sampled states. Video needs a recorder. |

## Parallel sessions

Two independent clients could see the same live dialog in testing. Window IDs
select windows within one app. A separate bridge or display alone cannot isolate
input, builds or reloads.

On the JVM, a per-compilation PID file can redirect a reconnecting client to
another instance. Where the launch arguments include `-Dcompose.reload.pidFile`,
compare the file's `pid` with the app JVM you launched. A Gradle or display
wrapper can have a different PID. Check the JVM's checkout and profile against
your launch. If ownership is ambiguous, avoid input, reload and shutdown.

For independent runs, separate build outputs and
discovery paths (often separate checkouts), profiles and graphical sessions.
Otherwise serialize state changes.
[Example Gradle outputs](https://github.com/JetBrains/compose-hot-reload/blob/c4c6ee00720ee638c99fc1f7afb03238a869e280/hot-reload-gradle-plugin/src/main/kotlin/org/jetbrains/compose/reload/gradle/compilationExtensions.kt#L20-L75)

## Cleanup

Scene IDs are server-local. A launcher observed in testing expired scenes after
five minutes. Close the owned scene explicitly while its server is available.

Closing a stdio client left a Gradle server alive in testing. JetBrains documents
a [shutdown fix](https://github.com/JetBrains/compose-hot-reload/commit/91387df).
Verify cleanup of owned processes, displays and temporary profiles. Leave shared
servers, Gradle daemons and other agents' applications alone.

[Window selection](https://github.com/JetBrains/compose-hot-reload#targeting-a-specific-window)
