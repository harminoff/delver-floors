# The proofs for the other floors' water, lava and particles, on the three-floor tower with the test's own water
# (DELVERFLOORS_WATER). Starts its own game and stops it at the end: pictures to test\shots (named w-...), the figures
# to the screen and to test\shots\results-water.txt.
#
#   .\tools\test-water.ps1
#   .\tools\test-water.ps1 -Port 47835
#   .\tools\test-water.ps1 -NoRates          # no frame rates: they mean nothing with other games running (tools\check.ps1)
#
# What must hold is said as "ok" or "FAILED"; it ends with 1 if any failed.
param([int]$Port = 47830, [switch]$NoRates)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$shots = Join-Path $PSScriptRoot '..\test\shots'
$results = Join-Path $shots 'results-water.txt'
$inv = [Globalization.CultureInfo]::InvariantCulture
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }
function F($x) { ([double]$x).ToString('0.###', $inv) }
# A proof that must hold: said, and counted if it doesn't (the script's answer is the count: 0 when all held).
$script:failed = 0
function Check($what, $ok) { if ($ok) { Out-Result "  ok: $what" } else { $script:failed++; Out-Result "  FAILED: $what" } }
New-Item -ItemType Directory -Force $shots | Out-Null
Set-Content -Path $results -Value "Delver Floors, water, lava and particles on other floors, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"
$started = Get-Date

