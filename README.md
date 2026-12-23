# open-sleep

Lokaler Schlaf-Tracker für Android, ohne Cloud und Konto. Frühe Version, noch nicht über echte Nächte erprobt.

- Zeichnet Nächte einzeln auf und schätzt aus Bewegung: wach, ruhig, unruhig. Das ist keine medizinische Messung, ruhiges Wachliegen zählt als Schlaf.
- Erkennt Schnarchen und speichert kurze Clips. Sie werden nach 14 Tagen gelöscht, außer du markierst sie mit „Behalten“.
- Alles bleibt auf dem Gerät. Die App hat keine Internet-Berechtigung.

## Installieren

APK unter [Releases](https://github.com/OpenKebabBrot/open-sleep/releases) laden oder `https://github.com/OpenKebabBrot/open-sleep` in Obtainium hinzufügen.

## Bauen

JDK 17 und Android SDK 35, dann `./gradlew testDebugUnitTest assembleDebug`. Aufbau: [ARCHITECTURE.md](ARCHITECTURE.md), Pläne: [ROADMAP.md](ROADMAP.md).

## Herkunft und Lizenz

Geänderter Fork von [FOSS Snore Detector](https://github.com/elgrande73/FOSS-snore-detector-android-app), Copyright 2026 elgrande73. Lizenz: [Apache-2.0](LICENSE). Neu sind Bewegungsmessung, einzelne Nächte, automatisches Löschen alter Clips und die deutsche Oberfläche.
