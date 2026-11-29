package io.github.leostumpf.staralarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.leostumpf.staralarm.sky.Fmt
import io.github.leostumpf.staralarm.sky.Kind
import io.github.leostumpf.staralarm.sky.Settings
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dayFmt = DateTimeFormatter.ofPattern("EEE d. MMM", Locale.GERMANY)

@Composable
fun OutlookScreen(state: UiState, s: Settings, onOpenNight: (Int) -> Unit) {
    val plan = state.plan ?: return
    var onlyGood by rememberSaveable { mutableStateOf(true) }

    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Besondere Ereignisse (12 Monate)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        items(plan.specials.filter { it.score >= 40 }, key = { it.id }) { sp ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ScoreBadge(sp.score)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sp.title, fontWeight = FontWeight.Medium)
                        Text("${Fmt.dayYear(sp.time)}, ${Fmt.time(sp.time)}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(sp.detail, style = MaterialTheme.typography.bodySmall)
                        when (sp.inFov) {
                            true -> Chip("im Sichtfeld")
                            false -> Chip("außerhalb des Sichtfelds", warn = true)
                            null -> {}
                        }
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Die nächsten ${plan.nights.size} Nächte", style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                FilterChip(selected = onlyGood, onClick = { onlyGood = !onlyGood }, label = { Text("ab ${s.minScore} Punkten") })
            }
        }
        itemsIndexed(plan.nights) { i, night ->
            val top = night.sightings
                .filter { !onlyGood || it.score >= s.minScore }
                .take(4)
            Card(
                Modifier.fillMaxWidth().clickable { onOpenNight(i) },
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
            ) {
                Column(Modifier.padding(10.dp)) {
                    Row {
                        Text(dayFmt.format(night.date), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            "Mond ${(night.moonIllum * 100).toInt()} %" + (night.cloudPct?.let { " · ☁ $it %" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (top.isEmpty()) {
                        Text("nichts Besonderes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    top.forEach { sg ->
                        val star = if (sg.kind == Kind.CONJUNCTION || sg.kind == Kind.ECLIPSE || sg.kind == Kind.METEORS) "★ " else ""
                        Text(
                            "$star${sg.title.substringBefore(" (")} · ${Fmt.range(sg.start, sg.end)} · ${sg.score}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}
