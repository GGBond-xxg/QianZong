package com.qianzong.app
import com.qianzong.app.data.*
import com.qianzong.app.data.Period
import org.junit.Assert.*
import org.junit.Test
import java.time.*
class PeriodTest {
    @Test fun weekCrossesYear() { assertEquals(DateRange(LocalDate.parse("2025-12-29"),LocalDate.parse("2026-01-05")), periodRange(LocalDate.parse("2026-01-01"),Period.WEEK)) }
    @Test fun leapMonth() { assertEquals(LocalDate.parse("2024-03-01"),periodRange(LocalDate.parse("2024-02-29"),Period.MONTH).end) }
    @Test fun halfOpenDayAndTimezone() { val r=periodRange(LocalDate.parse("2026-11-23"),Period.DAY); val z=ZoneId.of("Asia/Singapore"); assertTrue(r.contains(Instant.parse("2026-11-22T16:00:00Z").toEpochMilli(),z)); assertFalse(r.contains(Instant.parse("2026-11-23T16:00:00Z").toEpochMilli(),z)) }
}
