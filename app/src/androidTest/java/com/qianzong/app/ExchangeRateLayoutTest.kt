package com.qianzong.app

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

class ExchangeRateLayoutTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun rateActionsAndLongFieldLabelsStayReadable() {
        var style by mutableStateOf(AppStyle.MIUIX)
        var language by mutableStateOf("zh-CN")
        var width by mutableIntStateOf(369)
        var fontScale by mutableFloatStateOf(1f)
        var value by mutableStateOf("0.84958000")
        rule.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,fontScale),LocalCompactForms provides true) {
                QianZongTheme(Settings(style=style,language=language,dynamicColor=false)) {
                    Surface {
                        Column(Modifier.width(width.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(horizontal=20.dp,vertical=64.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            val tr=LocalStrings.current
                            ExchangeRateControl(Settings(base="CNY"),"HKD",value,true,"testedRate") {value=it}
                            CompactFormRow({AppField("1200",{},tr("transfer_amount","HKD"),it.testTag("testedAmount"))},
                                {AppField("1019.496",{},tr("transfer_received","CNY"),it.testTag("testedReceived"))})
                            AppField(value,{},tr("manual_rate","HKD","CNY"),Modifier.testTag("longRate"))
                        }
                    }
                }
            }
        }
        for(theme in AppStyle.entries) for(locale in listOf("zh-CN","zh-TW","en")) for(scenario in listOf(369 to 1f,320 to 1f,369 to 1.5f)) {
            rule.runOnIdle {style=theme;language=locale;width=scenario.first;fontScale=scenario.second;value="0.84958000"}
            val actionLayouts=mutableListOf<TextLayoutResult>()
            rule.onNodeWithTag("fetchRateLabel",useUnmergedTree=true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {it(actionLayouts)}
            assertTrue("Rate action clipped: $theme/$locale/$scenario ${actionLayouts.map {listOf(it.size,it.layoutInput.constraints,it.getLineRight(0),it.lineCount)}}",actionLayouts.isNotEmpty() && actionLayouts.all {it.lineCount==1&&!it.isLineEllipsized(0)&&it.getLineRight(0)<=it.layoutInput.constraints.maxWidth+1f})
            rule.onNodeWithTag("testedRate").assertTextContains("0.84958000")
            if(scenario==369 to 1f) {
                val field=rule.onNodeWithTag("testedRate").getUnclippedBoundsInRoot()
                val action=rule.onNodeWithTag("fetchRateLabel",useUnmergedTree=true).getUnclippedBoundsInRoot()
                assertTrue("Rate value/action misaligned: $theme/$locale ($field, $action)",kotlin.math.abs((field.top.value+field.bottom.value-action.top.value-action.bottom.value)/2)<8f)
            }
            if(theme==AppStyle.MIUIX) {
                rule.onAllNodesWithTag("externalFieldLabel",useUnmergedTree=true).fetchSemanticsNodes().forEach {label->
                    fun editors(node:androidx.compose.ui.semantics.SemanticsNode):List<androidx.compose.ui.semantics.SemanticsNode> =
                        if(node.config.contains(SemanticsActions.SetText)) listOf(node) else node.children.flatMap {editors(it)}
                    val editable=editors(label.parent!!).single()
                    assertTrue("Label overlaps value: $locale/$scenario",label.boundsInRoot.bottom<=editable.boundsInRoot.top)
                }
            }
            if(locale=="zh-CN" && scenario==369 to 1f || theme==AppStyle.MIUIX && scenario==369 to 1.5f) snapshot("${theme.name}-$locale-${scenario.second}")
        }
        rule.onNodeWithTag("testedRate").performTextReplacement("0.85")
        rule.onNodeWithTag("testedRate").assertTextContains("0.85")
    }
    private fun snapshot(name:String) {
        rule.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"exchange-rate-validation").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle()
        }
    }
}
