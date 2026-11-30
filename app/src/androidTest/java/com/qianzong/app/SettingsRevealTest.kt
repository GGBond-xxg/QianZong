package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class SettingsRevealTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun followingSectionMovesThroughIntermediatePositionsOnExpandAndCollapseInAllThemes() {
        var visible by mutableStateOf(false)
        var style by mutableStateOf(AppStyle.MATERIAL)
        rule.setContent {QianZongTheme(Settings(style=style,appearance="深色")) {
            ThemeCanvas {Column(Modifier.fillMaxWidth().padding(24.dp)) {
                SettingsReveal(visible) {
                    SettingsSection("Automatic quotes") {row {Box(Modifier.height(120.dp).testTag("options")) {Text("Interval · 30min")}}}
                }
                Text("About",Modifier.testTag("afterReveal"))
            }}
        }}
        fun position()=rule.onNodeWithTag("afterReveal").getUnclippedBoundsInRoot().top.value
        AppStyle.entries.forEach {s ->
            rule.runOnIdle {style=s}
            rule.mainClock.autoAdvance=false
            val closed=position()
            rule.runOnIdle {visible=true}
            rule.mainClock.advanceTimeByFrame()
            rule.mainClock.advanceTimeBy(80)
            val opening=position()
            rule.mainClock.advanceTimeBy(400)
            val open=position()
            assertTrue("Expand must move through an intermediate height: $s",opening>closed && opening<open)
            rule.runOnIdle {visible=false}
            rule.mainClock.advanceTimeByFrame()
            rule.mainClock.advanceTimeBy(80)
            val closing=position()
            assertTrue("Collapse must move through an intermediate height: $s",closing>closed && closing<open)
            rule.mainClock.advanceTimeBy(300)
            assertEquals(closed,position(),1f)
            rule.onNodeWithTag("options").assertDoesNotExist()
            rule.mainClock.autoAdvance=true
        }
    }
}
