# Proves the pit (DELVERFLOORS_LEVEL=pit): starts the test game with it (in save slot 2, emptied first), saves a map of
# every floor, checks its tiles (getting about from the start, drops and their ways back up, the split between every
# two floors), measures the light round every rim and down every path, takes a tour of pictures (the rim down, across
# and up on every floor, the shaft from the top and from the bottom, along each path, the first view out of the
# start's tunnel, rooms of the ring and their windows), holds the eye still across forced crossings (crossing off),
# walks down each path with crossing on, again on (the noise), and off, measures the frame rate with the monsters in,
# saves the game, starts it again from the save and checks the pit again; then stops the game.
# Pictures and pit<Seed>-<Floors>-results.txt go to test\shots. Look at every picture.
#
#   .\tools\test-pit.ps1 -Seed 1 -Floors 8
#   .\tools\test-pit.ps1 -Seed 7 -Floors 5 -NoTour
#   .\tools\test-pit.ps1 -Seed 3 -Repeat          # builds the same pit twice and compares their fingerprints
#   .\tools\test-pit.ps1 -Sweep                   # many seeds and sizes: the tile checks and exceptions only
param(
    [string]$Seed = '1',
    [int]$Floors = 8,
    [int]$Port = 47830,
    [int]$Slot = 2,
    [switch]$NoTour,
    [switch]$NoSave,
    [switch]$Repeat,
    [switch]$Sweep,
    [string[]]$SweepRuns = @('1:8', '2:8', '3:8', '4:8', '5:8', '6:8', '7:8', '8:8', '9:8', '10:8',
        '11:1', '12:1', '13:2', '14:2', '15:2', '16:3', '17:3', '18:3', '19:4', '20:4', '21:4', '22:5', '23:6', '24:7',
        '25:12', '26:12', '27:16'),
    [switch]$KeepRunning
)
$ErrorActionPreference = 'Stop'
$tools = $PSScriptRoot
$test = (Resolve-Path (Join-Path $tools '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
$tag = if ($Sweep) { 'pit-sweep' } else { "pit$Seed-$Floors" }
$results = Join-Path $shots "$tag-results.txt"
# Pictures of this seed and size from an earlier run go, so every picture left is from this one (a window or a walk
# that is not made this time leaves no old picture behind to be looked at by mistake).
if (-not $Sweep) { Get-ChildItem $shots -Filter "$tag-*.png" | Remove-Item -Confirm:$false }
$u ="http://127.0.0.1:$Port"
$log = Join-Path $test 'game.log'
function Get-Dev([string]$path) {
    try { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 600).Content | ConvertFrom-Json }
    catch {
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
# The share of pixels differing, written by /diff as "1.234%": as a fraction.
function Share($v) { if ($v -eq $null) { return 0.0 }; [double]::Parse("$v".TrimEnd('%'), [Globalization.CultureInfo]::InvariantCulture) / 100 }
function Sum($a) { [double](($a | Measure-Object -Sum).Sum) }
function Bearing($fromX, $fromY, $toX, $toY) { F ([Math]::Atan2($toY - $fromY, $toX - $fromX) * 180 / [Math]::PI) }
# How far the eye moved between two of /walk's frames, "(x, y, feet z, floor C)" each, local to their floors (the same
# local place is one above another, so a crossing itself moves it nothing).
function Eye-Local([string]$a) {
    $v = @([regex]::Matches($a, '-?[0-9]+\.[0-9]+') | ForEach-Object { [double]::Parse($_.Value, [Globalization.CultureInfo]::InvariantCulture) })
    $m = [regex]::Match($a, 'floor ([A-Z])')
    if ($v.Count -lt 3 -or -not $m.Success) { return $null }
    $fl = $p.floorList | Where-Object { $_.floor -eq $m.Groups[1].Value } | Select-Object -First 1
    @(($v[0] - [double]$fl.origin[0]), ($v[1] - [double]$fl.origin[1]), $v[2])
}
function Eye-Move([string]$a, [string]$b) {
    $pa = Eye-Local $a; $pb = Eye-Local $b
    if ($null -eq $pa -or $null -eq $pb) { return 0.0 }
    [Math]::Sqrt([Math]::Pow($pb[0] - $pa[0], 2) + [Math]::Pow($pb[1] - $pa[1], 2) + [Math]::Pow($pb[2] - $pa[2], 2))
}
# A screen over the game (a level up, when a monster dies somewhere and the player is given its experience) pauses the
# game and hides the view: take it away before every picture and walk, and note it.
function Clear-Screens {
    $o = Get-Dev '/overlays?clear=1'
    if ($o.cleared) { Note "took away a screen over the game: $($o.shown)" }
}
function Shot([string]$name, [int]$frames = 70) { Clear-Screens; Get-Dev "/shot?name=$tag-$name&frames=$frames" | Out-Null; $script:pictures += "$tag-$name" }
function Fail([string]$text) { $script:fails++; Note "FAIL: $text" }
$fails = 0
$pictures = @()

# The save slot the proof plays in: the test copy's own, emptied, so a new pit is made (and the save comes back to it).
function Clear-Slot([int]$s) {
    $saves = Join-Path $test 'game\save'
    $dir = Join-Path $saves "$s"
    if (-not $dir.StartsWith($saves)) { throw "not the test copy's save folder: $dir" }
    if (Test-Path $dir) { Remove-Item -Recurse -Force -LiteralPath $dir }
    # The player with the game's starting kit, whatever was run in the slot before: with no such file the hand is empty, and the
    # fight at the end has nothing to strike with.
    New-Item -ItemType Directory -Force $saves | Out-Null
    [IO.File]::WriteAllText((Join-Path $saves "game_$s.dat"), "{`n`"sawTutorial`": true`n}")
}
# Starts the game with the pit and waits until it is up and faded in; returns the line that says it is up.
function Start-Pit([string]$s, [int]$n, [int]$slot) {
    & (Join-Path $tools 'run-test.ps1') -Port $Port -Level pit -Floors $n -Seed $s -Slot $slot | Out-Null
    $waited = 0
    while ($waited -lt 400) {
        Start-Sleep 2; $waited += 2
        if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up|the saved tower is back|a frame failed' -Quiet)) { break }
    }
    # The game fades in from black for about 15 seconds; wait until it says the fade is done.
    for ($i = 0; $i -lt 80; $i++) {
        try { if ((Get-Dev '/layout').fade -le 0) { break } } catch { }
        Start-Sleep -Milliseconds 500
    }
    Get-Dev '/limit?fps=60' | Out-Null
    Clear-Screens
    (Select-String -Path $log -Pattern 'the tower is up|the saved tower is back' | Select-Object -Last 1).Line
}
function Stop-Pit { & (Join-Path $tools 'stop-test.ps1') | Out-Null }
function Get-Exceptions {
    @(Select-String -Path $log, (Join-Path $test 'game-errors.log') -Pattern 'Exception|a frame failed' -ErrorAction SilentlyContinue)
}
# Start-up, all of it: the pit made, the game setting it going, and the first frame drawn (the pieces built).
function Get-Startup($p) {
    $first = (Get-Dev '/layout').firstFrameMs
    [pscustomobject]@{ all = $p.shapeMs + $p.ringMs + $p.finishMs + $p.joinMs + $p.initMs + $first; first = $first }
}
# The checks on the tiles that must hold, as failures; returns a line of figures.
function Test-Tiles($c, [int]$n, [string]$where) {
    $line = ("getting about from the start ($($c.start)): squares per floor $($c.nodes -join ' '); reached $($c.reached -join ' '); " +
        "reached and back $($c.returned -join ' '); walked there and back with no drop $($c.walkedBothWays -join ' '); " +
        "reached with no way back walking $($c.stuck -join ' '), even with the game's jump $($c.stuckEvenJumping -join ' '); " +
        "middle squares meant for walking not reached $($c.middleUnreachedWalkable -join ' '), reached but not walked both ways $($c.middleNotWalkedBothWays -join ' '); " +
        "drops $($c.drops), landings $($c.landings) (no way up $($c.landingsWithNoWayUp)); squares under the shaft a fall can end on $($c.landingsUnderShaft) " +
        "(no way up $($c.underShaftNoWayUpEvenJumping)); splits open on one side $($c.splitOpenOneSide -join ' '), air beyond its band $($c.splitAirBeyondBand -join ' '); " +
        "squares with solid things $($c.squaresWithSolidThings), ladder squares $($c.ladderSquares); reached only with a jump $($c.reachedOnlyByJumping -join ' '); " +
        "the orb at $($c.orbPlace) walked to and back $($c.orbWalkedBothWays); the way out at $($c.exitPlace), a door $($c.exitIsDoor), walked to and back $($c.exitWalkedBothWays), $($c.exitFromStart) squares from the start")
    if ($c.error) { Fail "$($where)the tile checks: $($c.error)"; return $line }
    if ($c.floorsReached -ne $n) { Fail "$($where)only $($c.floorsReached) floors reached" }
    if ((Sum $c.middleNotWalkedBothWays) -gt 0) { Fail "$($where)a floor cut in two: squares of the rim or paths reached only by a drop: $(($c.middleNotWalkedBothWaysAt | Select-Object -First 8) -join '; ')" }
    if ((Sum $c.middleUnreachedWalkable) -gt 0) { Fail "$($where)squares of the rim or paths not reached: $(($c.middleUnreachedWalkableAt | Select-Object -First 8) -join '; ')" }
    if ((Sum $c.stuckInMiddle) -gt 0) { Fail "$($where)squares in the middle reached with no way back: $(($c.stuckInMiddleAt | Select-Object -First 8) -join '; ')" }
    # A square of the ring reached with no way back even with a jump: stuck for good (a jump is the only way out of
    # some sunken places; the check below fails those that need it too).
    if ((Sum $c.stuckEvenJumping) -gt 0) { Fail "$($where)squares of the ring with no way back: $($c.stuckEvenJumping -join ' '), for example $(($c.stuckEvenJumpingAt | Select-Object -First 6) -join '; ')" }
    if ($c.landingsWithNoWayUp -gt 0) { Fail "$($where)landings with no way up: $($c.badLandings -join '; ')" }
    if ($c.underShaftNoWayUpEvenJumping -gt 0) { Fail "$($where)squares under the shaft a fall can end on with no way up: $($c.underShaftNoWayUpAt -join '; ')" }
    if ((Sum $c.splitFloorsDifferAboveCrossing) -gt 0) { Fail "$($where)the two parts' floors differ above the crossing height at a split: $($c.splitFloorsDifferAboveCrossing -join ' ')" }
    # Reached walking but with no way back walking (a water channel left only by a jump): a player who does not
    # think to jump is stuck. A few squares are let by (a sunken corner under a slanted wall).
    $oneWay = @($c.stuck | Where-Object { [int]$_ -gt 6 })
    if ($oneWay.Count -gt 0) { Fail "$($where)squares reached with no way back walking: $($c.stuck -join ' '), for example $(($c.stuckAt | Select-Object -First 6) -join '; ')" }
    if ((Sum $c.splitOpenOneSide) + (Sum $c.splitAirBeyondBand) -gt 0) { Fail "$($where)the splits: $(($c.splitAt | Select-Object -First 8) -join '; ')" }
    # The goal and the way out (Escape): the orb's square on the bottom floor and the square before the exit door by
    # the start, each walked to from the start and back with no drop.
    if (-not $c.orbPlace) { Fail "$($where)no orb" } elseif (-not $c.orbWalkedBothWays) { Fail "$($where)the orb at $($c.orbPlace) is not walked to from the start and back" }
    if (-not $c.exitPlace) { Fail "$($where)no way out" } else {
        if (-not $c.exitIsDoor) { Fail "$($where)the way out at $($c.exitPlace) is not the game's exit door" }
        if (-not $c.exitWalkedBothWays) { Fail "$($where)the way out at $($c.exitPlace) is not walked to from the start and back" }
        if ([double]$c.exitFromStart -gt 8) { Fail "$($where)the way out is $($c.exitFromStart) squares from the start" }
    }
    return $line
}
# The pit's own notes that are faults.
function Test-Notes($p, [string]$where) {
    foreach ($n in @($p.notes)) {
        if ($n -match 'no piece at all|no way open towards the shaft|no doors|could not|was not walked|no way onto the shaft for the start|no room for a fire|used twice|beside a fall of two floors|NO place for the orb|NO square near the start') { Fail "$($where)the pit says: $n" } else { Note "note: $n" }
    }
}

Set-Content -Path $results -Value "The pit, $(if ($Sweep) { 'sweep' } else { "seed $Seed, $Floors floors" }) ($(Get-Date -Format s))"

# ------------------------------------------------------------------------------------------ the sweep
if ($Sweep) {
    foreach ($run in $SweepRuns) {
        $s, $n = $run -split ':'
        Clear-Slot $Slot
        $up = Start-Pit $s ([int]$n) $Slot
        $p = Get-Dev '/pit'
        if ($p.error) { Fail "seed $s, $n floors: no pit ($($p.error))"; Stop-Pit; continue }
        $st = Get-Startup $p
        $c = Get-Dev '/pitcheck'
        $before = $fails
        $line = Test-Tiles $c ([int]$n) "seed $s, $n floors: "
        Test-Notes $p "seed $s, $n floors: "
        Stop-Pit
        $errors = Get-Exceptions
        if ($errors.Count -gt 0) { Fail "seed $s, $n floors: $($errors.Count) exception lines: $($errors[0].Line)" }
        Note ("seed $s, $n floors: size $($p.size -join 'x'), start-up $(F $st.all) ms (first frame $(F $st.first)), things $($p.things); " +
            "$line; $(if ($fails -eq $before) { 'ok' } else { 'FAILED' })")
    }
    Note "failures: $fails"
    exit $(if ($fails -eq 0) { 0 } else { 1 })
}

# ------------------------------------------------------------------------------------------ the same pit twice
if ($Repeat) {
    $prints = @()
    foreach ($time in 1, 2) {
        Clear-Slot $Slot
        Start-Pit $Seed $Floors $Slot | Out-Null
        $p = Get-Dev '/pit'
        $prints += , (($p.fingerprints | ForEach-Object { "$($_.middle)/$($_.ring)/$($_.things)" }) -join '; ')
        Get-Dev "/pitthings?name=$tag-things-$time" | Out-Null
        Stop-Pit
    }
    # What differs among the top two floors' things, if anything.
    $one = Get-Content (Join-Path $shots "$tag-things-1.txt"); $two = Get-Content (Join-Path $shots "$tag-things-2.txt")
    $differ = @(Compare-Object $one $two)
    Note "the top two floors' things: $($one.Count) and $($two.Count), $($differ.Count) lines differ"
    $differ | Select-Object -First 12 | ForEach-Object { Note "  $($_.SideIndicator) $($_.InputObject)" }
    Note "first build:  $($prints[0])"
    Note "second build: $($prints[1])"
    if ($prints[0] -ne $prints[1]) { Fail 'the same seed made a different pit' } else { Note 'the same seed made the same pit (tiles of the middle and the ring with slopes, ceilings and textures; every thing, what it is and where)' }
    Note "failures: $fails"
    exit $(if ($fails -eq 0) { 0 } else { 1 })
}

# ------------------------------------------------------------------------------------------ the full proof
$others = @(Get-Process -Name java, javaw -ErrorAction SilentlyContinue).Count
Clear-Slot $Slot
Start-Pit $Seed $Floors $Slot | Out-Null
Select-String -Path $log -Pattern 'Delver Floors\] (making|floor [A-Z]:|the pit|the tower is up)' | ForEach-Object { Note $_.Line }

# What it is, and its map.
$p = Get-Dev '/pit'
if ($p.error) { Fail "no pit: $($p.error)"; if (-not $KeepRunning) { Stop-Pit }; exit 1 }
# The player's experience at the start: the player never attacks until the fight near the end, so it must not change
# before then, whatever the monsters do to each other, traps do to them, or falls.
$exp0 = Get-Dev '/exp'
# No monster waits at a way's end: none within 7 squares of the head of a way down (on its floor) or of the foot of a
# way from above (on the floor below) as the level starts. (They move from the first frame, so a few squares' walk
# since is allowed for: a monster nearer than 5 is a failure.)
$names = @($p.floorList | ForEach-Object { $_.floor })
$ends = @()
for ($k = 0; $k -lt $Floors - 1; $k++) {
    $f = $p.floorList[$k]
    if (-not $f.path) { continue }
    $ends += [pscustomobject]@{ floor = $f.floor; x = [double]$f.path.top[0]; y = [double]$f.path.top[1]; what = "the head of the way down from $($f.floor)" }
    $ends += [pscustomobject]@{ floor = $names[$k + 1]; x = [double]$f.path.bottom[0]; y = [double]$f.path.bottom[1]; what = "the foot of the way down from $($f.floor)" }
}
$th0 = Get-Dev '/things'
$nearEnds = 0; $nearest = 99.0
foreach ($m in @($th0.things | Where-Object { $_.kind -ne 'Player' -and $null -ne $_.hp })) {
    foreach ($e in $ends) {
        if ($m.floor -ne $e.floor) { continue }
        $d = [Math]::Sqrt([Math]::Pow([double]$m.local[0] - $e.x, 2) + [Math]::Pow([double]$m.local[1] - $e.y, 2))
        $nearest = [Math]::Min($nearest, $d)
        if ($d -lt 7) { $nearEnds++; Note "  a monster ($($m.id)) $(F $d) squares from $($e.what), on $($m.floor) ($(F $m.local[0]), $(F $m.local[1]))" }
        if ($d -lt 5) { Fail "a monster ($($m.id)) at the start $(F $d) squares from $($e.what)" }
    }
}
Note "monsters at the start within 7 squares of a way's end: $nearEnds (the nearest $(F $nearest)); taken out when built: $(($p.floorList | Measure-Object -Property monstersByEnds -Sum).Sum)"
Get-Dev "/pitmap?name=$tag-map&scale=4" | Out-Null
$pictures += "$tag-map"
$st = Get-Startup $p
Note ("size $($p.size -join ' by ') squares, $($p.pieces) pieces of the map, $($p.things) things; shaped $($p.shapeMs) ms, rings $($p.ringMs) ms, " +
    "finished $($p.finishMs) ms, joined $($p.joinMs) ms, set going $($p.initMs) ms, first frame $(F $st.first) ms: $(F $st.all) ms in all; " +
    "memory $(F $p.memoryUsedMb) MB; lights copied across splits $($p.copiedLights); things out of their band taken out $($p.removedOutOfBand); " +
    "fog $($p.fog -join ' to '), drawing distance $($p.viewDistance)")
if ($st.all -gt 20000) { Fail "start-up $(F $st.all) ms is over 20 s" }
foreach ($f in $p.floorList) {
    if ($f.view[0] -lt 0) { Fail "floor $($f.floor) has no place on the rim to look from" }
    Note ("floor $($f.floor): $($f.name), walk at $(F $f.walk), band $(F $f.bandLow) to $(F $f.bandHigh), shaft $(F $f.shaft); " +
        "$($f.handmade) hand-made pieces, $($f.madeUp) made-up rooms, $(@($f.exits).Count) ways onto the rim (kinds $($f.exitKinds): 0 arch, 1 gap, 2 crawl, 3 double), $($f.windows) openings onto the rim; way down a $(if ($f.stair) { 'stair' } else { 'slope' }), rim broken $($f.rimBroken), $($f.posts) standing stones, trail $($f.trail) squares, fire at the place to rest $($f.restFire); $($f.pillars) pillars, " +
        "$($f.boulders) boulders, $($f.lips) lip squares, $(@($f.pools).Count) pools of light, $($f.pathTorches) torches along paths; " +
        "$($f.clampedTiles) tiles clamped, $($f.pitsFilled) pits filled, $($f.raisedOutOfOneWay) squares raised out of one-way places, $($f.pocketsFilled) rim squares out of reach made boulders; " +
        "$($f.monsters) monsters, $($f.items) items, $($f.lights) lights")
}
Note ("fingerprints: " + (($p.fingerprints | ForEach-Object { "$($_.middle)/$($_.ring)/$($_.things)" }) -join '; '))
Test-Notes $p ''

# The checks on the tiles.
$c = Get-Dev '/pitcheck'
Note (Test-Tiles $c $Floors '')
# Floors of squares open across a split that differ: always below the split, where the floor above's part is cut
# away by its band (the floor above's copy of a path's lower part is clamped CLAMP under the split), so never drawn.
Note "floors under a split that differ between the two parts (below the split, cut away, never drawn): $($c.splitFloorsDiffer -join ' ')"

# The light: round every rim and down every path, at graphics detail 3 (the game's own on a computer).
$light = Get-Dev '/pitlight'
foreach ($r in $light.rims) { Note "light round the rim of $($r.floor) (every 20 degrees, 2 squares out): $($r.light -join ' '); under 0.15: $($r.under015)" }
foreach ($r in $light.paths) { Note "light down the path from $($r.from) (7 places): $($r.light -join ' ')" }
Note "light: $($light.places) places, $($light.under015) under 0.15, $($light.over16) over 1.6; graphics detail $($light.detailLevel)"
if ($light.under015 -gt [Math]::Ceiling(0.05 * $light.places)) { Fail "more than one place in twenty is near black: $($light.under015) of $($light.places)" }
if ($light.over16 -gt 0) { Fail "glare at $($light.over16) places" }

Get-Dev '/monsters?on=0' | Out-Null
Clear-Screens
$names = $p.floorList | ForEach-Object { $_.floor }
$top = $p.floorList[0]; $bottom = $p.floorList[$Floors - 1]

if (-not $NoTour) {
    # The first view: at the start, then where the tunnel comes out onto the shaft.
    $sx = $p.start[0]; $sy = $p.start[1]; $sb = [double]$p.startBearing
    Get-Dev "/place?floor=A&x=$sx&y=$sy&bearing=$sb&pitch=0" | Out-Null
    Shot 'first-start'
    $rad = $sb * [Math]::PI / 180
    $mouth = $null
    for ($d = 2; $d -lt 30; $d += 0.5) {
        $mx = $sx + [Math]::Cos($rad) * $d; $my = $sy + [Math]::Sin($rad) * $d
        $r = [Math]::Sqrt(($mx - 34) * ($mx - 34) + ($my - 34) * ($my - 34))
        $edge = $r - $top.shaft
        if ($edge -lt 3.2) { $mouth = @($mx, $my); break }
    }
    if ($mouth) {
        Get-Dev "/place?floor=A&x=$sx&y=$sy&bearing=$sb&pitch=0" | Out-Null
        Get-Dev '/shot?name=x&frames=10' | Out-Null
        Clear-Screens
        $w = Get-Dev "/walk?route=$(F $mouth[0]),$(F $mouth[1])&speed=0.05&seconds=20&name=$tag-x"
        $s0 = Get-Dev '/status'
        Note "walked out of the start's tunnel to ($(F $s0.local[0]), $(F $s0.local[1])) on floor $($s0.floor)"
        Get-Dev "/place?floor=A&x=$(F $s0.local[0])&y=$(F $s0.local[1])&bearing=$sb&pitch=-8" | Out-Null
        Shot 'first-view'
    }
    # Every floor: the rim looking down, across and up.
    foreach ($f in $p.floorList) {
        $vx = $f.view[0]; $vy = $f.view[1]; $vb = $f.view[2]
        foreach ($look in @(@('down', -30), @('across', 0), @('up', 35))) {
            Get-Dev "/place?floor=$($f.floor)&x=$vx&y=$vy&bearing=$vb&pitch=$($look[1])&hold=1" | Out-Null
            Shot "$($f.floor)-rim-$($look[0])"
        }
        # A room of the ring, through the first way onto the rim: looking in from the rim and out from the room.
        $e = @($f.exits)[0]
        if ($e) {
            $ix = $e[0] + 0.5 + 3 * $e[2]; $iy = $e[1] + 0.5 + 3 * $e[3]
            $ox = $e[0] + 0.5 - 3 * $e[2]; $oy = $e[1] + 0.5 - 3 * $e[3]
            Get-Dev "/place?floor=$($f.floor)&x=$ix&y=$iy&bearing=$(Bearing $ix $iy $ox $oy)&pitch=0" | Out-Null
            Shot "$($f.floor)-room"
            Get-Dev "/place?floor=$($f.floor)&x=$ox&y=$oy&bearing=$(Bearing $ox $oy 34 34)&pitch=-10" | Out-Null
            Shot "$($f.floor)-room-out"
        }
        # The first window: from the rim in front of it looking in, and from as far back as the room lets.
        $wn = @($f.windowAt)[0]
        if ($wn) {
            $fx = $wn[0] + 0.5 + 2 * $wn[2]; $fy = $wn[1] + 0.5 + 2 * $wn[3]
            Get-Dev "/place?floor=$($f.floor)&x=$fx&y=$fy&bearing=$(Bearing $fx $fy ($wn[0] + 0.5) ($wn[1] + 0.5))&pitch=8" | Out-Null
            Shot "$($f.floor)-window-from-rim"
        }
    }
    # The shaft straight down from over the top floor's middle, and straight up from the bottom.
    Get-Dev "/place?floor=A&x=34&y=34&feet=$(F ($top.walk + 2.0))&bearing=0&pitch=-89&hold=1" | Out-Null
    Shot 'top-down'
    # (With a spire, from beside its foot, looking up along it.)
    $bx = if ($Floors -ge 4) { 34.5 + 4.5 } else { 34.5 }
    Get-Dev "/place?floor=$($bottom.floor)&x=$bx&y=34.5&bearing=180&pitch=70&hold=1" | Out-Null
    Shot 'bottom-up'
    Get-Dev "/place?floor=$($bottom.floor)&x=$($bottom.view[0])&y=$($bottom.view[1])&bearing=$($bottom.view[2])&pitch=0&hold=1" | Out-Null
    Shot 'bottom-across'
}

# Each path: pictures along it, and a walk down it with crossing on, then (the first path only) on again, the noise
# between two runs alike, then off; and back up.
$k = 0
$walkNoise = $null
$walkCompared = @()
# The head bob off for the walks: a crossing on and the same walk off reach the crossing height at different points of
# its swing, which moved the view by up to 50 pixels between the two frames (seed 1 CD) and nothing else.
Get-Dev '/bob?on=0' | Out-Null
function Walk-Down($f, $lower, $route, $first, $mid, $cross, $run) {
    $auto = if ($run -eq 'off') { 0 } else { 1 }
    Get-Dev "/auto?on=$auto" | Out-Null
    Get-Dev "/place?floor=$($f.floor)&x=$($first[0])&y=$($first[1])&bearing=$(Bearing $first[0] $first[1] $mid[0] $mid[1])&pitch=-10" | Out-Null
    Get-Dev '/shot?name=x&frames=70' | Out-Null
    Clear-Screens
    $n = "$tag-$($f.floor)$lower-walk$(if ($run -ne 'on') { "-$run" } else { '' })"
    Get-Dev "/walk?route=$route&speed=0.05&seconds=$(if ($auto -eq 0) { 25 } else { 60 })&marks=$(if ($auto -eq 0) { F $cross } else { '' })&name=$n"
}
foreach ($f in $p.floorList) {
    if (-not $f.path) { $k++; continue }
    $lower = $names[$k + 1]
    $route = $f.path.route
    $pts = $route -split ';'
    $first = $pts[0] -split ','; $mid = $pts[[int]($pts.Count / 2)] -split ','; $last = $pts[$pts.Count - 1] -split ','
    $back = $pts[$pts.Count - 4] -split ','
    $cross = [double](($f.path.marks -split ',')[1])
    Note "--- path from $($f.floor) to $($lower): $($pts.Count) places, crossing at $(F $cross)"
    if (-not $NoTour) {
        Get-Dev "/place?floor=$($f.floor)&x=$($first[0])&y=$($first[1])&bearing=$(Bearing $first[0] $first[1] $mid[0] $mid[1])&pitch=-12" | Out-Null
        Shot "$($f.floor)$lower-path-top"
        $next = $pts[[int]($pts.Count / 2) + 1] -split ','
        Get-Dev "/place?floor=$($f.floor)&x=$($mid[0])&y=$($mid[1])&bearing=$(Bearing $mid[0] $mid[1] $next[0] $next[1])&pitch=-12" | Out-Null
        Shot "$($f.floor)$lower-path-middle"
        Get-Dev "/place?floor=$lower&x=$($last[0])&y=$($last[1])&bearing=$(Bearing $last[0] $last[1] $back[0] $back[1])&pitch=15" | Out-Null
        Shot "$($f.floor)$lower-path-bottom-up"
    }
    $runs = if ($k -eq 0) { @('on', 'again', 'off') } else { @('on', 'off') }
    foreach ($run in $runs) {
        $auto = if ($run -eq 'off') { 0 } else { 1 }
        Get-Dev "/auto?on=$auto" | Out-Null
        Get-Dev "/place?floor=$($f.floor)&x=$($first[0])&y=$($first[1])&bearing=$(Bearing $first[0] $first[1] $mid[0] $mid[1])&pitch=-10" | Out-Null
        Get-Dev '/shot?name=x&frames=70' | Out-Null
        $n = "$tag-$($f.floor)$lower-walk$(if ($run -ne 'on') { "-$run" } else { '' })"
        # With crossing off the walk ends where the floor above's part ends (its band, clamped): it is measured only
        # where its feet pass the crossing height.
        Clear-Screens
        $w = Get-Dev "/walk?route=$route&speed=0.05&seconds=$(if ($auto -eq 0) { 25 } else { 60 })&marks=$(if ($auto -eq 0) { F $cross } else { '' })&name=$n"
        $s1 = Get-Dev '/status'
        Note "walk down with crossing $(if ($auto) { 'on' } else { 'off' })$(if ($run -eq 'again') { ', again' }): route finished $($w.routeFinished) in $(F $w.seconds) s, crossed $($w.crossed) times"
        if ($w.error) { Fail "the walk down the path from $($f.floor): $($w.error)"; continue }
        if ($auto -eq 1) {
            $x = $w.crossings | Where-Object { $_.crossing -ne $null } | Select-Object -First 1
            if (-not $w.routeFinished) { Fail "the walk down the path from $($f.floor) stopped at $($w.end)" }
            if ($x) {
                Note "  $($x.crossing); frame before it differs $(F $x.beforeCrossing.meanDifference) ($(F (Share $x.beforeCrossing.pixelsDiffering))), across it $(F $x.acrossCrossing.meanDifference) ($(F (Share $x.acrossCrossing.pixelsDiffering))); ended on floor $($s1.floor) at ($(F $s1.local[0]), $(F $s1.local[1])), feet $(F $s1.feet)"
                $pictures += "$n-c1-0", "$n-c1-1", "$n-c1-2"
                if ($run -eq 'on') { $acrossOn = [double]$x.acrossCrossing.meanDifference; $moveOn = Eye-Move $x.frames[1] $x.frames[2]; $beforeOn = [double]$x.beforeCrossing.meanDifference }
            } else { Fail "no crossing walking down the path from $($f.floor); ended $($w.end), on floor $($s1.floor) at ($(F $s1.local[0]), $(F $s1.local[1]))" }
            if ($s1.floor -ne $lower) { Fail "the walk down the path from $($f.floor) ended on floor $($s1.floor), not $lower" }
            if ($run -eq 'again') {
                $walkNoise = Get-Dev "/diff?a=$tag-$($f.floor)$lower-walk-c1-2&b=$n-c1-2"
                Note "  two walks alike, both crossing, frame after the crossing: $(F $walkNoise.meanDifference) ($(F (Share $walkNoise.pixelsDiffering))): the noise"
            }
        } else {
            $mk = $w.crossings | Where-Object { $_.passedHeight -ne $null } | Select-Object -First 1
            if ($mk) {
                Note "  crossing off: frame before that height differs $(F $mk.beforeIt.meanDifference) ($(F (Share $mk.beforeIt.pixelsDiffering))), across it $(F $mk.acrossIt.meanDifference) ($(F (Share $mk.acrossIt.pixelsDiffering)))"
                $pictures += "$n-m1-1", "$n-m1-2"
                $same = Get-Dev "/diff?a=$tag-$($f.floor)$lower-walk-c1-2&b=$n-m1-2"
                Note "  crossing against not crossing, frame after: $(F $same.meanDifference) ($(F (Share $same.pixelsDiffering)))"
                $walkCompared += [pscustomobject]@{ path = "$($f.floor)$lower"; mean = [double]$same.meanDifference; share = (Share $same.pixelsDiffering)
                    acrossOn = $acrossOn; acrossOff = [double]$mk.acrossIt.meanDifference; moveOn = $moveOn; moveOff = (Eye-Move $mk.frames[1] $mk.frames[2])
                    beforeOn = $beforeOn; beforeOff = [double]$mk.beforeIt.meanDifference }
            } else { Fail "same walk, crossing off: the feet did not pass $(F $cross) ($($w.end))" }
        }
    }
    Get-Dev '/auto?on=1' | Out-Null
    # And back up the same path, walking.
    Get-Dev "/place?floor=$lower&x=$($last[0])&y=$($last[1])&bearing=$(Bearing $last[0] $last[1] $back[0] $back[1])&pitch=0" | Out-Null
    Get-Dev '/shot?name=x&frames=30' | Out-Null
    [array]::Reverse($pts)
    Clear-Screens
    $w = Get-Dev "/walk?route=$($pts -join ';')&speed=0.05&seconds=60&name=$tag-$($f.floor)$lower-up"
    $s2 = Get-Dev '/status'
    # The route's last places are on the rim just before the head (a tenth of a radian round): a lip at the rim's edge
    # there can stand on them, so reaching the head itself (within a square and a half of the path's top) is enough.
    $toTop = [Math]::Sqrt([Math]::Pow([double]$s2.local[0] - [double]$f.path.top[0], 2) + [Math]::Pow([double]$s2.local[1] - [double]$f.path.top[1], 2))
    Note "walked back up the path (route finished $($w.routeFinished) in $(F $w.seconds) s): now floor $($s2.floor) at ($(F $s2.local[0]), $(F $s2.local[1])), feet $(F $s2.feet), $(F $toTop) from the path's top"
    if (-not ($s2.floor -eq $f.floor -and ($w.routeFinished -or $toTop -lt 1.5))) { Fail "the walk back up the path from $lower to $($f.floor)" }
    $k++
}
# The walks with crossing on and off. A crossing that shows is a jump between the two frames either side of it. How
# far the eye moves between two frames swings with the frames' pacing (a slow frame moves it further), and the
# picture's change with it, so each jump is taken for the eye's move in that pair: the pass mark is the jump, crossing
# on, at most 1.5 times the jump with crossing off at the same height for the same move (and 1 more, for frames that
# are both all but still). The frames after the crossing in the two runs are compared too, for the record: they fall
# at different places along the walk, so they only say much when far apart.
function Walk-Mark($acrossOff, $moveOff, $moveOn) { 1.5 * $acrossOff * [Math]::Max(0.5, [Math]::Min(2.0, $moveOn / [Math]::Max(0.001, $moveOff))) + 1.0 }
foreach ($wc in $walkCompared) {
    $mark = Walk-Mark $wc.acrossOff $wc.moveOff $wc.moveOn
    Note ("  the walk down $($wc.path): across the crossing $(F $wc.acrossOn) for an eye's move of $(F $wc.moveOn) (the frame before $(F $wc.beforeOn)); " +
        "crossing off $(F $wc.acrossOff) for $(F $wc.moveOff) (before $(F $wc.beforeOff)); per square moved $(F ($wc.acrossOn / [Math]::Max(0.001, $wc.moveOn))) against $(F ($wc.acrossOff / [Math]::Max(0.001, $wc.moveOff))); mark $(F $mark)")
    if ($wc.acrossOn -le $mark) { continue }
    # Once more, both ways: a slow frame (the game's clock then moves further in one frame) makes one jump bigger.
    Note "  the walk down $($wc.path): the jump across the crossing $(F $wc.acrossOn) against $(F $wc.acrossOff) with crossing off: walked again, both ways"
    $f = $p.floorList | Where-Object { "$($_.floor)" -eq "$($wc.path[0])" }
    $pts = $f.path.route -split ';'
    $first = $pts[0] -split ','; $mid = $pts[[int]($pts.Count / 2)] -split ','
    $cross = [double](($f.path.marks -split ',')[1])
    $lower = "$($wc.path[1])"
    $on = Walk-Down $f $lower $f.path.route $first $mid $cross 'on2'
    $off = Walk-Down $f $lower $f.path.route $first $mid $cross 'off'
    Get-Dev '/auto?on=1' | Out-Null
    $xo = $on.crossings | Where-Object { $_.crossing -ne $null } | Select-Object -First 1
    $mo = $off.crossings | Where-Object { $_.passedHeight -ne $null } | Select-Object -First 1
    $a1 = if ($xo) { [double]$xo.acrossCrossing.meanDifference } else { 999 }
    $a0 = if ($mo) { [double]$mo.acrossIt.meanDifference } else { 0 }
    $m1 = if ($xo) { Eye-Move $xo.frames[1] $xo.frames[2] } else { 1 }
    $m0 = if ($mo) { Eye-Move $mo.frames[1] $mo.frames[2] } else { 1 }
    $mark1 = Walk-Mark $a0 $m0 $m1
    Note "  again: across the crossing $(F $a1) for a move of $(F $m1), with crossing off $(F $a0) for $(F $m0); mark $(F $mark1)"
    if ($a1 -gt $mark1) { Fail "the walk down $($wc.path): the jump across the crossing ($(F $wc.acrossOn), again $(F $a1)) is over 1.5 times the jump at the same height with crossing off for the same move ($(F $wc.acrossOff), again $(F $a0))" }
}
Get-Dev '/bob?on=1' | Out-Null
if ($walkCompared.Count -gt 0) {
    $ratio = ($walkCompared | ForEach-Object { ($_.acrossOn / [Math]::Max(0.001, $_.moveOn)) / [Math]::Max(0.1, $_.acrossOff / [Math]::Max(0.001, $_.moveOff)) } | Measure-Object -Maximum).Maximum
    Note "walks: the jump across the crossing against the same jump with crossing off, per square the eye moved, at most $(F $ratio) times (mark 1.5 and 1 more); the frame after the crossing against crossing off, at most $(F (($walkCompared | Measure-Object mean -Maximum).Maximum)) ($(F (($walkCompared | Measure-Object share -Maximum).Maximum))), two walks alike $(if ($walkNoise) { F $walkNoise.meanDifference })"
}

# A slip off each path: standing on it at places down its length, facing the shaft's middle, a walk of 2 squares
# inwards. The lip along its inner side should stop it; a body that does get off may fall to the floor below, never
# further.
Get-Dev '/auto?on=1' | Out-Null
$slips = 0; $slipFalls = 0
$k = 0
foreach ($f in $p.floorList) {
    if (-not $f.path) { $k++; continue }
    $pts = @($f.path.route -split ';'); $half = [int][Math]::Floor($pts.Count / 2)
    foreach ($i in @(4, 7, 10, 13, 16, 19, 22, 25, 28, 31, 34)) {
        if ($i -ge $pts.Count - 2) { continue }
        $c = $pts[$i] -split ','; $x = [double]$c[0]; $y = [double]$c[1]
        $on = if ($i -lt $half) { $f.floor } else { $names[$k + 1] }
        $dx = 34 - $x; $dy = 34 - $y; $len = [Math]::Sqrt($dx * $dx + $dy * $dy); $dx /= $len; $dy /= $len
        Get-Dev "/place?floor=$on&x=$(F $x)&y=$(F $y)&bearing=$(Bearing $x $y 34 34)&pitch=0" | Out-Null
        Get-Dev '/shot?name=x&frames=20' | Out-Null
        $s0 = Get-Dev '/status'
        Get-Dev "/walk?dx=$(F $dx)&dy=$(F $dy)&speed=0.05&seconds=0.67&name=x" | Out-Null
        Get-Dev '/shot?name=x&frames=150' | Out-Null
        $s1 = Get-Dev '/status'
        $kNow = [int][char]"$($s1.floor)" - [int][char]'A'
        $slips++
        if ($kNow -gt $k + 1) {
            $slipFalls++
            Fail "a slip of 2 squares off the path from $($f.floor) at its place $i ($(F $x), $(F $y), on $on, feet $(F $s0.feet)) fell $($kNow - $k) floors, to $($s1.floor) ($(F $s1.local[0]), $(F $s1.local[1]))"
        } elseif ($s0.floor -ne $s1.floor -or [double]$s0.feet - [double]$s1.feet -gt 0.6) {
            Note "  slip at $($f.floor) place $($i): from $on feet $(F $s0.feet) to $($s1.floor) feet $(F $s1.feet)"
        }
    }
    $k++
}
Note "slips of 2 squares off the paths: $slips, of which $slipFalls fell more than one floor"

# A careless step off each way's flat ends, the landings: from the head (on the upper floor) and the foot (on the
# lower), 1.8 squares towards the shaft's middle and 40 degrees either side of it. One floor down at most.
# The monsters held still meanwhile: a blow from one near a landing knocks the player about, which is not a step.
Get-Dev '/freeze?on=1' | Out-Null
$landSteps = 0; $landFalls = 0; $landDrops = 0
for ($k = 0; $k -lt $Floors - 1; $k++) {
    $f = $p.floorList[$k]
    if (-not $f.path) { continue }
    # A little way onto each landing, along the path's middle line (the path's top as /pit gives it can fall on the
    # rim's lip at the square where the path begins, and a step off the top of a lip says nothing).
    $rmid = ([double]$p.rampIn + [double]$p.rampOut) / 2; $a0 = [double]$f.path.start + 0.06; $a1 = [double]$f.path.start + [double]$p.span - 0.06
    $headAt = @((34 + [Math]::Cos($a0) * $rmid), (34 + [Math]::Sin($a0) * $rmid)); $footAt = @((34 + [Math]::Cos($a1) * $rmid), (34 + [Math]::Sin($a1) * $rmid))
    foreach ($end in @(@('head', $headAt, $k, $a0, 1), @('foot', $footAt, ($k + 1), $a1, -1))) {
        $x = [double]$end[1][0]; $y = [double]$end[1][1]; $kf = $end[2]; $on = $names[$kf]
        # Standing on the landing itself, not on its lip: the first place along the path's flat end, out from the
        # middle line, where the feet come to the floor's own height.
        $wk = [double]$p.floorList[$kf].walk
        :find foreach ($du in 0.0, 0.04, 0.08) { foreach ($dr in 0.0, 0.6, 1.1, -0.5) {
            $aa = [double]$end[3] + $end[4] * $du; $tx = 34 + [Math]::Cos($aa) * ($rmid + $dr); $ty = 34 + [Math]::Sin($aa) * ($rmid + $dr)
            # (Put down overlapping a lip's square, the body is lifted onto the lip: its feet are read a few frames on.)
            Get-Dev "/place?floor=$on&x=$(F $tx)&y=$(F $ty)&pitch=0" | Out-Null
            Get-Dev '/shot?name=x&frames=10' | Out-Null
            $sp = Get-Dev '/status'
            if ($sp.floor -eq $on -and [Math]::Abs([double]$sp.feet - $wk) -lt 0.25) { $x = $tx; $y = $ty; break find }
        } }
        $b0 = [double](Bearing $x $y 34 34)
        foreach ($db in -40, 0, 40) {
            $r = ($b0 + $db) * [Math]::PI / 180
            Get-Dev "/place?floor=$on&x=$(F $x)&y=$(F $y)&bearing=$(F ($b0 + $db))&pitch=0" | Out-Null
            Get-Dev '/shot?name=x&frames=20' | Out-Null
            $s0 = Get-Dev '/status'
            Clear-Screens
            Get-Dev "/walk?dx=$(F ([Math]::Cos($r)))&dy=$(F ([Math]::Sin($r)))&speed=0.05&seconds=0.6&name=x" | Out-Null
            Get-Dev '/shot?name=x&frames=150' | Out-Null
            $s1 = Get-Dev '/status'
            $down = ([int][char]"$($s1.floor)" - [int][char]'A') - $kf
            $landSteps++
            if ([double]$s0.feet - [double]$s1.feet -gt 1) { $landDrops++ }
            if ($down -gt 1) {
                $landFalls++
                Fail "a step of 1.8 squares off the $($end[0]) of the path from $($f.floor) at bearing $(F ($b0 + $db)) fell $down floors, to $($s1.floor) ($(F $s1.local[0]), $(F $s1.local[1])), feet $(F $s1.feet)"
            }
        }
    }
}
Note "steps of 1.8 squares off the landings: $landSteps, $landDrops of them dropped more than 1, $landFalls fell more than one floor"

# A walk down each path hugging its inner side: the route pulled in to 11.2 squares from the shaft's middle (the
# inner edge is at $($p.rampIn)). The lip stops it or it reaches the foot; it never falls off.
$edgeFalls = 0
for ($k = 0; $k -lt $Floors - 1; $k++) {
    $f = $p.floorList[$k]
    if (-not $f.path) { continue }
    $pts = @($f.path.route -split ';')
    $in = @(); foreach ($q in $pts) { $c = $q -split ','; $dx = [double]$c[0] - 34; $dy = [double]$c[1] - 34; $l = [Math]::Sqrt($dx * $dx + $dy * $dy); $in += "$(F (34 + $dx / $l * 11.2)),$(F (34 + $dy / $l * 11.2))" }
    $c0 = $pts[0] -split ','; $c2 = $pts[2] -split ','
    Get-Dev "/place?floor=$($f.floor)&x=$($c0[0])&y=$($c0[1])&bearing=$(Bearing $c0[0] $c0[1] $c2[0] $c2[1])&pitch=0" | Out-Null
    Get-Dev '/shot?name=x&frames=20' | Out-Null
    Clear-Screens
    $w = Get-Dev "/walk?route=$(($in[1..($in.Count - 1)]) -join ';')&speed=0.05&seconds=40&name=x"
    Get-Dev '/shot?name=x&frames=90' | Out-Null
    $s = Get-Dev '/status'
    $lowerWalk = [double]$p.floorList[$k + 1].walk
    $kNow = [int][char]"$($s.floor)" - [int][char]'A'
    $fell = $kNow -gt $k + 1 -or $lowerWalk - [double]$s.feet -gt 1
    Note "  hugging the inner side of the path from $($f.floor): route finished $($w.routeFinished), ended on $($s.floor) at ($(F $s.local[0]), $(F $s.local[1])), feet $(F $s.feet)$(if ($fell) { ': FELL' })"
    if ($fell) { $edgeFalls++; Fail "walking down the path from $($f.floor) hugging its inner side fell off: ended on $($s.floor), feet $(F $s.feet)" }
}
Note "walks hugging the paths' inner sides: $($Floors - 1), $edgeFalls fell off"
Get-Dev '/freeze?on=0' | Out-Null

# The eye held still just above each crossing height, in the shaft looking down and then up, and on the path where it
# crosses, looking down it; a forced crossing, with crossing off so the player is not moved straight back; against the
# same picture taken three times with nothing done. The pixels that change across the crossing but in neither pair
# taken with nothing done (nor beside such a pixel: sparks and embers fly) are what a crossing shows: at most 300 (a
# line one pixel wide across the picture is 1280).
Get-Dev '/auto?on=0' | Out-Null
$k = 0
$stillMost = 0; $stillMostAll = 0
$stillLeftOut = 0.0
foreach ($f in $p.floorList) {
    if ($k -ge $Floors - 1) { break }
    $lower = $names[$k + 1]
    $cross = [double](($f.path.marks -split ',')[1])
    $vx = $f.view[0]; $vy = $f.view[1]
    $cx = 34 + ($vx - 34) * 0.35; $cy = 34 + ($vy - 34) * 0.35
    # On the path: where its height is the crossing height, facing on down it.
    $pc = $f.path.crossAt
    $looks = @(
        @('down', "/place?floor=$($f.floor)&x=$(F $cx)&y=$(F $cy)&feet=$(F ($cross + 0.1))&bearing=$(Bearing $cx $cy 34 34)&pitch=-35&hold=1"),
        @('up', "/place?floor=$($f.floor)&x=$(F $cx)&y=$(F $cy)&feet=$(F ($cross + 0.1))&bearing=$(Bearing $cx $cy 34 34)&pitch=45&hold=1"),
        @('path', "/place?floor=$($f.floor)&x=$(F $pc[0])&y=$(F $pc[1])&feet=$(F ($cross + 0.1))&bearing=$(F $pc[2])&pitch=-10&hold=1"))
    foreach ($look in $looks) {
        $s = "$tag-$($f.floor)$lower-still-$($look[0])"
        Get-Dev $look[1] | Out-Null
        Get-Dev '/shot?name=x&frames=70' | Out-Null
        # The game's clock held for the pictures with nothing done and the one after the crossing: torches, fires and
        # sparks stand still, so whatever changes is the crossing's.
        Get-Dev '/clock?scale=0' | Out-Null
        Get-Dev "/shot?name=$s-0&frames=10" | Out-Null
        Get-Dev "/shot?name=$s-0b&frames=30" | Out-Null
        Get-Dev "/shot?name=$s-0c&frames=30" | Out-Null
        Get-Dev "/shot?name=$s-0d&frames=30" | Out-Null
        $x = Get-Dev '/cross?dir=down'
        Get-Dev "/shot?name=$s-1&frames=30" | Out-Null
        Get-Dev '/clock?scale=1' | Out-Null
        $at = Get-Dev '/status'
        $still = Get-Dev "/diff?a=$s-0d&b=$s-1&noise=$s-0,$s-0b,$s-0c,$s-0d"
        $n1 = Get-Dev "/diff?a=$s-0&b=$s-0b"; $n2 = Get-Dev "/diff?a=$s-0c&b=$s-0d"
        $noiseMean = [Math]::Max([double]$n1.meanDifference, [double]$n2.meanDifference)
        $pictures += "$s-0d", "$s-1"
        $stillMost = [Math]::Max($stillMost, [int]$still.changedNotShifted); $stillMostAll = [Math]::Max($stillMostAll, [int]$still.changedNotInNoise)
        Note "still eye at $($f.floor)/$lower $(if ($look[0] -eq 'path') { 'on the path' } else { "looking $($look[0])" }): across the crossing $(F $still.meanDifference) ($(F (Share $still.pixelsDiffering))), $($still.changedNotInNoise) pixels changed in clumps where nothing did with nothing done ($($still.changedNotInNoiseAll) with those alone, $($still.leftOut) of the picture left out as busy); with nothing done $(F $noiseMean); on floor $($at.floor) for the picture after; $($x.crossing)"
        if ($x.crossing -eq $null) { Fail "the forced crossing at $($f.floor) ($($look[0])) did not happen" }
        if ($at.floor -ne $lower) { Fail "the picture after the still crossing at $($f.floor) ($($look[0])) was taken on floor $($at.floor), not $lower" }
        # With the clock held nothing moves, so the busy blocks are few, and thin things (grass on the walls) that move
        # by one pixel across the crossing, from the precision of the numbers placing them far from the map's corner,
        # show: the pixels a one-pixel shift explains are left out of the count that fails.
        if ([int]$still.changedNotShifted -gt 300 -or [double]$still.meanDifference -gt [Math]::Max(0.5, 3 * $noiseMean)) {
            Fail "the still crossing at $($f.floor) ($($look[0])) shows: $($still.changedNotShifted) pixels changed in clumps that no shift of one or two pixels explains ($($still.changedNotInNoise) with those), mean $(F $still.meanDifference)"
        }
        # With the clock held little should be busy: what is left out is not looked at.
        $stillLeftOut = [Math]::Max($stillLeftOut, (Share $still.leftOut))
        if ((Share $still.leftOut) -gt 0.02) { Fail "the still crossing at $($f.floor) ($($look[0])): $($still.leftOut) of the picture left out as busy (more than 2%)" }
    }
    $k++
}
Note "still crossings: at most $stillMost pixels changed in clumps where nothing did with nothing done and no one-pixel shift explains (mark 300; $stillMostAll counting the shifts); at most $(F (100 * $stillLeftOut))% of a picture left out as busy (mark 2%)"
Get-Dev '/auto?on=1' | Out-Null

# Frame rate, with the monsters in: the top rim looking down and across, over the middle looking down, the bottom
# looking up, a middle floor's rim; with the other floors' water on and off.
Get-Dev '/monsters?on=1' | Out-Null
Get-Dev '/limit?fps=0' | Out-Null
$views = @(
    @('top rim looking down', "/place?floor=A&x=$($top.view[0])&y=$($top.view[1])&bearing=$($top.view[2])&pitch=-30&hold=1"),
    @('top rim looking across', "/place?floor=A&x=$($top.view[0])&y=$($top.view[1])&bearing=$($top.view[2])&pitch=0&hold=1"),
    @('over the middle looking down', "/place?floor=A&x=34&y=34&feet=$(F ($top.walk + 2.0))&bearing=0&pitch=-89&hold=1"),
    @('bottom looking up', "/place?floor=$($bottom.floor)&x=$($bottom.view[0])&y=$($bottom.view[1])&bearing=$($bottom.view[2])&pitch=40&hold=1")
)
if ($Floors -gt 2) {
    $mf = $p.floorList[[int](($Floors - 1) / 2)]
    $views += , @("floor $($mf.floor) rim looking across", "/place?floor=$($mf.floor)&x=$($mf.view[0])&y=$($mf.view[1])&bearing=$($mf.view[2])&pitch=0&hold=1")
}
$worst = $null
foreach ($v in $views) {
    Get-Dev $v[1] | Out-Null
    Get-Dev '/shot?name=x&frames=60' | Out-Null
    Clear-Screens
    # Three runs of 3 seconds, the middle one counted: a slow moment from something else on the PC moves one only.
    $runs = @(1..3 | ForEach-Object { Get-Dev '/fps?seconds=3' }) | Sort-Object { [double]$_.fps }
    $r = $runs[1]
    $seen = Get-Dev '/seen'
    Get-Dev '/water?on=0' | Out-Null
    Get-Dev '/shot?name=x&frames=30' | Out-Null
    $r0 = Get-Dev '/fps?seconds=3'
    Get-Dev '/water?on=1' | Out-Null
    Note ("frame rate, $($v[0]): $(F $r.fps) a second ($(F $r.averageMs) ms, slowest $(F $r.slowestMs) ms); other floors $($r.otherFloors), " +
        "$($r.otherFloorPieces) pieces, $(F $r.otherFloorCpuMs) ms to draw them; their things: $($seen.thingsAsked) asked, $($seen.picturesMoved) pictures, " +
        "$(F $seen.ms) ms; without other floors' water $(F $r0.fps); the three runs $(($runs | ForEach-Object { F $_.fps }) -join ', '), slowest frames $(($runs | ForEach-Object { F $_.slowestMs }) -join ', ') ms; Java's collector ran $(Sum ($runs | ForEach-Object { $_.gcRuns })) times ($(Sum ($runs | ForEach-Object { $_.gcMs })) ms), frames over 20 ms $(Sum ($runs | ForEach-Object { $_.framesOver20ms })), of those with a run $(Sum ($runs | ForEach-Object { $_.ofThoseWithGc }))")
    if (-not $worst -or $r.fps -lt $worst.fps) { $worst = [pscustomobject]@{ view = $v[0]; fps = $r.fps } }
}
Get-Dev '/limit?fps=60' | Out-Null
Note "worst frame rate, monsters in: $(F $worst.fps) a second, $($worst.view); other Java programs running beside this test: $others"
if ($worst.fps -lt 200) { Fail "below 200 frames a second at $($worst.view) (the middle of three runs)" }
elseif ($worst.fps -lt 230) { Note "WEAK: below 230 frames a second at $($worst.view)" }

# Experience. The player has not attacked anything yet, so experience must be what it was at the start: a monster
# killed by a trap, a fall or another monster gives none ("Level Up" with no fight). Six more are killed now by
# nobody's blow, as a trap kills: three near the player on their own floor (the game's own turn runs those) and three on
# other floors near the stacked spot (their turns are taken by the mod). Then a fight: the player's swing kills a
# monster in front of them, which must give its experience.
$mf = $p.floorList[[int](($Floors - 1) / 2)]
Get-Dev "/place?floor=$($mf.floor)&x=$($mf.view[0])&y=$($mf.view[1])&bearing=$($mf.view[2])&pitch=0" | Out-Null
$killed = Get-Dev '/exp?kill=6'
Get-Dev '/shot?name=x&frames=180' | Out-Null
Clear-Screens
$exp1 = Get-Dev '/exp'
$deathsAll = Get-Dev '/deaths'
$deaths = @($deathsAll.deaths)
$byNobody = @($deaths | Where-Object { "$($_.id)" -like 'exp-*' })
Note ("monsters killed by nobody's blow: $(@($killed.done).Count) ($((@($killed.done) | ForEach-Object { "$($_.monster) $($_.at)$(if ($_.ownFloor) { ' (the player''s floor)' })" }) -join '; ')); " +
    "$($byNobody.Count) of them dead after 3 s")
Note "monsters that died during the proof: $($deaths.Count), experience given for $(@($deaths | Where-Object { $_.expGiven }).Count) (and $($deathsAll.takenOut) taken out with health left, by the proof)"
$deaths | Select-Object -First 16 | ForEach-Object { Note "  $($_ | ConvertTo-Json -Compress)" }
Note "the player's experience: $($exp0.playerExp) at the start (level $($exp0.playerLevel)), $($exp1.playerExp) now (level $($exp1.playerLevel)), with no attack; experience the holding did not explain $($exp1.unexplainedExp); last rise: $($exp1.lastExpRise)"
if ($exp1.playerExp -ne $exp0.playerExp) { Fail "experience changed with no fight: from $($exp0.playerExp) to $($exp1.playerExp) ($($exp1.lastExpRise))" }
if (@($deaths | Where-Object { $_.expGiven }).Count -gt 0) { Fail "experience given for a death the player did not cause" }
if ($byNobody.Count -lt 4) { Fail "only $($byNobody.Count) of the 6 monsters killed by nobody's blow died: the check above proves little" }
# The fight: a monster put in front of the player, left with 1 health, and the held weapon swung.
# The player turned from the shaft (in front of the view place is the shaft itself) and looking down: the game's sword
# looks for a thing along the eye's line, 0.4 above the eye's height less the eye's drop, so at the eye's level it
# passes over a small monster.
$back = [double]$mf.view[2] + 180
Get-Dev "/place?floor=$($mf.floor)&x=$($mf.view[0])&y=$($mf.view[1])&bearing=$(F $back)&pitch=-30" | Out-Null
Get-Dev '/hold' | Out-Null
$rad = $back * [Math]::PI / 180
$foe = Get-Dev '/exp?tag=foe'
$fx = [double]$mf.view[0] + [Math]::Cos($rad) * 0.9; $fy = [double]$mf.view[1] + [Math]::Sin($rad) * 0.9
Get-Dev "/thing?id=foe&floor=$($mf.floor)&x=$(F $fx)&y=$(F $fy)&freeze=1" | Out-Null
Get-Dev "/exp?id=foe&hp=1" | Out-Null
# A picture of the monster in front before the swing, to look at when the swing misses.
Shot 'fight' 10
Get-Dev '/exp?swing=1' | Out-Null
Get-Dev '/shot?name=x&frames=60' | Out-Null
$foeHit = (Get-Dev '/thing?id=foe').thing
if ($foeHit.hp -gt 0) { Shot 'fight-after' 1 }
Get-Dev '/thing?id=foe&freeze=0' | Out-Null
Get-Dev '/shot?name=x&frames=120' | Out-Null
Clear-Screens
$exp2 = Get-Dev '/exp'
$foeDeath = @((Get-Dev '/deaths').deaths | Where-Object { "$($_.id)" -eq 'foe' })
Note "the fight: $(@($foe.done)[0].monster) (level $(@($foe.done)[0].level)) in front of the player with $($exp2.inHand), health 1, then $($foeHit.hp) after the swing; experience $($exp1.playerExp) to $($exp2.playerExp); its death $(if ($foeDeath) { $foeDeath[0] | ConvertTo-Json -Compress } else { 'not seen' })"
if ($foeHit.hp -gt 0) { Fail "the player's swing did not hurt the monster in front of them (health $($foeHit.hp))" }
elseif ($exp2.playerExp - $exp1.playerExp -ne 3 + [int]@($foe.done)[0].level) { Fail "the player killed a monster of level $(@($foe.done)[0].level) and got $($exp2.playerExp - $exp1.playerExp) experience, not $(3 + [int]@($foe.done)[0].level)" }
# And a monster just past the crossing height on a path, below the player standing just above it: the game's sword
# looks for what it hits where the player really is (Sword.tickAttack), so on the floor above's part. Noted, not failed.
$pf = $p.floorList[0]
if ($pf.path) {
    $pc = $pf.path.crossAt; $pr = [double]$pc[2] * [Math]::PI / 180
    $plx = [double]$pc[0] - [Math]::Cos($pr) * 0.5; $ply = [double]$pc[1] - [Math]::Sin($pr) * 0.5
    $mlx = [double]$pc[0] + [Math]::Cos($pr) * 0.4; $mly = [double]$pc[1] + [Math]::Sin($pr) * 0.4
    Get-Dev "/place?floor=$($pf.floor)&x=$(F $plx)&y=$(F $ply)&bearing=$(F $pc[2])&pitch=-30" | Out-Null
    $foe2 = Get-Dev '/exp?tag=foe2'
    Get-Dev "/thing?id=foe2&floor=$($names[1])&x=$(F $mlx)&y=$(F $mly)&freeze=1" | Out-Null
    Get-Dev '/shot?name=x&frames=10' | Out-Null
    $before = (Get-Dev '/thing?id=foe2').thing
    $me = Get-Dev '/status'
    Get-Dev '/exp?swing=1' | Out-Null
    Get-Dev "/shot?name=$tag-swing-across&frames=60" | Out-Null
    $pictures += "$tag-swing-across"
    $after = (Get-Dev '/thing?id=foe2').thing
    Get-Dev '/thing?id=foe2&freeze=0' | Out-Null
    Note "a swing at a monster just past the crossing height on the path from $($pf.floor): the player on $($me.floor) at feet $(F $me.feet), the monster ($(@($foe2.done)[0].monster)) on $($before.floor) at feet $(F $before.feet), 0.9 squares ahead; its health $($before.hp) before the swing, $($after.hp) after: $(if ($after.hp -lt $before.hp) { 'hurt' } else { 'not hurt' })"
}

# Saving: the game's own save (and the layout beside it), the game closed and started again from the save; the pit
# described again from its seed must fit the level loaded, its tiles check the same, and the pictures are taken again.
if (-not $NoSave) {
    $views = @(@('A', $top), @($bottom.floor, $bottom))
    Get-Dev '/monsters?on=0' | Out-Null
    foreach ($v in $views) {
        Get-Dev "/place?floor=$($v[0])&x=$($v[1].view[0])&y=$($v[1].view[1])&bearing=$($v[1].view[2])&pitch=-20&hold=1" | Out-Null
        Shot "$($v[0])-before-save"
    }
    Get-Dev '/monsters?on=1' | Out-Null
    Get-Dev "/place?floor=A&x=$($top.view[0])&y=$($top.view[1])&bearing=$($top.view[2])&pitch=0" | Out-Null
    Get-Dev '/shot?name=x&frames=30' | Out-Null
    $saved = Get-Dev '/save'
    Note "saved: $($saved | ConvertTo-Json -Compress)"
    $layoutFile = Get-ChildItem (Join-Path $test "game\save\$Slot\delverfloors") -Filter *.txt -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($layoutFile) { Note "the layout saved beside it: $(((Get-Content $layoutFile.FullName) | Where-Object { $_ -match '^(kind|ambient|shownPieces|floors)' }) -join ' | ')" }
    Stop-Pit
    # The game's output is written afresh by the next game: keep this one's exceptions.
    $script:errorsBefore = @(Get-Exceptions)
    $up = Start-Pit $Seed $Floors $Slot
    Note "started again: $up"
    if ($up -notmatch 'saved tower is back') { Fail 'the saved pit did not come back' }
    else {
        $p2 = Get-Dev '/pit'
        if ($p2.error) { Fail "after loading, /pit: $($p2.error)" }
        else {
            $f1 = ($p.fingerprints | ForEach-Object { "$($_.middle)/$($_.ring)" }) -join '; '
            $f2 = ($p2.fingerprints | ForEach-Object { "$($_.middle)/$($_.ring)" }) -join '; '
            if ($f1 -ne $f2) { Fail "the loaded pit's tiles differ from the saved one's: $f2" } else { Note 'the loaded pit has the same tiles as the one saved (middle and ring fingerprints)' }
            $c2 = Get-Dev '/pitcheck'
            Note ("after loading: " + (Test-Tiles $c2 $Floors 'after loading: '))
            Get-Dev '/monsters?on=0' | Out-Null
            foreach ($v in $views) {
                Get-Dev "/place?floor=$($v[0])&x=$($v[1].view[0])&y=$($v[1].view[1])&bearing=$($v[1].view[2])&pitch=-20&hold=1" | Out-Null
                Shot "$($v[0])-after-load"
                $d = Get-Dev "/diff?a=$tag-$($v[0])-before-save&b=$tag-$($v[0])-after-load"
                Note "picture from $($v[0])'s rim, before saving against after loading: $(F $d.meanDifference) ($(F (Share $d.pixelsDiffering))) (things that move have moved)"
            }
            Get-Dev '/monsters?on=1' | Out-Null
        }
    }
}

if (-not $KeepRunning) { Stop-Pit }
$errorsBefore = if ($script:errorsBefore) { $script:errorsBefore } else { @() }
$errors = @($errorsBefore) + @(Get-Exceptions)
Note "exceptions in the game's output: $($errors.Count)"
$errors | Select-Object -First 5 | ForEach-Object { Note "  $($_.Line)" }
if ($errors.Count -gt 0) { $fails++ }
Note "pictures to look at: $(($pictures | Where-Object { $_ -notmatch '-x$' } | Select-Object -Unique) -join ', ')"
Note "failures: $fails"
exit $(if ($fails -eq 0) { 0 } else { 1 })
