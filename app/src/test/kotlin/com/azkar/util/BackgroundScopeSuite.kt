package com.azkar.util

import ch.qos.logback.classic.Level
import com.azkar.testing.captureLogs
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat

@Suppress("unused")
val BackgroundScopeSuite by testSuite("Background scope diagnostics") {
    test("identifies the failed child and keeps its supervisor active") {
        val logs =
            captureLogs { logger ->
                val scope = backgroundScope("Notifications", Dispatchers.Default, logger)
                try {
                    assertThat(scope.coroutineContext[CoroutineName]?.name).isEqualTo("Notifications")
                    scope.launch(CoroutineName("ReminderScheduler")) { error("failed tick") }.join()
                    scope.launch { throw CancellationException("stopped") }.join()
                    assertThat(scope.isActive).isTrue()
                } finally {
                    scope.cancel()
                }
            }
        val event = logs.at(Level.ERROR).single()
        assertThat(
            event.formattedMessage,
        ).contains("scope=Notifications", "coroutine=ReminderScheduler", "dispatcher=Dispatchers.Default")
        assertThat(event.throwableProxy.message).isEqualTo("failed tick")
    }
}
