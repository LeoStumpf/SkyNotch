package io.github.leostumpf.staralarm.sky

import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.EclipseKind
import io.github.cosinekitty.astronomy.EquatorEpoch
import io.github.cosinekitty.astronomy.LunarEclipseInfo
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Refraction
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.Topocentric
import io.github.cosinekitty.astronomy.Visibility
import io.github.cosinekitty.astronomy.equator
import io.github.cosinekitty.astronomy.horizon
import io.github.cosinekitty.astronomy.illumination
import io.github.cosinekitty.astronomy.moonPhase
import io.github.cosinekitty.astronomy.nextLocalSolarEclipse
import io.github.cosinekitty.astronomy.nextLunarEclipse
import io.github.cosinekitty.astronomy.searchLocalSolarEclipse
import io.github.cosinekitty.astronomy.searchLunarEclipse
import io.github.cosinekitty.astronomy.searchMaxElongation
import io.github.cosinekitty.astronomy.searchRelativeLongitude
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Rechnet für deinen Standort und dein Sichtfeld aus, was in den kommenden Nächten lohnt.
 * Alles läuft offline (Astronomy Engine); nur Wetter und Satellitenbahnen kommen von außen dazu.
 */
class Planner(private val s: Settings, private val zone: ZoneId = ZoneId.systemDefault()) {
    private val observer = Observer(s.latitude, s.longitude, s.elevationM)
    private val fov = s.fov

    fun plan(startDate: LocalDate, days: Int, extra: List<Sighting> = emptyList(), weather: Weather? = null): Plan {
        val from = startDate.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val to = from + days * DAY_MS
        val eclipses = lunarEclipses(from, to)
        val nights = (0 until days).map { i ->
            val date = startDate.plusDays(i.toLong())
            val t0 = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            val own = extra.filter { it.best in t0 until t0 + DAY_MS }
            night(date, eclipses, own, weather)
        }
        return Plan(System.currentTimeMillis(), nights, specials(from, 365))
    }

    // ---------------------------------------------------------------- eine Nacht

    fun night(
        date: LocalDate,
        eclipses: List<LunarEclipseInfo> = emptyList(),
        extra: List<Sighting> = emptyList(),
        weather: Weather? = null,
    ): Night {
        val t0 = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val n = 24 * 60 / STEP_MIN + 1
        val ms = LongArray(n) { t0 + it * STEP_MS }
        val at = Array(n) { Time.fromMillisecondsSince1970(ms[it]) }
        val sunAlt = DoubleArray(n) { hor(Body.Sun, at[it]).altitude }
        val twilight = { i: Int -> sunAlt[i] < SUN_PLANETS + 2.0 }

        fun firstBelow(limit: Double) = sunAlt.indexOfFirst { it < limit }.takeIf { it >= 0 }?.let { ms[it] }
        fun lastBelow(limit: Double) = sunAlt.indexOfLast { it < limit }.takeIf { it >= 0 }?.let { ms[it] }

        val mid = (sunAlt.indices.minByOrNull { sunAlt[it] } ?: (n / 2))
        val moonIllum = illumination(Body.Moon, at[mid]).phaseFraction
        val phaseDeg = moonPhase(at[mid])

        val moon = Array(n) { if (twilight(it)) hor(Body.Moon, at[it]) else null }
        val planets = PLANETS.associateWith { b -> Array(n) { if (twilight(it)) hor(b, at[it]) else null } }

        val out = mutableListOf<Sighting>()
        val ctx = NightCtx(date, ms, sunAlt, moon, moonIllum)

        moonSighting(ctx, phaseDeg)?.let(out::add)
        for ((body, pos) in planets) planetSighting(ctx, body, pos, at)?.let(out::add)
        if (s.showDeepSky) {
            for (o in Catalog.objects) {
                if (o.mag > s.limitingMag) continue
                val pos = Array(n) { if (twilight(it)) horizon(at[it], observer, o.ra, o.dec, Refraction.Normal) else null }
                fixedSighting(ctx, o, pos)?.let(out::add)
            }
        }
        out += conjunctions(ctx, planets, at)
        if (s.showNakedEye) meteorSighting(ctx, at)?.let(out::add)
        for (e in eclipses) eclipseSighting(e, t0)?.let(out::add)
        out += extra

        val dusk = firstBelow(SUN_PLANETS)
        val dawn = lastBelow(SUN_PLANETS)
        val withWeather = out.map { it.copy(cloudPct = weather?.average(it.start, it.end)) }
        return Night(
            date = date,
            dusk = dusk,
            dawn = dawn,
            darkStart = firstBelow(SUN_DARK),
            darkEnd = lastBelow(SUN_DARK),
            moonIllum = moonIllum,
            moonPhaseName = phaseName(phaseDeg, moonIllum),
            sightings = withWeather.sortedByDescending { it.score },
            cloudPct = if (dusk != null && dawn != null) weather?.average(dusk, dawn) else null,
        )
    }

