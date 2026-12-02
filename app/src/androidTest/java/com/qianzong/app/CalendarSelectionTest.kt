package com.qianzong.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.lifecycle.ViewModelStore
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.ZoneId
import java.time.YearMonth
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

    @Test fun calendarPeriodsFilterIndependentlyInAllThemes() {
        val db="calendar-ui-${System.nanoTime()}.db"
        LedgerStore(rule.activity,db).use {it.save(it.settings().copy(language="en",refreshOnOpen=false,dynamicColor=false))}
        val vm=LedgerViewModel(rule.activity.application,db)
        val owner=ViewModelStore().apply {put("vm",vm)}
        val restoration=StateRestorationTester(rule)
        try {
        restoration.setContent {QianZongApp(vm)}
        rule.waitUntil(5000) {!vm.state.value.loading}
        runBlocking {
            listOf("Leap day entry" to "2024-02-29","March entry" to "2024-03-01").forEach {(name,date)->
                vm.save(Entry(id=name,income=false,amount=100,currency="CNY",rate=100000000,baseAmount=100,category="吃饭",
                    time=LocalDate.parse(date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),note=name))
            }
        }
        for(theme in AppStyle.entries) {
            runBlocking {vm.settings(vm.state.value.settings.copy(style=theme))}
            rule.waitForIdle()
            chooseDate("2024-02-29",Period.DAY)
            rule.onNodeWithText("Leap day entry").assertExists()
            rule.onNodeWithText("March entry").assertDoesNotExist()
            if(theme==AppStyle.MATERIAL) {
                restoration.emulateSavedInstanceStateRestore()
                rule.onNodeWithTag("ledgerDateFilter").assertTextContains("2024-02-29",substring=true)
            }
            rule.onNodeWithContentDescription("Statistics").performClick()
            rule.onNodeWithTag("statisticsRange").assertTextEquals(YearMonth.now().toString())
            if(theme==AppStyle.GLASS) {
                val calendar=rule.onNodeWithTag("pageCalendar").getUnclippedBoundsInRoot()
                val settings=rule.onNodeWithTag("pageSettings").getUnclippedBoundsInRoot()
                assertTrue("Glass header buttons need visible spacing",settings.left.value-calendar.right.value>=11.5f)
            }
            rule.onNodeWithTag("statisticsPeriod").assertDoesNotExist()
            chooseDate("2024-02-29",Period.MONTH)
            rule.onNodeWithTag("statisticsRange").assertTextEquals("2024-02")
            rule.onNodeWithTag("statisticsDate").assertDoesNotExist()
            rule.onNodeWithTag("pageCalendar").performClick()
            rule.onNodeWithTag("calendarEntry-2024-02",useUnmergedTree=true).assertExists()
            rule.onNodeWithTag("calendarEntry-2024-04",useUnmergedTree=true).assertDoesNotExist()
            rule.onNodeWithTag("calendarPeriod-WEEK").performClick()
            rule.onNodeWithTag("confirmDate").performClick()
            rule.onNodeWithTag("statisticsRange").assertTextEquals("2024-02-26 — 2024-03-03")
            changePeriod(Period.DAY)
            rule.onNodeWithTag("statisticsRange").assertTextEquals("2024-02-29")
            rule.onNodeWithTag("pageCalendar").performClick()
            rule.onNodeWithTag("calendarDay-2024-02-15").performClick()
            rule.onNodeWithTag("confirmDate").performClick()
            rule.onNodeWithTag("statisticsRange").assertTextEquals("2024-02-15")
            changePeriod(Period.YEAR)
            rule.onNodeWithTag("statisticsRange").assertTextEquals("2024")
            rule.onNodeWithContentDescription("Ledger").performClick()
            rule.onNodeWithTag("ledgerDateFilter").assertTextContains("2024-02-29",substring=true)
            rule.onNodeWithText("March entry").assertDoesNotExist()
            changePeriod(Period.WEEK)
            rule.onNodeWithText("Leap day entry").assertExists()
            rule.onNodeWithText("March entry").assertExists()
            rule.onNodeWithTag("ledgerDateFilter").assertTextContains("2024-02-26 — 2024-03-03",substring=true)
            rule.onNodeWithTag("pageCalendar").performClick()
            (0..6).forEach {offset->rule.onNodeWithTag("calendarDay-${LocalDate.of(2024,2,26).plusDays(offset.toLong())}").assertIsSelected()}
            rule.onNodeWithTag("calendarEntry-2024-02-29",useUnmergedTree=true).assertExists()
            rule.onNodeWithTag("calendarEntry-2024-03-01",useUnmergedTree=true).assertExists()
            rule.onNodeWithTag("calendarEntry-2024-02-28",useUnmergedTree=true).assertDoesNotExist()
            snapshot("${theme.name}-week")
            rule.onNodeWithTag("calendarPeriod-MONTH").performClick()
            rule.onNodeWithTag("calendarMonth-2024-03").performClick()
            snapshot("${theme.name}-month")
            rule.onNodeWithTag("confirmDate").performClick()
            rule.onNodeWithText("Leap day entry").assertDoesNotExist()
            rule.onNodeWithText("March entry").assertExists()
            rule.onNodeWithTag("pageCalendar").assertTextContains("M",substring=true)
            rule.onNodeWithTag("pageCalendar").performClick()
            rule.onNodeWithTag("calendarPeriod-YEAR").performClick()
            rule.onNodeWithTag("calendarYear-2024").performClick()
            rule.onNodeWithTag("calendarEntry-2024",useUnmergedTree=true).assertExists()
            rule.onNodeWithTag("calendarEntry-2025",useUnmergedTree=true).assertDoesNotExist()
            snapshot("${theme.name}-year")
            rule.onNodeWithTag("confirmDate").performClick()
            rule.onNodeWithText("Leap day entry").assertExists()
            rule.onNodeWithText("March entry").assertExists()
            chooseDate("2024-02-28",Period.DAY)
            rule.onNodeWithText("Leap day entry").assertDoesNotExist()
            rule.onNodeWithTag("pageCalendar").performClick()
            snapshot("${theme.name}-calendar")
            rule.onNodeWithTag("resetCalendar").assertTextContains("All entries",substring=true).performClick()
            rule.onNodeWithTag("ledgerDateFilter").assertDoesNotExist()
            rule.onNodeWithText("Leap day entry").assertExists()
            rule.onNodeWithText("March entry").assertExists()
            if(theme==AppStyle.MATERIAL) {
                rule.onNodeWithText("Search / filter").performClick()
                rule.onNodeWithTag("ledgerDateStart").performScrollTo().performTextReplacement("2024-03-01")
                rule.onNodeWithTag("ledgerDateEnd").performScrollTo().performTextReplacement("2024-03-01")
                rule.onNodeWithText("Hide filters").performScrollTo().performClick()
                rule.onNodeWithText("Leap day entry").assertDoesNotExist()
                rule.onNodeWithText("March entry").assertExists()
                rule.onNodeWithTag("pageCalendar").performClick()
                rule.onNodeWithTag("resetCalendar").performClick()
                rule.onNodeWithText("Leap day entry").assertExists()
                rule.onNodeWithText("March entry").assertExists()
            }
            rule.onNodeWithContentDescription("Statistics").performClick()
            rule.onNodeWithTag("statisticsRange").assertTextEquals("2024")
            rule.onNodeWithTag("pageCalendar").performClick()
            rule.onNodeWithTag("resetCalendar").performClick()
            rule.onNodeWithTag("statisticsRange").assertTextEquals(YearMonth.now().toString())
            snapshot("${theme.name}-statistics")
            rule.onNodeWithContentDescription("Ledger").performClick()
            chooseDate("2025-06-30",Period.DAY)
            rule.onNodeWithTag("pageCalendar").performClick()
            rule.onNodeWithTag("calendarDay-2025-06-01").assertIsDisplayed()
            rule.onNodeWithTag("calendarDay-2025-06-30").assertIsDisplayed()
            snapshot("${theme.name}-six-rows")
            rule.onNodeWithTag("resetCalendar").performClick()
            rule.onNodeWithContentDescription("Assets").performClick()
            rule.onNodeWithTag("pageCalendar").assertDoesNotExist()
            rule.onNodeWithContentDescription("Ledger").performClick()
        }
        runBlocking {vm.settings(vm.state.value.settings.copy(language="zh-CN"))}
        rule.waitForIdle()
        rule.onNodeWithTag("pageCalendar").assertTextContains("月",substring=true)
        rule.onNodeWithTag("pageCalendar").performClick()
        Period.entries.forEach {period->rule.onNodeWithTag("calendarPeriod-${period.name}").assertTextContains(period.label,substring=true)}
        snapshot("GLASS-chinese-month")
        rule.onNodeWithTag("calendarPeriod-DAY").performClick()
        rule.onNodeWithTag("confirmDate").performClick()
        rule.onNodeWithTag("pageCalendar").assertTextContains("日",substring=true)
        } finally {rule.runOnIdle {owner.clear()};rule.activity.deleteDatabase(db)}
    }

    @Test fun miuixOutsideDismissWaitsForExitAnimation() {
        var show by mutableStateOf(true)
        var dismissed=0
        rule.setContent {QianZongTheme(Settings(style=AppStyle.MIUIX)) {
            AppDatePicker(show,LocalDate.of(2024,2,29),{dismissed++;show=false}) {}
        }}
        rule.waitForIdle()
        rule.mainClock.autoAdvance=false
        try {
            val automation=InstrumentationRegistry.getInstrumentation().uiAutomation
            val now=android.os.SystemClock.uptimeMillis()
            val x=rule.activity.resources.displayMetrics.widthPixels/2f
            listOf(android.view.MotionEvent.ACTION_DOWN,android.view.MotionEvent.ACTION_UP).forEach {action->
                val event=android.view.MotionEvent.obtain(now,now+if(action==android.view.MotionEvent.ACTION_UP) 20 else 0,action,x,140f,0)
                event.source=android.view.InputDevice.SOURCE_TOUCHSCREEN
                automation.injectInputEvent(event,true);event.recycle()
            }
            rule.mainClock.advanceTimeBy(80)
            rule.runOnIdle {assertEquals("Caller must stay mounted during exit",0,dismissed)}
            rule.mainClock.advanceTimeBy(2000)
            rule.runOnIdle {assertEquals(1,dismissed);assertFalse(show)}
        } finally {rule.mainClock.autoAdvance=true}
    }

    private fun changePeriod(period:Period) {
        rule.onNodeWithTag("pageCalendar").performClick()
        rule.onNodeWithTag("calendarPeriod-${period.name}").performClick()
        rule.onNodeWithTag("confirmDate").performClick()
    }

    private fun chooseDate(date:String,period:Period=Period.DAY) {
        rule.onNodeWithTag("pageCalendar").performClick()
        rule.onNodeWithTag("calendarPeriod-${period.name}").performClick()
        rule.onNodeWithTag("dateInputToggle").performClick()
        rule.onNodeWithTag("dateInput").performTextReplacement(date)
        rule.onNodeWithTag("confirmDate").performClick()
    }

    private fun snapshot(name:String) {
        rule.waitForIdle()
        android.os.SystemClock.sleep(500)
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"calendar-update").apply {mkdirs()}
        instrumentation.uiAutomation.takeScreenshot().let {bitmap->
            File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
    }
}
