package com.qianzong.app

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class FxCacheAndAssetSortTest {
    @Test fun ratesSurviveRecreationAndExpireWithoutSlidingTheTimestamp()=runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="fx-test-${System.nanoTime()}"
        val prefs=context.getSharedPreferences(name,Context.MODE_PRIVATE)
        var time=1000L
        try {
            val first=FxQuoteCache(prefs) {time}
            assertEquals("0.85",first.get("service","HKD","CNY") {Quote("0.85","fixture")}.value)
            val reopened=FxQuoteCache(prefs) {time}
            time+=FxQuoteCache.TTL_MILLIS-1
            assertEquals("0.85",reopened.get("service","HKD","CNY") {error("Cache miss")}.value)
            time++
            assertNull(reopened.peek("service","HKD","CNY"))
            assertEquals("0.86",reopened.get("service","HKD","CNY") {Quote("0.86","new")}.value)
            time=0
            assertNull(reopened.peek("service","HKD","CNY"))
        } finally {context.deleteSharedPreferences(name)}
    }

    @Test fun concurrentRequestsShareOneFetchAndExplicitRefreshReplacesCache()=runBlocking {
        val cache=FxQuoteCache()
        var calls=0
        val results=coroutineScope {(1..8).map {async {
            cache.get("service","HKD","CNY") {calls++;delay(25);Quote("0.85","fixture")}
        }}.awaitAll()}
        assertEquals(1,calls)
        assertTrue(results.all {it.value=="0.85"})
        cache.get("service","HKD","CNY",force=true) {calls++;Quote("0.86","fresh")}
        assertEquals(2,calls)
        assertEquals("0.86",cache.peek("service","HKD","CNY")?.value)
    }

    @Test fun currencyDirectionBaseAndServiceCredentialsDoNotShareRates()=runBlocking {
        val cache=FxQuoteCache()
        val a=Settings(apiUrl="https://example.invalid",apiToken="one")
        val b=a.copy(apiToken="two")
        cache.get(a.quoteServiceIdentity,"HKD","CNY") {Quote("0.85","fixture")}
        assertNull(cache.peek(b.quoteServiceIdentity,"HKD","CNY"))
        assertNull(cache.peek(a.copy(apiUrl="https://other.invalid").quoteServiceIdentity,"HKD","CNY"))
        assertNull(cache.peek(a.quoteServiceIdentity,"CNY","HKD"))
        assertNull(cache.peek(a.quoteServiceIdentity,"HKD","USD"))
        assertEquals("1",cache.get("service","CNY","CNY") {error("Identity must be local")}.value)
    }

    @Test fun errorsStaleAndInvalidResponsesAreNeverCached()=runBlocking {
        val cache=FxQuoteCache()
        assertTrue(runCatching {cache.get("s","USD","CNY") {error("offline")}}.isFailure)
        listOf(Quote("7","quote_stale"),Quote("0","fixture"),Quote("NaN","fixture")).forEach {quote ->
            assertTrue(runCatching {cache.get("s","USD","CNY") {quote}}.isFailure)
            assertNull(cache.peek("s","USD","CNY"))
        }
        assertEquals("7",cache.get("s","USD","CNY") {Quote("7","ok")}.value)
    }

    @Test fun assetSortUsesBaseValuesAndDeterministicTies() {
        val a=Asset(id="a",name="Alpha",category="其他资产",amount=10000,currency="HKD",rate=85000000,baseAmount=8500,time=2)
        val b=a.copy(id="b",name="Beta",amount=9000,currency="CNY",baseAmount=9000,time=1)
        val c=a.copy(id="c",name="Alpha",time=2)
        val assets=listOf(c,b,a)
        fun ids(sort:AssetSort)=sort.sorted(assets,Locale.ENGLISH).map {it.id}
        assertEquals(listOf("b","a","c"),ids(AssetSort.VALUE_HIGH))
        assertEquals(listOf("a","c","b"),ids(AssetSort.VALUE_LOW))
        assertEquals(listOf("a","c","b"),ids(AssetSort.UPDATED))
        assertEquals(listOf("a","c","b"),ids(AssetSort.NAME))
        assertEquals(listOf("b","a","c"),ids(AssetSort.CURRENCY))
        assertEquals(listOf("c","b","a"),assets.map {it.id})
    }
}
