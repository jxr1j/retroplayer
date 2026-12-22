#!/bin/bash
# Nur zur Diagnose: Bedienungstest mit laufendem Protokoll, danach die Absturzursache des Emulators
D="$RUNNER_TEMP/diag"; mkdir -p "$D"
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --console=plain -q 2>&1 | tail -5
adb install -r -t app/build/outputs/apk/debug/app-debug.apk | tail -1
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk | tail -1
adb logcat -c; (adb logcat -v time > "$D/logcat.txt" 2>&1 &)
(while adb exec-out screencap -p > "$D/neu.png" 2>/dev/null && [ -s "$D/neu.png" ]; do mv "$D/neu.png" "$D/bild.png"; date +%T.%N > "$D/bildzeit"; sleep 0.4; done &)
T=$(adb shell pm list instrumentation | grep retroplayer | sed 's/instrumentation:\([^ ]*\).*/\1/')
timeout 200 adb shell am instrument -w -r -e class io.github.jxr1j.retroplayer.AppTest "$T" 2>&1 | grep -vE 'INSTRUMENTATION_STATUS: (id|numtests|current)' | cut -c1-700 | tail -40
echo "=== Emulator lebt: $(adb get-state 2>&1)"
echo "=== dmesg"; sudo dmesg | grep -iE 'segfault|oom|killed|trap|general protection' | tail -5; free -m | head -2
echo "=== logcat Ende"; tail -60 "$D/logcat.txt" | cut -c1-240
echo "=== letztes Bild $(cat "$D/bildzeit")"
python3 -c "import PIL" 2>/dev/null || pip install -q pillow 2>&1 | tail -1
python3 - "$D/bild.png" <<'PY'
import sys, io, base64
from PIL import Image
i = Image.open(sys.argv[1]).convert("RGB"); i = i.resize((360, i.height * 360 // i.width)); b = io.BytesIO(); i.save(b, "JPEG", quality=60)
print("BILD:" + base64.b64encode(b.getvalue()).decode())
PY
find /tmp/android-runner -name '*.dmp' 2>/dev/null | head
for f in $(find /tmp/android-runner -name '*.dmp' 2>/dev/null | head -1); do python3 tools/minidump.py "$f"; done
exit 0
