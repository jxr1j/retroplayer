#!/bin/bash
# Legt den Signaturschlüssel aus KEYSTORE_BASE64 und KEYSTORE_PASSWORD in der Datei $1 ab.
# Passt etwas nicht, steht auf der Standardausgabe, woran es liegt. Inhalte der Secrets gibt das Skript nie aus.
set -uo pipefail
umask 077
out=$1
fail() { echo "$1"; exit 1; }
# Ein mitkopierter Zeilenumbruch gehört nicht zum Passwort. app/build.gradle.kts entfernt ihn ebenso.
KEYSTORE_PASSWORD=$(printf '%s' "${KEYSTORE_PASSWORD:-}" | tr -d '\r\n')
export KEYSTORE_PASSWORD

printf '%s' "${KEYSTORE_BASE64:-}" | tr -d '[:space:]' | base64 --decode > "$out" 2> /dev/null \
  || fail "KEYSTORE_BASE64 ist kein vollständiger Text aus blechklang.b64. Bitte alles neu kopieren und das Secret ersetzen."
# Jede PKCS12-Datei beginnt mit 30 82 und ihrer eigenen Länge.
read -r a b c d < <(head -c 4 "$out" | od -An -tu1)
[ "${a:-0}" = 48 ] && [ "${b:-0}" = 130 ] \
  || fail "KEYSTORE_BASE64 enthält keinen Schlüssel. Hinein gehört der ganze Inhalt von blechklang.b64, nicht der Dateiname oder das Passwort."
size=$(stat -c %s "$out")
[ "$size" = $((c * 256 + d + 4)) ] \
  || fail "KEYSTORE_BASE64 ist nicht genau der Inhalt von blechklang.b64: Ein Teil fehlt oder ist doppelt. Bitte alles neu kopieren und das Secret ersetzen."

if ! answer=$(LC_ALL=C keytool -J-Duser.language=en -list -keystore "$out" -storepass:env KEYSTORE_PASSWORD -alias blechklang 2>&1); then
  case $answer in
    *"password was incorrect"*)
      case $KEYSTORE_PASSWORD in
        " "* | *" ") fail "KEYSTORE_PASSWORD hat am Anfang oder Ende ein Leerzeichen und passt so nicht zum Schlüssel. Bitte ohne Leerzeichen neu eintragen." ;;
      esac
      fail "KEYSTORE_PASSWORD ist nicht das Passwort dieses Schlüssels. Der Schlüssel selbst ist in Ordnung." ;;
    *"does not exist"*) fail "Der Schlüssel heisst nicht «blechklang». Bitte mit dem Befehl aus der Anleitung neu erzeugen." ;;
    *) fail "keytool kann den Schlüssel nicht lesen: $(head -1 <<< "$answer")" ;;
  esac
fi
