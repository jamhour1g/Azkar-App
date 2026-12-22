package com.azkar

import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException

/** JVM fallback shared by desktop threads and unhandled root coroutine failures. */
internal class UncaughtExceptionLogger(
    private val previous: Thread.UncaughtExceptionHandler?,
    private val logger: KLogger = KotlinLogging.logger {},
) : Thread.UncaughtExceptionHandler {
    override fun uncaughtException(
        thread: Thread,
        failure: Throwable,
    ) {
        try {
            if (failure !is CancellationException) {
                logger.error(failure) { "Uncaught exception on thread ${thread.name}" }
            }
        } finally {
            previous?.uncaughtException(thread, failure)
        }
    }
}
