# SkyNotch

Android-App (`io.github.leostumpf.skynotch`), die meldet, wann sich das kleine Teleskop auf dem
Balkon lohnt – berechnet für **deinen Standort und dein eingeschränktes Sichtfeld**.

## Was die App macht
- **Sichtfeld** einstellbar: Azimut von/bis (auch über Nord), Mindesthöhe (Geländer, Häuser) und
  Maximalhöhe (Balkondecke). Standard: Neu-Ulm, Blick nach Süden, 95°–265° (170° breit), 12°–60° hoch.
- **Sichtfeld vermessen** (Einstellungen → „Mit der Kamera vermessen“): Kamerabild mit Fadenkreuz,
  Linie auf linke/rechte Wandkante, Balkondecke und (optional) Geländer legen und „Messen“ tippen.
  Richtung kommt vom Rotationsvektor-Sensor (Kompass + Gyro), korrigiert um die Missweisung.
  Man darf herumgehen und mehrfach messen – pro Kante zählt der äußerste Wert.
- **Heute**: Dämmerung, Mondphase, Bewölkung, Panorama „Blick vom Balkon“ mit den Bahnen der Objekte
  und eine Liste mit Zeitfenster, bester Zeit, Richtung, Höhe und Punktzahl (0–100).
- **Vorschau**: 30 Nächte im Überblick + besondere Ereignisse der nächsten 12 Monate
  (Mond-/Sonnenfinsternisse, Oppositionen, Merkur/Venus-Elongationen, Meteorströme).
- **Objekte**: Mond, Planeten, ~30 Deep-Sky-Objekte und Doppelsterne für kleine Teleskope,
  Begegnungen (Mond/Planeten untereinander und mit hellen Sternen/Haufen), Meteorströme,
  sichtbare Überflüge von ISS und Tiangong.
- **Bewertung**: wie lohnend im kleinen Teleskop, minus Mondlicht (bei Nebeln/Galaxien stark) und
  geringe Höhe. Objekte müssen eine Mindestzeit im Sichtfeld stehen.
- **Benachrichtigungen** (WorkManager): täglich zur eingestellten Uhrzeit „Heute lohnt sich's: …“
  (nur ab Punktschwelle und wenn nicht zu bewölkt), Vorwarnung X Tage vor besonderen Ereignissen,
  ISS-Wecker X Minuten vor einem sichtbaren Überflug.
- **Nachtmodus** (rot auf schwarz) für die Dunkeladaption.

## Datenquellen
- Astronomie offline: [Astronomy Engine](https://github.com/cosinekitty/astronomy) (MIT), als
  Quelldatei eingebunden unter `app/src/main/kotlin/io/github/cosinekitty/astronomy/`.
- Satellitenbahnen: TLE von celestrak.org, Bahnrechnung mit predict4java (SGP4).
- Wetter: open-meteo.com (stündliche Bewölkung, ohne API-Key). Abschaltbar.

## Bauen
```
./gradlew testDebugUnitTest          # JVM-Tests (Planner, Sichtfeld)
./gradlew assembleRelease            # signiert mit ~/skynotch-release-keystore.jks
xiaomi install app/build/outputs/apk/release/app-release.apk
```
versionCode = Commit-Zeit von HEAD → vor dem Release-Build committen.

## Ideen für später
- Horizontprofil statt Rechteck (z. B. Hausdach links höher als rechts).
- Kometen (Bahnelemente aus dem Netz), Jupitermond-Ereignisse, Großer Roter Fleck.
- Kleines Widget „Heute Nacht“.

## Lizenz
SkyNotch steht unter der **GNU Affero General Public License v3.0** (siehe `LICENSE`).
Enthaltene Fremdkomponenten: Astronomy Engine (MIT, © Don Cross) und predict4java (GPL v2 oder neuer),
beide mit der AGPL-3.0 vereinbar.
