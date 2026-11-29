package io.github.leostumpf.staralarm.sky

import com.github.amsacode.predict4java.GroundStationPosition
import com.github.amsacode.predict4java.SatelliteFactory
import com.github.amsacode.predict4java.TLE
import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.EquatorEpoch
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Refraction
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.equator
import io.github.cosinekitty.astronomy.horizon
import java.time.ZoneId
import java.util.Date
import kotlin.math.acos
import kotlin.math.log10
import kotlin.math.roundToInt

/** Raumstation, deren Überflüge gemeldet werden. [stdMag] = Helligkeit bei 1000 km Abstand. */
data class SatelliteDef(val catnr: Int, val name: String, val stdMag: Double)

object Satellites {
    val tracked = listOf(
        SatelliteDef(25544, "ISS", -1.8),
        SatelliteDef(48274, "Tiangong", -0.8),
    )

    private const val STEP_MS = 20_000L
    private const val EARTH_R = 6378.137

    /**
     * Sichtbare Überflüge (Station von der Sonne beleuchtet, bei dir dunkel, im Sichtfeld).
     * [tleLines] = drei Zeilen (Name, Zeile 1, Zeile 2) pro Satellit.
     */
    fun passes(
        def: SatelliteDef,
        tleLines: List<String>,
        s: Settings,
        from: Long,
        hours: Int = 72,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<Sighting> {
        val sat = SatelliteFactory.createSatellite(TLE(tleLines.take(3).toTypedArray()))
        val gs = GroundStationPosition(s.latitude, s.longitude, s.elevationM)
        val observer = Observer(s.latitude, s.longitude, s.elevationM)
        val deg = 180.0 / Math.PI

        data class P(val t: Long, val az: Double, val alt: Double, val range: Double, val visible: Boolean)

        val segments = mutableListOf<MutableList<P>>()
        var current: MutableList<P>? = null
        var t = from
        val end = from + hours * 3_600_000L
        while (t < end) {
            val pos = sat.getPosition(gs, Date(t))
            val alt = pos.elevation * deg
            if (alt > 0) {
                val az = FieldOfView.norm(pos.azimuth * deg)
                val time = Time.fromMillisecondsSince1970(t)
                val sunHere = sunAltitude(time, observer)
                val sunUnder = sunAltitude(time, Observer(pos.latitude * deg, pos.longitude * deg, 0.0))
                val shadowLimit = -acos(EARTH_R / (EARTH_R + pos.altitude)) * deg
                val visible = sunHere < -4 && sunUnder > shadowLimit
                val list = current ?: mutableListOf<P>().also { current = it; segments += it }
                list += P(t, az, alt, pos.range, visible)
            } else {
                current = null
            }
            t += STEP_MS
        }

        return segments.mapNotNull { seg ->
            val seen = seg.filter { it.visible && s.fov.contains(it.az, it.alt) }
            if (seen.size < 3) return@mapNotNull null
            val top = seen.maxBy { it.alt }
            val mag = def.stdMag + 5 * log10(top.range / 1000.0)
            val score = when {
                mag <= -2.5 -> 65
                mag <= -1.5 -> 55
                mag <= 0.0 -> 45
                else -> 30
            }
            val first = seen.first()
            val last = seen.last()
            Sighting(
                id = "Sat:${def.name}@${top.t / 60_000}",
                kind = Kind.SATELLITE,
                title = "${def.name}-Überflug",
                detail = ("Taucht um %s im %s auf (%.0f° hoch), höchster Punkt %.0f° im %s um %s, verschwindet um %s im %s. " +
                    "Helligkeit etwa %.1f mag – mit bloßem Auge, zieht in wenigen Minuten über den Himmel.").format(
                    Fmt.time(first.t, zone), FieldOfView.compass(first.az), first.alt,
                    top.alt, FieldOfView.compass(top.az), Fmt.time(top.t, zone),
                    Fmt.time(last.t, zone), FieldOfView.compass(last.az), mag,
                ),
                start = first.t, end = last.t, best = top.t,
                bestAz = top.az, bestAlt = top.alt,
                mag = (mag * 10).roundToInt() / 10.0,
                score = score,
                nakedEye = true,
                track = seg.filter { it.visible }.map { TrackPoint(it.t, it.az, it.alt) },
            )
        }
    }

    private fun sunAltitude(t: Time, o: Observer): Double {
        val eq = equator(Body.Sun, t, o, EquatorEpoch.OfDate, Aberration.None)
        return horizon(t, o, eq.ra, eq.dec, Refraction.None).altitude
    }
}
