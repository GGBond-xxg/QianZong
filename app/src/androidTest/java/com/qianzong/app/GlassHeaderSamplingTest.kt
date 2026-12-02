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
        rule.setContent {QianZongTheme(Settings(style=AppStyle.MIUIX,appearance="深色",dynamicColor=false)) {
            ThemeCanvas(Modifier.fillMaxSize()) {
                PageChromeLayout(rememberPageChromeState(),Modifier.fillMaxSize(),header={AppPageHeader("账本")}) {
                    Canvas(Modifier.fillMaxSize()) {drawRect(if(green) Color.Green else Color.Red)}
                }
            }
        }}
        rule.waitForIdle()
        var p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
        val top=p[(p.width*.8f).toInt(),(p.height*.2f).toInt()]
        val bottom=p[(p.width*.8f).toInt(),(p.height*.97f).toInt()]
        assertTrue("Lower edge reveals more actual content",bottom.red>top.red+.4f)
        rule.onNodeWithTag("pageTitle").assertIsDisplayed()
        rule.runOnIdle {green=true}
        rule.waitForIdle()
        p=rule.onNodeWithTag("pageHeader").captureToImage().toPixelMap()
        val updated=p[(p.width*.8f).toInt(),(p.height*.97f).toInt()]
        assertTrue("MIUIX backdrop follows content",updated.green>updated.red+.4f)
    }
}
