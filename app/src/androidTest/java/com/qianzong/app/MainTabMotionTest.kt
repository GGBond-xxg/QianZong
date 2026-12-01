package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MainTabMotionTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun crossTabSlideKeepsPagesMountedAndDoesNotExposeTheMiddlePage() {
        var selected by mutableIntStateOf(0)
        val mounts=IntArray(3)
        val disposals=IntArray(3)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.MIUIX)) {
            MainTabContent(selected,AppStyle.MIUIX,true,remember {PageScrollActivity()}) {page ->
                DisposableEffect(Unit) {mounts[page]++;onDispose {disposals[page]++}}
                Box(Modifier.fillMaxSize().background(listOf(Color.Red,Color.Green,Color.Blue)[page]).testTag("content$page")) {Text("Page $page")}
            }
        }}
        rule.mainClock.autoAdvance=false
        rule.runOnIdle {selected=2}
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(64)
        val pixels=rule.onRoot().captureToImage().toPixelMap()
        val middleRow=pixels.height/2
        assertTrue((0 until pixels.width).any {pixels[it,middleRow].red>.9f})
        assertTrue((0 until pixels.width).any {pixels[it,middleRow].blue>.9f})
        assertFalse("Skipping 0 → 2 must not draw page 1",(0 until pixels.width).any {pixels[it,middleRow].green>.9f})
        save("miuix-cross-tab")
        // Interrupt, reverse and retarget before any transition finishes.
        listOf(0,1,2,0).forEach {target ->
            rule.runOnIdle {selected=target}
            rule.mainClock.advanceTimeBy(64)
        }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithTag("content0").assertIsDisplayed()
        rule.onNodeWithTag("content1").assertDoesNotExist()
        rule.onNodeWithTag("content2").assertDoesNotExist()
        rule.runOnIdle {
            assertArrayEquals(intArrayOf(1,1,1),mounts)
            assertArrayEquals(intArrayOf(0,0,0),disposals)
        }
        rule.mainClock.autoAdvance=true
    }

    @Test fun glassKeepsItsFadeAndRetainedStateWhileReducedMotionSettlesImmediately() {
        var selected by mutableIntStateOf(0)
        var motion by mutableStateOf(true)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS)) {
            MainTabContent(selected,AppStyle.GLASS,motion,remember {PageScrollActivity()}) {page ->
                Text("Page $page",Modifier.fillMaxSize().background(if(page==0) Color.Red else Color.Blue).testTag("content$page"))
            }
        }}
        val start=rule.onNodeWithTag("mainPage0").getUnclippedBoundsInRoot()
        rule.mainClock.autoAdvance=false
        rule.runOnIdle {selected=2}
        rule.mainClock.advanceTimeByFrame()
        rule.mainClock.advanceTimeBy(80)
        assertEquals(start.left.value,rule.onNodeWithTag("mainPage2").getUnclippedBoundsInRoot().left.value,.1f)
        rule.mainClock.advanceTimeBy(400)
        rule.onNodeWithTag("content2").assertIsDisplayed()
        rule.runOnIdle {motion=false;selected=0}
        rule.mainClock.advanceTimeBy(32)
        rule.onNodeWithTag("content0").assertIsDisplayed()
        rule.onNodeWithTag("content2").assertDoesNotExist()
        rule.mainClock.autoAdvance=true
    }

    private fun save(name:String) {
        val dir=java.io.File(rule.activity.getExternalFilesDir(null),"navigation-1.0.3").apply {mkdirs()}
        java.io.File(dir,"$name.png").outputStream().use {
            rule.onRoot().captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
        }
    }
}
