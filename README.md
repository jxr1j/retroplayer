# Yuamp

Audioplayer für Android in drei dunklen Fenstern: Player, Equalizer und Playlist. Kein Internet, keine Werbung, kein Tracking.

**Herunterladen:** die neuste APK unter [Releases](https://github.com/jxr1j/retroplayer/releases/latest)
(64-Bit-Geräte ab Android 8, entwickelt für das Galaxy A54).

![Yuamp: Equalizer, Playlist und Titelliste](docs/bild.png)

## Bedienung
- **Ordner:** «Ordner wählen» öffnet die Android-Dateiauswahl. Antippen spielt den Ordner samt Unterordnern, der Pfeil
  rechts öffnet ihn. Den Ordner «Download» selbst gibt Android nicht frei, Unterordner davon schon.
- **Titel, Alben, Interpreten:** aus den Angaben in den Dateien, mit Suche. Die drei Punkte öffnen das Menü
  («Als nächstes spielen», «Zu Playlist hinzufügen» usw.).
- **Liste:** die Warteschlange mit Spielzeiten. Einen Titel gedrückt halten und ziehen sortiert um.
  **ADD** fügt hinzu, **SEL** wählt Titel aus, **REM** entfernt sie, **MISC** speichert die Liste als Playlist.
- **Regler:** oben die Stelle im Titel, darunter links die Lautstärke des Handys und rechts das Tempo.
- **Tempo:** 0.25× bis 3.00×. Zahl antippen, um sie einzugeben. Doppeltipp auf Regler oder Zahl setzt auf 1.00× zurück.
- **⏏** öffnet die Ordnerauswahl. **REPEAT** wechselt zwischen aus, ganze Liste und einem Titel (REPEAT 1).
- **ADV:** Kassetten-Modus und Tonhöhe (TON), A-B-Schleife, Equalizer (EQ). Ist ADV aus, wirkt nichts davon,
  die Werte bleiben aber gespeichert.
- **Equalizer:** **PRESETS** wählt einen Klang, **PREAMP** stellt die Lautstärke davor. Mit **AUTO** gleicht die App
  die Lautstärke aus, damit nichts übersteuert.
- **Fensterknöpfe:** einklappen, vergrössern, schliessen. Oben im Player: in den Hintergrund, Vollbild, beenden.
- **Zeit antippen** wechselt zwischen gespielter und verbleibender Zeit.

## Formate
Jedes dieser Formate spielt bei jedem Push auf einem Android-Emulator, und der Ton wird dabei gemessen:
MP3, AAC (.aac, .m4a), ALAC, FLAC, OGG Vorbis, Opus, WAV (16 und 24 Bit), AIFF (16 und 24 Bit, AIFF-C), WMA 2, AC3, E-AC3.

**Nicht abspielbar:** APE und WavPack, weil die Decoder-Bibliothek NextLib sie nicht enthält. Solche Dateien zählt die
App pro Ordner. Auch WMA 1, WMA Pro und WMA Lossless gehen nicht, sie werden mit einer Meldung übersprungen.

## Entwickeln
- Tests: `./gradlew testDebugUnitTest`
- Formate und Bedienung auf einem Emulator prüfen: `./gradlew connectedDebugAndroidTest`
- Testdateien neu erzeugen: `tools/make-test-audio.sh`
- Signaturschlüssel einrichten: [docs/SIGNIERUNG.md](docs/SIGNIERUNG.md)

## Lizenz
GPL-3.0, vorgegeben durch die Decoder-Bibliothek [NextLib](https://github.com/anilbeesetti/nextlib).
Die Schrift Inter steht unter der [SIL Open Font License](docs/lizenzen).
