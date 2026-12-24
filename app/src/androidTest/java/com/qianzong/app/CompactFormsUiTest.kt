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

class CompactFormsUiTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun ordinaryCategoriesAndAssetEditingStayCompactAcrossThemes() {
        val db="compact-forms-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {
            it.save(it.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false,refreshOnOpen=false))
            it.save(Asset(id="stock",name="510300",symbol="510300",category="A股",currency="CNY",quantity="10",unitPrice="2",amount=2000,rate=100000000,baseAmount=2000))
        }
        val vm=LedgerViewModel(rule.activity.application,db);val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEachIndexed {index,style->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onNodeWithTag("addEntry").performClick()
                rule.onNodeWithTag("amount").performTextInput("12.34")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                listOf(false,true).forEach {income->
                    rule.onNodeWithText(if(income) "收入" else "支出").performScrollTo().performClick()
                    val categories=(if(income) incomeCategories else expenseCategories).filterNot {it in listOf("理财买入","理财卖出","现金划转")}
                    categories.forEach {category->
                        rule.onNodeWithTag("categorySelector").performScrollTo().performClick()
                        rule.onAllNodesWithText(category,useUnmergedTree=true).onLast().performScrollTo().performClick()
                        rule.onNodeWithTag("amount").assertTextContains("12.34")
                        val amount=rule.onNodeWithTag("amount").getUnclippedBoundsInRoot()
                        val currency=rule.onNodeWithTag("entryCurrency").getUnclippedBoundsInRoot()
                        // Glass field semantics describe its padded text area; picker semantics include its surface.
                        assertTrue("Amount/currency must share a row: $style/$category ($amount, $currency)",
                            amount.right<=currency.left && maxOf(amount.top,currency.top)<minOf(amount.bottom,currency.bottom))
                        rule.onNodeWithTag("tradeDateValue",useUnmergedTree=true).assertExists()
                    }
                }
                rule.onNodeWithTag("amount").performScrollTo()
                rule.onAllNodesWithText("填写说明").assertCountEquals(0)
                snapshot("${style.name}-ordinary-entry")
                rule.onNodeWithTag("editorClose").performClick()
                rule.onNodeWithText("确认").performClick()
                waitClosed()
                rule.onDockTab(2).performClick()
                rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("holding-stock"))
                rule.onNodeWithTag("holding-stock").performClick()
                rule.onNodeWithTag("assetQuantity").performScrollTo().assertTextContains("10")
                val quantity=rule.onNodeWithTag("assetQuantity").getUnclippedBoundsInRoot()
                val price=rule.onNodeWithTag("assetPrice").getUnclippedBoundsInRoot()
                assertTrue(quantity.right<=price.left && maxOf(quantity.top,price.top)<minOf(quantity.bottom,price.bottom))
                rule.onNodeWithTag("assetPrice").performTextReplacement("2.${index+1}")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("saveAsset").performScrollTo()
                val save=rule.onNodeWithTag("saveAsset").getUnclippedBoundsInRoot()
                val delete=rule.onNodeWithTag("deleteAsset").getUnclippedBoundsInRoot()
                assertTrue(save.right<=delete.left && maxOf(save.top,delete.top)<minOf(save.bottom,delete.bottom))
                snapshot("${style.name}-asset-edit")
                rule.onNodeWithText("保存资产").performScrollTo().performClick()
                rule.waitUntil(5000) {vm.state.value.assets.single().unitPrice=="2.${index+1}"}
                waitClosed()
                rule.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
                rule.onNode(hasScrollToIndexAction()).performTouchInput {swipeDown()}
                rule.onDockTab(0).performClick()
            }
            assertTrue(vm.state.value.entries.isEmpty())
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun waitClosed() {rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}}
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"compact-forms-validation").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
