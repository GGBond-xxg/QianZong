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

class CashTransferUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun createBothTransferAccountsInEveryThemeWithoutEarlyPersistence() {
        val db="transfer-new-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(language="zh-CN",base="CNY",appearance="深色",dynamicColor=false,refreshOnOpen=false))}
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=Quote("0.85","fixture")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=error("No stock request")
        }
        val vm=LedgerViewModel(rule.activity.application,db) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEachIndexed {index,style->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onNodeWithTag("addEntry").performClick()
                choose("categorySelector","现金划转")
                choose("transferSource","新增现金账户")
                rule.onNodeWithTag("transferNewName").performTextInput("取消的账户")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithText("取消",useUnmergedTree=true).performClick()
                assertEquals(index*2,vm.state.value.assets.size)
                newAccount("transferSource","中银香港$index","26730.83")
                newAccount("transferTarget","汇丰香港$index","1047.17")
                assertEquals(index*2,vm.state.value.assets.size)
                rule.onNodeWithTag("transferSource").assertTextContains("26730.83 HKD")
                rule.onNodeWithTag("transferTarget").assertTextContains("1047.17 HKD")
                rule.onNodeWithTag("transferSource").performScrollTo().performClick()
                snapshot("${style.name}-source-options")
                rule.onNodeWithText("26730.83 HKD 中银香港$index",useUnmergedTree=true).performClick()
                rule.onNodeWithTag("transferTarget").performScrollTo().performClick()
                snapshot("${style.name}-target-options")
                rule.onNodeWithText("1047.17 HKD 汇丰香港$index",useUnmergedTree=true).performClick()
                rule.onNodeWithTag("amount").performScrollTo().performTextInput("100")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                snapshot("${style.name}-new-accounts")
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.entries.size==1}
                waitClosed()
                assertEquals(2663083L,vm.state.value.assets.first {it.name=="中银香港$index"}.amount)
                assertEquals(114717L,vm.state.value.assets.first {it.name=="汇丰香港$index"}.amount)
                runBlocking {vm.delete(vm.state.value.entries.single())}
            }
        } catch(e:Throwable) {snapshot("new-failure");throw e}
        finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun newAccount(tag:String,name:String,balance:String) {
        choose(tag,"新增现金账户")
        rule.onNodeWithTag("transferNewName").performTextInput(name)
        rule.onNodeWithTag("transferNewCurrency").performClick()
        rule.onAllNodesWithText("HKD",useUnmergedTree=true).onLast().performScrollTo().performClick()
        rule.onNodeWithTag("transferNewBalance").performTextReplacement(balance)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        rule.onNodeWithTag("confirmTransferAccount").performClick()
    }
    @Test fun transferAndCategoryManagementWorkInAllThemes() {
        val db="transfer-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {
            it.save(it.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false,refreshOnOpen=false))
            it.save(Asset(id="a",name="银行卡",category="其他资产",amount=10000,currency="CNY",rate=100000000,baseAmount=10000,kind=AssetKind.CASH))
            it.save(Asset(id="b",name="港币账户",category="其他资产",amount=0,currency="HKD",rate=85000000,baseAmount=0,kind=AssetKind.CASH))
        }
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=Quote("1.2","fixture")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=error("No stock request")
        }
        val vm=LedgerViewModel(rule.activity.application,db) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEachIndexed {index,style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onNodeWithTag("addEntry").performClick()
                choose("categorySelector","现金划转")
                choose("transferSource","100.00 CNY 银行卡")
                choose("transferTarget","0.00 HKD 港币账户")
                rule.onNodeWithTag("amount").performScrollTo().performTextInput("10")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                snapshot("${style.name}-transfer")
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.entries.size==1}
                waitClosed()
                val saved=vm.state.value.entries.single()
                assertTrue(saved.isTransfer);assertEquals(1200L,saved.transferAmount)
                assertEquals(Totals(0,0),totals(vm.state.value.entries))
                rule.onNodeWithText("现金划转").performClick()
                rule.onNodeWithTag("amount").performScrollTo().performTextReplacement("20")
                rule.onNodeWithTag("transferReceived").performScrollTo().performTextReplacement("23.50")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.entries.single().amount==2000L}
                waitClosed()
                assertEquals(2350L,vm.state.value.assets.first {it.id=="b"}.amount)
                snapshot("${style.name}-ledger")
                runBlocking {vm.delete(vm.state.value.entries.single())}
                rule.onNodeWithTag("addEntry").performClick()
                rule.onNodeWithTag("categorySelector").performClick()
                rule.onNodeWithTag("addCategory").performScrollTo().performClick()
                rule.onNodeWithTag("renameCategory-吃饭").performScrollTo().performClick()
                rule.onNodeWithTag("categoryName").performTextReplacement("餐饮$index")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("saveCategory").performClick()
                rule.waitUntil(5000) {vm.state.value.categories.any {it.id=="吃饭" && it.name=="餐饮$index"}}
                val removed=listOf("购物","交通","洗车")[index]
                rule.onNodeWithTag("deleteCategory-$removed").performScrollTo().performClick()
                rule.onNodeWithText("确认",useUnmergedTree=true).performClick()
                rule.waitUntil(5000) {vm.state.value.categories.any {it.id==removed && it.deleted}}
                snapshot("${style.name}-categories")
                rule.onNodeWithText("关闭",useUnmergedTree=true).performClick()
                rule.onNodeWithTag("categorySelector").assertTextContains("餐饮$index",substring=true)
                rule.onNodeWithTag("editorClose").performClick()
                waitClosed()
            }
        } catch(e:Throwable) {snapshot("failure");throw e}
        finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun choose(tag:String,label:String) {
        rule.onNodeWithTag(tag).performScrollTo().performClick()
        rule.onAllNodesWithText(label,useUnmergedTree=true).onLast().performScrollTo().performClick()
    }
    private fun waitClosed() {rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}}
    private fun snapshot(name:String) {
        rule.waitForIdle()
        android.os.SystemClock.sleep(300) // Let the platform dialog window finish its dismissal animation.
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"transfer-0.1.25").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {bitmap.recycle()}
    }
}
