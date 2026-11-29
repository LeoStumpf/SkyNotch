# SkyNotch – Hinweise für Claude

Private Android-App (Kotlin/Compose) für Leos Balkon-Teleskop. Überblick: `README.md`.

## Aufbau
- `sky/` reine Logik, JVM-testbar: `Settings` (inkl. `FieldOfView`), `Catalog` (Objekte, Meteorströme),
  `Planner` (Nächte, Bewertung, Jahresereignisse), `Satellites` (ISS/Tiangong-Überflüge), `Weather`.
- `data/Repository` – DataStore-Einstellungen, Caches für Wetter/TLE, Plan berechnen.
- `work/` – `DailyWorker` (tägliche Meldung, plant sich selbst neu), `WatchdogWorker` (alle 12 h),
  `SatAlertWorker`, `Notifications`.
- `sky/Pointing` – Blickrichtung aus Rotationsmatrix, `Calibration` (Extremwerte → `FieldOfView`), JVM-getestet.
- `ui/calibrate/` – Kalibriermodus: `OrientationTracker` (TYPE_ROTATION_VECTOR + Missweisung), `CalibrateScreen` (CameraX).
- `ui/` – Compose: `TonightScreen`, `OutlookScreen`, `SettingsScreen`, `SkyChart` (Panorama).
- `io/github/cosinekitty/astronomy/astronomy.kt` ist vendored (MIT) – nicht anfassen, nur ggf. ersetzen.

## Bauen / Testen / Installieren
- `./gradlew testDebugUnitTest` (`PlannerTest.dumpUpcoming` gibt die nächsten Nächte aus – zum Prüfen der Bewertung).
- `./gradlew assembleRelease` → `xiaomi install app/build/outputs/apk/release/app-release.apk`.
- Signatur: `~/skynotch-release-keystore.jks` + gitignorte `keystore.properties`. Nie neu erzeugen.
- versionCode = Commit-Zeit von HEAD → erst committen, dann Release bauen. Danach `./gradlew --stop`.
