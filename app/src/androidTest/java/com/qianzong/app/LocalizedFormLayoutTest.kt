package com.qianzong.app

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
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class LocalizedFormLayoutTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun localizedFieldsAndChoicesStayReadableOnNarrowScreensWithLargeText() {
        var language by mutableStateOf("en")
        var style by mutableStateOf(AppStyle.MIUIX)
        var scale by mutableFloatStateOf(1f)
        var selected by mutableStateOf("calculated")
        var labels=listOf<String>()
        rule.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,scale)) {
                QianZongTheme(Settings(language=language,style=style,appearance="深色")) {
                    val tr=LocalStrings.current
                    SideEffect {labels=listOf(tr("value_direct"),tr("value_calculated"),tr("stock_symbol"),tr("stock_symbol_hint"))}
                    Surface {
                        Column(Modifier.width(320.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                            FullWidthChoices(listOf("cash" to tr("cash_assets"),"investment" to tr("investment_assets")),"investment",{})
                            AppCard {
                                AppField("VXUS",{},tr("stock_symbol"),Modifier.testTag("symbol"),supportingText=tr("stock_symbol_hint"))
                                AppButton(tr("fetch_price"),{},Modifier.fillMaxWidth())
                            }
                            FullWidthChoices(listOf("direct" to tr("value_direct"),"calculated" to tr("value_calculated")),selected,{selected=it})
                            AppField("12.34567890",{},tr("asset_quantity"),supportingText=tr("decimal_precision_hint"))
                            AppField("67.89",{},tr("asset_price","USD"),supportingText=tr("decimal_precision_hint"))
                        }
                    }
                }
            }
        }
        for(theme in AppStyle.entries) for(locale in listOf("en","zh-TW","zh-CN")) for(fontScale in listOf(1f,1.5f)) {
            rule.runOnIdle {style=theme;language=locale;scale=fontScale}
            rule.waitForIdle()
            val (direct,calculated,symbol,hint)=labels
            for(label in listOf(direct,calculated)) {
                val node=rule.onNodeWithText(label,useUnmergedTree=true).performScrollTo()
                val layouts=mutableListOf<TextLayoutResult>()
                node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) {it(layouts)}
                // Check the allocated drawing space; native centered text can report an intrinsic IntSize.
                assertTrue("$theme/$locale/$fontScale: $label ${layouts.map {"lines=${it.lineCount}, size=${it.size}, paragraph=${it.multiParagraph.width}×${it.multiParagraph.height}, left=${it.getLineLeft(0)}, right=${it.getLineRight(0)}, ellipsis=${it.isLineEllipsized(0)}"}}",
                    layouts.isNotEmpty() && layouts.all {it.lineCount==1&&!it.isLineEllipsized(0)&&it.getLineRight(0)-it.getLineLeft(0)<=it.layoutInput.constraints.maxWidth+1f&&it.multiParagraph.height<=it.layoutInput.constraints.maxHeight+1f})
            }
            rule.onNodeWithText(direct,useUnmergedTree=true).performScrollTo().performClick()
            rule.runOnIdle {assertEquals("direct",selected)}
            rule.onNodeWithText(calculated,useUnmergedTree=true).performScrollTo().performClick()
            rule.runOnIdle {assertEquals("calculated",selected)}
            rule.onNodeWithTag("symbol").performScrollTo().assertTextContains("VXUS")
            val field=rule.onNodeWithTag("symbol").getUnclippedBoundsInRoot()
            val help=rule.onNodeWithText(hint,useUnmergedTree=true).getUnclippedBoundsInRoot()
            assertTrue("Examples must sit below the input",help.top>=field.bottom)
            val layouts=mutableListOf<TextLayoutResult>()
            rule.onNodeWithText(symbol,useUnmergedTree=true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {it(layouts)}
            assertTrue(layouts.isNotEmpty() && layouts.all {it.lineCount==1})
            if(theme==AppStyle.MIUIX && locale=="en") {
                val instrumentation=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                val dir=java.io.File(instrumentation.targetContext.getExternalFilesDir(null),"localized-layout").apply {mkdirs()}
                val bitmap=instrumentation.uiAutomation.takeScreenshot()
                try {java.io.File(dir,"en-$fontScale.png").outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}} finally {bitmap.recycle()}
            }
        }
    }
}
