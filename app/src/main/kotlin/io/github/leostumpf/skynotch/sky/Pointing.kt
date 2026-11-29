package io.github.leostumpf.skynotch.sky

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Blickrichtung (Azimut, Höhe) in Grad. */
data class Direction(val az: Double, val alt: Double)

object Pointing {
    private const val DEG = 180.0 / Math.PI

    /**
     * Blickrichtung der Rückkamera aus der Rotationsmatrix von `SensorManager.getRotationMatrixFromVector`
     * (3×3, zeilenweise; Welt = Ost, Nord, Oben). Die Kamera schaut entlang der Geräte-Achse −Z, das ist
     * unabhängig davon, ob das Handy hochkant oder quer gehalten wird. [declination] korrigiert die
     * magnetische auf die geografische Nordrichtung (östliche Abweichung positiv).
     */
    fun fromRotationMatrix(r: FloatArray, declination: Double = 0.0): Direction {
        val e = -r[2].toDouble()
        val n = -r[5].toDouble()
        val u = -r[8].toDouble()
        val len = sqrt(e * e + n * n + u * u).takeIf { it > 0 } ?: 1.0
        val az = FieldOfView.norm(atan2(e, n) * DEG + declination)
        val alt = asin((u / len).coerceIn(-1.0, 1.0)) * DEG
        return Direction(az, alt)
    }

    /** Mittel mehrerer Richtungen; Azimut als Kreismittel, damit 359° und 1° nicht 180° ergeben. */
    fun average(samples: List<Direction>): Direction? {
        if (samples.isEmpty()) return null
        val s = samples.sumOf { sin(it.az / DEG) }
        val c = samples.sumOf { cos(it.az / DEG) }
        return Direction(FieldOfView.norm(atan2(s, c) * DEG), samples.map { it.alt }.average())
    }

    /** Vorzeichenbehafteter Winkel von [center] nach [az] im Bereich (−180, 180]; positiv = im Uhrzeigersinn. */
    fun offset(az: Double, center: Double): Double = 180.0 - FieldOfView.norm(center - az + 180.0)
}

/**
 * Messergebnis des Kalibriermodus. Pro Kante zählt der äußerste gemessene Wert – man kann auf dem Balkon
 * herumgehen und mehrfach messen. Links/rechts werden relativ zu [center] verglichen (funktioniert auch,
 * wenn das Sichtfeld über Nord läuft).
 */
data class Calibration(
    val center: Double,
    val left: Double? = null,
    val right: Double? = null,
    val top: Double? = null,
    val bottom: Double? = null,
) {
    fun withLeft(az: Double) =
        copy(left = if (left == null || Pointing.offset(az, center) < Pointing.offset(left, center)) az else left)

    fun withRight(az: Double) =
        copy(right = if (right == null || Pointing.offset(az, center) > Pointing.offset(right, center)) az else right)

    fun withTop(alt: Double) = copy(top = maxOf(alt, top ?: alt))

    fun withBottom(alt: Double) = copy(bottom = minOf(alt, bottom ?: alt))

    val isEmpty get() = left == null && right == null && top == null && bottom == null

    /** Neues Sichtfeld; nicht gemessene Kanten bleiben wie in [old]. Werte auf ganze Grad gerundet. */
    fun toFov(old: FieldOfView): FieldOfView {
        val from = left?.let { Math.round(it).toDouble() } ?: old.azFrom
        val to = right?.let { Math.round(it).toDouble() } ?: old.azTo
        var max = (top?.let { Math.round(it).toDouble() } ?: old.altMax).coerceIn(5.0, 90.0)
        var min = (bottom?.let { Math.round(it).toDouble() } ?: old.altMin).coerceIn(0.0, 85.0)
        if (min > max - 5) {
            // Nur die neu gemessene Kante anpassen, die andere bleibt.
            if (top != null) min = (max - 5).coerceAtLeast(0.0) else max = (min + 5).coerceAtMost(90.0)
        }
        return FieldOfView(FieldOfView.norm(from), FieldOfView.norm(to), min, max)
    }

    companion object {
        fun startFrom(fov: FieldOfView) = Calibration(center = FieldOfView.norm(fov.azFrom + fov.azSpan / 2))
    }
}
