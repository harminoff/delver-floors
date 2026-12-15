# Starts a test game from test\game with DELVERFLOORS_TEST set, and returns at once. It starts a new game, swaps
# its level for the test tower and answers the dev server on 127.0.0.1:<Port>. The game's output goes to
# test\game.log, its process id to test\game.pid. tools\stop-test.ps1 closes it.
#
#   .\tools\run-test.ps1
#   .\tools\run-test.ps1 -Floors 2 -Port 47831
param(
    [int]$Floors = 3,
    [int]$Port = 47830,
    [int]$Slot = 0
)
$ErrorActionPreference = 'Stop'
$test = (Resolve-Path (Join-Path $PSScriptRoot '..\test')).Path
$game = Join-Path $test 'game'
$pidFile = Join-Path $test 'game.pid'
if (Test-Path $pidFile) {
    $old = Get-Process -Id ([int](Get-Content $pidFile)) -ErrorAction SilentlyContinue
    if ($old -and $old.ProcessName -match '^java') { throw "a test game is already running (process $($old.Id)); stop it with tools\stop-test.ps1" }
}
$env:DELVERFLOORS_TEST = '1'
$env:DELVERFLOORS_FLOORS = "$Floors"
$env:DELVERFLOORS_PORT = "$Port"
$env:DELVERFLOORS_SLOT = "$Slot"
$env:DELVERFLOORS_SHOTS = (Join-Path $test 'shots')
$java = Join-Path $game 'jre-x64-windows\bin\java.exe'
$tmp = Join-Path $test 'tmp'
New-Item -ItemType Directory -Force $tmp | Out-Null
# Start-Process joins the arguments with spaces and quotes none of them: the folder may have a space in it.
$p = Start-Process -FilePath $java -ArgumentList '-Xmx884m', "`"-Djava.io.tmpdir=$tmp`"", '-jar', 'delver.jar' -WorkingDirectory $game `
    -RedirectStandardOutput (Join-Path $test 'game.log') -RedirectStandardError (Join-Path $test 'game-errors.log') -PassThru
Set-Content -Path $pidFile -Value $p.Id
Write-Host "Started the test game ($Floors floors), process $($p.Id); dev server on 127.0.0.1:$Port"
