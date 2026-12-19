# Runs every proof of the weave test (CROSSOVER.md, Weave.java) against a test game started with
# .\tools\run-test.ps1 -Level weave [-Floors N]: pictures to test\shots (named w-...), the figures to the screen and to
# test\shots\weave-results.txt. Storey s is two parts: 2s, its gallery layer, and 2s + 1, its floor (A and B for the
# top one), DROP lower than the storey above; places are local, the same in every part.
#
# Each storey named is proved on its own (the places, crossings standing still, walks over and under, a fall off the
# bridge, the gallery layer left out). With more than one storey, so is the way down to the next from each storey named
# but the last: the stair (two crossings each way) and the hole (two in one fall). Then the frame rate, in the middle.
#
#   .\tools\test-weave.ps1                  # one storey: 0; more: the top, the middle and the bottom
#   .\tools\test-weave.ps1 -Storeys 0,5
param([int]$Port = 47830, [int[]]$Storeys)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$shots = Join-Path $PSScriptRoot '..\test\shots'
$results = Join-Path $shots 'weave-results.txt'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }
function Num($v) { ([double]$v).ToString('0.###', $inv) }
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content -Path $results -Value "Delver Floors weave proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

$layout = Get-Dev '/layout' | ConvertFrom-Json
$parts = [int]$layout.floors
if ($parts % 2 -ne 0 -or $layout.cross.Count -lt 1) { throw 'not the weave test: start it with .\tools\run-test.ps1 -Level weave' }
$count = $parts / 2
if (-not $Storeys) { $Storeys = @(0, [int][Math]::Floor($count / 2), ($count - 1)) | Select-Object -Unique }
Out-Result "the weave: $count storeys, $parts parts; proving storeys $($Storeys -join ', ')"
$drop = 4.0
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=9999' | Out-Null
Get-Dev '/auto?on=1' | Out-Null
Get-Dev '/hold' | Out-Null

# The game fades in from black when it starts: wait for its fade to end, then for two still pictures to be the same.
Get-Dev '/place?floor=1&x=8&y=10.5&bearing=0&pitch=0&hold=1' | Out-Null
for ($i = 0; $i -lt 60 -and (Get-Dev '/layout' | ConvertFrom-Json).fade -gt 0; $i++) { Start-Sleep -Milliseconds 500 }
for ($i = 0; $i -lt 30; $i++) {
    Get-Dev '/shot?name=w-fade-a&frames=60' | Out-Null
    Get-Dev '/shot?name=w-fade-b&frames=60' | Out-Null
    $d = Get-Dev '/diff?a=w-fade-a&b=w-fade-b' | ConvertFrom-Json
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
}

# Walks and falls at 60 frames a second. Each crossing saves the frame two before it (-0), the one before (-1) and
# the one after (-2), and measures each step: the crossing's step should be like the one before.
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
    }
    return $w
}
function Walk($name, $place, $how, $want = -1) {
    Get-Dev "/place?$place" | Out-Null
    Get-Dev '/shot?name=w-settle&frames=30' | Out-Null
    Out-Walk "walk $name" (Get-Dev "/walk?$how&speed=0.05&name=$name") $want | Out-Null
}

