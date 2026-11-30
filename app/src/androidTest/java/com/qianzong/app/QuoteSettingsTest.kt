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

class QuoteSettingsTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun automaticOptionsRequireSuccessfulCurrentServiceTestAndUseCompactEnglishLabels() {
        val db="quote-settings-${System.nanoTime()}.db"
        var failRequest=true
        var calls=0
        val quotes=object:AssetQuotes {
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=error("Unexpected price")
            override suspend fun fx(from:String,to:String):Quote {
                calls++
                if(failRequest) error("error_network")
                return Quote("7","fixture")
            }
        }
        LedgerStore(rule.activity,db).use {store ->
            store.save(store.settings().copy(apiUrl="https://example.com",apiToken="fixture",language="en",appearance="深色"))
        }
        val vm=LedgerViewModel(rule.activity.application,db) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithTag("refreshIntervalSelector").assertDoesNotExist()
            rule.onNodeWithTag("testConnection").performScrollTo().performClick()
            rule.waitUntil(5000) {calls==1}
            rule.waitForIdle()
            rule.onNodeWithTag("refreshOnOpenSwitch").assertDoesNotExist()
            assertFalse(vm.state.value.settings.quoteServiceVerified)
            failRequest=false
            rule.onNodeWithTag("saveService").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.settings.quoteServiceVerified}
            assertEquals("Save must test exactly once",2,calls)
            AppStyle.entries.forEach {style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.onNodeWithTag("refreshIntervalSelector").performScrollTo().assertIsDisplayed()
                rule.onNodeWithText("Interval").assertIsDisplayed()
                val value=rule.onNodeWithText("30min",useUnmergedTree=true).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue("Frequency should fit one line",(value.bottom-value.top).value<32f)
                rule.onNodeWithTag("refreshIntervalSelector").performClick()
                rule.onNodeWithText("15min",useUnmergedTree=true).performClick()
                rule.waitUntil(5000) {vm.state.value.settings.refreshMinutes==15}
                rule.onNodeWithTag("refreshIntervalSelector").performClick()
                rule.onNodeWithText("30min",useUnmergedTree=true).performClick()
                rule.waitUntil(5000) {vm.state.value.settings.refreshMinutes==30}
                snapshot("${style.name}-automatic-quotes")
            }
            LedgerStore(rule.activity,db).use {assertTrue(it.settings().quoteServiceVerified)}
            rule.onNodeWithTag("apiToken").performScrollTo().performTextReplacement("new-fixture")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("refreshIntervalSelector").assertDoesNotExist()
            failRequest=true
            rule.onNodeWithTag("saveService").performScrollTo().performClick()
            rule.waitUntil(5000) {calls==3 && !vm.state.value.settings.quoteServiceVerified && vm.state.value.settings.apiToken=="new-fixture"}
            rule.waitForIdle()
            LedgerStore(rule.activity,db).use {assertEquals("new-fixture",it.settings().apiToken)}
            failRequest=false
            rule.onNodeWithTag("testConnection").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.settings.quoteServiceVerified}
            // A new failed test revokes previously saved success.
            failRequest=true
            rule.onNodeWithTag("testConnection").performScrollTo().performClick()
            rule.waitUntil(5000) {!vm.state.value.settings.quoteServiceVerified}
            rule.onNodeWithTag("refreshIntervalSelector").assertDoesNotExist()
            LedgerStore(rule.activity,db).use {assertFalse(it.settings().quoteServiceVerified)}
            // Unsaved credentials can be tested, but are only persisted by Save service.
            rule.onNodeWithTag("apiUrl").performScrollTo().performTextReplacement("https://changed.example")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            failRequest=false
            rule.onNodeWithTag("testConnection").performScrollTo().performClick()
            rule.waitUntil(5000) {rule.onAllNodesWithTag("refreshIntervalSelector").fetchSemanticsNodes().isNotEmpty()}
            assertFalse(vm.state.value.settings.quoteServiceVerified)
            rule.onNodeWithTag("saveService").performScrollTo().performClick()
            rule.waitUntil(5000) {calls==7 && vm.state.value.settings.quoteServiceVerified}
            assertEquals("Saving a tested draft must still test saved configuration once",7,calls)
            LedgerStore(rule.activity,db).use {
                assertEquals("https://changed.example",it.settings().apiUrl)
                assertTrue(it.settings().quoteServiceVerified)
            }
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }

    private fun snapshot(name:String) {
        rule.waitForIdle();android.os.SystemClock.sleep(350)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"quote-settings-validation").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {bitmap.recycle()}
    }
}
