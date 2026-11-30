package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.qianzong.app.data.*
import com.qianzong.app.ui.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class CalendarSelectionTest {
    val rule=createAndroidComposeRule<ComponentActivity>()
    @get:Rule val chain:org.junit.rules.TestRule=org.junit.rules.RuleChain.outerRule(ForegroundActivityRule()).around(rule)

    @Test fun circularGlassDatesHaveGapsAndManualInputIsValidated() {
        var show by mutableStateOf(true)
        var selected=LocalDate.of(2026,11,23)
        rule.setContent {QianZongTheme(Settings(style=AppStyle.GLASS)) {ThemeCanvas(Modifier.fillMaxSize()) {
            AppDatePicker(show,selected,{show=false}) {selected=it;show=false}
        }}}
        val one=rule.onNodeWithTag("calendarDay-2026-11-09").getUnclippedBoundsInRoot()
        val next=rule.onNodeWithTag("calendarDay-2026-11-16").getUnclippedBoundsInRoot()
        assertEquals(one.right.value-one.left.value,one.bottom.value-one.top.value,.5f)
        assertTrue("Rows need visible space between circles",next.top.value-one.bottom.value>=8f)
        rule.onNodeWithTag("dateInputToggle").performClick()
        rule.onNodeWithTag("dateInput").performTextReplacement("2023-02-29")
        rule.onNodeWithTag("confirmDate").assertIsNotEnabled()
        rule.onNodeWithTag("dateInput").performTextReplacement("2024-02-29")
        rule.onNodeWithTag("dateInputToggle").performClick()
        rule.onNodeWithTag("calendarDay-2024-02-29").assertIsSelected()
        rule.onNodeWithTag("confirmDate").performClick()
        rule.runOnIdle {assertEquals(LocalDate.of(2024,2,29),selected);assertFalse(show)}
    }

    @Test fun statisticsDropdownAndDateSelectionWorkInAllThemes() {
        var style by mutableStateOf(AppStyle.MATERIAL)
        rule.setContent {QianZongTheme(Settings(style=style)) {ThemeCanvas(Modifier.fillMaxSize()) {
            StatisticsScreen(LedgerState(settings=Settings(style=style),loading=false))
        }}}
        for(theme in AppStyle.entries) {
            rule.runOnIdle {style=theme}
            rule.onNodeWithTag("statisticsPeriod").performClick()
            rule.onNodeWithText("Month",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("statisticsDate").performClick()
            rule.onNodeWithTag("dateInputToggle").performClick()
            rule.onNodeWithTag("dateInput").performTextReplacement("2024-02-29")
            rule.onNodeWithTag("confirmDate").performClick()
            rule.onNodeWithTag("statisticsDate").assertTextContains("2024-02")
            rule.onNodeWithTag("statisticsPeriod").performClick()
            rule.onNodeWithText("Day",useUnmergedTree=true).performClick()
            rule.onNodeWithTag("statisticsDate").assertTextContains("2024-02-29")
            rule.onNodeWithTag("statisticsDate").performClick()
            rule.onNodeWithTag("calendarDay-2024-02-15").performClick()
            rule.onNodeWithTag("confirmDate").performClick()
            rule.onNodeWithTag("statisticsDate").assertTextContains("2024-02-15")
        }
    }
}
