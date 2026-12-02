package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class GlassHeaderSamplingTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun headerBlursLiveContentInBothModesAndUsesNeutralFallback() {
        var dark by mutableStateOf(true)
        var green by mutableStateOf(false)
        var effects by mutableStateOf(true)
        var statusBarTop=Dp.Unspecified
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS,appearance=if(dark) "深色" else "浅色",effects=effects,blur=12f)) {
            statusBarTop=WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            ThemeCanvas(Modifier.fillMaxSize()) {
                PageChromeLayout(rememberPageChromeState(),Modifier.fillMaxSize(),header={AppPageHeader("Glass")}) {
                    Canvas(Modifier.fillMaxSize()) {
                        val stripe=4.dp.toPx()
                        for(i in 0..(size.width/stripe).toInt()) drawRect(
                            if(i%2==0) {if(green) Color.Green else Color.Red} else Color.Blue,
                            Offset(i*stripe,0f),Size(stripe,size.height))
                    }
                }
            }
        }}
        for(mode in listOf(true,false)) {
            rule.runOnIdle {dark=mode;effects=true;green=false}
            rule.waitForIdle()
            val bounds=rule.onNodeWithTag("pageHeader").getUnclippedBoundsInRoot()
            assertEquals("Material begins at the physical top",0f,bounds.top.value,.5f)
            assertEquals("Material includes the status bar",(PageHeaderHeight+statusBarTop).value,(bounds.bottom-bounds.top).value,.5f)
            var p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
            val statusY=(p.height*statusBarTop.value/(bounds.bottom-bounds.top).value/2).toInt()
            val status=p[(p.width*.75f).toInt(),statusY]
            assertTrue("Status area also blurs the live content",status.red>.2f && status.blue>.2f)
            var c=p[(p.width*.75f).toInt(),p.height/2]
            assertTrue("Header must blur both stripe colors, dark=$mode",c.red>.2f && c.blue>.2f)
            val oldRed=c.red
            rule.runOnIdle {green=true}
            rule.waitForIdle()
            p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
            c=p[(p.width*.75f).toInt(),p.height/2]
            assertTrue("Live content must update the glass sample",c.green>c.red+.12f && c.red<oldRed-.12f)
            val updatedStatus=p[(p.width*.75f).toInt(),statusY]
            assertTrue("Status area must update with the title",updatedStatus.green>updatedStatus.red+.12f)
            rule.runOnIdle {effects=false}
            rule.waitForIdle()
            p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
            c=p[(p.width*.75f).toInt(),p.height/2]
            assertTrue("Effects-off surface is neutral and readable",kotlin.math.abs(c.green-c.red)<.03f)
        }
    }

    @Test fun miuixBackdropFadesIntoContentWithoutFadingTitle() {
        var green by mutableStateOf(false)
        var dark by mutableStateOf(true)
        var surface=Color.Unspecified
        rule.setContent {QianZongTheme(Settings(style=AppStyle.MIUIX,appearance=if(dark) "深色" else "浅色",dynamicColor=false)) {
            surface=MaterialTheme.colorScheme.background
            ThemeCanvas(Modifier.fillMaxSize()) {
                PageChromeLayout(rememberPageChromeState(),Modifier.fillMaxSize(),header={AppPageHeader("账本")}) {
                    Canvas(Modifier.fillMaxSize()) {drawRect(if(green) Color.Green else Color.Red)}
                }
            }
        }}
        for(mode in listOf(true,false)) {
            rule.runOnIdle {dark=mode;green=false}
            rule.waitForIdle()
            var p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
            // Keep the status region solid in both modes and the dark title opaque.
            for(y in if(mode) listOf(.2f,.8f) else listOf(.2f,.4f)) {
                val c=p[(p.width*.8f).toInt(),(p.height*y).toInt()]
                val difference=maxOf(kotlin.math.abs(c.red-surface.red),
                    kotlin.math.abs(c.green-surface.green),kotlin.math.abs(c.blue-surface.blue))
                assertTrue("MIUIX title stays nearly opaque, dark=$mode, y=$y",difference<.055f)
            }
            if(!mode) {
                val transition=p[(p.width*.8f).toInt(),(p.height*.8f).toInt()]
                assertTrue("Light MIUIX has a broader gradual transition",
                    transition.red-transition.green in .2f.. .8f)
            }
            val bottom=p[(p.width*.8f).toInt(),(p.height*.97f).toInt()]
            assertTrue("Lower edge still blends into red content",bottom.red>bottom.green+.4f)
            rule.onNodeWithTag("pageTitle").assertIsDisplayed()
            rule.runOnIdle {green=true}
            rule.waitForIdle()
            p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
            val updated=p[(p.width*.8f).toInt(),(p.height*.97f).toInt()]
            assertTrue("MIUIX lower edge follows content",updated.green>updated.red+.4f)
        }
    }
}
