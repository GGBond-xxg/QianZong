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

class EditorRefinementUiTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun foreignEntrySummaryAndSideBySideActionsWorkAcrossThemes() {
        val db="editor-refinement-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false,refreshOnOpen=false))}
        val vm=LedgerViewModel(rule.activity.application,db);val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEach {style->
                runBlocking {
                    vm.settings(vm.state.value.settings.copy(style=style))
                    vm.save(Entry(income=false,amount=1250,currency="USD",rate=720000000,baseAmount=9000,category="吃饭",time=System.currentTimeMillis()))
                }
                rule.onNodeWithText("吃饭").performScrollTo().performClick()
                rule.onNodeWithTag("formValueSummary").assertExists()
                rule.onNodeWithText("折合 CNY 90.00",useUnmergedTree=true).assertExists()
                rule.onAllNodesWithText("填写说明").assertCountEquals(0)
                rule.onNodeWithTag("amount").performTextReplacement("13")
                androidx.test.espresso.Espresso.closeSoftKeyboard()
                rule.onNodeWithTag("saveEntry").performScrollTo()
                val save=rule.onNodeWithTag("saveEntry").getUnclippedBoundsInRoot()
                val delete=rule.onNodeWithTag("deleteEntry").getUnclippedBoundsInRoot()
                assertTrue(save.right<=delete.left && maxOf(save.top,delete.top)<minOf(save.bottom,delete.bottom))
                snapshot(style.name)
                rule.onNodeWithTag("saveEntry").performClick()
                rule.waitUntil(5000) {vm.state.value.entries.single().baseAmount==9360L}
                waitClosed()
                rule.onNodeWithText("吃饭").performScrollTo().performClick()
                rule.onNodeWithTag("deleteEntry").performScrollTo().performClick()
                rule.onNodeWithText("删除账单？").assertExists()
                rule.onNodeWithText("确认").performClick()
                rule.waitUntil(5000) {vm.state.value.entries.isEmpty()}
                waitClosed()
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun waitClosed() {rule.waitUntil(5000) {rule.onAllNodesWithTag("editorScroll").fetchSemanticsNodes().isEmpty()}}
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"editor-refinement-validation").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
