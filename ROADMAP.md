# open-sleep – Roadmap

Stand: 2026-12-23. Phase 1 ist als v0.1.0 veröffentlicht, der Test auf dem Pixel steht aus.

Ziel: ein Schlaf-Tracker wie Sleep Cycle, aber kostenlos und lokal: ohne Konto, ohne Cloud, ohne Telemetrie. Plattform: Android (Pixel 9 Pro). Basis: Fork von [FOSS Snore Detector](https://github.com/elgrande73/FOSS-snore-detector-android-app) (Apache-2.0).

Aufwand: **S** = kleine Änderung, **M** = mehrere Dateien, **L** = eigenes Teilprojekt.

## Entschieden (2026-12-23)

- Hauptzweck: verlässlich zeigen, wann und wie lange geschlafen wurde. Der Wecker kommt möglichst früh.
- Anzeige: wach / ruhig / unruhig. Echte Phasen erst, falls später genauere Hardware dazukommt; die Messquelle soll dafür austauschbar bleiben.
- Das Handy liegt nachts neben dem Körper im Bett.
- Schnarch-Clips werden nach 14 Tagen automatisch gelöscht, außer sie sind zum Behalten markiert. Zeiten und Auswertungen bleiben.
- Die Nacht startet per Knopf „Schlafen gehen“ und endet mit „Aufgewacht“, später auch mit dem Ausschalten des Weckers.
- Die App ist auf Deutsch und geht von einer Person im Bett aus.
- „Schläft seit X“ für Automationen ist ein festes Ziel, sobald die Erkennung stimmt.
- Die App ist zunächst für den Eigengebrauch. Das Repo ist öffentlich, damit Updates per Obtainium kommen.

## Stand heute

| Bereich | Stand |
|---|---|
| Build | Tests, Lint und signierte APK laufen in GitHub Actions |
| Schnarchen | Erkennung, Clips, Verlauf und Export aus der Fork-Basis |
| Bewegung | Beschleunigungssensor, ein Wert je 30 Sekunden |
| Schlafkurve | Je Nacht wach / ruhig / unruhig, Schwellen noch nicht kalibriert |
| Aufbewahrung | Clips werden nach 14 Tagen gelöscht, einzelne lassen sich behalten |
| Auf dem Handy | **Noch nie getestet** |

## Nächste Schritte

Reihenfolge ab v0.1.0. Schritt 1 und 2 laufen nebeneinander.

| Schritt | Was | Wer | Weiter, wenn |
|---|---|---|---|
| 1 | v0.1.0 installieren, 3 Minuten Kurztest, dann drei Testnächte | Cedrik | Nächte laufen ohne Abbruch durch |
| 2 | CI stabilisieren: Robolectric-Dateien zwischenspeichern, der Download scheitert auf GitHub wiederholt | Agent | mehrere Läufe hintereinander sind grün |
| 3 | v0.1.1: Fehler aus dem Kurztest und den Testnächten, dazu die offenen Review-Punkte aus Phase 1 | Agent | Update kommt über Obtainium an |
| 4 | v0.2: Wecker (Phase 2). Start nach bestandenem Kurztest, Schritt 3 darf parallel offen sein | Agent, Freigabe Cedrik | Wecker besteht alle Tests aus Phase 2 |
| 5 | v0.3: Morgeneintrag, dann Schwellen an echten Nächten einstellen (Phase 3) | beide | Zeiten passen zu den eigenen Angaben |
| 6 | v0.4: Morgenübersicht, Verlauf, Weckfenster (Phase 4) | Agent | im Alltag benutzbar |
| 7 | v0.5: „schläft seit X“ an den eigenen Server (Phase 5) | Agent, Freigabe Cedrik | Test-Automation startet und stoppt |

Bis der Wecker auf dem Pixel geprüft ist, bleibt der normale Handywecker an.

**Vor Schritt 4 zu klären:** einmaliger Wecker oder feste Wochentage, Länge der Schlummerzeit, Weckton.

## Phase 1 – Eine ehrliche Nacht (v0.1)

| # | Aufgabe | Warum | Aufwand |
|---|---|---|---|
| 1.1 | Android-Cloud-Backup abschalten | `allowBackup` ist an, ohne Ausschlüsse: Schlafdaten können im Google-Backup landen | S |
| 1.2 | Nächte als eigene Sitzungen speichern | Alle Nächte laufen in eine Kurve; die Zeit dazwischen kann als Schlaf zählen | M |
| 1.3 | Anzeige auf wach / ruhig / unruhig umstellen, „REM“ entfernen | Der Code nennt Phasen REM, sobald in der Nähe geschnarcht wurde. Das ist nicht haltbar | S |
| 1.4 | Clips nach 14 Tagen automatisch löschen, einzelne behalten können | Bisher wird nur per Knopf gelöscht, und Ereignis-Clips sind standardmäßig ausgenommen | M |
| 1.5 | Letzten Messwert beim Stoppen sichern | Er kann beim Beenden des Dienstes verloren gehen | S |
| 1.6 | Name, App-ID und Icon auf open-sleep umstellen | Vor der ersten Installation, weil eine spätere neue App-ID als andere App gilt | M |
| 1.7 | Oberfläche auf Deutsch, Knöpfe „Schlafen gehen“ und „Aufgewacht“ | Die Fork-Basis ist englisch | M |
| 1.8 | CI: Tests und signierte APK als Release | Updates per Obtainium wie bei open-remote | M |

**Fertig, wenn:** drei echte Nächte auf dem Pixel ohne Abbruch durchlaufen, jede Nacht einzeln erscheint und Akkuverbrauch sowie Datenlücken notiert sind.

Offen aus dem Code-Review: Mikrofonausfall mitten in der Nacht melden, Lautstärkekurve über die ganze Nacht statt der letzten 3,5 Stunden, versehentliche Kurz-Nächte verwerfen.

## Phase 2 – Wecker (v0.2)

| # | Aufgabe | Aufwand |
|---|---|---|
| 2.1 | Wecker zur festen Zeit, der auch klingelt, wenn die Aufzeichnung abgebrochen ist | M |
| 2.2 | Schlummern und Stoppen, auch bei gesperrtem Bildschirm; Wecker nach Neustart wiederherstellen | M |
| 2.3 | „Schlafen gehen“ stellt auch den Wecker, das Ausschalten des Weckers beendet die Nacht (Schlummern nicht) | S |

Das Weckfenster folgt nach der Messprüfung (4.4).

**Fertig, wenn:** der Wecker auf dem Pixel auch bei gesperrtem Bildschirm, nach Neustart und ohne laufende Aufzeichnung klingelt. „Schlafen gehen“ stellt ihn mit, und nach dem Ausschalten steht die Nacht beendet im Verlauf.

## Phase 3 – Messung prüfen (v0.3)

| # | Aufgabe | Aufwand |
|---|---|---|
| 3.1 | Prüfen, ob Bewegung mit dem Handy neben dem Körper sauber ankommt | S |
| 3.2 | Morgens kurz eintragen: eingeschlafen, aufgewacht, Gefühl (Vergleichswert) | M |
| 3.3 | Schwellen für wach/schlafend an diesen Nächten einstellen | M |

**Fertig, wenn:** Einschlaf- und Aufwachzeit nachvollziehbar zu den eigenen Angaben passen. Die Grenze dafür legen wir nach den ersten Nächten fest.

## Phase 4 – Alltag (v0.4)

| # | Aufgabe | Aufwand |
|---|---|---|
| 4.1 | Morgenübersicht: Dauer, Unruhe, Schnarchen | M |
| 4.2 | Verlauf über Wochen | M |
| 4.3 | Oberfläche auf das Nötige reduzieren | M |
| 4.4 | Weckfenster: bei Unruhe früher wecken, der feste Alarm klingelt immer | M |

## Phase 5 – Automationen im Schlaf (v0.5)

Die App meldet „schläft seit X“ und „wach“ an den eigenen Server. Gesendet wird nur dieser Status, kein Audio und keine Rohdaten. Dafür braucht die App erstmals die Internet-Berechtigung. Voraussetzung ist eine verlässliche Erkennung aus Phase 3.

**Fertig, wenn:** eine Test-Automation im Schlaf startet und beim Aufwachen stoppt.

## Später / offen

- **Echte Schlafphasen** brauchen einen Puls-Sensor. Kein Kauf ohne Freigabe.
- **F-Droid** und aktive Verbreitung.

## Nicht geplant

iOS, Cloud, Konten, Telemetrie, medizinische Aussagen (z. B. zu Atemaussetzern).