    private class NightCtx(
        val date: LocalDate,
        val ms: LongArray,
        val sunAlt: DoubleArray,
        val moon: Array<Topocentric?>,
        val moonIllum: Double,
    )

    /** Längster zusammenhängender Abschnitt im Sichtfeld (bei passender Dunkelheit). */
    private fun bestRun(ctx: NightCtx, pos: Array<Topocentric?>, sunLimit: Double): IntRange? {
        var best: IntRange? = null
        var start = -1
        for (i in 0..pos.size) {
            val p = pos.getOrNull(i)
            val ok = p != null && ctx.sunAlt[i] < sunLimit && fov.contains(p.azimuth, p.altitude)
            if (ok && start < 0) start = i
            if (!ok && start >= 0) {
                val r = start until i
                if (best == null || r.count() > best.count()) best = r
                start = -1
            }
        }
        return best?.takeIf { (it.count() - 1) * STEP_MIN >= s.minMinutes }
    }

    private fun track(ctx: NightCtx, pos: Array<Topocentric?>): List<TrackPoint> =
        pos.indices.filter { it % 2 == 0 }.mapNotNull { i ->
            pos[i]?.takeIf { it.altitude > -2 }?.let { TrackPoint(ctx.ms[i], it.azimuth, it.altitude) }
        }

    private fun Topocentric.altPenalty(): Int = when {
        altitude < 20 -> 15
        altitude < 30 -> 5
        else -> 0
    }

    private fun bestIndex(pos: Array<Topocentric?>, run: IntRange) = run.maxBy { pos[it]!!.altitude }

    private fun moonSighting(ctx: NightCtx, phaseDeg: Double): Sighting? {
        val run = bestRun(ctx, ctx.moon, SUN_PLANETS) ?: return null
        val bi = bestIndex(ctx.moon, run)
        val p = ctx.moon[bi]!!
        val pct = (ctx.moonIllum * 100).roundToInt()
        val (base, tip) = when {
            ctx.moonIllum < 0.08 -> 40 to "Hauchdünne Sichel – oft mit aschgrauem Erdschein."
            ctx.moonIllum > 0.93 -> 50 to "(Fast) Vollmond: flach beleuchtet, dafür helle Strahlenkrater (Tycho). Graufilter hilft."
            else -> 78 to "Schattengrenze (Terminator) mit plastischen Kratern und Gebirgen – ideal fürs Teleskop."
        }
        return Sighting(
            id = "Mond@${ctx.date}",
            kind = Kind.MOON,
            title = "Mond (${phaseName(phaseDeg, ctx.moonIllum)}, $pct %)",
            detail = tip,
            start = ctx.ms[run.first], end = ctx.ms[run.last], best = ctx.ms[bi],
            bestAz = p.azimuth, bestAlt = p.altitude,
            mag = null,
            score = (base - p.altPenalty() / 2).coerceIn(0, 100),
            track = track(ctx, ctx.moon),
        )
    }

