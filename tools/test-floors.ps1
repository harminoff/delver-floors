# Runs every proof against a test game started with tools\run-test.ps1 (once its log says "the tower is up"), for
# however many floors its tower has: pictures to test\shots, the figures to the screen and to
# test\shots\results.txt. Places are local to a floor (A, B, C...), so the same numbers name the same spot on each.
# The tower's places (holes, stairwells) are worked out here the way Tower.java builds them; its heights come from
# the game (/layout).
#
#   .\tools\test-floors.ps1
#   .\tools\test-floors.ps1 -Port 47831
#   .\tools\test-floors.ps1 -NoRates         # no frame rates: they mean nothing with other games running (tools\check.ps1)
#
# What must hold is said as "ok" or "FAILED": every stairwell and hole crossed, no crossing seen standing still, and none
# changing the picture more in a walk or a fall than the same step does with crossing off. It ends with 1 if any failed.
param([int]$Port = 47830, [switch]$NoRates)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$shots = Join-Path $PSScriptRoot '..\test\shots'
$results = Join-Path $shots 'results.txt'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }
function F($x) { ([double]$x).ToString('0.###', $inv) }
function Get-Angle($opposite, $adjacent) { [Math]::Round([Math]::Atan2($opposite, $adjacent) * 180 / [Math]::PI, 1) }
# A proof that must hold: said, and counted if it doesn't (the script's answer is the count: 0 when all held).
$script:failed = 0
function Check($what, $ok) { if ($ok) { Out-Result "  ok: $what" } else { $script:failed++; Out-Result "  FAILED: $what" } }
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content -Path $results -Value "Delver Floors proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

$layout = Get-Dev '/layout' | ConvertFrom-Json
$N = [int]$layout.floors
Out-Result "layout: $(Get-Dev '/layout')"
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/thinglights?on=1' | Out-Null
$status = Get-Dev '/hold' | ConvertFrom-Json
Out-Result "status: $(Get-Dev '/status')"
Out-Result "held in hand: $($status.held)"

# The game fades in from black when it starts. Wait for its fade to end, then until two pictures of the same still
# view a second apart are the same.
Get-Dev '/place?floor=A&x=5.5&y=8&bearing=0&pitch=-10&hold=1' | Out-Null
for ($i = 0; $i -lt 60 -and (Get-Dev '/layout' | ConvertFrom-Json).fade -gt 0; $i++) { Start-Sleep -Milliseconds 500 }
for ($i = 0; $i -lt 30; $i++) {
    Get-Dev '/shot?name=0-fade-a&frames=60' | Out-Null
    Get-Dev '/shot?name=0-fade-b&frames=60' | Out-Null
    $d = Get-Dev '/diff?a=0-fade-a&b=0-fade-b' | ConvertFrom-Json
    if ([double]$d.meanDifference -lt 0.01) { break }
}
Out-Result "faded in: two still pictures a second apart differ by $($d.meanDifference) ($([int]((Get-Date) - $started).TotalSeconds) s after starting the proofs)"

# The tower's places, as Tower.java builds them. Floor k's hole reaches holeReach squares out from the middle
# (10, 10): 3, 2, 1, 3, 2, 1... from the top (2, 1 with three floors; 1 with two), none on the last floor. The
# stairwell from floor j down to j + 1 goes east from j's room at y 7..8 when j is even, west from j's east room
# at y 11..12 when j is odd. Its top is on floor j, its foot on floor j + 1.
function Get-Reach($j) { if ($j -ge $N - 1) { return 0 }; $run = [Math]::Min(3, $N - 1); return $run - ($j % $run) }
function Get-Name($k) { [string]$layout.names[$k] }
function Get-Link($j) { "$(Get-Name $j)-$(Get-Name ($j + 1))" }
function Get-Top($j) { if ($j % 2 -eq 0) { if ((Get-Reach $j) -ge 3) { '13.5,8' } else { '12.6,8' } } else { '25.5,12' } }
function Get-Foot($j) { if ($j % 2 -eq 0) { '25.5,8' } else { '13.5,12' } }
function Get-Xy($place) { $p = $place -split ','; "x=$($p[0])&y=$($p[1])" }
function Get-Cross($j) { [double]$layout.cross[$j] }
function Get-Floor($k) { -0.5 - 3 * $k }

