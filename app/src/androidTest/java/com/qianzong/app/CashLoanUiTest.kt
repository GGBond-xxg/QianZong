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

class CashLoanUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun cashEntriesAndLoanLifecycleWorkAcrossThemes() {
        val db="cash-loan-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {store ->
            store.save(store.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false))
            listOf("VXUS","SGOV","SCHD","QQQI").forEachIndexed {i,symbol ->store.save(Asset(id=symbol,name=symbol,symbol=symbol,category="美股",amount=245681,currency="USD",rate=666830000,baseAmount=1638275,quantity="50.5952",unitPrice="48.56",time=i.toLong()))}
        }
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("tab2").performClick()
            rule.onNodeWithText("添加资产").performClick()
            rule.onNodeWithText("现金资产").performClick()
            rule.onNodeWithTag("assetName").performTextInput("银行卡")
            rule.onNodeWithTag("assetAmount").performTextInput("100")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithText("保存资产").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.assets.any {it.kind==AssetKind.CASH}}
            val cashId=vm.state.value.assets.first {it.kind==AssetKind.CASH}.id
            AppStyle.entries.forEach {style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onNodeWithText("添加资产").performScrollTo()
                snapshot("${style.name}-assets")
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("holding-VXUS"))
                snapshot("${style.name}-holdings")
                rule.onNode(hasScrollToIndexAction()).performTouchInput {swipeDown()}
                rule.onNodeWithTag("tab0").assertIsDisplayed().performClick()
                rule.onNodeWithContentDescription("记一笔").performClick()
                rule.onNodeWithTag("cashAccountSelector").performScrollTo().performClick()
                rule.onNodeWithText("银行卡 · CNY ${decimal(vm.state.value.assets.first {it.id==cashId}.amount,2)}",useUnmergedTree=true).performClick()
                rule.onNodeWithTag("amount").performScrollTo().performTextInput("10")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                snapshot("${style.name}-entry")
                val count=vm.state.value.entries.size
                rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.entries.size==count+1}
                assertEquals(10000L-(count+1)*1000L,vm.state.value.assets.first {it.id==cashId}.amount)
                rule.onNodeWithContentDescription("设置").performClick()
                snapshot("${style.name}-settings")
                rule.onNodeWithContentDescription("关闭").performClick()
                rule.onNodeWithTag("tab1").performClick()
                rule.onNodeWithText("收入").performScrollTo().performClick()
                rule.onNodeWithText("支出").performClick()
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("100.0%"))
                snapshot("${style.name}-statistics")
                rule.onNode(hasScrollToIndexAction()).performTouchInput {swipeDown()}
                rule.onNodeWithTag("tab2").assertIsDisplayed().performClick()
            }
            runBlocking {vm.settings(vm.state.value.settings.copy(style=AppStyle.MATERIAL))}
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("addLoan"))
            rule.onNodeWithTag("addLoan").performClick()
            rule.onNodeWithTag("loanName").performTextInput("周转借款")
            rule.onNodeWithTag("loanAmount").performTextInput("1000")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("saveLoan").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loans.size==1}
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("周转借款"))
            rule.onNodeWithText("周转借款").performClick()
            rule.onNodeWithTag("appendLoan").performScrollTo().performClick()
            rule.onNodeWithTag("loanActionAmount").performTextInput("200")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("saveLoanAction").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loanEvents.size==2}
            rule.onNodeWithTag("repayLoan").performScrollTo().performClick()
            rule.onNodeWithTag("loanActionAmount").performTextInput("300")
            rule.onNodeWithTag("loanInterestSwitch").performClick()
            rule.onNodeWithTag("loanInterest").performTextInput("10")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            snapshot("MATERIAL-repayment")
            rule.onNodeWithTag("saveLoanAction").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loanEvents.size==3}
            assertEquals(90000L,loanOutstanding(vm.state.value.loanEvents))
            snapshot("MATERIAL-loan-detail")
            rule.onNodeWithTag("settleLoan").performScrollTo().performClick()
            rule.onNodeWithTag("loanInterestSwitch").performClick()
            rule.onNodeWithTag("loanInterest").performTextInput("20")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("saveLoanAction").performScrollTo().performClick()
            rule.onNodeWithText("确认",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {loanOutstanding(vm.state.value.loanEvents)==0L}
            assertEquals(3000L,vm.state.value.loanEvents.sumOf {it.interest})
            rule.onNodeWithText("已结清").assertExists()
            assertEquals(7000L,vm.state.value.assets.first {it.id==cashId}.amount)
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun snapshot(name:String) {
        rule.waitForIdle();android.os.SystemClock.sleep(350)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"cash-loan-validation").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {bitmap.recycle()}
    }
}
