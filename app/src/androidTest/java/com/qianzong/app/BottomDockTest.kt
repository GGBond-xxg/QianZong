package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.asAndroidBitmap
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BottomDockTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun sharedGeometryAndActionsAcrossThemes() {
        var style by mutableStateOf(AppStyle.MATERIAL)
        var appearance by mutableStateOf("深色")
        var selected by mutableIntStateOf(0)
        var added=0
        rule.setContent {QianZongTheme(Settings(style=style,appearance=appearance)) { Box(Modifier.fillMaxSize()) {AppBottomDock(selected,{selected=it},{added++},Settings(style=style,appearance=appearance),rememberLayerBackdrop(),false,Modifier.align(Alignment.BottomCenter))}}}
        listOf("浅色","深色").forEach {mode ->
        rule.runOnIdle {appearance=mode}
        listOf(AppStyle.MATERIAL,AppStyle.GLASS).forEach {s->
            rule.runOnIdle {style=s}
            rule.onNodeWithTag("dockCapsule").assertHeightIsEqualTo(52.dp)
            rule.onNodeWithTag("addEntry").assertWidthIsEqualTo(52.dp).assertHeightIsEqualTo(52.dp).performClick()
            rule.onDockTab(1).assertHeightIsEqualTo(48.dp).performClick().assertIsSelected()
            rule.runOnIdle {assertEquals(1,selected)}
            val capsule=rule.onNodeWithTag("dockCapsule").getUnclippedBoundsInRoot()
            val action=rule.onNodeWithTag("addEntry").getUnclippedBoundsInRoot()
            val pixel=1f/rule.activity.resources.displayMetrics.density
            assertEquals(if(s==AppStyle.MATERIAL) 2f else 10f,action.left.value-capsule.right.value,pixel)
            assertEquals(300f,action.right.value-capsule.left.value,pixel)
            rule.onNodeWithTag("dockDivider").assertDoesNotExist()
            if(s==AppStyle.MATERIAL) (0..2).forEach {rule.onNodeWithTag("dockPress$it").assertDoesNotExist()}
            val dir=java.io.File(rule.activity.getExternalFilesDir(null),"dock-0.1.18").apply {mkdirs()}
            java.io.File(dir,"${s.name}-${if(mode=="深色") "dark" else "light"}.png").outputStream().use {
                rule.onNodeWithTag("bottomDock").captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
        }
        }
        rule.runOnIdle {assertEquals(4,added)}
    }
    @Test fun indicatorMovesContinuouslyAndHasNoSquareCorners() {
        var style by mutableStateOf(AppStyle.MATERIAL)
        var selected by mutableIntStateOf(0)
        rule.setContent {QianZongTheme(Settings(style=style)) {
            Box(Modifier.fillMaxSize().background(Color.White)) {AppBottomDock(selected,{selected=it},{},Settings(style=style),rememberLayerBackdrop(),false,Modifier.align(Alignment.BottomCenter),effectsAllowed=false)}
        }}
        listOf(AppStyle.MATERIAL,AppStyle.GLASS).forEach {s->
            rule.runOnIdle {style=s;selected=0}
            rule.waitForIdle()
            rule.onNodeWithTag("dockIndicator").assertHeightIsEqualTo(40.dp)
            val start=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot()
            // A pixel just inside the selector's bounding-box corner must remain capsule-colored.
            val capsule=rule.onNodeWithTag("dockCapsule").captureToImage().toPixelMap()
            val bounds=rule.onNodeWithTag("dockCapsule").getUnclippedBoundsInRoot()
            val scale=capsule.width/(bounds.right-bounds.left).value
            val corner=capsule[((start.left-bounds.left).value*scale+2).toInt(),((start.top-bounds.top).value*scale+2).toInt()]
            val outside=capsule[capsule.width/2,(3*scale).toInt()]
            assertTrue("$s exposed a rectangular selection corner",colorDistance(corner,outside)<.12f)
            rule.mainClock.autoAdvance=false
            rule.onDockTab(2).performClick()
            rule.mainClock.advanceTimeByFrame()
            rule.mainClock.advanceTimeBy(120)
            val middle=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot().left.value
            rule.mainClock.advanceTimeBy(320)
            val end=rule.onNodeWithTag("dockIndicator").getUnclippedBoundsInRoot().left.value
            assertTrue("$s skipped interpolation: $start / $middle / $end",middle>start.left.value+2 && middle<end-2)
            // Reverse rapidly, then verify there is still exactly one stable selector.
            rule.onDockTab(0).performClick()
            rule.mainClock.advanceTimeBy(80)
            rule.onDockTab(1).performClick()
            rule.mainClock.advanceTimeBy(400)
            rule.onAllNodesWithTag("dockIndicator").assertCountEquals(1)
            rule.onDockTab(1).assertIsSelected()
            rule.mainClock.autoAdvance=true
        }
    }
    @Test fun splitHalvesRoundIndependentlyOnPressAndRecoverOnCancel() {
        var appearance by mutableStateOf("深色")
        var motion by mutableStateOf(true)
        rule.setContent {
            val settings=Settings(style=AppStyle.MATERIAL,appearance=appearance,dynamicColor=false)
            QianZongTheme(settings) {
                CompositionLocalProvider(LocalMotionEnabled provides motion) {
                    Box(Modifier.fillMaxSize().background(Color.White)) {
                        AppBottomDock(0,{},{},settings,rememberLayerBackdrop(),false,Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
        fun corner(tag:String,inset:Float=2f):Color {
            val pixels=rule.onNodeWithTag(tag).captureToImage().toPixelMap()
            val scale=pixels.height/52f
            val x=if(tag=="dockCapsule") pixels.width-(inset*scale).toInt() else (inset*scale).toInt()
            return pixels[x,(inset*scale).toInt()]
        }
        fun save(name:String) {
            val dir=java.io.File(rule.activity.getExternalFilesDir(null),"dock-0.1.18").apply {mkdirs()}
            java.io.File(dir,name+".png").outputStream().use {
                rule.onNodeWithTag("bottomDock").captureToImage().asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)
            }
        }
        listOf("浅色","深色").forEach {mode ->
            rule.runOnIdle {appearance=mode}
            rule.waitForIdle()
            rule.mainClock.autoAdvance=false
            save("split-${mode}-rest")
            listOf("dockCapsule" to "tab1","addEntry" to "addEntry").forEach {(half,target) ->
                val other=if(half=="dockCapsule") "addEntry" else "dockCapsule"
                val rest=corner(half);val otherRest=corner(other)
                val insetRest=corner(half,6f)
                rule.onNodeWithTag(target).performTouchInput {down(center)}
                rule.mainClock.advanceTimeBy(80)
                save("split-${mode}-${half}-transition")
                rule.mainClock.advanceTimeBy(160)
                assertTrue("$half must round its own inner corners",colorDistance(rest,corner(half))>.12f)
                assertTrue("$half must keep its pressed corner subtle",colorDistance(insetRest,corner(half,6f))<.06f)
                assertTrue("$half must not deform the other half",colorDistance(otherRest,corner(other))<.06f)
                save("split-${mode}-${half}-pressed")
                rule.onNodeWithTag(target).performTouchInput {cancel()}
                rule.mainClock.advanceTimeBy(400)
                save("split-${mode}-${half}-released")
                assertTrue("$half must restore on cancel",colorDistance(rest,corner(half))<.06f)
            }
            rule.mainClock.autoAdvance=true
        }
        rule.runOnIdle {motion=false}
        val rest=corner("addEntry")
        rule.onNodeWithTag("addEntry").performTouchInput {down(center)}
        rule.mainClock.advanceTimeBy(250)
        assertTrue("reduced motion must keep a stable outline without a pressed tint",colorDistance(rest,corner("addEntry"))<.06f)
        rule.onNodeWithTag("addEntry").performTouchInput {cancel()}
    }
    private fun colorDistance(a:Color,b:Color)=kotlin.math.abs(a.red-b.red)+kotlin.math.abs(a.green-b.green)+kotlin.math.abs(a.blue-b.blue)
}
