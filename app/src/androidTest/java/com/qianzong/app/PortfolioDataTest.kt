package com.qianzong.app

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test

class PortfolioDataTest {
    @Test fun changingBaseRevaluesAllHistoryAtomicallyAndPreservesOriginalAmounts() = runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val app=instrumentation.targetContext.applicationContext as Application
        val name="base-conversion-${System.nanoTime()}.db"
        val calls=mutableListOf<String>()
        var failRequests=false
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote=error("Not a price refresh")
            override suspend fun fx(from:String,to:String):Quote {
                calls+=from
                if(failRequests && from=="USD") error("error_network")
                return Quote(when(from) {"USD"->"0.9";"CNY"->"0.125";else->"0.006"},"fixture")
            }
        }
        LedgerStore(app,name).use {store ->
            store.save(Entry(id="usd",income=true,amount=12345,currency="USD",rate=700000000,baseAmount=86415,category="工资",time=1))
            store.save(Entry(id="cny",income=false,amount=8888,currency="CNY",rate=100000000,baseAmount=8888,category="吃饭",time=2))
            store.save(Entry(id="jpy",income=false,amount=2000,currency="JPY",rate=5000000,baseAmount=10000,category="购物",time=3))
            store.save(Asset(id="stock",name="VXUS",symbol="VXUS",category="美股",amount=10000,currency="USD",rate=700000000,baseAmount=70000,market="NASDAQ"))
        }
        val vm=LedgerViewModel(app,name) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            withTimeout(5000) {vm.state.first {!it.loading}}
            vm.settings(vm.state.value.settings.copy(base="EUR",dynamicColor=false,themeColor="BLUE",refreshMinutes=60))
            val success=vm.state.value
            assertEquals("EUR",success.settings.base)
            assertEquals(setOf("USD","CNY","JPY"),calls.toSet());assertEquals(3,calls.size)
            assertEquals(12345L,success.entries.first {it.id=="usd"}.amount)
            assertEquals(11111L,success.entries.first {it.id=="usd"}.baseAmount)
            assertEquals(1111L,success.entries.first {it.id=="cny"}.baseAmount)
            assertEquals(1200L,success.entries.first {it.id=="jpy"}.baseAmount)
            assertEquals(9000L,success.assets.single().baseAmount)
            failRequests=true
            try {vm.settings(success.settings.copy(base="GBP"));fail("Expected failed conversion")} catch(e:IllegalStateException) {assertEquals("error_network",e.message)}
            LedgerStore(app,name).use {store ->
                assertEquals(success.settings,store.settings())
                assertEquals(success.entries,store.entries())
                assertEquals(success.assets,store.assets())
                assertEquals("NASDAQ",store.assets().single().market)
            }
        } finally {instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(name)}
    }

    @Test fun symbolOnlyDraftFetchesMissingValuesAndAutomaticOpenIsThrottledAcrossReloads() = runBlocking {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val app=instrumentation.targetContext.applicationContext as Application
        val name="auto-portfolio-${System.nanoTime()}.db"
        var priceCalls=0
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {priceCalls++;return Quote("80","fixture","NASDAQ")}
            override suspend fun fx(from:String,to:String)=Quote("7.2","fixture")
        }
        val draft=Asset(name="",symbol=" vxus ",category="美股",amount=0,currency="USD",rate=0,baseAmount=0,quantity="18")
        val vm=LedgerViewModel(app,name) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            withTimeout(5000) {vm.state.first {!it.loading}}
            vm.saveAssetDraft(draft,"")
            val saved=vm.state.value.assets.single()
            assertEquals("VXUS",saved.name);assertEquals("VXUS",saved.symbol)
            assertEquals("NASDAQ",saved.market)
            assertEquals(144000L,saved.amount);assertEquals(1036800L,saved.baseAmount)
            vm.maybeRefreshAssets(true)
            vm.maybeRefreshAssets(false)
            assertEquals(1,priceCalls)
            vm.testQuoteService(vm.state.value.settings)
            vm.settings(vm.state.value.settings.let {it.copy(quoteVerification=it.quoteServiceIdentity)})
            vm.setEditorOpen(true)
            vm.maybeRefreshAssets(true)
            assertEquals(1,priceCalls)
            vm.setEditorOpen(false)
            vm.maybeRefreshAssets(true)
            withTimeout(5000) {vm.state.first {it.assetRefreshResult!=null&&!it.refreshingAssets}}
            assertEquals(2,priceCalls)
            vm.maybeRefreshAssets(true)
            vm.maybeRefreshAssets(false)
            assertEquals(2,priceCalls)
            LedgerStore(app,name).use {assertTrue(it.lastRefreshAttempt()>0)}
            val second=LedgerViewModel(app,name) {quotes}
            val secondOwner=ViewModelStore().apply {put("vm",second)}
            try {
                withTimeout(5000) {second.state.first {!it.loading}}
                assertTrue(second.state.value.settings.quoteServiceVerified)
                second.maybeRefreshAssets(true)
                assertEquals(2,priceCalls)
            } finally {instrumentation.runOnMainSync {secondOwner.clear()}}
        } finally {instrumentation.runOnMainSync {owner.clear()};app.deleteDatabase(name)}
    }
}
