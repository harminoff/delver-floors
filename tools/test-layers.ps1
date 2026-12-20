# Runs the proofs of the layers test (CROSSOVER.md, Layers.java) against a test game started with
# .\tools\run-test.ps1 -Level layers [-Floors N]: pictures to test\shots (named l-...), the figures to the screen and to
# test\shots\layers-results.txt. Layer n is part n (A on top), PITCH lower than the one above; places are local, the
# same in every part. A body crosses between any two neighbouring layers anywhere, by its height.
#
# The proofs: pictures of the well, the bridges, the galleries and the ramps; crossings standing still on every ramp
# (up and down) and in the well (the same eye in two layers); the whole way down from the top layer to the bottom and
# back up (a crossing for every ramp); falls into the well from the top (one crossing for every layer passed) and off
# a bridge onto the one below (one); the same walks and falls with crossing off; every layer but the player's left
# out; the frame rate looking down and up the well, with the other layers drawn and not.
#
#   .\tools\test-layers.ps1
#   .\tools\test-layers.ps1 -Parts falls,fps
#
# Parts: pictures, still, way, falls, alone, fps (all when left out).
param(
    [int]$Port = 47830,
    [string[]]$Parts = @('pictures', 'still', 'way', 'falls', 'alone', 'fps')
)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$shots = Join-Path $PSScriptRoot '..\test\shots'
$results = Join-Path $shots 'layers-results.txt'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content }
function Out-Result($line) {
    Write-Host $line
    for ($i = 0; $i -lt 20; $i++) { try { Add-Content -Path $results -Value $line -ErrorAction Stop; return } catch { Start-Sleep -Milliseconds 200 } }
}
function Num($v) { ([double]$v).ToString('0.###', $inv) }
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content -Path $results -Value "Delver Floors layers proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

$plan = Get-Dev '/layers' | ConvertFrom-Json
if ($plan.error) { throw 'not the layers test: start it with .\tools\run-test.ps1 -Level layers' }
$layout = Get-Dev '/layout' | ConvertFrom-Json
$n = [int]$plan.layers
$pitch = [double]$plan.pitch
function Name($k) { if ($k -lt 26) { [string][char](65 + $k) } else { [string]$k } }   # as Layout.name
function Walk-Of($k) { -0.5 - $pitch * $k }
function Cross-Of($k) { [double]$layout.cross[$k] }   # between layer k and k + 1
function Lane($k) { if ($k % 2 -eq 0) { 35 } else { 15 } }   # the middle of the lane of the ramp down from layer k
function Side($k) { if ($k % 2 -eq 0) { 31 } else { 19 } }   # the middle of the gallery's side by that lane
Out-Result "the layers: $n layers, $pitch apart, a passage $($plan.passage) high; crossings at $(@($layout.cross | ForEach-Object { Num $_ }) -join ', ')"
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/god?on=1' | Out-Null

# The game fades in from black when it starts: wait for its fade to end, then for two still pictures to be the same.
Get-Dev '/place?floor=0&x=19&y=17&bearing=0&pitch=0&hold=1' | Out-Null
for ($i = 0; $i -lt 60 -and (Get-Dev '/layout' | ConvertFrom-Json).fade -gt 0; $i++) { Start-Sleep -Milliseconds 500 }
for ($i = 0; $i -lt 30; $i++) {
    Get-Dev '/shot?name=l-fade-a&frames=60' | Out-Null
    Get-Dev '/shot?name=l-fade-b&frames=60' | Out-Null
    $d = Get-Dev '/diff?a=l-fade-a&b=l-fade-b' | ConvertFrom-Json
    if ([double]$d.meanDifference -lt 0.01) { break }
}
Out-Result "faded in: two still pictures a second apart differ by $($d.meanDifference)"

function Picture($name, $place) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Out-Result "picture $name`: $(Get-Dev "/shot?name=$name&frames=60")"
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

# Walks and falls at 60 frames a second, as in test-weave.ps1.
function Out-Walk($what, $json, $want = -1) {
    Out-Result "$what`: $json"
    $w = $json | ConvertFrom-Json
    foreach ($c in $w.crossings) {
        if ($c.crossing) { Out-Result ("  crossed {0}: across {1} ({2}), before {3} ({4})" -f $c.crossing.Split(':')[0], $c.acrossCrossing.meanDifference, $c.acrossCrossing.pixelsDiffering, $c.beforeCrossing.meanDifference, $c.beforeCrossing.pixelsDiffering) }
        else { Out-Result ("  passed {0}: across {1} ({2}), before {3} ({4})" -f $c.passedHeight, $c.acrossIt.meanDifference, $c.acrossIt.pixelsDiffering, $c.beforeIt.meanDifference, $c.beforeIt.pixelsDiffering) }
    }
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
    Get-Dev '/shot?name=l-settle&frames=30' | Out-Null
    return Out-Walk "walk $name" (Get-Dev "/walk?$how&speed=0.05&name=$name") $want
}
function Check($what, $ok) { if ($ok) { Out-Result "  ok: $what" } else { Out-Result "  FAILED: $what" } }

