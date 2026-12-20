# Runs the proofs of the maze's crossings (Settings.maze 4, CROSSOVER.md) against a test game started with
# .\tools\run-test.ps1 -Level maze -Settings 'maze=4' [-Seed S -Floors N]: pictures to test\shots (named x-...), the
# figures to the screen and to test\shots\crossover-results.txt. Each floor of the maze is two parts: its upper part
# (2k: the crossings' decks) and its own (2k + 1), one storey, crossing anywhere by height. /crossovers says where
# each crossing and each stair is.
#
# For each crossing named: pictures (up the ramp, on the deck, down through the gap, the passage under it, down the
# far ramp), crossings standing still on both ramps, walks over (two crossings), under (none), off the deck into the
# gap (one) and down a ramp (one), and the same with crossing off. For each stair from the floors named: down and up
# (two crossings each), still crossings at both, and the same with crossing off. Then the map, the walk from start to
# orb to exit (/goal), and the log.
#
#   .\tools\test-crossover.ps1                   # every crossing, every stair
#   .\tools\test-crossover.ps1 -Most 2           # the first two crossings only
param([int]$Port = 47830, [int]$Most = 0)
$ErrorActionPreference = 'Stop'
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
Set-Content -Path $results -Value "Delver Floors crossover proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date
$logStart = (Get-Content (Join-Path $root 'test\game.log')).Count

$plan = Get-Dev '/crossovers' | ConvertFrom-Json
if ([int]$plan.maze -lt 4) { throw "not a maze laid the fourth way: start it with .\tools\run-test.ps1 -Level maze -Settings 'maze=4'" }
$overs = @($plan.crossings)
if ($Most -gt 0) { $overs = @($overs | Select-Object -First $Most) }
Out-Result "the maze: $($plan.floors) floors, $(@($plan.crossings).Count) crossings, $(@($plan.stairs).Count) stairs; proving $($overs.Count) crossings"
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/god?on=1' | Out-Null
Get-Dev '/monsters?on=0' | Out-Null
Get-Dev '/hold' | Out-Null

# The game fades in from black when it starts: wait for its fade to end, then for two still pictures to be the same.
$c0 = $overs[0]
Get-Dev "/place?floor=$($c0.lower)&x=$($c0.x - 8.5 * $c0.dx + $c0.dy)&y=$($c0.y - 8.5 * $c0.dy + $c0.dx)&bearing=0&pitch=0&hold=1" | Out-Null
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

