# Every proof for monsters and items in the weave test (CROSSOVER.md, Weave.java): seen across a deck and a bridge,
# crossing between a storey's two parts standing still, falling off the bridge, chasing over and under, sight and blows
# across the deck, and, with three storeys, falling down the hole and chasing down and up the stair. It starts its own
# test games (DELVERFLOORS_THINGS: monsters m1 to m4 and items i1 and i2, parked in R1 and held still; ThingsTest) and
# stops them. Pictures go to test\shots (named wt-...), the figures to the screen and to
# test\shots\weave-things-results.txt, each game's output to test\shots\weave-things-game-N.log.
# Part A is the top storey's gallery layer, B its floor; with three storeys, C and D are the next storey's.
#
#   .\tools\test-weave-things.ps1
#   .\tools\test-weave-things.ps1 -Parts sight,hits
#
# Parts: seen, still, fall, chase, sight, hits, storeys (all when left out).
param(
    [int]$Port = 47830,
    [string[]]$Parts = @('seen', 'still', 'fall', 'chase', 'sight', 'hits', 'storeys')
)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$test = (Resolve-Path (Join-Path $PSScriptRoot '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
$results = Join-Path $shots 'weave-things-results.txt'
$log = Join-Path $test 'game.log'
$errors = Join-Path $test 'game-errors.log'
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Get-Json($path) { Get-Dev $path | ConvertFrom-Json }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }
function Get-Thing($id) { (Get-Json '/things').things | Where-Object { $_.id -eq $id } }
function Get-At($id) { $t = Get-Thing $id; "$($t.floor) ($($t.local -join ', ')), feet $($t.feet)" }
function Wait-Frames($n) { Get-Dev "/shot?frames=$n&name=wt-wait" | Out-Null }
function Test-That($ok, $what) {
    if ($ok) { Out-Result "  ok: $what" } else { $script:failed++; Out-Result "  FAILED: $what" }
}
$games = 0
$failed = 0
Set-Content -Path $results -Value "Delver Floors weave things proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

function Start-Game([int]$Storeys) {
    $script:games++
    $env:DELVERFLOORS_THINGS = '1'
    try { & (Join-Path $PSScriptRoot 'run-test.ps1') -Port $Port -Level weave -Floors $Storeys | Out-Null } finally { Remove-Item Env:DELVERFLOORS_THINGS }
    $deadline = (Get-Date).AddSeconds(120)
    while ((Get-Date) -lt $deadline -and -not ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up' -Quiet))) { Start-Sleep -Seconds 1 }
    if (-not (Select-String -Path $log -Pattern 'the tower is up' -Quiet)) { throw 'the weave did not come up' }
    Start-Sleep -Seconds 10   # the game fades in from black
    Get-Dev '/limit?fps=60' | Out-Null
    Get-Dev '/other?on=1&reach=9999' | Out-Null
    Get-Dev '/auto?on=1' | Out-Null
    Get-Dev '/turns?on=1' | Out-Null
    Get-Dev '/seen?on=1' | Out-Null
    Get-Dev '/hold' | Out-Null
    Wait-Frames 360
    Out-Result "game $($script:games), $Storeys storeys: $((Select-String -Path $log -Pattern 'weave test things put in' | Select-Object -Last 1).Line)"
}

function Stop-Game {
    & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null
    Start-Sleep -Seconds 2
    Copy-Item $log (Join-Path $shots "weave-things-game-$($script:games).log") -Force
    Copy-Item $errors (Join-Path $shots "weave-things-game-$($script:games)-errors.log") -Force
    $bad = @(Select-String -Path $log, $errors -CaseSensitive -Pattern 'Exception|a frame failed|could not|failed|speed broke')
    Out-Result "game $($script:games): $($bad.Count) lines with an exception or a failure in its output"
    foreach ($f in @(Select-String -Path $log -Pattern 'forgot the player')) { Out-Result "  $($f.Line)" }
    foreach ($b in $bad | Select-Object -First 10) { Out-Result "  $($b.Line)" }
    if ($bad.Count) { $script:failed++ }
}

# Every thing back in R1 on the top storey's floor, held still, not alerted; the player unhurt and unharmable.
function Reset-Things {
    Get-Dev '/freeze?on=1&clear=1' | Out-Null
    for ($i = 1; $i -le 4; $i++) { Get-Dev "/thing?id=m$i&floor=1&x=$(2.5 + 1.5 * $i)&y=2.6&feet=-0.5&alert=0&xa=0&ya=0&za=0" | Out-Null }
    Get-Dev '/thing?id=i1&floor=1&x=4&y=7.4&feet=-0.5&xa=0&ya=0&za=0' | Out-Null
    Get-Dev '/thing?id=i2&floor=1&x=5.5&y=7.4&feet=-0.5&xa=0&ya=0&za=0' | Out-Null
    Get-Dev '/god?on=1&hp=8' | Out-Null
}

# The same held eye with the other parts' things drawn and not: what is gone is drawn from the other part.
function Test-Seen($n, $place, $what) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Get-Dev '/seen?on=1' | Out-Null
    Get-Dev "/shot?name=$n&frames=60" | Out-Null
    $seen = (Get-Json '/things').seenLastFrame
    Get-Dev '/seen?on=0' | Out-Null
    Get-Dev "/shot?name=$n-unseen&frames=60" | Out-Null
    Get-Dev '/seen?on=1' | Out-Null
    $d = Get-Json "/diff?a=$n&b=$n-unseen"
    Out-Result ("seen {0}: drawn {1} thing(s) of another part ({2} pictures moved); with them left out the picture differs by {3} ({4})" -f $n, $seen.thingsAsked, $seen.picturesMoved, $d.meanDifference, $d.pixelsDiffering)
    Test-That ([int]$seen.thingsAsked -ge 1 -and [double]$d.meanDifference -gt 0.05) $what
}

# The same held eye before and after a thing is moved to the other part, standing still.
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

# Lets a thing go and follows it: how often it crossed, and where it ended.
function Test-Track($id, $frames) {
    $track = Get-Json "/track?id=$id&frames=$frames"
    $steps = @()
    for ($i = 1; $i -lt $track.track.Count; $i++) {
        if ($track.track[$i].crossed -ne $track.track[$i - 1].crossed) { $steps += "$($track.track[$i - 1].at) -> $($track.track[$i].at)" }
    }
    foreach ($s in $steps) { Out-Result "  crossing frame: $s" }
    return [int]$track.track[-1].crossed - [int]$track.track[0].crossed
}

# Health the player loses in so many frames, when they can be hurt.
function Get-Loss($frames) {
    Get-Dev '/god?on=0&hp=100' | Out-Null
    Wait-Frames $frames
    $hp = [int](Get-Json '/status').hp
    Get-Dev '/god?on=1&hp=8' | Out-Null
    return 100 - $hp
}

# The first blow that hurts the player within so many frames: the frame, and where the monster stood then (10 frames' grain).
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

# Waits until a monster stands by the player in the same part (up to so many frames); the distance between them at the end.
# Monsters follow by sight across the parts, so each chase ends where the monster can still see the player.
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

# Waits for a monster to be alerted, up to so many frames; how many it took (-1: never).
function Wait-Alert($id, $frames) {
    for ($f = 0; $f -le $frames; $f += 30) {
        if ((Get-Thing $id).alerted) { return $f }
        Wait-Frames 30
    }
    return -1
}

# --------------------------------------------------------------------------------------------- one storey
Start-Game 1
Reset-Things

if ($Parts -contains 'seen') {
    # 1: things of the other part drawn in place.
    Get-Dev '/thing?id=m1&floor=A&x=24.5&y=25.5&feet=1.2' | Out-Null
    Get-Dev '/thing?id=i1&floor=A&x=25.6&y=25.8&feet=1.2' | Out-Null
    Test-Seen 'wt1-bridge-from-hall' 'floor=B&x=24.5&y=22&bearing=90&pitch=28' 'a monster and an item on the bridge (A), seen from the hall below (B)'
    Get-Dev '/thing?id=m2&floor=B&x=26&y=28.5' | Out-Null
    Test-Seen 'wt1-hall-from-bridge' 'floor=A&x=22.5&y=26.8&feet=1.2&bearing=40&pitch=-38' 'a monster in the hall (B), seen from the bridge (A)'
    Get-Dev '/thing?id=m3&floor=A&x=14.5&y=10.5&feet=1.2' | Out-Null
    Test-Seen 'wt1-deck-from-ramp' 'floor=B&x=14.5&y=3&bearing=90&pitch=8' 'a monster on the crossing''s deck (A), seen from the ramp''s foot (B)'
    Reset-Things
}

if ($Parts -contains 'still') {
    # 2: a monster and an item moved between the parts where they stand, held still: the picture must not change.
    Get-Dev '/thing?id=m1&floor=B&x=14.5&y=6.5&feet=0.35' | Out-Null
    Test-Still 'wt2-monster-on-ramp-B-A' 'floor=B&x=14.5&y=3.2&bearing=90&pitch=8' '/thingcross?id=m1&dir=up' 'a monster on the ramp at the crossing height, B to A'
    Test-Still 'wt2-monster-on-ramp-A-B' 'floor=B&x=14.5&y=3.2&bearing=90&pitch=8' '/thingcross?id=m1&dir=down' 'the same, A to B'
    Get-Dev '/thing?id=m2&floor=B&x=24.5&y=28.5' | Out-Null
    Get-Dev '/thing?id=i1&floor=B&x=23.5&y=28' | Out-Null
    Test-Still 'wt2-monster-in-hall-B-A' 'floor=B&x=24.5&y=22&bearing=90&pitch=10' '/thingcross?id=m2&dir=up' 'a monster in the hall, B to A (the hall is in both parts)'
    Test-Still 'wt2-item-in-hall-B-A' 'floor=B&x=24.5&y=22&bearing=90&pitch=10' '/thingcross?id=i1&dir=up' 'an item in the hall, B to A'
    Reset-Things
}

if ($Parts -contains 'fall') {
    # 3: a monster and an item off the bridge's edge into the hall: one crossing each, landing on B.
    Get-Dev '/place?floor=B&x=24.5&y=21.3&bearing=90&pitch=15&hold=1' | Out-Null
    foreach ($f in @(@('m1', 'floor=A&x=24.5&y=24.4&feet=1.2&alert=0'), @('i1', 'floor=A&x=26&y=24.4&feet=1.2&xa=0&ya=-0.01'))) {
        $c0 = [int](Get-Thing $f[0]).crossings
        Get-Dev "/thing?id=$($f[0])&$($f[1])&freeze=0" | Out-Null
        Out-Result "fall off the bridge, $($f[0]) from A $($f[1])"
        Test-Track $f[0] 150 | Out-Null
        $t = Get-Thing $f[0]
        $n = [int]$t.crossings - $c0
        Out-Result "  ended $(Get-At $f[0]), crossings $n"
        Test-That ($n -eq 1 -and $t.floor -eq 'B' -and [Math]::Abs([double]$t.feet + 0.5) -lt 0.05) "$($f[0]) fell off the bridge onto the hall's floor, crossing once"
        Get-Dev "/thing?id=$($f[0])&freeze=1" | Out-Null
    }
    Get-Dev '/shot?name=wt3-fallen-into-hall&frames=60' | Out-Null
    Out-Result 'picture wt3-fallen-into-hall: the monster and the item where they landed'
    Reset-Things
}

# A chase in legs: the player walks each leg while the monster is held, then waits where it can see them until it comes.
# (Across the parts monsters follow by sight only, a skeleton walks a third as fast as the test's walks, and the game
# leaves a monster alone more than 17 squares from the player.) The crossings it made, and where it ended.
function Test-Chase($name, $player, $monster, $legs, $crossings, $lastFloor) {
    Reset-Things
    Get-Dev "/place?$player&pitch=0&hold=1" | Out-Null
    Get-Dev "/thing?id=m1&$monster&alert=1&hostile=1&freeze=1" | Out-Null
    $c0 = [int](Get-Thing 'm1').crossings
    $leg = 0
    foreach ($route in $legs) {
        $leg++
        Get-Dev '/thing?id=m1&freeze=1' | Out-Null
        if ($route) {
            $walk = Get-Json "/walk?route=$route&speed=0.05&seconds=30&name=wt-$name-$leg"
            $end = Get-Json '/status'
            Get-Dev "/place?floor=$($end.floor)&x=$($end.local[0])&y=$($end.local[1])&feet=$($end.feet)&bearing=0&pitch=0&hold=1" | Out-Null
            $walked = "walked $route, crossing $($walk.crossed) times, "
        } else { $walked = '' }
        Get-Dev '/thing?id=m1&freeze=0&alert=1' | Out-Null
        $w = Wait-Catch 'm1' 1800
        Out-Result ("chase {0}, leg {1}: the player {2}waiting on {3} ({4}); the monster came in {5} frames, {6} crossings so far, and is {7}, {8:0.0} from them" -f $name, $leg, $walked, $w.player.floor, ($w.player.local -join ', '), $w.frames, ([int]$w.thing.crossings - $c0), (Get-At 'm1'), $w.gap)
    }
    $n = [int]$w.thing.crossings - $c0
    Test-That ($n -eq $crossings -and $w.thing.floor -eq $lastFloor -and $w.player.floor -eq $lastFloor -and $w.gap -lt 1.6) "the monster followed the player $name, crossing $crossings times, to them on $lastFloor"
    $t = $w.thing
    $st = $w.player
    Get-Dev "/place?floor=$($st.floor)&x=$($st.local[0])&y=$($st.local[1])&feet=$($st.feet)&bearing=$(([Math]::Atan2([double]$t.local[1] - [double]$st.local[1], [double]$t.local[0] - [double]$st.local[0]) * 180 / [Math]::PI))&pitch=-5&hold=1" | Out-Null
    Get-Dev "/shot?name=wt-$name-caught&frames=30" | Out-Null
    Get-Dev '/thing?id=m1&freeze=1' | Out-Null
}

if ($Parts -contains 'chase') {
    # 4: a monster chasing the player up a ramp onto the crossing's deck and down the far side (B to A to B), along the
    # passage under it (no crossing), and up onto the bridge over the tall room and down its far ramp (B to A to B).
    Test-Chase 'over-the-crossing' 'floor=B&x=14.5&y=4.6&bearing=90' 'floor=B&x=14.5&y=2.5' @('14.5,10.5', '14.5,16.5') 2 'B'
    Test-Chase 'under-the-crossing' 'floor=B&x=8&y=10.5&bearing=0' 'floor=B&x=4.5&y=10.5' @('20,10.5') 0 'B'
    Test-Chase 'over-the-bridge' 'floor=B&x=13&y=25.5&bearing=0' 'floor=B&x=10.5&y=25.5' @('22,25.5', '35.5,25.5') 2 'B'
    Reset-Things
}

if ($Parts -contains 'sight') {
    # 5: a monster sees the player across the parts where the way is open, and not through a deck.
    Get-Dev '/place?floor=A&x=24.5&y=26.8&feet=1.2&bearing=90&pitch=-30&hold=1' | Out-Null
    Get-Dev '/thing?id=m2&floor=B&x=26&y=29&alert=0&hostile=1&freeze=0' | Out-Null
    $f = Wait-Alert 'm2' 240
    Out-Result "sight: a monster in the hall (B), the player on the bridge's edge above (A): alerted after $f frames"
    Test-That ($f -ge 0) 'a monster in the hall sees the player on the bridge'
    Reset-Things
    Get-Dev '/place?floor=A&x=14.5&y=10.5&feet=1.2&bearing=90&pitch=0&hold=1' | Out-Null
    Get-Dev '/thing?id=m3&floor=B&x=14.5&y=11&alert=0&hostile=1&freeze=0' | Out-Null
    $f = Wait-Alert 'm3' 300
    Out-Result "sight: a monster in the passage under the crossing's deck (B), the player on the deck right above (A): alerted after $f frames, now $(Get-At 'm3')"
    Test-That ($f -lt 0) 'a monster under the deck does not see the player on it'
    Reset-Things
    Get-Dev '/place?floor=B&x=14.5&y=11&bearing=0&pitch=0&hold=1' | Out-Null
    Get-Dev '/thing?id=m4&floor=A&x=14.5&y=10.5&feet=1.2&alert=0&hostile=1&freeze=0' | Out-Null
    $f = Wait-Alert 'm4' 300
    Out-Result "sight: a monster on the deck (A), the player in the passage right under it (B): alerted after $f frames, now $(Get-At 'm4')"
    Test-That ($f -lt 0) 'a monster on the deck does not see the player under it'
    Reset-Things
}

if ($Parts -contains 'hits') {
    # 6: blows. Health lost in 5 seconds with a monster, alerted, under the player through the bridge or the deck (none),
    # beside the player on the bridge (some), and across the line between the parts on a ramp (some); then the player's
    # own blow across that line.
    $hits = @(
        @('under-the-bridge', 'floor=B&x=24.5&y=26.4', 'floor=A&x=24.5&y=26.4&feet=1.2&bearing=0', $false),
        @('under-the-deck', 'floor=B&x=14.5&y=10.5', 'floor=A&x=14.5&y=10.5&feet=1.2&bearing=0', $false),
        @('on-the-deck-over-the-player', 'floor=A&x=14.5&y=10.5&feet=1.2', 'floor=B&x=14.5&y=10.5&bearing=0', $false),
        @('beside-on-the-bridge', 'floor=A&x=23.3&y=25.5&feet=1.2', 'floor=A&x=24.5&y=25.5&feet=1.2&bearing=180', $true),
        @('across-the-line-on-the-ramp', 'floor=A&x=14.5&y=7.3', 'floor=B&x=14.5&y=6.8&bearing=90', $true)
    )
    foreach ($h in $hits) {
        Reset-Things
        if ($h[0] -like 'across*') {
            Get-Dev "/place?$($h[2])&pitch=0&hold=1" | Out-Null
            Get-Dev "/thing?id=m1&$($h[1])&alert=1&hostile=1&freeze=0" | Out-Null
            $b = Get-FirstBlow 'm1' 300
            Out-Result "blows, $($h[0]): the first blow hurt the player (on B) after $($b.frame) frames, the monster then $($b.at)"
            Test-That ($b.at -like 'A *') 'a monster on A hits the player on B across the line on the ramp'
            continue
        }
        Get-Dev "/place?$($h[2])&pitch=0&hold=1" | Out-Null
        Get-Dev "/thing?id=m1&$($h[1])&alert=1&hostile=1&freeze=0" | Out-Null
        $lost = Get-Loss 300
        Out-Result "blows, $($h[0]): the player lost $lost health in 5 s; the monster ended $(Get-At 'm1')"
        if ($h[3]) { Test-That ($lost -gt 0) "a monster $($h[0]) hits the player" } else { Test-That ($lost -eq 0) "a monster $($h[0]) can't hit the player" }
    }
    Reset-Things
    Get-Dev '/thing?id=m1&floor=A&x=14.5&y=7.4' | Out-Null
    Get-Dev '/exp?hp=100&id=m1' | Out-Null
    Get-Dev '/place?floor=B&x=14.5&y=6.5&bearing=90&pitch=10&hold=1' | Out-Null
    Wait-Frames 30
    $before = (Get-Thing 'm1')
    Get-Dev '/exp?swing=1' | Out-Null
    Wait-Frames 60
    $after = (Get-Thing 'm1')
    Out-Result "blows, the player's across the line on the ramp (the player on B, the monster on A a square up the ramp): its health $($before.hp) -> $($after.hp)"
    Test-That ([int]$after.hp -lt [int]$before.hp) 'the player''s blow reaches a monster across the line'
    Reset-Things
}
Stop-Game

# --------------------------------------------------------------------------------------------- three storeys
if ($Parts -contains 'storeys') {
    # 7: between storeys: B (1) is the top storey's floor, C (2) the next storey's gallery layer, D (3) its floor.
    Start-Game 3
    Reset-Things
    Get-Dev '/place?floor=D&x=36&y=18.5&bearing=180&pitch=40&hold=1' | Out-Null
    foreach ($f in @(@('m1', 'floor=B&x=33&y=18&feet=-0.5&alert=0'), @('i1', 'floor=B&x=33.6&y=18.6&feet=-0.5'))) {
        $c0 = [int](Get-Thing $f[0]).crossings
        Get-Dev "/thing?id=$($f[0])&$($f[1])&freeze=0" | Out-Null
        Out-Result "down the hole, $($f[0]) from $($f[1])"
        Test-Track $f[0] 200 | Out-Null
        $t = Get-Thing $f[0]
        $n = [int]$t.crossings - $c0
        Out-Result "  ended $(Get-At $f[0]), crossings $n"
        Test-That ($n -eq 2 -and $t.floor -eq 'D' -and [Math]::Abs([double]$t.feet + 4.5) -lt 0.05) "$($f[0]) fell down the hole to the next storey, crossing twice"
        Get-Dev "/thing?id=$($f[0])&freeze=1" | Out-Null
    }
    Get-Dev '/shot?name=wt7-fallen-down-the-hole&frames=60' | Out-Null
    Out-Result 'picture wt7-fallen-down-the-hole: from the alcove below, looking at the hole''s foot'
    # Chasing down the stair (B to C to D) and up it again: the player waits at one end, the monster comes from the other.
    Test-Chase 'down-the-stair' 'floor=D&x=34&y=14.5&bearing=180' 'floor=B&x=18.5&y=14.5' @($null) 2 'D'
    Test-Chase 'up-the-stair' 'floor=B&x=18.5&y=14.5&bearing=0' 'floor=D&x=33.5&y=14.5' @($null) 2 'B'
    Stop-Game
}

Out-Result "proofs that failed: $failed"
Out-Result "proofs took $([int]((Get-Date) - $started).TotalSeconds) s"
Write-Host "Figures written to $results"
