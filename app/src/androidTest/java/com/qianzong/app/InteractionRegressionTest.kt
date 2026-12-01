package com.qianzong.app

import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class InteractionRegressionTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    private fun value(tag:String)=rule.onNodeWithTag(tag,useUnmergedTree=true).fetchSemanticsNode().config[MotionProgressKey]

    @Test fun quickPressHasLargerRoundedFeedbackAnd280msRelease() {
        var style by mutableStateOf(AppStyle.MATERIAL)
        rule.setContent {QianZongTheme(Settings(style=style)) {Box(Modifier.fillMaxSize()) {
            AppBottomDock(0,{},{},Settings(style=style),rememberLayerBackdrop(),false,Modifier.align(Alignment.BottomCenter),false)
        }}}
        // This is the app-owned Glass press animation. MIUIX owns its native gestures;
        // Material's split-half feedback is covered by BottomDockTest.
        listOf(AppStyle.GLASS).forEach {theme->
            rule.runOnIdle {style=theme}
            val selected=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot()
            val feedback=rule.onNodeWithTag("dockPress0",useUnmergedTree=true).getUnclippedBoundsInRoot()
            rule.onNodeWithTag("dockPress0",useUnmergedTree=true).assertHeightIsEqualTo(44.dp)
            assertEquals(2f,selected.left.value-feedback.left.value,.4f)
            assertEquals(2f,selected.top.value-feedback.top.value,.4f)
            rule.mainClock.autoAdvance=false
            rule.onDockTab(0).performTouchInput {down(center)}
            rule.mainClock.advanceTimeBy(32)
            rule.onDockTab(0).performTouchInput {up()}
            rule.mainClock.advanceTimeBy(48)
            assertTrue("$theme quick press disappeared",value("dockPress0")>.4f)
            rule.mainClock.advanceTimeBy(100)
            assertTrue("$theme did not fade smoothly",value("dockPress0") in .05f.. .8f)
            rule.mainClock.advanceTimeBy(200)
            assertEquals(0f,value("dockPress0"),.01f)
            rule.mainClock.autoAdvance=true
        }
    }

    @Test fun glassTouchDragCommitsWithoutLongPressAndCancelRestores() {
        var selected by mutableIntStateOf(0)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS)) {Box(Modifier.fillMaxSize()) {
            AppBottomDock(selected,{selected=it},{},Settings(style=AppStyle.GLASS),rememberLayerBackdrop(),false,Modifier.align(Alignment.BottomCenter))
        }}}
        rule.mainClock.autoAdvance=false
        val origin=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot().left.value
        rule.onNodeWithTag("dockCapsule").performTouchInput {down(Offset(width/6f,height/2f))}
        rule.mainClock.advanceTimeBy(32)
        rule.onNodeWithTag("dockCapsule").performTouchInput {moveTo(Offset(width*5/6f,height/2f),80)}
        rule.mainClock.advanceTimeBy(100)
        val preview=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot().left.value
        rule.onNodeWithTag("dockCapsule").performTouchInput {up()}
        rule.mainClock.advanceTimeBy(900)
        rule.runOnIdle {assertEquals(2,selected)}
        val settled=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot().left.value
        assertTrue("spring must follow the finger continuously",preview>origin+5f && preview<=settled+3f)
        rule.onNodeWithTag("dockCapsule").performTouchInput {down(Offset(width*5/6f,height/2f))}
        rule.mainClock.advanceTimeBy(32)
        rule.onNodeWithTag("dockCapsule").performTouchInput {moveTo(Offset(width/6f,height/2f),80);cancel()}
        rule.mainClock.advanceTimeBy(900)
        rule.runOnIdle {assertEquals(2,selected)}
        assertEquals(settled,rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot().left.value,1f)
        rule.mainClock.autoAdvance=true
    }

    @Test fun predictiveBackTracksBothEdgesCancelsAndCommits() {
        var open by mutableStateOf(true)
        var closes=0
        rule.setContent {QianZongTheme(Settings()) {Box(Modifier.fillMaxSize()) {
            Text("ledger underneath")
            if(open) PredictivePage(false,false,{open=false;closes++}) {Text("editor content")}
        }}}
        val dispatcher=rule.activity.onBackPressedDispatcher
        listOf(BackEventCompat.EDGE_LEFT,BackEventCompat.EDGE_RIGHT).forEach {edge->
            rule.runOnIdle {dispatcher.dispatchOnBackStarted(BackEventCompat(0f,300f,0f,edge))}
            rule.runOnIdle {dispatcher.dispatchOnBackProgressed(BackEventCompat(180f,300f,.65f,edge))}
            rule.waitForIdle()
            assertEquals(.65f,value("editorPage"),.01f)
            rule.runOnIdle {dispatcher.dispatchOnBackCancelled()}
            rule.waitForIdle()
            assertEquals(0f,value("editorPage"),.01f)
            assertEquals(0,closes)
        }
        rule.runOnIdle {dispatcher.dispatchOnBackStarted(BackEventCompat(0f,300f,0f,BackEventCompat.EDGE_LEFT))}
        rule.runOnIdle {dispatcher.dispatchOnBackProgressed(BackEventCompat(180f,300f,.7f,BackEventCompat.EDGE_LEFT))}
        rule.runOnIdle {dispatcher.onBackPressed()}
        rule.waitForIdle()
        rule.onNodeWithTag("editorPage").assertDoesNotExist()
        assertEquals(1,closes)
    }

    @Test fun predictiveBackKeepsUnsavedEntryUntilConfirmed() {
        val name="back-${System.nanoTime()}.db"
        LedgerStore(rule.activity,name).use {it.save(it.settings().copy(language="zh-CN"))}
        val vm=LedgerViewModel(rule.activity.application,name)
        val owner=androidx.lifecycle.ViewModelStore().apply {put("ledger",vm)}
        val dispatcher=rule.activity.onBackPressedDispatcher
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("addEntry").performClick()
            rule.onNodeWithTag("amount").performTextInput("35.50")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.runOnIdle {dispatcher.dispatchOnBackStarted(BackEventCompat(0f,300f,0f,BackEventCompat.EDGE_LEFT))}
            rule.runOnIdle {dispatcher.dispatchOnBackProgressed(BackEventCompat(180f,300f,.65f,BackEventCompat.EDGE_LEFT))}
            rule.runOnIdle {dispatcher.dispatchOnBackCancelled()}
            rule.waitForIdle()
            rule.onNodeWithTag("amount").assertTextContains("35.50")
            rule.runOnIdle {dispatcher.onBackPressed()}
            rule.onNodeWithText("放弃修改？").assertExists()
            rule.onNodeWithText("取消").performClick()
            rule.onNodeWithTag("amount").assertTextContains("35.50")
            rule.runOnIdle {dispatcher.onBackPressed()}
            rule.onNodeWithText("确认").performClick()
            rule.onNodeWithTag("editorPage").assertDoesNotExist()
            assertTrue(vm.state.value.entries.isEmpty())
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }

    @Test fun editorOverlayAllowsRealTouchScrolling() {
        val name="scroll-${System.nanoTime()}.db"
        LedgerStore(rule.activity,name).use {it.save(it.settings().copy(language="zh-CN"))}
        val vm=LedgerViewModel(rule.activity.application,name)
        val owner=androidx.lifecycle.ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithContentDescription("设置").performClick()
            repeat(3) {rule.onNodeWithTag("editorScroll").performTouchInput {swipeUp()}}
            rule.onNodeWithTag("apiUrl").assertIsDisplayed()
            rule.onNodeWithTag("apiToken").assertIsDisplayed()
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }

    @Test fun pageCoverAndExitHaveIntermediateFramesAndRespectReducedMotion() {
        var open by mutableStateOf(true)
        var motion by mutableStateOf(true)
        rule.mainClock.autoAdvance=false
        rule.setContent {QianZongTheme(Settings()) {CompositionLocalProvider(LocalMotionEnabled provides motion) {
            Box(Modifier.fillMaxSize()) {if(open) PredictivePage(false,false,{open=false}) {close->
                androidx.compose.material3.Button(onClick=close) {Text("exit page")}
            }}
        }}}
        rule.mainClock.advanceTimeBy(100)
        val opening=rule.onNodeWithTag("editorPage").fetchSemanticsNode().config[PageOpeningKey]
        assertTrue("entry skipped the cover animation",opening>0f&&opening<1f)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("exit page").performClick()
        rule.mainClock.advanceTimeBy(80)
        val completion=rule.onNodeWithTag("editorPage").fetchSemanticsNode().config[PageCompletionKey]
        assertTrue("page was removed before sliding out",completion>0f&&completion<1f)
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithTag("editorPage").assertDoesNotExist()
        rule.mainClock.autoAdvance=true
        rule.runOnIdle {motion=false;open=true}
        rule.onNodeWithText("exit page").performClick()
        rule.onNodeWithTag("editorPage").assertDoesNotExist()
    }
}
