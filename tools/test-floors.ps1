# Runs every proof against a three-floor test game started with tools\run-test.ps1 (once its log says "the tower
# is up"): pictures to test\shots, the figures to the screen and to test\shots\results.txt. Places are local to a
# floor (A, B, C), so the same numbers name the same spot on each.
#
#   .\tools\test-floors.ps1
param([int]$Port = 47830)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$results = Join-Path $PSScriptRoot '..\test\shots\results.txt'
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }
Set-Content -Path $results -Value "Delver Floors proofs, $(Get-Date -Format 'yyyy-MM-dd HH:mm')"

$status = Get-Dev '/status'
Out-Result "status: $status"
if (($status | ConvertFrom-Json).floors -ne 3) { throw 'these proofs are for three floors: start the game with tools\run-test.ps1 -Floors 3' }
Get-Dev '/limit?fps=60' | Out-Null
Get-Dev '/other?on=1&reach=99' | Out-Null
Get-Dev '/auto?on=1' | Out-Null

# 1 to 3: each floor seen from the others, through the holes and along the stairwells. Held still for each.
$views = @(
    @('1-holes-from-A', 'floor=A&x=10&y=7.85&bearing=90&pitch=-58'),
    @('1-holes-from-A-steep', 'floor=A&x=10&y=7.85&bearing=90&pitch=-72'),
    @('2-holes-from-C', 'floor=C&x=10&y=11.2&bearing=270&pitch=58'),
    @('2-holes-from-C-steep', 'floor=C&x=10&y=11.2&bearing=270&pitch=74'),
    @('3-stairs-A-to-B-from-A', 'floor=A&x=12.6&y=8&bearing=0&pitch=-22'),
    @('3-stairs-A-to-B-from-B', 'floor=B&x=20.5&y=8&bearing=180&pitch=14'),
    @('3-stairs-B-to-C-from-B', 'floor=B&x=25.2&y=12&bearing=180&pitch=-20'),
    @('3-stairs-B-to-C-from-C', 'floor=C&x=17.5&y=12&bearing=0&pitch=14')
)
foreach ($v in $views) {
    Get-Dev "/place?$($v[1])&hold=1" | Out-Null
    $shot = Get-Dev "/shot?name=$($v[0])&frames=60" | ConvertFrom-Json
    $st = Get-Dev '/status' | ConvertFrom-Json
    Out-Result "picture $($v[0]): $($shot.file); player $($shot.player); other floors drawn: $($st.otherFloors) ($($st.otherFloorPieces) pieces)"
}

# 4: crossings while moving, at 60 frames a second. Each crossing saves the frame two before it (-0), the one before
# (-1) and the one after (-2), and measures each step: the crossing's step should be no bigger than the one before.
Get-Dev '/place?floor=A&x=12.6&y=8&bearing=0&pitch=-10' | Out-Null
Get-Dev '/shot?name=4a-walk-down-start&frames=30' | Out-Null
Out-Result "walk down, A to B to C by the stairwells: $(Get-Dev '/walk?route=25.5,8;25.5,12;12,12&speed=0.05&seconds=40&name=4a-walk-down')"
Get-Dev '/place?floor=C&x=12&y=12&bearing=0&pitch=8' | Out-Null
Get-Dev '/shot?name=4b-walk-up-start&frames=30' | Out-Null
Out-Result "walk up, C to B to A by the stairwells: $(Get-Dev '/walk?route=25.5,12;25.5,8;12.6,8&speed=0.05&seconds=40&name=4b-walk-up')"
Get-Dev '/place?floor=A&x=10&y=10&feet=-0.5&bearing=0&pitch=-10' | Out-Null
Out-Result "fall from A through both holes to C: $(Get-Dev '/walk?dx=0&dy=0&speed=0&crossings=2&seconds=10&name=4c-fall-A-to-C')"
Out-Result "after the fall: $(Get-Dev '/status')"

