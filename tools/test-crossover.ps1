# Runs the proofs of the maze's crossings (Settings.maze 4 and 5, CROSSOVER.md) against a test game started with
# .\tools\run-test.ps1 -Level maze -Settings 'maze=5' [-Seed S -Floors N]: pictures to test\shots (named x-...), the
# figures to the screen and to test\shots\crossover-results.txt. Each floor of the maze is two parts: its upper part
# (2k: the crossings' decks) and its own (2k + 1), one storey, crossing anywhere by height. /crossovers says where
# each crossing and each stair is.
#
# Every crossing is a ramp up, a deck and a ramp down: over a passage (a weave crossing), across a room (a bridge), or
# along a room's wall (a gallery, out through the room's end wall or ending at it with a cache). For each crossing
# named: pictures (up the ramp, on the deck, down off it, what is under it from below and close under it, down the far
# ramp), crossings standing still on each ramp, walks over it (two crossings), under it (none), off the deck (one) and
# down a ramp (one), and the same with crossing off; a gallery's cache is on its deck, and walked to (one crossing) and
# back (one). For each stair from the floors named: down and up
# (two crossings each), still crossings at both, and the same with crossing off. Then the map, the walk from start to
# orb to exit (/goal), and the log.
#
# Parts: crossings, stairs, map, goal (all when left out). The log is always looked at.
#
#   .\tools\test-crossover.ps1                   # every crossing, every stair
#   .\tools\test-crossover.ps1 -Parts map        # only the map: a minute
#   .\tools\test-crossover.ps1 -Most 2           # the first two crossings of each kind only
#   .\tools\test-crossover.ps1 -Caches           # only the galleries that end at their wall with a cache
param([int]$Port = 47830, [int]$Most = 0, [switch]$Caches, [string[]]$Parts = @('crossings', 'stairs', 'map', 'goal'))
$ErrorActionPreference = 'Stop'
$Parts = @($Parts | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })   # powershell -File gives one string
foreach ($part in $Parts) { if ($part -notin 'crossings', 'stairs', 'map', 'goal') { throw "no part $part`: crossings, stairs, map, goal" } }
$u = "http://127.0.0.1:$Port"
$root = Join-Path $PSScriptRoot '..'
$shots = Join-Path $root 'test\shots'
$results = Join-Path $shots 'crossover-results.txt'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content }
function Out-Result($line) {
    Write-Host $line
    for ($try = 0; $try -lt 20; $try++) { try { Add-Content -Path $results -Value $line -ErrorAction Stop; break } catch { Start-Sleep -Milliseconds 100 } }
}
function Num($v) { ([double]$v).ToString('0.###', $inv) }
$script:failed = New-Object System.Collections.Generic.List[string]
function Check($what, $ok) {
    if ($ok) { Out-Result "  ok: $what" } else { Out-Result "  FAILED: $what"; $script:failed.Add($what) }
}
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content -Path $results -Value "Delver Floors crossover proofs, parts $($Parts -join ','), $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date
$logStart = (Get-Content (Join-Path $root 'test\game.log')).Count

$plan = Get-Dev '/crossovers' | ConvertFrom-Json
if ([int]$plan.maze -lt 4) { throw "not a maze laid the fourth way: start it with .\tools\run-test.ps1 -Level maze -Settings 'maze=4'" }
$overs = @($plan.crossings)
if ($Caches) { $overs = @($overs | Where-Object { [int]$_.kind -eq 2 -and -not $_.start -and -not $_.end }) }
if ($overs.Count -eq 0) { throw 'no crossings to prove' }
if ($Most -gt 0) { $overs = @($overs | Group-Object kind | ForEach-Object { $_.Group | Select-Object -First $Most }) }
$kinds = @('weave crossing', 'bridge', 'gallery')
Out-Result "the maze: $($plan.floors) floors, $(@($plan.crossings).Count) crossings, $(@($plan.stairs).Count) stairs; proving $($overs.Count) crossings"
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/god?on=1' | Out-Null
Get-Dev '/monsters?on=0' | Out-Null
Get-Dev '/hold' | Out-Null

