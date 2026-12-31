# Runs the proofs of a maze laid in thin layers (Settings.maze 6; docs/CROSSOVER.md, MazeLayers.java, MazeLayersBuild.java)
# against a test game started with .\tools\run-test.ps1 -Level maze -Settings 'maze=6' [-Seed S -Floors F]: F floors
# are 2F layers, layer k part k, 2 lower than the one above; a body crosses between any two neighbouring layers anywhere,
# by its height. Pictures go to test\shots (named ml-...), the figures to the screen and to test\shots\maze-layers-results.txt.
#
# The proofs: the goal walked (/goal: the orb and the exit door walked to and back, every square walked both ways, nothing
# got to without a way out, the squares two layers share the same in both); pictures of the start, ramps, galleries and
# wells; crossings standing still on ramps (up and down), in wells and in rooms with galleries (the same eye in two
# layers); walks down and up ramps and down galleries' stairs, and falls down wells and holes, each with the crossings
# it should have, and a walk and a fall with crossing off to compare; the map (a page a layer, the layers above and below
# faint, the ways' ends marked, each ramp's with the layer it leads to, the squares walked told from those only seen, a tall
# space seen on every layer it reaches); the rooms' doors (each set in a wall, a shut one stopping the player, a monster
# coming through one); chasers led after the player carrying the orb, put a
# layer below, a layer above and two layers below (Ways.OfLayers); the frame rate in a few places, with the other layers
# drawn and not.
#
#   .\tools\test-maze-layers.ps1
#   .\tools\test-maze-layers.ps1 -Parts goal,fps -Most 6
#
# Parts: goal, pictures, still, walks, falls, map, doors, chase, fps (all when left out; chase takes the orb, so it goes last but fps). -Most: how many ramps, galleries and wells each
# part takes at most (spread over the layers). -ChaseSkip, -ChaseRamps: the chase's ramps, so many left out and then so many
# taken: the six of a whole run (10 minutes) can be shared between copies of the game run side by side (-Port).
param(
    [int]$Port = 47830,
    [string[]]$Parts = @('goal', 'pictures', 'still', 'walks', 'falls', 'map', 'doors', 'chase', 'fps'),
    [int]$Most = 10,
    [int]$ChaseSkip = 0,
    [int]$ChaseRamps = 6
)
$ErrorActionPreference = 'Stop'
$Parts = @($Parts | ForEach-Object { $_ -split ',' })   # given through -File, a list is one string
foreach ($p in $Parts) { if ($p -notin 'goal', 'pictures', 'still', 'walks', 'falls', 'map', 'doors', 'chase', 'fps') { throw "no such part: $p" } }
$u = "http://127.0.0.1:$Port"
$shots = Join-Path $PSScriptRoot '..\test\shots'
$results = Join-Path $shots 'maze-layers-results.txt'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content }
function Out-Result($line) {
    Write-Host $line
    for ($i = 0; $i -lt 20; $i++) { try { Add-Content -Path $results -Value $line -ErrorAction Stop; return } catch { Start-Sleep -Milliseconds 200 } }
}
function Num($v) { ([double]$v).ToString('0.###', $inv) }
function Check($what, $ok) { if ($ok) { Out-Result "  ok: $what" } else { Out-Result "  FAILED: $what" } }
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content -Path $results -Value "Delver Floors maze in layers proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

$layout = Get-Dev '/layout' | ConvertFrom-Json
$plan = Get-Dev '/mazelayers?places=1' | ConvertFrom-Json
if ($plan.error -or -not $plan.places) { throw 'not a maze in layers: start it with .\tools\run-test.ps1 -Level maze -Settings ''maze=6''' }
$p = $plan.places
$n = [int]$plan.layers
function Name($k) { if ($k -lt 26) { [string][char](65 + $k) } else { [string]$k } }   # as Layout.name
function Walk-Of($k) { -0.5 - 2 * $k }
function Cross-Of($k) { [double]$layout.cross[$k] }   # between layer k and k + 1
function Bearing($dx, $dy) { if ($dx -gt 0) { 0 } elseif ($dx -lt 0) { 180 } elseif ($dy -gt 0) { 90 } else { 270 } }
# At most $Most of a list, spread over it.
function Spread($list) {
    $all = @($list)
    if ($all.Count -le $Most) { return $all }
    return @(for ($i = 0; $i -lt $Most; $i++) { , $all[[int][Math]::Floor($i * $all.Count / $Most)] })   # the comma keeps a ramp's numbers together
}
Out-Result "the maze: seed $($plan.seed), $n layers, size $($plan.size); $(@($p.ramps).Count) ramps, $(@($p.wells).Count) wells, $(@($p.galleries).Count) galleries, $(@($p.holes).Count) holes; the way $($plan.route.length) cells, $($plan.route.ups) climbs ($($plan.route.layers))"
$log = Join-Path $PSScriptRoot '..\test\game.log'
$up = Select-String -Path $log -Pattern 'the tower is up' | Select-Object -Last 1
$made = Select-String -Path $log -Pattern 'the maze in layers:' | Select-Object -Last 1
if ($made) { Out-Result ("made: " + ($made.Line -replace '^.*\}; ', '')) }
if ($up) { Out-Result ("started: " + ($up.Line -replace '^.*the tower is up: ', '')) }
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/god?on=1' | Out-Null
Get-Dev '/monsters?on=0' | Out-Null

