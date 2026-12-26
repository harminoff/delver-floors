# Every proof for monsters, items, sounds and saving across the floors. It starts its own test game (three floors,
# with the test's things: DELVERFLOORS_THINGS), runs the proofs, then for the save starts a second game in slot 1,
# saves it, closes it, starts it again and compares. It stops the game it started at the end. Pictures go to
# test\shots (named t-...), the figures to the screen and to test\shots\things-results.txt, each game's output to
# test\shots\things-game-N.log. Places are local to a floor (A, B, C).
#
#   .\tools\test-things.ps1
#   .\tools\test-things.ps1 -Port 47831 -Parts seen,sound
#
# Parts: seen, still, fall, chase, sight, sound, cost, save (all when left out). cost is frame rates: they mean nothing with
# other games running, so tools\check.ps1 leaves it out. What must hold is said as "ok" or "FAILED"; it ends with 1 if any failed.
param(
    [int]$Port = 47830,
    [string[]]$Parts = @('seen', 'still', 'fall', 'chase', 'sight', 'sound', 'cost', 'save')
)
$Parts = @($Parts | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })   # given through -File, a list is one string
foreach ($p in $Parts) { if ($p -notin 'seen', 'still', 'fall', 'chase', 'sight', 'sound', 'cost', 'save') { throw "no such part: $p" } }
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$test = (Resolve-Path (Join-Path $PSScriptRoot '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
$results = Join-Path $shots 'things-results.txt'
$log = Join-Path $test 'game.log'
$errors = Join-Path $test 'game-errors.log'
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Get-Json($path) { Get-Dev $path | ConvertFrom-Json }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }
function Get-Thing($id) { (Get-Json '/things').things | Where-Object { $_.id -eq $id } }
function Out-Thing($label, $id) { Out-Result "  $label`: $((Get-Thing $id) | ConvertTo-Json -Compress)" }
function Wait-Frames($n) { Get-Dev "/shot?frames=$n&name=t-wait" | Out-Null }
$games = 0

# A proof that must hold: said, and counted if it doesn't (the script's answer is the count: 0 when all held).
$script:failed = 0
function Check($what, $ok) { if ($ok) { Out-Result "  ok: $what" } else { $script:failed++; Out-Result "  FAILED: $what" } }

# Starts a test game with the test's things, and waits for its tower (built or loaded) and its fade from black.
function Start-Game([int]$Slot) {
    $script:games++
    $env:DELVERFLOORS_THINGS = '1'
    try { & (Join-Path $PSScriptRoot 'run-test.ps1') -Port $Port -Slot $Slot | Out-Null } finally { Remove-Item Env:DELVERFLOORS_THINGS }
    $deadline = (Get-Date).AddSeconds(120)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 1
        if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up|the saved tower is back' -Quiet)) { break }
    }
    if (-not (Select-String -Path $log -Pattern 'the tower is up|the saved tower is back' -Quiet)) { throw 'the tower did not come up' }
    Get-Dev '/limit?fps=60' | Out-Null
    Get-Dev '/shot?frames=90&name=t-wait' | Out-Null   # a first picture was once still dimmer
    Out-Result "game $($script:games) (slot $Slot): $((Select-String -Path $log -Pattern 'the tower is up|the saved tower is back' | Select-Object -Last 1).Line)"
}

# Stops it, keeps its output, and counts the exceptions in it.
function Stop-Game {
    & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null
    Start-Sleep -Seconds 2
    Copy-Item $log (Join-Path $shots "things-game-$($script:games).log") -Force
    Copy-Item $errors (Join-Path $shots "things-game-$($script:games)-errors.log") -Force
    # (A thing asked for that is gone, picked up by the player, is Reset-Things' own question.)
    $bad = @(Select-String -Path $log, $errors -CaseSensitive -Pattern 'Exception|a frame failed|could not|failed' | Where-Object { $_.Line -notmatch 'no thing with id' })
    Check "game $($script:games): $($bad.Count) lines with an exception or a failure in its output" ($bad.Count -eq 0)
    foreach ($b in $bad | Select-Object -First 10) { Out-Result "  $($b.Line)" }
}

