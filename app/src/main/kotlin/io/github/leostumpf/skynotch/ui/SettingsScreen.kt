package io.github.leostumpf.skynotch.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.leostumpf.skynotch.sky.FieldOfView
import io.github.leostumpf.skynotch.sky.Settings
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(s: Settings, state: UiState, vm: MainViewModel, onCalibrate: () -> Unit) {
    val ctx = LocalContext.current
    var locMsg by remember { mutableStateOf<String?>(null) }
    val locPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        locMsg = if (ok) useLocation(ctx, vm) else "Standort-Berechtigung abgelehnt."
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Section("Standort") {
            TextSetting("Name", s.locationName) { v -> vm.update { it.copy(locationName = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NumberSetting("Breite °N", s.latitude, Modifier.weight(1f)) { v -> vm.update { it.copy(latitude = v.coerceIn(-89.9, 89.9)) } }
                NumberSetting("Länge °O", s.longitude, Modifier.weight(1f)) { v -> vm.update { it.copy(longitude = v.coerceIn(-180.0, 180.0)) } }
                NumberSetting("Höhe m", s.elevationM, Modifier.weight(0.8f)) { v -> vm.update { it.copy(elevationM = v.coerceIn(-100.0, 5000.0)) } }
            }
            OutlinedButton(onClick = {
                if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    locMsg = useLocation(ctx, vm)
                } else locPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            }) { Text("Aktuellen Standort übernehmen") }
            locMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }

        Section("Sichtfeld vom Balkon") {
            SkyChart(s.fov, emptyList(), red = s.nightMode)
            Button(onClick = onCalibrate) { Text("Mit der Kamera vermessen") }
            Hint("Auf dem Balkon: Kamera auf die Wandkanten und die Decke richten, das Handy misst die Winkel mit Kompass und Lagesensor.")
            Hint("Azimut: 0° = Nord, 90° = Ost, 180° = Süd, 270° = West. Der Bereich läuft im Uhrzeigersinn von „von“ nach „bis“.")
            SliderSetting("Azimut von", s.fov.azFrom, 0f..360f, 72, { "${it.roundToInt()}° (${FieldOfView.compass(it)})" }) { v ->
                vm.update { it.copy(fov = it.fov.copy(azFrom = v)) }
            }
            SliderSetting("Azimut bis", s.fov.azTo, 0f..360f, 72, { "${it.roundToInt()}° (${FieldOfView.compass(it)})" }) { v ->
                vm.update { it.copy(fov = it.fov.copy(azTo = v)) }
            }
            SliderSetting("Mindesthöhe (Geländer, Häuser)", s.fov.altMin, 0f..45f, 45, { "${it.roundToInt()}°" }) { v ->
                vm.update { it.copy(fov = it.fov.copy(altMin = v.coerceAtMost(it.fov.altMax - 5))) }
            }
            SliderSetting("Maximale Höhe (Balkondecke)", s.fov.altMax, 15f..90f, 75, { "${it.roundToInt()}°" }) { v ->
                vm.update { it.copy(fov = it.fov.copy(altMax = v.coerceAtLeast(it.fov.altMin + 5))) }
            }
            Hint("Tipp: Höhe messen – Arm ausgestreckt, eine Faust ≈ 10°. Oder eine Kompass-/Neigungs-App am Teleskop.")
        }

        Section("Was soll gezeigt werden?") {
            SliderSetting("Grenzgröße (Teleskop + Stadthimmel)", s.limitingMag, 5f..13f, 16, { "%.1f mag".format(it) }) { v ->
                vm.update { it.copy(limitingMag = v) }
            }
            SliderSetting("Mindestens so lange im Sichtfeld", s.minMinutes.toDouble(), 10f..120f, 11, { "${it.roundToInt()} min" }) { v ->
                vm.update { it.copy(minMinutes = v.roundToInt()) }
            }
            SwitchSetting("Deep Sky (Nebel, Haufen, Galaxien, Doppelsterne)", s.showDeepSky) { v -> vm.update { it.copy(showDeepSky = v) } }
            SwitchSetting("Bloßes Auge (Meteorströme)", s.showNakedEye) { v -> vm.update { it.copy(showNakedEye = v) } }
            SwitchSetting("ISS & Tiangong (Bahndaten aus dem Netz)", s.showSatellites) { v -> vm.update { it.copy(showSatellites = v) } }
        }

        Section("Benachrichtigungen") {
            SwitchSetting("Tägliche Meldung, wenn sich's lohnt", s.notifyEnabled) { v -> vm.update { it.copy(notifyEnabled = v) } }
            SliderSetting("Uhrzeit", s.notifyHour + s.notifyMinute / 60.0, 8f..23.75f, 63, {
                "%02d:%02d".format(it.toInt(), ((it - it.toInt()) * 60).roundToInt())
            }) { v -> vm.update { it.copy(notifyHour = v.toInt(), notifyMinute = ((v - v.toInt()) * 60).roundToInt().coerceIn(0, 59)) } }
            SliderSetting("Ab Punktzahl melden", s.minScore.toDouble(), 30f..95f, 13, { "${it.roundToInt()}" }) { v ->
                vm.update { it.copy(minScore = v.roundToInt()) }
            }
            SliderSetting("Besondere Ereignisse vorher ankündigen", s.advanceDays.toDouble(), 0f..14f, 14, { "${it.roundToInt()} Tage" }) { v ->
                vm.update { it.copy(advanceDays = v.roundToInt()) }
            }
            SliderSetting("ISS-Wecker vorher", s.satLeadMinutes.toDouble(), 0f..60f, 12, { if (it < 1) "aus" else "${it.roundToInt()} min" }) { v ->
                vm.update { it.copy(satLeadMinutes = v.roundToInt()) }
            }
            SwitchSetting("Wetter berücksichtigen (Open-Meteo)", s.useWeather) { v -> vm.update { it.copy(useWeather = v) } }
            SliderSetting("Höchstens so bewölkt", s.maxCloudPct.toDouble(), 10f..100f, 9, { "${it.roundToInt()} %" }) { v ->
                vm.update { it.copy(maxCloudPct = v.roundToInt()) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = vm::testNotification) { Text("Test-Meldung") }
                OutlinedButton(onClick = vm::runDailyNow) { Text("Jetzt prüfen") }
            }
        }

        Section("Anzeige") {
            SwitchSetting("Nachtmodus (rot, schont die Dunkeladaption)", s.nightMode) { v -> vm.update { it.copy(nightMode = v) } }
        }
        Hint("Berechnung offline mit Astronomy Engine. Wetter: open-meteo.com, Bahndaten: celestrak.org. Punkte: wie lohnend das Objekt im kleinen Teleskop ist, abzüglich Mondlicht und geringer Höhe.")
    }
}