# Ramps one to a layer, galleries and wells spread over the layers.
$byLayer = @{}
foreach ($r in @($p.ramps)) { if (-not $byLayer.ContainsKey([int]$r[0])) { $byLayer[[int]$r[0]] = $r } }
$ramps = Spread @($byLayer.Keys | Sort-Object | ForEach-Object { , $byLayer[$_] })
$galleries = Spread @($p.galleries)
$wells = Spread @($p.wells)
$holes = Spread @($p.holes)
# A ramp [k, hx, hy, fx, fy, dx, dy]: the middle of step a (a = 1 to 8 down from the head) is head + (1.5 + a) along it.
function Step($r, $a) { @(([double]$r[1] + $r[5] * (1.5 + $a)), ([double]$r[2] + $r[6] * (1.5 + $a))) }
# A gallery's ledge to stand on and the foot of its stair, and which way the stair goes: [x, y, fx, fy, dx, dy].
function Gallery-Way($g) {
    $x0 = [int]$g.box[0]; $y0 = [int]$g.box[1]; $x1 = [int]$g.box[2]; $y1 = [int]$g.box[3]
    switch ([int]$g.sides) {
        1 { return @(($x0 + 4), ($y0 + 0.5), ($x0 + 4), ($y0 + 9.5), 0, 1) }    # north
        4 { return @(($x0 + 4), ($y1 + 0.5), ($x0 + 4), ($y1 - 8.5), 0, -1) }   # south
        8 { return @(($x0 + 0.5), ($y0 + 4), ($x0 + 9.5), ($y0 + 4), 1, 0) }    # west
        default { return @(($x1 + 0.5), ($y0 + 4), ($x1 - 8.5), ($y0 + 4), -1, 0) }   # east
    }
}

# The game fades in from black when it starts: wait for its fade to end, then for two still pictures to be the same.
Get-Dev "/place?floor=0&x=$($p.start[0])&y=$($p.start[1])&bearing=0&pitch=0&hold=1" | Out-Null
for ($i = 0; $i -lt 60 -and (Get-Dev '/layout' | ConvertFrom-Json).fade -gt 0; $i++) { Start-Sleep -Milliseconds 500 }
for ($i = 0; $i -lt 30; $i++) {
    Get-Dev '/shot?name=ml-fade-a&frames=60' | Out-Null
    Get-Dev '/shot?name=ml-fade-b&frames=60' | Out-Null
    $d = Get-Dev '/diff?a=ml-fade-a&b=ml-fade-b' | ConvertFrom-Json
    if ([double]$d.meanDifference -lt 0.01) { break }
}
Out-Result "faded in: two still pictures a second apart differ by $($d.meanDifference)"

if ($Parts -contains 'goal') {
Out-Result '--- the goal'
$g = Get-Dev '/goal' | ConvertFrom-Json
if ($g.error) { Check "a maze with a goal ($($g.error))" $false }
else {
    Out-Result "orb $($g.orb), exit $($g.exit); squares $($g.squares -join ', '); not walked both ways in wells (fallen into, never walked up from) $($g.notWalkedInWells)"
    Check "a maze of $n layers" ($g.kind -eq 'maze' -and [int]$g.floors -eq $n)
    Check 'the orb is got to from the start' $g.orbGotToFromPlayer
    Check 'the orb and the way out are walked between' $g.orbWalkedBothWays
    Check 'the way out is the game''s exit door, walked to and back' ($g.exitIsDoor -and $g.exitWalkedBothWays)
    Check "every open square is walked to and back ($(@($g.notWalkedAt) -join '; '))" (@($g.notWalkedAt).Count -eq 0)
    Check "nowhere got to is without a way out ($(@($g.stuckAt) -join '; '))" ((($g.stuck | Measure-Object -Sum).Sum) -eq 0)
    Check "every layer is got to ($($g.gotToFromPlayer -join ', '))" (@($g.gotToFromPlayer | Where-Object { $_ -lt 50 }).Count -eq 0)
    Check "the squares two layers share are the same in both ($($g.sharedSquares) squares; $(@($g.sharedDifferAt) -join '; '))" ($g.sharedDiffer -eq 0 -and ($g.sharedSquares -gt 0 -or $n -eq 1))
    Check "everything to find can be got to ($(@($g.itemsOutOfReachAt) -join '; '))" ((($g.itemsOutOfReach | Measure-Object -Sum).Sum) -eq 0)
}
}

function Picture($name, $place) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Out-Result "picture $name`: $(Get-Dev "/shot?name=$name&frames=60")"
}

