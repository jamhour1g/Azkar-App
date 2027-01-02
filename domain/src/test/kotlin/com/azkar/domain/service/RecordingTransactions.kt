package com.azkar.domain.service

/** Count transactions at the service boundary, independently of repository saves. */
internal class RecordingTransactions : TransactionRunner {
    var count: Int = 0
        private set

    override suspend fun <T> run(block: suspend () -> T): T {
        count++
        return block()
    }
}
