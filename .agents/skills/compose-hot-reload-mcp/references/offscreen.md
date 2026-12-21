# Offscreen capture

A single composable can render without a live app. `status.connected=false` describes
the attached application and does not rule out offscreen capture. When `run_headless`
is missing, check the [target and server options](setup.md#offscreen-tools).

## Choosing an entry point

The JVM launcher calls a composable on the target's runtime classpath. An existing
parameterless function can work without a new preview annotation. For example, a
top-level `CardPreview` in `Card.kt` under package `com.example` typically maps to
these `run_headless` arguments. Optional dimensions are in pixels.

```json
{
  "class_name": "com.example.CardKt",
  "function_name": "CardPreview",
  "width": 640,
  "height": 320
}
```

A custom JVM file name can change the declaring class. Check the compiled target if
the launcher cannot find the symbol. Required arguments, test-only code and missing
composition locals can also prevent rendering.

## Freshness after edits

Starting another scene can reuse old classes. If the target exposes a headless
argument-file task, check that its compile, resource and classpath preparation
tasks succeed or report up-to-date before rendering. For example, on a Kotlin/JVM
target that provides this task, the following refreshes the launch inputs.

```sh
./gradlew -Pcompose.reload.mcp.headlessToolsEnabled=true :app:hotMcpHeadlessArgfile
```

Run build preparation only on owned outputs. It can clear hot classes used by
another run. If the task is absent, use the target's build path. Reconnect an
owned server if its launch configuration changed.

## Scene lifetime and evidence

- The returned `id` belongs to this server. Pass it as `session_id` to
  `take_screenshot` and release the scene with `close_headless` on the same server,
  including when capture fails. Scenes can time out. A second bridge or server can
  issue the same ID for a different scene.
- `save_to` refers to an absolute path on the server. A saved image may also arrive
  inline. Use distinct paths for each state and inspect the image itself.
- The launcher can bypass app startup, theme wrappers, preview variants and locale
  settings. Confirm which configuration the image shows. Sample data cannot establish
  live behavior. For input or navigation, check the [live app guide](live-app.md).
- For asynchronous content, inspect fresh captures of the same scene within a
  bounded wait. Look for the expected content after loading completes. Identical
  images of a placeholder prove nothing about the loaded state. If the state
  cannot be established offscreen, use an interactive surface or report the gap.

[Example JVM launcher](https://github.com/JetBrains/compose-hot-reload/blob/c4c6ee00720ee638c99fc1f7afb03238a869e280/hot-reload-runtime-jvm/src/main/kotlin/org/jetbrains/compose/reload/jvm/DevApplication.kt#L57-L104)
· [Example session registry](https://github.com/JetBrains/compose-hot-reload/blob/c4c6ee00720ee638c99fc1f7afb03238a869e280/hot-reload-mcp/src/main/kotlin/org/jetbrains/compose/reload/mcp/HeadlessSession.kt#L117-L168)