if ($Parts -contains 'pictures') {
Out-Result '--- pictures'
Picture 'ml-start' "floor=0&x=$($p.start[0])&y=$($p.start[1])&bearing=0&pitch=0"
Get-Dev '/look?at=exit&back=2.5&pitch=0' | Out-Null
Out-Result "picture ml-exit: $(Get-Dev '/shot?name=ml-exit&frames=60')"
Get-Dev '/look?at=orb&back=4&pitch=-12' | Out-Null
Out-Result "picture ml-orb: $(Get-Dev '/shot?name=ml-orb&frames=60')"
$i = 0
foreach ($r in @($ramps | Select-Object -First 3)) {
    $b = Bearing $r[5] $r[6]
    Picture "ml-ramp$i-head" "floor=$($r[0])&x=$($r[1])&y=$($r[2])&bearing=$b&pitch=-15"
    Picture "ml-ramp$i-foot-up" "floor=$([int]$r[0] + 1)&x=$($r[3])&y=$($r[4])&bearing=$(($b + 180) % 360)&pitch=12"
    $i++
}
$i = 0
foreach ($g in @($galleries | Select-Object -First 3)) {
    $w = Gallery-Way $g
    Picture "ml-gallery$i-over-the-room" "floor=$($g.layer)&x=$($w[0])&y=$($w[1])&bearing=$(Bearing $w[4] $w[5])&pitch=-25"
    Picture "ml-gallery$i-up-from-the-floor" "floor=$($g.floor)&x=$($w[2])&y=$($w[3])&bearing=$(Bearing (-$w[4]) (-$w[5]))&pitch=20"
    $i++
}
$i = 0
foreach ($w in @($wells | Select-Object -First 2)) {
    $top = [int]$w.layers[0]; $bottom = [int]$w.layers[-1]
    Picture "ml-well$i-down" "floor=$top&x=$([double]$w.middle[0] - 3)&y=$([double]$w.middle[1])&bearing=0&pitch=-55"
    Picture "ml-well$i-up" "floor=$bottom&x=$([double]$w.middle[0] - 1)&y=$([double]$w.middle[1])&bearing=0&pitch=65"
    $i++
}
}

# The same held eye pictured in one layer and then, after a forced crossing, in the next; a second picture before
# gives how much a picture differs from itself.
$script:worst = 0.0
$script:worstAlone = 0.0
function Test-Still($name, $place, $dir) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Get-Dev "/shot?name=$name-before&frames=120" | Out-Null
    Get-Dev "/shot?name=$name-before-again&frames=60" | Out-Null
    $crossing = Get-Dev "/cross?dir=$dir"
    Get-Dev "/shot?name=$name-after&frames=60" | Out-Null
    $same = Get-Dev "/diff?a=$name-before&b=$name-before-again" | ConvertFrom-Json
    $after = Get-Dev "/diff?a=$name-before&b=$name-after" | ConvertFrom-Json
    Out-Result ("still {0}: before again {1} ({2}), after crossing {3} ({4}); {5}" -f $name, $same.meanDifference, $same.pixelsDiffering, $after.meanDifference, $after.pixelsDiffering, $crossing)
    if ([double]$after.meanDifference -gt $script:worst) { $script:worst = [double]$after.meanDifference; $script:worstAlone = [double]$same.meanDifference }
    if ([double]$after.meanDifference -gt [double]$same.meanDifference + 0.5) { Out-Result "  FAILED: the crossing changed the picture" }
}

if ($Parts -contains 'still') {
Out-Result '--- crossings standing still'
Get-Dev '/auto?on=0' | Out-Null
Get-Dev '/freeze?on=1' | Out-Null
$i = 0
foreach ($r in $ramps) {
    $k = [int]$r[0]; $s = Step $r 4; $c = Num (Cross-Of $k); $b = Bearing $r[5] $r[6]
    Test-Still "ml-still-ramp$i-down" "floor=$k&x=$(Num $s[0])&y=$(Num $s[1])&feet=$c&bearing=$b&pitch=-12" 'down'
    Test-Still "ml-still-ramp$i-up" "floor=$($k + 1)&x=$(Num $s[0])&y=$(Num $s[1])&feet=$c&bearing=$(($b + 180) % 360)&pitch=6" 'up'
    $i++
}
$i = 0
foreach ($g in $galleries) {
    $w = Gallery-Way $g; $k = [int]$g.layer
    Test-Still "ml-still-gallery$i" "floor=$k&x=$(Num $w[0])&y=$(Num $w[1])&feet=$(Num (Walk-Of $k))&bearing=$(Bearing $w[4] $w[5])&pitch=-20" 'down'
    $i++
}
$i = 0
foreach ($w in $wells) {
    $k = [int]$w.layers[0]
    Test-Still "ml-still-well$i" "floor=$k&x=$(Num ([double]$w.middle[0] + 0.5))&y=$(Num ([double]$w.middle[1] + 0.5))&feet=$(Num (Walk-Of $k))&bearing=45&pitch=-50" 'down'
    $i++
}
Get-Dev '/freeze?on=0' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Out-Result "still crossings, the most a picture changed: $(Num $script:worst) (the same picture again: $(Num $script:worstAlone))"
}

