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

class CompactTradeLayoutTest {
    private val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun fieldsAndDatesRemainReadableAcrossStylesLanguagesAndTextSizes() {
        var style by mutableStateOf(AppStyle.MATERIAL)
        var language by mutableStateOf("zh-CN")
        var width by mutableIntStateOf(400)
        var fontScale by mutableFloatStateOf(1f)
        rule.setContent {
            val density=LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density,fontScale)) {
                QianZongTheme(Settings(style=style,language=language,dynamicColor=false)) {
                    Surface {
                        Column(Modifier.width(width.dp).fillMaxHeight().verticalScroll(rememberScrollState()).padding(24.dp)) {
                            val tr=LocalStrings.current
                            CompactFormRow({AppField("1000",{},tr("trade_buy_quantity"),it.testTag("layoutQuantity"))},
                                {AppField("1.01234567",{},tr("trade_price_short"),it.testTag("layoutPrice"))})
                            DateTimeControls(1796841600000L,{},compact=true)
                        }
                    }
                }
            }
        }
        for(theme in AppStyle.entries) for(locale in listOf("zh-CN","zh-TW","en")) for(scenario in listOf(400 to 1f,320 to 1f,400 to 1.5f)) {
            rule.runOnIdle {style=theme;language=locale;width=scenario.first;fontScale=scenario.second}
            val quantity=rule.onNodeWithTag("layoutQuantity").getUnclippedBoundsInRoot()
            val price=rule.onNodeWithTag("layoutPrice").getUnclippedBoundsInRoot()
            if(scenario==400 to 1f) assertEquals(quantity.top.value,price.top.value,1f)
            else assertTrue("Narrow or large-text fields should stack: $theme/$locale/$scenario",price.top>=quantity.bottom)
            val layouts=mutableListOf<TextLayoutResult>()
            rule.onNodeWithTag("tradeDateValue",useUnmergedTree=true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {it(layouts)}
            assertTrue("Date clipped: $theme/$locale/$scenario",layouts.isNotEmpty() && layouts.all {it.lineCount==1&&!it.isLineEllipsized(0)&&it.getLineRight(0)<=it.layoutInput.constraints.maxWidth+1f})
        }
    }
}