# 1 to 3: every hole and every stairwell, from both sides. Held still for each.
for ($j = 0; $j -lt $N - 1; $j++) {
    $a = Get-Name $j; $b = Get-Name ($j + 1); $link = Get-Link $j
    $r = Get-Reach $j; $below = Get-Reach ($j + 1)
    # From above: at the rim of j's hole, looking south across it and down.
    $d = $r + 0.15
    $down = Get-Angle 3.44 $d
    # From below: on j + 1's floor, out of its own hole, looking north up through j's.
    $yb = if ($below -lt $r) { 10 + [Math]::Max($below, 1) + 0.2 } else { 10 + $below + 0.2 }
    $up = Get-Angle 2.0 ($yb - 10)
    if ($j % 2 -eq 0) { $topView = "$(Get-Xy (Get-Top $j))&bearing=0&pitch=-22"; $footView = 'x=20.5&y=8&bearing=180&pitch=14' }
    else { $topView = 'x=25.2&y=12&bearing=180&pitch=-20'; $footView = 'x=17.5&y=12&bearing=0&pitch=14' }
    $views = @(
        @("1-hole-$link-from-$a", "floor=$a&x=10&y=$(F (10 - $d))&bearing=90&pitch=-$(F $down)"),
        @("1-hole-$link-from-$a-steep", "floor=$a&x=10&y=$(F (10 - $d))&bearing=90&pitch=-$(F ([Math]::Min(85, $down + 14)))"),
        @("2-hole-$link-from-$b", "floor=$b&x=10&y=$(F $yb)&bearing=270&pitch=$(F $up)"),
        @("2-hole-$link-from-$b-steep", "floor=$b&x=10&y=$(F $yb)&bearing=270&pitch=$(F ([Math]::Min(85, $up + 16)))"),
        @("3-stairs-$link-from-$a", "floor=$a&$topView"),
        @("3-stairs-$link-from-$b", "floor=$b&$footView")
    )
    foreach ($v in $views) {
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        $shot = Get-Dev "/shot?name=$($v[0])&frames=60" | ConvertFrom-Json
        $st = Get-Dev '/status' | ConvertFrom-Json
        Out-Result "picture $($v[0]): player $($shot.player); other floors drawn: $($st.otherFloors) ($($st.otherFloorPieces) pieces)"
    }
}
# The whole tower from the top and from the bottom, through the holes.
if ($N -gt 1) {
    $z = Get-Name ($N - 1)
    foreach ($v in @(@('1-top-down-the-holes', "floor=A&x=10&y=$(F (10 - (Get-Reach 0) - 0.15))&bearing=90&pitch=-80"),
                     @('2-bottom-up-the-holes', "floor=$z&x=10&y=11.2&bearing=270&pitch=80"))) {
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        $shot = Get-Dev "/shot?name=$($v[0])&frames=60" | ConvertFrom-Json
        $st = Get-Dev '/status' | ConvertFrom-Json
        Out-Result "picture $($v[0]): player $($shot.player); other floors drawn: $($st.otherFloors) ($($st.otherFloorPieces) pieces)"
    }
} else {
    Get-Dev '/place?floor=A&x=5.5&y=8&bearing=0&pitch=-10&hold=1' | Out-Null
    Out-Result "picture 1-the-only-floor: $(Get-Dev '/shot?name=1-the-only-floor&frames=60')"
}

# A walk's figures: each crossing's frame step against the step before it (mean difference, share of pixels).
function Out-Walk($what, $json) {
    Out-Result "$what`: $json"
    $w = $json | ConvertFrom-Json
    foreach ($c in $w.crossings) {
        if ($c.crossing) { Out-Result ("  crossed {0}: across {1} ({2}), before {3} ({4})" -f $c.crossing.Split(':')[0], $c.acrossCrossing.meanDifference, $c.acrossCrossing.pixelsDiffering, $c.beforeCrossing.meanDifference, $c.beforeCrossing.pixelsDiffering) }
        else { Out-Result ("  passed {0}: across {1} ({2}), before {3} ({4})" -f $c.passedHeight, $c.acrossIt.meanDifference, $c.acrossIt.pixelsDiffering, $c.beforeIt.meanDifference, $c.beforeIt.pixelsDiffering) }
    }
    return $w
}

