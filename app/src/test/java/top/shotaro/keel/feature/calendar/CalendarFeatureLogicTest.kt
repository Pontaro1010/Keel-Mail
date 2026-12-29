package top.shotaro.keel.feature.calendar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CalendarFeatureLogicTest {
    @Test
    fun yearViewLoadsWholeYearWithAdjacentDaysForSpanningEvents() {
        val range = calendarDateRange(LocalDate.of(2026, 6, 14), CalendarViewMode.YEAR)

        assertEquals(LocalDate.of(2025, 12, 31), range.startInclusive)
        assertEquals(LocalDate.of(2027, 1, 2), range.endExclusive)
    }

    @Test
    fun monthViewLoadsSelectedMonthWithAdjacentDaysForSpanningEvents() {
        val range = calendarDateRange(LocalDate.of(2026, 2, 14), CalendarViewMode.MONTH)

        assertEquals(LocalDate.of(2026, 1, 31), range.startInclusive)
        assertEquals(LocalDate.of(2026, 3, 2), range.endExclusive)
    }

    @Test
    fun dayViewLoadsSelectedDayAndAdjacentDays() {
        val range = calendarDateRange(LocalDate.of(2026, 2, 14), CalendarViewMode.DAY)

        assertEquals(LocalDate.of(2026, 2, 13), range.startInclusive)
        assertEquals(LocalDate.of(2026, 2, 16), range.endExclusive)
    }

    @Test
    fun swipesMoveByTheCurrentViewPeriod() {
        val date = LocalDate.of(2026, 1, 31)

        assertEquals(LocalDate.of(2026, 2, 1), shiftCalendarDate(date, CalendarViewMode.MONTH, forward = true))
        assertEquals(LocalDate.of(2025, 1, 1), shiftCalendarDate(date, CalendarViewMode.YEAR, forward = false))
        assertEquals(LocalDate.of(2026, 2, 1), shiftCalendarDate(date, CalendarViewMode.DAY, forward = true))
    }

    @Test
    fun reminderIsScheduledTenMinutesBeforeEvent() {
        assertEquals(20 * 60_000L, calendarReminderDelayMillis(1_800_000L, 0L))
    }

    @Test
    fun reminderForEventStartingSoonRunsImmediately() {
        assertEquals(0L, calendarReminderDelayMillis(300_000L, 0L))
    }

    @Test
    fun reminderIsUnavailableAfterEventHasStarted() {
        assertNull(calendarReminderDelayMillis(900_000L, 900_000L))
    }

    @Test
    fun allDayReminderTargetsMorningInTheLocalTimeZone() {
        val eventDate = LocalDate.of(2026, 6, 14)
        val eventBeginMillis = eventDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val zoneId = ZoneId.of("America/Los_Angeles")
        val expectedReminderTime = eventDate.atTime(9, 0).atZone(zoneId).toInstant().toEpochMilli()

        assertEquals(
            expectedReminderTime,
            calendarReminderTargetMillis(eventBeginMillis, allDay = true, zoneId = zoneId),
        )
    }
}