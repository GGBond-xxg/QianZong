package com.qianzong.app

import com.qianzong.app.ui.parseCalendarDate
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CalendarInputTest {
    @Test fun validatesLeapDaysAndRejectsMalformedDates() {
        assertEquals(LocalDate.of(2024,2,29),parseCalendarDate("2024-02-29"))
        for(value in listOf("2023-02-29","2026-04-31","2026-13-01","2026-1-01","0000-01-01","", "2026-11-23abc")) assertNull(value,parseCalendarDate(value))
    }
}
