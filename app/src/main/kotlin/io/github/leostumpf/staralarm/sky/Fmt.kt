package io.github.leostumpf.staralarm.sky

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Fmt {
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.GERMANY)
    private val day = DateTimeFormatter.ofPattern("EEE d. MMM", Locale.GERMANY)
    private val dayYear = DateTimeFormatter.ofPattern("EEE d. MMM yyyy", Locale.GERMANY)

    fun time(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String = hm.format(Instant.ofEpochMilli(ms).atZone(zone))
    fun day(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String = day.format(Instant.ofEpochMilli(ms).atZone(zone))
    fun dayYear(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String = dayYear.format(Instant.ofEpochMilli(ms).atZone(zone))
    fun range(a: Long, b: Long, zone: ZoneId = ZoneId.systemDefault()) = "${time(a, zone)}–${time(b, zone)}"
}
