package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Exercises real controls in every theme; snapshots include dialog windows. */
class ThemeFlowTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun allThemesHaveWorkingFormsPickersAndDarkMode() {
        val name="theme-${System.nanoTime()}.db"
        LedgerStore(rule.activity,name).use {it.save(it.settings().copy(language="zh-CN"))}
        val vm=LedgerViewModel(rule.activity.application,name)
        val owner=ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEach {style->
                listOf("浅色","深色").forEachIndexed {index,appearance->
                    runBlocking {vm.settings(vm.state.value.settings.copy(style=style,appearance=appearance))}
                    rule.waitForIdle()
                    val prefix="${style.name}-${if(index==0) "light" else "dark"}"
                    screenshot("$prefix-ledger")
                    rule.onDockTab(1).performClick()
                    rule.onNodeWithText("收支走势").assertExists()
                    screenshot("$prefix-statistics")
                    rule.onDockTab(2).performClick()
                    rule.onNodeWithText("添加资产").performClick()
                    screenshot("$prefix-asset")
                    rule.onNodeWithContentDescription("关闭").performClick()
                    rule.onDockTab(0).performClick()
                    rule.onNodeWithTag("addEntry").performClick()
                    rule.onNodeWithTag("amount").performTextInput("12.30")
                    rule.onNode(hasText("记账币种",substring=true) and hasClickAction()).performClick()
                    rule.onNodeWithText("USD",useUnmergedTree=true).performClick()
                    rule.onNodeWithTag("exchangeRate").performTextInput("7.2")
                    // Move focus away from the keyboard before snapshotting / opening the calendar.
                    androidx.test.espresso.Espresso.closeSoftKeyboard()
                    screenshot("$prefix-entry")
                    rule.onNode(hasText("日期  ",substring=true)).performScrollTo().performClick()
                    rule.onNodeWithText("选择日期").assertExists()
                    screenshot("$prefix-calendar")
                    rule.onNodeWithText("确定").performClick()
                    rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
                    rule.waitUntil(5000) {vm.state.value.entries.size==1}
                    assertEquals("USD",vm.state.value.entries.single().currency)
                    assertEquals(8856L,vm.state.value.entries.single().baseAmount)
                    rule.onNodeWithText("吃饭").performScrollTo().performClick()
                    rule.onNodeWithTag("deleteEntry").performScrollTo().performClick()
                    rule.onNodeWithText("删除账单？").assertExists()
                    screenshot("$prefix-confirm")
                    if(index==1) {
                        val pixels=rule.onNodeWithTag("confirmationText").captureToImage().toPixelMap()
                        var bright=0
                        for(y in 0 until pixels.height step 3) for(x in 0 until pixels.width step 3) if(pixels[x,y].luminance()>.6f) bright++
                        assertTrue("$style dark dialog body has no readable light text",bright>20)
                    }
                    rule.onNodeWithText("确认").performClick()
                    rule.waitUntil(5000) {vm.state.value.entries.isEmpty()}
                    rule.onNodeWithContentDescription("设置").performClick()
                    screenshot("$prefix-settings")
                    rule.onNodeWithContentDescription("关闭").performClick()
                }
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }
    private fun screenshot(name:String) {
        rule.waitForIdle()
        // Compose idle does not include the platform Dialog window's entry animation.
        android.os.SystemClock.sleep(350)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"theme-validation").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().useBitmap {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
    }
    private inline fun Bitmap.useBitmap(block:(Bitmap)->Unit) {try {block(this)} finally {recycle()}}
}