# 4, controls: the same walks and fall with crossing switched off, so the player stays in one floor's half, and the
# same frames measured where the crossing would have been. A crossing that changes nothing on screen gives figures
# like these (on the stairs going up, the crossing comes on the frame the player steps up, which moves the view).
Get-Dev '/auto?on=0' | Out-Null
$controls = @(
    @('A to B, down', 'floor=A&x=12.6&y=8&bearing=0&pitch=-10', 'dx=1&dy=0&speed=0.05&marks=-2.15'),
    @('B to C, down', 'floor=B&x=25.5&y=12&bearing=180&pitch=-10', 'dx=-1&dy=0&speed=0.05&marks=-5.15'),
    @('C to B, up', 'floor=C&x=12&y=12&bearing=0&pitch=8', 'dx=1&dy=0&speed=0.05&marks=-5.15'),
    @('B to A, up', 'floor=B&x=25.5&y=8&bearing=180&pitch=8', 'dx=-1&dy=0&speed=0.05&marks=-2.15'),
    @('fall, A to C', 'floor=A&x=10&y=10&feet=-0.5&bearing=0&pitch=-10', 'dx=0&dy=0&speed=0&marks=-2.15,-5.15&crossings=2')
)
$c = 0
foreach ($k in $controls) {
    $c++
    Get-Dev "/place?$($k[1])" | Out-Null
    # Let the view settle first, except before the fall, which starts at once.
    if ($k[2] -notmatch 'speed=0&') { Get-Dev '/shot?frames=30&name=4d-control-start' | Out-Null }
    Out-Result "control, no crossing, $($k[0]): $(Get-Dev "/walk?$($k[2])&seconds=10&name=4d-control-$c")"
}
Get-Dev '/auto?on=1' | Out-Null

# 5: crossings standing still. The same held eye pictured in one floor's half and then, after a forced crossing,
# in the next one's. A second picture before the crossing gives how much a picture differs from itself.
Get-Dev '/auto?on=0' | Out-Null
$still = @(
    @('5-stairs-A-B-down', 'floor=A&x=18.6&y=8&feet=-2.15&bearing=0&pitch=-12', 'down'),
    @('5-stairs-A-B-up', 'floor=A&x=18.6&y=8&feet=-2.15&bearing=180&pitch=12', 'down'),
    @('5-hole-A-B', 'floor=A&x=10&y=10&feet=-2.15&bearing=0&pitch=-15', 'down'),
    @('5-stairs-B-C-down', 'floor=B&x=18.4&y=12&feet=-5.15&bearing=180&pitch=-12', 'down'),
    @('5-stairs-B-C-up', 'floor=B&x=18.4&y=12&feet=-5.15&bearing=0&pitch=12', 'down'),
    @('5-hole-B-C-across', 'floor=B&x=10&y=10&feet=-5.15&bearing=0&pitch=-15', 'down'),
    @('5-hole-B-C-up', 'floor=B&x=10&y=10.4&feet=-5.15&bearing=270&pitch=60', 'down'),
    @('5-stairs-C-B-climbing', 'floor=C&x=18.4&y=12&feet=-5.15&bearing=0&pitch=12', 'up')
)
foreach ($s in $still) {
    $n = $s[0]
    Get-Dev "/place?$($s[1])&hold=1" | Out-Null
    Get-Dev "/shot?name=$n-before&frames=120" | Out-Null
    Get-Dev "/shot?name=$n-before-again&frames=60" | Out-Null
    $crossing = Get-Dev "/cross?dir=$($s[2])"
    Get-Dev "/shot?name=$n-after&frames=60" | Out-Null
    Out-Result "still $n`: $crossing"
    Out-Result "  before, then before again: $(Get-Dev "/diff?a=$n-before&b=$n-before-again")"
    Out-Result "  before, then after crossing: $(Get-Dev "/diff?a=$n-before&b=$n-after")"
}
Get-Dev '/auto?on=1' | Out-Null

# 6: the frame rate with no cap from A looking down both holes: own floor only, then one floor more, then both.
Get-Dev '/limit?fps=0' | Out-Null
Get-Dev '/place?floor=A&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
foreach ($round in 1..2) {
    foreach ($r in @(@('own floor only', 'on=0'), @('own and B', 'on=1&reach=1'), @('all three', 'on=1&reach=99'))) {
        Get-Dev "/other?$($r[1])" | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        Out-Result "frame rate from A down the holes, $($r[0]) (round $round): $(Get-Dev '/fps?seconds=5')"
    }
}
Get-Dev '/place?floor=B&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
Out-Result "frame rate from B down its hole, all three: $(Get-Dev '/fps?seconds=5')"
Get-Dev '/limit?fps=60' | Out-Null

# 7: other floors left out: what fills the holes must be gone (black), floor by floor.
Get-Dev '/place?floor=A&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
Get-Dev '/other?on=0' | Out-Null
Out-Result "picture 7-holes-from-A-other-floors-off: $(Get-Dev '/shot?name=7-holes-from-A-other-floors-off&frames=60')"
Get-Dev '/other?on=1&reach=1' | Out-Null
Out-Result "picture 7-holes-from-A-only-B: $(Get-Dev '/shot?name=7-holes-from-A-only-B&frames=60')"
Get-Dev '/other?on=1&reach=99' | Out-Null
Write-Host "Figures written to $((Resolve-Path $results).Path)"