    private fun planetSighting(ctx: NightCtx, body: Body, pos: Array<Topocentric?>, at: Array<Time>): Sighting? {
        val sunLimit = if (body == Body.Mercury || body == Body.Venus) SUN_PLANETS + 2.0 else SUN_PLANETS
        val run = bestRun(ctx, pos, sunLimit) ?: return null
        val bi = bestIndex(pos, run)
        val p = pos[bi]!!
        val ill = illumination(body, at[bi])
        val mag = ill.mag
        val (base, detail) = when (body) {
            Body.Jupiter -> 85 to "Wolkenbänder und die vier Galileischen Monde – schon bei kleiner Vergrößerung."
            Body.Saturn -> {
                val tilt = abs(ill.ringTilt)
                if (tilt < 4) 72 to "Ringe stehen fast auf der Kante (%.0f°) – dünner Strich, dafür Mond Titan.".format(tilt)
                else 88 to "Ringe (Neigung %.0f°) und Mond Titan – der Klassiker.".format(tilt)
            }
            Body.Mars -> when {
                mag < -1.0 -> 85 to "Mars ist nah und hell – mit Glück Polkappe und dunkle Flächen."
                mag < 0.5 -> 60 to "Kleines rotes Scheibchen, Details nur bei ruhiger Luft."
                else -> 35 to "Weit weg – nur ein kleiner roter Punkt."
            }
            Body.Venus -> 65 to "Phase: %d %% beleuchtet – im Teleskop wie ein kleiner Mond. Am besten schon in der Dämmerung."
                .format((ill.phaseFraction * 100).roundToInt())
            Body.Mercury -> 60 to "Selten gut zu sehen – nur kurz in der Dämmerung, tief über dem Horizont. Phase sichtbar."
            Body.Uranus -> 30 to "Winziges grünliches Scheibchen – Aufsuchkarte nötig."
            Body.Neptune -> 20 to "Blauer Lichtpunkt, nur mit Karte zu finden."
            else -> 30 to ""
        }
        return Sighting(
            id = "${body.name}@${ctx.date}",
            kind = Kind.PLANET,
            title = planetName(body),
            detail = detail,
            start = ctx.ms[run.first], end = ctx.ms[run.last], best = ctx.ms[bi],
            bestAz = p.azimuth, bestAlt = p.altitude,
            mag = mag,
            score = (base - p.altPenalty()).coerceIn(0, 100),
            track = track(ctx, pos),
        )
    }

    private fun fixedSighting(ctx: NightCtx, o: FixedObject, pos: Array<Topocentric?>): Sighting? {
        val sunLimit = if (o.type.needsDarkSky) SUN_DARK else SUN_CLUSTERS
        val run = bestRun(ctx, pos, sunLimit) ?: return null
        val bi = bestIndex(pos, run)
        val p = pos[bi]!!
        val moonUp = (ctx.moon[bi]?.altitude ?: -1.0) > 0
        val moonWeight = when {
            o.type == FixedType.DOUBLE -> 5
            o.type.needsDarkSky -> 50
            else -> 20
        }
        val moonPenalty = if (moonUp) (ctx.moonIllum * moonWeight).roundToInt() else 0
        val score = o.baseScore - p.altPenalty() - moonPenalty
        if (score < 10) return null
        val moonNote = if (moonPenalty >= 10) " Der Mond (${(ctx.moonIllum * 100).roundToInt()} %) hellt den Himmel auf." else ""
        return Sighting(
            id = "${o.id}@${ctx.date}",
            kind = if (o.type == FixedType.DOUBLE) Kind.DOUBLE else Kind.DEEP_SKY,
            title = o.name,
            detail = "${o.type.label}, ${"%.1f".format(o.mag)} mag. ${o.tip}$moonNote",
            start = ctx.ms[run.first], end = ctx.ms[run.last], best = ctx.ms[bi],
            bestAz = p.azimuth, bestAlt = p.altitude,
            mag = o.mag,
            score = score.coerceIn(0, 100),
            track = track(ctx, pos),
        )
    }

