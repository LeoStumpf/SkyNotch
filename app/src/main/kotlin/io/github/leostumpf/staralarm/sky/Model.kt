package io.github.leostumpf.staralarm.sky

import java.time.LocalDate

enum class Kind(val label: String) {
    MOON("Mond"),
    PLANET("Planet"),
    DEEP_SKY("Deep Sky"),
    DOUBLE("Doppelstern"),
    CONJUNCTION("Begegnung"),
    METEORS("Sternschnuppen"),
    SATELLITE("Raumstation"),
    ECLIPSE("Finsternis"),
}

data class TrackPoint(val t: Long, val az: Double, val alt: Double)

/** Ein Objekt/Ereignis, das in einer Nacht von deinem Platz aus im Sichtfeld steht. */
data class Sighting(
    /** Stabil über Neuberechnungen, z. B. „Saturn@2026-11-29“ (für „schon gemeldet“). */
    val id: String,
    val kind: Kind,
    val title: String,
    val detail: String,
    val start: Long,
    val end: Long,
    val best: Long,
    val bestAz: Double,
    val bestAlt: Double,
    val mag: Double?,
    val score: Int,
    val nakedEye: Boolean = false,
    /** Bahn über die ganze Nacht (auch außerhalb des Sichtfelds) für das Diagramm. */
    val track: List<TrackPoint> = emptyList(),
    /** Mittlere Bewölkung im Fenster, falls Wetterdaten vorliegen. */
    val cloudPct: Int? = null,
)

data class Night(
    /** Datum des Abends, an dem die Nacht beginnt. */
    val date: LocalDate,
    /** Sonne unter −6° (bürgerliche Dämmerung vorbei) … wieder darüber. */
    val dusk: Long?,
    val dawn: Long?,
    /** Sonne unter −12° (für Nebel/Galaxien). */
    val darkStart: Long?,
    val darkEnd: Long?,
    val moonIllum: Double,
    val moonPhaseName: String,
    val sightings: List<Sighting>,
    val cloudPct: Int? = null,
) {
    val best: Sighting? get() = sightings.maxByOrNull { it.score }
}

/** Besonderes Ereignis im kommenden Jahr (Finsternis, Opposition, Meteorstrom …). */
data class Special(
    val id: String,
    val time: Long,
    val title: String,
    val detail: String,
    /** true = steht im Balkon-Sichtfeld, false = nur außerhalb, null = nicht bewertet. */
    val inFov: Boolean?,
    val score: Int,
)

data class Plan(
    val computedAt: Long,
    val nights: List<Night>,
    val specials: List<Special>,
    /** Hinweise zu fehlenden Daten (kein Netz für Wetter/ISS …). */
    val notes: List<String> = emptyList(),
)
