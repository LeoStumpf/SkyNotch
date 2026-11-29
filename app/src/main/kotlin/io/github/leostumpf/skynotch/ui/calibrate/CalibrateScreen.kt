package io.github.leostumpf.skynotch.ui.calibrate

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.hardware.SensorManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.leostumpf.skynotch.sky.Calibration
import io.github.leostumpf.skynotch.sky.FieldOfView
import io.github.leostumpf.skynotch.sky.Settings
import io.github.leostumpf.skynotch.ui.SkyChart

private enum class Step(val label: String, val vertical: Boolean, val hint: String) {
    LEFT("Links", true,
        "Dreh dich nach links (Osten), bis die senkrechte Linie genau auf der Wandkante liegt, und tippe „Messen“."),
    RIGHT("Rechts", true,
        "Jetzt nach rechts (Westen) zur anderen Wandkante drehen, Linie auf die Kante, „Messen“."),
    TOP("Oben", false,
        "Handy nach oben kippen, bis die waagerechte Linie an der Balkondecke liegt, „Messen“."),
    BOTTOM("Unten", false,
        "Optional: nach unten kippen, bis die Linie auf Geländer oder Hausdächern liegt, „Messen“."),
}

/**
 * Sichtfeld mit Kamera + Lagesensor vermessen. Pro Kante zählt der äußerste Wert, man darf also auf dem
 * Balkon herumgehen und mehrfach messen.
 */
@Composable
fun CalibrateScreen(s: Settings, onApply: (FieldOfView) -> Unit, onCancel: () -> Unit) {
    val ctx = LocalContext.current
    val tracker = rememberOrientation(s.latitude, s.longitude, s.elevationM)
    var step by remember { mutableStateOf(Step.LEFT) }
    var cal by remember { mutableStateOf(Calibration.startFrom(s.fov)) }
    var showResult by remember { mutableStateOf(false) }
    var camOk by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val camPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camOk = it }
    LaunchedEffect(Unit) { if (!camOk) camPermission.launch(Manifest.permission.CAMERA) }

    // Bildschirm an lassen und Hochformat sperren, damit beim Drehen nichts neu startet.
    val view = LocalView.current
    DisposableEffect(Unit) {
        val activity = ctx as? Activity
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            if (before != null) activity.requestedOrientation = before
        }
    }
    BackHandler { if (showResult) showResult = false else onCancel() }

    if (showResult) {
        ResultView(s.fov, cal.toFov(s.fov), onApply = { onApply(cal.toFov(s.fov)) }, onBack = { showResult = false }, onCancel = onCancel)
        return
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (camOk) CameraPreview()
        Crosshair(step.vertical)

        val panel = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(10.dp)
        Column(Modifier.statusBarsPadding().padding(10.dp).fillMaxWidth().then(panel)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Step.entries.forEach { st ->
                    val done = when (st) {
                        Step.LEFT -> cal.left != null
                        Step.RIGHT -> cal.right != null
                        Step.TOP -> cal.top != null
                        Step.BOTTOM -> cal.bottom != null
                    }
                    FilterChip(selected = step == st, onClick = { step = st }, label = { Text(if (done) "${st.label} ✓" else st.label) })
                }
            }
            Text(step.hint, color = Color.White, style = MaterialTheme.typography.bodyMedium)
            if (!camOk) Text("Ohne Kamera-Berechtigung nur Fadenkreuz – Handy an der Kante entlang halten.", color = Color(0xFFFFB74D),
                style = MaterialTheme.typography.bodySmall)
            if (!tracker.available) {
                Text("Dieses Gerät hat keinen Lagesensor – Vermessen nicht möglich.", color = Color(0xFFFF8A65))
            } else if (tracker.accuracy <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
                Text("Kompass ungenau: Handy ein paar Mal in einer liegenden Acht schwenken, Abstand zu Metallgeländer halten.",
                    color = Color(0xFFFFB74D), style = MaterialTheme.typography.bodySmall)
            }
        }

        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(10.dp).fillMaxWidth().then(panel)) {
            val d = tracker.live
            Text(
                if (d == null) "Warte auf Sensor …" else "Azimut %.0f° (%s) · Höhe %.0f°".format(d.az, FieldOfView.compass(d.az), d.alt),
                color = Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium,
            )
            Text(measuredText(cal), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
            SkyChart(cal.toFov(s.fov), emptyList())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(enabled = tracker.available, onClick = {
                    tracker.steady()?.let { m ->
                        cal = when (step) {
                            Step.LEFT -> cal.withLeft(m.az)
                            Step.RIGHT -> cal.withRight(m.az)
                            Step.TOP -> cal.withTop(m.alt)
                            Step.BOTTOM -> cal.withBottom(m.alt)
                        }
                    }
                }) { Text("Messen") }
                OutlinedButton(onClick = {
                    cal = when (step) {
                        Step.LEFT -> cal.copy(left = null)
                        Step.RIGHT -> cal.copy(right = null)
                        Step.TOP -> cal.copy(top = null)
                        Step.BOTTOM -> cal.copy(bottom = null)
                    }
                }) { Text("Zurücksetzen", color = Color.White) }
                Box(Modifier.weight(1f))
                TextButton(enabled = !cal.isEmpty, onClick = { showResult = true }) { Text("Fertig") }
            }
            TextButton(onClick = onCancel) { Text("Abbrechen", color = Color.White.copy(alpha = 0.7f)) }
        }
    }
}

