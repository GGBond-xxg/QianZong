package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import com.qianzong.app.ui.glass.GlassButtonPressKey
import com.qianzong.app.ui.glass.GlassButtonDragKey
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class FormRefinementTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val folder=java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"form-refinement").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        try {java.io.File(folder,"$name.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}} finally {bitmap.recycle()}
    }
    private fun withLedger(test:(LedgerViewModel,String)->Unit) {
        val db="refinement-${System.nanoTime()}.db"
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            test(vm,db)
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
    @Test fun blankOptionChangesExitCleanlyAndTypedContentIsProtectedInAllThemes() = withLedger {vm,_->
        assertEquals("en",vm.state.value.settings.language)
        AppStyle.entries.forEach {style->
            runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
            rule.onNodeWithTag("addEntry").performClick()
            rule.onNodeWithText("Income",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("categorySelector").performClick()
            rule.onNodeWithText("Dividends",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("editorClose").performClick()
            rule.onNodeWithTag("editorPage").assertDoesNotExist()
            rule.onDockTab(2).performClick()
            rule.onNodeWithText("Add asset").performClick()
            rule.onAllNodesWithText("Investments").onLast().performClick()
            rule.onNodeWithTag("assetTypeSelector").performClick()
            rule.onNodeWithText("A-shares",useUnmergedTree=true).performClick()
            rule.onNodeWithText("Valuation currency  ·  CNY").assertExists()
            rule.onNodeWithText("Quantity × price",useUnmergedTree=true).performScrollTo().performClick()
            rule.onNodeWithTag("assetSymbol").performScrollTo()
            snapshot("${style.name}-asset")
            rule.onNodeWithTag("editorClose").performClick()
            rule.onNodeWithTag("editorPage").assertDoesNotExist()
            rule.onNodeWithText("Add asset").performClick()
            rule.onAllNodesWithText("Investments").onLast().performClick()
            rule.onNodeWithTag("assetSymbol").performTextInput("QQQ")
            androidx.test.espresso.Espresso.closeSoftKeyboard()
            rule.onNodeWithTag("editorClose").performClick()
            rule.onNodeWithTag("confirmationText").assertExists()
            rule.onNodeWithText("Cancel",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("assetSymbol").assertTextContains("QQQ")
            rule.onNodeWithTag("editorClose").performClick()
            rule.onNodeWithText("Confirm",useUnmergedTree=true).performClick()
            rule.onDockTab(0).performClick()
        }
    }
    @Test fun customCategoriesPersistAndDoNotTranslateUserNames() = withLedger {vm,db->
        rule.onNodeWithTag("addEntry").performClick()
        rule.onNodeWithTag("categorySelector").performClick()
        rule.onNodeWithTag("addCategory").performScrollTo().performClick()
        rule.onNodeWithTag("saveCategory").assertIsNotEnabled()
        rule.onNodeWithTag("categoryName").performTextInput("Pet care")
        rule.onNodeWithTag("saveCategory").performClick()
        rule.waitUntil(5000) {vm.state.value.categories.size==1}
        rule.onNodeWithTag("categorySelector").assertTextContains("Choose category  ·  Pet care")
        rule.onNodeWithTag("categorySelector").performClick()
        rule.onNodeWithTag("addCategory").performScrollTo().performClick()
        rule.onNodeWithTag("categoryName").performTextInput("pet CARE")
        rule.onNodeWithTag("saveCategory").performClick()
        rule.onNodeWithText("This category already exists.").assertExists()
        rule.onNodeWithText("Close",useUnmergedTree=true).performClick()
        rule.onNodeWithTag("amount").performTextInput("12.34")
        androidx.test.espresso.Espresso.closeSoftKeyboard()
        rule.onNodeWithTag("saveEntry").performScrollTo().performClick()
        rule.waitUntil(5000) {vm.state.value.entries.size==1}
        val category=vm.state.value.categories.single()
        assertEquals(category.id,vm.state.value.entries.single().category)
        LedgerStore(rule.activity,db).use {assertEquals(category,it.categories().single())}
        runBlocking {vm.settings(vm.state.value.settings.copy(language="zh-TW"))}
        rule.onNodeWithText("Pet care").assertExists()
        assertTrue(entryCategories(true,vm.state.value.categories).none {it==category.id})
        assertTrue(entryCategories(false,emptyList()).contains("其他支出"))
        assertTrue(entryCategories(false,emptyList(),"其他支出").contains("其他支出"))
    }
    @Test fun settingsButtonsMatchFieldsAndCloseTitleHaveSpace() = withLedger {vm,_->
        AppStyle.entries.forEach {style->
            runBlocking {vm.settings(vm.state.value.settings.copy(style=style))}
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithTag("appearanceSelector").assertTextContains("System")
            val close=rule.onNodeWithTag("editorClose").getUnclippedBoundsInRoot()
            val title=(if(style==AppStyle.MIUIX) rule.onNodeWithText("Preferences",useUnmergedTree=true) else rule.onNodeWithTag("editorTitle")).getUnclippedBoundsInRoot()
            assertTrue("$style title touches close",title.left.value-close.right.value>=if(style==AppStyle.MIUIX) 0f else 11.5f)
            rule.onNodeWithTag("saveService").performScrollTo()
            val field=rule.onNodeWithTag("serviceFieldBounds").getUnclippedBoundsInRoot()
            for(tag in listOf("saveService","testConnection")) {
                val button=rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
                assertEquals(field.left.value,button.left.value,.5f)
                assertEquals(field.right.value-field.left.value,button.right.value-button.left.value,.5f)
            }
            snapshot("${style.name}-settings")
            rule.onNodeWithTag("editorClose").performClick()
        }
    }
    @Test fun glassButtonsFollowTouchCancelSafelyAndDisabledButtonsStayStill() {
        var clicks=0
        var enabled by mutableStateOf(true)
        var motion by mutableStateOf(true)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS)) {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {
                ThemeCanvas(Modifier.fillMaxSize()) {Column {
                    AppButton("Save",{clicks++},Modifier.testTag("elasticSave"),enabled)
                    AppIconButton({clicks++},Modifier.testTag("elasticClose"),enabled) {Icon(Icons.Outlined.Close,"Close")}
                    AppSecondaryButton({clicks++},Modifier.testTag("elasticPicker"),enabled) {Text("Category")}
                }}
            }
        }}
        fun progress(tag:String)=rule.onNodeWithTag(tag).fetchSemanticsNode().config[GlassButtonPressKey]
        rule.mainClock.autoAdvance=false
        for(tag in listOf("elasticSave","elasticClose","elasticPicker")) {
            rule.onNodeWithTag(tag).performTouchInput {down(center)}
            rule.mainClock.advanceTimeBy(160)
            assertTrue("$tag has no pressed expansion",progress(tag)>.4f)
            rule.onNodeWithTag(tag).performTouchInput {moveBy(Offset(25f,0f),32)}
            rule.mainClock.advanceTimeBy(32)
            assertTrue("$tag does not follow finger",rule.onNodeWithTag(tag).fetchSemanticsNode().config[GlassButtonDragKey]>10f)
            rule.onNodeWithTag(tag).performTouchInput {cancel()}
            rule.mainClock.advanceTimeBy(900)
            assertEquals(0f,progress(tag),.02f)
            assertEquals("Dragging/cancelling must not submit",0,clicks)
        }
        rule.runOnIdle {enabled=false}
        rule.onNodeWithTag("elasticSave").performTouchInput {down(center)}
        rule.mainClock.advanceTimeBy(160)
        assertEquals(0f,progress("elasticSave"),0f)
        rule.onNodeWithTag("elasticSave").performTouchInput {up()}
        assertEquals(0,clicks)
        rule.runOnIdle {enabled=true;motion=false}
        rule.onNodeWithTag("elasticSave").performTouchInput {down(center)}
        rule.mainClock.advanceTimeBy(160)
        assertEquals(0f,progress("elasticSave"),0f)
        rule.onNodeWithTag("elasticSave").performTouchInput {up()}
        rule.mainClock.autoAdvance=true
        rule.waitForIdle()
        assertEquals(1,clicks)
    }
}
