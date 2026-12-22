# Signaturschlüssel einrichten (einmalig, etwa 10 Minuten)

Android installiert ein Update nur, wenn es mit **demselben Schlüssel** unterschrieben ist wie die alte Version.
Diesen Schlüssel erzeugst du einmal und hinterlegst ihn bei GitHub. Danach läuft alles automatisch.

Der Schlüssel heisst `blechklang`, nach dem früheren Namen der App. Das muss so bleiben, sonst passen Updates nicht mehr.

> **Wichtig:** Bewahre die Datei `blechklang.p12` und das Passwort gut auf, am besten im Passwortmanager.
> Sind sie weg, kannst du die App nur noch deinstallieren und neu installieren. Gib beides niemandem weiter,
> auch nicht im Chat.

## 1. Schlüssel erzeugen

### Weg A: im Browser, ohne Installation
1. Öffne das Repository auf GitHub, dann **Code → Codespaces → Create codespace on main**.
   Nach etwa einer Minute erscheint ein Editor mit einem Terminal am unteren Rand.
2. Füge diesen Befehl ins Terminal ein:

   ```bash
   keytool -genkeypair -storetype PKCS12 -keystore blechklang.p12 -alias blechklang -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=Blechklang"
   ```

   Du wirst zweimal nach einem Passwort gefragt. Nimm ein langes, neues Passwort und speichere es im
   Passwortmanager. Beim Tippen siehst du nichts, das ist normal. Umlaute gehen im Passwort nicht, sonst
   meldet `keytool` «Password is not ASCII» und erzeugt keinen Schlüssel.

   Meldet das Terminal `keytool: command not found`, installiere zuerst Java und wiederhole den Befehl:

   ```bash
   sudo apt-get update && sudo apt-get install -y openjdk-21-jre-headless
   ```
3. Wandle den Schlüssel in Text um:

   ```bash
   base64 -w0 blechklang.p12 > blechklang.b64
   ```
4. Klicke links in der Dateiliste auf `blechklang.b64`, markiere **alles** und kopiere es. Das brauchst du in Schritt 2.
5. Rechtsklick auf `blechklang.p12` → **Download**. Das ist deine Sicherheitskopie.

### Weg B: am eigenen Computer mit Java
Erzeuge den Schlüssel mit demselben `keytool`-Befehl wie oben. Kopiere ihn danach als Text in die Zwischenablage.

Windows (PowerShell):

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("$PWD\blechklang.p12")) | Set-Clipboard
```

macOS:

```bash
base64 -i blechklang.p12 | pbcopy
```

## 2. Secrets eintragen
1. Im Repository: **Settings → Secrets and variables → Actions → New repository secret**.
2. Lege diese beiden Secrets an. Die Namen müssen genau stimmen:

   | Name | Inhalt |
   |---|---|
   | `KEYSTORE_BASE64` | der kopierte lange Text |
   | `KEYSTORE_PASSWORD` | das Passwort, das du bei `keytool` eingetippt hast |

   Ein Secret korrigieren: beim Namen auf den Stift klicken, den Inhalt neu einfügen, **Update secret**.

3. Hast du Weg A benutzt, lösche den Codespace: [github.com/codespaces](https://github.com/codespaces) → **… → Delete**.

## 3. Erste APK bauen
**Actions → APK bauen → Run workflow → Run workflow**. Nach einigen Minuten liegt die APK unter **Releases**.
Ab jetzt passiert das bei jedem Push auf `main` von selbst.

## Auf dem Galaxy A54 installieren
1. Öffne auf dem Handy die Releases-Seite des Repositorys und tippe auf `Yuamp-….apk`.
2. Öffne die Datei. Beim ersten Mal fragt Android, ob der Browser Apps installieren darf: erlauben.
3. Meldet Samsung, dass die Installation blockiert ist: **Einstellungen → Sicherheit und Datenschutz →
   Automatische Sperre** ausschalten, installieren und danach wieder einschalten.
4. Updates installierst du genauso. Ordner und Einstellungen bleiben erhalten.

## Wenn etwas nicht klappt
| Meldung | Ursache |
|---|---|
| Actions: «Kein Signaturschlüssel» | Ein Secret fehlt oder ist falsch benannt. |
| Actions: «Signaturschlüssel passt nicht» | Der Text dahinter sagt, welches Secret falsch ist. Korrigiere es und starte den Build neu. |
| Handy: «App nicht installiert» | Die alte Version hat einen anderen Schlüssel. Deinstallieren und neu installieren. |
