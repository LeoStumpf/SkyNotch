package io.github.leostumpf.staralarm

import io.github.leostumpf.staralarm.sky.FieldOfView
import io.github.leostumpf.staralarm.sky.Fmt
import io.github.leostumpf.staralarm.sky.Satellites
import io.github.leostumpf.staralarm.sky.Settings
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SatellitesTest {
    // ISS-Bahndaten vom 29.11.2026 (CelesTrak)
    private val tle = listOf(
        "ISS (ZARYA)",
        "1 25544U 98067A   26332.87866778  .00004847  00000+0  93977-4 0  9994",
        "2 25544  51.6313 205.0615 0007434  75.4530 284.7282 15.49647047597283",
    )
    private val zone = ZoneId.of("Europe/Berlin")

    @Test
    fun issPassesAreFoundAndRespectFov() {
        val from = LocalDate.of(2026, 11, 29).atStartOfDay(zone).toInstant().toEpochMilli()
        val all = Satellites.passes(Satellites.tracked[0], tle, Settings(fov = FieldOfView(0.0, 360.0, 0.0, 90.0)), from, 72, zone)
        val balcony = Satellites.passes(Satellites.tracked[0], tle, Settings(), from, 72, zone)
        all.forEach { println("alle:   ${Fmt.day(it.best, zone)} ${it.title} ${it.detail}") }
        balcony.forEach { println("balkon: ${Fmt.day(it.best, zone)} ${it.detail}") }
        assertTrue(balcony.size <= all.size)
        balcony.forEach { assertTrue(Settings().fov.contains(it.bestAz, it.bestAlt)) }
    }
}