# One storey's own proofs: its gallery layer is part $a, its floor part $b, its heights $off below the top storey's.
function Test-Storey($s) {
    $a = 2 * $s; $b = 2 * $s + 1; $off = - $drop * $s; $p = "w-s$s"
    $cross = Num ($layout.cross[$a])
    $deck = Num (1.2 + $off); $onRamp = Num (0.957 + $off); $floor = Num (-0.5 + $off)
    Out-Result "--- storey $s (parts $a and $b), crossing between them at feet $cross"
    $views = @(
        @("$p-w1-under-crossing", "floor=$b&x=8&y=10.5&bearing=0&pitch=4"),
        @("$p-w1-under-crossing-near", "floor=$b&x=12.2&y=10.5&bearing=0&pitch=14"),
        @("$p-w1-ramp-up-to-crossing", "floor=$b&x=14.5&y=2.6&bearing=90&pitch=12"),
        @("$p-w1-on-crossing", "floor=$a&x=14.5&y=8.5&feet=$onRamp&bearing=90&pitch=-8"),
        @("$p-w1-bridge-from-under", "floor=$b&x=24.5&y=22&bearing=90&pitch=28"),
        @("$p-w1-bridge-from-corner", "floor=$b&x=28.5&y=29.5&bearing=225&pitch=18"),
        @("$p-w1-along-bridge", "floor=$a&x=19&y=25.5&feet=$deck&bearing=0&pitch=-12"),
        @("$p-w1-down-off-bridge", "floor=$a&x=24.5&y=26.6&feet=$deck&bearing=90&pitch=-50"),
        @("$p-w1-across-from-bridge", "floor=$a&x=27&y=26.6&feet=$deck&bearing=135&pitch=-25")
    )
    foreach ($v in $views) {
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        Out-Result "picture $($v[0]): $(Get-Dev "/shot?name=$($v[0])&frames=60")"
    }
    Get-Dev '/auto?on=0' | Out-Null
    $still = @(
        @("$p-w2-north-ramp-up", "floor=$b&x=14.5&y=6.6&feet=$cross&bearing=90&pitch=6", 'up'),
        @("$p-w2-north-ramp-down", "floor=$a&x=14.5&y=6.6&feet=$cross&bearing=270&pitch=-12", 'down'),
        @("$p-w2-south-ramp-up", "floor=$b&x=14.5&y=14.4&feet=$cross&bearing=270&pitch=6", 'up'),
        @("$p-w2-south-ramp-down", "floor=$a&x=14.5&y=14.4&feet=$cross&bearing=90&pitch=-12", 'down'),
        @("$p-w2-west-ramp-up", "floor=$b&x=14.6&y=25.5&feet=$cross&bearing=0&pitch=6", 'up'),
        @("$p-w2-west-ramp-down", "floor=$a&x=14.6&y=25.5&feet=$cross&bearing=180&pitch=-12", 'down'),
        @("$p-w2-east-ramp-up", "floor=$b&x=35.4&y=25.5&feet=$cross&bearing=180&pitch=6", 'up'),
        @("$p-w2-hall-up-to-bridge", "floor=$b&x=24.5&y=22&feet=$floor&bearing=90&pitch=28", 'up'),
        @("$p-w2-hall-from-corner", "floor=$a&x=28.5&y=29.5&feet=$floor&bearing=225&pitch=18", 'down')
    )
    foreach ($t in $still) { Test-Still $t[0] $t[1] $t[2] }
    Get-Dev '/auto?on=1' | Out-Null
    Walk "$p-w3-over-the-crossing" "floor=$b&x=14.5&y=2.6&bearing=90&pitch=0" 'route=14.5,19;20,18.5&seconds=40' 2
    Walk "$p-w3-under-the-crossing" "floor=$b&x=8&y=10.5&bearing=0&pitch=0" 'route=20,10.5&seconds=40' 0
    Walk "$p-w3-over-the-bridge" "floor=$b&x=10.5&y=21&bearing=90&pitch=0" 'route=10.5,25.5;39,25.5&seconds=40' 2
    Walk "$p-w3-under-the-bridge" "floor=$b&x=24.5&y=22&bearing=90&pitch=0" 'route=24.5,29.5&seconds=40' 0
    Walk "$p-w3-off-the-bridge" "floor=$a&x=24.5&y=25.2&feet=$deck&bearing=270&pitch=-20" 'dx=0&dy=-1&crossings=1&seconds=8' 1
    Walk "$p-w3-down-the-ramp" "floor=$a&x=14.5&y=9.4&feet=$onRamp&bearing=270&pitch=0" 'route=14.5,3&seconds=8' 1
    Get-Dev '/auto?on=0' | Out-Null
    Walk "$p-w3-control-up-the-ramp" "floor=$b&x=14.5&y=2.6&bearing=90&pitch=0" "route=14.5,8.4&marks=$cross&seconds=8"
    Walk "$p-w3-control-down-the-ramp" "floor=$a&x=14.5&y=9.4&feet=$onRamp&bearing=270&pitch=0" "route=14.5,3&marks=$cross&seconds=8"
    Walk "$p-w3-control-off-the-bridge" "floor=$a&x=24.5&y=25.2&feet=$deck&bearing=270&pitch=-20" "dx=0&dy=-1&marks=$cross&seconds=8"
    Get-Dev '/auto?on=1' | Out-Null
    # The gallery layer left out: the bridge and the crossing's deck must be gone.
    Get-Dev '/other?on=0' | Out-Null
    foreach ($v in @(@("$p-w4-bridge-from-under-gallery-off", "floor=$b&x=24.5&y=22&bearing=90&pitch=28"), @("$p-w4-ramp-up-gallery-off", "floor=$b&x=14.5&y=2.6&bearing=90&pitch=12"))) {
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        Out-Result "picture $($v[0]): $(Get-Dev "/shot?name=$($v[0])&frames=60")"
    }
    Get-Dev '/other?on=1&reach=9999' | Out-Null
}