# Walks and falls at 60 frames a second.
function Out-Walk($what, $json, $want = -1) {
    Out-Result "$what`: $json"
    $w = $json | ConvertFrom-Json
    foreach ($c in $w.crossings) {
        if ($c.crossing) { Out-Result ("  crossed {0}: across {1} ({2}), before {3} ({4})" -f $c.crossing.Split(':')[0], $c.acrossCrossing.meanDifference, $c.acrossCrossing.pixelsDiffering, $c.beforeCrossing.meanDifference, $c.beforeCrossing.pixelsDiffering) }
        else { Out-Result ("  passed {0}: across {1} ({2}), before {3} ({4})" -f $c.passedHeight, $c.acrossIt.meanDifference, $c.acrossIt.pixelsDiffering, $c.beforeIt.meanDifference, $c.beforeIt.pixelsDiffering) }
    }
    # Come to rest first: read on the walk's last frame, the player was once still settling off a stair's top step.
    Get-Dev '/shot?name=ml-settle&frames=20' | Out-Null
    $status = Get-Dev '/status'
    Out-Result "  then: $status"
    if ($want -ge 0) {
        $got = [int]$w.crossed
        if ($got -ne $want) { Out-Result "  FAILED: $got crossings, not $want" }
        else { Out-Result "  ok: $got crossings" }
    }
    return $status | ConvertFrom-Json
}
function Walk($name, $place, $how, $want = -1) {
    Get-Dev "/place?$place" | Out-Null
    Get-Dev '/shot?name=ml-settle&frames=30' | Out-Null
    return Out-Walk "walk $name" (Get-Dev "/walk?$how&speed=0.05&name=$name") $want
}

if ($Parts -contains 'walks') {
Out-Result '--- walks'
$i = 0
foreach ($r in $ramps) {
    $k = [int]$r[0]; $b = Bearing $r[5] $r[6]
    $st = Walk "ml-ramp$i-down" "floor=$k&x=$($r[1])&y=$($r[2])&bearing=$b&pitch=0" "route=$($r[3]),$($r[4])&seconds=20" 1
    Check "down ramp $i ends on layer $(Name ($k + 1)) ($($st.floor), feet $($st.feet))" ($st.floor -eq (Name ($k + 1)) -and [Math]::Abs([double]$st.feet - (Walk-Of ($k + 1))) -lt 0.1)
    $st = Walk "ml-ramp$i-up" "floor=$($k + 1)&x=$($r[3])&y=$($r[4])&bearing=$(($b + 180) % 360)&pitch=0" "route=$($r[1]),$($r[2])&seconds=20" 1
    Check "up ramp $i ends on layer $(Name $k) ($($st.floor), feet $($st.feet))" ($st.floor -eq (Name $k) -and [Math]::Abs([double]$st.feet - (Walk-Of $k)) -lt 0.1)
    $i++
}
$i = 0
foreach ($g in $galleries) {
    $w = Gallery-Way $g; $k = [int]$g.layer; $f = [int]$g.floor
    $st = Walk "ml-gallery$i-down" "floor=$k&x=$($w[0])&y=$($w[1])&bearing=$(Bearing $w[4] $w[5])&pitch=0" "route=$($w[0]),$($w[1]);$($w[0]),$($w[1]);$($w[2]),$($w[3])&seconds=20" ($f - $k)
    Check "down gallery $i's stair to the floor of the room ($($st.floor), feet $($st.feet))" ($st.floor -eq (Name $f) -and [Math]::Abs([double]$st.feet - (Walk-Of $f)) -lt 0.1)
    $st = Walk "ml-gallery$i-up" "floor=$f&x=$($w[2])&y=$($w[3])&bearing=$(Bearing (-$w[4]) (-$w[5]))&pitch=0" "route=$($w[0]),$($w[1])&seconds=20" ($f - $k)
    Check "up gallery $i's stair to the gallery ($($st.floor), feet $($st.feet))" ($st.floor -eq (Name $k) -and [Math]::Abs([double]$st.feet - (Walk-Of $k)) -lt 0.1)
    $i++
}
if (@($ramps).Count -gt 0) {
    $r = $ramps[0]; $k = [int]$r[0]
    Get-Dev '/auto?on=0' | Out-Null
    Walk 'ml-control-down-ramp0' "floor=$k&x=$($r[1])&y=$($r[2])&bearing=$(Bearing $r[5] $r[6])&pitch=0" "route=$($r[3]),$($r[4])&marks=$(Num (Cross-Of $k))&seconds=20" | Out-Null
    Get-Dev '/auto?on=1' | Out-Null
}
}

if ($Parts -contains 'falls') {
Out-Result '--- falls'
$i = 0
foreach ($w in $wells) {
    $top = [int]$w.layers[0]; $bottom = [int]$w.layers[-1]
    $st = Walk "ml-fall-well$i" "floor=$top&x=$(Num ([double]$w.middle[0] + 0.5))&y=$(Num ([double]$w.middle[1] + 0.5))&feet=$(Num (Walk-Of $top))&bearing=0&pitch=-60&hold=1" "dx=0&dy=0&speed=0&crossings=$($bottom - $top)&seconds=30" ($bottom - $top)
    Check "the fall down well $i lands on its bottom room's floor ($($st.floor), feet $($st.feet))" ($st.floor -eq (Name $bottom) -and [Math]::Abs([double]$st.feet - (Walk-Of $bottom)) -lt 0.1)
    $i++
}
$i = 0
foreach ($h in $holes) {
    $k = [int]$h[0]
    $st = Walk "ml-fall-hole$i" "floor=$k&x=$(Num ([double]$h[1]))&y=$(Num ([double]$h[2]))&feet=$(Num (Walk-Of $k))&bearing=0&pitch=-40&hold=1" "dx=0&dy=0&speed=0&crossings=1&seconds=10" 1
    Check "the fall down hole $i lands on layer $(Name ($k + 1)) ($($st.floor), feet $($st.feet))" ($st.floor -eq (Name ($k + 1)) -and [Math]::Abs([double]$st.feet - (Walk-Of ($k + 1))) -lt 0.1)
    $i++
}
if (@($wells).Count -gt 0) {
    $w = $wells[0]; $top = [int]$w.layers[0]
    Get-Dev '/auto?on=0' | Out-Null
    Walk 'ml-control-fall-well0' "floor=$top&x=$(Num ([double]$w.middle[0] + 0.5))&y=$(Num ([double]$w.middle[1] + 0.5))&feet=$(Num (Walk-Of $top))&bearing=0&pitch=-60&hold=1" "dx=0&dy=0&speed=0&marks=$(Num (Cross-Of $top))&seconds=10" | Out-Null
    Get-Dev '/auto?on=1' | Out-Null
}
}

