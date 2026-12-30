# Logging

## Inspect a failure

Azkar writes to the console and `~/.azkar/logs/azkar.log` at `INFO` by default.
Set `AZKAR_LOG_LEVEL` for a single run to include lifecycle and scheduler details.

```bash
AZKAR_LOG_LEVEL=DEBUG ./gradlew :app:run
```

[Logback](../app/src/main/resources/logback.xml) reads the JVM property first, then the
environment variable. It rotates files daily and at 10 MB, compresses archives and keeps
up to 14 days within a 100 MB archive limit. To see coroutine names and IDs on threads,
add `-Dkotlinx.coroutines.debug=on` to the app JVM options.

## Write a diagnostic

Use kotlin-logging through the shared Gradle convention. Give classes a constructor
parameter and functions a defaulted parameter so tests can inject an isolated logger.

```kotlin
private val defaultLogger = KotlinLogging.logger {}

class SettingsStore(
    private val dataStore: DataStore<Preferences>,
    private val scope: CoroutineScope,
    private val logger: KLogger = defaultLogger,
)
```

Use lazy messages. Pass the throwable separately to retain the stack trace. For structured
context, use a payload and keep `%kvp` in both Logback patterns so the fields reach the logs.

```kotlin
logger.error(failure) { "Unable to open the application database" }

logger.atWarn {
    message = "Dropped locales missing counterpart"
    payload = mapOf("remembranceId" to row.id, "droppedTranslations" to droppedTranslations)
}
```

| Level | When to use it |
| --- | --- |
| `debug` | Repeated events such as scheduler ticks or pool activity |
| `info` | Milestones such as startup, schema changes or seed counts |
| `warn` | Recoverable problems such as falling back to a saved location |
| `error` | Failures caught at a boundary where the cause would otherwise be lost |

Report lost data or failed work to the caller through a return value or callback.
For example, `SeedDataLoader.load()` returns the counts it seeded. Test those results
directly so changes to log wording cannot break behavior tests.
[Detekt](../config/detekt/detekt.yml) restricts direct SLF4J and Java logger imports
and console printing.

## Coroutine failures

- Use [backgroundScope](../app/src/main/kotlin/com/azkar/util/BackgroundScope.kt) for
  independently owned services. Its supervisor keeps sibling jobs running. Name shared
  jobs with `launch(CoroutineName("…"))` and keep user data out of names. Search for
  `scope=Notifications coroutine=ReminderScheduler` to find unhandled scheduler failures.
- In Compose, use `rememberCoroutineScope { CoroutineName("…") }` to keep the
  composition's lifecycle and error handling.
- Use [runCatchingCancellable](../app/src/main/kotlin/com/azkar/util/RunCatchingCancellable.kt)
  for a coroutine returning a `Result`. It rethrows cancellation and checks activity before
  and after the call. Blocking work can still finish after cancellation. Check
  `ensureActive()` before committing side effects and put required cleanup in `finally`.
- The [JVM fallback](../app/src/main/kotlin/com/azkar/UncaughtExceptionLogger.kt) logs
  uncaught failures except cancellation and forwards to the previous handler. Await
  `Deferred` results at the call site to observe their failures.

## Test the log output

[Test logging](../config/logback/logback-test.xml) sets `com.azkar` to `DEBUG` and the root
to `WARN`. For tests of logging itself, [captureLogs](../config/testing/com/azkar/testing/LogCapture.kt)
provides a separate logger per capture. In `:app`, use `renderAsProduction(logs.at(Level.WARN).single())`
to check how a captured event appears with the shipped pattern.
[LoggingPatternSuite](../app/src/test/kotlin/com/azkar/LoggingPatternSuite.kt) covers structured
fields and messages without a payload.