# The way down from storey s to s + 1: its floor (part b), the gallery layer below (part c) and that storey's floor
# (part d). Down the stair a body crosses b to c at feet $c1 (only there or in the hole: a link), then c to d at $c2
# (anywhere: one storey). In the hole it falls through both.
function Test-WayDown($s) {
    $b = 2 * $s + 1; $c = $b + 1; $d = $b + 2; $off = - $drop * $s; $p = "w-d$s"
    $c1 = Num ($layout.cross[$b]); $c2 = Num ($layout.cross[$c])
    $hy = if ($s % 2 -eq 0) { 17 } else { 20 }
    Out-Result "--- from storey $s down to $($s + 1) (parts $b, $c, $d), crossing at feet $c1 and $c2"
    $views = @(
        @("$p-w5-stair-head", "floor=$b&x=18.5&y=14.5&bearing=0&pitch=-10"),
        @("$p-w5-stair-foot-up", "floor=$d&x=34.5&y=14.5&bearing=180&pitch=8"),
        @("$p-w5-hole-from-alcove", "floor=$b&x=37&y=$($hy + 1)&bearing=180&pitch=-25"),
        @("$p-w5-hole-up-from-below", "floor=$d&x=33&y=$($hy + 1)&bearing=0&pitch=70")
    )
    foreach ($v in $views) {
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        Out-Result "picture $($v[0]): $(Get-Dev "/shot?name=$($v[0])&frames=60")"
    }
    Get-Dev '/auto?on=0' | Out-Null
    $hx = 33; $hy1 = $hy + 1
    $still = @(
        @("$p-w6-stair-down-1", "floor=$b&x=25&y=14.6&feet=$c1&bearing=0&pitch=-10", 'down'),
        @("$p-w6-stair-up-1", "floor=$c&x=25&y=14.6&feet=$c1&bearing=180&pitch=8", 'up'),
        @("$p-w6-stair-down-2", "floor=$c&x=31&y=14.6&feet=$c2&bearing=0&pitch=-10", 'down'),
        @("$p-w6-stair-up-2", "floor=$d&x=31&y=14.6&feet=$c2&bearing=180&pitch=8", 'up'),
        @("$p-w6-hole-falling-down", "floor=$b&x=$hx&y=$hy1&feet=$c1&bearing=0&pitch=-70", 'down'),
        @("$p-w6-hole-falling-up", "floor=$c&x=$hx&y=$hy1&feet=$c1&bearing=0&pitch=70", 'up'),
        @("$p-w6-hole-falling-across", "floor=$b&x=$hx&y=$hy1&feet=$c1&bearing=180&pitch=0", 'down')
    )
    foreach ($t in $still) { Test-Still $t[0] $t[1] $t[2] }
    Get-Dev '/auto?on=1' | Out-Null
    Walk "$p-w7-down-the-stair" "floor=$b&x=18.5&y=14.5&bearing=0&pitch=0" 'route=36,14.5&seconds=40' 2
    Walk "$p-w7-up-the-stair" "floor=$d&x=36&y=14.5&bearing=180&pitch=0" 'route=18.5,14.5&seconds=40' 2
    Walk "$p-w7-down-the-hole" "floor=$b&x=36.5&y=$($hy + 0.6)&bearing=180&pitch=-20" 'dx=-1&dy=0&crossings=2&seconds=15' 2
    # Controls: the same with crossing off, so the body stays in one part, and frames saved where the crossings would be.
    Get-Dev '/auto?on=0' | Out-Null
    Walk "$p-w7-control-down-the-stair-1" "floor=$b&x=18.5&y=14.5&bearing=0&pitch=0" "route=26.5,14.5&marks=$c1&seconds=10"
    Walk "$p-w7-control-down-the-stair-2" "floor=$c&x=27.5&y=14.5&bearing=0&pitch=0" "route=32.5,14.5&marks=$c2&seconds=10"
    Walk "$p-w7-control-up-the-stair-1" "floor=$d&x=36&y=14.5&bearing=180&pitch=0" "route=29.5,14.5&marks=$c2&seconds=10"
    Walk "$p-w7-control-up-the-stair-2" "floor=$c&x=28.5&y=14.5&bearing=180&pitch=0" "route=22.5,14.5&marks=$c1&seconds=10"
    Walk "$p-w7-control-down-the-hole" "floor=$b&x=36.5&y=$($hy + 0.6)&bearing=180&pitch=-20" "dx=-1&dy=0&marks=$c1,$c2&crossings=2&seconds=15"
    Get-Dev '/auto?on=1' | Out-Null
}

