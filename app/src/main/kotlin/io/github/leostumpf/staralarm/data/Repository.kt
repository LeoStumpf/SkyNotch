package io.github.leostumpf.staralarm.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.leostumpf.staralarm.sky.Plan
import io.github.leostumpf.staralarm.sky.Planner
import io.github.leostumpf.staralarm.sky.SatelliteDef
import io.github.leostumpf.staralarm.sky.Satellites
import io.github.leostumpf.staralarm.sky.Settings
import io.github.leostumpf.staralarm.sky.Sighting
import io.github.leostumpf.staralarm.sky.Weather
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.intOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit

private val Context.store by preferencesDataStore("staralarm")

/** Einstellungen, Caches (Wetter, Bahndaten) und das Berechnen des Plans. */
class Repository(private val ctx: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val http = OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build()
    private val settingsKey = stringPreferencesKey("settings")
    private val notifiedKey = stringSetPreferencesKey("notified")

    val settings: Flow<Settings> = ctx.store.data.map { prefs ->
        prefs[settingsKey]?.let { runCatching { json.decodeFromString<Settings>(it) }.getOrNull() } ?: Settings()
    }

    suspend fun currentSettings(): Settings = settings.first()

    suspend fun save(s: Settings) {
        ctx.store.edit { it[settingsKey] = json.encodeToString(Settings.serializer(), s) }
    }

    suspend fun wasNotified(id: String): Boolean = ctx.store.data.first()[notifiedKey].orEmpty().contains(id)

    suspend fun markNotified(ids: Collection<String>) {
        ctx.store.edit { prefs ->
            // Nur die letzten Einträge behalten, damit die Menge nicht endlos wächst.
            val all = (prefs[notifiedKey].orEmpty() + ids).toList().takeLast(400).toSet()
            prefs[notifiedKey] = all
        }
    }

    /**
     * Berechnet [days] Nächte ab heute (vor 12 Uhr zählt noch die vergangene Nacht).
     * Wetter und ISS-Bahnen werden geladen, wenn erlaubt; ohne Netz geht es ohne sie weiter.
     */
    suspend fun plan(s: Settings, days: Int, refresh: Boolean = false): Plan = withContext(Dispatchers.Default) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val today = LocalDate.now(zone).let { if (LocalTime.now(zone).hour < 12) it.minusDays(1) else it }
        val notes = mutableListOf<String>()

        val weather = if (s.useWeather) weather(s, refresh).also { if (it == null) notes += "Keine Wetterdaten (offline?)." } else null

        val sats = mutableListOf<Sighting>()
        if (s.showSatellites) {
            for (def in Satellites.tracked) {
                val tle = tle(def, refresh)
                if (tle == null) {
                    notes += "Keine Bahndaten für ${def.name} (offline?)."
                    continue
                }
                runCatching { sats += Satellites.passes(def, tle, s, now, hours = 72, zone = zone) }
                    .onFailure { notes += "${def.name}: Bahnberechnung fehlgeschlagen." }
            }
        }
        Planner(s, zone).plan(today, days, sats.filter { it.end > now }, weather).copy(notes = notes)
    }

    // ------------------------------------------------------------------ Wetter (Open-Meteo, ohne Key)

    private val weatherFile get() = File(ctx.filesDir, "weather.json")

    private suspend fun weather(s: Settings, force: Boolean): Weather? = withContext(Dispatchers.IO) {
        val cached = runCatching { json.decodeFromString<Weather>(weatherFile.readText()) }.getOrNull()
        val key = "%.2f,%.2f".format(Locale.US, s.latitude, s.longitude)
        val fresh = cached != null && System.currentTimeMillis() - cached.fetchedAt < 90 * 60_000L &&
            weatherFile.parentFile?.let { File(it, "weather.key").takeIf(File::exists)?.readText() } == key
        if (fresh && !force) return@withContext cached
        val url = "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f&hourly=cloud_cover&forecast_days=7&timezone=GMT&timeformat=unixtime"
            .format(Locale.US, s.latitude, s.longitude)
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code}" }
                val hourly = json.parseToJsonElement(resp.body.string()).jsonObject["hourly"]!!.jsonObject
                val times = hourly["time"]!!.jsonArray.map { it.jsonPrimitive.long * 1000 }
                val clouds = hourly["cloud_cover"]!!.jsonArray.map { it.jsonPrimitive.intOrNull }
                val map = times.zip(clouds).mapNotNull { (t, c) -> c?.let { t to it } }.toMap()
                Weather(System.currentTimeMillis(), map).also {
                    weatherFile.writeText(json.encodeToString(Weather.serializer(), it))
                    File(ctx.filesDir, "weather.key").writeText(key)
                }
            }
        }.getOrElse { cached?.takeIf { System.currentTimeMillis() - it.fetchedAt < 12 * 3_600_000L } }
    }

    // ------------------------------------------------------------------ Bahndaten (CelesTrak)

    private suspend fun tle(def: SatelliteDef, force: Boolean): List<String>? = withContext(Dispatchers.IO) {
        val file = File(ctx.filesDir, "tle_${def.catnr}.txt")
        val age = System.currentTimeMillis() - file.lastModified()
        if (file.exists() && age < 12 * 3_600_000L && !force) return@withContext file.readLines().takeIf { it.size >= 3 }
        val url = "https://celestrak.org/NORAD/elements/gp.php?CATNR=${def.catnr}&FORMAT=TLE"
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                check(resp.isSuccessful) { "HTTP ${resp.code}" }
                val lines = resp.body.string().lines().map { it.trimEnd() }.filter { it.isNotBlank() }
                check(lines.size >= 3 && lines[1].startsWith("1 ") && lines[2].startsWith("2 ")) { "kein TLE" }
                file.writeText(lines.take(3).joinToString("\n"))
                lines.take(3)
            }
        }.getOrElse {
            // Alte Bahndaten taugen ein paar Tage lang noch für grobe Zeiten.
            file.takeIf { it.exists() && age < 5 * 86_400_000L }?.readLines()?.takeIf { it.size >= 3 }
        }
    }
}
