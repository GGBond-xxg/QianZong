package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.QianZongApp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class PortfolioUiTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun holdingsThemesSymbolEditorAndSettingsAreUsableWithExistingRecords() {
        val name="portfolio-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,name).use {store ->
            store.save(store.settings().copy(language="zh-CN",appearance="深色",dynamicColor=false))
            listOf("VXUS","SGOV","SCHD","QQQI").forEachIndexed {i,symbol ->
                store.save(Asset(id=symbol,name=symbol,symbol=symbol,category="美股",amount=if(symbol=="QQQI") 245681 else 141093L+i*10000,currency="USD",rate=666970000,baseAmount=if(symbol=="QQQI") 1638275 else 941063L+i*66697,quantity=if(symbol=="QQQI") "50.5952" else "18",unitPrice=if(symbol=="QQQI") "48.56" else "78.385",time=i.toLong()))
            }
        }
        val quotes=object:AssetQuotes {
            override suspend fun fx(from:String,to:String)=Quote("0.14","fixture")
            override suspend fun price(category:String,symbol:String,currency:String,unit:String)=Quote("80","fixture","NASDAQ")
        }
        val vm=LedgerViewModel(rule.activity.application,name) {quotes}
        val owner=ViewModelStore().apply {put("vm",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithTag("tab2").performClick()
            AppStyle.entries.forEach {style ->
                runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
                rule.waitForIdle()
                rule.onNodeWithText("QQQI | 美股").assertIsDisplayed()
                rule.onNodeWithText("SGOV | NYSE").performScrollTo().assertIsDisplayed()
                val bounds=rule.onNodeWithTag("holding-QQQI").performScrollTo().getUnclippedBoundsInRoot()
                assertTrue((bounds.bottom-bounds.top).value<130f)
                snapshot("${style.name}-dark-holdings")
            }
            runBlocking {vm.settings(vm.state.value.settings.copy(style=AppStyle.MATERIAL,appearance="浅色"))}
            snapshot("MATERIAL-light-holdings")
            rule.onNodeWithText("添加资产").performScrollTo().performClick()
            rule.onNodeWithTag("assetName").assertExists()
            rule.onAllNodesWithText("理财资产").onLast().performClick()
            rule.onNodeWithTag("assetName").assertDoesNotExist()
            rule.onNodeWithTag("assetSymbol").assertExists().performTextInput("QQQ")
            snapshot("symbol-editor")
            rule.onNodeWithTag("assetPrice").performScrollTo().performTextInput("99")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("assetTypeSelector").performScrollTo().performClick()
            rule.onNodeWithText("A股",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("assetPrice").performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText,AnnotatedString("")))
            rule.onNodeWithTag("assetTypeSelector").performScrollTo().performClick()
            rule.onNodeWithText("美股",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("assetQuantity").performScrollTo().performTextInput("2")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithText("保存资产").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.assets.size==5}
            assertTrue(vm.state.value.assets.any {it.name=="QQQ" && it.unitPrice=="80" && it.quantity=="2"})
            rule.onNodeWithContentDescription("设置").performClick()
            rule.onNodeWithTag("themeColor-BLUE").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.settings.themeColor=="BLUE"}
            rule.onNodeWithTag("dynamicColorSwitch").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.settings.dynamicColor}
            rule.onNodeWithTag("themeColor-BLUE").assertDoesNotExist()
            rule.onNodeWithTag("dynamicColorSwitch").performScrollTo().performClick()
            rule.waitUntil(5000) {!vm.state.value.settings.dynamicColor}
            rule.onNodeWithTag("themeColor-BLUE").assertIsSelected()
            snapshot("material-theme-settings")
            rule.onNodeWithTag("baseSelector").performScrollTo().assertIsEnabled().performClick()
            rule.onNodeWithText("USD",useUnmergedTree=true).performClick()
            rule.onNodeWithText("切换为 USD？").assertExists()
            rule.onNodeWithText("确认",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.settings.base=="USD"}
            assertTrue(vm.state.value.assets.all {it.amount==it.baseAmount && it.rate==100000000L})
            rule.onNodeWithTag("refreshIntervalSelector").assertDoesNotExist()
            rule.onNodeWithTag("testConnection").performScrollTo().performClick()
            rule.waitUntil(5000) {vm.state.value.settings.quoteServiceVerified}
            rule.onNodeWithTag("refreshIntervalSelector").performScrollTo().performClick()
            rule.onNodeWithText("15 分钟",useUnmergedTree=true).performClick()
            rule.waitUntil(5000) {vm.state.value.settings.refreshMinutes==15}
            snapshot("automatic-quote-settings")
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(name)}
    }

    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"portfolio-validation").apply {mkdirs()}
        val image=instrumentation.uiAutomation.takeScreenshot()
        try {File(folder,"$name.png").outputStream().use {image.compress(Bitmap.CompressFormat.PNG,100,it)}} finally {image.recycle()}
    }
}