$n = 0
foreach ($c in $overs) {
    $p = "x-c$n"; $n++
    $lo = $c.lower; $up = $c.upper
    $along = if ([int]$c.dx -ne 0) { 0 } else { 90 }
    $across = if ([int]$c.dx -ne 0) { 90 } else { 0 }
    $back = ($along + 180) % 360; $acrossBack = ($across + 180) % 360
    $deck = Num $c.deck; $cross = Num $c.cross
    $dx = if ([int]$c.dx -ne 0) { 0 } else { -1 }; $dy = if ([int]$c.dx -ne 0) { -1 } else { 0 }   # across, backwards
    Out-Result "--- crossing $($n - 1): floor $($c.floor) (parts $up and $lo) at $($c.x),$($c.y) going $(if ([int]$c.dx -ne 0) { 'east' } else { 'south' }); deck $deck, crossing at $cross"
    Picture "$p-ramp-up" "floor=$lo&$(At $c -8.5 1)&bearing=$along&pitch=8"
    Picture "$p-on-deck" "floor=$up&$(At $c -0.5 1)&feet=$deck&bearing=$along&pitch=-10"
    Picture "$p-deck-gap" "floor=$up&$(At $c 1 0.4)&feet=$deck&bearing=$acrossBack&pitch=-35"
    Picture "$p-under" "floor=$lo&$(At $c 1 4.4)&bearing=$acrossBack&pitch=12"
    Picture "$p-under-near" "floor=$lo&$(At $c 1 2.6)&bearing=$acrossBack&pitch=35"
    Picture "$p-ramp-down" "floor=$up&$(At $c 2.5 1)&feet=$deck&bearing=$along&pitch=-10"
    Get-Dev '/auto?on=0' | Out-Null
    Test-Still "$p-still-near-up" "floor=$lo&$(At $c -4.2 1)&feet=$cross&bearing=$along&pitch=6" 'up'
    Test-Still "$p-still-near-down" "floor=$up&$(At $c -4.2 1)&feet=$cross&bearing=$back&pitch=-10" 'down'
    Test-Still "$p-still-far-up" "floor=$lo&$(At $c 6.2 1)&feet=$cross&bearing=$back&pitch=6" 'up'
    Test-Still "$p-still-far-down" "floor=$up&$(At $c 6.2 1)&feet=$cross&bearing=$along&pitch=-10" 'down'
    Get-Dev '/auto?on=1' | Out-Null
    Walk "$p-over" "floor=$lo&$(At $c -8.5 1)&bearing=$along&pitch=0" "route=$(Route $c 10.5 1)&seconds=40" 2
    Walk "$p-under-it" "floor=$lo&$(At $c 1 4.5)&bearing=$acrossBack&pitch=0" "route=$(Route $c 1 -2.5)&seconds=40" 0
    Walk "$p-off-the-deck" "floor=$up&$(At $c 1 0.3)&feet=$deck&bearing=$acrossBack&pitch=-20" "dx=$dx&dy=$dy&crossings=1&seconds=8" 1
    Walk "$p-down-the-ramp" "floor=$up&$(At $c -0.5 1)&feet=$deck&bearing=$back&pitch=0" "route=$(Route $c -8.5 1)&seconds=20" 1
    Get-Dev '/auto?on=0' | Out-Null
    Walk "$p-control-up-the-ramp" "floor=$lo&$(At $c -8.5 1)&bearing=$along&pitch=0" "route=$(Route $c -0.5 1)&marks=$cross&seconds=20"
    Walk "$p-control-down-the-ramp" "floor=$up&$(At $c -0.5 1)&feet=$deck&bearing=$back&pitch=0" "route=$(Route $c -8.5 1)&marks=$cross&seconds=20"
    Walk "$p-control-off-the-deck" "floor=$up&$(At $c 1 0.3)&feet=$deck&bearing=$acrossBack&pitch=-20" "dx=$dx&dy=$dy&marks=$cross&seconds=8"
    Get-Dev '/auto?on=1' | Out-Null
}

# The stairs from each floor to the next: its own part (the link) to the next floor's upper part, then that to the
# next floor's own part (one storey).
$n = 0
foreach ($s in @($plan.stairs)) {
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
Out-Result "still crossings, the most a picture changed: $script:worst"

# The map: the top floor's page, revealed, with its decks drawn over its own part.
Get-Dev "/place?floor=$($overs[0].upper)&$(At $overs[0] -0.5 1)&feet=$(Num $overs[0].deck)&bearing=0&pitch=0&hold=1" | Out-Null
Get-Dev '/floorsmap?ui=1&reveal=1&open=1' | Out-Null
Get-Dev '/shot?name=x-settle&frames=10' | Out-Null   # the game's page is swapped for ours on the next frame
$map = Get-Dev '/floorsmap'
Out-Result "map: $map"
Out-Result "picture x-map: $(Get-Dev '/shot?name=x-map&frames=60')"
$m = $map | ConvertFrom-Json
Check "the map shows the player's floor ($($m.page)) as storey $($overs[0].floor)" ([int]$m.page -eq [int]$overs[0].floor -and [int]$m.own -eq [int]$overs[0].floor)
Check "the map has one page a floor ($(@($m.marks).Count))" (@($m.marks).Count -eq [int]$plan.floors)
Get-Dev '/floorsmap?shut=1&ui=0' | Out-Null

# From start to orb to exit, every square and item reached, and both parts of each floor the same where they share.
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

$log = Get-Content (Join-Path $root 'test\game.log') | Select-Object -Skip $logStart
$errors = @($log | Where-Object { $_ -match 'Exception|Error' })
Out-Result "the log: $($errors.Count) lines of exceptions"
foreach ($e in ($errors | Select-Object -First 10)) { Out-Result "  $e" }
Check 'no exceptions in the log' ($errors.Count -eq 0)
Out-Result ("done in {0:0} s; {1} failed" -f ((Get-Date) - $started).TotalSeconds, $script:failed.Count)
foreach ($f in $script:failed) { Out-Result "  failed: $f" }