    private fun conjunctions(ctx: NightCtx, planets: Map<Body, Array<Topocentric?>>, at: Array<Time>): List<Sighting> {
        data class Obj(val name: String, val pos: Array<Topocentric?>, val moving: Boolean, val isMoon: Boolean)

        val n = ctx.ms.size
        val movers = listOf(Obj("Mond", ctx.moon, true, true)) +
            planets.filterKeys { it in BRIGHT_PLANETS }.map { (b, p) -> Obj(planetName(b), p, true, false) }
        val marks = Catalog.landmarks.map { l ->
            Obj(l.name, Array(n) { if (ctx.moon[it] != null) horizon(at[it], observer, l.ra, l.dec, Refraction.Normal) else null }, false, false)
        }
        val result = mutableListOf<Sighting>()
        for ((i, a) in movers.withIndex()) {
            for (b in movers.drop(i + 1) + marks) {
                val limit = when {
                    a.isMoon && !b.moving -> 3.0
                    a.isMoon -> 5.0
                    !b.moving -> 1.5
                    else -> 3.0
                }
                var minSep = Double.MAX_VALUE
                var minIdx = -1
                var count = 0
                var first = -1
                var last = -1
                for (k in 0 until n) {
                    val pa = a.pos[k] ?: continue
                    val pb = b.pos[k] ?: continue
                    if (ctx.sunAlt[k] >= SUN_PLANETS) continue
                    if (!fov.contains(pa.azimuth, pa.altitude) || !fov.contains(pb.azimuth, pb.altitude)) continue
                    val sep = separation(pa, pb)
                    if (sep > limit) continue
                    count++
                    if (first < 0) first = k
                    last = k
                    if (sep < minSep) { minSep = sep; minIdx = k }
                }
                if (minIdx < 0 || (count - 1) * STEP_MIN < s.minMinutes.coerceAtMost(30)) continue
                val frac = 1.0 - minSep / limit
                val occultation = a.isMoon && minSep < 0.3
                val score = when {
                    occultation -> 95
                    a.isMoon && !b.moving -> 50 + (25 * frac).roundToInt()
                    else -> 65 + (30 * frac).roundToInt()
                }
                val pos = a.pos[minIdx]!!
                val view = when {
                    occultation -> "Bedeckung möglich – ${b.name} verschwindet eventuell hinter dem Mond!"
                    minSep < 1.0 -> "Passen zusammen ins Okular bei kleiner Vergrößerung."
                    else -> "Schönes Paar für bloßes Auge oder Fernglas."
                }
                result += Sighting(
                    id = "Konj:${a.name}-${b.name}@${ctx.date}",
                    kind = Kind.CONJUNCTION,
                    title = "${a.name} bei ${b.name}",
                    detail = "Engster Abstand %.1f° um %s. %s".format(minSep, Fmt.time(ctx.ms[minIdx], zone), view),
                    start = ctx.ms[first], end = ctx.ms[last], best = ctx.ms[minIdx],
                    bestAz = pos.azimuth, bestAlt = pos.altitude,
                    mag = null,
                    score = score,
                    nakedEye = minSep >= 1.0,
                )
            }
        }
        return result
    }

    private fun meteorSighting(ctx: NightCtx, at: Array<Time>): Sighting? {
        val shower = Meteors.showers.firstOrNull { it.month == ctx.date.monthValue && it.day == ctx.date.dayOfMonth } ?: return null
        val rad = Array(ctx.ms.size) { horizon(at[it], observer, shower.ra, shower.dec, Refraction.None) }
        val idx = rad.indices.filter { ctx.sunAlt[it] < SUN_DARK && rad[it].altitude > 20 }
        if (idx.isEmpty()) return null
        val bi = idx.maxBy { rad[it].altitude }
        val moonUp = (ctx.moon[bi]?.altitude ?: -1.0) > 0
        val base = when {
            shower.zhr >= 80 -> 72
            shower.zhr >= 30 -> 55
            else -> 40
        }
        val penalty = if (moonUp) (ctx.moonIllum * 35).roundToInt() else 0
        val p = rad[bi]
        val moonNote = if (penalty >= 10) " Störendes Mondlicht." else ""
        return Sighting(
            id = "Meteor:${shower.name}@${ctx.date}",
            kind = Kind.METEORS,
            title = "${shower.name} (Maximum ±1 Tag)",
            detail = ("Bis zu ~${shower.zhr} pro Stunde unter idealem Himmel, in der Stadt deutlich weniger. " +
                "Ausstrahlungspunkt im ${FieldOfView.compass(p.azimuth)}, bis %.0f° hoch – Sternschnuppen kommen aber aus allen Richtungen. " +
                "Bloßes Auge, kein Teleskop.$moonNote").format(p.altitude),
            start = ctx.ms[idx.first()], end = ctx.ms[idx.last()], best = ctx.ms[bi],
            bestAz = p.azimuth, bestAlt = p.altitude,
            mag = null,
            score = (base - penalty).coerceIn(0, 100),
            nakedEye = true,
        )
    }

