package io.github.leostumpf.staralarm.sky

/** Fester Himmelsort (J2000), z. B. Sternhaufen, Nebel, Galaxie oder Doppelstern. */
data class FixedObject(
    val id: String,
    val name: String,
    val type: FixedType,
    /** Rektaszension in Stunden (J2000). */
    val ra: Double,
    /** Deklination in Grad (J2000). */
    val dec: Double,
    val mag: Double,
    /** Wie lohnend das Objekt in einem kleinen Teleskop ist (0–100), vor Abzügen für Mond/Höhe. */
    val baseScore: Int,
    val tip: String,
)

enum class FixedType(val label: String, val needsDarkSky: Boolean) {
    OPEN_CLUSTER("Offener Sternhaufen", false),
    GLOBULAR("Kugelsternhaufen", true),
    NEBULA("Nebel", true),
    PLANETARY("Planetarischer Nebel", true),
    GALAXY("Galaxie", true),
    DOUBLE("Doppelstern", false),
}

/** Helle Sterne/Haufen, die als Partner für Konjunktionen mit Mond und Planeten interessant sind. */
data class Landmark(val name: String, val ra: Double, val dec: Double)

object Catalog {
    /** Auswahl, die mit kleinem Teleskop auch unter Stadthimmel etwas hergibt. */
    val objects: List<FixedObject> = listOf(
        FixedObject("M42", "Orionnebel (M42)", FixedType.NEBULA, 5.588, -5.39, 4.0, 85,
            "Hellster Nebel am Himmel, mit dem Trapez-Sternchen in der Mitte. Kleine Vergrößerung."),
        FixedObject("M45", "Plejaden (M45)", FixedType.OPEN_CLUSTER, 3.790, 24.12, 1.6, 65,
            "Siebengestirn – breiter als das Okularfeld, kleinste Vergrößerung oder Fernglas."),
        FixedObject("M13", "Herkuleshaufen (M13)", FixedType.GLOBULAR, 16.695, 36.46, 5.8, 70,
            "Schönster Kugelsternhaufen des Nordhimmels. Mittlere Vergrößerung, Rand löst sich auf."),
        FixedObject("M57", "Ringnebel (M57)", FixedType.PLANETARY, 18.893, 33.03, 8.8, 60,
            "Kleiner Rauchring zwischen Beta und Gamma Lyrae. Hohe Vergrößerung hilft."),
        FixedObject("M27", "Hantelnebel (M27)", FixedType.PLANETARY, 19.993, 22.72, 7.5, 60,
            "Großer, heller planetarischer Nebel im Füchschen – Apfelkern-Form."),
        FixedObject("M44", "Krippe / Praesepe (M44)", FixedType.OPEN_CLUSTER, 8.670, 19.67, 3.7, 55,
            "Großer lockerer Haufen im Krebs, ideal mit kleinster Vergrößerung."),
        FixedObject("CHI", "h und χ Persei", FixedType.OPEN_CLUSTER, 2.333, 57.13, 4.3, 60,
            "Doppelsternhaufen – zwei funkelnde Haufen in einem Okularfeld."),
        FixedObject("M31", "Andromedagalaxie (M31)", FixedType.GALAXY, 0.712, 41.27, 3.4, 50,
            "Heller ovaler Kern, unter Stadthimmel nur der Kernbereich. Kleinste Vergrößerung."),
        FixedObject("M11", "Wildentenhaufen (M11)", FixedType.OPEN_CLUSTER, 18.851, -6.27, 5.8, 55,
            "Dichter, reicher Haufen im Schild – sieht aus wie ein Vogelschwarm."),
        FixedObject("M8", "Lagunennebel (M8)", FixedType.NEBULA, 18.060, -24.38, 6.0, 50,
            "Heller Nebel mit Sternhaufen im Schützen, steht bei uns tief im Süden."),
        FixedObject("M17", "Omeganebel (M17)", FixedType.NEBULA, 18.346, -16.17, 6.0, 45,
            "Schwan-/Omega-förmiger Nebelbogen, gut sichtbar auch in kleinen Geräten."),
        FixedObject("M22", "Kugelhaufen M22", FixedType.GLOBULAR, 18.607, -23.90, 5.1, 45,
            "Heller, großer Kugelhaufen im Schützen, tief im Süden."),
        FixedObject("M3", "Kugelhaufen M3", FixedType.GLOBULAR, 13.703, 28.38, 6.2, 45,
            "Heller Kugelhaufen in den Jagdhunden."),
        FixedObject("M5", "Kugelhaufen M5", FixedType.GLOBULAR, 15.310, 2.08, 5.6, 45,
            "Einer der schönsten Kugelhaufen, im Kopf der Schlange."),
        FixedObject("M92", "Kugelhaufen M92", FixedType.GLOBULAR, 17.285, 43.14, 6.3, 40,
            "Kleiner Bruder von M13 im Herkules."),
        FixedObject("M15", "Kugelhaufen M15", FixedType.GLOBULAR, 21.500, 12.17, 6.2, 40,
            "Kompakter Kugelhaufen im Pegasus."),
        FixedObject("M35", "Sternhaufen M35", FixedType.OPEN_CLUSTER, 6.150, 24.33, 5.3, 45,
            "Großer Haufen am Fuß der Zwillinge."),
        FixedObject("M37", "Sternhaufen M37", FixedType.OPEN_CLUSTER, 5.873, 32.55, 5.6, 45,
            "Reichster der drei Fuhrmann-Haufen (M36/M37/M38 liegen nah beieinander)."),
        FixedObject("M41", "Sternhaufen M41", FixedType.OPEN_CLUSTER, 6.783, -20.73, 4.5, 40,
            "Heller Haufen knapp unter Sirius."),
        FixedObject("M47", "Sternhaufen M47", FixedType.OPEN_CLUSTER, 7.610, -14.50, 4.2, 35,
            "Lockerer, heller Haufen im Achterdeck; M46 liegt direkt daneben."),
        FixedObject("N457", "Eulenhaufen (NGC 457)", FixedType.OPEN_CLUSTER, 1.320, 58.29, 6.4, 40,
            "„ET-Haufen“ in der Kassiopeia mit zwei hellen Augen."),
        FixedObject("M39", "Sternhaufen M39", FixedType.OPEN_CLUSTER, 21.530, 48.43, 4.6, 30,
            "Großer, dreieckiger Haufen im Schwan."),
        FixedObject("M1", "Krebsnebel (M1)", FixedType.NEBULA, 5.575, 22.01, 8.4, 30,
            "Supernova-Rest, schwacher ovaler Fleck – nur bei dunklem Himmel."),
        FixedObject("M81", "Galaxien M81/M82", FixedType.GALAXY, 9.926, 69.07, 6.9, 40,
            "Zwei Galaxien in einem Feld: ovale M81, zigarrenförmige M82."),
        FixedObject("M51", "Whirlpool-Galaxie (M51)", FixedType.GALAXY, 13.498, 47.20, 8.4, 30,
            "Zwei Nebelflecken; Spiralarme nur unter dunklem Himmel."),
        FixedObject("M104", "Sombrero-Galaxie (M104)", FixedType.GALAXY, 12.666, -11.62, 8.0, 30,
            "Spindelförmige Galaxie mit Staubband (bei guter Sicht)."),
        FixedObject("M65", "Leo-Triplett (M65/M66)", FixedType.GALAXY, 11.330, 13.08, 9.0, 25,
            "Zwei schwache Galaxien im Löwen, NGC 3628 als dritte daneben."),
        FixedObject("ALB", "Albireo (β Cygni)", FixedType.DOUBLE, 19.512, 27.96, 3.1, 65,
            "Schönster Farb-Doppelstern: goldgelb und blau. Geht auch bei Mondlicht."),
        FixedObject("EPSLYR", "Doppeldoppelstern ε Lyrae", FixedType.DOUBLE, 18.739, 39.67, 4.7, 45,
            "Zwei Paare – bei hoher Vergrößerung wird jedes Paar nochmal doppelt."),
        FixedObject("MIZAR", "Mizar & Alcor", FixedType.DOUBLE, 13.399, 54.93, 2.2, 40,
            "Im Großen Wagen; im Teleskop ist Mizar selbst nochmal doppelt."),
        FixedObject("ALMACH", "Almach (γ Andromedae)", FixedType.DOUBLE, 2.065, 42.33, 2.3, 50,
            "Orange und blau, wie ein kleiner Albireo."),
        FixedObject("CASTOR", "Castor (α Geminorum)", FixedType.DOUBLE, 7.577, 31.89, 1.6, 35,
            "Enges, helles Paar weißer Sterne – mittlere Vergrößerung."),
        FixedObject("ALGIEBA", "Algieba (γ Leonis)", FixedType.DOUBLE, 10.333, 19.84, 2.3, 40,
            "Goldgelbes enges Paar in der Mähne des Löwen."),
    )

