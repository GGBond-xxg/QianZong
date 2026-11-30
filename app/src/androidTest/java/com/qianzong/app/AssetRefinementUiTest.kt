package com.qianzong.app

import android.content.Context
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class AssetRefinementUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun defaultCashCachedCurrencyAndSortWorkAcrossThemes() {
        val db="asset-refinement-${System.nanoTime()}.db"
        val sortPrefs=rule.activity.getSharedPreferences("asset-list",Context.MODE_PRIVATE)
        val oldSort=sortPrefs.getString("sort",null)
        val settings=Settings(language="zh-CN",appearance="深色",dynamicColor=false,refreshOnOpen=false,apiUrl="https://example.invalid",apiToken="fixture-${System.nanoTime()}")
        val fxPrefs=rule.activity.getSharedPreferences("fx-quotes",Context.MODE_PRIVATE)
        val cacheKey="${settings.quoteServiceIdentity}:HKD:CNY"
        fxPrefs.edit().putString(cacheKey,JSONObject().put("value","0.85").put("info","fixture").put("time",System.currentTimeMillis()).toString()).commit()
        LedgerStore(rule.activity,db).use {
            it.save(settings)
            it.save(Asset(id="cash",name="银行卡",category="其他资产",amount=100000,currency="CNY",rate=100000000,baseAmount=100000,kind=AssetKind.CASH))
            it.save(Asset(id="cn",name="588940",symbol="588940",market="SH",category="A股",amount=329460,currency="CNY",rate=100000000,baseAmount=329460,quantity="5100",unitPrice="0.646"))
            it.save(Asset(id="gold",name="支付宝进阶黄金",category="其他资产",amount=3774832,currency="CNY",rate=100000000,baseAmount=3774832))
            it.save(Asset(id="us",name="QQQI",symbol="QQQI",market="NASDAQ",category="美股",amount=244489,currency="USD",rate=666300000,baseAmount=1629030,quantity="51.2932",unitPrice="47.665"))
        }
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String):Quote=error("Cached FX should fill the form")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String):Quote=error("Cash does not need a stock quote")
        }
        val vm=LedgerViewModel(rule.activity.application,db) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("tab2").performClick()
            AppStyle.entries.forEachIndexed {index,style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
                rule.onNodeWithTag("assetSort").performScrollTo().performClick()
                rule.onNodeWithText("金额从高到低",useUnmergedTree=true).performClick()
                assertEquals("VALUE_HIGH",sortPrefs.getString("sort",null))
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("holding-cn"))
                snapshot("${style.name}-holdings")
                rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
                rule.onNodeWithText("添加资产").performScrollTo().performClick()
                rule.onNodeWithTag("assetName").assertExists()
                rule.onNodeWithTag("assetSymbol").assertDoesNotExist()
                rule.onNodeWithTag("assetCurrency").performClick()
                rule.onNodeWithText("HKD",useUnmergedTree=true).performClick()
                rule.onNodeWithTag("assetRate").performScrollTo().assertTextContains("0.85")
                rule.onNodeWithTag("assetName").performScrollTo().performTextInput("港币账户$index")
                rule.onNodeWithTag("assetAmount").performScrollTo().performTextInput("100")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                snapshot("${style.name}-cached-fx")
                rule.onNodeWithText("保存资产").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.assets.any {it.name=="港币账户$index"}}
                rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}
                assertEquals(8500L,vm.state.value.assets.first {it.name=="港币账户$index"}.baseAmount)
                rule.onNodeWithText("添加资产").performScrollTo().performClick()
                rule.onAllNodesWithText("理财资产").onLast().performClick()
                rule.onNodeWithText("直接填总价值").performScrollTo()
                snapshot("${style.name}-valuation-choices")
                rule.onNodeWithTag("editorClose").performClick()
                rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}
            }
        } catch(e:Throwable) {snapshot("failure");throw e}
        finally {
            rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)
            sortPrefs.edit().putString("sort",oldSort).commit()
            fxPrefs.edit().remove(cacheKey).commit()
        }
    }
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"asset-refinement-0.1.22").apply {mkdirs()}
        val image=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {image.recycle()}
    }
}
