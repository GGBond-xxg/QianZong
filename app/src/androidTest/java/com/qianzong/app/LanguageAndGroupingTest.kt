package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelStore
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.Locale

class LanguageAndGroupingTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun dropdownLanguageChangesFormsAndPreservesStoredCategory() {
        val db="language-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(language="zh-CN"))}
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            runBlocking {vm.save(Entry(income=false,amount=1230,currency="CNY",rate=100000000,baseAmount=1230,category="吃饭",time=System.currentTimeMillis(),note="用户备注"))}
            rule.onNodeWithContentDescription("设置").performClick()
            rule.onNodeWithTag("languageSelector").performScrollTo().performClick()
            rule.onNodeWithText("English").performClick()
            rule.waitUntil(5000) {vm.state.value.settings.language=="en"}
            rule.onNodeWithText("Preferences").assertIsDisplayed()
            rule.onNodeWithTag("appearanceSelector").performClick()
            rule.onNodeWithText("Dark").performClick()
            rule.waitUntil(5000) {vm.state.value.settings.appearance=="深色"}
            rule.onNodeWithContentDescription("Close").performClick()
            rule.onNodeWithText("Food").performClick()
            rule.onNodeWithText("Edit entry").assertIsDisplayed()
            rule.onNodeWithTag("amount").assertTextContains("12.30")
            rule.onNodeWithText("Save changes").performScrollTo().performClick()
            rule.waitForIdle()
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithTag("languageSelector").performScrollTo().performClick()
            rule.onNodeWithText("繁體中文").performClick()
            rule.waitUntil(5000) {vm.state.value.settings.language=="zh-TW"}
            rule.onNodeWithText("偏好設定").assertIsDisplayed()
            rule.onNodeWithContentDescription("關閉").performClick()
            rule.onNodeWithText("我的帳本").assertIsDisplayed()
            assertEquals("吃饭",vm.state.value.entries.single().category)
            assertEquals("用户备注",vm.state.value.entries.single().note)
            LedgerStore(rule.activity,db).use {assertEquals("zh-TW",it.settings().language)}
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }

    @Test fun groupedMiddleRowMorphsWithoutJumping() {
        var selected by mutableStateOf(false)
        rule.setContent {QianZongTheme(Settings()) {Column {
            repeat(3) {index->GroupedLedgerRow(index,3,selected&&index==1,{selected=!selected},{selected=true}) {androidx.compose.material3.Text("row $index",Modifier.height(androidx.compose.ui.unit.Dp(70f)))}}
        }}}
        fun corner()=rule.onNodeWithTag("groupRow1").fetchSemanticsNode().config[GroupCornerKey]
        assertEquals(0f,corner(),.01f)
        rule.mainClock.autoAdvance=false
        rule.onNodeWithText("row 1").performTouchInput {longClick()}
        rule.mainClock.advanceTimeBy(80)
        assertTrue("corners skipped their intermediate shape",corner()>0f&&corner()<24f)
        rule.mainClock.advanceTimeBy(240)
        assertEquals(24f,corner(),.1f)
        rule.runOnIdle {selected=false}
        rule.mainClock.advanceTimeBy(240)
        assertEquals(0f,corner(),.1f)
        rule.mainClock.autoAdvance=true
    }

    @Test fun localeResolutionAndSafePlaceholders() {
        assertEquals("zh-TW",AppLanguages.resolve("system",Locale.forLanguageTag("zh-Hant-HK")))
        assertEquals("zh-CN",AppLanguages.resolve("system",Locale.CHINA))
        assertEquals("en",AppLanguages.resolve("system",Locale.GERMAN))
        val strings=Strings(Locale.ENGLISH,mapOf("test" to "{1}: {0}"),mapOf("fallback" to "Fallback"),emptyMap())
        assertEquals("value: $5 {2}",strings("test","$5 {2}","value"))
        assertEquals("Fallback",strings("fallback"))
    }
}