# 4: crossings while moving, at 60 frames a second. Each crossing saves the frame two before it (-0), the one before
# (-1) and the one after (-2), and measures each step: the crossing's step should be no bigger than the one before.
# The walks go down the whole tower and back up, a stairwell at a time, each walk going on from where the last ended.
if ($N -gt 1) {
    $across = @{}   # how much each crossing changed the picture, to hold against the same step with crossing off
    function Keep-Across($name, $w) { $i = 0; foreach ($c in $w.crossings) { if ($c.crossing) { $across["$name$i"] = [double]$c.acrossCrossing.meanDifference } else { $across["$name$i"] = [double]$c.acrossIt.meanDifference }; $i++ } }
    $crossed = 0
    Get-Dev "/place?floor=A&$(Get-Xy (Get-Top 0))&bearing=0&pitch=-10" | Out-Null
    Get-Dev '/shot?name=4a-walk-down-start&frames=30' | Out-Null
    for ($j = 0; $j -lt $N - 1; $j++) {
        $route = Get-Foot $j
        if ($j + 1 -lt $N - 1) { $route += ';' + (Get-Top ($j + 1)) }
        $w = Out-Walk "walk down $(Get-Link $j) by the stairwell" (Get-Dev "/walk?route=$route&speed=0.05&seconds=40&name=4a-walk-down-$(Get-Link $j)")
        $crossed += [int]$w.crossed
        Keep-Across "down$j-" $w
    }
    Out-Result "walked down the whole tower: $crossed crossings for $($N - 1) stairwells; now $(Get-Dev '/status')"
    Check "every stairwell is walked down ($crossed crossings for $($N - 1))" ($crossed -eq $N - 1)
    $crossed = 0
    $last = $N - 2
    Get-Dev "/place?floor=$(Get-Name ($N - 1))&$(Get-Xy (Get-Foot $last))&bearing=$(if ($last % 2 -eq 0) { 180 } else { 0 })&pitch=8" | Out-Null
    Get-Dev '/shot?name=4b-walk-up-start&frames=30' | Out-Null
    for ($j = $last; $j -ge 0; $j--) {
        $route = Get-Top $j
        if ($j -gt 0) { $route += ';' + (Get-Foot ($j - 1)) }
        $w = Out-Walk "walk up $(Get-Name ($j + 1))-$(Get-Name $j) by the stairwell" (Get-Dev "/walk?route=$route&speed=0.05&seconds=40&name=4b-walk-up-$(Get-Link $j)")
        $crossed += [int]$w.crossed
        Keep-Across "up$j-" $w
    }
    Out-Result "walked up the whole tower: $crossed crossings for $($N - 1) stairwells; now $(Get-Dev '/status')"
    Check "every stairwell is walked up ($crossed crossings for $($N - 1))" ($crossed -eq $N - 1)
    # The fall: the middle of every hole is over the middle of the next, so a fall from the top goes to the bottom.
    # Time for it: twice the fall at a steady 60 frames a second, and more for each crossing, as the frames that save
    # three pictures are slow and the game's clock moves at most a twelfth of a second a frame.
    $fallSeconds = 6 + 2 * [Math]::Sqrt(2 * 3 * ($N - 1) / 0.0035) / 60 + 0.6 * ($N - 1)
    Get-Dev '/place?floor=A&x=10&y=10&feet=-0.5&bearing=0&pitch=-10' | Out-Null
    $w = Out-Walk "fall from A through every hole" (Get-Dev "/walk?dx=0&dy=0&speed=0&crossings=$($N - 1)&seconds=$(F $fallSeconds)&name=4c-fall")
    Out-Result "after the fall ($($w.crossed) crossings for $($N - 1) floors below, $(@($w.crossings).Count) pictured; after a slow frame two can come in one frame): $(Get-Dev '/status')"
    Check "a fall from the top goes through every floor ($($w.crossed) crossings for $($N - 1))" ([int]$w.crossed -eq $N - 1)
    Keep-Across 'fall' $w

    # 4, controls: walks and the fall with crossing switched off, so the player stays in one floor's part, and the
    # same frames measured where the crossing would have been: the first and last stairwell, down and up, and the
    # fall (as deep as the top floor's own part is open, 8 floors).
    Get-Dev '/auto?on=0' | Out-Null
    $links = @(0); if ($N - 2 -gt 0) { $links += $N - 2 }
    $controls = @()
    foreach ($j in $links) {
        $a = Get-Name $j; $b = Get-Name ($j + 1)
        if ($j % 2 -eq 0) { $controls += , @("$a to $b, down", "floor=$a&$(Get-Xy (Get-Top $j))&bearing=0&pitch=-10", "dx=1&dy=0&speed=0.05&marks=$(F (Get-Cross $j))") }
        else { $controls += , @("$a to $b, down", "floor=$a&x=25.5&y=12&bearing=180&pitch=-10", "dx=-1&dy=0&speed=0.05&marks=$(F (Get-Cross $j))") }
        if ($j % 2 -eq 0) { $controls += , @("$b to $a, up", "floor=$b&x=25.5&y=8&bearing=180&pitch=8", "dx=-1&dy=0&speed=0.05&marks=$(F (Get-Cross $j))") }
        else { $controls += , @("$b to $a, up", "floor=$b&x=13.5&y=12&bearing=0&pitch=8", "dx=1&dy=0&speed=0.05&marks=$(F (Get-Cross $j))") }
    }
    $deep = [Math]::Min($N - 1, 8)
    $marks = (0..($deep - 1) | ForEach-Object { F (Get-Cross $_) }) -join ','
    $controls += , @("fall from A", 'floor=A&x=10&y=10&feet=-0.5&bearing=0&pitch=-10', "dx=0&dy=0&speed=0&marks=$marks&crossings=$deep")
    $c = 0
    foreach ($k in $controls) {
        $c++
        Get-Dev "/place?$($k[1])" | Out-Null
        # Let the view settle first, except before the fall, which starts at once.
        if ($k[2] -notmatch 'speed=0&') { Get-Dev '/shot?frames=30&name=4d-control-start' | Out-Null }
        $w = Out-Walk "control, no crossing, $($k[0])" (Get-Dev "/walk?$($k[2])&seconds=$(F ($fallSeconds + 6))&name=4d-control-$c")
        # (Within 2.5 of each other: 0.8 at most has been seen, and a crossing that shows changes the whole picture.)
        $with = if ($k[2] -match 'speed=0&') { 'fall' } else { "$(if ($c % 2) { 'down' } else { 'up' })$($links[[int][Math]::Floor(($c - 1) / 2)])-" }
        $i = 0
        foreach ($m in $w.crossings) {
            if ($across.ContainsKey("$with$i") -and -not ($with -eq 'fall' -and $N -gt 3)) { $d = [Math]::Round([double]$m.acrossIt.meanDifference, 2); Check "$($k[0]), ${i}: the crossing changes the picture as the same step does without it ($([Math]::Round($across["$with$i"], 2)) and $d)" ([Math]::Abs($across["$with$i"] - $d) -le 2.5) }
            $i++
        }
    }
    Get-Dev '/auto?on=1' | Out-Null

    # 5: crossings standing still, at every link. The same held eye pictured in one floor's part and then, after a
    # forced crossing, in the next one's. A second picture before the crossing gives how much a picture differs from
    # itself. With an item in hand, the hole places show whether it is lit the same in both parts.
    function Test-Still($n, $place, $dir) {
        Get-Dev "/place?$place&hold=1" | Out-Null
        Get-Dev "/shot?name=$n-before&frames=120" | Out-Null
        Get-Dev "/shot?name=$n-before-again&frames=60" | Out-Null
        $crossing = Get-Dev "/cross?dir=$dir"
        Get-Dev "/shot?name=$n-after&frames=60" | Out-Null
        $same = Get-Dev "/diff?a=$n-before&b=$n-before-again" | ConvertFrom-Json
        $after = Get-Dev "/diff?a=$n-before&b=$n-after" | ConvertFrom-Json
        Out-Result ("still {0}: before again {1} ({2}), after crossing {3} ({4}); {5}" -f $n, $same.meanDifference, $same.pixelsDiffering, $after.meanDifference, $after.pixelsDiffering, $crossing)
        return [double]$after.meanDifference
    }
    Get-Dev '/auto?on=0' | Out-Null
    $worst = @{ stairs = 0.0; hole = 0.0 }
    for ($j = 0; $j -lt $N - 1; $j++) {
        $a = Get-Name $j; $b = Get-Name ($j + 1); $link = Get-Link $j; $feet = F (Get-Cross $j)
        if ($j % 2 -eq 0) { $sx = 18.6; $sy = 8; $downward = 0 } else { $sx = 18.4; $sy = 12; $downward = 180 }
        $upward = 180 - $downward
        $places = @(
            @("5-$link-stairs-down", "floor=$a&x=$sx&y=$sy&feet=$feet&bearing=$downward&pitch=-12", 'down', 'stairs'),
            @("5-$link-stairs-up", "floor=$a&x=$sx&y=$sy&feet=$feet&bearing=$upward&pitch=12", 'down', 'stairs'),
            @("5-$link-stairs-climbing", "floor=$b&x=$sx&y=$sy&feet=$feet&bearing=$upward&pitch=12", 'up', 'stairs'),
            @("5-$link-hole-across", "floor=$a&x=10&y=10&feet=$feet&bearing=0&pitch=-15", 'down', 'hole'),
            @("5-$link-hole-up", "floor=$a&x=10&y=10.4&feet=$feet&bearing=270&pitch=60", 'down', 'hole')
        )
        foreach ($s in $places) {
            $m = Test-Still $s[0] $s[1] $s[2]
            if ($m -gt $worst[$s[3]]) { $worst[$s[3]] = $m }
        }
    }
    Out-Result ("still crossings, the most a picture changed: stairwells {0}, holes {1}" -f $worst.stairs, $worst.hole)
    Check "no crossing is seen standing still (the most: stairwells $($worst.stairs), holes $($worst.hole))" ($worst.stairs -le 0.1 -and $worst.hole -le 0.1)
    Get-Dev '/auto?on=1' | Out-Null
}