# The game fades in from black when it starts: wait for its fade to end, then for two still pictures to be the same.
$c0 = $overs[0]
$a0 = [int]$c0.deckLo + 0.5
Get-Dev "/place?floor=$($c0.upper)&x=$($c0.x + $a0 * $c0.dx + $c0.dy)&y=$($c0.y + $a0 * $c0.dy + $c0.dx)&feet=$($c0.deck)&bearing=0&pitch=0&hold=1" | Out-Null
for ($i = 0; $i -lt 60 -and (Get-Dev '/layout' | ConvertFrom-Json).fade -gt 0; $i++) { Start-Sleep -Milliseconds 500 }
for ($i = 0; $i -lt 30; $i++) {
    Get-Dev '/shot?name=x-fade-a&frames=60' | Out-Null
    Get-Dev '/shot?name=x-fade-b&frames=60' | Out-Null
    $d = Get-Dev '/diff?a=x-fade-a&b=x-fade-b' | ConvertFrom-Json
    if ([double]$d.meanDifference -lt 0.01) { break }
}
Out-Result "faded in: two still pictures a second apart differ by $($d.meanDifference)"

# The same held eye pictured in one part and then, after a forced crossing, in the other; a second picture before
# gives how much a picture differs from itself.
$script:worst = 0.0
function Test-Still($n, $place, $dir) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Get-Dev "/shot?name=$n-before&frames=120" | Out-Null
    Get-Dev "/shot?name=$n-before-again&frames=60" | Out-Null
    $crossing = Get-Dev "/cross?dir=$dir"
    Get-Dev "/shot?name=$n-after&frames=60" | Out-Null
    $same = Get-Dev "/diff?a=$n-before&b=$n-before-again" | ConvertFrom-Json
    $after = Get-Dev "/diff?a=$n-before&b=$n-after" | ConvertFrom-Json
    Out-Result ("still {0}: before again {1} ({2}), after crossing {3} ({4}); {5}" -f $n, $same.meanDifference, $same.pixelsDiffering, $after.meanDifference, $after.pixelsDiffering, $crossing)
    $script:worst = [Math]::Max($script:worst, [double]$after.meanDifference)
    Check "$n crossed" ($crossing -notmatch '"crossing":null')
}

# Walks at 60 frames a second. Each crossing saves the frame two before it, the one before and the one after, and
# measures each step: the crossing's step should be like the one before.
function Walk($name, $place, $how, $want = -1) {
    Get-Dev "/place?$place" | Out-Null
    Get-Dev '/shot?name=x-settle&frames=30' | Out-Null
    $json = Get-Dev "/walk?$how&speed=0.05&name=$name"
    Out-Result "walk $name`: $json"
    $w = $json | ConvertFrom-Json
    foreach ($c in $w.crossings) {
        if ($c.crossing) { Out-Result ("  crossed {0}: across {1} ({2}), before {3} ({4})" -f $c.crossing.Split(':')[0], $c.acrossCrossing.meanDifference, $c.acrossCrossing.pixelsDiffering, $c.beforeCrossing.meanDifference, $c.beforeCrossing.pixelsDiffering) }
        else { Out-Result ("  passed {0}: across {1} ({2}), before {3} ({4})" -f $c.passedHeight, $c.acrossIt.meanDifference, $c.acrossIt.pixelsDiffering, $c.beforeIt.meanDifference, $c.beforeIt.pixelsDiffering) }
    }
    Out-Result "  then: $(Get-Dev '/status')"
    if ($want -ge 0) { Check "$name crossed $want time(s), crossed $($w.crossed)" ([int]$w.crossed -eq $want) }
}
function Picture($name, $place) {
    Get-Dev "/place?$place&hold=1" | Out-Null
    Out-Result "picture $name`: $(Get-Dev "/shot?name=$name&frames=60")"
}

# A crossing's places: t along its run from its middle square, b across (0 and 1 are the run's two squares, so b = 1
# is down its middle), as local x,y.
function At($c, $t, $b) {
    $x = [double]$c.x + $t * [double]$c.dx + $b * [double]$c.dy
    $y = [double]$c.y + $t * [double]$c.dy + $b * [double]$c.dx
    return "x=$(Num $x)&y=$(Num $y)"
}
function Route($c, $t, $b) {
    $x = [double]$c.x + $t * [double]$c.dx + $b * [double]$c.dy
    $y = [double]$c.y + $t * [double]$c.dy + $b * [double]$c.dx
    return "$(Num $x),$(Num $y)"
}

