package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModelStore
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import com.qianzong.app.ui.glass.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class GlassValueControlsTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    private fun save(image:ImageBitmap,name:String) {
        val folder=java.io.File(rule.activity.getExternalFilesDir(null),"glass-controls").apply {mkdirs()}
        java.io.File(folder,"$name.png").outputStream().use {image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    }
    private fun whitePixels(image:ImageBitmap):Int {
        val p=image.toPixelMap();var count=0
        for(y in 0 until p.height) for(x in 0 until p.width) {val c=p[x,y];if(c.red>.95f && c.green>.95f && c.blue>.95f) count++}
        return count
    }
    @Test fun catalogThumbsBecomeTransparentLensesInLightAndDark() {
        var dark by mutableStateOf(false)
        var checked by mutableStateOf(false)
        var value by mutableFloatStateOf(12f)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS,appearance=if(dark) "深色" else "浅色")) {
            ThemeCanvas(Modifier.fillMaxSize()) {Column(Modifier.padding(32.dp),verticalArrangement=Arrangement.spacedBy(32.dp)) {
                AppSwitch(checked,{checked=it},modifier=Modifier.testTag("switch"))
                AppSlider(value,{value=it},0f..24f,23,{},true,Modifier.testTag("slider"))
            }}
        }}
        for(mode in listOf(false,true)) {
            rule.runOnIdle {dark=mode};rule.waitForIdle()
            rule.onNodeWithTag("glassToggleTrack",true).assertWidthIsEqualTo(64.dp).assertHeightIsEqualTo(28.dp)
            rule.onNodeWithTag("glassSliderTrack",true).assertHeightIsEqualTo(6.dp)
            rule.onNodeWithTag("switch").assertHeightIsEqualTo(48.dp)
            for((control,thumb) in listOf("switch" to "glassToggleThumb","slider" to "glassSliderThumb")) {
                val rest=rule.onNodeWithTag(thumb,true).captureToImage()
                save(rest,"${mode}-${control}-rest")
                rule.mainClock.autoAdvance=false
                rule.onNodeWithTag(control).performTouchInput {down(center)}
                rule.mainClock.advanceTimeBy(400)
                val pressed=rule.onNodeWithTag(thumb,true).captureToImage()
                save(pressed,"${mode}-${control}-pressed")
                assertTrue("$control has no resting white thumb",whitePixels(rest)>500)
                assertTrue("$control stayed opaque instead of becoming a glass lens",whitePixels(pressed)<whitePixels(rest)/2)
                rule.onNodeWithTag(control).performTouchInput {cancel()}
                rule.mainClock.advanceTimeBy(900)
                rule.mainClock.autoAdvance=true
            }
        }
    }
    @Test fun touchDragCommitCancelRtlAndDisabledSemantics() {
        var checked by mutableStateOf(false)
        var value by mutableFloatStateOf(12f)
        var enabled by mutableStateOf(true)
        var rtl by mutableStateOf(false)
        var finished=0
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS)) {
            CompositionLocalProvider(LocalLayoutDirection provides if(rtl) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                ThemeCanvas(Modifier.fillMaxSize()) {Column(Modifier.padding(32.dp)) {
                    AppSwitch(checked,{checked=it},enabled,Modifier.testTag("switch"))
                    AppSlider(value,{value=it},0f..24f,23,{finished++},enabled,Modifier.testTag("slider"))
                }}
            }
        }}
        rule.onNodeWithTag("switch").performTouchInput {click()}
        rule.runOnIdle {assertTrue(checked)}
        rule.onNodeWithTag("switch").performTouchInput {down(center);moveBy(Offset(-100f,0f),100);cancel()}
        rule.runOnIdle {assertTrue(checked)}
        rule.onNodeWithTag("switch").performTouchInput {down(center);moveBy(Offset(-100f,0f),100);up()}
        rule.runOnIdle {assertFalse(checked)}
        rule.onNodeWithTag("slider").performTouchInput {down(center);moveTo(Offset(width*.8f,centerY),150);up()}
        rule.runOnIdle {assertTrue(value>=18f);assertEquals(1,finished)}
        val committed=value
        rule.onNodeWithTag("slider").performTouchInput {down(center);moveTo(Offset(width*.1f,centerY),150);cancel()}
        rule.runOnIdle {assertEquals(committed,value,0f);assertEquals(1,finished)}
        rule.onNodeWithTag("slider").performSemanticsAction(SemanticsActions.SetProgress) {assertTrue(it(0f))}
        rule.runOnIdle {assertEquals(0f,value,0f);assertEquals(2,finished);rtl=true;value=12f}
        rule.onNodeWithTag("switch").performTouchInput {down(center);moveBy(Offset(-100f,0f),120);up()}
        rule.runOnIdle {assertTrue(checked)}
        rule.onNodeWithTag("slider").performTouchInput {down(center);moveTo(Offset(width*.15f,centerY),150);up()}
        rule.runOnIdle {assertTrue(value>18f);enabled=false}
        val disabledValue=value
        rule.onNodeWithTag("switch").assertIsNotEnabled().performTouchInput {click()}
        rule.onNodeWithTag("slider").assertIsNotEnabled().performSemanticsAction(SemanticsActions.SetProgress) {assertFalse(it(0f))}
        rule.runOnIdle {assertTrue(checked);assertEquals(disabledValue,value,0f)}
    }
    @Test fun settingsSwitchAndSliderSaveAndFallbackKeepGeometry() {
        val db="value-controls-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(style=AppStyle.GLASS,effects=true))}
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("ledger",vm)}
        try {
            rule.setContent {QianZongApp(vm)}
            rule.waitUntil(5000) {!vm.state.value.loading}
            rule.onNodeWithContentDescription("Settings").performClick()
            rule.onNodeWithTag("blurSlider").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) {it(7f)}
            rule.waitUntil(5000) {vm.state.value.settings.blur==7f}
            rule.onNodeWithTag("glassEffectsSwitch").performScrollTo().performClick()
            rule.waitUntil(5000) {!vm.state.value.settings.effects}
            rule.onNodeWithTag("blurSlider").assertIsNotEnabled()
            rule.onNodeWithTag("glassToggleTrack",true).assertHeightIsEqualTo(28.dp)
            rule.onNodeWithTag("glassSliderTrack",true).assertHeightIsEqualTo(6.dp)
            rule.onNodeWithTag("glassEffectsSwitch").performClick()
            rule.waitUntil(5000) {vm.state.value.settings.effects}
            rule.onNodeWithTag("blurSlider").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) {it(0f)}
            rule.waitUntil(5000) {vm.state.value.settings.blur==0f}
            LedgerStore(rule.activity,db).use {assertEquals(0f,it.settings().blur,0f);assertTrue(it.settings().effects)}
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }
}