$mid = [int][Math]::Floor(($n - 1) / 2); $last = $n - 1
if ($Parts -contains 'pictures') {
# --- pictures
Out-Result '--- pictures'
Picture 'l-top-along-bridge' 'floor=0&x=19&y=17&bearing=0&pitch=-8'
Picture 'l-top-down-the-well' 'floor=0&x=20.3&y=13&bearing=45&pitch=-60'
Picture "l-bottom-up-the-well" "floor=$last&x=21&y=13&bearing=45&pitch=70"
Picture "l-mid-across-the-well" "floor=$mid&x=19&y=22.5&bearing=315&pitch=10"
Picture "l-mid-galleries-stacked" "floor=$mid&x=18.6&y=22.5&bearing=0&pitch=0"
if ($n -ge 2) { Picture 'l-bridge-over-the-bridge-below' 'floor=1&x=24.5&y=11.5&bearing=90&pitch=-20' }
for ($k = 0; $k -lt [Math]::Min(2, $n - 1); $k++) {
    $l = Lane $k
    Picture "l-ramp$k-head" "floor=$k&x=$l&y=10.6&bearing=90&pitch=-20"
    Picture "l-ramp$k-foot-up" "floor=$($k + 1)&x=$l&y=19.4&bearing=270&pitch=15"
}
}

if ($Parts -contains 'still') {
# --- crossings standing still: on every ramp, both ways; in the well, the same eye in two layers.
Out-Result '--- crossings standing still'
Get-Dev '/auto?on=0' | Out-Null
for ($k = 0; $k -lt $n - 1; $k++) {
    $l = Lane $k; $c = Num (Cross-Of $k)
    Test-Still "l-still-ramp$k-down" "floor=$k&x=$l&y=15.5&feet=$c&bearing=90&pitch=-12" 'down'
    Test-Still "l-still-ramp$k-up" "floor=$($k + 1)&x=$l&y=15.5&feet=$c&bearing=270&pitch=6" 'up'
}
foreach ($k in @(0, $mid, ($n - 2)) | Where-Object { $_ -ge 0 -and $_ -lt $n - 1 } | Select-Object -Unique) {
    $g = Num (Walk-Of $k)
    Test-Still "l-still-well$k-down" "floor=$k&x=20.3&y=13&feet=$g&bearing=45&pitch=-50" 'down'
    Test-Still "l-still-well$k-across" "floor=$k&x=19&y=22.5&feet=$g&bearing=315&pitch=5" 'down'
    $g1 = Num (Walk-Of ($k + 1))
    Test-Still "l-still-well$($k + 1)-up" "floor=$($k + 1)&x=21&y=13&feet=$g1&bearing=45&pitch=60" 'up'
}
Get-Dev '/auto?on=1' | Out-Null
Out-Result "still crossings, the most a picture changed: $(Num $script:worst) (the same picture again: $(Num $script:worstAlone))"
}

if ($Parts -contains 'way') {
# --- the whole way down, and back up: half round each gallery, down each ramp.
Out-Result '--- the way down and up'
# On each layer: from where it arrived (the start, or the last ramp's foot) along the gallery's side to its north
# side, along that to the side by this layer's ramp, out to the lane, down the ramp and back in at its foot.
$down = @(); $arrived = 19
for ($k = 0; $k -lt $n - 1; $k++) {
    $l = Lane $k; $s = Side $k
    $down += "$arrived,11"; $down += "$s,11"; $down += "$l,11"; $down += "$l,19"; $down += "$s,19"
    $arrived = $s
}
# A walk is one job of the dev server's, which waits 120 s for it: the way is walked in pieces of up to 6 layers (about
# 70 s each at the test's pace), each going on from where the last ended.
function Walk-Way($name, $from, $points, $layers, $rampEnd) {
    $legs = [Math]::Max(1, [Math]::Ceiling($layers / 6))
    $per = [Math]::Ceiling($points.Count / $legs)
    $place = $from; $st = $null
    for ($i = 0; $i -lt $points.Count; $i += $per) {
        $piece = @($points[$i..([Math]::Min($points.Count, $i + $per) - 1)])
        # A crossing for every ramp walked in this piece: every point that is a ramp's far end.
        $want = @($piece | Where-Object { $_ -match $rampEnd }).Count
        $st = Walk "$name-$([int]($i / $per) + 1)" $place "route=$($piece -join ';')&seconds=110" $want
        $place = "floor=$($st.floor)&x=$($st.local[0])&y=$($st.local[1])&feet=$($st.feet)&bearing=0&pitch=0"
    }
    return $st
}
$st = Walk-Way 'l-the-way-down' 'floor=0&x=19&y=17&bearing=270&pitch=0' $down ($n - 1) '^(35|15),19$'
Check "the way down ends on the bottom layer ($($st.floor) at $($st.local -join ','))" ($st.floor -eq (Name $last))
$up = @($down[($down.Count - 2)..0])
$ex = $down[-1].Split(',')
$st = Walk-Way 'l-the-way-up' "floor=$last&x=$($ex[0])&y=$($ex[1])&bearing=0&pitch=0" $up ($n - 1) '^(35|15),11$'
Check "the way up ends on the top layer ($($st.floor) at $($st.local -join ','))" ($st.floor -eq 'A')
}