# Along a crossing: whether a place is in its room (between the room's walls), and where its ramps start: on the
# landing outside, or on the room's ground at the foot of a ramp inside it.
function InRoom($c, $a) { return [int]$c.kind -ne 0 -and $a -ge 0 -and $a -le 3 * [int]$c.span - 2 }
function LowEnd($c) { $lo = [int]$c.deckLo - 6; if (InRoom $c ($lo - 1)) { return $lo - 0.5 } else { return $lo - 1.5 } }
function HighEnd($c) { $hi = [int]$c.deckHi + 6; if (InRoom $c ($hi + 1)) { return $hi + 1.5 } else { return $hi + 2.5 } }

$n = 0
foreach ($c in $(if ($Parts -contains 'crossings') { $overs } else { @() })) {
    $p = "x-c$n"; $n++
    $lo = $c.lower; $up = $c.upper
    $kind = [int]$c.kind; $dLo = [int]$c.deckLo; $dHi = [int]$c.deckHi
    $along = if ([int]$c.dx -ne 0) { 0 } else { 90 }
    $across = if ([int]$c.dx -ne 0) { 90 } else { 0 }
    $back = ($along + 180) % 360; $acrossBack = ($across + 180) % 360
    $deck = Num $c.deck; $cross = Num $c.cross
    # The open side of the deck, where a body falls off it: a weave crossing's gap and a bridge's room are on both sides
    # (b below 0 is used), a gallery's room on the side away from its wall.
    $side = if ($kind -eq 2 -and [int]$c.wallSide -lt 0) { 1 } else { -1 }
    $offB = if ($side -gt 0) { 1.7 } else { 0.3 }
    $dx = if ([int]$c.dx -ne 0) { 0 } else { $side }; $dy = if ([int]$c.dx -ne 0) { $side } else { 0 }
    $offBearing = if ($side -gt 0) { $across } else { $acrossBack }
    # Where to stand on the deck and look off it, and where what is under it is seen from: a weave crossing's lower
    # passage, a bridge's room at the middle of its span, a gallery's room by the middle of its deck.
    $mid = if ($kind -eq 0) { 1 } else { [Math]::Max(0, 3 * [Math]::Floor((($dLo + $dHi) / 2) / 3)) }
    if ($kind -ne 0) { $mid = [Math]::Min([Math]::Max($mid, [Math]::Max(0, $dLo)), [Math]::Min($dHi, 3 * [int]$c.span - 2)) }
    $low = LowEnd $c; $high = HighEnd $c
    Out-Result "--- crossing $($n - 1): $($kinds[$kind]), floor $($c.floor) (parts $up and $lo) at $($c.x),$($c.y) going $(if ([int]$c.dx -ne 0) { 'east' } else { 'south' }), deck $dLo to $dHi along; deck $deck, crossing at $cross"
    if ($c.rampLo) { Picture "$p-ramp-up" "floor=$lo&$(At $c $low 1)&bearing=$along&pitch=8" }
    else { Picture "$p-ramp-up" "floor=$lo&$(At $c $high 1)&bearing=$back&pitch=8" }
    Picture "$p-on-deck" "floor=$up&$(At $c ($dLo + 0.5) 1)&feet=$deck&bearing=$along&pitch=-10"
    Picture "$p-deck-gap" "floor=$up&$(At $c ($mid + 0.5) (1 + 0.6 * $side))&feet=$deck&bearing=$offBearing&pitch=-35"
    $below = if ($side -gt 0) { 4.4 } else { -2.4 }; $belowNear = if ($side -gt 0) { 2.6 } else { -1.6 }
    $towards = if ($side -gt 0) { $acrossBack } else { $across }
    Picture "$p-under" "floor=$lo&$(At $c ($mid + 0.5) $below)&bearing=$towards&pitch=12"
    Picture "$p-under-near" "floor=$lo&$(At $c ($mid + 0.5) $belowNear)&bearing=$towards&pitch=35"
    Picture "$p-ramp-down" "floor=$up&$(At $c ($dHi + 0.5) 1)&feet=$deck&bearing=$along&pitch=-10"
    Get-Dev '/auto?on=0' | Out-Null
    if ($c.rampLo) {
        Test-Still "$p-still-near-up" "floor=$lo&$(At $c ($dLo - 3.2) 1)&feet=$cross&bearing=$along&pitch=6" 'up'
        Test-Still "$p-still-near-down" "floor=$up&$(At $c ($dLo - 3.2) 1)&feet=$cross&bearing=$back&pitch=-10" 'down'
    }
    if ($c.rampHi) {
        Test-Still "$p-still-far-up" "floor=$lo&$(At $c ($dHi + 4.2) 1)&feet=$cross&bearing=$back&pitch=6" 'up'
        Test-Still "$p-still-far-down" "floor=$up&$(At $c ($dHi + 4.2) 1)&feet=$cross&bearing=$along&pitch=-10" 'down'
    }
    Get-Dev '/auto?on=1' | Out-Null
    if ($c.rampLo -and $c.rampHi) {
        Walk "$p-over" "floor=$lo&$(At $c $low 1)&bearing=$along&pitch=0" "route=$(Route $c $high 1)&seconds=60" 2
    } else {
        # A gallery that ends at its wall: up its ramp to its deck, short of the cache (walking over it picks it up), and back.
        $near = if ($c.rampLo) { $dHi - 1.5 } else { $dLo + 2.5 }
        $foot = if ($c.rampLo) { $low } else { $high }
        $upB = if ($c.rampLo) { $along } else { $back }; $downB = ($upB + 180) % 360
        Walk "$p-up-to-cache" "floor=$lo&$(At $c $foot 1)&bearing=$upB&pitch=0" "route=$(Route $c $near 1)&seconds=40" 1
        Walk "$p-back-from-cache" "floor=$up&$(At $c $near 1)&feet=$deck&bearing=$downB&pitch=0" "route=$(Route $c $foot 1)&seconds=40" 1
        $cb = if ([int]$c.wallSide -lt 0) { 0 } else { 1 }; $ca = if ($c.rampLo) { $dHi } else { $dLo }
        $cx = [int]$c.x + $ca * [int]$c.dx + $cb * [int]$c.dy; $cy = [int]$c.y + $ca * [int]$c.dy + $cb * [int]$c.dx
        $things = (Get-Dev '/things' | ConvertFrom-Json).things
        $cache = @($things | Where-Object { $_.floor -eq [string][char](65 + [int]$up) -and [Math]::Floor($_.local[0]) -eq $cx -and [Math]::Floor($_.local[1]) -eq $cy })
        Out-Result "  the cache at $cx,$cy`: $(@($cache | ForEach-Object { "$($_.id) ($($_.kind)) feet $($_.feet)" }) -join '; ')"
        Check "$p's cache is on its deck" ($cache.Count -ge 1 -and [Math]::Abs([double]$cache[0].feet - [double]$c.deck) -lt 0.3)
    }
    if ($kind -eq 0) { Walk "$p-under-it" "floor=$lo&$(At $c 1 4.5)&bearing=$acrossBack&pitch=0" "route=$(Route $c 1 -2.5)&seconds=40" 0 }
    else {
        # Across the room under the deck, from its open side to the deck's far edge (a gallery's wall).
        $from = if ($side -gt 0) { 4.5 } else { -2.5 }; $to = if ([int]$c.kind -eq 1) { 3.5 } else { 0.5 }
        $toB = if ($side -gt 0) { $acrossBack } else { $across }
        Walk "$p-under-it" "floor=$lo&$(At $c ($mid + 0.5) $from)&bearing=$toB&pitch=0" "route=$(Route $c ($mid + 0.5) $to)&seconds=40" 0
    }
    Walk "$p-off-the-deck" "floor=$up&$(At $c ($mid + 0.5) $offB)&feet=$deck&bearing=$offBearing&pitch=-20" "dx=$dx&dy=$dy&crossings=1&seconds=8" 1
    if ($c.rampLo) { Walk "$p-down-the-ramp" "floor=$up&$(At $c ($dLo + 0.5) 1)&feet=$deck&bearing=$back&pitch=0" "route=$(Route $c $low 1)&seconds=20" 1 }
    else { Walk "$p-down-the-ramp" "floor=$up&$(At $c ($dHi - 0.5) 1)&feet=$deck&bearing=$along&pitch=0" "route=$(Route $c $high 1)&seconds=20" 1 }
    Get-Dev '/auto?on=0' | Out-Null
    if ($c.rampLo) {
        Walk "$p-control-up-the-ramp" "floor=$lo&$(At $c $low 1)&bearing=$along&pitch=0" "route=$(Route $c ($dLo + 0.5) 1)&marks=$cross&seconds=20"
        Walk "$p-control-down-the-ramp" "floor=$up&$(At $c ($dLo + 0.5) 1)&feet=$deck&bearing=$back&pitch=0" "route=$(Route $c $low 1)&marks=$cross&seconds=20"
    } else {
        Walk "$p-control-up-the-ramp" "floor=$lo&$(At $c $high 1)&bearing=$back&pitch=0" "route=$(Route $c ($dHi - 0.5) 1)&marks=$cross&seconds=20"
        Walk "$p-control-down-the-ramp" "floor=$up&$(At $c ($dHi - 0.5) 1)&feet=$deck&bearing=$along&pitch=0" "route=$(Route $c $high 1)&marks=$cross&seconds=20"
    }
    Walk "$p-control-off-the-deck" "floor=$up&$(At $c ($mid + 0.5) $offB)&feet=$deck&bearing=$offBearing&pitch=-20" "dx=$dx&dy=$dy&marks=$cross&seconds=8"
    Get-Dev '/auto?on=1' | Out-Null
}

