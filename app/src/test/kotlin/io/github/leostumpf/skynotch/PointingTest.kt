package io.github.leostumpf.skynotch

import io.github.leostumpf.skynotch.sky.Calibration
import io.github.leostumpf.skynotch.sky.Direction
import io.github.leostumpf.skynotch.sky.FieldOfView
import io.github.leostumpf.skynotch.sky.Pointing
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class PointingTest {
    /**
     * Rotationsmatrix (Gerät → Welt Ost/Nord/Oben) für ein hochkant gehaltenes Handy, dessen Kamera nach
     * [az] zeigt und um [tilt] nach oben gekippt ist. Spalten = Geräteachsen X (rechts), Y (oben), Z (zum Nutzer).
     */
    private fun portrait(az: Double, tilt: Double): FloatArray {
        val a = Math.toRadians(az)
        val t = Math.toRadians(tilt)
        val view = doubleArrayOf(sin(a) * cos(t), cos(a) * cos(t), sin(t)) // Kamerarichtung = −Z
        val x = doubleArrayOf(cos(a), -sin(a), 0.0) // rechts vom Blick
        val y = doubleArrayOf(-sin(a) * sin(t), -cos(a) * sin(t), cos(t)) // Oberkante
        val z = view.map { -it }
        return floatArrayOf(
            x[0].toFloat(), y[0].toFloat(), z[0].toFloat(),
            x[1].toFloat(), y[1].toFloat(), z[1].toFloat(),
            x[2].toFloat(), y[2].toFloat(), z[2].toFloat(),
        )
    }

    @Test
    fun cameraDirectionFromRotationMatrix() {
        Pointing.fromRotationMatrix(portrait(180.0, 0.0)).let {
            assertEquals(180.0, it.az, 0.01); assertEquals(0.0, it.alt, 0.01)
        }
        Pointing.fromRotationMatrix(portrait(90.0, 45.0)).let {
            assertEquals(90.0, it.az, 0.01); assertEquals(45.0, it.alt, 0.01)
        }
        Pointing.fromRotationMatrix(portrait(250.0, 30.0), declination = 3.5).let {
            assertEquals(253.5, it.az, 0.01); assertEquals(30.0, it.alt, 0.01)
        }
    }

    @Test
    fun averageHandlesNorthWrap() {
        val avg = Pointing.average(listOf(Direction(358.0, 10.0), Direction(2.0, 20.0)))!!
        assertEquals(0.0, Pointing.offset(avg.az, 0.0), 0.01)
        assertEquals(15.0, avg.alt, 1e-9)
    }

    @Test
    fun extremesKeepOutermostValues() {
        var c = Calibration.startFrom(FieldOfView())
        assertEquals(180.0, c.center, 1e-9)
        c = c.withLeft(110.0).withLeft(100.0).withLeft(120.0)
        c = c.withRight(250.0).withRight(262.0).withRight(240.0)
        c = c.withTop(50.0).withTop(57.4).withTop(40.0)
        val f = c.toFov(FieldOfView())
        assertEquals(100.0, f.azFrom, 0.0)
        assertEquals(262.0, f.azTo, 0.0)
        assertEquals(57.0, f.altMax, 0.0)
        assertEquals(12.0, f.altMin, 0.0) // nicht gemessen → alter Wert
    }

    @Test
    fun extremesAcrossNorth() {
        var c = Calibration.startFrom(FieldOfView(azFrom = 300.0, azTo = 60.0))
        assertEquals(0.0, c.center, 1e-9)
        c = c.withLeft(310.0).withLeft(295.0).withRight(50.0).withRight(70.0)
        val f = c.toFov(FieldOfView(azFrom = 300.0, azTo = 60.0))
        assertEquals(295.0, f.azFrom, 0.0)
        assertEquals(70.0, f.azTo, 0.0)
    }

    @Test
    fun invertedHeightsAreRepaired() {
        val f = Calibration(center = 180.0, top = 8.0).toFov(FieldOfView(altMin = 12.0, altMax = 60.0))
        assertEquals(8.0, f.altMax, 0.0)
        assertEquals(3.0, f.altMin, 0.0)
    }
}
