# Proves the levels with a goal whatever their style, the maze above all (-Level maze, castle, pit or dungeon): every floor is
# walked to and back, the orb and the way out with them, the squares two floors share agree; the maze's stairs are
# walked down and up, and a crossing on them is not seen; the orb is taken, the undead chase and climb the stairs (in the castle, whose orb is at the top, come down them too), the
# game is saved and started again mid-escape, and the way out wins; the map opens on the player's floor with a page a
# floor, the way out marked, and turns. Pictures and results go to test\shots.
#
# Parts: goal (the walks of /goal, the exit and orb), stairs (the maze's or the castle's, down and up, a crossing on them
# not seen; the castle's also a fall and a crossing in each hall two floors high), map,
# escape (the boss, the door, the orb, the chase, a save mid-escape, the win). All when left out; the level is always
# started and /goal always asked, as the others need it.
#
#   .\tools\test-styles.ps1 -Level maze -Seed 1 -Floors 8
#   .\tools\test-styles.ps1 -Level pit -Seed 1 -Parts map               # only the map: a minute
#   .\tools\test-styles.ps1 -Level maze -Seed 3 -Floors 4 -Settings 'size=3;tangle=2;wells=2;theme=cave'
#   .\tools\test-styles.ps1 -Level castle -Seed 9
#   .\tools\test-styles.ps1 -Level dungeon -Seed 1 -Floors 3
#   .\tools\test-styles.ps1 -Level maze -Seed 3 -Floors 16 -PlanOnly     # only the walks and the start-up time (-Parts goal)
param(
    [ValidateSet('maze', 'castle', 'pit', 'dungeon')][string]$Level = 'maze',
    [string]$Seed = '1',
    [int]$Floors = 8,
    [string]$Settings = '',
    [string]$Name = '',
    [int]$Port = 47830,
    [string[]]$Parts = @('goal', 'stairs', 'map', 'escape'),
    [switch]$PlanOnly
)
$Parts = @($Parts | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })   # powershell -File gives one string
foreach ($p in $Parts) { if ($p -notin 'goal', 'stairs', 'map', 'escape') { throw "no such part: $p" } }
if ($PlanOnly) { $Parts = @('goal') }
foreach ($part in $Parts) { if ($part -notin 'goal', 'stairs', 'map', 'escape') { throw "no part $part`: goal, stairs, map, escape" } }
$ErrorActionPreference = 'Stop'
if ($Port -eq 47811) { throw 'not 47811: that is the port of your own Delver HD' }
$tools = $PSScriptRoot
$test = (Resolve-Path (Join-Path $tools '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
$tag = if ($Name) { $Name } else { "$Level$Seed-$Floors" }
$results = Join-Path $shots "$tag-results.txt"
$u = "http://127.0.0.1:$Port"
$log = Join-Path $test 'game.log'
$slot = 6
function Get-Dev([string]$path) {
    try { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 600).Content | ConvertFrom-Json }
    catch {
        $text = $_.ErrorDetails.Message
        if ($text) { $text | ConvertFrom-Json } else { [pscustomobject]@{ error = "$_" } }
    }
}
function Note([string]$text) {
    for ($try = 0; $try -lt 20; $try++) {
        try { Add-Content -Path $results -Value $text -ErrorAction Stop; break } catch { Start-Sleep -Milliseconds 100 }
    }
    Write-Host $text
}
$fails = 0
function Check([bool]$ok, [string]$what) { if ($ok) { Note "ok: $what" } else { $script:fails++; Note "FAIL: $what" } }
function F([double]$v) { $v.ToString('0.###', [Globalization.CultureInfo]::InvariantCulture) }
function Clear-Screens { for ($i = 0; $i -lt 3; $i++) { if (-not (Get-Dev '/overlays?clear=1').cleared) { break }; Start-Sleep -Milliseconds 300 } }
function Shot([string]$what, [int]$frames = 90) { Clear-Screens; Get-Dev "/shot?name=$tag-$what&frames=$frames" | Out-Null }
function Start-Level {
    & (Join-Path $tools 'run-test.ps1') -Port $Port -Level $Level -Floors $Floors -Seed $Seed -Slot $slot -Settings $Settings | Out-Null
    for ($waited = 0; $waited -lt 600; $waited += 2) {
        Start-Sleep 2
        if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up|the saved tower is back|a frame failed' -Quiet)) { break }
    }
    for ($i = 0; $i -lt 120; $i++) { if ((Get-Dev '/layout').fade -le 0) { break }; Start-Sleep -Milliseconds 500 }
    Get-Dev '/limit?fps=60' | Out-Null
    Clear-Screens
}
function Wait-Escape([int]$seconds, [scriptblock]$until) {
    $e = $null
    for ($t = 0; $t -le $seconds; $t += 2) { $e = Get-Dev '/escape'; if (& $until $e) { break }; Clear-Screens; Start-Sleep 2 }
    $e
}
# The middle of a letter's squares on a floor's plan of the maze (Maze.map): the treads of a flight are lettered.
function Find-Tread([string[]]$rows, [char]$letter) {
    $xs = @(); $ys = @()
    for ($y = 0; $y -lt $rows.Count; $y++) { for ($x = 0; $x -lt $rows[$y].Length; $x++) { if ($rows[$y][$x] -ceq $letter) { $xs += $x; $ys += $y } } }
    if (-not $xs.Count) { return $null }
    , @((($xs | Measure-Object -Average).Average + 0.5), (($ys | Measure-Object -Average).Average + 0.5))
}

Set-Content -Path $results -Value "$Level, seed $Seed, $Floors floors, settings '$Settings', parts $($Parts -join ',') ($(Get-Date -Format s))"
$dir = Join-Path $test "game\save\$slot"
if (Test-Path $dir) { Remove-Item -Recurse -Force -LiteralPath $dir }
Start-Level
Note ((Select-String -Path $log -Pattern 'the tower is up' | Select-Object -Last 1).Line)
$g = Get-Dev '/goal'
Note ($g | ConvertTo-Json -Compress)
# A maze laid the fourth way (docs/CROSSOVER.md) has two parts a floor, its decks (2k) over its own (2k + 1): floor k is
# part Part(k) to stand on, and its letter is either part's.
# A maze in layers (maze 6 or more) has two layers a floor too, each a page of its own: not halves of one.
$inLayers = $Level -eq 'maze' -and $Settings -match '(^|;)\s*maze\s*=\s*([6-9]|\d\d)'
$halves = $Level -eq 'maze' -and [int]$g.floors -eq 2 * $Floors -and -not $inLayers
function Part([int]$k) { if ($halves) { 2 * $k + 1 } else { $k } }
function Letter([int]$k) { "$([char](65 + (Part $k)))" }
function OnFloor([string]$letter, [int]$k) { $letter -eq (Letter $k) -or ($halves -and $letter -eq "$([char](65 + 2 * $k))") }
if ($halves) { Note "two parts a floor: $($g.floors) parts" }
# The map's pages and the floors walked: a floor each, or in a maze in layers (Settings.maze 6) a layer each, two a floor.
$pages = if ($halves) { $Floors } else { [int]$g.floors }
if ($g.error) { Check $false "a $Level with a goal ($($g.error))"; & (Join-Path $tools 'stop-test.ps1') | Out-Null; exit 1 }
Check ($g.kind -eq $Level -and ($g.floors -eq $Floors -or $halves -or $g.floors -eq 2 * $Floors)) "a $Level of $Floors floors"
if ($Parts -contains 'goal') {
Check $g.orbWalkedBothWays 'the orb and the way out are walked between'
# (The dungeon's floors are the game's own, with slopes and things a body slips past that this walk, by whole squares,
# takes for shut: that its floors are got to through the holes is proved by test-dungeon.ps1, which walks and falls.)
if ($Level -ne 'dungeon') { Check $g.orbGotToFromPlayer 'the orb is got to from the start' }
Check ($g.exitIsDoor -and $g.exitWalkedBothWays) 'the way out is the game''s exit door, walked to and back'
$own = @(for ($k = 0; $k -lt $pages; $k++) { @($g.gotToFromPlayer)[(Part $k)] })   # a floor's upper part holds only its decks
if ($Level -ne 'dungeon') { Check (@($own | Where-Object { $_ -lt 50 }).Count -eq 0) "every floor is got to from the start ($($g.gotToFromPlayer -join ', ') squares)" }
if ($halves) { Check ($g.storeyDiffer -eq 0) "both parts of each floor are the same where they share ($($g.storeySquares) squares; $(@($g.sharedDifferAt) -join '; '))" }
if ($Level -in 'maze', 'castle') {
    Check (@($g.notWalkedAt).Count -eq 0) "every open square is walked to and back ($(@($g.notWalkedAt) -join '; '))"
    Check (($g.stuck | Measure-Object -Sum).Sum -eq 0) 'nowhere got to is without a way out'
    Check ($g.sharedDiffer -eq 0 -and ($g.sharedSquares -gt 0 -or $Floors -eq 1)) "stairs and wells are the same from both floors ($($g.sharedSquares) squares)"
    Check (($g.itemsOutOfReach | Measure-Object -Sum).Sum -eq 0) "everything to find can be got to ($(@($g.itemsOutOfReachAt) -join '; '))"
}
Get-Dev '/look?at=exit&back=2.5&pitch=0' | Out-Null
Shot 'exit'
Get-Dev '/look?at=orb&back=5&pitch=-12' | Out-Null
Shot 'orb'
}

    if ($Level -eq 'maze' -and $Parts -contains 'stairs') {
        Get-Dev '/monsters?on=0' | Out-Null
        for ($k = 0; $k + 1 -lt $Floors; $k++) {
            $rows = @((Get-Dev "/mazemap?floor=$k").map -split '\s+' | Where-Object { $_ })
            $top = Find-Tread $rows 'a'; $two = Find-Tread $rows 'b'; $end = Find-Tread $rows 'n'
            if (-not $top -or -not $end) { Note "no lettered stairs on floor $([char](65 + $k)) (a maze in layers has ramps: test-maze-layers.ps1)"; break }
            $dx = $two[0] - $top[0]; $dy = $two[1] - $top[1]
            $hx = $top[0] - 2 * $dx; $hy = $top[1] - 2 * $dy; $fx = $end[0] + 2 * $dx; $fy = $end[1] + 2 * $dy
            Clear-Screens
            Get-Dev "/place?floor=$(Part $k)&x=$(F $hx)&y=$(F $hy)&bearing=$(F ([Math]::Atan2($dy, $dx) * 180 / [Math]::PI))&pitch=-12" | Out-Null
            if ($k -eq 0) { Shot 'stairs-down' }
            $w = Get-Dev "/walk?route=$(F $fx),$(F $fy)&speed=0.06&seconds=25&name=$tag-down$k"
            $s = Get-Dev '/status'
            $down = OnFloor $s.floor ($k + 1)
            Clear-Screens
            $w = Get-Dev "/walk?route=$(F $hx),$(F $hy)&speed=0.06&seconds=25&name=$tag-up$k"
            $s2 = Get-Dev '/status'
            Check ($down -and (OnFloor $s2.floor $k)) "floor $([char](65 + $k))'s stairs are walked down and back up (down to $($s.floor) $($s.local -join ','), up to $($s2.floor) $($s2.local -join ','))"
            # A crossing halfway down, standing still: the same picture from either floor's part.
            $mx = $top[0] + 7 * $dx; $my = $top[1] + 7 * $dy
            Get-Dev "/freeze?on=1" | Out-Null
            Get-Dev '/auto?on=0' | Out-Null
            Get-Dev "/place?floor=$(Part $k)&x=$(F $mx)&y=$(F $my)&bearing=$(F ([Math]::Atan2($dy, $dx) * 180 / [Math]::PI))&pitch=-8&hold=1" | Out-Null
            Shot "cross$k-a"; Shot "cross$k-n" 20
            Get-Dev '/cross?dir=down' | Out-Null
            Shot "cross$k-b"
            $noise = Get-Dev "/diff?a=$tag-cross$k-a&b=$tag-cross$k-n"; $d = Get-Dev "/diff?a=$tag-cross$k-a&b=$tag-cross$k-b"
            Get-Dev '/auto?on=1' | Out-Null
            Get-Dev "/freeze?on=0" | Out-Null
            Note "crossing on floor $([char](65 + $k))'s stairs: $($d | ConvertTo-Json -Compress); with nothing done: $($noise | ConvertTo-Json -Compress)"
            # Grass sways by where it really is in the map, so tufts in sight of the stairs lean otherwise, and far from the map's corner single pixels change along edges: up to 0.11 seen. A light that differs changes whole walls (1.0).
            Check ($null -ne $d.meanDifference -and [double]$d.meanDifference -le [double]$noise.meanDifference + 0.15) "the crossing on floor $([char](65 + $k))'s stairs is not seen (mean change $($d.meanDifference), $($noise.meanDifference) with nothing done)"
        }
        Get-Dev '/monsters?on=1' | Out-Null
    }

# The same eye pictured before and after a crossing, standing still where place says (with its feet, in the air).
# In a hall two floors high a candle's flicker or the orb's glow lights the props near it only from their own floor (docs/HOW-IT-WORKS.md,
# as in every style), which no eye sees: up to 0.9 there, where a wall lit otherwise changes the whole picture.
function Test-Still([string]$place, [string]$name, [string]$what, [double]$most = 0.2) {   # 0.175 was single pixels along the edges of cave rock, far from the map's corner
    Get-Dev '/freeze?on=1' | Out-Null
    Get-Dev '/auto?on=0' | Out-Null
    Get-Dev "/place?$place&hold=1" | Out-Null
    Shot "$name-a"; Shot "$name-n" 20
    Get-Dev '/cross?dir=down' | Out-Null
    Shot "$name-b"
    $noise = Get-Dev "/diff?a=$tag-$name-a&b=$tag-$name-n"; $d = Get-Dev "/diff?a=$tag-$name-a&b=$tag-$name-b"
    Get-Dev '/auto?on=1' | Out-Null
    Get-Dev '/freeze?on=0' | Out-Null
    Check ($null -ne $d.meanDifference -and [double]$d.meanDifference -le [double]$noise.meanDifference + $most) "the crossing $what is not seen (mean change $($d.meanDifference), $($noise.meanDifference) with nothing done)"
}
if ($Level -eq 'castle' -and $Parts -contains 'stairs') {
    Get-Dev '/monsters?on=0' | Out-Null
    $c = Get-Dev '/castle'
    foreach ($s in $c.stairs) {
        $k = $s.upper; $way = @($s.way | ForEach-Object { "$(F $_[0]),$(F $_[1])" })
        Clear-Screens
        Get-Dev "/place?floor=$(Letter $k)&x=$(F $s.way[0][0])&y=$(F $s.way[0][1])&bearing=0" | Out-Null
        Get-Dev "/walk?route=$($way -join ';')&speed=0.06&seconds=25&name=$tag-down$k" | Out-Null
        $a = Get-Dev '/status'
        Clear-Screens
        $back = @($way); [array]::Reverse($back)
        Get-Dev "/walk?route=$($back -join ';')&speed=0.06&seconds=25&name=$tag-up$k" | Out-Null
        $b = Get-Dev '/status'
        Check ($a.floor -eq (Letter ($k + 1)) -and $b.floor -eq (Letter $k)) "floor $(Letter $k)'s stairs are walked down and back up (down to $($a.floor) $($a.local -join ','), up to $($b.floor) $($b.local -join ','))"
        $on = [Math]::Atan2($s.way[3][1] - $s.way[2][1], $s.way[3][0] - $s.way[2][0]) * 180 / [Math]::PI
        Test-Still "floor=$(Letter $k)&x=$(F $s.cross[0])&y=$(F $s.cross[1])&bearing=$(F $on)&pitch=-8" "cross$k" "on floor $(Letter $k)'s stairs"
    }
    foreach ($h in $c.holes) {
        $k = $h.upper; $x = $h.x + $h.w / 2; $y = $h.y + $h.d / 2
        $over = -0.5 - 4 * $k
        Clear-Screens
        Get-Dev "/place?floor=$(Letter $k)&x=$(F $x)&y=$(F $y)&feet=$(F $over)&bearing=45" | Out-Null
        Get-Dev "/walk?dx=1&dy=0&speed=0&seconds=4&name=$tag-fall$k" | Out-Null
        $a = Get-Dev '/status'
        Check ($a.floor -eq (Letter ($k + 1))) "a fall from floor $(Letter $k)'s gallery lands in the $($h.hall) below (on $($a.floor) $($a.local -join ','))"
        Test-Still "floor=$(Letter $k)&x=$(F $x)&y=$(F $y)&feet=$(F ($over - 2.3))&bearing=45&pitch=-10" "hall$k" "in the air over the $($h.hall) under floor $(Letter $k)" 1.8   # a candle's or lantern's light falls only on its own floor's props: up to 1.57 where a lit table stands before the eye, looked at and hardly seen
    }
    Get-Dev '/monsters?on=1' | Out-Null
}

if ($Parts -contains 'map') {
    # By the way out (the start), the map revealed round it: our page, the player's floor, a page a floor, the door
    # marked; then, with another floor been to (the stairs part walks to each), the arrow keys turn to it.
    Get-Dev '/monsters?on=0' | Out-Null
    Get-Dev '/look?at=exit&back=2.5&pitch=0' | Out-Null
    Clear-Screens
    Get-Dev '/floorsmap?ui=1&reveal=1&open=1' | Out-Null
    Get-Dev '/shot?name=styles-settle&frames=10' | Out-Null   # the game's page is swapped for ours on the next frame
    $m = Get-Dev '/floorsmap'
    Note "map: $($m | ConvertTo-Json -Compress -Depth 4)"
    Get-Dev "/shot?name=$tag-map&frames=30" | Out-Null
    $seen = @($m.seen)
    $been = @(for ($k = 0; $k -lt $pages; $k++) { if ([int]$seen[(Part $k)] -gt 0 -or ($halves -and [int]$seen[2 * $k] -gt 0)) { $k } })
    Check ($m.up -eq 'FloorsMapPage' -and [int]$m.page -eq [int]$m.own -and [int]$m.page -ge 0) "the map is ours, open on the player's floor (page $($m.page), the player on $($m.own))"
    Check (@($m.marks).Count -eq $pages) "the map has a page a floor ($(@($m.marks).Count) of $pages)"
    Check ([string]@($m.marks)[[int]$m.own] -match 'Way out') "the way out is marked on the player's page ($(@($m.marks)[[int]$m.own]))"
    Check ($m.cornerUsed -and [int]$m.corner -ge 0) "the corner map is ours (part $($m.corner))"
    if ($been.Count -ge 2) {
        $key = if (@($been | Where-Object { $_ -gt [int]$m.page }).Count) { 20 } else { 19 }   # down a page, or up from the last
        $t = Get-Dev "/floorsmap?key=$key"
        Get-Dev "/shot?name=$tag-map-turned&frames=30" | Out-Null
        Check ([int]$t.page -ne [int]$m.page -and $been -contains [int]$t.page) "the arrow keys turn to another floor been to ($($m.page) to $($t.page); been to $($been -join ','))"
    } else { Note "only one floor been to ($($been -join ',')): the turning is not tried" }
    Get-Dev '/floorsmap?shut=1&ui=0' | Out-Null
    Clear-Screens
    Get-Dev '/monsters?on=1' | Out-Null
}

if ($Parts -contains 'escape') {
    Get-Dev '/look?at=orb&back=3&pitch=-10' | Out-Null
    $there = @((Get-Dev '/boss').bosses | Where-Object { $_.active -and [double]$_.hp -gt 0 }).Count
    $b = Get-Dev '/boss?do=kill'
    Check ($there -eq 1 -and @($b.bosses | Where-Object { $_.active -and $_.hp -gt 0 }).Count -eq 0) 'the boss was there, and dies to the blow'
    Clear-Screens
    $x = Get-Dev '/useexit'
    Check ($x.message -match 'ORB' -and $x.levelChanged -eq $false) "without the orb the door refuses ($($x.message))"
    Start-Sleep 2
    Clear-Screens
    $t = Get-Dev '/takeorb'
    Check ($t.holdingOrb -eq $true -and $t.orbInPack -eq 1) 'the orb is picked up'
    Clear-Screens
    $e = Wait-Escape 30 { param($q) $q.chase.spawned -ge 3 }
    Note "they came on: $(@($e.spawns | ForEach-Object { "$($_.floor) with the player on $($_.playerFloor)" }) -join '; ')"
    Check ($e.chase.spawned -ge 3 -and $e.spawnsOnBadGround -eq 0 -and $e.spawnsTooNear -eq 0 -and $e.spawnsOnWrongFloor -eq 0) "the undead come, on good ground, on the player's floor or ahead of them, and not too near ($($e.chase.spawned) so far; $($e.spawnsOnBadGroundAt -join '; '))"
    if ($Level -eq 'maze' -and $Floors -ge 2) {
        # Put on the bottom floor near the stairs' foot, a chaser climbs to the player stood at their head.
        $k = $Floors - 2
        $rows = @((Get-Dev "/mazemap?floor=$k").map -split '\s+' | Where-Object { $_ })
        $top = Find-Tread $rows 'a'; $two = Find-Tread $rows 'b'
        if ($top) { $dx = $two[0] - $top[0]; $dy = $two[1] - $top[1]; $head = @(($top[0] - 2 * $dx), ($top[1] - 2 * $dy)) }
    }
    $tries = @()   # where the player stands, the way they face, the floor the chasers are put on, and the floor they should come to
    if ($Level -eq 'maze' -and $Floors -ge 2 -and $top) {
        $tries += @{ stand = $head; face = @($dx, $dy); from = (Letter ($k + 1)); to = $k; verb = 'climb'; done = 'climbed' }
    }
    if ($Level -eq 'castle' -and $Floors -ge 2) {
        # The orb is at the top, so the player with it goes down: chasers from the floor they left come down the stair after
        # them, stood at its foot, and those ahead climb to them, stood at its head.
        $way = @((Get-Dev '/castle').stairs)[0].way; $n = $way.Count
        $tries += @{ stand = $way[$n - 1]; face = @(($way[$n - 2][0] - $way[$n - 1][0]), ($way[$n - 2][1] - $way[$n - 1][1])); from = 'A'; to = 1; verb = 'come down'; done = 'came down' }
        $tries += @{ stand = $way[0]; face = @(($way[1][0] - $way[0][0]), ($way[1][1] - $way[0][1])); from = 'B'; to = 0; verb = 'climb'; done = 'climbed' }
    }
    foreach ($try in $tries) {
        $to = $try.to
        Get-Dev '/chase?on=0&clear=1' | Out-Null
        Get-Dev "/place?floor=$(Part $to)&x=$(F $try.stand[0])&y=$(F $try.stand[1])&bearing=$(F ([Math]::Atan2($try.face[1], $try.face[0]) * 180 / [Math]::PI))&pitch=$(if ($try.verb -eq 'climb') { -20 } else { 10 })&hold=1" | Out-Null
        $came = 0
        for ($r = 1; $r -le 4; $r++) {
            Get-Dev '/chase?clear=1' | Out-Null
            Start-Sleep 1
            $put = Get-Dev "/chase?put=$($try.from)&from=4&to=12"
            if (-not $put.put) { Note "no ground for a chaser: $($put | ConvertTo-Json -Compress -Depth 4)"; continue }
            $id = $put.put.id
            $there = { param($c) $c.id -eq $id -and (OnFloor $c.floor $to) -and [double]$c.fromPlayer -lt 7 }   # a mage stops to cast from some way off
            $clock = [Diagnostics.Stopwatch]::StartNew()
            $e = Wait-Escape 75 { param($q) @($q.chasers | Where-Object { & $there $_ }).Count -gt 0 }
            $ok = @($e.chasers | Where-Object { & $there $_ }).Count -gt 0
            if ($ok) { $came++ }
            $c = @($e.chasers | Where-Object { $_.id -eq $id }) | Select-Object -First 1
            Note "chaser ${r}, $($put.put.name), $($put.put.walkToWay) steps from the stairs: $(if ($ok) { "$($try.done) to the player" } else { "did NOT $($try.verb)" }) in $([Math]::Round($clock.Elapsed.TotalSeconds)) s, on $($c.floor), $($c.fromPlayer) away"
            if ($ok -and $came -eq 1) { Shot "chaser$(if ($try.verb -ne 'climb') { '-down' })" }
        }
        Check ($came -ge 3) "chasers find the stairs and $($try.verb) to the player ($came of 4)"
        Get-Dev '/chase?clear=1&on=1' | Out-Null
    }
    Clear-Screens
    Get-Dev '/save' | Out-Null
    $errors = @(Select-String -Path $log, (Join-Path $test 'game-errors.log') -Pattern 'Exception|a frame failed' -ErrorAction SilentlyContinue)
    Check ($errors.Count -eq 0) "no exceptions before saving$(if ($errors.Count) { ": $($errors[0].Line)" })"
    Copy-Item $log (Join-Path $shots "$tag-game.log") -Force
    & (Join-Path $tools 'stop-test.ps1') | Out-Null
    Start-Level
    $e = Get-Dev '/escape'; $g2 = Get-Dev '/goal'
    Check ($e.inPit -and $e.holdingOrb -and $g2.kind -eq $Level -and $g2.orb -eq $g.orb -and $g2.exitIsDoor) 'saved and started again: the same level, the orb carried'
    $e = Wait-Escape 45 { param($q) $q.chase.spawned -ge 1 -or $q.chasersNearPlayer -ge $q.chase.cap }
    Check ($e.chase.spawned -ge 1 -or $e.chasersNearPlayer -ge $e.chase.cap) 'and the chase goes on'
    $x = Get-Dev '/useexit'
    Check ($x.levelChanged -and $x.after.levelFile -eq 'levels/camp-ending.bin' -and -not $x.after.inPit) "with the orb the door wins ($($x.after.levelFile))"
}
$errors = @(Select-String -Path $log, (Join-Path $test 'game-errors.log') -Pattern 'Exception|a frame failed' -ErrorAction SilentlyContinue)
Check ($errors.Count -eq 0) "no exceptions$(if ($errors.Count) { ": $($errors[0].Line)" })"
& (Join-Path $tools 'stop-test.ps1') | Out-Null
Note "failures: $fails"
exit $(if ($fails -eq 0) { 0 } else { 1 })