# 6: the frame rate with no cap, from the top looking down through the holes: own floor only, then the next floor,
# three more, and all. Then from a middle floor.
$view = "floor=A&x=10&y=$(F (10 - (Get-Reach 0) - 0.15))&bearing=90&pitch=-58&hold=1"
if (-not $NoRates) {
Get-Dev '/limit?fps=0' | Out-Null
Get-Dev "/place?$view" | Out-Null
$reaches = @(, @('own floor only', 'on=0'))
if ($N -gt 1) { $reaches += , @('own and B', 'on=1&reach=1') }
if ($N -gt 4) { $reaches += , @('own and the next 3', 'on=1&reach=3') }
if ($N -gt 2) { $reaches += , @("all $N", 'on=1&reach=9999') }
foreach ($round in 1..2) {
    foreach ($r in $reaches) {
        Get-Dev "/other?$($r[1])" | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate from A down the holes, $($r[0]) (round $round): $(Get-Dev '/fps?seconds=5')"
    }
}
Get-Dev '/other?on=1&reach=9999' | Out-Null
if ($N -gt 2) {
    $mid = [int][Math]::Floor(($N - 1) / 2)
    Get-Dev "/place?floor=$(Get-Name $mid)&x=10&y=$(F (10 - (Get-Reach $mid) - 0.15))&bearing=90&pitch=-58&hold=1" | Out-Null
    Get-Dev '/fps?seconds=1' | Out-Null
    Out-Result "frame rate from $(Get-Name $mid) down its hole, all: $(Get-Dev '/fps?seconds=5')"
}
Get-Dev '/limit?fps=60' | Out-Null
}

