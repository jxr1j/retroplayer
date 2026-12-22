#!/bin/bash
# Erzeugt die Beispieldateien für die Formattests: 1,5 Sekunden Sinus mit 440 Hz, Stereo, 44,1 kHz.
set -euo pipefail
cd "$(dirname "$0")/../app/src/androidTest/assets"
make() { # Datei, Codec-Optionen ...
  local out=$1; shift
  ffmpeg -hide_banner -loglevel error -y -f lavfi -i "sine=frequency=440:sample_rate=${RATE:-44100}:duration=1.5" \
    -af "volume=4,aformat=channel_layouts=stereo" -metadata title="Testton" -metadata artist="Blechklang" -bitexact "$@" "$out"
}
make mp3.mp3 -c:a libmp3lame -b:a 128k
make aac.m4a -c:a aac -b:a 128k
make aac-adts.aac -c:a aac -b:a 128k
make alac.m4a -c:a alac -sample_fmt s16p
make flac.flac -c:a flac
make vorbis.ogg -c:a libvorbis
RATE=48000 make opus.opus -c:a libopus
make wav16.wav -c:a pcm_s16le
make wav24.wav -c:a pcm_s24le
make aiff16.aiff -c:a pcm_s16be -write_id3v2 1
make aiff24.aif -c:a pcm_s24be
make aiff-sowt.aifc -c:a pcm_s16le -f aiff
make wma2.wma -c:a wmav2 -b:a 128k
RATE=48000 make ac3.ac3 -c:a ac3 -b:a 192k
RATE=48000 make eac3.eac3 -c:a eac3 -b:a 192k
make wavpack.wv -c:a wavpack
make wma1.wma -c:a wmav1 -b:a 128k
# Zwei Hälften eines durchgehenden Tons: Zusammen müssen sie ohne ein fehlendes Sample klingen.
for part in 1 2; do
  ffmpeg -hide_banner -loglevel error -y -f lavfi -i "sine=frequency=440:sample_rate=44100:duration=2" \
    -af "volume=4,aformat=channel_layouts=stereo,atrim=start_sample=$(((part - 1) * 44100)):end_sample=$((part * 44100)),asetpts=N/SR/TB" \
    -c:a libmp3lame -b:a 128k "gapless-$part.mp3"
done
cp aiff16.aiff aiff24.aif aiff-sowt.aifc ../../test/resources/

# So liefert YouTube seine Audiospuren: M4A in Stücken und Opus in WebM.
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "sine=440:duration=6:sample_rate=44100" -ac 2 -c:a aac -b:a 48k \
  -movflags +dash+global_sidx+default_base_moof -frag_duration 2000000 youtube.m4a
ffmpeg -hide_banner -loglevel error -y -f lavfi -i "sine=440:duration=6:sample_rate=48000" -ac 2 -c:a libopus -b:a 32k youtube.webm
cp youtube.m4a ../../test/resources/
mv youtube.webm ../../test/resources/
