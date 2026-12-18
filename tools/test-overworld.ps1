# The outdoor level's trial (Overworld.java, OVERWORLD.md): starts its own games from test\game and stops them.
# Makes the land from a seed, walks to every entrance, goes into each (one of the game's own dungeons, a maze and a
# pit of ours), brings the maze's orb back out and is paid for it, then saves inside the maze, starts the game again
# and leaves from the loaded save. Figures go to test\shots\overworld-<seed>.json, pictures beside it (ow<seed>-*.png).
# A passing run is the figures, no exceptions in test\game.log, and the pictures looked at.
#
#   .\tools\test-overworld.ps1 -Seed 1
param(
    [string]$Seed = '1',
    [int]$Port = 47830,
    [int]$Slot = 5
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$log = Join-Path $root 'test\game.log'
$u = "http://127.0.0.1:$Port"
function Ask($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content | ConvertFrom-Json }
function Start-Game {
    & (Join-Path $PSScriptRoot 'run-test.ps1') -Level overworld -Seed $Seed -Port $Port -Slot $Slot | Out-Null
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep 2
        try { $w = Ask '/overworld'; if ($w.level) { return } } catch { }
    }
    throw 'the game did not come up'
}
function Wait-Level($outdoors) {
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep 1
        try { $w = Ask '/overworld'; if ($w.level -and $w.outdoors -eq $outdoors) { Start-Sleep 2; return (Ask '/overworld') } } catch { }
    }
    throw "the game did not get $(if ($outdoors) { 'back outdoors' } else { 'inside' })"
}
$slotDir = Join-Path $root "test\game\save\$Slot"
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }   # the test copy's own save, never the real game's
$r = [ordered]@{ seed = $Seed }
$fail = @()
Start-Game
try {
    do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
    $w = Ask '/overworld'
    $r.land = $w | Select-Object size, kind, things, trees, decorated, builtMs, open, water, sloped, steepest
    $r.startedMs = [int]((Select-String -Path $log -Pattern 'loading: (\d+) ms' | Select-Object -Last 1).Matches[0].Groups[1].Value)
    $r.paths = Ask '/paths'
    $r.fps = (Ask '/fps?seconds=3').fps
    if (-not $w.outdoors -or $w.entrances.Count -ne 3) { $fail += 'not outdoors with three entrances' }
    if ($r.paths.differing -ne 0 -or $r.paths.gridDiffering -ne 0) { $fail += 'the quick path finding differs from the game''s' }
    Ask "/land?name=ow$Seed-land&scale=5" | Out-Null
    Ask '/place?floor=A&x=68.5&y=68.5&bearing=200&pitch=6' | Out-Null
    Ask "/shot?name=ow$Seed-start&frames=90" | Out-Null
    # On foot to every entrance, over the slopes and through the water.
    $r.walks = @()
    foreach ($e in $w.entrances) {
        $g = Ask "/goto?x=$($e.at[0])&y=$($e.at[1] + 3)&speed=0.08&seconds=150"
        $r.walks += [ordered]@{ to = $e.name; arrived = $g.arrived; replans = $g.replans }
        if (-not $g.arrived) { $fail += "could not walk to $($e.name)" }
    }
    Ask '/enter?n=0&look=1' | Out-Null
    Ask "/shot?name=ow$Seed-entrance&frames=90" | Out-Null
    # Each entrance: in, what is there, out again to the same spot.
    $r.entrances = @()
    for ($n = 0; $n -lt 3; $n++) {
        Ask "/enter?n=$n" | Out-Null
        $in = Wait-Level $false
        Ask "/shot?name=ow$Seed-inside-$n&frames=120" | Out-Null
        $row = [ordered]@{ name = $w.entrances[$n].name; key = $in.travelKey; level = $in.level; size = $in.size; kind = $in.kind; floors = $in.floors
            monsters = $in.monsters; waysOut = $in.waysOut }
        if ($n -eq 1) {
            # The maze: its orb taken and carried out by its door, as a player does.
            Ask '/boss?do=kill' | Out-Null
            $row.orb = (Ask '/takeorb').holdingOrb
            try { Ask '/useexit' | Out-Null } catch { }
        } else { Ask '/leave' | Out-Null }
        $out = Wait-Level $true
        $row.backAt = $out.player
        $row.gold = $out.gold
        $r.entrances += $row
        if ($in.travelKey -ne $w.entrances[$n].key) { $fail += "entrance $n led to $($in.travelKey)" }
        if ($n -gt 0 -and -not $in.levelOfFloors) { $fail += "entrance $n is not a level of floors" }
        if ([Math]::Abs($out.player[0] - $w.entrances[$n].at[0]) -gt 1.5) { $fail += "entrance ${n}: came back somewhere else" }
    }
    $out = Ask '/overworld'
    $r.handedIn = $out.handedIn; $r.gold = $out.gold; $r.holdingOrb = $out.holdingOrb
    if ($out.handedIn -ne 1 -or $out.holdingOrb) { $fail += 'the orb was not taken and paid for outdoors' }
    Ask "/shot?name=ow$Seed-back-out&frames=90" | Out-Null
    # Into the maze again: the saved one, the orb gone; saved there, the game started again, left from the loaded save.
    Ask '/enter?n=1' | Out-Null
    $again = Wait-Level $false
    $r.mazeAgain = $again | Select-Object level, kind, floors, monsters, orbsLying, player
    if ($again.orbsLying -ne 0) { $fail += 'the maze was made anew, not loaded' }
    Ask '/save' | Out-Null
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
Start-Game
try {
    $loaded = Ask '/overworld'
    $r.loaded = $loaded | Select-Object level, kind, floors, travelKey, gold, player
    if ($loaded.kind -ne 'maze' -or $loaded.gold -ne $r.gold) { $fail += 'the save made inside the maze did not load as it was' }
    Ask '/leave' | Out-Null
    $out = Wait-Level $true
    $r.outAfterLoad = $out | Select-Object level, kind, player, things
    Ask "/shot?name=ow$Seed-out-after-load&frames=90" | Out-Null
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
$r.exceptions = @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count
if ($r.exceptions -gt 0) { $fail += 'exceptions in test\game.log' }
$r.failed = $fail
$file = Join-Path $root "test\shots\overworld-$Seed.json"
$r | ConvertTo-Json -Depth 6 | Set-Content $file
Write-Host "Figures in $file"
if ($fail.Count) { Write-Host "FAILED: $($fail -join '; ')"; exit 1 } else { Write-Host 'Passed (now look at the pictures).' }
