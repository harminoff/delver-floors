# Every proof for monsters and items in the layers test (docs/CROSSOVER.md, Layers.java): seen from other layers (down the
# well, across it, on the bridge below), moved between layers standing still on a ramp, falling down the well and onto
# the bridge below, chasing down and up a ramp and along a gallery under another, sight up the well and not through a
# slab or a deck, and blows through a slab, beside, and across the crossing line on a ramp. It starts its own test game
# (DELVERFLOORS_THINGS: monsters m1 to m4 and items i1 and i2, parked on the top layer's gallery and held still;
# ThingsTest) and stops it. Pictures go to test\shots (named lt-...), the figures to the screen and to
# test\shots\layers-things-results.txt, the game's output to test\shots\layers-things-game.log.
# Layer n is part n: A on top, then B, C... Each is 1.7 below the one above; local places are the same in every layer.
#
#   .\tools\test-layers-things.ps1
#   .\tools\test-layers-things.ps1 -Parts sight,hits
#
# Parts: seen, still, fall, chase, sight, hits (all when left out).
param(
    [int]$Port = 47830,
    [int]$Layers = 6,
    [string[]]$Parts = @('seen', 'still', 'fall', 'chase', 'sight', 'hits')
)
$Parts = @($Parts | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })   # given through -File, a list is one string
foreach ($p in $Parts) { if ($p -notin 'seen', 'still', 'fall', 'chase', 'sight', 'hits') { throw "no such part: $p" } }
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$test = (Resolve-Path (Join-Path $PSScriptRoot '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
$results = Join-Path $shots 'layers-things-results.txt'
$log = Join-Path $test 'game.log'
$errors = Join-Path $test 'game-errors.log'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Get-Json($path) { Get-Dev $path | ConvertFrom-Json }
function Out-Result($line) {
    Write-Host $line
    for ($i = 0; $i -lt 20; $i++) { try { Add-Content -Path $results -Value $line -ErrorAction Stop; return } catch { Start-Sleep -Milliseconds 200 } }
}
function Num($v) { ([double]$v).ToString('0.###', $inv) }
function Get-Thing($id) { (Get-Json '/things').things | Where-Object { $_.id -eq $id } }
function Get-At($id) { $t = Get-Thing $id; "$($t.floor) ($($t.local -join ', ')), feet $($t.feet)" }
function Wait-Frames($n) { Get-Dev "/shot?frames=$n&name=lt-wait" | Out-Null }
function Test-That($ok, $what) {
    if ($ok) { Out-Result "  ok: $what" } else { $script:failed++; Out-Result "  FAILED: $what" }
}
function L($k) { [string][char](65 + $k) }
function Feet($k) { Num (-0.5 - 1.7 * $k) }
$failed = 0
$last = $Layers - 1
Set-Content -Path $results -Value "Delver Floors layers things proofs, $Layers layers, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

$env:DELVERFLOORS_THINGS = '1'
try { & (Join-Path $PSScriptRoot 'run-test.ps1') -Port $Port -Level layers -Floors $Layers | Out-Null } finally { Remove-Item Env:DELVERFLOORS_THINGS }
$deadline = (Get-Date).AddSeconds(180)
while ((Get-Date) -lt $deadline -and -not ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up' -Quiet))) { Start-Sleep -Seconds 1 }
if (-not (Select-String -Path $log -Pattern 'the tower is up' -Quiet)) { throw 'the layers did not come up' }
Start-Sleep -Seconds 10   # the game fades in from black
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/turns?on=1' | Out-Null
Get-Dev '/seen?on=1' | Out-Null
Get-Dev '/hold' | Out-Null
Wait-Frames 360
$cross0 = Num ((Get-Json '/layout').cross[0])
Out-Result "$((Select-String -Path $log -Pattern 'layers test things put in' | Select-Object -Last 1).Line); crossing between A and B at feet $cross0"

# Every thing back on A's gallery, its south side, held still, not alerted; the player unhurt and unharmable.
function Reset-Things {
    Get-Dev '/freeze?on=1&clear=1' | Out-Null
    for ($i = 1; $i -le 4; $i++) { Get-Dev "/thing?id=m$i&floor=A&x=$(20.5 + 1.5 * $i)&y=23&feet=-0.5&alert=0&xa=0&ya=0&za=0" | Out-Null }
    Get-Dev '/thing?id=i1&floor=A&x=28&y=22.6&feet=-0.5&xa=0&ya=0&za=0' | Out-Null
    Get-Dev '/thing?id=i2&floor=A&x=29.5&y=22.6&feet=-0.5&xa=0&ya=0&za=0' | Out-Null
    Get-Dev '/god?on=1&hp=8' | Out-Null
}

# The same held eye with the other layers' things drawn and not: what is gone is drawn from another layer.
function Test-Seen($n, $place, $what) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Get-Dev '/seen?on=1' | Out-Null
    Get-Dev "/shot?name=$n&frames=60" | Out-Null
    $seen = (Get-Json '/things').seenLastFrame
    Get-Dev '/seen?on=0' | Out-Null
    Get-Dev "/shot?name=$n-unseen&frames=60" | Out-Null
    Get-Dev '/seen?on=1' | Out-Null
    $d = Get-Json "/diff?a=$n&b=$n-unseen"
    Out-Result ("seen {0}: drawn {1} thing(s) of another layer ({2} pictures moved); with them left out the picture differs by {3} ({4})" -f $n, $seen.thingsAsked, $seen.picturesMoved, $d.meanDifference, $d.pixelsDiffering)
    Test-That ([int]$seen.thingsAsked -ge 1 -and [double]$d.meanDifference -gt 0.01) $what
}

# The same held eye before and after a thing is moved to the next layer, standing still.
function Test-Still($n, $place, $action, $what) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Get-Dev "/shot?name=$n-before&frames=120" | Out-Null
    Get-Dev "/shot?name=$n-before-again&frames=60" | Out-Null
    $did = Get-Dev $action
    Get-Dev "/shot?name=$n-after&frames=60" | Out-Null
    $same = Get-Json "/diff?a=$n-before&b=$n-before-again"
    $after = Get-Json "/diff?a=$n-before&b=$n-after"
    Out-Result ("still {0}: before again {1} ({2}), after {3} ({4}); {5}" -f $n, $same.meanDifference, $same.pixelsDiffering, $after.meanDifference, $after.pixelsDiffering, $did)
    Test-That ([double]$after.meanDifference -lt 0.05) $what
}

function Get-Loss($frames) {
    Get-Dev '/god?on=0&hp=100' | Out-Null
    Wait-Frames $frames
    $hp = [int](Get-Json '/status').hp
    Get-Dev '/god?on=1&hp=8' | Out-Null
    return 100 - $hp
}

function Get-FirstBlow($id, $frames) {
    Get-Dev '/god?on=0&hp=100' | Out-Null
    $at = $null
    for ($f = 10; $f -le $frames; $f += 10) {
        Wait-Frames 10
        if ([int](Get-Json '/status').hp -lt 100) { $at = Get-At $id; break }
    }
    Get-Dev '/god?on=1&hp=8' | Out-Null
    return @{ frame = $f; at = $at }
}

# Blows across the line on a ramp: the monster there steps up and back over it, so where it stood is read every 2
# frames, and every blow is counted by the layer it was struck from.
function Get-BlowsFrom($id, $frames) {
    Get-Dev '/god?on=0&hp=100' | Out-Null
    $hp = [int](Get-Json '/status').hp; $from = @{}
    for ($f = 2; $f -le $frames; $f += 2) {
        Wait-Frames 2
        $now = [int](Get-Json '/status').hp
        if ($now -lt $hp) { $k = (Get-Thing $id).floor; $from[$k] = 1 + [int]$from[$k]; $hp = $now }
    }
    Get-Dev '/god?on=1&hp=8' | Out-Null
    return $from
}

function Wait-Catch($id, $frames) {
    for ($f = 0; $f -le $frames; $f += 60) {
        $st = Get-Json '/status'
        $t = Get-Thing $id
        $gap = [Math]::Sqrt([Math]::Pow([double]$t.local[0] - [double]$st.local[0], 2) + [Math]::Pow([double]$t.local[1] - [double]$st.local[1], 2))
        if ($t.floor -eq $st.floor -and $gap -lt 1.6) { break }
        Wait-Frames 60
    }
    return @{ gap = $gap; frames = $f; player = $st; thing = $t }
}

function Wait-Alert($id, $frames) {
    for ($f = 0; $f -le $frames; $f += 30) {
        if ((Get-Thing $id).alerted) { return $f }
        Wait-Frames 30
    }
    return -1
}

# A thing let go where it falls: how often it crossed, and where it landed.
function Test-Fall($id, $from, $watch, $want, $floor, $feet, $what) {
    Get-Dev "/place?$watch&hold=1" | Out-Null
    $c0 = [int](Get-Thing $id).crossings
    Get-Dev "/thing?id=$id&$from&freeze=0" | Out-Null
    Wait-Frames 200
    $t = Get-Thing $id
    $n = [int]$t.crossings - $c0
    Out-Result "fall, $id from $from`: ended $(Get-At $id), crossings $n"
    Test-That ($n -eq $want -and $t.floor -eq $floor -and [Math]::Abs([double]$t.feet - [double]$feet) -lt 0.05) $what
    Get-Dev "/thing?id=$id&freeze=1" | Out-Null
}

Reset-Things

if ($Parts -contains 'seen') {
    Get-Dev "/thing?id=m1&floor=B&x=24.5&y=13.5&feet=$(Feet 1)" | Out-Null
    Get-Dev "/thing?id=i1&floor=B&x=25.3&y=14.4&feet=$(Feet 1)" | Out-Null
    Test-Seen 'lt1-bridge-below-from-gallery' 'floor=A&x=24.5&y=11.3&bearing=90&pitch=-45' 'a monster and an item on the bridge a layer down (B), seen from the gallery (A)'
    Get-Dev "/thing?id=m2&floor=$(L $last)&x=21.5&y=14.5&feet=$(Feet $last)" | Out-Null
    Test-Seen 'lt1-well-floor-from-top' 'floor=A&x=21&y=11.9&bearing=90&pitch=-72' "a monster on the well's floor ($(L $last)), seen from the top layer (A)"
    Get-Dev "/thing?id=m3&floor=C&x=21&y=22.8&feet=$(Feet 2)" | Out-Null
    Test-Seen 'lt1-gallery-across-two-down' "floor=B&x=21&y=10.8&feet=$(Feet 1)&bearing=90&pitch=-10" 'a monster on a gallery two layers down (C), seen across the well from B'
    Reset-Things
}

if ($Parts -contains 'still') {
    Get-Dev "/thing?id=m1&floor=A&x=35&y=15.5&feet=$cross0" | Out-Null
    Test-Still 'lt2-monster-on-ramp-A-B' "floor=B&x=35&y=19.4&feet=$(Feet 1)&bearing=270&pitch=8" '/thingcross?id=m1&dir=down' 'a monster on the ramp at the crossing height, A to B'
    Test-Still 'lt2-monster-on-ramp-B-A' "floor=B&x=35&y=19.4&feet=$(Feet 1)&bearing=270&pitch=8" '/thingcross?id=m1&dir=up' 'the same, B to A'
    Get-Dev "/thing?id=i1&floor=A&x=34.6&y=15.3&feet=$cross0" | Out-Null
    Test-Still 'lt2-item-on-ramp-A-B' "floor=B&x=35&y=19.4&feet=$(Feet 1)&bearing=270&pitch=8" '/thingcross?id=i1&dir=down' 'an item on the ramp, A to B'
    Reset-Things
}

if ($Parts -contains 'fall') {
    Test-Fall 'm1' 'floor=A&x=21&y=12.6&feet=-0.5&alert=0' "floor=$(L $last)&x=27&y=19&feet=$(Feet $last)&bearing=225&pitch=10" $last (L $last) (Feet $last) "a monster fell down the well to its floor, crossing every layer ($last)"
    Test-Fall 'i2' 'floor=A&x=22&y=12.6&feet=-0.5&xa=0&ya=0' "floor=$(L $last)&x=27&y=19&feet=$(Feet $last)&bearing=225&pitch=10" $last (L $last) (Feet $last) "an item (food: a potion breaks when it lands from so high, as anywhere in the game) fell down the well to its floor, crossing every layer ($last)"
    Get-Dev "/shot?name=lt3-fallen-to-the-well-floor&frames=60" | Out-Null
    Out-Result "picture lt3-fallen-to-the-well-floor: the monster and the item where they landed"
    Reset-Things
    Test-Fall 'm2' 'floor=A&x=24.5&y=15.4&feet=-0.5&alert=0' "floor=B&x=24.5&y=11.3&feet=$(Feet 1)&bearing=90&pitch=0" 1 'B' (Feet 1) 'a monster fell off the gallery''s edge onto the bridge a layer down, crossing once'
    Reset-Things
}

# A chase: the player waits where the monster can see them until it comes; the crossings it made, and where it ended.
function Test-Chase($name, $player, $monster, $crossings, $lastFloor) {
    Reset-Things
    Get-Dev "/place?$player&pitch=0&hold=1" | Out-Null
    Get-Dev "/thing?id=m1&$monster&alert=1&hostile=1&freeze=1" | Out-Null
    $c0 = [int](Get-Thing 'm1').crossings
    Get-Dev '/thing?id=m1&freeze=0&alert=1' | Out-Null
    $w = Wait-Catch 'm1' 1800
    $n = [int]$w.thing.crossings - $c0
    Out-Result ("chase {0}: the player on {1} ({2}); the monster came in {3} frames, {4} crossings, and is {5}, {6:0.0} from them" -f $name, $w.player.floor, ($w.player.local -join ', '), $w.frames, $n, (Get-At 'm1'), $w.gap)
    # A monster that pauses on the edge of the ramp's step where the crossing height lies steps up and back over it, and
    # crosses each time (each crossing moves nothing): so it must cross the right number of times give or take pairs.
    Test-That ($n -ge $crossings -and ($n - $crossings) % 2 -eq 0 -and $w.thing.floor -eq $lastFloor -and $w.player.floor -eq $lastFloor -and $w.gap -lt 1.6) "the monster followed the player $name, crossing $crossings times (or that and pairs back and forth), to them on $lastFloor"
    $t = $w.thing; $st = $w.player
    Get-Dev "/place?floor=$($st.floor)&x=$($st.local[0])&y=$($st.local[1])&feet=$($st.feet)&bearing=$(([Math]::Atan2([double]$t.local[1] - [double]$st.local[1], [double]$t.local[0] - [double]$st.local[0]) * 180 / [Math]::PI))&pitch=-5&hold=1" | Out-Null
    Get-Dev "/shot?name=lt-$name-caught&frames=30" | Out-Null
    Get-Dev '/thing?id=m1&freeze=1' | Out-Null
}

if ($Parts -contains 'chase') {
    Test-Chase 'down-a-ramp' "floor=B&x=35&y=19.3&feet=$(Feet 1)&bearing=270" 'floor=A&x=35&y=10.6&feet=-0.5' 1 'B'
    Test-Chase 'up-a-ramp' 'floor=A&x=35&y=10.6&feet=-0.5&bearing=90' "floor=B&x=35&y=19.3&feet=$(Feet 1)" 1 'A'
    Test-Chase 'along-a-gallery-under-another' "floor=B&x=20&y=10.8&feet=$(Feet 1)&bearing=0" "floor=B&x=30&y=10.8&feet=$(Feet 1)" 0 'B'
    Reset-Things
}

if ($Parts -contains 'sight') {
    # The player at the gallery's very edge, the monster well out on the well's floor: from nearer the wall below them
    # the line to them goes through the galleries' edges between.
    Get-Dev '/place?floor=A&x=21&y=11.85&bearing=90&pitch=-60&hold=1' | Out-Null
    Get-Dev "/thing?id=m2&floor=$(L $last)&x=21.5&y=19.5&feet=$(Feet $last)&alert=0&hostile=1&freeze=0" | Out-Null
    $f = Wait-Alert 'm2' 300
    Out-Result "sight: a monster on the well's floor ($(L $last)), the player at the top layer's edge (A): alerted after $f frames"
    Test-That ($f -ge 0) 'a monster at the bottom of the well sees the player at its top'
    Reset-Things
    Get-Dev '/place?floor=A&x=21&y=10.8&bearing=0&pitch=0&hold=1' | Out-Null
    Get-Dev "/thing?id=m3&floor=B&x=21&y=10.8&feet=$(Feet 1)&alert=0&hostile=1&freeze=0" | Out-Null
    $f = Wait-Alert 'm3' 300
    Out-Result "sight: a monster on B's gallery right under the player on A's: alerted after $f frames, now $(Get-At 'm3')"
    Test-That ($f -lt 0) 'a monster under the slab does not see the player on it'
    Reset-Things
    Get-Dev '/place?floor=A&x=24.5&y=16.5&bearing=0&pitch=0&hold=1' | Out-Null
    Get-Dev "/thing?id=m4&floor=B&x=24.5&y=16.5&feet=$(Feet 1)&alert=0&hostile=1&freeze=0" | Out-Null
    # The bridges are open at their sides, and a monster wanders: one that has walked out from under A's bridge sees the
    # player's head over its edge, as it should. It must not see them while it is under it (y 16 to 17, its body 0.3).
    $under = $null
    for ($f = 0; $f -le 300; $f += 10) {
        $t = Get-Thing 'm4'
        if ($t.alerted) { $under = [double]$t.local[1] -gt 15.7 -and [double]$t.local[1] -lt 17.3; break }
        Wait-Frames 10
    }
    $said = if ($under -eq $null) { 'never alerted' } else { "alerted after $f frames, standing at ($($t.local -join ', ')), its sight $($t.sight | ConvertTo-Json -Compress)" }
    Out-Result "sight: a monster on B's bridge, put right under the player on A's where they cross: $said"
    Test-That ($under -ne $true) 'a monster under the bridge does not see the player on it'
    Reset-Things
}

if ($Parts -contains 'hits') {
    $hits = @(
        @('under-the-slab', "floor=B&x=21&y=10.8&feet=$(Feet 1)", 'floor=A&x=21&y=10.8&bearing=0', $false),
        @('under-the-bridge', "floor=B&x=24.5&y=16.5&feet=$(Feet 1)", 'floor=A&x=24.5&y=16.5&bearing=0', $false),
        @('beside-on-the-gallery', 'floor=A&x=22.2&y=10.8&feet=-0.5', 'floor=A&x=21&y=10.8&bearing=0', $true),
        @('across-the-line-on-the-ramp', 'floor=A&x=35&y=14.3', "floor=B&x=35&y=15.6&bearing=270", $true)
    )
    foreach ($h in $hits) {
        Reset-Things
        Get-Dev "/place?$($h[2])&pitch=0&hold=1" | Out-Null
        Get-Dev "/thing?id=m1&$($h[1])&alert=1&hostile=1&freeze=0" | Out-Null
        if ($h[0] -like 'across*') {
            $b = Get-BlowsFrom 'm1' 300
            Out-Result "blows, $($h[0]): blows on the player (on B) in 5 s, by the layer the monster stood on: $(($b.Keys | Sort-Object | ForEach-Object { "$_ $($b[$_])" }) -join ', ')"
            Test-That ([int]$b['A'] -ge 1) 'a monster on A hits the player on B across the line on the ramp'
            continue
        }
        $lost = Get-Loss 300
        Out-Result "blows, $($h[0]): the player lost $lost health in 5 s; the monster ended $(Get-At 'm1')"
        if ($h[3]) { Test-That ($lost -gt 0) "a monster $($h[0]) hits the player" } else { Test-That ($lost -eq 0) "a monster $($h[0]) can't hit the player" }
    }
    Reset-Things
    Get-Dev '/thing?id=m1&floor=A&x=35&y=14.4' | Out-Null
    Get-Dev '/exp?hp=100&id=m1' | Out-Null
    Get-Dev '/place?floor=B&x=35&y=15.5&bearing=270&pitch=10&hold=1' | Out-Null
    Wait-Frames 30
    $before = (Get-Thing 'm1')
    Get-Dev '/exp?swing=1' | Out-Null
    Wait-Frames 60
    $after = (Get-Thing 'm1')
    Out-Result "blows, the player's across the line on the ramp (the player on B, the monster on A a square up the ramp): its health $($before.hp) -> $($after.hp)"
    Test-That ([int]$after.hp -lt [int]$before.hp) 'the player''s blow reaches a monster across the line'
    Reset-Things
}

& (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null
Start-Sleep -Seconds 2
Copy-Item $log (Join-Path $shots 'layers-things-game.log') -Force
if (Test-Path $errors) { Copy-Item $errors (Join-Path $shots 'layers-things-game-errors.log') -Force }
$bad = @(Select-String -Path @($log, $errors | Where-Object { Test-Path $_ }) -CaseSensitive -Pattern 'Exception|a frame failed|could not|failed|speed broke')
Out-Result "the game: $($bad.Count) lines with an exception or a failure in its output"
foreach ($b in $bad | Select-Object -First 10) { Out-Result "  $($b.Line)" }
if ($bad.Count) { $failed++ }
Out-Result "proofs that failed: $failed"
Out-Result "proofs took $([int]((Get-Date) - $started).TotalSeconds) s"
Write-Host "Figures written to $results"
exit $(if ($failed) { 1 } else { 0 })
