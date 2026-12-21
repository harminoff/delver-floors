# Starts a test game from test\game with DELVERFLOORS_TEST set, and returns at once. It starts a new game, swaps
# its level for the test tower and answers the dev server on 127.0.0.1:<Port>. The game's output goes to
# test\game.log, its process id to test\game.pid. tools\stop-test.ps1 closes it.
#
# -HDDev turns on Delver HD's own dev tools (when the copy was made with make-test-copy.ps1 -WithHD), on -HDPort:
# never 47811, which the user's own Delver HD may hold.
#
#   .\tools\run-test.ps1
#   .\tools\run-test.ps1 -Floors 2 -Port 47831
#   .\tools\run-test.ps1 -HDDev -HDPort 47842
param(
    [int]$Floors = 3,
    [int]$Port = 47830,
    [int]$Slot = 0,
    [switch]$HDDev,
    [int]$HDPort = 47842,
    # -Level dungeon: a stack of floors made by the game's generator (tools\test-dungeon.ps1); -Seed to make the same
    # one again; -Rooms 0 leaves out the generator's made-up rooms, so the same seed makes exactly the same floors.
    # -Level pit: one tall level round an open shaft, rooms on every floor (tools\test-pit.ps1); 8 floors when
    # -Floors is not given; -Seed as for the dungeon.
    # -Level weave: passages over and under each other (tools\test-weave.ps1, CROSSOVER.md); -Floors: its storeys, 1 to 128, 1 when not given.
    # -Level layers: thin layers a way climbs and drops through (tools\test-layers.ps1, CROSSOVER.md); -Floors: its layers, 1 to 64, 6 when not given.
    # -Level castle: a castle packed with rooms (tools\test-styles.ps1 -Level castle, CASTLE.md); 8 floors when -Floors is not given.
    [string]$Level = 'tower',
    [string]$Seed = '',
    [string]$Rooms = '1',
    # -Level maze: a maze going down (tools\test-styles.ps1). -Settings: any other setting of the in-game menu, as
    # 'theme=cave;monsters=2' (the names are in Settings.java).
    [string]$Settings = ''
)
if ($HDDev -and $HDPort -eq 47811) { throw 'not 47811: that is the port of the user''s own Delver HD' }
$ErrorActionPreference = 'Stop'
if ($Level -in 'pit', 'maze', 'castle' -and -not $PSBoundParameters.ContainsKey('Floors')) { $Floors = 8 }
if ($Level -eq 'weave' -and -not $PSBoundParameters.ContainsKey('Floors')) { $Floors = 1 }
if ($Level -eq 'layers' -and -not $PSBoundParameters.ContainsKey('Floors')) { $Floors = 6 }
$test = (Resolve-Path (Join-Path $PSScriptRoot '..\test')).Path
$game = Join-Path $test 'game'
$pidFile = Join-Path $test 'game.pid'
if (Test-Path $pidFile) {
    $old = Get-Process -Id ([int](Get-Content $pidFile)) -ErrorAction SilentlyContinue
    if ($old -and $old.ProcessName -match '^java') { throw "a test game is already running (process $($old.Id)); stop it with tools\stop-test.ps1" }
}
$env:DELVERFLOORS_TEST = '1'
Remove-Item Env:DELVERFLOORS_PLAY -ErrorAction SilentlyContinue   # to play, tools\play.ps1
$env:DELVERFLOORS_FLOORS = "$Floors"
$env:DELVERFLOORS_PORT = "$Port"
$env:DELVERFLOORS_SLOT = "$Slot"
$env:DELVERFLOORS_LEVEL = $Level
$env:DELVERFLOORS_SEED = $Seed
$env:DELVERFLOORS_ROOMS = $Rooms
$env:DELVERFLOORS_SETTINGS = $Settings
Remove-Item Env:DELVERFLOORS_MENU -ErrorAction SilentlyContinue
$env:DELVERFLOORS_SHOTS = (Join-Path $test 'shots')
# Set for this game only: a value left in this window by an earlier run must not carry over.
if ($HDDev) {
    $env:HDDELVER_DEV = '1'
    $env:HDDELVER_DEV_PORT = "$HDPort"
} else {
    Remove-Item Env:HDDELVER_DEV, Env:HDDELVER_DEV_PORT -ErrorAction SilentlyContinue
}
$java = Join-Path $game 'jre-x64-windows\bin\java.exe'
$tmp = Join-Path $test 'tmp'
New-Item -ItemType Directory -Force $tmp | Out-Null
# Start-Process joins the arguments with spaces and quotes none of them: the folder may have a space in it.
$p = Start-Process -FilePath $java -ArgumentList '-Xmx884m', "`"-Djava.io.tmpdir=$tmp`"", '-jar', 'delver.jar' -WorkingDirectory $game `
    -RedirectStandardOutput (Join-Path $test 'game.log') -RedirectStandardError (Join-Path $test 'game-errors.log') -PassThru
Set-Content -Path $pidFile -Value $p.Id
$hdIn = @(Get-ChildItem (Join-Path $game 'mods') -Directory | Where-Object { Test-Path (Join-Path $_.FullName 'java\hddelver') } | ForEach-Object { $_.Name })
$with = if ($hdIn.Count -gt 0) { "with Delver HD ($($hdIn -join ', '))" + $(if ($HDDev) { ", its dev tools on 127.0.0.1:$HDPort" } else { '' }) } else { 'without Delver HD' }
Write-Host "Started the test game ($Floors floors, $with), process $($p.Id); dev server on 127.0.0.1:$Port"