# The stairs from each floor to the next: its own part (the link) to the next floor's upper part, then that to the
# next floor's own part (one storey).
$n = 0
foreach ($s in $(if ($Parts -contains 'stairs') { @($plan.stairs) } else { @() })) {
    $p = "x-s$n"; $n++
    $top = $s.parts[0]; $mid = $s.parts[1]; $low = $s.parts[2]
    $down = if ([int]$s.dx -gt 0) { 0 } elseif ([int]$s.dx -lt 0) { 180 } elseif ([int]$s.dy -gt 0) { 90 } else { 270 }
    $upB = ($down + 180) % 360
    $c1 = $s.cross[0]; $c2 = $s.cross[1]
    Out-Result "--- stair $($n - 1): from floor $($s.upper) (parts $top, $mid, $low), crossing at feet $(Num $c1[2]) and $(Num $c2[2])"
    Picture "$p-head" "floor=$top&x=$(Num $s.head[0])&y=$(Num $s.head[1])&bearing=$down&pitch=-10"
    Picture "$p-foot-up" "floor=$low&x=$(Num $s.foot[0])&y=$(Num $s.foot[1])&bearing=$upB&pitch=8"
    Get-Dev '/auto?on=0' | Out-Null
    Test-Still "$p-still-down-1" "floor=$top&x=$(Num $c1[0])&y=$(Num $c1[1])&feet=$(Num $c1[2])&bearing=$down&pitch=-10" 'down'
    Test-Still "$p-still-up-1" "floor=$mid&x=$(Num $c1[0])&y=$(Num $c1[1])&feet=$(Num $c1[2])&bearing=$upB&pitch=8" 'up'
    Test-Still "$p-still-down-2" "floor=$mid&x=$(Num $c2[0])&y=$(Num $c2[1])&feet=$(Num $c2[2])&bearing=$down&pitch=-10" 'down'
    Test-Still "$p-still-up-2" "floor=$low&x=$(Num $c2[0])&y=$(Num $c2[1])&feet=$(Num $c2[2])&bearing=$upB&pitch=8" 'up'
    Get-Dev '/auto?on=1' | Out-Null
    Walk "$p-down" "floor=$top&x=$(Num $s.head[0])&y=$(Num $s.head[1])&bearing=$down&pitch=0" "route=$(Num $s.foot[0]),$(Num $s.foot[1])&seconds=40" 2
    Walk "$p-up" "floor=$low&x=$(Num $s.foot[0])&y=$(Num $s.foot[1])&bearing=$upB&pitch=0" "route=$(Num $s.head[0]),$(Num $s.head[1])&seconds=40" 2
    Get-Dev '/auto?on=0' | Out-Null
    $mx = ([double]$c1[0] + [double]$c2[0]) / 2; $my = ([double]$c1[1] + [double]$c2[1]) / 2
    Walk "$p-control-down-1" "floor=$top&x=$(Num $s.head[0])&y=$(Num $s.head[1])&bearing=$down&pitch=0" "route=$(Num $mx),$(Num $my)&marks=$(Num $c1[2])&seconds=20"
    Walk "$p-control-down-2" "floor=$mid&x=$(Num $mx)&y=$(Num $my)&feet=$(Num (([double]$c1[2] + [double]$c2[2]) / 2))&bearing=$down&pitch=0" "route=$(Num $s.foot[0]),$(Num $s.foot[1])&marks=$(Num $c2[2])&seconds=20"
    Get-Dev '/auto?on=1' | Out-Null
}
if ($Parts -contains 'crossings' -or $Parts -contains 'stairs') { Out-Result "still crossings, the most a picture changed: $script:worst" }