    private fun eclipseSighting(e: LunarEclipseInfo, t0: Long): Sighting? {
        val peak = e.peak.toMillisecondsSince1970()
        if (peak !in t0 until t0 + DAY_MS) return null
        val p = hor(Body.Moon, e.peak)
        if (p.altitude < 0) return null
        val half = if (e.sdPartial > 0) e.sdPartial else e.sdPenum
        val inView = fov.contains(p.azimuth, p.altitude)
        val (name, base) = eclipseName(e.kind)
        return Sighting(
            id = "Finsternis@$peak",
            kind = Kind.ECLIPSE,
            title = name,
            detail = "Maximum um %s, Mond %.0f° hoch im %s. %s".format(
                Fmt.time(peak, zone), p.altitude, FieldOfView.compass(p.azimuth),
                if (inView) "Steht in deinem Sichtfeld!" else "Leider außerhalb deines Sichtfelds – evtl. anderer Platz.",
            ),
            start = peak - (half * 60_000).toLong(), end = peak + (half * 60_000).toLong(), best = peak,
            bestAz = p.azimuth, bestAlt = p.altitude,
            mag = null,
            score = if (inView) base else base - 30,
            nakedEye = true,
        )
    }

    // ---------------------------------------------------------------- Jahresvorschau

    fun lunarEclipses(from: Long, to: Long): List<LunarEclipseInfo> {
        val list = mutableListOf<LunarEclipseInfo>()
        var e = searchLunarEclipse(Time.fromMillisecondsSince1970(from))
        while (e.peak.toMillisecondsSince1970() < to) {
            list += e
            e = nextLunarEclipse(e.peak)
        }
        return list
    }

    fun specials(from: Long, days: Int): List<Special> {
        val to = from + days * DAY_MS
        val start = Time.fromMillisecondsSince1970(from)
        val out = mutableListOf<Special>()

        for (e in lunarEclipses(from, to)) {
            val p = hor(Body.Moon, e.peak)
            if (p.altitude < -5) continue
            val (name, base) = eclipseName(e.kind)
            val inView = fov.contains(p.azimuth, p.altitude)
            out += Special(
                id = "Finsternis@${e.peak.toMillisecondsSince1970()}",
                time = e.peak.toMillisecondsSince1970(),
                title = name,
                detail = "Mond zum Maximum %.0f° hoch im %s.".format(p.altitude, FieldOfView.compass(p.azimuth)),
                inFov = inView,
                score = if (inView) base else base - 30,
            )
        }

        var se = searchLocalSolarEclipse(start, observer)
        while (se.peak.time.toMillisecondsSince1970() < to) {
            if (se.peak.altitude > 0) {
                val p = hor(Body.Sun, se.peak.time)
                out += Special(
                    id = "Sofi@${se.peak.time.toMillisecondsSince1970()}",
                    time = se.peak.time.toMillisecondsSince1970(),
                    title = "Sonnenfinsternis (%d %% bedeckt)".format((se.obscuration * 100).roundToInt()),
                    detail = "Sonne %.0f° hoch im %s. NUR mit zertifiziertem Sonnenfilter vor dem Objektiv – sonst Erblindungsgefahr!"
                        .format(se.peak.altitude, FieldOfView.compass(p.azimuth)),
                    inFov = fov.contains(p.azimuth, p.altitude),
                    score = 90,
                )
            }
            se = nextLocalSolarEclipse(se.peak.time, observer)
        }

        for (body in listOf(Body.Mars, Body.Jupiter, Body.Saturn, Body.Uranus, Body.Neptune)) {
            val t = searchRelativeLongitude(body, 0.0, start)
            val ms = t.toMillisecondsSince1970()
            if (ms >= to) continue
            val date = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().let { if (Instant.ofEpochMilli(ms).atZone(zone).hour < 12) it.minusDays(1) else it }
            val inView = night(date).sightings.any { it.id == "${body.name}@$date" }
            val score = when (body) {
                Body.Mars -> 90
                Body.Jupiter, Body.Saturn -> 80
                else -> 45
            }
            out += Special(
                id = "Opp:${body.name}@$ms",
                time = ms,
                title = "${planetName(body)} in Opposition",
                detail = "Steht der Sonne gegenüber: die ganze Nacht sichtbar, am größten und hellsten. Wochen davor und danach ebenfalls gut.",
                inFov = inView,
                score = if (inView) score else score - 30,
            )
        }

        for (body in listOf(Body.Mercury, Body.Venus)) {
            var t = start
            repeat(4) {
                val el = searchMaxElongation(body, t)
                val ms = el.time.toMillisecondsSince1970()
                if (ms >= to) return@repeat
                val evening = el.visibility == Visibility.Evening
                out += Special(
                    id = "Elong:${body.name}@$ms",
                    time = ms,
                    title = "${planetName(body)} am ${if (evening) "Abendhimmel" else "Morgenhimmel"} (größte Elongation)",
                    detail = "%.0f° Abstand zur Sonne – beste Zeit, %s %s tief im %s zu sehen.".format(
                        el.elongation, planetName(body), if (evening) "abends" else "morgens", if (evening) "Westen" else "Osten",
                    ),
                    inFov = null,
                    score = if (body == Body.Mercury) 60 else 55,
                )
                t = el.time.addDays(10.0)
            }
        }

        val startDate = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        for (sh in Meteors.showers) {
            var d = LocalDate.of(startDate.year, sh.month, sh.day)
            if (d.isBefore(startDate)) d = d.plusYears(1)
            val ms = d.atTime(22, 0).atZone(zone).toInstant().toEpochMilli()
            if (ms >= to || sh.zhr < 15) continue
            val illum = illumination(Body.Moon, Time.fromMillisecondsSince1970(ms + 4 * 3600_000L)).phaseFraction
            out += Special(
                id = "Meteor:${sh.name}@$d",
                time = ms,
                title = "Meteorstrom ${sh.name}",
                detail = "Bis ~${sh.zhr}/h unter idealem Himmel. Mond %d %% beleuchtet. Bloßes Auge.".format((illum * 100).roundToInt()),
                inFov = null,
                score = (if (sh.zhr >= 80) 72 else 50) - (illum * 30).roundToInt(),
            )
        }
        return out.sortedBy { it.time }
    }

