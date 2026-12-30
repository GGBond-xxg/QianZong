package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MiuixNavigationTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun nativeTabsExposeLabelsAndKeepActionsAfterHideAndThemeChanges() {
        var dark by mutableStateOf(false)
        var selected by mutableIntStateOf(0)
        var hidden by mutableStateOf(false)
        var added=0
        rule.setContent {
            val settings=Settings(style=AppStyle.MIUIX,appearance=if(dark) "深色" else "浅色",language="zh-CN")
            QianZongTheme(settings) {
                Box(Modifier.fillMaxSize()) {
                    // Null native backdrop deliberately exercises the solid fallback too.
                    AppBottomDock(selected,{selected=it},{added++},settings,rememberLayerBackdrop(),hidden,Modifier.align(Alignment.BottomCenter),effectsAllowed=false)
                }
            }
        }
        listOf(false,true).forEach {mode ->
            rule.runOnIdle {dark=mode}
            rule.onNodeWithTag("miuixNavigation").assertIsDisplayed()
            for(index in 0..2) {
                val label=listOf("账本","统计","资产")[index]
                rule.onDockTab(index).assert(hasContentDescription(label)).assert(hasText(label).not())
                    .performClick().assertIsSelected()
                rule.runOnIdle {assertEquals(index,selected)}
            }
            rule.onNodeWithTag("addEntry").assertWidthIsEqualTo(54.dp).assertHeightIsEqualTo(54.dp).performClick()
            rule.runOnIdle {hidden=true}
            rule.waitForIdle()
            rule.runOnIdle {hidden=false}
            rule.onDockTab(0).performTouchInput {click(center)}
            rule.onDockTab(0).assertIsSelected()
        }
        rule.runOnIdle {assertEquals(2,added)}
    }

    @Test fun hiddenDockSlidesDownWithoutShrinkingAndCanReverseMidway() {
        var hidden by mutableStateOf(false)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.MIUIX)) {
            Box(Modifier.fillMaxSize()) {
                AppBottomDock(0,{},{},Settings(style=AppStyle.MIUIX),rememberLayerBackdrop(),hidden,Modifier.align(Alignment.BottomCenter))
            }
        }}
        val start=rule.onNodeWithTag("bottomDock").getUnclippedBoundsInRoot()
        val screen=rule.onRoot().getUnclippedBoundsInRoot()
        rule.mainClock.autoAdvance=false
        rule.runOnIdle {hidden=true}
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(80)
        val middle=rule.onNodeWithTag("bottomDock").getUnclippedBoundsInRoot()
        assertTrue(middle.top>start.top)
        assertEquals((start.right-start.left).value,(middle.right-middle.left).value,.1f)
        assertEquals((start.bottom-start.top).value,(middle.bottom-middle.top).value,.1f)
        rule.onAllNodes(hasContentDescription("账本")).assertCountEquals(0)
        rule.runOnIdle {hidden=false}
        rule.mainClock.advanceTimeBy(300)
        assertEquals(start.top.value,rule.onNodeWithTag("bottomDock").getUnclippedBoundsInRoot().top.value,.1f)
        rule.onDockTab(0).assertIsDisplayed()
        rule.runOnIdle {hidden=true}
        rule.mainClock.advanceTimeBy(350)
        assertTrue(rule.onNodeWithTag("bottomDock").getUnclippedBoundsInRoot().top>=screen.bottom)
        rule.mainClock.autoAdvance=true
    }

    @Test fun nativePreferencesCanChangeLanguageAppearanceAndThemeInPlace() {
        val name="miuix-preferences-${System.nanoTime()}.db"
        LedgerStore(rule.activity,name).use {it.save(it.settings().copy(style=AppStyle.MIUIX,language="zh-CN",appearance="浅色"))}
        val vm=LedgerViewModel(rule.activity.application,name)
        val owner=androidx.lifecycle.ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithContentDescription("设置").performClick()
            rule.onNodeWithTag("appearanceSelector").performClick()
            rule.onNodeWithText("深色",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.settings.appearance=="深色"}
            rule.onNodeWithTag("languageSelector").performClick()
            rule.onNodeWithText("English",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.settings.language=="en"}
            rule.onNodeWithText("Preferences").assertIsDisplayed()
            rule.onNodeWithTag("themeSelector").performClick()
            rule.onNodeWithText("Liquid Glass",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.settings.style==AppStyle.GLASS}
            rule.onNodeWithTag("themeSelector").performClick()
            rule.onNodeWithText("MIUIX",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.settings.style==AppStyle.MIUIX}
            rule.onNodeWithTag("openAbout").performScrollTo().performClick()
            rule.onNodeWithTag("aboutBack").assertIsDisplayed().performClick()
            rule.waitUntil(5000) {rule.onAllNodesWithTag("aboutBack",useUnmergedTree=true).fetchSemanticsNodes().isEmpty()}
            // About is below the fold; reveal the settings header before tapping back.
            rule.onNodeWithTag("editorScroll").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.ScrollBy) {it(0f,-10000f)}
            rule.onNodeWithTag("editorClose").assertIsDisplayed().performClick()
            rule.waitUntil(5000) {rule.onAllNodesWithTag("editorPage",useUnmergedTree=true).fetchSemanticsNodes().isEmpty()}
            rule.onDockTab(2).performClick().assertIsSelected()
            LedgerStore(rule.activity,name).use {
                assertEquals(AppStyle.MIUIX,it.settings().style)
                assertEquals("en",it.settings().language)
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }
}
