# Starts the game with Delver Floors to be played by a person, at the game's own main menu: pick an empty save slot and
# Play, and a window asks what the new game is (Delver, an Adventure, or a Custom Game: a pit, a maze, a castle, a stacked dungeon,
# how many floors, and more). With -Seed, -Level or -Floors it starts that level at once instead. Either way the mouse turns the view, the game's UI and
# sound are on, and monsters can hurt and kill you. tools\run-test.ps1 is for the tests: it holds the view still, lets
# the mouse go, hides the UI and mutes the sound, so it can't be played.
#
# It runs in a folder of its own, test\play, with its own options and saves, using the game and Java in test\game (made
# by tools\make-test-copy.ps1). So nothing done while playing changes a test, and a test never touches a game played.
# The newest build of the mod is put in each time. Close the window, or quit from the game's menu, to stop.
#
#   .\tools\play.ps1                     # the main menu, to choose and play; games saved there stay there
#   .\tools\play.ps1 -Seed 9             # straight into pit 9, in the first save slot (a game there is wiped)
#   .\tools\play.ps1 -Level maze         # straight into a maze
#   .\tools\play.ps1 -Level castle       # straight into a castle packed with rooms (docs/CASTLE.md)
#   .\tools\play.ps1 -Level weave        # straight into the weave test: passages over and under each other (docs/CROSSOVER.md),
#                                        # -Floors storeys of it joined by stairs and holes (8 when not given)
#   .\tools\play.ps1 -Level layers       # straight into the layers test: a way through thin layers (docs/CROSSOVER.md), -Floors of them
#   .\tools\play.ps1 -Level maze -Settings 'maze=4'   # a maze with passages over and under each other (on trial)
#   .\tools\play.ps1 -Continue           # straight into the game saved in the first slot
param(
    [string]$Seed = '1',
    [ValidateSet('pit', 'maze', 'castle', 'dungeon', 'tower', 'overworld', 'weave', 'layers')][string]$Level = 'pit',
    [int]$Floors = 0,
    # Settings for the level, as the tests give them ('a=b;c=d', Settings.java).
    [string]$Settings = '',
    [switch]$Continue,
    [int]$Port = 47831,
    # For the tests: another folder in test\ to play in, so a test never touches a person's saved games.
    [ValidatePattern('^[a-z-]+$')][string]$In = 'play'
)
$menu = -not ($Continue -or $PSBoundParameters.ContainsKey('Settings') -or $PSBoundParameters.ContainsKey('Seed') -or $PSBoundParameters.ContainsKey('Level') -or $PSBoundParameters.ContainsKey('Floors'))
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$game = Join-Path $root 'test\game'
$play = Join-Path $root "test\$In"
$pidFile = Join-Path $root "test\$In.pid"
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
New-Item -ItemType Directory -Force $saves, (Join-Path $play 'mods'), (Join-Path $root "test\$In-tmp") | Out-Null
if (Test-Path $mod) { Remove-Item -Recurse -Force $mod }
New-Item -ItemType Directory $mod | Out-Null
Copy-Item -Recurse $built $mod
# The town's own pictures and shapes (made by tools\make-town.ps1).
Get-ChildItem -LiteralPath (Split-Path $built) -Filter *.png | Copy-Item -Destination $mod
foreach ($folder in 'meshes', 'data') { Copy-Item -Recurse (Join-Path (Split-Path $built) $folder) $mod }
$slot = Join-Path $saves '0'
if ($Continue) {
    if (-not (Test-Path (Join-Path $slot 'delverfloors'))) { throw 'there is no saved game to go on with' }
} elseif (-not $menu -and (Test-Path $slot)) { Remove-Item -Recurse -Force $slot }

# The game's first ever run starts its tutorial, empty-handed: say it has been seen, so you start with the usual things.
$progress = Join-Path $saves 'game_0.dat'
if (-not $menu -and -not (Test-Path $progress)) { [IO.File]::WriteAllText($progress, "{`n`"sawTutorial`": true`n}") }

# Set for this game only, and put back after, so a test started next from this window is a test.
$set = @{
    DELVERFLOORS_TEST = '1'; DELVERFLOORS_PLAY = '1'; DELVERFLOORS_LEVEL = $(if ($menu) { $null } else { $Level }); DELVERFLOORS_SEED = $Seed
    DELVERFLOORS_FLOORS = "$Floors"; DELVERFLOORS_SLOT = '0'; DELVERFLOORS_PORT = "$Port"
    DELVERFLOORS_SHOTS = (Join-Path $root 'test\shots'); DELVERFLOORS_ROOMS = '1'
    DELVERFLOORS_MENU = $(if ($menu) { '1' } else { $null }); DELVERFLOORS_SETTINGS = $(if ($Settings) { $Settings } else { $null })
    DELVERFLOORS_THINGS = $null; DELVERFLOORS_WATER = $null; DELVERFLOORS_SAMPLE = $null
}
$before = @{}
foreach ($name in $set.Keys) {
    $before[$name] = [Environment]::GetEnvironmentVariable($name)
    [Environment]::SetEnvironmentVariable($name, $set[$name])
}
try {
    $p = Start-Process -FilePath $java -ArgumentList '-Xmx884m', "`"-Djava.io.tmpdir=$(Join-Path $root "test\$In-tmp")`"", '-jar', "`"$jar`"" -WorkingDirectory $play `
        -RedirectStandardOutput (Join-Path $root "test\$In.log") -RedirectStandardError (Join-Path $root "test\$In-errors.log") -PassThru
} finally {
    foreach ($name in $before.Keys) { [Environment]::SetEnvironmentVariable($name, $before[$name]) }
}
Set-Content -Path $pidFile -Value $p.Id
$what = if ($menu) { 'the game''s main menu: Play on an empty slot asks what kind of new game' } elseif ($Continue) { 'your saved game' } else { "a new $Level, seed $Seed, $Floors floors" }
Write-Host "Starting $what. It takes up to a minute; the window stands still while the level is made."