    // ---------------------------------------------------------------- Helfer

    private fun hor(body: Body, t: Time): Topocentric {
        val eq = equator(body, t, observer, EquatorEpoch.OfDate, Aberration.Corrected)
        return horizon(t, observer, eq.ra, eq.dec, Refraction.Normal)
    }

    companion object {
        const val STEP_MIN = 10
        const val STEP_MS = STEP_MIN * 60_000L
        const val DAY_MS = 86_400_000L
        const val SUN_PLANETS = -6.0
        const val SUN_CLUSTERS = -9.0
        const val SUN_DARK = -12.0
        val PLANETS = listOf(Body.Mercury, Body.Venus, Body.Mars, Body.Jupiter, Body.Saturn, Body.Uranus, Body.Neptune)
        val BRIGHT_PLANETS = setOf(Body.Mercury, Body.Venus, Body.Mars, Body.Jupiter, Body.Saturn)

        fun planetName(b: Body) = when (b) {
            Body.Mercury -> "Merkur"
            Body.Venus -> "Venus"
            Body.Mars -> "Mars"
            Body.Jupiter -> "Jupiter"
            Body.Saturn -> "Saturn"
            Body.Uranus -> "Uranus"
            Body.Neptune -> "Neptun"
            Body.Moon -> "Mond"
            else -> b.name
        }

        fun phaseName(phaseDeg: Double, illum: Double): String = when {
            illum < 0.03 -> "Neumond"
            illum > 0.97 -> "Vollmond"
            abs(phaseDeg - 90) < 12 -> "erstes Viertel"
            abs(phaseDeg - 270) < 12 -> "letztes Viertel"
            phaseDeg < 180 -> "zunehmend"
            else -> "abnehmend"
        }

        fun eclipseName(kind: EclipseKind): Pair<String, Int> = when (kind) {
            EclipseKind.Total -> "Totale Mondfinsternis" to 100
            EclipseKind.Partial -> "Partielle Mondfinsternis" to 88
            else -> "Halbschatten-Mondfinsternis" to 40
        }

        /** Winkelabstand zweier Punkte am Himmel (Grad), aus Azimut/Höhe. */
        fun separation(a: Topocentric, b: Topocentric): Double = separation(a.azimuth, a.altitude, b.azimuth, b.altitude)

        fun separation(az1: Double, alt1: Double, az2: Double, alt2: Double): Double {
            val r = Math.PI / 180
            val c = sin(alt1 * r) * sin(alt2 * r) + cos(alt1 * r) * cos(alt2 * r) * cos((az1 - az2) * r)
            return acos(c.coerceIn(-1.0, 1.0)) / r
        }
    }
}
