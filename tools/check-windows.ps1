# Installiert Yuamp auf einem echten Windows, prüft das fertige Programm und schreibt das Ergebnis als Hinweise in den GitHub-Lauf.
# Aufruf: tools/check-windows.ps1 <Installationsprogramm>
param([string]$Installer)
$ErrorActionPreference = 'Stop'
$music = (Resolve-Path 'app/src/androidTest/assets').Path
$problems = 0
function Fail($text) { $script:problems++; Write-Output "::error title=Windows::$text" }

$setup = Start-Process $Installer -ArgumentList '/qn' -Wait -PassThru
if ($setup.ExitCode -ne 0) { Fail "Installation endet mit Code $($setup.ExitCode)"; exit 1 }
$exe = Join-Path $env:LOCALAPPDATA 'Yuamp\Yuamp.exe'
if (-not (Test-Path $exe)) { Fail "Nicht installiert: $exe"; exit 1 }
$size = [math]::Round((Get-ChildItem (Split-Path $exe) -Recurse | Measure-Object Length -Sum).Sum / 1MB)
Write-Output "::notice title=Installiert::$exe, $size MB, Installationsprogramm $([math]::Round((Get-Item $Installer).Length / 1MB)) MB"

# Alle Formate, Ordnerdialog, Medientasten, Netz
$report = Join-Path $env:RUNNER_TEMP 'selbsttest.txt'
$test = Start-Process $exe -ArgumentList '--selbsttest', "`"$music`"", "`"$report`"" -PassThru
if (-not $test.WaitForExit(120000)) { Fail 'Selbsttest hängt'; $test.Kill() }
$lines = Get-Content $report -Encoding utf8
Write-Output "::notice title=Selbsttest::$($lines -join '%0A')"
if ($test.ExitCode -ne 0) { Fail "Selbsttest: $(($lines | Where-Object { $_ -like 'FEHLER*' }) -join '%0A')" }

# «Öffnen mit»
$known = @('.mp3', '.flac', '.m4a', '.ogg', '.wma') | Where-Object { (Get-Item "HKCU:\Software\Classes\$_" -ErrorAction SilentlyContinue) }
if ($known.Count -ne 5) { Fail "«Öffnen mit» fehlt, vorhanden: $known" }

# Mit einer Datei starten wie aus dem Explorer, dann eine zweite öffnen und das Fenster schliessen
$data = Join-Path $env:APPDATA 'Yuamp'
Start-Process $exe -ArgumentList "`"$music\youtube.m4a`""
function Window { Get-Process Yuamp -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowTitle -eq 'Yuamp' } | Select-Object -First 1 }
for ($i = 0; $i -lt 40 -and -not (Window); $i++) { Start-Sleep 1 }
$window = Window
if (-not $window) { Fail 'Kein Fenster erschienen' } else {
    Start-Sleep 5
    if (-not (Select-String 'youtube.m4a' (Join-Path $data 'queue.json') -Quiet)) { Fail 'Die Datei aus dem Explorer ist nicht in der Liste' }
    Start-Process $exe -ArgumentList "`"$music\flac.flac`""
    Start-Sleep 6
    if (-not (Select-String 'flac.flac' (Join-Path $data 'queue.json') -Quiet)) { Fail 'Die zweite Datei kam nicht an' }
    $window = Window
    if (-not $window.Responding) { Fail 'Das Fenster reagiert nicht' }
    $memory = [math]::Round($window.WorkingSet64 / 1MB)
    [void]$window.CloseMainWindow()
    if (-not $window.WaitForExit(15000)) { Fail 'Beenden hängt' }
    if (-not (Test-Path (Join-Path $data 'fenster.json'))) { Fail 'Beim Beenden wurde nichts gespeichert' }
    Write-Output "::notice title=Fenster::Start, zweite Datei und Beenden geprüft, $memory MB Arbeitsspeicher"
}
exit $problems