$env:DELVERFLOORS_WATER = '1'
Remove-Item Env:DELVERFLOORS_THINGS -ErrorAction SilentlyContinue
& (Join-Path $PSScriptRoot 'run-test.ps1') -Port $Port -Floors 3
try {
    $layout = $null
    for ($i = 0; $i -lt 120 -and -not $layout; $i++) { try { $layout = Get-Dev '/layout' | ConvertFrom-Json } catch { Start-Sleep -Milliseconds 500 } }
    Out-Result "layout: $(Get-Dev '/layout')"
    $cross = $layout.cross
    Get-Dev '/limit?fps=60' | Out-Null
    Get-Dev '/other?on=1&reach=9999' | Out-Null
    Get-Dev '/auto?on=1' | Out-Null
    Get-Dev '/place?floor=A&x=5.5&y=8&bearing=0&pitch=-10&hold=1' | Out-Null
    for ($i = 0; $i -lt 60 -and (Get-Dev '/layout' | ConvertFrom-Json).fade -gt 0; $i++) { Start-Sleep -Milliseconds 500 }
    Get-Dev '/shot?name=w0-settle&frames=120' | Out-Null
    Out-Result "faded in: $(Get-Dev '/layout')"
    Out-Result "water: $(Get-Dev '/water')"

    # 1: each floor's water, lava and torches from the others, then with the other floors left out, and with only the
    # water of the other floors left out. Held still, the clock running.
    $views = @(
        @('w1-A-down-to-B-water', 'floor=A&x=12.6&y=9.5&bearing=180&pitch=-55'),
        @('w1-A-down-to-B-lava', 'floor=A&x=7.4&y=9.5&bearing=0&pitch=-60'),
        @('w1-A-down-to-C', 'floor=A&x=10&y=12.4&bearing=270&pitch=-75'),
        @('w1-B-down-to-C', 'floor=B&x=10&y=11.6&bearing=270&pitch=-70'),
        @('w1-C-up', 'floor=C&x=10&y=11.3&bearing=270&pitch=75'),
        @('w1-A-stairs-to-B-east', 'floor=A&x=13.5&y=8&bearing=0&pitch=-22'),
        @('w1-B-own-water', 'floor=B&x=10&y=12.5&bearing=180&pitch=-25'),
        @('w1-C-own-water', 'floor=C&x=10&y=13&bearing=270&pitch=-30')
    )
    foreach ($mode in @(@('', 'on=1&reach=9999', 'on=1'), @('-no-other-floors', 'on=0', 'on=1'), @('-no-other-water', 'on=1&reach=9999', 'on=0'))) {
        Get-Dev "/other?$($mode[1])" | Out-Null
        Get-Dev "/water?$($mode[2])" | Out-Null
        foreach ($v in $views) {
            Get-Dev "/place?$($v[1])&hold=1" | Out-Null
            $shot = Get-Dev "/shot?name=$($v[0])$($mode[0])&frames=90" | ConvertFrom-Json
            $w = Get-Dev '/water' | ConvertFrom-Json
            $e = Get-Dev '/emitters'
            Out-Result "picture $($v[0])$($mode[0]): player $($shot.player); other floors' water pieces drawn $($w.piecesDrawn) in $($w.ms) ms; emitters $e"
        }
    }
    Get-Dev '/other?on=1&reach=9999' | Out-Null
    Get-Dev '/water?on=1' | Out-Null
    foreach ($v in $views) {
        if ($v[0] -match '-own-') { continue }
        $off = Get-Dev "/diff?a=$($v[0])&b=$($v[0])-no-other-water" | ConvertFrom-Json
        # (Up from C and along the stairs only drips and flames are in view, which differ from one picture to the next.)
        if ($v[0] -notmatch '-down-to-') { Out-Result "  $($v[0]): with and without the other floors' water differ by $($off.meanDifference) ($($off.pixelsDiffering))"; continue }
        Check "$($v[0]): the other floors' water is seen ($($off.meanDifference), $($off.pixelsDiffering) with and without it)" ([double]$off.meanDifference -gt 0.1)
    }

    # 2: particles. The same view with the other floors' emitters taking their turns and without: particles by floor.
    # Particles come and go, so each picture is taken with the clock held: with the other floors' emitters taking
    # their turns, and again after they have stopped long enough for their particles to die out. The other floors'
    # water is left out for these, so its ripples don't count; what still differs is the particles and the torches'
    # flames (their flicker moves with the clock).
    Get-Dev '/water?on=0' | Out-Null
    foreach ($v in @(@('w2-A-down-to-B-torch', 'floor=A&x=12.6&y=9.5&bearing=180&pitch=-40'),
                     @('w2-A-down-to-B-lava', 'floor=A&x=7.4&y=9.5&bearing=0&pitch=-50'),
                     @('w2-A-stairs-to-B-east', 'floor=A&x=13.5&y=8&bearing=0&pitch=-22'),
                     @('w2-B-down-to-C-torch', 'floor=B&x=10&y=11.6&bearing=270&pitch=-55'))) {
        Get-Dev '/emitters?on=1' | Out-Null
        Get-Dev '/clock?scale=1' | Out-Null
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        Get-Dev "/shot?name=w2-settle&frames=300" | Out-Null
        Get-Dev '/clock?scale=0' | Out-Null
        Get-Dev "/shot?name=$($v[0])-emitters-on&frames=30" | Out-Null
        Get-Dev "/shot?name=$($v[0])-emitters-on-again&frames=30" | Out-Null
        Out-Result "picture $($v[0])-emitters-on: $(Get-Dev '/emitters')"
        Get-Dev '/emitters?on=0' | Out-Null
        Get-Dev '/clock?scale=1' | Out-Null
        Get-Dev "/shot?name=w2-settle&frames=600" | Out-Null
        Get-Dev '/clock?scale=0' | Out-Null
        Get-Dev "/shot?name=$($v[0])-emitters-off&frames=30" | Out-Null
        Out-Result "picture $($v[0])-emitters-off: $(Get-Dev '/emitters')"
        $same = Get-Dev "/diff?a=$($v[0])-emitters-on&b=$($v[0])-emitters-on-again" | ConvertFrom-Json
        $off = Get-Dev "/diff?a=$($v[0])-emitters-on&b=$($v[0])-emitters-off" | ConvertFrom-Json
        Out-Result "  $($v[0]), clock held: on and on again differ by $($same.meanDifference) ($($same.pixelsDiffering)); on and off by $($off.meanDifference) ($($off.pixelsDiffering))"
    }
    Get-Dev '/clock?scale=1' | Out-Null
    Get-Dev '/water?on=1' | Out-Null
    Get-Dev '/emitters?on=1' | Out-Null

    # 3: crossings standing still with water, lava and particles in view, the clock held so nothing moves. Baseline:
    # the same picture taken twice.
    Get-Dev '/auto?on=0' | Out-Null
    $still = @(
        @('w3-A-B-hole-down-to-water', "floor=A&x=10&y=10&feet=$(F $cross[0])&bearing=180&pitch=-30", 'down'),
        @('w3-A-B-hole-across-lava', "floor=A&x=10&y=10&feet=$(F $cross[0])&bearing=0&pitch=-30", 'down'),
        @('w3-B-C-hole-down-to-C', "floor=B&x=10&y=10&feet=$(F $cross[1])&bearing=270&pitch=-50", 'down'),
        @('w3-A-B-stairs-to-torch', "floor=A&x=18.6&y=8&feet=$(F $cross[0])&bearing=0&pitch=-12", 'down'),
        @('w3-B-C-hole-up', "floor=B&x=10&y=10.4&feet=$(F $cross[1])&bearing=270&pitch=60", 'down')
    )
    foreach ($s in $still) {
        Get-Dev "/clock?scale=1" | Out-Null
        Get-Dev "/place?$($s[1])&hold=1" | Out-Null
        Get-Dev "/shot?name=$($s[0])-settle&frames=180" | Out-Null
        Get-Dev "/clock?scale=0" | Out-Null
        Get-Dev "/shot?name=$($s[0])-before&frames=60" | Out-Null
        Get-Dev "/shot?name=$($s[0])-before-again&frames=60" | Out-Null
        Out-Result "  sounds of water and lava before: $(Get-Dev '/tilesounds')"
        $crossing = Get-Dev "/cross?dir=$($s[2])"
        Get-Dev "/shot?name=$($s[0])-after&frames=60" | Out-Null
        $same = Get-Dev "/diff?a=$($s[0])-before&b=$($s[0])-before-again" | ConvertFrom-Json
        $after = Get-Dev "/diff?a=$($s[0])-before&b=$($s[0])-after" | ConvertFrom-Json
        Out-Result ("still {0}: before again {1} ({2}), after crossing {3} ({4}); {5}" -f $s[0], $same.meanDifference, $same.pixelsDiffering, $after.meanDifference, $after.pixelsDiffering, $crossing)
        Check "$($s[0]): the crossing is not seen ($($after.meanDifference))" ([double]$after.meanDifference -le [double]$same.meanDifference + 0.05)
        Out-Result "  sounds of water and lava after: $(Get-Dev '/tilesounds')"
    }
    Get-Dev "/clock?scale=1" | Out-Null

    # 4: the walk down the A-B stairwell towards B's torch and drip, and the same walk with crossing off.
    Get-Dev '/auto?on=1' | Out-Null
    Get-Dev '/place?floor=A&x=13.5&y=8&bearing=0&pitch=-10' | Out-Null
    Get-Dev '/shot?name=w4-walk-start&frames=60' | Out-Null
    $walk = Get-Dev '/walk?route=25.5,8&speed=0.05&seconds=40&name=w4-walk-down'
    Out-Result "walk down A-B: $walk"
    Get-Dev '/auto?on=0' | Out-Null
    Get-Dev '/place?floor=A&x=13.5&y=8&bearing=0&pitch=-10' | Out-Null
    Get-Dev '/shot?name=w4-walk-start&frames=60' | Out-Null
    $control = Get-Dev "/walk?dx=1&dy=0&speed=0.05&marks=$(F $cross[0])&seconds=40&name=w4-control"
    Out-Result "control, no crossing: $control"
    Get-Dev '/auto?on=1' | Out-Null
    foreach ($pair in @(@('walk', $walk), @('control', $control))) {
        foreach ($c in ($pair[1] | ConvertFrom-Json).crossings) {
            if ($c.crossing) { Out-Result ("  {0} crossed {1}: across {2} ({3}), before {4} ({5})" -f $pair[0], $c.crossing.Split(':')[0], $c.acrossCrossing.meanDifference, $c.acrossCrossing.pixelsDiffering, $c.beforeCrossing.meanDifference, $c.beforeCrossing.pixelsDiffering) }
            else { Out-Result ("  {0} passed {1}: across {2} ({3}), before {4} ({5})" -f $pair[0], $c.passedHeight, $c.acrossIt.meanDifference, $c.acrossIt.pixelsDiffering, $c.beforeIt.meanDifference, $c.beforeIt.pixelsDiffering) }
        }
    }

    # 5: the frame rate with no cap, from A down the holes: everything; no other floors' water; no other floors'
    # emitters; neither.
    if (-not $NoRates) {
    Get-Dev '/limit?fps=0' | Out-Null
    Get-Dev '/place?floor=A&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
    foreach ($round in 1..2) {
        foreach ($r in @(@('water and emitters', 1, 1), @('no other water', 0, 1), @('no other emitters', 1, 0), @('neither', 0, 0))) {
            Get-Dev "/water?on=$($r[1])" | Out-Null
            Get-Dev "/emitters?on=$($r[2])" | Out-Null
            Get-Dev '/fps?seconds=1' | Out-Null
            Out-Result "frame rate from A down the holes, $($r[0]) (round $round): $(Get-Dev '/fps?seconds=5'); water $(Get-Dev '/water'); emitters $(Get-Dev '/emitters')"
        }
    }
    Get-Dev '/water?on=1' | Out-Null
    Get-Dev '/emitters?on=1' | Out-Null
    Get-Dev '/limit?fps=60' | Out-Null
    }

    # 6: the sound of the other floors' water and lava, from A by the hole, and on B over C's.
    foreach ($p in @('floor=A&x=10&y=7.85&bearing=90&pitch=0', 'floor=B&x=10&y=8.5&bearing=90&pitch=0', 'floor=C&x=10&y=12.5&bearing=90&pitch=0')) {
        Get-Dev "/place?$p&hold=1" | Out-Null
        Get-Dev '/shot?frames=10&name=w6-sound' | Out-Null
        Out-Result "sounds of water and lava at $p`: $(Get-Dev '/tilesounds')"
    }
} finally {
    foreach ($log in @('game.log', 'game-errors.log')) {
        $file = Join-Path $PSScriptRoot "..\test\$log"
        $bad = if (Test-Path $file) { @(Select-String -Path $file -Pattern 'Exception') } else { @() }
        Check "test\$log`: $($bad.Count) lines with an exception$(if ($bad.Count) { ': ' + $bad[0].Line })" ($bad.Count -eq 0)
    }
    Out-Result "proofs took $([int]((Get-Date) - $started).TotalSeconds) s"
    & (Join-Path $PSScriptRoot 'stop-test.ps1')
    Remove-Item Env:DELVERFLOORS_WATER -ErrorAction SilentlyContinue
}
Write-Host "Figures written to $((Resolve-Path $results).Path); $script:failed failed"
exit $(if ($script:failed) { 1 } else { 0 })
