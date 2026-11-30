package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.qianzong.app.data.Settings
import com.qianzong.app.data.ThemeColor
import com.qianzong.app.ui.QianZongTheme
import com.qianzong.app.ui.financialExpenseColor
import com.qianzong.app.ui.financialIncomeColor
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MaterialContrastTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)
    @Test fun materialTextHasReadableContrastForEverySeedAndWallpaperMode() {
        val settings=mutableStateOf(Settings(dynamicColor=false))
        var pairs=emptyList<Pair<Color,Color>>()
        var surfaceDifference=0f
        rule.setContent {
            QianZongTheme(settings.value) {
                val c=MaterialTheme.colorScheme
                val income=financialIncomeColor();val expense=financialExpenseColor()
                SideEffect {
                    pairs=listOf(c.onSurface to c.surface,c.onSurfaceVariant to c.surface,
                        c.onPrimaryContainer to c.primaryContainer,income to c.surface,expense to c.surface)
                    surfaceDifference=kotlin.math.abs(c.surface.luminance()-c.background.luminance())
                }
                Text("Portfolio")
            }
        }
        listOf("浅色","深色").forEach {mode ->
            (ThemeColor.entries.map {it.name to false}+listOf("GREEN" to true)).forEach {(seed,dynamic) ->
                rule.runOnIdle {settings.value=settings.value.copy(appearance=mode,themeColor=seed,dynamicColor=dynamic)}
                rule.runOnIdle {
                    pairs.forEach {(text,background) ->
                        val a=text.luminance();val b=background.luminance()
                        val ratio=(maxOf(a,b)+.05f)/(minOf(a,b)+.05f)
                        assertTrue("$mode $seed dynamic=$dynamic contrast=$ratio",ratio>=4.5f)
                    }
                    assertTrue("Cards blend into page",surfaceDifference>.01f)
                }
            }
        }
    }
}
