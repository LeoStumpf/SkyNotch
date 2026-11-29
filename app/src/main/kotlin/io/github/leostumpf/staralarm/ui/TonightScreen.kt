package io.github.leostumpf.staralarm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.clickable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.leostumpf.staralarm.sky.FieldOfView
import io.github.leostumpf.staralarm.sky.Fmt
import io.github.leostumpf.staralarm.sky.Kind
import io.github.leostumpf.staralarm.sky.Night
import io.github.leostumpf.staralarm.sky.Settings
import io.github.leostumpf.staralarm.sky.Sighting
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFmt = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)

@Composable
fun TonightScreen(state: UiState, s: Settings, onSelect: (Int) -> Unit, onRefresh: () -> Unit) {
    val plan = state.plan
    if (plan == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(Modifier.padding(8.dp))
                Text(state.error ?: "Berechne den Himmel …", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }
    val idx = state.nightIndex.coerceIn(0, plan.nights.lastIndex)
    val night = plan.nights[idx]
    val red = s.nightMode

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onSelect(idx - 1) }, enabled = idx > 0) { Text("◀") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        when (idx) { 0 -> "Heute Nacht"; 1 -> "Morgen Nacht"; else -> "Nacht" },
                        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                    )
                    Text(dateFmt.format(night.date), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { onSelect(idx + 1) }, enabled = idx < plan.nights.lastIndex) { Text("▶") }
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        item { NightHeader(night) }
        item {
            val shown = night.sightings.filter { it.track.isNotEmpty() || it.kind == Kind.SATELLITE }.take(8)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(10.dp)) {
                    Text("Blick vom Balkon", style = MaterialTheme.typography.labelLarge)
                    SkyChart(s.fov, shown, red = red)
                    Text(
                        "Helles Feld = dein Sichtfeld (Az ${s.fov.azFrom.toInt()}°–${s.fov.azTo.toInt()}°, Höhe ${s.fov.altMin.toInt()}°–${s.fov.altMax.toInt()}°). Punkt = beste Zeit.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (night.sightings.isEmpty()) {
            item {
                Text(
                    "Heute steht nichts Lohnendes lange genug in deinem Sichtfeld.",
                    Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(night.sightings, key = { it.id }) { SightingCard(it, s) }
        item {
            Column(Modifier.padding(vertical = 8.dp)) {
                plan.notes.forEach { Text("ⓘ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                TextButton(onClick = onRefresh) { Text("Neu berechnen (Wetter + Bahndaten laden)") }
                Text(
                    "Berechnet ${Fmt.day(plan.computedAt)} ${Fmt.time(plan.computedAt)} für ${s.locationName}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun NightHeader(night: Night) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.padding(12.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Info("Dunkel ab", night.dusk?.let { Fmt.time(it) } ?: "–")
                Info("Richtig dunkel", if (night.darkStart != null && night.darkEnd != null) Fmt.range(night.darkStart, night.darkEnd) else "nie")
                Info("Hell ab", night.dawn?.let { Fmt.time(it) } ?: "–")
            }
            Column(horizontalAlignment = Alignment.End) {
                Info("Mond", "${night.moonPhaseName}, ${(night.moonIllum * 100).toInt()} %")
                Info("Wolken", night.cloudPct?.let { "$it %" } ?: "keine Daten")
            }
        }
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row {
        Text("$label: ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun ScoreBadge(score: Int) {
    val scheme = MaterialTheme.colorScheme
    val c = when {
        score >= 80 -> scheme.secondary
        score >= 60 -> scheme.primary
        else -> scheme.onSurfaceVariant
    }
    Surface(shape = CircleShape, color = c.copy(alpha = 0.18f)) {
        Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
            Text("$score", color = c, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SightingCard(it: Sighting, s: Settings) {
    var open by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Card(
        Modifier.fillMaxWidth().clickable { open = !open },
        colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerHigh),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
            ScoreBadge(it.score)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(it.title, fontWeight = FontWeight.SemiBold)
                Text(
                    "${Fmt.range(it.start, it.end)} · am besten ${Fmt.time(it.best)} im ${FieldOfView.compass(it.bestAz)}, ${it.bestAlt.toInt()}° hoch",
                    style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    Chip(it.kind.label)
                    if (it.nakedEye) Chip("bloßes Auge")
                    it.mag?.let { m -> Chip("%.1f mag".format(m)) }
                    it.cloudPct?.let { c -> Chip("☁ $c %", warn = c > s.maxCloudPct) }
                }
                if (open) {
                    Text(it.detail, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
                    Text(
                        "Azimut ${it.bestAz.toInt()}° (0 = Nord, 180 = Süd)",
                        style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun Chip(text: String, warn: Boolean = false) {
    val c = if (warn) Color(0xFFFF8A65) else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(shape = RoundedCornerShape(6.dp), color = c.copy(alpha = 0.14f)) {
        Text(text, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, color = c)
    }
}