if ($Parts -contains 'falls') {
# --- falls
Out-Result '--- falls'
if ($n -ge 2) {
    # Straight down a column of the well clear of the bridges, from the top layer's walking height: walking on while
    # falling, a long fall drifts out of the well onto a gallery.
    $st = Walk 'l-fall-down-the-well' "floor=0&x=22.5&y=13.5&feet=$(Num (Walk-Of 0))&bearing=90&pitch=-60&hold=1" "dx=0&dy=0&speed=0&crossings=$($n - 1)&seconds=60" ($n - 1)
    Check "the fall lands on the bottom layer, on the well's floor (feet $($st.feet))" ($st.floor -eq (Name $last) -and [Math]::Abs([double]$st.feet - (Walk-Of $last)) -lt 0.1)
    $st = Walk 'l-fall-onto-the-bridge-below' "floor=0&x=24.5&y=16.4&feet=$(Num (Walk-Of 0))&bearing=270&pitch=-40" 'dx=0&dy=-1&crossings=1&seconds=8' 1
    Check "the fall lands on layer 1's bridge (feet $($st.feet))" ($st.floor -eq 'B' -and [Math]::Abs([double]$st.feet - (Walk-Of 1)) -lt 0.1)
    Get-Dev '/auto?on=0' | Out-Null
    $l = Lane 0
    Walk 'l-control-down-ramp0' "floor=0&x=$l&y=10.6&bearing=90&pitch=0" "route=$l,19&marks=$(Num (Cross-Of 0))&seconds=10" | Out-Null
    Walk 'l-control-off-the-bridge' "floor=0&x=24.5&y=16.4&feet=$(Num (Walk-Of 0))&bearing=270&pitch=-40" "dx=0&dy=-1&marks=$(Num (Cross-Of 0))&seconds=8" | Out-Null
    Get-Dev '/auto?on=1' | Out-Null
}
}

if ($Parts -contains 'alone') {
# --- every other layer left out: the well empties below the top layer.
Get-Dev '/other?on=0' | Out-Null
Picture 'l-top-down-the-well-alone' 'floor=0&x=20.3&y=13&bearing=45&pitch=-60'
Get-Dev '/other?on=1&reach=9999' | Out-Null
}

if ($Parts -contains 'fps') {
# --- frame rate with no cap: down the well from the top and up it from the bottom (every layer in view).
Get-Dev '/limit?fps=0' | Out-Null
foreach ($where in @(@('down the well from the top', 'floor=0&x=20.3&y=13&bearing=45&pitch=-60'), @('up the well from the bottom', "floor=$last&x=21&y=13&bearing=45&pitch=70"), @('across the well, in the middle', "floor=$mid&x=19&y=22.5&bearing=315&pitch=10"))) {
    Get-Dev "/place?$($where[1])&hold=1" | Out-Null
    foreach ($round in 1, 2) {
        Get-Dev '/other?on=0' | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate, $($where[0]), round $round, own layer only: $(Get-Dev '/fps?seconds=5')"
        Get-Dev '/other?on=1&reach=9999' | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate, $($where[0]), round $round, every layer: $(Get-Dev '/fps?seconds=5')"
    }
}
Get-Dev '/limit?fps=60' | Out-Null
}

# The game's output: any exception is a failure.
foreach ($log in @('game.log', 'game-errors.log')) {
    $file = Join-Path $PSScriptRoot "..\test\$log"
    $bad = if (Test-Path $file) { @(Select-String -Path $file -Pattern 'Exception') } else { @() }
    Check "test\$log`: $($bad.Count) lines with an exception$(if ($bad.Count) { ': ' + $bad[0].Line })" ($bad.Count -eq 0)
}
$failed = @(Select-String -Path $results -Pattern 'FAILED').Count
Out-Result "done in $([int]((Get-Date) - $started).TotalSeconds) s; $failed failed"
Write-Host "Figures written to $((Resolve-Path $results).Path)"
