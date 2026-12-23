# open-sleep – Roadmap

Stand: 2026-12-23. **Entwurf**, die Reihenfolge wird nach dem Grillen festgezogen.

Ziel: ein Schlaf-Tracker wie Sleep Cycle, aber kostenlos und lokal: ohne Konto, ohne Cloud, ohne Telemetrie. Plattform: Android (Pixel 9 Pro). Basis: Fork von [FOSS Snore Detector](https://github.com/elgrande73/FOSS-snore-detector-android-app) (Apache-2.0).

Aufwand: **S** = kleine Änderung, **M** = mehrere Dateien, **L** = eigenes Teilprojekt.

## Stand heute

| Bereich | Stand |
|---|---|
| Build | Debug-APK baut, 41 Unit-Tests grün (2026-12-23, Server) |
| Schnarchen | Erkennung, Clips, Verlauf und Export aus der Fork-Basis |
| Bewegung | Beschleunigungssensor, ein Wert je 30 Sekunden |
| Schlafkurve | Vorhanden, fachlich noch nicht belastbar (siehe Phase 1) |
| Aufbewahrung | Einstellbar, Löschen bisher nur per Knopf |
| Auf dem Handy | **Noch nie getestet** |

## Phase 1 – Eine ehrliche Nacht (v0.1)

| # | Aufgabe | Warum | Aufwand |
|---|---|---|---|
| 1.1 | Android-Cloud-Backup abschalten | `allowBackup` ist an, ohne Ausschlüsse: Schlafdaten können im Google-Backup landen | S |
| 1.2 | Nächte als eigene Sitzungen speichern | Alle Nächte laufen in eine Kurve; die Zeit dazwischen kann als Schlaf zählen | M |
| 1.3 | „REM“ entfernen | Der Code nennt Phasen REM, sobald in der Nähe geschnarcht wurde. Das ist nicht haltbar | S |
| 1.4 | Alte Audios automatisch löschen | Die 7-Tage-Frist greift nur per Knopf, und Ereignis-Clips sind standardmäßig ausgenommen | S |
| 1.5 | Letzten Messwert beim Stoppen sichern | Er kann beim Beenden des Dienstes verloren gehen | S |
| 1.6 | Name, App-ID und Icon auf open-sleep umstellen | Vor der ersten Installation, weil eine spätere neue App-ID als andere App gilt | M |
| 1.7 | CI: Tests und signierte APK als Release | Updates per Obtainium wie bei open-remote | M |

**Fertig, wenn:** drei echte Nächte auf dem Pixel ohne Abbruch durchlaufen, jede Nacht einzeln erscheint und Akkuverbrauch sowie Datenlücken notiert sind.

## Phase 2 – Messung prüfen (v0.2)

| # | Aufgabe | Aufwand |
|---|---|---|
| 2.1 | Handy auf Matratze und Nachttisch vergleichen: Kommt Bewegung überhaupt an? | S |
| 2.2 | Morgens kurz eintragen: eingeschlafen, aufgewacht, Gefühl (Vergleichswert) | M |
| 2.3 | Schwellen für wach/schlafend an diesen Nächten einstellen | M |

**Fertig, wenn:** Einschlaf- und Aufwachzeit nachvollziehbar zu den eigenen Angaben passen. Die Grenze dafür legen wir nach den ersten Nächten fest.

## Phase 3 – Alltag (v0.3)

| # | Aufgabe | Aufwand |
|---|---|---|
| 3.1 | Morgenübersicht: Dauer, Unruhe, Schnarchen | M |
| 3.2 | Verlauf über Wochen | M |
| 3.3 | Oberfläche auf das Nötige reduzieren | M |
| 3.4 | Wecker, optional mit Weckfenster; ein fester Spätalarm klingelt immer | L |

## Später / offen

- **„Schläft seit X“ an den eigenen Server** für den Nachtlauf: nur dieser Status, kein Audio, keine Rohdaten. Die App hat heute keine Internet-Berechtigung und bräuchte sie dafür. Erst sinnvoll, wenn die Erkennung nach Phase 2 stimmt.
- **Echte Schlafphasen** brauchen einen Puls-Sensor. Kein Kauf ohne Freigabe.
- **Veröffentlichung** (öffentliches Repo, F-Droid).

## Nicht geplant

iOS, Cloud, Konten, Telemetrie, medizinische Aussagen (z. B. zu Atemaussetzern).