private fun measuredText(c: Calibration): String {
    fun f(v: Double?) = v?.let { "%.0f°".format(it) } ?: "–"
    return "Gemessen: links ${f(c.left)} · rechts ${f(c.right)} · oben ${f(c.top)} · unten ${f(c.bottom)}"
}

@Composable
private fun Crosshair(vertical: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height / 2)
        val line = Color(0xFFFFD166)
        val stroke = 3.dp.toPx()
        if (vertical) drawLine(line, Offset(c.x, 0f), Offset(c.x, size.height), stroke)
        else drawLine(line, Offset(0f, c.y), Offset(size.width, c.y), stroke)
        drawCircle(Color.White, 14.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
        drawLine(Color.White, Offset(c.x - 24.dp.toPx(), c.y), Offset(c.x + 24.dp.toPx(), c.y), 1.dp.toPx())
        drawLine(Color.White, Offset(c.x, c.y - 24.dp.toPx()), Offset(c.x, c.y + 24.dp.toPx()), 1.dp.toPx())
    }
}

@Composable
private fun CameraPreview() {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val providerFuture = remember { ProcessCameraProvider.getInstance(ctx) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            PreviewView(c).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                providerFuture.addListener({
                    runCatching {
                        val provider = providerFuture.get()
                        val preview = Preview.Builder().build().also { it.setSurfaceProvider(surfaceProvider) }
                        provider.unbindAll()
                        provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview)
                    }
                }, ContextCompat.getMainExecutor(c))
            }
        },
    )
    DisposableEffect(Unit) {
        onDispose { runCatching { providerFuture.get().unbindAll() } }
    }
}

@Composable
private fun ResultView(old: FieldOfView, new: FieldOfView, onApply: () -> Unit, onBack: () -> Unit, onCancel: () -> Unit) {
    fun desc(f: FieldOfView) = "Azimut ${f.azFrom.toInt()}° (${FieldOfView.compass(f.azFrom)}) bis ${f.azTo.toInt()}° (${FieldOfView.compass(f.azTo)}), " +
        "${f.azSpan.toInt()}° breit · Höhe ${f.altMin.toInt()}°–${f.altMax.toInt()}°"
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Neues Sichtfeld", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        SkyChart(new, emptyList())
        Text(desc(new))
        Text("Bisher", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        SkyChart(old, emptyList())
        Text(desc(old), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Nicht gemessene Kanten bleiben wie bisher. Feinjustieren geht danach mit den Schiebereglern.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onApply) { Text("Übernehmen") }
            OutlinedButton(onClick = onBack) { Text("Weiter messen") }
            TextButton(onClick = onCancel) { Text("Verwerfen") }
        }
    }
}