foreach ($s in $Storeys) { Test-Storey $s }
if ($count -gt 1) { foreach ($s in $Storeys) { if ($s -lt $count - 1) { Test-WayDown $s } } }
Out-Result "still crossings, the most a picture changed: $script:worst"

# Frame rate with no cap, in the middle storey: under the bridge, and at the stair's head looking down it (the most
# other parts in view), with the other parts drawn and not.
$m = [int][Math]::Floor($count / 2); $mb = 2 * $m + 1
Get-Dev '/limit?fps=0' | Out-Null
foreach ($where in @(@('under the bridge', "floor=$mb&x=24.5&y=22&bearing=90&pitch=28"), @('down the stair', "floor=$mb&x=18.5&y=14.5&bearing=0&pitch=-10"))) {
    Get-Dev "/place?$($where[1])&hold=1" | Out-Null
    foreach ($round in 1, 2) {
        Get-Dev '/other?on=0' | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate, storey $m $($where[0]), round $round, own part only: $(Get-Dev '/fps?seconds=5')"
        Get-Dev '/other?on=1&reach=9999' | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate, storey $m $($where[0]), round $round, other parts too: $(Get-Dev '/fps?seconds=5')"
    }
}
Get-Dev '/limit?fps=60' | Out-Null

# The game's output: any exception is a failure.
foreach ($log in @('game.log', 'game-errors.log')) {
    $file = Join-Path $PSScriptRoot "..\test\$log"
    $bad = if (Test-Path $file) { @(Select-String -Path $file -Pattern 'Exception') } else { @() }
    Out-Result "test\$log`: $($bad.Count) lines with an exception$(if ($bad.Count) { ': ' + $bad[0].Line })"
}
$failed = @(Select-String -Path $results -Pattern 'FAILED').Count
Out-Result "walks with the wrong number of crossings: $failed"
Out-Result "proofs took $([int]((Get-Date) - $started).TotalSeconds) s"
Write-Host "Figures written to $((Resolve-Path $results).Path)"
