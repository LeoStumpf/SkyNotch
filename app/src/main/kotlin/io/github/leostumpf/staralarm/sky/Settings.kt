package io.github.leostumpf.staralarm.sky

import kotlinx.serialization.Serializable

/**
 * Alles, was die Berechnung braucht: Standort, Sichtfeld vom Balkon, Teleskop und Benachrichtigungen.
 * Standard: Balkon in Neu-Ulm mit Blick nach Süden, 170° breit, nicht ganz bis zum Zenit.
 */
@Serializable
data class Settings(
    val locationName: String = "Neu-Ulm",
    val latitude: Double = 48.3925,
    val longitude: Double = 10.0118,
    val elevationM: Double = 470.0,
    val fov: FieldOfView = FieldOfView(),
    /** Grenzgröße, die das Teleskop am (Stadt-)Himmel noch sinnvoll zeigt. */
    val limitingMag: Double = 9.0,
    /** Mindestdauer im Sichtfeld, damit sich das Aufbauen lohnt. */
    val minMinutes: Int = 20,
    val showDeepSky: Boolean = true,
    val showNakedEye: Boolean = true,
    val showSatellites: Boolean = true,
    val notifyEnabled: Boolean = true,
    /** Uhrzeit (lokal) der täglichen „Heute Nacht“-Meldung. */
    val notifyHour: Int = 17,
    val notifyMinute: Int = 0,
    /** Nur melden, wenn der beste Eintrag der Nacht mindestens so viele Punkte hat. */
    val minScore: Int = 60,
    /** Besondere Ereignisse (Finsternis, enge Konjunktion, Opposition) so viele Tage vorher ankündigen. */
    val advanceDays: Int = 3,
    /** ISS-Überflüge so viele Minuten vorher melden (0 = aus). */
    val satLeadMinutes: Int = 15,
    val useWeather: Boolean = true,
    /** Maximal erlaubte mittlere Bewölkung (%) im Beobachtungsfenster für eine Meldung. */
    val maxCloudPct: Int = 60,
    val nightMode: Boolean = false,
)

/**
 * Sichtfeld vom Balkon: Azimut-Bereich (im Uhrzeigersinn von [azFrom] nach [azTo], Nord = 0°, Ost = 90°,
 * Süd = 180°, West = 270°) und Höhenbereich über dem Horizont (Geländer/Häuser unten, Balkondecke oben).
 * Der Bereich darf über Nord laufen (z. B. 300° → 60°).
 */
@Serializable
data class FieldOfView(
    val azFrom: Double = 95.0,
    val azTo: Double = 265.0,
    val altMin: Double = 12.0,
    val altMax: Double = 60.0,
) {
    val azSpan: Double get() = norm(azTo - azFrom).let { if (it == 0.0) 360.0 else it }

    fun containsAz(az: Double): Boolean = norm(az - azFrom) <= azSpan

    fun contains(az: Double, alt: Double): Boolean = alt in altMin..altMax && containsAz(az)

    /** Grobe Beschreibung für Notizen, z. B. „tief im Südosten“. */
    companion object {
        fun norm(a: Double): Double = ((a % 360.0) + 360.0) % 360.0

        fun compass(az: Double): String {
            val names = listOf("N", "NO", "O", "SO", "S", "SW", "W", "NW")
            return names[((norm(az) + 22.5) / 45.0).toInt() % 8]
        }
    }
}