@SuppressLint("MissingPermission")
private fun useLocation(ctx: Context, vm: MainViewModel): String {
    val lm = ctx.getSystemService(LocationManager::class.java)
    val loc = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
        ?: return "Kein Standort bekannt – kurz Google Maps o. Ä. öffnen und nochmal versuchen."
    vm.update {
        it.copy(
            locationName = "Mein Standort",
            latitude = (loc.latitude * 10000).roundToInt() / 10000.0,
            longitude = (loc.longitude * 10000).roundToInt() / 10000.0,
            elevationM = if (loc.hasAltitude()) loc.altitude.roundToInt().toDouble() else it.elevationM,
        )
    }
    return "Übernommen: %.4f° N, %.4f° O".format(loc.latitude, loc.longitude)
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SliderSetting(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    format: (Double) -> String,
    onDone: (Double) -> Unit,
) {
    // Lokaler Wert während des Ziehens, gespeichert wird erst beim Loslassen.
    var v by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column {
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(format(v.toDouble()), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
        Slider(value = v, onValueChange = { v = it }, valueRange = range, steps = (steps - 1).coerceAtLeast(0), onValueChangeFinished = { onDone(v.toDouble()) })
    }
}

@Composable
private fun SwitchSetting(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun TextSetting(label: String, value: String, onDone: (String) -> Unit) =
    DebouncedField(label, value, { it }, { it }, Modifier.fillMaxWidth(), KeyboardOptions.Default, onDone)

@Composable
private fun NumberSetting(label: String, value: Double, modifier: Modifier, onDone: (Double) -> Unit) =
    DebouncedField(
        label, value,
        { String.format(Locale.US, "%.4f", it).trimEnd('0').trimEnd('.') },
        { it.replace(',', '.').toDoubleOrNull() },
        modifier, KeyboardOptions(keyboardType = KeyboardType.Decimal), onDone,
    )

/** Textfeld, das erst nach kurzer Tipppause speichert und externe Änderungen (z. B. GPS) übernimmt. */
@Composable
private fun <T> DebouncedField(
    label: String,
    value: T,
    format: (T) -> String,
    parse: (String) -> T?,
    modifier: Modifier,
    keyboard: KeyboardOptions,
    onDone: (T) -> Unit,
) {
    var text by remember { mutableStateOf(format(value)) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(value) { if (!editing) text = format(value) }
    LaunchedEffect(text, editing) {
        if (editing) {
            delay(800)
            parse(text)?.let(onDone)
            editing = false
        }
    }
    OutlinedTextField(
        value = text, onValueChange = { text = it; editing = true }, label = { Text(label) }, singleLine = true,
        keyboardOptions = keyboard, modifier = modifier,
    )
}
