package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

/** Requires Android 13+ optics. Compiled offline; run with the next connected device. */
class GlassElasticDockTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    private fun value(key:SemanticsPropertyKey<Float>)=rule.onNodeWithTag("dockIndicator").fetchSemanticsNode().config[key]

    @Test fun magnifyingLensActuallyRefractsIconPixelsInBothModes() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT>=33)
        var dark by mutableStateOf(false)
        rule.setContent {
            val settings=Settings(style=AppStyle.GLASS,appearance=if(dark) "深色" else "浅色",blur=6f)
            QianZongTheme(settings) {
                val backdrop=rememberLayerBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.fillMaxSize().layerBackdrop(backdrop).background(if(dark) Color.Black else Color.White))
                    AppBottomDock(0,{},{},settings,backdrop,false,Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        listOf(false,true).forEach {mode->
            rule.runOnIdle {dark=mode};rule.waitForIdle()
            val rest=rule.onNodeWithTag("dockCapsule").captureToImage()
            save(rest,"${if(mode) "dark" else "light"}-rest")
            rule.mainClock.autoAdvance=false
            rule.onNodeWithTag("dockCapsule").performTouchInput {down(Offset(width/6f,height/2f))}
            rule.mainClock.advanceTimeBy(400)
            val pressed=rule.onNodeWithTag("dockCapsule").captureToImage()
            save(pressed,"${if(mode) "dark" else "light"}-pressed")
            val restHeight=blueHeight(rest)
            val pressedHeight=blueHeight(pressed)
            assertTrue("missing magnification/refraction: dark=$mode rest=$restHeight pressed=$pressedHeight",pressedHeight>restHeight*1.25f)
            rule.onNodeWithTag("dockCapsule").performTouchInput {moveTo(Offset(width/2f,height/2f),120)}
            rule.mainClock.advanceTimeBy(160)
            val dragged=rule.onNodeWithTag("dockCapsule").captureToImage()
            save(dragged,"${if(mode) "dark" else "light"}-drag")
            val pixels=dragged.toPixelMap()
            var staleBlue=0
            for(y in 0 until pixels.height) for(x in 0 until pixels.width/3) {
                val c=pixels[x,y]
                if(c.blue>c.red+.25f && c.blue>c.green+.1f && c.green>.2f) staleBlue++
            }
            assertTrue("blue selection must travel with the lens, not stay on the previous tab",staleBlue<10)
            rule.onNodeWithTag("dockCapsule").performTouchInput {cancel()}
            rule.mainClock.autoAdvance=true
        }
    }

    private fun blueHeight(image:ImageBitmap):Int {
        val pixels=image.toPixelMap()
        val ys=mutableListOf<Int>()
        for(y in 0 until pixels.height) for(x in 0 until pixels.width/3) {
            val c=pixels[x,y]
            if(c.blue>c.red+.25f && c.blue>c.green+.1f && c.green>.2f) ys.add(y)
        }
        assertTrue("selected icon must be present",ys.isNotEmpty())
        return ys.max()-ys.min()+1
    }

    private fun save(image:ImageBitmap,name:String) {
        val folder=java.io.File(rule.activity.getExternalFilesDir(null),"glass-port-validation").apply {mkdirs()}
        java.io.File(folder,"$name.png").outputStream().use {image.asAndroidBitmap().compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    }

    @Test fun lensLiftsStretchesRegrabsAndReturnsToRest() {
        org.junit.Assume.assumeTrue(android.os.Build.VERSION.SDK_INT>=33)
        var selected by mutableIntStateOf(0)
        var motion by mutableStateOf(true)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS)) {
            CompositionLocalProvider(LocalMotionEnabled provides motion) {Box(Modifier.fillMaxSize()) {
                AppBottomDock(selected,{selected=it},{},Settings(style=AppStyle.GLASS),rememberLayerBackdrop(),false,Modifier.align(Alignment.BottomCenter))
            }}
        }}
        rule.mainClock.autoAdvance=false
        rule.onNodeWithTag("dockCapsule").performTouchInput {down(Offset(width/6f,height/2f))}
        rule.mainClock.advanceTimeBy(180)
        assertTrue(value(GlassPressKey)>.8f)
        assertTrue(value(GlassScaleXKey)>1.04f)
        rule.onNodeWithTag("dockCapsule").performTouchInput {moveTo(Offset(width*5/6f,height/2f),80)}
        rule.mainClock.advanceTimeBy(80)
        assertTrue("moving lens must stretch horizontally",value(GlassScaleXKey)>value(GlassScaleYKey))
        rule.onNodeWithTag("dockCapsule").performTouchInput {up()}
        rule.mainClock.advanceTimeBy(48)
        rule.onNodeWithTag("dockCapsule").performTouchInput {down(Offset(width*5/6f,height/2f))}
        rule.mainClock.advanceTimeBy(350)
        assertTrue("old release must not collapse a new press",value(GlassPressKey)>.9f)
        rule.onNodeWithTag("dockCapsule").performTouchInput {moveTo(Offset(width/6f,height/2f),80);cancel()}
        rule.mainClock.advanceTimeBy(1500)
        rule.runOnIdle {assertEquals(2,selected)}
        assertEquals(0f,value(GlassPressKey),.01f)
        assertEquals(1f,value(GlassScaleXKey),.01f)
        assertEquals(1f,value(GlassScaleYKey),.01f)
        rule.runOnIdle {motion=false}
        rule.mainClock.advanceTimeBy(32)
        rule.onNodeWithTag("dockCapsule").performTouchInput {down(Offset(width*5/6f,height/2f))}
        rule.mainClock.advanceTimeBy(100)
        assertFalse(rule.onNodeWithTag("dockIndicator").fetchSemanticsNode().config.contains(GlassPressKey))
        rule.onNodeWithTag("dockCapsule").performTouchInput {cancel()}
        rule.mainClock.autoAdvance=true
    }
}