if ($Parts -contains 'map' -and @($p.ramps).Count -gt 0) {
Out-Result '--- the map'
# Down the first ramp of the top layer, then the map: its page is the layer below, the ramp's foot marked up there and its
# head down on the layer above, and the ramp's squares, one space cut into both layers, seen on both.
$r = @($p.ramps | Where-Object { [int]$_[0] -eq 0 })[0]
if (-not $r) { $r = $p.ramps[0] }
$k = [int]$r[0]
$st = Walk 'ml-map-walk' "floor=$k&x=$($r[1])&y=$($r[2])&bearing=$(Bearing $r[5] $r[6])&pitch=0" "route=$($r[3]),$($r[4])&seconds=20" 1
Get-Dev '/floorsmap?ui=1&open=1' | Out-Null
Get-Dev '/shot?name=ml-settle&frames=10' | Out-Null   # the game's page is swapped for ours on the next frame
$m = Get-Dev '/floorsmap' | ConvertFrom-Json
Out-Result "picture ml-map-below: $(Get-Dev '/shot?name=ml-map-below&frames=30')"
Check "the map opens on the player's layer ($($m.page), the player on $($m.own)) with a page a layer ($(@($m.marks).Count) of $n)" ([int]$m.page -eq $k + 1 -and [int]$m.own -eq $k + 1 -and @($m.marks).Count -eq $n)
Check "squares of a space two layers share are seen on both ($($m.seenShared) shared; seen $($m.seen[$k]) on $(Name $k), $($m.seen[$k + 1]) on $(Name ($k + 1)))" ([int]$m.seenShared -gt 0)
function Near-Mark($marks, $what, $x, $y, $to) { @(([string]$marks) -split '; ' | Where-Object { $_ -match "^$what ([\d.]+),([\d.]+) to $to$" -and [Math]::Abs([double]$Matches[1] - $x) -le 2 -and [Math]::Abs([double]$Matches[2] - $y) -le 2 }).Count -gt 0 }
# Pages are numbered from 1: layer k is page k + 1.
Check "the ramp's foot is marked up on $(Name ($k + 1)), to layer $($k + 1) ($($m.marks[$k + 1]))" (Near-Mark $m.marks[$k + 1] 'Stairs up' ([double]$r[3]) ([double]$r[4]) ($k + 1))
Check "its head is marked down on $(Name $k), to layer $($k + 2) ($($m.marks[$k]))" (Near-Mark $m.marks[$k] 'Stairs down' ([double]$r[1]) ([double]$r[2]) ($k + 2))
# The ramp is 8 steps two squares wide, one space in both layers' parts: walked, it is walked on both. On the upper
# layer much is seen and not walked; at the ramp's foot, closed in, all that is seen may have been walked.
Check "the squares walked are told from those seen (walked $($m.walked[$k]) of $($m.seen[$k]) on $(Name $k), $($m.walked[$k + 1]) of $($m.seen[$k + 1]) on $(Name ($k + 1)))" ([int]$m.walked[$k] -ge 12 -and [int]$m.walked[$k + 1] -ge 12 -and [int]$m.walked[$k] -lt [int]$m.seen[$k] -and [int]$m.walked[$k + 1] -le [int]$m.seen[$k + 1])
Get-Dev '/floorsmap?key=19' | Out-Null   # up a page
$m2 = Get-Dev '/floorsmap' | ConvertFrom-Json
Out-Result "picture ml-map-above: $(Get-Dev '/shot?name=ml-map-above&frames=30')"
Check "the arrow keys turn to the layer above ($($m2.page))" ([int]$m2.page -eq $k)
Check "the corner map is the player's layer ($($m2.corner), in use $($m2.cornerUsed))" ([int]$m2.corner -eq $k + 1 -and $m2.cornerUsed)
Get-Dev '/floorsmap?shut=1&ui=0' | Out-Null
}