# The map: the top floor's page, revealed, with its decks drawn over its own part.
if ($Parts -contains 'map') {
Get-Dev "/place?floor=$($overs[0].upper)&$(At $overs[0] ([int]$overs[0].deckLo + 0.5) 1)&feet=$(Num $overs[0].deck)&bearing=0&pitch=0&hold=1" | Out-Null
Get-Dev '/floorsmap?ui=1&reveal=1&open=1' | Out-Null
Get-Dev '/shot?name=x-settle&frames=10' | Out-Null   # the game's page is swapped for ours on the next frame
$map = Get-Dev '/floorsmap'
Out-Result "map: $map"
Out-Result "picture x-map: $(Get-Dev '/shot?name=x-map&frames=60')"
$m = $map | ConvertFrom-Json
Check "the map shows the player's floor ($($m.page)) as storey $($overs[0].floor)" ([int]$m.page -eq [int]$overs[0].floor -and [int]$m.own -eq [int]$overs[0].floor)
Check "the map has one page a floor ($(@($m.marks).Count))" (@($m.marks).Count -eq [int]$plan.floors)
Get-Dev '/floorsmap?shut=1&ui=0' | Out-Null
}

# From start to orb to exit, every square and item reached, and both parts of each floor the same where they share.
if ($Parts -contains 'goal') {
Get-Dev '/monsters?on=1' | Out-Null
$goal = Get-Dev '/goal'
Out-Result "goal: $goal"
$g = $goal | ConvertFrom-Json
Check "the orb is got to and walked both ways" ($g.orbGotToFromPlayer -and $g.orbWalkedBothWays)
Check "the exit is a door, walked both ways" ($g.exitIsDoor -and $g.exitWalkedBothWays)
Check "nothing walked that should not be ($(@($g.notWalkedAt).Count))" (@($g.notWalkedAt).Count -eq 0)
Check "no item out of reach ($(@($g.itemsOutOfReach) -join ','))" ((@($g.itemsOutOfReach) | Measure-Object -Sum).Sum -eq 0)
Check "stairs and wells the same from both floors ($($g.sharedDiffer) of $($g.sharedSquares) differ: $(@($g.sharedDifferAt) -join '; '))" ([int]$g.sharedDiffer -eq 0)
$own = @(for ($k = 0; $k -lt [int]$plan.floors; $k++) { @($g.gotToFromPlayer)[2 * $k + 1] })   # an upper part holds only its decks
Check "every floor got to from the start ($(@($g.gotToFromPlayer) -join ','))" (@($own | Where-Object { $_ -lt 50 }).Count -eq 0)
Check "both parts of each floor the same ($($g.storeyDiffer) of $($g.storeySquares) differ)" ([int]$g.storeyDiffer -eq 0)
}

$log = Get-Content (Join-Path $root 'test\game.log') | Select-Object -Skip $logStart
$errors = @($log | Where-Object { $_ -match 'Exception|Error' })
Out-Result "the log: $($errors.Count) lines of exceptions"
foreach ($e in ($errors | Select-Object -First 10)) { Out-Result "  $e" }
Check 'no exceptions in the log' ($errors.Count -eq 0)
Out-Result ("done in {0:0} s; {1} failed" -f ((Get-Date) - $started).TotalSeconds, $script:failed.Count)
foreach ($f in $script:failed) { Out-Result "  failed: $f" }
