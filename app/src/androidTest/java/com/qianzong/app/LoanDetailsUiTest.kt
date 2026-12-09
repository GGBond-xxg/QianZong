package com.qianzong.app

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class LoanDetailsUiTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun materialLoanEvidenceAndAccounts()=verify(AppStyle.MATERIAL)
    @Test fun miuixLoanEvidenceAndAccounts()=verify(AppStyle.MIUIX)
    @Test fun glassLoanEvidenceAndAccounts()=verify(AppStyle.GLASS)

    private fun verify(style:AppStyle) {
        val app=rule.activity.application
        val db="loan-evidence-ui-${System.nanoTime()}.db"
        LedgerStore(app,db).use {
            it.save(it.settings().copy(language="zh-CN",style=style,appearance="深色",dynamicColor=false,refreshOnOpen=false))
            it.save(Asset(id="cash",name="验证银行卡",kind=AssetKind.CASH,category="其他资产",amount=100000,currency="CNY",rate=100000000,baseAmount=100000))
        }
        val source=File(app.cacheDir,"updates/loan-ui-${System.nanoTime()}.png").apply {parentFile!!.mkdirs()}
        Bitmap.createBitmap(120,180,Bitmap.Config.ARGB_8888).let {bitmap->
            bitmap.eraseColor(android.graphics.Color.CYAN)
            source.outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
        val uri=FileProvider.getUriForFile(app,"${app.packageName}.updates",source)
        val registry=object:ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:ActivityResultContract<I,O>,input:I,options:ActivityOptionsCompat?) {
                assertEquals("image/*",input)
                dispatchResult(requestCode,Activity.RESULT_OK,Intent().setData(uri))
            }
        }
        val registryOwner=object:ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        val vm=LedgerViewModel(app,db);val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {QianZongApp(vm)}}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onDockTab(2).performClick()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("addLoan"))
            rule.onNodeWithTag("addLoan").performClick()
            rule.onNodeWithText("借出").performClick()
            input("loanName","凭证借贷")
            input("loanAmount","100")
            input("loanNote","首次借出：转账截图")
            selectCash(vm)
            attach()
            snapshot("${style.name}-create")
            rule.onNodeWithTag("saveLoan").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loans.size==1}
            rule.waitUntil(5000) {rule.onAllNodesWithTag("editorPage").fetchSemanticsNodes().isEmpty()}
            assertEquals(90000L,vm.state.value.assets.single().amount)
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("凭证借贷"))
            rule.onNodeWithText("凭证借贷").performClick()
            rule.onNodeWithTag("appendLoan").performScrollTo().performClick()
            input("loanActionAmount","20")
            input("loanNote","追加：补充转账说明")
            selectCash(vm);attach()
            snapshot("${style.name}-append")
            rule.onNodeWithTag("saveLoanAction").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loanEvents.size==2}
            rule.waitUntil(5000) {rule.onAllNodesWithTag("saveLoanAction").fetchSemanticsNodes().isEmpty()}
            assertEquals(88000L,vm.state.value.assets.single().amount)
            rule.onNodeWithTag("repayLoan").performScrollTo().performClick()
            input("loanActionAmount","30")
            rule.onNodeWithTag("loanInterestSwitch").performScrollTo().performClick()
            input("loanInterest","1")
            input("loanNote","对方还款，含利息")
            selectCash(vm);attach()
            rule.onNodeWithTag("loanBalanceAfter").performScrollTo().assertTextContains("911.00",substring=true)
            snapshot("${style.name}-repay")
            rule.onNodeWithTag("saveLoanAction").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loanEvents.size==3}
            rule.waitUntil(5000) {rule.onAllNodesWithTag("saveLoanAction").fetchSemanticsNodes().isEmpty()}
            assertEquals(91100L,vm.state.value.assets.single().amount)
            assertEquals(9000L,loanOutstanding(vm.state.value.loanEvents))
            assertEquals(3,vm.state.value.loanEvents.map {it.photo}.distinct().size)
            vm.state.value.loanEvents.forEach {event->
                assertTrue(event.note.isNotBlank());assertEquals("cash",event.cashAccountId)
                assertTrue(File(app.filesDir,"receipts/${event.photo}").exists())
                rule.onNodeWithTag("loanEventNote-${event.id}").performScrollTo().assertTextContains(event.note)
            }
            snapshot("${style.name}-history")
            rule.onAllNodesWithTag("loanReceipt").onFirst().performScrollTo().performClick()
            rule.onNodeWithTag("closeLoanReceipt").performClick()
        } finally {
            runBlocking {vm.state.value.loans.forEach {vm.deleteLoan(it.id)}}
            rule.runOnIdle {owner.clear()};app.deleteDatabase(db);source.delete()
        }
    }
    private fun input(tag:String,text:String) {
        rule.onNodeWithTag(tag).performScrollTo().performTextInput(text)
        androidx.test.espresso.Espresso.closeSoftKeyboard()
    }
    private fun selectCash(vm:LedgerViewModel) {
        rule.onNodeWithTag("loanCashAccount").performScrollTo().performClick()
        val account=vm.state.value.assets.single()
        rule.onNodeWithText("${account.name} · ${money(account.amount,account.currency)}",useUnmergedTree=true).performClick()
    }
    private fun attach() {
        rule.onNodeWithTag("loanAddReceipt").performScrollTo().performClick()
        rule.waitUntil(5000) {rule.onAllNodesWithTag("loanReceipt").fetchSemanticsNodes().isNotEmpty()}
    }
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"loan-details-validation").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