if ($Parts -contains 'doors') {
Out-Result '--- doors'
$doors = @((Get-Dev '/doors?shut=1' | ConvertFrom-Json).doors)
$bad = @($doors | Where-Object { -not $_.set } | ForEach-Object { "$(Name $_.floor) $($_.x),$($_.y)" })
Out-Result "$($doors.Count) doors, by layer: $(($doors | Group-Object floor | Sort-Object { [int]$_.Name } | ForEach-Object { "$(Name ([int]$_.Name)) $($_.Count)" }) -join ', ')"
if ($doors.Count -eq 0) { Out-Result '  no doors in this maze (none are hung in caves)' }
else {
    Check "every door stands in a wall, open before and behind ($($bad -join '; '))" ($bad.Count -eq 0)
    $i = 0; $stopped = 0; $through = 0; $came = 0; $tried = 0; $where = @()
    foreach ($d in @(Spread $doors | Select-Object -First 3)) {
        $dx = 0; $dy = 0
        if ($d.through -eq 'x') { $dx = 1 } else { $dy = 1 }
        $fx = [double]$d.x - 1.5 * $dx; $fy = [double]$d.y - 1.5 * $dy; $tx = [double]$d.x + 1.5 * $dx; $ty = [double]$d.y + 1.5 * $dy
        $b = Bearing $dx $dy
        Get-Dev '/doors?shut=1' | Out-Null
        Start-Sleep 2
        Get-Dev "/place?floor=$($d.floor)&x=$fx&y=$fy&bearing=$b&pitch=0&hold=1" | Out-Null
        Out-Result "picture ml-door$i-shut: $(Get-Dev "/shot?name=ml-door$i-shut&frames=60")"
        # Walked at while shut, it stops the player; open, it lets them through.
        foreach ($open in $false, $true) {
            if ($open) {
                Get-Dev '/doors' | Out-Null
                Start-Sleep 2
                Get-Dev "/place?floor=$($d.floor)&x=$fx&y=$fy&bearing=$b&pitch=0&hold=1" | Out-Null
                Out-Result "picture ml-door$i-open: $(Get-Dev "/shot?name=ml-door$i-open&frames=60")"
            }
            Get-Dev "/place?floor=$($d.floor)&x=$fx&y=$fy&bearing=$b&pitch=0" | Out-Null
            Get-Dev "/walk?route=$tx,$ty&speed=0.05&seconds=4&name=ml-door-walk" | Out-Null
            $s = Get-Dev '/status' | ConvertFrom-Json
            $past = (([double]$s.local[0] - [double]$d.x) * $dx + ([double]$s.local[1] - [double]$d.y) * $dy) -gt 0.5
            if ($open -and $past) { $through++ } elseif (-not $open -and -not $past) { $stopped++ } else { $where += "$(Name $d.floor) $($d.x),$($d.y) $(if ($open) { 'open' } else { 'shut' })" }
        }
        $i++
    }
    # A walking monster on the far side of a shut door, the player before it: it opens the door and comes through.
    Get-Dev '/monsters?on=1' | Out-Null
    Get-Dev '/exp?tag=door-walker&name=SKELETON' | Out-Null
    $walker = (Get-Dev '/thing?id=door-walker' | ConvertFrom-Json).thing
    if (-not $walker) { Out-Result '  no skeleton in this maze to send through the doors' }
    else {
        foreach ($d in @(Spread $doors | Select-Object -First 3)) {
            $dx = 0; $dy = 0
            if ($d.through -eq 'x') { $dx = 1 } else { $dy = 1 }
            Get-Dev '/doors?shut=1' | Out-Null
            Start-Sleep 1
            Get-Dev "/place?floor=$($d.floor)&x=$([double]$d.x - 2 * $dx)&y=$([double]$d.y - 2 * $dy)&bearing=$(Bearing $dx $dy)&pitch=0&hold=1" | Out-Null
            Start-Sleep 2   # the player's trail, which the game's monsters follow out of sight (a shut door hides them), is laid now and then
            Get-Dev "/thing?id=door-walker&floor=$(Name $d.floor)&x=$([double]$d.x + 1.5 * $dx)&y=$([double]$d.y + 1.5 * $dy)&xa=0&ya=0&za=0&hostile=1&alert=1&freeze=0" | Out-Null
            $tried++
            for ($s = 0; $s -lt 15; $s++) {
                Start-Sleep 1
                $q = (Get-Dev '/thing?id=door-walker' | ConvertFrom-Json).thing
                if (-not $q) { break }
                if ((([double]$q.local[0] - [double]$d.x) * $dx + ([double]$q.local[1] - [double]$d.y) * $dy) -lt -0.3 -and $q.floor -eq (Name $d.floor)) { $came++; break }
            }
        }
        Check "a monster comes through a shut door to the player ($came of $tried)" ($came -ge $tried - 1)
    }
    Get-Dev '/monsters?on=0' | Out-Null
    Check "a shut door stops the player ($stopped of $i), an open one does not ($through of $i; $($where -join '; '))" ($stopped -eq $i -and $through -eq $i)
}
}

