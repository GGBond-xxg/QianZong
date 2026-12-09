package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class InvestmentSettlementUiTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun materialActualPaymentAndProceeds()=verify(AppStyle.MATERIAL)
    @Test fun miuixActualPaymentAndProceeds()=verify(AppStyle.MIUIX)
    @Test fun glassActualPaymentAndProceeds()=verify(AppStyle.GLASS)

    private fun verify(style:AppStyle) {
        val app=rule.activity.application
        val db="settlement-ui-${System.nanoTime()}.db"
        LedgerStore(app,db).use {
            it.save(it.settings().copy(language="zh-CN",style=style,appearance="深色",dynamicColor=false,refreshOnOpen=false))
            it.save(Asset(id="cash",name="微信",kind=AssetKind.CASH,category="其他资产",amount=1513810,currency="CNY",rate=100000000,baseAmount=1513810))
            it.save(Asset(id="usd",name="美元账户",kind=AssetKind.CASH,category="其他资产",amount=500000,currency="USD",rate=700000000,baseAmount=3500000))
            it.save(Asset(id="usdt",name="USDT",symbol="USDT",category="虚拟货币",amount=200000,currency="USD",quantity="2000",unitPrice="1",rate=700000000,baseAmount=1400000))
        }
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=Quote("1","fixture")
            override suspend fun fx(from:String,to:String)=Quote(if(from=="USD") "7" else "0.14285714","fixture")
        }
        val vm=LedgerViewModel(app,db) {quotes};val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("addEntry").performClick()
            choose("categorySelector","理财买入")
            choose("tradeAssetSelector","USDT · USD")
            input("tradeQuantity","1000")
            val quantityBounds=rule.onNodeWithTag("tradeQuantity").getUnclippedBoundsInRoot()
            val priceBounds=rule.onNodeWithTag("tradePrice").getUnclippedBoundsInRoot()
            assertEquals("Quantity and price should share a row",quantityBounds.top.value,priceBounds.top.value,1f)
            chooseCash(vm,"cash")
            waitAmount("7000.00")
            rule.onNodeWithTag("tradeFx").assertDoesNotExist()
            rule.onNodeWithTag("exchangeRate").assertDoesNotExist()
            rule.onNodeWithText("收付币种").assertDoesNotExist()
            replace("tradeActualCash","7050.25")
            replace("tradePrice","1.01")
            waitAmount("7050.25")
            chooseCash(vm,"usd")
            waitAmount("1010.00")
            chooseCash(vm,"cash")
            waitAmount("7070.00")
            replace("tradeActualCash","7050.25")
            rule.onNodeWithTag("tradeActualCash").performScrollTo()
            val layouts=mutableListOf<TextLayoutResult>()
            rule.onNodeWithTag("tradeDateValue",useUnmergedTree=true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {it(layouts)}
            assertTrue("Date must stay on one readable line",layouts.isNotEmpty() && layouts.all {it.lineCount==1 && !it.isLineEllipsized(0) && it.getLineRight(0)<=it.layoutInput.constraints.maxWidth+1f})
            snapshot("${style.name}-actual-payment")
            input("entryNote","USDT 实际扣款")
            rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.entries.size==1}
            waitClosed()
            assertEquals(808785L,vm.state.value.assets.first {it.id=="cash"}.amount)
            assertEquals(705025L,vm.state.value.entries.single().amount)
            assertEquals(101000L,vm.state.value.entries.single().investmentAmount)
            rule.onNodeWithText("USDT 实际扣款").performClick()
            waitAmount("7050.25")
            replace("tradeActualCash","7040")
            rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.entries.single().amount==704000L}
            waitClosed()
            assertEquals("3000.00000000",vm.state.value.assets.first {it.id=="usdt"}.quantity)

            rule.onNodeWithTag("addEntry").performClick()
            rule.onNodeWithText("收入").performClick()
            choose("categorySelector","理财卖出")
            choose("tradeAssetSelector","USDT · USD")
            input("tradeQuantity","500")
            chooseCash(vm,"cash")
            waitAmount("3500.00")
            replace("tradeActualCash","3499.5")
            rule.onNodeWithTag("tradeActualCash").performScrollTo()
            snapshot("${style.name}-actual-proceeds")
            rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.entries.size==2}
            waitClosed()
            assertEquals(1159760L,vm.state.value.assets.first {it.id=="cash"}.amount)
            assertEquals("2500.00000000",vm.state.value.assets.first {it.id=="usdt"}.quantity)
            assertEquals(349950L,vm.state.value.entries.first {it.income}.amount)
        } finally {rule.runOnIdle {owner.clear()};app.deleteDatabase(db)}
    }
    private fun waitAmount(value:String) {
        rule.waitUntil(8000) {rule.onAllNodesWithTag("tradeActualCash").fetchSemanticsNodes().singleOrNull()?.config?.let {it[SemanticsProperties.EditableText].text}==value}
    }
    private fun input(tag:String,text:String) {
        rule.onNodeWithTag(tag).performScrollTo().performTextInput(text)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
    }
    private fun replace(tag:String,text:String) {
        rule.onNodeWithTag(tag).performScrollTo().performTextReplacement(text)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
    }
    private fun chooseCash(vm:LedgerViewModel,id:String) {
        val account=vm.state.value.assets.first {it.id==id}
        choose("cashAccountSelector","${account.name} · ${money(account.amount,account.currency)}")
    }
    private fun choose(tag:String,text:String) {
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        rule.onAllNodesWithText(text,useUnmergedTree=true).onLast().performScrollTo().performClick()
    }
    private fun waitClosed() {rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}}
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"trade-settlement-validation").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
