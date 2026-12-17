# Test games on this PC sharing a level of floors (a trial, see Coop.java): one hosts a co-op run, the others join it
# (one unless -Players says more, up to 4). They are played from test\coop\game, a copy of the game with this mod and
# Delver Multiplayer's built one in it (from its repository's built mod, never the Workshop), and answer this mod's dev
# server: the host on -Port, the first joiner on -Port + 1, the second on -Port + 2. Their output goes to
# test\coop\host.log, join.log, join2.log and so on.
#
#   .\tools\coop-pair.ps1 -Multiplayer "C:\...\Delver Multiplayer\.claude\worktrees\floors-coop-0.5" [-Level pit -Floors 3 -Seed 9] [-Players 3]
#   .\tools\coop-pair.ps1 -Stop
param(
    [string]$Multiplayer = '',
    [string]$Level = 'pit',
    [int]$Floors = 3,
    [string]$Seed = '9',
    [int]$Port = 47851,
    # How many games, the host among them (2 to 4).
    [int]$Players = 2,
    # Extra options for every game's Delver Multiplayer test settings (DELVERMP_TEST), as "a,b=c".
    [string]$Options = '',
    # The same, for the host's game alone (save=N to leave for the menu as the pause menu's Quit does, saving the run).
    [string]$HostOptions = '',
    # An ordinary co-op run, with Custom Game there but off.
    [switch]$Normal,
    # As a player has it: no DELVERFLOORS_COOP, _LEVEL, _FLOORS or _SEED; the style comes from the Custom Game menu's own
    # file (save\delverfloors-menu.txt), written here from -Level, -Floors and -Seed as the menu would.
    [switch]$AsPlayer,
    # Go on with the run the last pair saved.
    [switch]$Continue,
    # Start one game again (join, join2 or join3) into the run the others are playing; nothing else is stopped or built.
    [string]$Again = '',
    [switch]$Stop
)
$ErrorActionPreference = 'Stop'
$test = Join-Path (Resolve-Path (Join-Path $PSScriptRoot '..')).Path 'test'
$coop = Join-Path $test 'coop'
$game = Join-Path $coop 'game'
$java = Join-Path $game 'jre-x64-windows\bin\java.exe'
$names = @('host', 'join', 'join2', 'join3')
function Stop-Pair {
    foreach ($who in $names) {
        $file = Join-Path $coop "$who.pid"
        if (-not (Test-Path $file)) { continue }
        $p = Get-Process -Id ([int](Get-Content $file)) -ErrorAction SilentlyContinue
        if ($p -and $p.Path -eq $java) { Stop-Process -Id $p.Id; $p.WaitForExit(); Write-Host "Stopped the $who game (process $($p.Id))" }
        Remove-Item $file
    }
}
if (-not $Again) { Stop-Pair }
if ($Stop) { return }

$built = Join-Path $Multiplayer 'mod\DelverMultiplayer'
if (-not $Multiplayer -or -not (Test-Path (Join-Path $built 'java\delvermp'))) { throw "no built Delver Multiplayer in '$Multiplayer' (pass -Multiplayer, and run its tools\build.ps1)" }
if (-not (Test-Path $java)) {
    New-Item -ItemType Directory -Force $game, (Join-Path $game 'mods') | Out-Null
    Copy-Item (Join-Path $test 'game\delver.jar') $game
    Copy-Item -Recurse (Join-Path $test 'game\jre-x64-windows') $game
}
if (-not $Again) { & (Join-Path $PSScriptRoot 'build.ps1') }
foreach ($mod in $(if ($Again) { @() } else { @($built, (Join-Path $PSScriptRoot '..\mod\DelverFloors')) })) {
    $to = Join-Path $game ('mods\' + (Split-Path $mod -Leaf))
    if (Test-Path $to) { Remove-Item -Recurse -Force $to }
    Copy-Item -Recurse $mod $to
}
$save = Join-Path $game 'save'
if ((Test-Path $save) -and -not $Continue -and -not $Again) { Remove-Item -Recurse -Force $save }
New-Item -ItemType Directory -Force $save, (Join-Path $coop 'shots') | Out-Null
[IO.File]::WriteAllText((Join-Path $save 'options.txt'), "{`n`"fullScreen`": false,`n`"musicVolume`": 0,`n`"sfxVolume`": 0,`n`"fpsLimit`": 60`n}`n")

Get-ChildItem Env: | Where-Object { $_.Name -like 'DELVERFLOORS_*' -or $_.Name -like 'DELVERMP_*' } | ForEach-Object { Remove-Item "Env:$($_.Name)" }
$env:DELVERFLOORS_TEST = '1'
$env:DELVERFLOORS_PLAY = '1'
$env:DELVERFLOORS_MENU = '1'
$env:DELVERMP_PORT = "$($Port + 10)"
if ($AsPlayer) {
    [IO.File]::WriteAllText((Join-Path $save 'delverfloors-menu.txt'), "style=$Level`nfloors=$Floors`nseed=$Seed`nseedFixed=true`n")
} elseif (-not $Normal) {
    $env:DELVERFLOORS_COOP = '1'
    $env:DELVERFLOORS_LEVEL = $Level
    $env:DELVERFLOORS_FLOORS = "$Floors"
    $env:DELVERFLOORS_SEED = $Seed
}
$env:DELVERFLOORS_SHOTS = Join-Path $coop 'shots'
if ($Players -lt 2 -or $Players -gt 4) { throw "-Players is 2 to 4" }
$places = @('20:40', '680:40', '1340:40', '20:420')
$n = 0
foreach ($who in $names[0..($Players - 1)]) {
    if ($Again -and $who -ne $Again) { $n++; continue }
    $env:DELVERFLOORS_PORT = "$($Port + $n)"
    $env:DELVERMP_LOG = "multiplayer-log-$who.txt"
    $env:DELVERMP_ID_FILE = "multiplayer-id-$who.txt"
    # The joiners stand apart: the first two tiles from the host, the others a tile further each.
    $env:DELVERMP_TEST = $(if ($who -eq 'host') { $(if ($Continue) { 'host' } else { 'host,newrun' }) } elseif ($n -eq 1) { 'join,apart' } else { "join,spot=$($n + 1):0" }) `
        + ",at=$($places[$n]),small,tough,name=$(@('Ava', 'Ben', 'Cy', 'Dee')[$n])" + $(if ($Options) { ",$Options" } else { '' }) + $(if ($HostOptions -and $who -eq 'host') { ",$HostOptions" } else { '' })
    $tmp = Join-Path $coop "tmp-$who"
    New-Item -ItemType Directory -Force $tmp | Out-Null
    $p = Start-Process -FilePath $java -ArgumentList '-Xmx884m', "`"-Djava.io.tmpdir=$tmp`"", '-jar', 'delver.jar' -WorkingDirectory $game `
        -RedirectStandardOutput (Join-Path $coop "$who.log") -RedirectStandardError (Join-Path $coop "$who-errors.log") -PassThru
    Set-Content (Join-Path $coop "$who.pid") $p.Id
    Write-Host "Started the $who game, process $($p.Id), dev server on 127.0.0.1:$($Port + $n)"
    if ($Again) { break }
    if ($n -eq 0) { Start-Sleep 12 } elseif ($n -lt $Players - 1) { Start-Sleep 6 }
    $n++
}
