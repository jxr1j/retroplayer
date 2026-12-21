# Blechklang

Audioplayer für Android mit eigenem Retro-Look. Kein Internet, keine Werbung, kein Tracking.

**Herunterladen:** die neuste APK unter [Releases](https://github.com/jxr1j/retroplayer/releases/latest)
(64-Bit-Geräte ab Android 8, entwickelt für das Galaxy A54).

## Stand
- [ ] Etappe 1 (in Arbeit): Ordner wählen und abspielen, Hintergrundwiedergabe, Build per GitHub Actions
- [ ] Etappe 2: Ordneransicht, Bibliothek, «Öffnen mit», Warteschlange und Playlists
- [ ] Etappe 3: Wiedergabegeschwindigkeit
- [ ] Etappe 4: ADV mit Kassetten-Modus, Tonhöhe, A-B-Schleife, Equalizer
- [ ] Etappe 5: Retro-Design und Spektrum-Analyser

## Entwickeln
- Tests: `./gradlew testDebugUnitTest`
- Formate auf einem Gerät oder Emulator abspielen und messen: `./gradlew connectedDebugAndroidTest`
- Testdateien neu erzeugen: `tools/make-test-audio.sh`
- Signaturschlüssel einrichten: [docs/SIGNIERUNG.md](docs/SIGNIERUNG.md)

## Lizenz
GPL-3.0, vorgegeben durch die Decoder-Bibliothek [NextLib](https://github.com/anilbeesetti/nextlib).