# Puts every test thing back where ThingsTest put it, held still, not alerted.
function Reset-Things {
    Get-Dev '/freeze?on=1&clear=1' | Out-Null
    $places = @(
        @('b-hole-monster', 'B', 8.5, 10.0), @('b-hole-item', 'B', 11.5, 9.5),
        @('b-stairs-monster', 'B', 26.5, 8.5), @('b-stairs-item', 'B', 25.3, 7.4),
        @('a-stairs-monster', 'A', 12.4, 7.3), @('a-stairs-item', 'A', 13.4, 8.6),
        @('c-hole-item', 'C', 9.6, 10.4), @('c-room-monster', 'C', 4.5, 11.5),
        @('chaser', 'A', 3.0, 3.0), @('faller', 'A', 3.0, 12.8), @('falling-monster', 'A', 5.0, 12.8)
    )
    foreach ($p in $places) {
        $extra = if ($p[0] -match 'monster|chaser') { '&alert=0' } else { '' }
        # A thing may be gone: an item the player walked over is picked up.
        try { Get-Dev "/thing?id=$($p[0])&floor=$($p[1])&x=$($p[2])&y=$($p[3])$extra" | Out-Null } catch { Out-Result "  (no $($p[0]) to put back)" }
    }
}

# Pictures the same held eye twice and after an action, and gives both differences.
function Test-Still($name, $place, $action) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Get-Dev "/shot?name=$name-before&frames=120" | Out-Null
    Get-Dev "/shot?name=$name-before-again&frames=60" | Out-Null
    $did = Get-Dev $action
    Get-Dev "/shot?name=$name-after&frames=60" | Out-Null
    Out-Result "still $name`: $did"
    $same = Get-Json "/diff?a=$name-before&b=$name-before-again"; $after = Get-Json "/diff?a=$name-before&b=$name-after"
    Check "$name is not seen: $($after.meanDifference), $($same.meanDifference) with nothing done" ([double]$after.meanDifference -le [double]$same.meanDifference + 0.05)
}

