package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class PageChromeUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun shortPagesKeepBothBarsLongPagesHideAndRestoreInEveryTheme() {
        var style by mutableStateOf(AppStyle.MATERIAL)
        var count by mutableIntStateOf(1)
        var navigationInset=0.dp
        var tappableInset=0.dp
        lateinit var chrome:PageChromeState
        rule.setContent {QianZongTheme(Settings(style=style,language="zh-CN",dynamicColor=false)) {
            key(style) {
                chrome=rememberPageChromeState()
                val settings=LocalSettings.current
                navigationInset=WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                tappableInset=WindowInsets.tappableElement.asPaddingValues().calculateBottomPadding()
                val backdrop=rememberLayerBackdrop()
                ThemeCanvas(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize()) {
                        PageChromeLayout(chrome,Modifier.fillMaxSize(),header={AppPageHeader("账本")}) {
                            LazyColumn(Modifier.fillMaxSize().testTag("chromeList"),state=rememberPageListState(),contentPadding=pagePadding()) {
                                items(count) {Text("账单 $it",Modifier.fillMaxWidth().height(72.dp))}
                            }
                        }
                        AppBottomDock(0,{},{},settings,backdrop,chrome.hidden,Modifier.align(Alignment.BottomCenter),effectsAllowed=false)
                    }
                }
            }
        }}
        for(theme in AppStyle.entries) {
            rule.runOnIdle {style=theme;count=1}
            rule.onNodeWithTag("chromeList").performTouchInput {swipeUp()}
            rule.runOnIdle {assertFalse("Short $theme page must keep chrome",chrome.hidden)}
            rule.onNodeWithTag("pageTitle").assertIsDisplayed()
            rule.onNodeWithTag("bottomDock").assertIsDisplayed()
            val root=rule.onRoot().getUnclippedBoundsInRoot()
            val add=rule.onNodeWithTag("addEntry").getUnclippedBoundsInRoot()
            val expected=when {navigationInset==0.dp -> 20.dp;tappableInset>0.dp -> 8.dp;else -> 2.dp}
            assertEquals("$theme dock gap above system navigation",expected.value,
                (root.bottom-add.bottom-navigationInset).value,1f)
            rule.runOnIdle {count=60}
            rule.onNodeWithTag("chromeList").performTouchInput {swipe(center.copy(y=height*.75f),center.copy(y=height*.30f),600)}
            rule.runOnIdle {assertTrue("Long $theme page must hide chrome",chrome.hidden)}
            rule.onNodeWithTag("pageTitle").assertDoesNotExist()
            screenshot("$theme-hidden")
            rule.onNodeWithTag("chromeList").performTouchInput {swipe(center.copy(y=height*.30f),center.copy(y=height*.75f),600)}
            rule.runOnIdle {assertFalse("Reverse scroll restores $theme chrome",chrome.hidden)}
            rule.onNodeWithTag("pageTitle").assertIsDisplayed()
            rule.onNodeWithTag("chromeList").performTouchInput {swipeUp()}
            rule.runOnIdle {count=1}
            rule.waitForIdle()
            rule.runOnIdle {assertFalse("Shrinking a $theme page restores controls",chrome.hidden)}
            rule.onNodeWithTag("pageTitle").assertIsDisplayed()
        }
    }

    @Test fun mainPagesSettingsAndAboutShareForegroundTitleAndKeepActions() {
        val db="page-chrome-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(language="zh-CN",refreshOnOpen=false,dynamicColor=false))}
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            for((style,appearance) in AppStyle.entries.map {it to "深色"} + listOf(AppStyle.GLASS,AppStyle.MIUIX).map {it to "浅色"}) {
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style,appearance=appearance))}
                val shot=if(appearance=="浅色") "${style.name}-light" else style.name
                rule.waitForIdle()
                rule.onNodeWithTag("pageBrand").assertIsDisplayed()
                val brand=rule.onNodeWithTag("pageBrand").getUnclippedBoundsInRoot()
                val title=rule.onNodeWithTag("pageTitle").getUnclippedBoundsInRoot()
                assertTrue("Brand precedes page title",brand.right<=title.left)
                val calendar=rule.onNodeWithTag("pageCalendar").getUnclippedBoundsInRoot()
                val settings=rule.onNodeWithTag("pageSettings").getUnclippedBoundsInRoot()
                assertTrue("Actions keep their gap",settings.left-calendar.right>=8.dp)
                rule.onNodeWithTag("ledgerList").performTouchInput {swipeUp()}
                rule.onNodeWithTag("pageSettings").assertIsDisplayed()
                screenshot("$shot-ledger")
                rule.onNodeWithTag("pageCalendar").performClick()
                rule.onNodeWithTag("confirmDate").performClick()
                rule.onDockTab(1).performClick()
                rule.onNodeWithTag("pageTitle").assertIsDisplayed()
                rule.onNodeWithTag("pageCalendar").assertIsDisplayed()
                rule.onDockTab(2).performClick()
                rule.onNodeWithTag("pageTitle").assertIsDisplayed()
                rule.onNodeWithTag("pageCalendar").assertDoesNotExist()
                rule.onNodeWithTag("pageSettings").performClick()
                rule.onNodeWithTag("editorTitle").assertIsDisplayed()
                rule.onNodeWithTag("pageBrand").assertDoesNotExist()
                assertEquals("Settings viewport extends behind system navigation",
                    rule.onRoot().getUnclippedBoundsInRoot().bottom.value,
                    rule.onNodeWithTag("editorScroll").getUnclippedBoundsInRoot().bottom.value,1f)
                screenshot("$shot-settings")
                rule.onNodeWithTag("editorScroll").performTouchInput {swipeUp()}
                rule.onNodeWithTag("editorTitle").assertDoesNotExist()
                rule.onNodeWithTag("editorScroll").performTouchInput {swipeDown()}
                rule.onNodeWithTag("editorTitle").assertIsDisplayed()
                rule.onNodeWithTag("openAbout").performScrollTo().performClick()
                rule.onNodeWithTag("aboutBrand").assertIsDisplayed()
                rule.onNodeWithTag("pageBrand").assertDoesNotExist()
                screenshot("$shot-about")
                rule.onNodeWithTag("aboutBack").performClick()
                rule.onNodeWithTag("editorScroll").performTouchInput {swipeDown()}
                rule.onNodeWithTag("editorClose").performClick()
                rule.onDockTab(0).performClick()
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    private fun screenshot(name:String) {
        rule.waitForIdle()
        android.os.SystemClock.sleep(400)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"page-chrome").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }
}
