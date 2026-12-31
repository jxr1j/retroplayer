# Yuamp

Audioplayer für Android und Windows in drei Fenstern: Player, Equalizer und Playlist, auf Android in sieben Designs. Keine Werbung, kein Tracking.
Ins Internet geht die App nur, wenn du bei YouTube suchst oder von dort etwas herunterlädst.

**Herunterladen** unter [Releases](https://github.com/jxr1j/retroplayer/releases/latest):
- **Android:** `Yuamp-….apk` (64-Bit-Geräte ab Android 8, entwickelt für das Galaxy A54)
- **Windows:** `Yuamp-Windows-….exe` (64-Bit, ab Windows 10), siehe [Windows](#windows)

![Yuamp: Equalizer, Playlist und Titelliste](docs/bild.png)

![Die sechs weiteren Designs: K-Pop, ACDC, Anime, Bello, Bello Winter und Stubentiger](docs/designs.jpg)

## Bedienung
- **Ordner:** «Ordner wählen» öffnet die Android-Dateiauswahl. Antippen spielt den Ordner samt Unterordnern, der Pfeil
  rechts öffnet ihn. Den Ordner «Download» selbst gibt Android nicht frei, Unterordner davon schon.
- **Titel, Alben, Interpreten:** aus den Angaben in den Dateien, mit Suche. Die drei Punkte öffnen das Menü
  («Als nächstes spielen», «Zu Playlist hinzufügen» usw.).
- **Liste:** die Warteschlange mit Spielzeiten. Einen Titel gedrückt halten und ziehen sortiert um.
  **ADD** fügt hinzu, **SEL** wählt Titel aus, **REM** entfernt sie, **MISC** speichert die Liste als Playlist.
- **Lupe** oben im Player: sucht in allen Ordnern nach Dateinamen. Antippen spielt die Treffer ab dieser Datei.
- **Farbpalette** neben der Lupe: wechselt zwischen den Designs Original, K-Pop, ACDC, Anime, Bello, Bello Winter und
  Stubentiger. Bedienung, Musik und Einstellungen bleiben dabei gleich.
- **Playlists** lassen sich nach Namen und nach Titeln darin durchsuchen, die Warteschlange über **MISC**.
- **YouTube:** Titel oder Interpret suchen, unter **LIEDER**, **ALBEN** (beide YouTube Music) oder **VIDEOS**. **DOWNLOAD** speichert den
  Ton als M4A in dem Ordner, den du beim ersten Mal wählst. Er läuft im Hintergrund weiter, danach steht der Titel in der Bibliothek.
  **ALBUM LADEN** legt alle Titel eines Albums der Reihe nach in einen eigenen Unterordner und lädt später nur nach, was fehlt.
  Statt eines Suchbegriffs geht auch ein **Link** zu einem Video oder einer Playlist (öffentlich oder nicht gelistet, bis 500 Titel).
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

## Windows
![Yuamp auf Windows: Player und Equalizer links, die Bibliothek rechts](docs/windows.png)

Bedienung und Aussehen entsprechen dem Design «Original» der Android-App. Unterschiede:
- **Installieren:** Das Programm ist nicht bei Microsoft registriert. Warnt Windows, auf **Weitere Informationen** und
  **Trotzdem ausführen** klicken. Administratorrechte braucht es nicht. Eine neue Version ersetzt die alte, alle Daten bleiben.
- **«Ein Teil dieser App wurde blockiert»:** Das ist die intelligente App-Steuerung (Smart App Control) von Windows 11. Sie sperrt
  unsignierte Programme und kennt keine Ausnahmen für einzelne. Solange sie an ist, läuft Yuamp auf diesem Computer nicht.
- **Formate:** alle von Android und zusätzlich WavPack und WMA 1. APE, Musepack, TTA, TAK, Shorten und DSD kann der Decoder
  auch, dafür fehlen aber Testdateien.
- **Fenster:** an der Titelleiste verschieben, am Rand vergrössern. Ist es breit genug, steht die Liste neben dem Player.
- **Tasten:** Leertaste für Pause, Esc für zurück, dazu die Medientasten der Tastatur, auch wenn Yuamp im Hintergrund ist.
- **Lautstärke:** gilt nur für Yuamp, nicht für den ganzen Computer.
- **«Öffnen mit»** im Explorer spielt eine oder mehrere Dateien. Läuft Yuamp schon, übernimmt es sie.
- **Daten:** Einstellungen, Bibliothek und Playlists liegen in `%APPDATA%\Yuamp`. Handy und Computer tauschen nichts aus.

## YouTube
Suche und Download nutzen die Bibliothek [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor), mit der auch
NewPipe arbeitet. Stellt YouTube etwas um, geht beides nicht mehr, bis `newpipeExtractor` in `gradle/libs.versions.toml` auf
eine neuere Version zeigt. Der Player ist davon nicht betroffen. Bei jedem Push probiert GitHub Suche und Download mit dem
echten YouTube aus und schreibt das Ergebnis als Hinweis in den Lauf. YouTube weist die Server von GitHub aber oft ab.

Die Nutzungsbedingungen von YouTube erlauben Downloads nicht. Ob eine private Kopie zulässig ist, hängt vom Land und vom Inhalt ab.

## Entwickeln
- Tests: `./gradlew testDebugUnitTest`
- Windows-Version: `./gradlew :desktop:run` startet sie, `:desktop:test` prüft sie, `:desktop:packageExe` baut auf Windows das
  Installationsprogramm. Sie nutzt den Code der App mit, eigen ist nur, was in `desktop/` liegt.
- Formate und Bedienung auf einem Emulator prüfen: `./gradlew connectedDebugAndroidTest`
- Testdateien neu erzeugen: `tools/make-test-audio.sh`
- Figuren und Verzierungen der Designs neu zeichnen: `tools/figuren.py`. Farben und Formen stehen in `ui/Looks.kt`.
- Signaturschlüssel einrichten: [docs/SIGNIERUNG.md](docs/SIGNIERUNG.md)

## Lizenz
GPL-3.0, vorgegeben durch die Decoder-Bibliothek [NextLib](https://github.com/anilbeesetti/nextlib) und durch
[NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).
Die Windows-Version enthält [FFmpeg](https://ffmpeg.org) (LGPL) und die Tempo-Umrechnung «Sonic» aus AndroidX Media3 (Apache 2.0).
Die Schriften Inter, Asap, Archivo und Barlow stehen unter der [SIL Open Font License](docs/lizenzen).
Die Figuren sind eigens für Yuamp gezeichnet.
