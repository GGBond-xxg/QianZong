package com.qianzong.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NestedPageNavigationTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun materialNestedPages()=verify(AppStyle.MATERIAL)
    @Test fun miuixNestedPages()=verify(AppStyle.MIUIX)
    @Test fun glassNestedPages()=verify(AppStyle.GLASS)

    private fun verify(style:AppStyle) {
        val db="nested-pages-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(style=style,language="zh-CN",dynamicColor=false))}
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        val dispatcher=rule.activity.onBackPressedDispatcher
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            runBlocking {vm.createLoan(Loan(name="导航验证借款",currency="CNY"),100000)}
            rule.onDockTab(2).performClick()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("导航验证借款"))
            rule.onNodeWithText("导航验证借款").performClick()
            listOf("repayLoan","appendLoan","settleLoan").forEach {action->
                rule.onNodeWithTag(action).performScrollTo().performClick()
                // Covered details cannot be activated or receive a second back event.
                rule.onNodeWithTag("repayLoan").assertDoesNotExist()
                rule.runOnIdle {dispatcher.dispatchOnBackStarted(BackEventCompat(0f,300f,0f,BackEventCompat.EDGE_LEFT))}
                rule.runOnIdle {dispatcher.dispatchOnBackProgressed(BackEventCompat(180f,300f,.6f,BackEventCompat.EDGE_LEFT))}
                rule.runOnIdle {dispatcher.dispatchOnBackCancelled()}
                rule.onNodeWithTag("saveLoanAction").assertExists()
                rule.mainClock.autoAdvance=false
                if(action=="appendLoan") rule.runOnIdle {dispatcher.onBackPressed()}
                else rule.onNodeWithTag("editorClose").performClick()
                rule.mainClock.advanceTimeBy(320)
                // At the first revealed frame the parent must already be fully open.
                // Recreating it would expose Assets and restart its entry animation.
                assertEquals(1f,rule.onNodeWithTag("editorPage").fetchSemanticsNode().config[PageOpeningKey],0f)
                rule.onNodeWithTag("editorTitle").assertTextContains("导航验证借款")
                rule.onNodeWithTag("repayLoan").assertExists()
                rule.mainClock.autoAdvance=true
            }
            rule.onNodeWithTag("repayLoan").performScrollTo().performClick()
            rule.onNodeWithTag("loanActionAmount").performTextInput("10")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("editorClose").performClick()
            rule.onNodeWithText("取消").performClick()
            rule.onNodeWithTag("loanActionAmount").assertTextContains("10")
            rule.onNodeWithTag("saveLoanAction").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.loanEvents.size==2}
            rule.waitUntil(5000) {rule.onAllNodesWithTag("saveLoanAction").fetchSemanticsNodes().isEmpty()}
            rule.onNodeWithTag("repayLoan").assertExists()
            assertEquals(99000L,loanOutstanding(vm.state.value.loanEvents))
            rule.onNodeWithTag("editorClose").performClick()
            rule.waitUntil(5000) {rule.onAllNodesWithTag("editorPage").fetchSemanticsNodes().isEmpty()}
            rule.onNodeWithText("导航验证借款").assertExists()
            rule.onNode(hasScrollToIndexAction()).performTouchInput {swipeDown()}

            rule.onNodeWithContentDescription("设置").performClick()
            rule.onNodeWithTag("openAbout").performScrollTo().performClick()
            rule.onNodeWithTag("editorScroll").assertDoesNotExist()
            rule.runOnIdle {dispatcher.onBackPressed()}
            rule.waitUntil(5000) {rule.onAllNodesWithTag("aboutBack").fetchSemanticsNodes().isEmpty()}
            rule.onNodeWithTag("editorScroll").performTouchInput {swipeDown()}
            rule.onNodeWithTag("editorClose").assertExists().performClick()
            rule.waitUntil(5000) {rule.onAllNodesWithTag("editorPage").fetchSemanticsNodes().isEmpty()}
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("导航验证借款"))
            rule.onNodeWithText("导航验证借款").assertExists()
        } finally {
            rule.mainClock.autoAdvance=true
            rule.runOnIdle {owner.clear()}
            rule.activity.deleteDatabase(db)
        }
    }
}
