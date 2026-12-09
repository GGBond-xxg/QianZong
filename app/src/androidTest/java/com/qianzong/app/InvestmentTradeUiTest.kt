package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class InvestmentTradeUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun newInvestmentsQuotesAndNewCashSaleWorkAcrossThemes() {
        val db="investment-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {
            it.save(it.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false,refreshOnOpen=false))
            it.save(Asset(id="gold",name="支付宝进阶黄金",category="其他资产",currency="CNY",amount=3774832,rate=100000000,baseAmount=3774832))
            it.save(Asset(id="cash",name="银行卡",category="其他资产",currency="CNY",amount=100000,rate=100000000,baseAmount=100000,kind=AssetKind.CASH))
        }
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=Quote("10","fixture","NASDAQ")
            override suspend fun fx(from:String,to:String)=Quote("7","fixture")
        }
        val vm=LedgerViewModel(rule.activity.application,db) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEachIndexed {index,style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onDockTab(2).performClick()
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("holding-gold"))
                rule.onNodeWithText("资产 / 数量").assertDoesNotExist()
                rule.onNodeWithText("数量 —").assertDoesNotExist()
                val row=rule.onNodeWithTag("holding-gold").getUnclippedBoundsInRoot()
                assertTrue("Manual holding should fit in one row",(row.bottom-row.top).value<70)
                snapshot("${style.name}-holdings")
                // Return to the top to show the dock if scrolling hid it.
                rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
                rule.onNode(hasScrollToIndexAction()).performTouchInput {swipeDown()}
                rule.onDockTab(0).assertIsDisplayed().performClick()
                rule.onNodeWithTag("addEntry").assertIsDisplayed().performClick()
                choose("categorySelector","理财买入")
                choose("tradeAssetSelector","新增理财资产")
                val symbol="TEST${index}"
                rule.onNodeWithTag("tradeSymbol").performScrollTo().performTextInput(symbol)
                rule.onNodeWithTag("tradeQuantity").performScrollTo().performTextInput("2")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("tradeFetchPrice").performScrollTo().performClick()
                rule.waitUntil(5000) {rule.onNodeWithTag("tradePrice").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text=="10"}
                rule.onNodeWithTag("tradePrice").performScrollTo().performTextReplacement("10.25")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                snapshot("${style.name}-buy")
                val cash=vm.state.value.assets.first {it.id=="cash"}
                choose("cashAccountSelector","银行卡 · ${money(cash.amount,cash.currency)}")
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.assets.any {it.symbol==symbol}}
                rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}
                val asset=vm.state.value.assets.first {it.symbol==symbol}
                assertEquals("2.00000000",asset.quantity)
                assertEquals(cash.amount-14350,vm.state.value.assets.first {it.id=="cash"}.amount)
                assertEquals("10.25",vm.state.value.entries.first {it.investmentId==asset.id}.investmentPrice)
                rule.onNodeWithTag("addEntry").performClick()
                rule.onNodeWithText("收入").performClick()
                choose("categorySelector","理财卖出")
                choose("tradeAssetSelector","$symbol · USD")
                rule.onNodeWithTag("tradeQuantity").performScrollTo().performTextInput("0.5")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("tradeFetchPrice").performScrollTo().performClick()
                rule.waitUntil(5000) {rule.onNodeWithTag("tradePrice").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text=="10"}
                rule.onNodeWithTag("tradePrice").performScrollTo().performTextReplacement("11.5")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                choose("cashAccountSelector","新增现金账户")
                rule.onNodeWithTag("tradeCashName").performScrollTo().performTextInput("卖出账户$index")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                snapshot("${style.name}-sale-account")
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.assets.any {it.name=="卖出账户$index"}}
                rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}
                assertEquals(575L,vm.state.value.assets.first {it.name=="卖出账户$index"}.amount)
                assertEquals("1.50000000",vm.state.value.assets.first {it.id==asset.id}.quantity)
                rule.onNodeWithTag("addEntry").performClick()
                choose("categorySelector","理财买入")
                choose("tradeAssetSelector","支付宝进阶黄金 · CNY")
                rule.onNodeWithTag("tradeQuantity").performScrollTo().performTextInput("1")
                rule.onNodeWithTag("tradePrice").performScrollTo().performTextInput("2.5")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.assets.first {it.id=="gold"}.amount==3774832L+(index+1)*250}
                rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}
            }
        } catch(e:Throwable) {snapshot("failure");throw e}
        finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun choose(tag:String,text:String) {
        rule.waitUntil(5000) {rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()}
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        // The ledger behind the editor can contain the same category label; the menu is the last window.
        rule.onAllNodesWithText(text,useUnmergedTree=true).onLast().performScrollTo().performClick()
    }
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"investment-0.1.21").apply {mkdirs()}
        val image=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {image.recycle()}
    }
}
