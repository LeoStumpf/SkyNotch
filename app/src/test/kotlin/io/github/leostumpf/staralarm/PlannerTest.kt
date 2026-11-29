package io.github.leostumpf.staralarm

import io.github.leostumpf.staralarm.sky.FieldOfView
import io.github.leostumpf.staralarm.sky.Fmt
import io.github.leostumpf.staralarm.sky.Kind
import io.github.leostumpf.staralarm.sky.Planner
import io.github.leostumpf.staralarm.sky.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PlannerTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val s = Settings()

    @Test
    fun fovHandlesWrapAroundNorth() {
        val f = FieldOfView(azFrom = 300.0, azTo = 60.0, altMin = 10.0, altMax = 50.0)
        assertTrue(f.contains(0.0, 20.0))
        assertTrue(f.contains(350.0, 20.0))
        assertTrue(f.contains(59.0, 20.0))
        assertFalse(f.contains(180.0, 20.0))
        assertFalse(f.contains(0.0, 55.0))
        assertEquals(120.0, f.azSpan, 1e-9)
        assertEquals(170.0, FieldOfView().azSpan, 1e-9)
    }

    @Test
    fun separationIsSymmetricAndCorrect() {
        assertEquals(10.0, Planner.separation(180.0, 20.0, 180.0, 30.0), 1e-6)
        assertEquals(90.0, Planner.separation(0.0, 0.0, 90.0, 0.0), 1e-6)
    }

    @Test
    fun winterNightShowsOrionNebulaInTheSouth() {
        // Mitte Januar steht M42 gegen 22–23 Uhr im Süden, ~36° hoch – mitten im Standard-Sichtfeld.
        val night = Planner(s, zone).night(LocalDate.of(2027, 1, 15))
        val m42 = night.sightings.first { it.id.startsWith("M42@") }
        assertTrue("az ${m42.bestAz}", m42.bestAz in 165.0..195.0)
        assertTrue("alt ${m42.bestAlt}", m42.bestAlt in 33.0..38.0)
        assertTrue(night.dusk != null && night.darkStart != null)
    }

    @Test
    fun objectsOutsideFovAreDropped() {
        // Sichtfeld nur nach Norden: Orionnebel (Dekl. −5°) kann dort nie stehen.
        val north = s.copy(fov = FieldOfView(azFrom = 315.0, azTo = 45.0, altMin = 10.0, altMax = 80.0))
        val night = Planner(north, zone).night(LocalDate.of(2027, 1, 15))
        assertTrue(night.sightings.none { it.id.startsWith("M42@") })
    }

    @Test
    fun specialsFindKnownEvents() {
        // Totale Mondfinsternis 31.12.2028 (abends in Mitteleuropa sichtbar), Partielle 2. 8. 2027 Sonnenfinsternis.
        val p = Planner(s, zone)
        val from = LocalDate.of(2028, 6, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val sp = p.specials(from, 365)
        assertTrue(sp.joinToString { it.title }, sp.any { it.title.contains("Totale Mondfinsternis") })
        val from27 = LocalDate.of(2027, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        assertTrue(p.specials(from27, 365).any { it.title.startsWith("Sonnenfinsternis") })
    }

    /** Kein echter Test: gibt die nächsten Nächte aus, um die Bewertung von Hand zu prüfen. */
    @Test
    fun dumpUpcoming() {
        val plan = Planner(s, zone).plan(LocalDate.of(2026, 11, 29), 5)
        for (n in plan.nights) {
            println("== ${n.date} Mond ${n.moonPhaseName} ${(n.moonIllum * 100).toInt()}% dunkel ${n.darkStart?.let { Fmt.time(it, zone) }}")
            n.sightings.take(12).forEach {
                println("  ${it.score.toString().padStart(3)} ${it.kind.label.padEnd(14)} ${it.title.padEnd(38)} ${Fmt.range(it.start, it.end, zone)} best ${Fmt.time(it.best, zone)} az ${it.bestAz.toInt()} alt ${it.bestAlt.toInt()}")
            }
        }
        println("== Besonderes")
        plan.specials.forEach { println("  ${it.score} ${Fmt.dayYear(it.time, zone)} ${it.title} fov=${it.inFov}") }
        assertTrue(plan.nights.any { n -> n.sightings.any { it.kind == Kind.PLANET } })
    }
}
