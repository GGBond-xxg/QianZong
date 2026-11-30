package com.qianzong.app

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class ParallelAssetRefreshTest {
    private fun asset(symbol:String,currency:String="CNY")=Asset(id=symbol,name=symbol,symbol=symbol,category="美股",
        amount=100,currency=currency,rate=100000000,baseAmount=100,quantity="1",unitPrice="1")

    @Test fun slowPriceAndFxDoNotBlockAnIndependentHolding()=runBlocking {
        val release=CompletableDeferred<Unit>()
        val started=Channel<String>(Channel.UNLIMITED)
        val committed=Channel<String>(Channel.UNLIMITED)
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String):Quote {started.send("FX");release.await();return Quote("7","fixture")}
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {
                started.send(symbol);if(symbol=="SLOW") release.await();return Quote("2","fixture")
            }
        }
        val refresh=async {AssetRefresher(quotes).refresh(listOf(asset("SLOW","USD"),asset("FAST")),"CNY") {old,_->committed.send(old.id);true}}
        try {
            withTimeout(5000) {
                assertEquals(setOf("FX","SLOW","FAST"),List(3) {started.receive()}.toSet())
                assertEquals("FAST",committed.receive())
            }
            assertFalse(refresh.isCompleted)
        } finally {release.complete(Unit)}
        assertEquals(2,refresh.await().updated)
    }

    @Test fun concurrencyIsBoundedAndDuplicateSymbolsShareOneRequest()=runBlocking {
        val release=CompletableDeferred<Unit>();val started=Channel<String>(Channel.UNLIMITED)
        val active=AtomicInteger();val peak=AtomicInteger();val calls=AtomicInteger()
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=error("Identity FX should not request")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {
                calls.incrementAndGet();val count=active.incrementAndGet();peak.updateAndGet {maxOf(it,count)}
                try {started.send(symbol);release.await();return Quote("2","fixture")} finally {active.decrementAndGet()}
            }
        }
        val assets=(1..7).map {asset("S$it")}+asset("S1").copy(id="duplicate")
        val refresh=async {AssetRefresher(quotes).refresh(assets,"CNY") {_,_->true}}
        try {withTimeout(5000) {repeat(4) {started.receive()}};yield();assertEquals(4,calls.get())}
        finally {release.complete(Unit)}
        assertEquals(8,refresh.await().updated);assertEquals(7,calls.get());assertEquals(4,peak.get())
    }

    @Test fun startupUsesConcurrentRefreshAndDoesNotStartDuplicateManualOrAutoJobs()=runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val app=instrumentation.targetContext.applicationContext as Application
        val database="startup-refresh-${System.nanoTime()}.db"
        val started=Channel<String>(Channel.UNLIMITED);val release=CompletableDeferred<Unit>();val calls=AtomicInteger()
        LedgerStore(app,database).use {store->
            val settings=store.settings().copy(refreshOnOpen=true,base="CNY")
            store.save(settings.copy(quoteVerification=settings.quoteServiceIdentity))
            (1..4).forEach {store.save(asset("S$it","USD"))}
        }
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=Quote("7","fixture")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {
                calls.incrementAndGet();started.send(symbol);release.await();return Quote("2","fixture")
            }
        }
        val vm=LedgerViewModel(app,database) {quotes};val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            vm.maybeRefreshAssets(onOpen=true)
            withTimeout(5000) {repeat(4) {started.receive()}}
            assertTrue(vm.state.value.refreshingAssets)
            vm.refreshAssets();vm.maybeRefreshAssets(onOpen=true)
            assertEquals(4,calls.get())
            release.complete(Unit)
            withTimeout(5000) {vm.state.first {!it.refreshingAssets}}
            assertEquals(4,vm.state.value.assetRefreshResult?.updated)
            vm.maybeRefreshAssets(onOpen=true);assertEquals(4,calls.get())
            vm.refreshAssets()
            withTimeout(5000) {vm.state.first {!it.refreshingAssets}}
            assertEquals(8,calls.get());assertEquals(4,vm.state.value.assetRefreshResult?.updated)
        } finally {release.complete(Unit);instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(database)}
    }
}
