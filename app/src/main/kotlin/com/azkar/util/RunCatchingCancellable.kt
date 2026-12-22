package com.azkar.util

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** A blocking call may return a value or an I/O failure even after its caller was cancelled. */
internal suspend inline fun <T> runCatchingCancellable(block: () -> T): Result<T> {
    val context = currentCoroutineContext()
    context.ensureActive()
    val result = runCatching(block)
    val failure = result.exceptionOrNull()
    if (failure is CancellationException) throw failure
    context.ensureActive()
    return result
}
