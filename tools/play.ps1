# Starts the pit (or the dungeon, or the tower) to be played by a person: the mouse turns the view, the game's UI and
# sound are on, and monsters can hurt and kill you. tools\run-test.ps1 is for the tests: it holds the view still, lets
# the mouse go, hides the UI and mutes the sound, so it can't be played.
#
# It runs in a folder of its own, test\play, with its own options and saves, using the game and Java in test\game (made
# by tools\make-test-copy.ps1). So nothing done while playing changes a test, and a test never touches a game played.
# The newest build of the mod is put in each time. Close the window, or quit from the game's menu, to stop.
#
#   .\tools\play.ps1                     # the pit, seed 1
#   .\tools\play.ps1 -Seed 9             # another pit
#   .\tools\play.ps1 -Continue           # the game saved when you last quit, instead of a new one
param(
    [string]$Seed = '1',
    [ValidateSet('pit', 'dungeon', 'tower')][string]$Level = 'pit',
    [int]$Floors = 0,
    [switch]$Continue,
    [int]$Port = 47831
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$game = Join-Path $root 'test\game'
$play = Join-Path $root 'test\play'
$pidFile = Join-Path $root 'test\play.pid'
$built = Join-Path $root 'mod\DelverFloors\java'
$java = Join-Path $game 'jre-x64-windows\bin\java.exe'
$jar = Join-Path $game 'delver.jar'
if (-not (Test-Path $java) -or -not (Test-Path $jar)) { throw 'no copy of the game yet: run tools\make-test-copy.ps1 first' }
if (-not (Test-Path (Join-Path $built 'delverfloors'))) { throw 'the mod is not built yet: run tools\build.ps1 first' }
if (Test-Path $pidFile) {
    $old = Get-Process -Id ([int](Get-Content $pidFile)) -ErrorAction SilentlyContinue
    if ($old -and $old.ProcessName -match '^java') { throw "the game is already open (process $($old.Id)): close its window first" }
}
if ($Floors -le 0) { $Floors = if ($Level -eq 'tower') { 3 } else { 8 } }

$saves = Join-Path $play 'save'
$mod = Join-Path $play 'mods\DelverFloors'
New-Item -ItemType Directory -Force $saves, (Join-Path $play 'mods'), (Join-Path $root 'test\play-tmp') | Out-Null
if (Test-Path $mod) { Remove-Item -Recurse -Force $mod }
New-Item -ItemType Directory $mod | Out-Null
Copy-Item -Recurse $built $mod
$slot = Join-Path $saves '0'
if ($Continue) {
    if (-not (Test-Path (Join-Path $slot 'delverfloors'))) { throw 'there is no saved game to go on with' }
} elseif (Test-Path $slot) { Remove-Item -Recurse -Force $slot }

# The game's first ever run starts its tutorial, empty-handed: say it has been seen, so you start with the usual things.
$progress = Join-Path $saves 'game_0.dat'
if (-not (Test-Path $progress)) { [IO.File]::WriteAllText($progress, "{`n`"sawTutorial`": true`n}") }

# Set for this game only, and put back after, so a test started next from this window is a test.
$set = @{
    DELVERFLOORS_TEST = '1'; DELVERFLOORS_PLAY = '1'; DELVERFLOORS_LEVEL = $Level; DELVERFLOORS_SEED = $Seed
    DELVERFLOORS_FLOORS = "$Floors"; DELVERFLOORS_SLOT = '0'; DELVERFLOORS_PORT = "$Port"
    DELVERFLOORS_SHOTS = (Join-Path $root 'test\shots'); DELVERFLOORS_ROOMS = '1'
    DELVERFLOORS_THINGS = $null; DELVERFLOORS_WATER = $null; DELVERFLOORS_SAMPLE = $null
}
$before = @{}
foreach ($name in $set.Keys) {
    $before[$name] = [Environment]::GetEnvironmentVariable($name)
    [Environment]::SetEnvironmentVariable($name, $set[$name])
}
try {
    $p = Start-Process -FilePath $java -ArgumentList '-Xmx884m', "`"-Djava.io.tmpdir=$(Join-Path $root 'test\play-tmp')`"", '-jar', "`"$jar`"" -WorkingDirectory $play `
        -RedirectStandardOutput (Join-Path $root 'test\play.log') -RedirectStandardError (Join-Path $root 'test\play-errors.log') -PassThru
} finally {
    foreach ($name in $before.Keys) { [Environment]::SetEnvironmentVariable($name, $before[$name]) }
}
Set-Content -Path $pidFile -Value $p.Id
$what = if ($Continue) { 'your saved game' } else { "a new $Level, seed $Seed, $Floors floors" }
Write-Host "Starting $what. It takes up to a minute; the window stands still while the level is made."
