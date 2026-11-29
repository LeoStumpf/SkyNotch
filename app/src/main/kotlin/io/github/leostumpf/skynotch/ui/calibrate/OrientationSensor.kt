package io.github.leostumpf.skynotch.ui.calibrate

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import io.github.leostumpf.skynotch.sky.Direction
import io.github.leostumpf.skynotch.sky.Pointing

/**
 * Liest den Rotationsvektor (Kompass + Gyroskop + Beschleunigung, vom System fusioniert) und liefert die
 * Blickrichtung der Rückkamera, bezogen auf geografisch Nord.
 */
class OrientationTracker(ctx: Context, lat: Double, lon: Double, elevationM: Double) : SensorEventListener {
    private val sm = ctx.getSystemService(SensorManager::class.java)
    private val sensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val declination = GeomagneticField(lat.toFloat(), lon.toFloat(), elevationM.toFloat(), System.currentTimeMillis())
        .declination.toDouble()
    private val samples = ArrayDeque<Pair<Long, Direction>>()
    private val matrix = FloatArray(9)
    private var lastUi = 0L

    val available get() = sensor != null

    /** Für die Anzeige, ca. 15× pro Sekunde aktualisiert. */
    var live by mutableStateOf<Direction?>(null)
        private set

    /** SensorManager.SENSOR_STATUS_* des Kompasses. */
    var accuracy by mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
        private set

    fun start() {
        sensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sm.unregisterListener(this)

    /** Geglätteter Wert der letzten halben Sekunde – das wird beim Antippen von „Messen“ gespeichert. */
    @Synchronized
    fun steady(): Direction? {
        val now = SystemClock.elapsedRealtime()
        return Pointing.average(samples.filter { now - it.first <= 500 }.map { it.second })
    }

    @Synchronized
    override fun onSensorChanged(event: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(matrix, event.values)
        val d = Pointing.fromRotationMatrix(matrix, declination)
        val now = SystemClock.elapsedRealtime()
        samples.addLast(now to d)
        while (samples.isNotEmpty() && now - samples.first().first > 1000) samples.removeFirst()
        if (now - lastUi > 66) {
            lastUi = now
            live = Pointing.average(samples.filter { now - it.first <= 200 }.map { it.second })
        }
        // Manche Geräte melden die Genauigkeit im Rotationsvektor nicht über onAccuracyChanged.
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        this.accuracy = accuracy
    }
}

@Composable
fun rememberOrientation(lat: Double, lon: Double, elevationM: Double): OrientationTracker {
    val ctx = LocalContext.current
    val tracker = remember(lat, lon) { OrientationTracker(ctx, lat, lon, elevationM) }
    DisposableEffect(tracker) {
        tracker.start()
        onDispose { tracker.stop() }
    }
    return tracker
}
