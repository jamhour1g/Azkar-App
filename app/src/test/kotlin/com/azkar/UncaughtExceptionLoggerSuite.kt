package com.azkar

import ch.qos.logback.classic.Level
import com.azkar.testing.captureLogs
import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CancellationException
import org.assertj.core.api.Assertions.assertThat

@Suppress("unused")
val UncaughtExceptionLoggerSuite by testSuite("Uncaught desktop failures") {
    test("logs a worker failure once and forwards the original failure") {
        val failure = IllegalStateException("worker failed")
        val forwarded = mutableListOf<Throwable>()
        val logs =
            captureLogs { logger ->
                val worker = Thread({ throw failure }, "test-worker")
                worker.uncaughtExceptionHandler =
                    UncaughtExceptionLogger({ thread, cause ->
                        if (thread === worker) forwarded.add(cause)
                    }, logger)
                worker.start()
                worker.join()
            }
        val event = logs.at(Level.ERROR).single()
        assertThat(event.formattedMessage).contains("test-worker")
        assertThat(event.throwableProxy.message).isEqualTo(failure.message)
        assertThat(forwarded).containsExactly(failure)
    }

    test("cancellation is not logged as a crash") {
        val logs =
            captureLogs { logger ->
                UncaughtExceptionLogger(null, logger).uncaughtException(Thread.currentThread(), CancellationException())
            }
        assertThat(logs.events).isEmpty()
    }
}
