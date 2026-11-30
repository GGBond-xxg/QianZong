package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.*
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class GlassRecoveryTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun blurSurvivesOffscreenRepaintInBothModes() {
        var hidden by mutableStateOf(false)
        var frame by mutableIntStateOf(0)
        var dark by mutableStateOf(false)
        rule.setContent {
            val settings=Settings(style=AppStyle.GLASS,appearance=if(dark) "深色" else "浅色",blur=12f)
            QianZongTheme(settings) {
                val backdrop=rememberLayerBackdrop()
                Box(Modifier.fillMaxSize()) {
                    Canvas(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                        val stripe=4.dp.toPx()
                        for(i in 0..(size.width/stripe).toInt()) drawRect(if((i+frame)%2==0) Color.Red else Color.Blue,Offset(i*stripe,0f),Size(stripe,size.height))
                    }
                    AppBottomDock(0,{}, {},settings,backdrop,hidden,Modifier.align(Alignment.BottomCenter))
                }
            }
        }
        for(mode in listOf(false,true)) {
            rule.runOnIdle {dark=mode}
            repeat(3) {
                rule.runOnIdle {hidden=true}
                rule.waitForIdle()
                rule.runOnIdle {frame++}
                rule.waitForIdle()
                rule.runOnIdle {hidden=false}
                rule.waitForIdle()
                val pixels=rule.onNodeWithTag("dockCapsule").captureToImage().toPixelMap()
                val samples=(0..8).map {k->pixels[(pixels.width*.67).toInt()+k-4,pixels.height/2]}
                assertTrue("Glass must mix red and blue after hidden repaint, dark=$mode",samples.all {it.red>.25f && it.blue>.25f})
            }
        }
    }
}
