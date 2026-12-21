# Blechklang: Design

Nativer Android-Audioplayer mit eigenem Retro-Look (Desktop-Software um 1999), Zielgerät Samsung Galaxy A54.
Leitlinie des Auftraggebers: **simpel und robust**.

## Festgelegt durch den Auftraggeber
- Kotlin, Jetpack Compose, minSdk 26, Hochformat, deutschsprachige Oberfläche
- Media3/ExoPlayer mit `MediaSessionService`; FFmpeg-Decoder über **NextLib**
- Keine Internet- und keine Mikrofon-Berechtigung, keine Werbung, kein Tracking
- Gapless immer aktiv
- Ordner über SAF mit dauerhaftem Zugriff; mehrere Ordner, entfernen, «Neu einlesen»
- Ordner antippen spielt alle Titel samt Unterordnern der Reihe nach
- Spektrum über einen Media3-`AudioProcessor`, nicht über die Visualizer-API
- Schalter ADV: aus = Funktionen ausgeblendet und klanglich inaktiv, Einstellungen bleiben gespeichert
- Signierte Release-APK bei jedem Push auf `main` als GitHub Release
- Fünf Etappen. Der Halt nach jeder Etappe entfiel später auf Wunsch, gebaut wurde in einem Zug

## Ansätze für die Formate
| Ansatz | Abwägung |
|---|---|
| Eigenes FFmpeg-Modul | Alle Formate, aber mehr Bauaufwand |
| **NextLib (gewählt)** | Fertig verfügbar; kein APE, kein WavPack, WMA nur Version 2 |
| libVLC | Spielt fast alles, gibt der App aber keine Audiodaten für das Spektrum |

Folgen der Wahl:
- WMA v2 gibt es erst ab `1.12.0-rc01-0.20.0`, deshalb Media3 `1.12.0-rc01`. Sobald eine stabile Version
  erscheint, wird umgestellt.
- Keine veröffentlichte NextLib-Version liest AIFF. Dafür gibt es einen kleinen eigenen `AiffExtractor`.
- APE und WavPack werden beim Einlesen gezählt und als nicht abspielbar gemeldet, nicht still verschluckt.

## Eigene Entscheide (änderbar)
- Anzeigename «Blechklang»; App-ID `io.github.jxr1j.retroplayer` (**muss gleich bleiben**, sonst keine Updates)
- Bibliothek, Warteschlange und Playlists als JSON-Dateien im App-Speicher statt einer Datenbank
- Sortierung: natürliche Reihenfolge (2 vor 10); Dateien eines Ordners vor seinen Unterordnern
- Nicht abspielbare Datei: Meldung zeigen und zum nächsten Titel springen
- Kein Code-Shrinking (R8): Die getestete App ist genau die ausgelieferte
- Kassetten-Modus: Tonhöhe = Geschwindigkeit × 2^(Halbtöne/12)
- Equalizer als eigener `AudioProcessor`, bei ADV aus wirklich neutral
- «Öffnen mit» ersetzt die Warteschlange durch die gewählte Datei
- Zurück beendet die App nicht, sondern legt sie in den Hintergrund: Der Zugriff auf eine Datei aus «Öffnen mit» gilt nur, solange die App offen ist
- Zufall beginnt beim angetippten Titel und spielt danach alle anderen; «Als nächstes» kommt auch dann als Nächstes

## Grenzen
- Android lässt «Download» und die oberste Speicherebene in der Ordnerauswahl nicht zu; Unterordner gehen.
- Beim Rücksprung der A-B-Schleife kann eine winzige Lücke hörbar sein.
