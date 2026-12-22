package com.azkar.util

import io.github.oshai.kotlinlogging.KLogger
import io.github.oshai.kotlinlogging.KotlinLogging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlin.coroutines.ContinuationInterceptor

/** For independently owned services only. Compose supplies its own parent job and exception handling. */
internal fun backgroundScope(
    name: String,
    dispatcher: CoroutineDispatcher,
    logger: KLogger = KotlinLogging.logger {},
): CoroutineScope {
    val handler =
        CoroutineExceptionHandler { context, failure ->
            if (failure !is CancellationException) {
                logger.error(failure) {
                    "Unhandled coroutine failure scope=$name coroutine=${context[CoroutineName]?.name} " +
                        "dispatcher=${context[ContinuationInterceptor]}"
                }
            }
        }
    return CoroutineScope(SupervisorJob() + dispatcher + CoroutineName(name) + handler)
}