if ($Parts -contains 'chase') {
Out-Result '--- chasers'
# The orb carried (its boss gone first), no chasers but those put; each put some steps from the way it takes towards the
# player (Ways.OfLayers: over the plan, ramps and stairs walked, never a fall) and at most so many cells of the plan's
# walk from the player (3 squares each; a chaser walks about 1.5 squares a second), the player held at a ramp's end.
Get-Dev '/boss?do=kill' | Out-Null
Start-Sleep 1
$t = Get-Dev '/takeorb' | ConvertFrom-Json
Check "the orb is picked up" ($t.holdingOrb -eq $true)
Get-Dev '/chase?on=0&clear=1' | Out-Null
Get-Dev '/monsters?on=1' | Out-Null
# The escape's beams kill monsters near the player for them, and a level up's window holds the game still: shut it.
function Clear-Screens { for ($i = 0; $i -lt 3; $i++) { if (-not (Get-Dev '/overlays?clear=1').cleared) { break }; Start-Sleep -Milliseconds 300 } }
function Chase($what, $place, $from, $put, $to, $want, $seconds, $near) {
    Clear-Screens
    Get-Dev '/chase?clear=1' | Out-Null
    Get-Dev '/doors?shut=1' | Out-Null   # every door on its way is one it has to open
    Get-Dev "/place?$place&pitch=-15&hold=1" | Out-Null
    Start-Sleep 1
    $q = Get-Dev "/chase?put=$put&from=$from&to=$to&near=$near" | ConvertFrom-Json
    if (-not $q.put) { Out-Result "  $what`: no ground for a chaser"; return $null }
    $id = $q.put.id
    $clock = [Diagnostics.Stopwatch]::StartNew()
    $c = $null
    while ($clock.Elapsed.TotalSeconds -lt $seconds) {
        Start-Sleep 1
        Clear-Screens
        $c = @((Get-Dev '/escape' | ConvertFrom-Json).chasers | Where-Object { $_.id -eq $id }) | Select-Object -First 1
        if ($c -and $c.floor -eq $want -and [double]$c.fromPlayer -lt 7) { break }   # a mage stops to cast from some way off
    }
    $ok = $c -and $c.floor -eq $want -and [double]$c.fromPlayer -lt 7
    Out-Result "  $what`: $($q.put.name) put on $put, $($q.put.walkToWay) steps from its way, $($q.put.stepsToPlayer) cells to walk to the player: $(if ($ok) { 'reached the player' } else { 'NOT there' }) in $([Math]::Round($clock.Elapsed.TotalSeconds)) s$(if ($c) { ", on $($c.floor), $($c.fromPlayer) away" } else { ', gone' })"
    return [bool]$ok
}
$chaseAt = @($ramps | Select-Object -Skip $ChaseSkip -First $ChaseRamps)
$ups = 0; $downs = 0; $twos = 0; $twoTries = 0
foreach ($r in $chaseAt) {
    $k = [int]$r[0]; $b = Bearing $r[5] $r[6]
    if (Chase "up ramp to $(Name $k)" "floor=$k&x=$($r[1])&y=$($r[2])&bearing=$b" 2 (Name ($k + 1)) 30 (Name $k) 60 12) { $ups++ }
    if (Chase "down ramp to $(Name ($k + 1))" "floor=$($k + 1)&x=$($r[3])&y=$($r[4])&bearing=$(($b + 180) % 360)" 2 (Name $k) 30 (Name ($k + 1)) 60 12) { $downs++ }
    if ($k + 2 -lt $n) {
        $got = Chase "two layers up to $(Name $k)" "floor=$k&x=$($r[1])&y=$($r[2])&bearing=$b" 2 (Name ($k + 2)) 60 (Name $k) 120 24
        if ($null -ne $got) { $twoTries++; if ($got) { $twos++ } }
    }
}
# Through doors: the player a layer up, at the head of the ramp nearest a door; a chaser put against it on the side further
# from its way, the door shut. (Another monster resting right behind a door still holds a chaser: Escape.standsIn.)
$through = 0; $sent = 0; $held = @()
foreach ($d in @((Get-Dev '/doors?shut=1' | ConvertFrom-Json).doors)) {
    if ($sent -ge $ChaseRamps) { break }
    $k = [int]$d.floor
    $r = @($p.ramps | Where-Object { [int]$_[0] -eq $k - 1 } | Sort-Object { [Math]::Abs([double]$_[3] - $d.x) + [Math]::Abs([double]$_[4] - $d.y) })[0]
    if (-not $r) { continue }
    $dx = 0; $dy = 0
    if ($d.through -eq 'x') { $dx = 1 } else { $dy = 1 }
    Clear-Screens
    Get-Dev "/place?floor=$($k - 1)&x=$($r[1])&y=$($r[2])&bearing=0&pitch=0&hold=1" | Out-Null
    Start-Sleep -Milliseconds 300
    $near = (Get-Dev "/chase?wayat=$(Name $k),$([double]$d.x - $dx),$([double]$d.y - $dy)" | ConvertFrom-Json).wayat
    $far = (Get-Dev "/chase?wayat=$(Name $k),$([double]$d.x + $dx),$([double]$d.y + $dy)" | ConvertFrom-Json).wayat
    if ($near.way -ne $far.way -or $near.steps -eq $far.steps) { continue }
    $side = 1; if ($near.steps -gt $far.steps) { $side = -1 }
    Get-Dev '/chase?clear=1' | Out-Null
    Get-Dev '/doors?shut=1' | Out-Null
    Start-Sleep 1
    $q = Get-Dev "/chase?put=$(Name $k)&from=2&to=60&near=60" | ConvertFrom-Json
    if (-not $q.put) { continue }
    Get-Dev "/thing?id=$($q.put.id)&floor=$(Name $k)&x=$([double]$d.x + 1.5 * $side * $dx)&y=$([double]$d.y + 1.5 * $side * $dy)&xa=0&ya=0&za=0&alert=1" | Out-Null
    $sent++
    $got = $false
    for ($s = 0; $s -lt 10 -and -not $got; $s++) {
        Start-Sleep -Milliseconds 700
        Clear-Screens
        $t = (Get-Dev "/thing?id=$($q.put.id)" | ConvertFrom-Json).thing
        if (-not $t) { break }
        $got = $t.floor -ne (Name $k) -or ((([double]$t.local[0] - $d.x) * $dx + ([double]$t.local[1] - $d.y) * $dy) * $side) -lt -0.4
    }
    if ($got) { $through++ } else { $held += "$($q.put.name) at $(Name $k) $($d.x),$($d.y)" }
}
if ($sent) { Check "chasers open the shut doors on their way ($through of $sent; $($held -join '; '))" ($through -ge $sent - 1) }
Check "chasers a layer below climb to the player ($ups of $($chaseAt.Count))" ($ups -ge $chaseAt.Count - 1)
Check "chasers a layer above come down to the player ($downs of $($chaseAt.Count))" ($downs -ge $chaseAt.Count - 1)
Check "chasers two layers below climb to the player ($twos of $twoTries)" ($twos -ge $twoTries - 1)
# The escape's own: the undead come round the player, on ground a chaser may stand on, not in sight nor too near.
Get-Dev "/place?floor=0&x=$($p.start[0])&y=$($p.start[1])&bearing=0&pitch=0&hold=1" | Out-Null
Get-Dev '/chase?clear=1' | Out-Null
$e0 = Get-Dev '/escape' | ConvertFrom-Json   # those put above are counted too
Get-Dev '/chase?on=1' | Out-Null
$clock = [Diagnostics.Stopwatch]::StartNew()
do { Start-Sleep 2; Clear-Screens; $e = Get-Dev '/escape' | ConvertFrom-Json } while ($e.chase.spawned - $e0.chase.spawned -lt 3 -and $clock.Elapsed.TotalSeconds -lt 90)
$came = $e.chase.spawned - $e0.chase.spawned
Check "the undead come, on good ground and not too near ($came in $([Math]::Round($clock.Elapsed.TotalSeconds)) s, on: $(@($e.chasers | ForEach-Object { $_.floor }) -join ' '); $($e.spawnsOnBadGroundAt -join '; '))" ($came -ge 3 -and $e.spawnsOnBadGround -eq $e0.spawnsOnBadGround -and $e.spawnsTooNear -eq $e0.spawnsTooNear)
Get-Dev '/chase?clear=1&on=0' | Out-Null
Get-Dev '/monsters?on=0' | Out-Null
}