Set-Content -Path $results -Value "Delver Floors things proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm'), port $Port"
$main = @($Parts | Where-Object { $_ -ne 'save' })
if ($main.Count -gt 0) {
    Start-Game 0
    $st = Get-Json '/status'
    if ($st.floors -ne 3) { throw 'these proofs are for three floors' }
    Get-Dev '/other?on=1&reach=99' | Out-Null
    Get-Dev '/auto?on=1' | Out-Null
    Get-Dev '/turns?on=1' | Out-Null
    Get-Dev '/seen?on=1' | Out-Null
    Reset-Things

    if ($Parts -contains 'seen') {
        # 1: things on other floors drawn where they are stacked, then the same with drawing them off.
        $views = @(
            @('t1-holes-from-A', 'floor=A&x=10&y=7.85&bearing=90&pitch=-58'),
            @('t1-stairs-from-A', 'floor=A&x=12.6&y=8&bearing=0&pitch=-22'),
            @('t1-A-from-B-stairs', 'floor=B&x=20.5&y=8&bearing=180&pitch=14'),
            @('t1-B-from-C-hole', 'floor=C&x=10&y=11.2&bearing=270&pitch=58')
        )
        # From C looking up through B's hole: a monster standing on B by the hole's edge.
        Get-Dev '/thing?id=c-room-monster&floor=B&x=10&y=8.6' | Out-Null
        foreach ($v in $views) {
            foreach ($on in 1, 0) {
                Get-Dev "/seen?on=$on" | Out-Null
                Get-Dev "/place?$($v[1])&hold=1" | Out-Null
                $name = if ($on -eq 1) { $v[0] } else { "$($v[0])-things-off" }
                $shot = Get-Json "/shot?name=$name&frames=60"
                $seen = (Get-Json '/things').seenLastFrame
                Out-Result "picture $name`: player $($shot.player); other floors' things last frame: $($seen | ConvertTo-Json -Compress)"
            }
            $d = Get-Json "/diff?a=$($v[0])&b=$($v[0])-things-off"
            Check "$($v[0]): the other floors' things are seen ($($d.meanDifference) with and without them)" ([double]$d.meanDifference -gt 0.005)
        }
        Get-Dev '/seen?on=1' | Out-Null
        Get-Dev '/thing?id=c-room-monster&floor=C&x=4.5&y=11.5' | Out-Null
    }

    if ($Parts -contains 'still') {
        # 2: a thing forced across while the eye is held still: the picture should not change more than a still
        # picture does. An item hanging in the hole at the crossing height, a monster on the stairs going down,
        # and one going up.
        Get-Dev '/thing?id=faller&floor=A&x=10.3&y=10.3&feet=-2.1' | Out-Null
        Test-Still 't2-item-hole-A-B' 'floor=A&x=10&y=7.85&bearing=90&pitch=-58' '/thingcross?id=faller&dir=down'
        Get-Dev '/thing?id=falling-monster&floor=A&x=18.6&y=7.5&feet=-2.0' | Out-Null
        Test-Still 't2-monster-stairs-A-B' 'floor=A&x=12.6&y=8&bearing=0&pitch=-15' '/thingcross?id=falling-monster&dir=down'
        Get-Dev '/thing?id=b-stairs-monster&floor=B&x=18.6&y=7.5&feet=-2.0' | Out-Null
        Test-Still 't2-monster-stairs-B-A' 'floor=B&x=23.5&y=8&bearing=180&pitch=12' '/thingcross?id=b-stairs-monster&dir=up'
        Reset-Things
    }

    if ($Parts -contains 'fall') {
        # 3: an item dropped into the hole on A, one thrown over it, and a monster stepping into it, each followed
        # frame by frame (player on A, watching).
        Get-Dev '/place?floor=A&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
        $falls = @(
            @('dropped item', 'faller', 'floor=A&x=10.2&y=10.1&feet=-0.4', 110),
            @('thrown item', 'a-stairs-item', 'floor=A&x=6.8&y=10.2&feet=0.1&xa=0.09&za=0.02', 150),
            @('monster stepping in', 'falling-monster', 'floor=A&x=10.2&y=10.2&feet=-0.45&alert=0', 150)
        )
        foreach ($f in $falls) {
            Get-Dev "/thing?id=$($f[1])&$($f[2])&freeze=0" | Out-Null
            $track = Get-Json "/track?id=$($f[1])&frames=$($f[3])"
            $crossed = @($track.track | Where-Object { $_.crossed -gt 0 })
            $steps = @()
            for ($i = 1; $i -lt $track.track.Count; $i++) {
                if ($track.track[$i].crossed -ne $track.track[$i - 1].crossed) { $steps += "$($track.track[$i - 1].at) -> $($track.track[$i].at), moving $($track.track[$i - 1].moving -join ' ') -> $($track.track[$i].moving -join ' ')" }
            }
            Out-Result "fall, $($f[0]) ($($f[1])): first $($track.track[0].at), last $($track.track[-1].at), crossings $($track.track[-1].crossed)"
            foreach ($s in $steps) { Out-Result "  crossing frame: $s" }
            Check "the $($f[0]) falls through both holes to C" ($track.track[-1].crossed -eq 2 -and $track.track[-1].at -match 'floor C')
            Get-Dev "/thing?id=$($f[1])&freeze=1" | Out-Null
        }
        Get-Dev '/shot?name=t3-fallen-from-A&frames=60' | Out-Null
        Out-Result "picture t3-fallen-from-A: the dropped item, the thrown one and the monster seen where they landed"
        Get-Dev '/place?floor=C&x=10&y=7.8&bearing=90&pitch=-20&hold=1' | Out-Null
        Get-Dev '/shot?name=t3-fallen-on-C&frames=60' | Out-Null
        Out-Result "picture t3-fallen-on-C: the same from floor C"
        Reset-Things
    }

    if ($Parts -contains 'chase') {
        # 4: a monster chasing the player down the stairwell from A to B, then up again.
        # Out of the player's way: the walk would pick the item up and bump into the monster.
        Get-Dev '/thing?id=b-stairs-monster&floor=B&x=30&y=12.5' | Out-Null
        Get-Dev '/thing?id=b-stairs-item&floor=B&x=30.5&y=2.5' | Out-Null
        Get-Dev '/place?floor=A&x=12.6&y=8&bearing=0&pitch=-10' | Out-Null
        Get-Dev '/thing?id=chaser&floor=A&x=6&y=7.5&alert=1&hostile=1&freeze=0' | Out-Null
        Out-Result "chase down, the player walks A to B: $(Get-Dev '/walk?route=26,8&speed=0.05&seconds=12&name=t4-chase-down')"
        $track = Get-Json '/track?id=chaser&frames=900'
        Out-Result "  the chaser: first $($track.track[0].at), last $($track.track[-1].at), crossings $($track.track[-1].crossed); its last crossing: $($track.lastCrossing)"
        $st = Get-Json '/status'
        Out-Result "  the player: $($st.floor) ($($st.local -join ', ')), feet $($st.feet)"
        Get-Dev "/place?floor=$($st.floor)&x=$($st.local[0])&y=$($st.local[1])&bearing=180&pitch=-8&hold=1" | Out-Null
        Get-Dev '/shot?name=t4-chase-down-caught&frames=30' | Out-Null
        Out-Thing 'chaser after the chase down' 'chaser'
        Check 'the chaser follows the player down the stairwell' ($st.floor -eq 'B' -and $track.track[-1].at -match 'floor B' -and "$($track.lastCrossing)" -match 'A to B')

        Get-Dev '/thing?id=chaser&floor=B&x=28&y=7.5&alert=1' | Out-Null
        Get-Dev '/place?floor=B&x=23.5&y=7.6&bearing=180&pitch=0' | Out-Null
        Out-Result "chase up, the player walks B to A: $(Get-Dev '/walk?route=13,7.6;8,7.6&speed=0.05&seconds=10&name=t4-chase-up')"
        $track = Get-Json '/track?id=chaser&frames=420'
        Out-Result "  the chaser: first $($track.track[0].at), last $($track.track[-1].at), crossings $($track.track[-1].crossed); its last crossing: $($track.lastCrossing)"
        $st = Get-Json '/status'
        Out-Result "  the player: $($st.floor) ($($st.local -join ', ')), feet $($st.feet)"
        Get-Dev "/place?floor=$($st.floor)&x=$($st.local[0])&y=$($st.local[1])&bearing=0&pitch=-8&hold=1" | Out-Null
        Get-Dev '/shot?name=t4-chase-up-caught&frames=30' | Out-Null
        Out-Thing 'chaser after the chase up' 'chaser'
        Check 'and up it again' ($st.floor -eq 'A' -and $track.track[-1].at -match 'floor A' -and "$($track.lastCrossing)" -match 'B to A')
        Reset-Things
    }

    if ($Parts -contains 'sight') {
        # 5: a monster on A by the hole, the player on B below it: it sees the player through the hole. Then the
        # control: a monster on A two squares from the player on B, with the slab between: it does not.
        Get-Dev '/place?floor=B&x=10&y=11.6&bearing=270&pitch=50&hold=1' | Out-Null
        Get-Dev '/thing?id=b-hole-monster&floor=A&x=10&y=7.5&alert=0&hostile=1&freeze=0' | Out-Null
        Get-Dev '/shot?name=t5-sight-hole&frames=20' | Out-Null
        Out-Thing 'monster by the hole on A, 20 frames on' 'b-hole-monster'
        Check 'a monster sees the player through the hole' ((Get-Json '/things').things | Where-Object { $_.id -eq 'b-hole-monster' }).alerted
        $track = Get-Json '/track?id=b-hole-monster&frames=300'
        Out-Result "  then: last $($track.track[-1].at), crossings $($track.track[-1].crossed)"
        Out-Thing 'monster by the hole after 5 seconds' 'b-hole-monster'
        Get-Dev '/thing?id=b-hole-monster&freeze=1' | Out-Null

        Get-Dev '/place?floor=B&x=4.5&y=6.5&bearing=270&pitch=0&hold=1' | Out-Null
        Get-Dev '/thing?id=b-stairs-monster&floor=A&x=4.5&y=4.5&alert=0&hostile=1&freeze=0' | Out-Null
        Wait-Frames 300
        Out-Thing 'control, monster on A over the slab, 5 seconds on' 'b-stairs-monster'
        Check 'and not through the slab' (-not ((Get-Json '/things').things | Where-Object { $_.id -eq 'b-stairs-monster' }).alerted)
        Reset-Things
    }

    if ($Parts -contains 'sound') {
        # 6: a silent test sound on B, the player on A above it: how loud and from which side the game would play
        # it, and how it plays now. Then the player held still and forced across: the same before and after. Then
        # recorded on every turn while the player walks down the stairwell.
        Get-Dev '/auto?on=1' | Out-Null
        Get-Dev '/place?floor=A&x=10&y=7.85&bearing=0&pitch=0&hold=1' | Out-Null
        Get-Dev '/hear?floor=B&x=12.5&y=10&radius=12' | Out-Null
        Wait-Frames 30
        Out-Result "sound on B, player on A above: $(Get-Dev '/hear')"
        Get-Dev '/hear?floor=A&x=12.5&y=10&radius=12' | Out-Null
        Get-Dev '/place?floor=B&x=10&y=7.85&bearing=0&pitch=0&hold=1' | Out-Null
        Wait-Frames 30
        Out-Result "sound on A, player on B below: $(Get-Dev '/hear')"

        Get-Dev '/hear?floor=B&x=12.5&y=10&radius=12' | Out-Null
        Get-Dev '/auto?on=0' | Out-Null
        Get-Dev '/place?floor=A&x=10&y=10&feet=-2.1&bearing=0&pitch=0&hold=1' | Out-Null
        Wait-Frames 30
        $h1 = Get-Json '/hear'
        Out-Result "sound on B, player in A's hole before crossing: $($h1 | ConvertTo-Json -Compress)"
        Out-Result "  $(Get-Dev '/cross?dir=down')"
        Wait-Frames 10
        $h2 = Get-Json '/hear'
        Out-Result "  after crossing to B, same spot: $($h2 | ConvertTo-Json -Compress)"
        Check "a sound is as loud, from the same side, over a crossing ($($h1.now.volume) and $($h2.now.volume))" ([double]$h1.now.volume -gt 0.1 -and [Math]::Abs($h1.now.volume - $h2.now.volume) -lt 0.01 -and [Math]::Abs($h1.now.pan - $h2.now.pan) -lt 0.01)
        Get-Dev '/auto?on=1' | Out-Null

        Get-Dev '/hear?floor=B&x=26&y=10&radius=12' | Out-Null
        Get-Dev '/place?floor=A&x=12.6&y=8&bearing=0&pitch=0' | Out-Null
        Wait-Frames 30
        Get-Dev '/hearrecord?on=1' | Out-Null
        $walk = Get-Dev '/walk?route=23,8&speed=0.05&seconds=10&name=t6-sound-walk'
        $record = (Get-Json '/hearrecord?on=0').record
        $big = 0.0; $bigPan = 0.0; $at = ''
        for ($i = 1; $i -lt $record.Count; $i++) {
            $dv = [math]::Abs($record[$i].volume - $record[$i - 1].volume); $dp = [math]::Abs($record[$i].pan - $record[$i - 1].pan)
            if ($dv -gt $big) { $big = $dv }
            if ($dp -gt $bigPan) { $bigPan = $dp }
            if ($record[$i].playerFloor -ne $record[$i - 1].playerFloor) {
                $at = "at the crossing (frame $($record[$i].frame)): volume $($record[$i - 1].volume) -> $($record[$i].volume), pan $($record[$i - 1].pan) -> $($record[$i].pan)"
            }
        }
        $perFrame = @($record | Group-Object frame | Where-Object { $_.Count -gt 1 }).Count
        Out-Result "sound on B recorded while the player walks down from A: $($record.Count) turns, frames with two turns: $perFrame; biggest change in a turn: volume $([math]::Round($big, 4)), pan $([math]::Round($bigPan, 4)); $at"
        Out-Result "  first $($record[0] | ConvertTo-Json -Compress), last $($record[-1] | ConvertTo-Json -Compress)"
        Check "a sound changes smoothly down the stairwell (at most $([math]::Round($big, 3)) a turn)" ($at -and $big -lt 0.1 -and $bigPan -lt 0.1 -and $perFrame -eq 0)
        Get-Dev '/hear?remove=1' | Out-Null
        Out-Result "monster sounds started on other floors this run (game: as the game would play them, now: as they play): $(Get-Dev '/sounds')"
    }

    if ($Parts -contains 'cost') {
        # 7: what drawing the other floors' things costs, with no frame cap, from A down the holes.
        Get-Dev '/limit?fps=0' | Out-Null
        Get-Dev '/place?floor=A&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
        foreach ($round in 1..2) {
            foreach ($on in 0, 1) {
                Get-Dev "/seen?on=$on" | Out-Null
                Get-Dev '/fps?seconds=1' | Out-Null
                $fps = Get-Dev '/fps?seconds=5'
                $seen = (Get-Json '/things').seenLastFrame
                Out-Result "frame rate from A down the holes, other floors' things $(if ($on) { 'drawn' } else { 'not drawn' }) (round $round): $fps; last frame: $($seen | ConvertTo-Json -Compress)"
            }
        }
        Get-Dev '/seen?on=1' | Out-Null
        Get-Dev '/limit?fps=60' | Out-Null
    }
    Stop-Game
}

