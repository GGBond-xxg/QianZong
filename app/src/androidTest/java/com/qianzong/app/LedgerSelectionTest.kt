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

class LedgerSelectionTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    private fun entry(id:String,amount:Long=100,photo:String="")=Entry(
        id=id,income=false,amount=amount,currency="CNY",rate=100000000,
        baseAmount=amount,category="吃饭",time=System.currentTimeMillis(),note=id,photo=photo)

    @Test fun allThemesSupportCancelMultiSelectDeleteAndNormalEditing() {
        val db="selection-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false))}
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            AppStyle.entries.forEach {style ->
                runBlocking {
                    vm.settings(vm.state.value.settings.copy(style=style))
                    vm.save(entry("选择甲",100));vm.save(entry("选择乙",200));vm.save(entry("保留丙",300))
                }
                rule.onNodeWithText("选择甲").performTouchInput {longClick()}
                rule.onNodeWithText("已选 1 笔").assertIsDisplayed()
                rule.onNodeWithTag("editSelected").assertIsEnabled()
                rule.onNodeWithContentDescription("全选").performClick()
                rule.onNodeWithText("已选 3 笔").assertIsDisplayed()
                rule.onNodeWithTag("editSelected").assertIsNotEnabled()
                rule.onNodeWithContentDescription("取消全选").performClick()
                rule.onNodeWithText("已选 0 笔").assertIsDisplayed()
                rule.onNodeWithTag("deleteSelected").assertIsNotEnabled()
                rule.onNodeWithTag("editSelected").assertIsNotEnabled()
                rule.onNodeWithText("选择甲").performClick()
                rule.onNodeWithText("已选 1 笔").assertIsDisplayed()
                rule.onNodeWithTag("deleteSelected").assertIsDisplayed().performClick()
                rule.onNodeWithText("删除所选 1 笔账单？",useUnmergedTree=true).assertIsDisplayed()
                rule.onNodeWithText("取消",useUnmergedTree=true).performClick()
                assertEquals(3,vm.state.value.entries.size)
                rule.onNodeWithText("选择乙").performClick()
                rule.onNodeWithText("已选 2 笔").assertIsDisplayed()
                rule.onNodeWithTag("editSelected").assertIsNotEnabled()
                val toolbar=rule.onNodeWithTag("selectionToolbar").getUnclippedBoundsInRoot()
                val actions=listOf("selectAll","editSelected","deleteSelected","exitSelection").map {
                    rule.onNodeWithTag(it).assertIsDisplayed().getUnclippedBoundsInRoot()
                }
                actions.forEach {assertTrue(it.top>=toolbar.top && it.bottom<=toolbar.bottom)}
                actions.zipWithNext().forEach {(left,right)->assertTrue(left.right<=right.left)}
                snapshot(style.name)
                rule.onNodeWithText("选择乙").performClick()
                rule.onNodeWithText("已选 1 笔").assertIsDisplayed()
                rule.onNodeWithContentDescription("取消选择").performClick()
                rule.onNodeWithTag("deleteSelected").assertDoesNotExist()
                rule.onNodeWithText("选择甲").performTouchInput {longClick()}
                androidx.test.espresso.Espresso.pressBack()
                rule.onNodeWithTag("deleteSelected").assertDoesNotExist()
                rule.onNodeWithText("选择甲").performClick()
                rule.onNodeWithText("编辑账单").assertIsDisplayed()
                rule.onNodeWithContentDescription("关闭").performClick()
                rule.onNodeWithText("选择甲").performTouchInput {longClick()}
                rule.onNodeWithText("选择乙").performClick()
                rule.onNodeWithTag("deleteSelected").performClick()
                rule.onNodeWithText("删除所选 2 笔账单？",useUnmergedTree=true).assertIsDisplayed()
                rule.onNodeWithText("确认",useUnmergedTree=true).performClick()
                rule.waitUntil(5000) {vm.state.value.entries.size==1}
                assertEquals("保留丙",vm.state.value.entries.single().id)
                assertEquals(300L,totals(vm.state.value.entries).expense)
                rule.onNodeWithTag("deleteSelected").assertDoesNotExist()
                LedgerStore(rule.activity,db).use {assertEquals(listOf("保留丙"),it.entries().map {e->e.id})}
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }

    @Test fun batchDeletionRetainsOtherEntriesAndSharedReceipts() {
        val db="selection-data-${System.nanoTime()}.db"
        val photos=File(rule.activity.filesDir,"receipts").apply {mkdirs()}
        val unique=File(photos,"test-unique-${System.nanoTime()}.png").apply {writeText("fixture")}
        val shared=File(photos,"test-shared-${System.nanoTime()}.png").apply {writeText("fixture")}
        LedgerStore(rule.activity,db).use {
            it.save(entry("delete-one",100,unique.name));it.save(entry("delete-two",200,shared.name));it.save(entry("keep",300,shared.name))
        }
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.waitUntil(5000) {!vm.state.value.loading}
            runBlocking {vm.deleteEntries(setOf("delete-one","delete-two","missing"))}
            assertEquals(listOf("keep"),vm.state.value.entries.map {it.id})
            assertFalse(unique.exists());assertTrue(shared.exists())
            runBlocking {vm.deleteEntries(emptySet());vm.delete(vm.state.value.entries.single())}
            assertTrue(vm.state.value.entries.isEmpty());assertFalse(shared.exists())
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db);unique.delete();shared.delete()}
    }

    @Test fun failedBatchRollsBackAndKeepsSelectionForRetry() {
        val db="selection-failure-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {
            it.save(it.settings().copy(language="zh-CN"))
            it.save(entry("选择甲"));it.save(entry("选择乙"))
            it.writableDatabase.execSQL("CREATE TRIGGER reject_delete BEFORE DELETE ON entries WHEN OLD.id='选择乙' BEGIN SELECT RAISE(ABORT,'error_save_retry'); END")
        }
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithText("选择甲").performTouchInput {longClick()}
            rule.onNodeWithText("选择乙").performClick()
            rule.onNodeWithTag("deleteSelected").performClick()
            rule.onNodeWithText("确认",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {
                !rule.onNodeWithTag("deleteSelected").fetchSemanticsNode().config.contains(androidx.compose.ui.semantics.SemanticsProperties.Disabled)
            }
            rule.onNodeWithText("已选 2 笔").assertExists()
            rule.onNodeWithTag("deleteSelected").assertIsEnabled()
            LedgerStore(rule.activity,db).use {
                assertEquals(2,it.entries().size)
                it.writableDatabase.execSQL("DROP TRIGGER reject_delete")
            }
            rule.onNodeWithTag("deleteSelected").performClick()
            rule.onNodeWithText("确认",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.entries.isEmpty()}
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }

    private fun snapshot(name:String) {
        rule.waitForIdle()
        // Native Dialog window exit animations are outside Compose's test clock.
        android.os.SystemClock.sleep(600)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"selection-0.1.19").apply {mkdirs()}
        val image=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {image.recycle()}
    }
}