    val landmarks: List<Landmark> = listOf(
        Landmark("Regulus", 10.139, 11.97),
        Landmark("Spica", 13.420, -11.16),
        Landmark("Antares", 16.490, -26.43),
        Landmark("Aldebaran", 4.599, 16.51),
        Landmark("Pollux", 7.755, 28.03),
        Landmark("den Plejaden", 3.790, 24.12),
        Landmark("der Krippe (M44)", 8.670, 19.67),
    )
}

/** Meteorstrom mit (gemitteltem) Maximumsdatum: Nacht vom [month]/[day] auf den Folgetag. */
data class MeteorShower(
    val name: String,
    val month: Int,
    val day: Int,
    val zhr: Int,
    val ra: Double,
    val dec: Double,
)

object Meteors {
    val showers = listOf(
        MeteorShower("Quadrantiden", 1, 3, 110, 15.33, 49.5),
        MeteorShower("Lyriden", 4, 22, 18, 18.07, 33.3),
        MeteorShower("Eta-Aquariiden", 5, 5, 50, 22.53, -1.0),
        MeteorShower("Perseiden", 8, 12, 100, 3.13, 58.0),
        MeteorShower("Draconiden", 10, 8, 10, 17.47, 54.0),
        MeteorShower("Orioniden", 10, 21, 20, 6.33, 15.8),
        MeteorShower("Leoniden", 11, 17, 15, 10.27, 21.6),
        MeteorShower("Geminiden", 12, 13, 150, 7.47, 32.3),
        MeteorShower("Ursiden", 12, 22, 10, 14.47, 75.3),
    )
}