if ($Parts -contains 'fps') {
# --- frame rate with no cap, with the other layers drawn and not.
Get-Dev '/limit?fps=0' | Out-Null
$where = @(, @('at the start', "floor=0&x=$($p.start[0])&y=$($p.start[1])&bearing=0&pitch=0"))
if (@($wells).Count -gt 0) { $w = $wells[0]; $where += , @('down a well', "floor=$($w.layers[0])&x=$([double]$w.middle[0] - 3)&y=$($w.middle[1])&bearing=0&pitch=-55") }
if (@($galleries).Count -gt 0) { $g = $galleries[0]; $gw = Gallery-Way $g; $where += , @('over a gallery''s room', "floor=$($g.layer)&x=$($gw[0])&y=$($gw[1])&bearing=$(Bearing $gw[4] $gw[5])&pitch=-20") }
$mid = [int][Math]::Floor($n / 2)
$rm = @($p.ramps | Where-Object { [int]$_[0] -ge $mid } | Select-Object -First 1)
if ($rm.Count) { $r = $rm[0]; $where += , @('down a ramp in the middle', "floor=$($r[0])&x=$($r[1])&y=$($r[2])&bearing=$(Bearing $r[5] $r[6])&pitch=-10") }
foreach ($wh in $where) {
    Get-Dev "/place?$($wh[1])&hold=1" | Out-Null
    foreach ($round in 1, 2) {
        Get-Dev '/other?on=0' | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate, $($wh[0]), round $round, own layer only: $(Get-Dev '/fps?seconds=5')"
        Get-Dev '/other?on=1&reach=9999' | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate, $($wh[0]), round $round, every layer: $(Get-Dev '/fps?seconds=5')"
    }
}
Get-Dev '/limit?fps=60' | Out-Null
}

# The game's output: any exception is a failure.
foreach ($name in @('game.log', 'game-errors.log')) {
    $file = Join-Path $PSScriptRoot "..\test\$name"
    $bad = if (Test-Path $file) { @(Select-String -Path $file -Pattern 'Exception') } else { @() }
    Check "test\$name`: $($bad.Count) lines with an exception$(if ($bad.Count) { ': ' + $bad[0].Line })" ($bad.Count -eq 0)
}
$failed = @(Select-String -Path $results -Pattern 'FAILED').Count
Out-Result "done in $([int]((Get-Date) - $started).TotalSeconds) s; $failed failed"
Write-Host "Figures written to $((Resolve-Path $results).Path)"
exit $(if ($failed) { 1 } else { 0 })