# 7: other floors left out: what fills the holes must be gone (black), floor by floor.
if ($N -gt 1) {
    Get-Dev "/place?$view" | Out-Null
    Get-Dev '/other?on=0' | Out-Null
    Out-Result "picture 7-holes-from-A-other-floors-off: $(Get-Dev '/shot?name=7-holes-from-A-other-floors-off&frames=60')"
    Get-Dev '/other?on=1&reach=1' | Out-Null
    Out-Result "picture 7-holes-from-A-only-B: $(Get-Dev '/shot?name=7-holes-from-A-only-B&frames=60')"
    Get-Dev '/other?on=1&reach=9999' | Out-Null
}

# The game's output: any exception is a failure.
foreach ($log in @('game.log', 'game-errors.log')) {
    $file = Join-Path $PSScriptRoot "..\test\$log"
    $bad = if (Test-Path $file) { @(Select-String -Path $file -Pattern 'Exception') } else { @() }
    Check "test\$log`: $($bad.Count) lines with an exception$(if ($bad.Count) { ': ' + $bad[0].Line })" ($bad.Count -eq 0)
}
Out-Result "layout at the end: $(Get-Dev '/layout')"
Out-Result "proofs took $([int]((Get-Date) - $started).TotalSeconds) s"
Write-Host "Figures written to $((Resolve-Path $results).Path); $script:failed failed"
if ($MyInvocation.ScriptName -notlike '*test-floors-hd.ps1') { exit $(if ($script:failed) { 1 } else { 0 }) }
