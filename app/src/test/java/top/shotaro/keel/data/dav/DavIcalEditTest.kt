package top.shotaro.keel.data.dav

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class DavIcalEditTest {
    @Test
    fun buildsNewTimedEventWithEscapedTextAndOptionalLocation() {
        val start = Instant.parse("2026-06-16T12:30:00Z").toEpochMilli()
        val end = Instant.parse("2026-06-16T13:45:00Z").toEpochMilli()

        val created = buildIcalEvent(
            uid = "new-event@keelmail",
            title = "New, title; with \\ slash",
            location = "Room 1",
            startEpochMillis = start,
            endEpochMillis = end,
            allDay = false,
            createdEpochMillis = start,
        )

        assertTrue(created.startsWith("BEGIN:VCALENDAR\r\n"))
        assertTrue(created.contains("UID:new-event@keelmail\r\n"))
        assertTrue(created.contains("DTSTART:20260616T123000Z\r\n"))
        assertTrue(created.contains("DTEND:20260616T134500Z\r\n"))
        assertTrue(created.contains("SUMMARY:New\\, title\\; with \\\\ slash\r\n"))
        assertTrue(created.contains("LOCATION:Room 1\r\n"))
        assertTrue(created.endsWith("END:VCALENDAR\r\n"))
    }

    @Test
    fun buildsNewAllDayEventAndOmitsBlankLocation() {
        val start = LocalDate.of(2026, 7, 2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 7, 5).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val created = buildIcalEvent(
            uid = "all-day@keelmail",
            title = "Trip",
            location = "  ",
            startEpochMillis = start,
            endEpochMillis = end,
            allDay = true,
            createdEpochMillis = start,
        )

        assertTrue(created.contains("DTSTART;VALUE=DATE:20260702\r\n"))
        assertTrue(created.contains("DTEND;VALUE=DATE:20260705\r\n"))
        assertFalse(created.contains("LOCATION:"))
    }

    @Test
    fun editsOnlyTheRequestedEventAndKeepsOtherIcalProperties() {
        val original = """
            BEGIN:VCALENDAR
            VERSION:2.0
            BEGIN:VEVENT
            UID:first
            DTSTART:20260614T100000Z
            DTEND:20260614T110000Z
            SUMMARY:Old title
            LOCATION:Old place
            X-KEEP:preserved
            END:VEVENT
            BEGIN:VEVENT
            UID:second
            DTSTART:20260615T100000Z
            DTEND:20260615T110000Z
            SUMMARY:Other event
            END:VEVENT
            END:VCALENDAR
        """.trimIndent().replace("\n", "\r\n")
        val start = Instant.parse("2026-06-16T12:30:00Z").toEpochMilli()
        val end = Instant.parse("2026-06-16T13:45:00Z").toEpochMilli()

        val updated = replaceIcalEvent(
            input = original,
            uid = "first",
            title = "New, title; with \\ slash",
            location = null,
            startEpochMillis = start,
            endEpochMillis = end,
            allDay = false,
        )

        assertTrue(updated.contains("SUMMARY:New\\, title\\; with \\\\ slash"))
        assertTrue(updated.contains("DTSTART:20260616T123000Z"))
        assertTrue(updated.contains("DTEND:20260616T134500Z"))
        assertTrue(updated.contains("X-KEEP:preserved"))
        assertTrue(updated.contains("SUMMARY:Other event"))
        assertTrue(updated.contains("DTSTART:20260615T100000Z"))
        assertFalse(updated.contains("LOCATION:Old place"))
    }

    @Test
    fun writesAllDayDatesInUtcWithoutChangingTheExclusiveEndDate() {
        val original = "BEGIN:VCALENDAR\r\nBEGIN:VEVENT\r\nUID:all-day\r\n" +
            "DTSTART;VALUE=DATE:20260614\r\nDTEND;VALUE=DATE:20260615\r\nEND:VEVENT\r\nEND:VCALENDAR\r\n"
        val start = LocalDate.of(2026, 7, 2).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val end = LocalDate.of(2026, 7, 5).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

        val updated = replaceIcalEvent(
            original,
            uid = "all-day",
            title = "Trip",
            location = null,
            startEpochMillis = start,
            endEpochMillis = end,
            allDay = true,
        )

        assertTrue(updated.contains("DTSTART;VALUE=DATE:20260702"))
        assertTrue(updated.contains("DTEND;VALUE=DATE:20260705"))
    }
}