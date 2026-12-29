package top.shotaro.keel.feature.calendar

import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.DayOfWeek
import java.util.Locale

class CalendarEventDateTest {
    @Test
    fun monthYearOrderCanBeSelectedExplicitly() {
        val november = LocalDate.of(2026, 11, 1)

        assertEquals(
            "November 2026",
            calendarMonthTitle(november, Locale.US, CalendarMonthYearOrder.MONTH_YEAR),
        )
        assertEquals(
            "2026 November",
            calendarMonthTitle(november, Locale.US, CalendarMonthYearOrder.YEAR_MONTH),
        )
    }
    @Test
    fun automaticStartViewAdaptsToAvailableWidthAndExplicitChoiceWins() {
        assertTrue(resolveCalendarStartView(CalendarStartView.AUTO, 393) == CalendarViewMode.MONTH)
        assertTrue(resolveCalendarStartView(CalendarStartView.AUTO, 600) == CalendarViewMode.YEAR)
        assertTrue(resolveCalendarStartView(CalendarStartView.DAY, 900) == CalendarViewMode.DAY)
    }

    @Test
    fun weekStartCanFollowLocaleOrAnExplicitSundayMondayChoice() {
        assertTrue(calendarWeekStart("AUTO", Locale.US) == DayOfWeek.SUNDAY)
        assertTrue(calendarWeekStart("AUTO", Locale.UK) == DayOfWeek.MONDAY)
        assertTrue(calendarWeekStart("SUNDAY", Locale.UK) == DayOfWeek.SUNDAY)
        assertTrue(calendarWeekStart("MONDAY", Locale.US) == DayOfWeek.MONDAY)
    }

    @Test
    fun monthGridLeadingOffsetMatchesSelectedWeekStart() {
        val monthStart = LocalDate.of(2026, 12, 1)

        assertTrue(calendarLeadingDays(monthStart, DayOfWeek.MONDAY) == 1)
        assertTrue(calendarLeadingDays(monthStart, DayOfWeek.SUNDAY) == 2)
    }

    @Test
    fun allDayEventUsesUtcDateRegardlessOfNegativeTimezoneOffset() {
        val event = CalendarEvent(
            id = 1L,
            calendarId = 1L,
            title = "All day",
            begin = Instant.parse("2026-12-29T00:00:00Z").toEpochMilli(),
            end = Instant.parse("2026-12-30T00:00:00Z").toEpochMilli(),
            location = null,
            allDay = true,
        )
        val newYork = ZoneId.of("America/New_York")

        assertFalse(eventOccursOnDate(event, LocalDate.of(2026, 12, 28), newYork))
        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 29), newYork))
        assertFalse(eventOccursOnDate(event, LocalDate.of(2026, 12, 30), newYork))
    }

    @Test
    fun multiDayAllDayEventAppearsOnEveryIncludedDayInTokyo() {
        val event = CalendarEvent(
            id = 2L,
            calendarId = 1L,
            title = "Trip",
            begin = Instant.parse("2026-12-29T00:00:00Z").toEpochMilli(),
            end = Instant.parse("2027-01-01T00:00:00Z").toEpochMilli(),
            location = null,
            allDay = true,
        )
        val tokyo = ZoneId.of("Asia/Tokyo")

        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 29), tokyo))
        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 30), tokyo))
        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 31), tokyo))
        assertFalse(eventOccursOnDate(event, LocalDate.of(2027, 1, 1), tokyo))
    }

    @Test
    fun timedEventHandlesExactMidnightEndAsExclusive() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val event = CalendarEvent(
            id = 3L,
            calendarId = 1L,
            title = "Late event",
            begin = LocalDate.of(2026, 12, 29).atTime(22, 0).atZone(tokyo).toInstant().toEpochMilli(),
            end = LocalDate.of(2026, 12, 30).atStartOfDay(tokyo).toInstant().toEpochMilli(),
            location = null,
            allDay = false,
        )

        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 29), tokyo))
        assertFalse(eventOccursOnDate(event, LocalDate.of(2026, 12, 30), tokyo))
    }

    @Test
    fun multiDayTimedEventAppearsOnBothDays() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val event = CalendarEvent(
            id = 4L,
            calendarId = 1L,
            title = "Overnight",
            begin = LocalDate.of(2026, 12, 29).atTime(23, 0).atZone(tokyo).toInstant().toEpochMilli(),
            end = LocalDate.of(2026, 12, 30).atTime(2, 0).atZone(tokyo).toInstant().toEpochMilli(),
            location = null,
            allDay = false,
        )

        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 29), tokyo))
        assertTrue(eventOccursOnDate(event, LocalDate.of(2026, 12, 30), tokyo))
        assertFalse(eventOccursOnDate(event, LocalDate.of(2026, 12, 31), tokyo))
    }
}
