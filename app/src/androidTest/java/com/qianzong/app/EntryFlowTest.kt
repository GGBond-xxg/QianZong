package com.qianzong.app
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class EntryFlowTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun addEditAndDeleteExpenseThroughUi() {
        val name="ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,name).use {it.save(it.settings().copy(language="zh-CN"))}
        val vm=LedgerViewModel(rule.activity.application,name)
        val owner=ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("addEntry").performClick()
            rule.onNodeWithTag("amount").performTextInput("35.50")
            rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.entries.size==1}
            assertEquals(3550L,vm.state.value.entries.single().baseAmount)
            rule.onNodeWithText("吃饭").performScrollTo().performClick()
            rule.onNodeWithTag("amount").performTextReplacement("36.80")
            rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.entries.single().amount==3680L}
            rule.onNodeWithText("吃饭").performScrollTo().performClick()
            rule.onNodeWithTag("deleteEntry").performScrollTo().performClick()
            rule.onNodeWithText("确认").performClick()
            rule.waitUntil(5000) {vm.state.value.entries.isEmpty()}
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }
}
