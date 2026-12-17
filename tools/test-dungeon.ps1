# Proves a generated dungeon (DELVERFLOORS_LEVEL=dungeon): starts the test game with it, saves its map, and for each
# link (every one, or a sample on a big dungeon) takes pictures from both floors, holds the eye still across a
# forced crossing, falls through the hole with crossing on and again with it off, and checks the landing; then walks
# from the start to the bottom floor through every link, measures the frame rate, and stops the game.
# Pictures and <Tag>-results.txt go to test\shots. Look at every picture.
#
#   .\tools\test-dungeon.ps1 -Seed 1 -Floors 3
#   .\tools\test-dungeon.ps1 -Seed 7 -Floors 16 -Sample 3
param(
    [string]$Seed = '1',
    [int]$Floors = 3,
    [string]$Rooms = '1',
    [int]$Port = 47830,
    # Links to prove one by one: 0 for all of them; otherwise the first, the last and some between.
    [int]$Sample = 0,
    [switch]$NoDescent,
    [switch]$KeepRunning
)
$ErrorActionPreference = 'Stop'
$tools = $PSScriptRoot
$test = (Resolve-Path (Join-Path $tools '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
$tag = "d$Seed-$Floors" + $(if ($Rooms -eq '0') { '-norooms' } else { '' })
$results = Join-Path $shots "$tag-results.txt"
$u = "http://127.0.0.1:$Port"
function Get-Dev([string]$path) {
    try { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 600).Content | ConvertFrom-Json }
    catch {
        # An answer other than 200 (no way there, a failed job) comes back as JSON with an error.
        $text = $_.ErrorDetails.Message
        if ($text) { $text | ConvertFrom-Json } else { [pscustomobject]@{ error = "$_" } }
    }
}
# (Tried again a few times: a reader of the results file, while it is written, holds it for a moment.)
function Note([string]$text) {
    for ($try = 0; $try -lt 20; $try++) {
        try { Add-Content -Path $results -Value $text -ErrorAction Stop; break } catch { Start-Sleep -Milliseconds 100 }
    }
    Write-Host $text
}
function F([double]$v) { $v.ToString('0.###', [Globalization.CultureInfo]::InvariantCulture) }
function Bearing($fromX, $fromY, $toX, $toY) { F ([Math]::Atan2($toY - $fromY, $toX - $fromX) * 180 / [Math]::PI) }

Set-Content -Path $results -Value "Generated dungeon, seed $Seed, $Floors floors, rooms $Rooms ($(Get-Date -Format s))"
$others = @(Get-Process -Name java, javaw -ErrorAction SilentlyContinue).Count
& (Join-Path $tools 'run-test.ps1') -Port $Port -Level dungeon -Floors $Floors -Seed $Seed -Rooms $Rooms | Out-Null
$log = Join-Path $test 'game.log'
$waited = 0
while ($waited -lt 300) {
    Start-Sleep 2; $waited += 2
    if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up|a frame failed' -Quiet)) { break }
}
# The game fades in from black for about 15 seconds: a picture taken before the fade ends differs from the next one
# all over. Wait until the game says the fade is done.
Start-Sleep 10
for ($i = 0; $i -lt 60; $i++) {
    $lay = Get-Dev '/layout'
    if ($lay.PSObject.Properties['fade'] -and $lay.fade -le 0) { break }
    Start-Sleep -Milliseconds 500
}
Get-Dev '/limit?fps=60' | Out-Null
$made = Select-String -Path $log -Pattern 'Delver Floors\] (making|floor|link|the dungeon)' | ForEach-Object { $_.Line }
$made | ForEach-Object { Note $_ }
$m = Get-Dev "/map?name=$tag-map&scale=3"
$d = $m.dungeon
Note ("map: $tag-map.png; size $($d.size -join ' by ') squares in parts of $($d.part -join ' by '); pieces $($d.pieces); things $($d.things); " +
    "made $($d.generateMs) ms, finished $($d.finishMs) ms, joined $($d.joinMs) ms, set going $($d.initMs) ms; memory in use $(F $d.memoryUsedMb) of $(F $d.memoryMaxMb) MB; " +
    "lights copied across $($d.copiedLights), unshadowed $($d.unshadowedLights), in shafts $($d.shaftLights); things cleared from holes $($d.clearedThings)")
Note ("fingerprints: " + (($d.fingerprints | ForEach-Object { "$($_.floor) $($_.squares)/$($_.lights)/$($_.things)" }) -join '; '))
Get-Dev '/monsters?on=0' | Out-Null
Get-Dev '/doors' | Out-Null

$links = @($d.links)
$chosen = 0..($links.Count - 1)
if ($Sample -gt 0 -and $links.Count -gt $Sample) {
    $chosen = @(0, ($links.Count - 1)) + @(1..($Sample - 2) | ForEach-Object { [int]($_ * ($links.Count - 1) / ($Sample - 1)) }) | Sort-Object -Unique
}
$fails = 0
foreach ($i in $chosen) {
    $k = $links[$i]
    $n = "$tag-$($k.upper)$($k.lower)"
    $cx = $k.centre[0]; $cy = $k.centre[1]
    $rx = $k.rim[0] + 0.5; $ry = $k.rim[1] + 0.5; $ex = $k.exit[0] + 0.5; $ey = $k.exit[1] + 0.5
    Note "--- link $($k.upper) to $($k.lower): $($k.w) by $($k.d) hole at ($($k.x), $($k.y)), floor $(F $k.upperFloor) above, $(F $k.lowerFloor) below, crossing at $(F $k.cross)"
    # Pictures from both floors.
    Get-Dev "/auto?on=1" | Out-Null
    Get-Dev "/place?floor=$($k.upper)&x=$rx&y=$ry&bearing=$(Bearing $rx $ry $cx $cy)&pitch=-55&hold=1" | Out-Null
    Get-Dev "/shot?name=$n-from-above&frames=70" | Out-Null
    Get-Dev "/place?floor=$($k.lower)&x=$ex&y=$ey&bearing=$(Bearing $ex $ey $cx $cy)&pitch=60&hold=1" | Out-Null
    Get-Dev "/shot?name=$n-from-below&frames=70" | Out-Null
    Note "pictures: $n-from-above, $n-from-below"
    # The eye held still in the shaft, just above the crossing height, looking down and then up; a forced crossing.
    # Crossing by height is off meanwhile: left on, it moves the player straight back up (the feet are above the
    # crossing height), and the second picture would be of the upper floor again.
    Get-Dev '/auto?on=0' | Out-Null
    foreach ($look in @(@('down', -35), @('up', 45))) {
        $s = "$n-still-$($look[0])"
        Get-Dev "/place?floor=$($k.upper)&x=$cx&y=$cy&feet=$(F ($k.cross + 0.1))&bearing=$(Bearing $rx $ry $cx $cy)&pitch=$($look[1])&hold=1" | Out-Null
        Get-Dev "/shot?name=$s-0&frames=70" | Out-Null
        Get-Dev "/shot?name=$s-0b&frames=10" | Out-Null
        Get-Dev "/shot?name=$s-0c&frames=10" | Out-Null
        Get-Dev "/shot?name=$s-0d&frames=10" | Out-Null
        $l0 = Get-Dev '/light'
        $c = Get-Dev '/cross?dir=down'
        $l1 = Get-Dev '/light'
        Note "light on things there: $(($l0.light | ForEach-Object { F $_ }) -join ' ') above, $(($l1.light | ForEach-Object { F $_ }) -join ' ') below"
        Get-Dev "/shot?name=$s-1&frames=10" | Out-Null
        $nowOn = (Get-Dev '/status').floor
        # The pixels that change across the crossing, in clumps, in blocks of 16 pixels where no pair taken with
        # nothing done changed (nor within two blocks of one): what the crossing shows. The pass mark: 300 pixels (a
        # line one pixel wide across the picture is 1280), and a mean at most three times the nothing-done one (and
        # never under 0.5).
        $still = Get-Dev "/diff?a=$s-0d&b=$s-1&noise=$s-0,$s-0b,$s-0c,$s-0d"
        $noise = Get-Dev "/diff?a=$s-0&b=$s-0b"
        Note "still eye looking $($look[0]): across the crossing $(F $still.meanDifference) ($($still.pixelsDiffering)), $($still.changedNotInNoise) pixels changed in clumps where nothing did with nothing done ($($still.changedNotInNoiseAll) with those alone, $($still.leftOut) of the picture left out as busy); with nothing done $(F $noise.meanDifference) ($($noise.pixelsDiffering)); $($c.crossing)"
        if ([int]$still.changedNotInNoise -gt 300 -or [double]$still.meanDifference -gt [Math]::Max(0.5, 3 * [double]$noise.meanDifference)) {
            $fails++; Note "FAIL: the still crossing looking $($look[0]) shows"
        }
        if ($c.crossing -eq $null) { $fails++ ; Note 'FAIL: the forced crossing did not happen' }
        if ($nowOn -ne $k.lower) { $fails++ ; Note "FAIL: the second picture was taken on floor $nowOn, not $($k.lower)" }
    }
    Get-Dev '/auto?on=1' | Out-Null
    # A drop: stand over the middle of the hole at the floor's height and fall straight down, looking down the shaft,
    # crossing on; then the same drop with crossing off, measured where it would cross.
    $on = $null
    foreach ($auto in 1, 0) {
        Get-Dev "/auto?on=$auto" | Out-Null
        Get-Dev "/place?floor=$($k.upper)&x=$cx&y=$cy&feet=$(F ($k.upperFloor + 0.3))&bearing=$(Bearing $rx $ry $cx $cy)&pitch=-60&hold=1" | Out-Null
        Get-Dev "/shot?name=x&frames=70" | Out-Null
        Get-Dev "/place?floor=$($k.upper)&x=$cx&y=$cy&feet=$(F ($k.upperFloor + 0.3))&bearing=$(Bearing $rx $ry $cx $cy)&pitch=-60" | Out-Null
        $w = Get-Dev "/walk?speed=0&seconds=4&crossings=1&marks=$(if ($auto -eq 0) { F $k.cross } else { '' })&name=$n-drop$(if ($auto -eq 0) { '-off' } else { '' })"
        $x = $w.crossings | Select-Object -First 1
        if ($x -and $auto -eq 1) {
            $on = $x
            Note "drop: $($x.crossing); frame before it differs $(F $x.beforeCrossing.meanDifference) ($($x.beforeCrossing.pixelsDiffering)), across it $(F $x.acrossCrossing.meanDifference) ($($x.acrossCrossing.pixelsDiffering)); pictures $($x.pictures)"
        } elseif ($x) {
            Note "same drop, crossing off: frame before that height differs $(F $x.beforeIt.meanDifference) ($($x.beforeIt.pixelsDiffering)), across it $(F $x.acrossIt.meanDifference) ($($x.acrossIt.pixelsDiffering)); pictures $($x.pictures)"
            if ($on) {
                # The frame after the crossing against the frame at the same height that did not cross.
                $same = Get-Dev "/diff?a=$n-drop-c1-2&b=$n-drop-off-m1-2"
                Note "drop, crossing against not crossing, frame after: $(F $same.meanDifference) ($($same.pixelsDiffering)); eye at $($on.frames[2]) and $($x.frames[2])"
            }
        } else { $fails++; Note "FAIL: drop with crossing $(if ($auto) { 'on' } else { 'off' }): nothing measured; ended $($w.end)" }
    }
    Get-Dev '/auto?on=1' | Out-Null
    # A fall: walk off the rim into the hole, crossing on; then the same walk with crossing off, measured where it would cross.
    $dx = F ($cx - $rx); $dy = F ($cy - $ry)
    Get-Dev "/place?floor=$($k.upper)&x=$rx&y=$ry&bearing=$(Bearing $rx $ry $cx $cy)&pitch=-20" | Out-Null
    Get-Dev "/shot?name=$n-fall-start&frames=70" | Out-Null
    $w = Get-Dev "/walk?dx=$dx&dy=$dy&speed=0.03&seconds=6&crossings=1&name=$n-fall"
    Get-Dev "/shot?name=$n-fall-landed&frames=120" | Out-Null
    $after = Get-Dev '/status'
    $x = $w.crossings | Select-Object -First 1
    if ($x) {
        Note "fall: $($x.crossing); frame before it differs $(F $x.beforeCrossing.meanDifference) ($($x.beforeCrossing.pixelsDiffering)), across it $(F $x.acrossCrossing.meanDifference) ($($x.acrossCrossing.pixelsDiffering)); pictures $($x.pictures)"
    } else { $fails++; Note "FAIL: no crossing on the fall; ended $($w.end)" }
    # Landed in the floor below, standing (walking on while falling may carry the player onto an open square
    # beside the landing, higher than it but still in the floor below).
    $landed = ($after.floor -eq $k.lower) -and ($after.feet -lt $k.cross) -and ([Math]::Abs($after.moving[2]) -lt 0.001)
    Note "landed: floor $($after.floor), feet $(F $after.feet) (the landing is at $(F $k.lowerFloor)), standing $([Math]::Abs($after.moving[2]) -lt 0.001); picture $n-fall-landed $(if ($landed) { 'ok' } else { 'FAIL' })"
    if (-not $landed) { $fails++ }
    Get-Dev '/auto?on=0' | Out-Null
    Get-Dev "/place?floor=$($k.upper)&x=$rx&y=$ry&bearing=$(Bearing $rx $ry $cx $cy)&pitch=-20" | Out-Null
    Get-Dev "/shot?name=$n-nofall-start&frames=70" | Out-Null
    $w0 = Get-Dev "/walk?dx=$dx&dy=$dy&speed=0.03&seconds=3&marks=$(F $k.cross)&name=$n-nofall"
    Get-Dev '/auto?on=1' | Out-Null
    $mk = $w0.crossings | Where-Object { $_.passedHeight -ne $null } | Select-Object -First 1
    if ($mk) {
        Note "same fall, crossing off: frame before that height differs $(F $mk.beforeIt.meanDifference) ($($mk.beforeIt.pixelsDiffering)), across it $(F $mk.acrossIt.meanDifference) ($($mk.acrossIt.pixelsDiffering)); pictures $($mk.pictures)"
    } else { Note "same fall, crossing off: $($w0 | ConvertTo-Json -Compress -Depth 5)" }
}

if (-not $NoDescent) {
    Note '--- walk from the start to the bottom floor, through every link'
    Get-Dev "/place?floor=A&x=$($d.start[0])&y=$($d.start[1])&bearing=0&pitch=0" | Out-Null
    Get-Dev '/shot?name=x&frames=30' | Out-Null
    $crossed = 0
    $placed = 0
    foreach ($k in $links) {
        $rx = $k.rim[0] + 0.5; $ry = $k.rim[1] + 0.5
        $g = Get-Dev "/goto?x=$rx&y=$ry&speed=0.12&seconds=100"
        if (-not $g.arrived) {
            # The way on is up out of water or a ledge the walker can't climb (it doesn't swim or jump): stand the
            # player at the rim instead, and say so. The crossing below is still a real fall.
            $placed++
            Note "could not walk to the rim of the hole from $($k.upper) to $($k.lower) ($($g.error), $($g.player)): placed there"
            Get-Dev "/place?floor=$($k.upper)&x=$rx&y=$ry&bearing=$(Bearing $rx $ry $k.centre[0] $k.centre[1])&pitch=0" | Out-Null
            Get-Dev '/shot?name=x&frames=30' | Out-Null
        }
        $st = Get-Dev '/status'
        if ($st.floor -ne $k.upper) { $fails++; Note "FAIL: walking to the rim ended in floor $($st.floor)"; break }
        $w = Get-Dev "/walk?dx=$(F ($k.centre[0] - $rx))&dy=$(F ($k.centre[1] - $ry))&speed=0.03&seconds=6&crossings=1&name=$tag-descent-$($k.upper)$($k.lower)"
        Get-Dev '/shot?name=x&frames=120' | Out-Null
        $st = Get-Dev '/status'
        $crossed += @($w.crossings).Count
        $ok = $st.floor -eq $k.lower
        if (-not $ok) { $fails++ }
        Note "$($k.upper) to $($k.lower): $(if ($g.arrived) { "walked to the rim in $(F $g.seconds) s ($($g.replans) times round something)" } else { 'placed at the rim' }), fell, crossing: $(@($w.crossings)[0].crossing); now floor $($st.floor), feet $(F $st.feet) $(if ($ok) { 'ok' } else { 'FAIL' })"
        if (-not $ok) { break }
    }
    Note "descent: $crossed crossings of $($links.Count) links, walked to $($links.Count - $placed) of the rims and placed at $placed; total crossings on the player $((Get-Dev '/status').crossings)"
}

# Frame rate, at the first hole's rim looking down, with the cut, without, and with no other floor drawn. The
# monsters, taken out for the pictures, are put back first: their turns and their drawing are part of a frame.
Get-Dev '/monsters?on=1' | Out-Null
if ($links.Count -gt 0) {
    $k = $links[0]; $rx = $k.rim[0] + 0.5; $ry = $k.rim[1] + 0.5
    Get-Dev "/place?floor=$($k.upper)&x=$rx&y=$ry&bearing=$(Bearing $rx $ry $k.centre[0] $k.centre[1])&pitch=-30&hold=1" | Out-Null
    Get-Dev '/limit?fps=0' | Out-Null
    foreach ($case in @(@('near links only', '/cut?on=1', '/other?on=1'), @('every piece in view', '/cut?on=0', '/other?on=1'), @('no other floor', '/cut?on=1', '/other?on=0'))) {
        Get-Dev $case[1] | Out-Null; Get-Dev $case[2] | Out-Null
        Get-Dev '/shot?name=x&frames=60' | Out-Null
        $r = Get-Dev '/fps?seconds=4'
        Note "frame rate, $($case[0]): $(F $r.fps) a second ($(F $r.averageMs) ms, slowest $(F $r.slowestMs) ms); other floors $($r.otherFloors), $($r.otherFloorPieces) pieces, $(F $r.otherFloorCpuMs) ms to draw them"
    }
    Get-Dev '/cut?on=1' | Out-Null; Get-Dev '/other?on=1' | Out-Null; Get-Dev '/limit?fps=60' | Out-Null
    Note "other Java programs running beside this test: $others"
}
$d2 = (Get-Dev '/dungeon')
Note "memory in use at the end: $(F $d2.memoryUsedMb) MB"
if (-not $KeepRunning) { & (Join-Path $tools 'stop-test.ps1') | Out-Null }
$errors = @(Select-String -Path $log, (Join-Path $test 'game-errors.log') -Pattern 'Exception|a frame failed' -ErrorAction SilentlyContinue)
Note "exceptions in the game's output: $($errors.Count)"
$errors | Select-Object -First 5 | ForEach-Object { Note "  $($_.Line)" }
Note "failures: $fails"
exit $(if ($fails -eq 0) { 0 } else { 1 })
