package top.shotaro.keel.feature.calendar

internal fun davCalendarId(url: String): Long =
    Long.MIN_VALUE + (url.hashCode().toLong() and 0x7fff_ffffL)
