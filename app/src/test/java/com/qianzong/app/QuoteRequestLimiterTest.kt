package com.qianzong.app

import com.qianzong.app.data.QuoteRequestLimiter
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class QuoteRequestLimiterTest {
    @Test fun fourStocksAndSharedFxHaveNoArtificialDelayButNinthCallWaits() = runBlocking {
        var time = 0L
        val waits = mutableListOf<Long>()
        val limiter = QuoteRequestLimiter(now = { time }, pause = { waits += it; time += it })
        repeat(5) { limiter.acquire() }
        assertTrue(waits.isEmpty())
        repeat(3) { limiter.acquire() }
        time = 20_000
        limiter.acquire()
        assertEquals(listOf(40_000L), waits)
        assertEquals(60_000L, time)
    }

    @Test fun overlappingEditorsShareBudgetAndCancellationDoesNotReserveWaitingSlot() = runBlocking {
        var time = 0L
        val limiter = QuoteRequestLimiter(now = { time }, pause = { awaitCancellation() })
        coroutineScope { repeat(8) { launch { limiter.acquire() } } }
        val waiting = launch { limiter.acquire(); fail("Ninth request bypassed budget") }
        yield()
        assertTrue(waiting.isActive)
        waiting.cancelAndJoin()
        time = 60_000
        withTimeout(1000) { repeat(8) { limiter.acquire() } }
    }

    @Test fun serverLimitFailsFastUntilCooldownExpires() = runBlocking {
        var time = 0L
        val limiter = QuoteRequestLimiter(now = { time }, pause = { fail("Should fail promptly") })
        limiter.acquire()
        limiter.limited()
        repeat(4) {
            try { limiter.acquire(); fail("Expected server cooldown") }
            catch (e: IllegalStateException) { assertEquals("error_rate_limit", e.message) }
        }
        time = 60_000
        limiter.acquire()
    }
}