if ($Parts -contains 'save') {
    # 8: the round trip. A fresh game in slot 1 (the test copy's save\1 emptied first), the things moved off their
    # first places and some across floors, the player on B. Pictures from set places, /status and /things, then
    # /save; the game is closed, started again in slot 1 (it loads the save), and the same taken again.
    $slotDir = Join-Path $test 'game\save\1'
    if (-not $slotDir.StartsWith((Join-Path $test 'game\save'))) { throw "not the test copy's save folder: $slotDir" }
    if (Test-Path $slotDir) { Remove-Item -Recurse -Force -LiteralPath $slotDir }
    Start-Game 1
    Get-Dev '/thing?id=faller&floor=C&x=6.5&y=9.5' | Out-Null
    Get-Dev '/thing?id=b-hole-monster&floor=A&x=7.5&y=10.5' | Out-Null
    Get-Dev '/thing?id=chaser&floor=B&x=27&y=9' | Out-Null
    Get-Dev '/place?floor=B&x=22.4&y=3.2&bearing=90&pitch=0' | Out-Null
    Wait-Frames 30
    $views = @(
        @('t8-holes-from-A', 'floor=A&x=10&y=7.85&bearing=90&pitch=-58'),
        @('t8-stairs-from-A', 'floor=A&x=12.6&y=8&bearing=0&pitch=-22'),
        @('t8-B-east-room', 'floor=B&x=24.5&y=4&bearing=60&pitch=-10'),
        @('t8-C-room', 'floor=C&x=12&y=12&bearing=200&pitch=-10')
    )
    function Get-Views($suffix) {
        foreach ($v in $views) {
            Get-Dev "/place?$($v[1])&hold=1" | Out-Null
            Get-Dev "/shot?name=$($v[0])-$suffix&frames=90" | Out-Null
            if ($suffix -eq 'saved') { Get-Dev "/shot?name=$($v[0])-saved-again&frames=60" | Out-Null }
        }
    }
    $before = Get-Json '/things'
    $statusBefore = Get-Dev '/status'
    $save = Get-Dev '/save'
    Out-Result "saved: $save"
    Out-Result "  player when saved: $statusBefore"
    Get-Views 'saved'
    Stop-Game
    Out-Result "layout file: $((Get-Content (Join-Path $slotDir 'delverfloors\*.txt')) -join ' | ')"
    Start-Game 1
    $statusAfter = Get-Dev '/status'
    $after = Get-Json '/things'
    Out-Result "  player when loaded: $statusAfter"
    $sb = $statusBefore | ConvertFrom-Json; $sa = $statusAfter | ConvertFrom-Json
    Out-Result "  player: $($sb.floor) ($($sb.local -join ', ')) feet $($sb.feet) before, $($sa.floor) ($($sa.local -join ', ')) feet $($sa.feet) after"
    $worst = 0.0
    foreach ($t in $before.things) {
        $a = $after.things | Where-Object { $_.id -eq $t.id }
        if (-not $a) { Out-Result "  $($t.id): missing after loading"; $worst = 99; continue }
        $d = [math]::Max([math]::Abs($a.local[0] - $t.local[0]), [math]::Max([math]::Abs($a.local[1] - $t.local[1]), [math]::Abs($a.feet - $t.feet)))
        if ($a.floor -ne $t.floor) { $d = 99 }
        if ($d -gt $worst) { $worst = $d }
        Out-Result "  $($t.id) ($($t.kind)): $($t.floor) ($($t.local -join ', ')) feet $($t.feet) saved, $($a.floor) ($($a.local -join ', ')) feet $($a.feet) loaded"
    }
    Out-Result "  things saved $($before.things.Count), loaded $($after.things.Count); largest move between them: $worst"
    Check 'every thing is where it was, and the player, over a save and a load' ($worst -le 0.05 -and $before.things.Count -eq $after.things.Count -and $sb.floor -eq $sa.floor -and [Math]::Abs($sb.x - $sa.x) + [Math]::Abs($sb.y - $sa.y) -lt 0.05)
    Get-Views 'loaded'
    foreach ($v in $views) {
        $d = Get-Json "/diff?a=$($v[0])-saved&b=$($v[0])-loaded"
        Check "$($v[0]) looks as it did before the save ($($d.meanDifference), $($d.pixelsDiffering))" ([double]$d.meanDifference -le 0.5)
    }
    Stop-Game
}
Write-Host "Figures written to $results; $script:failed failed"
exit $(if ($script:failed) { 1 } else { 0 })
