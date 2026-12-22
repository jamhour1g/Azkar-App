package com.azkar.util

import de.infix.testBalloon.framework.core.testSuite
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.assertj.core.api.Assertions.assertThat
import java.io.IOException

// TestBalloon generates the test entry point, but the IDE does not see that usage.
@Suppress("unused")
val RunCatchingCancellableSuite by testSuite("Cancellable result handling") {
    test("returns values and captures ordinary failures") {
        val failure = IllegalStateException("failed")
        assertThat(runCatchingCancellable { 42 }.getOrThrow()).isEqualTo(42)
        assertThat(runCatchingCancellable<Int> { throw failure }.exceptionOrNull()).isSameAs(failure)
    }

    test("propagates cancellation instead of capturing it") {
        val cancellation = CancellationException("cancelled")
        val thrown = runCatching { runCatchingCancellable { throw cancellation } }.exceptionOrNull()
        assertThat(thrown).isSameAs(cancellation)
    }

    test("cancelled calls cannot deliver stale results or report late IO failures") {
        val delivered = mutableListOf<Result<Int>>()
        coroutineScope {
            for (fail in listOf(false, true)) {
                launch {
                    val result =
                        runCatchingCancellable {
                            cancel()
                            if (fail) throw IOException("interrupted")
                            42
                        }
                    delivered.add(result)
                }.join()
            }
        }
        assertThat(delivered).isEmpty()
    }
}
