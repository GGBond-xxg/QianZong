package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class AssetRefreshTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    private fun holding(name:String="VXUS",currency:String="USD")=Asset(name=name,category="美股",amount=141093,currency=currency,
        rate=666970000,baseAmount=941063,quantity="18",unitPrice="78.385",symbol=name)

    @Test fun onlyHeldSymbolsAreFetchedAndFailedSharedFxIsNotRetried() = runBlocking {
        val symbols=mutableListOf<String>()
        var fxCalls=0
        var failFx=false
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {
                symbols+=symbol
                return Quote("80","fixture")
            }
            override suspend fun fx(from:String,to:String):Quote {
                fxCalls++
                assertEquals("USD",from);assertEquals("CNY",to)
                if(failFx) error("error_network")
                return Quote("7","fixture")
            }
        }
        val assets=listOf("VXUS","SGOV","SCHD","QQQI").map {holding(it)} +
            holding(" vxus ") + holding("银行卡","CNY").copy(kind=AssetKind.CASH,quantity="",category="其他资产")
        val refresher=AssetRefresher(quotes)
        val success=refresher.refresh(assets,"CNY") {_,_->true}
        assertEquals(listOf("VXUS","SGOV","SCHD","QQQI"),symbols)
        assertEquals(1,fxCalls)
        assertEquals(5,success.updated);assertEquals(1,success.skipped)
        failFx=true;fxCalls=0;symbols.clear()
        val failure=refresher.refresh(assets,"CNY") {_,_->fail("Incomplete quote committed");true}
        assertEquals(1,fxCalls)
        assertEquals(4,symbols.size)
        assertEquals(5,failure.failures.size)
        assertEquals(0,failure.updated)
    }

    @Test fun batchUsesNewPriceAndFxAndPersistsOnlyCompleteSnapshots() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="asset-refresh-${System.nanoTime()}.db"
        var fxCalls=0
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String):Quote {fxCalls++;return Quote("7.2","test FX")}
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {
                if(symbol=="FAIL") error("error_network")
                if(symbol=="STALE") return Quote("80","test quote_stale")
                return Quote("80.12345678","test price")
            }
        }
        try {
            LedgerStore(context,name).use {store ->
                val first=holding()
                val failed=holding("FAIL")
                val stale=holding("STALE")
                val manual=holding("Cash").copy(quantity="",unitPrice="",category="其他资产",amount=10000)
                val domestic=manual.copy(id="domestic",currency="CNY",rate=100000000,baseAmount=10000)
                val missing=holding("No symbol").copy(symbol="")
                val assets=listOf(first,failed,stale,manual,domestic,missing)
                assets.forEach {store.save(it)}
                val result=AssetRefresher(quotes).refresh(assets,"CNY") {_,next ->store.save(next);true}
                assertEquals(2,result.updated)
                assertEquals(1,result.skipped)
                assertEquals(3,result.failures.size)
                assertEquals(1,fxCalls)
                val saved=store.assets().associateBy {it.id}
                assertEquals(144222L,saved.getValue(first.id).amount)
                assertEquals(1038398L,saved.getValue(first.id).baseAmount)
                assertEquals(720000000L,saved.getValue(first.id).rate)
                assertEquals("80.12345678",saved.getValue(first.id).unitPrice)
                assertEquals(72000L,saved.getValue(manual.id).baseAmount)
                assertEquals(10000L,saved.getValue(manual.id).amount)
                listOf(failed,stale,domestic,missing).forEach {assertEquals(it,saved[it.id])}
            }
            LedgerStore(context,name).use {assertEquals(144222L,it.assets().first {a->a.name=="VXUS"}.amount)}
        } finally {context.deleteDatabase(name)}
    }

    @Test fun failedFxAndCancellationNeverCommitAndChangedHoldingIsReported() = runBlocking {
        var commits=0
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=Quote("80","test")
            override suspend fun fx(from:String,to:String):Quote=error("error_network")
        }
        val result=AssetRefresher(quotes).refresh(listOf(holding()),"CNY") {_,_->commits++;true}
        assertEquals(0,commits)
        assertEquals("error_network",result.failures.single().reason)
        val changed=AssetRefresher(quotes).refresh(listOf(holding(currency="CNY")),"CNY") {_,_->false}
        assertEquals("error_refresh_changed",changed.failures.single().reason)
        val cancelled=object:AssetQuotes by quotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote=throw CancellationException()
        }
        try {
            AssetRefresher(cancelled).refresh(listOf(holding()),"CNY") {_,_->commits++;true}
            fail("Cancellation must propagate")
        } catch (_:CancellationException) {assertEquals(0,commits)}
    }

    @Test fun refreshButtonUpdatesHoldingsAndHasLoadingStateInEveryTheme() {
        val name="asset-ui-${System.nanoTime()}.db"
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote {delay(700);return Quote("80","fixture")}
            override suspend fun fx(from:String,to:String)=Quote("7.2","fixture FX")
        }
        LedgerStore(rule.activity,name).use {store ->
            store.save(store.settings().copy(language="zh-CN",appearance="深色"))
            store.save(holding())
            store.save(holding("SGOV").copy(quantity="44.2263",unitPrice="100.645",amount=445116,baseAmount=2968256))
        }
        val vm=LedgerViewModel(rule.activity.application,name) {quotes}
        val owner=ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("tab2").performClick()
            AppStyle.entries.forEach {style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.waitForIdle()
                rule.onNodeWithText("78.385 USD").assertExists()
                rule.onNodeWithTag("refreshAssets").assertIsEnabled().performClick()
                rule.onNodeWithTag("refreshAssets").assertIsNotEnabled()
                rule.waitUntil(10000) {!vm.state.value.refreshingAssets}
                rule.onNodeWithText("1440.00 USD").assertExists()
                rule.onNodeWithText("10368.00 CNY").assertExists()
                rule.onNode(hasText("80 USD") and hasAnyAncestor(hasTestTag("holding-"+vm.state.value.assets.first {it.name=="VXUS"}.id)),useUnmergedTree=true).assertExists()
                rule.onNodeWithText("已更新 2 项").assertExists()
                val instrumentation=InstrumentationRegistry.getInstrumentation()
                val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"asset-validation").apply {mkdirs()}
                val bitmap=instrumentation.uiAutomation.takeScreenshot()
                try {File(folder,"${style.name}-assets.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {bitmap.recycle()}
                runBlocking {vm.save(vm.state.value.assets.first {it.name=="VXUS"}.copy(unitPrice="78.385",amount=141093))}
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }
}
