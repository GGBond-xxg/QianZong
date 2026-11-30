package com.qianzong.app.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.ArrayDeque

/** Local HTTP request budget, not a measurement of the proxy's upstream credit usage. */
internal class QuoteRequestLimiter(
    private val capacity: Int = 8,
    private val windowMillis: Long = 60_000,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val pause: suspend (Long) -> Unit = { delay(it) }
) {
    private val mutex = Mutex()
    private val starts = ArrayDeque<Long>()
    private var blockedUntil: Long? = null

    suspend fun acquire() {
        while (true) {
            val wait = mutex.withLock {
                val time = now()
                check(blockedUntil?.let { time < it } != true) { "error_rate_limit" }
                while (starts.isNotEmpty() && time - starts.first >= windowMillis) starts.removeFirst()
                if (starts.size < capacity) {
                    starts.addLast(time)
                    0L
                } else windowMillis - (time - starts.first)
            }
            if (wait == 0L) return
            pause(wait)
        }
    }

    // Stop the rest of a refresh promptly when the server says its actual quota is exhausted.
    suspend fun limited() = mutex.withLock { blockedUntil = now() + windowMillis }
}
