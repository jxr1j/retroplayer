#!/bin/bash
# Fragt auf dem Emulator das echte YouTube und zeigt das Ergebnis als Hinweise im GitHub-Lauf.
# Hält den Lauf nie auf: YouTube weist Rechenzentren oft ab, das sagt nichts über die App.
./gradlew installDebug installDebugAndroidTest --console=plain -q || exit 0
timeout 180 adb shell am instrument -w -r -e live 1 -e class io.github.jxr1j.retroplayer.YouTubeLiveTest \
  io.github.jxr1j.retroplayer.debug.test/androidx.test.runner.AndroidJUnitRunner |
  tr -d '\r' | sed -n 's/%/%25/g; s/^INSTRUMENTATION_STATUS: live=/::notice title=YouTube::/p; s/^INSTRUMENTATION_\(RESULT\|FAILED\).*/::notice title=YouTube::&/p'
exit 0
