# Runs every proof (tools\test-floors.ps1) against a three-floor test game with Delver HD in it, then the proofs that
# only mean something with Delver HD: the standing-still crossings again with Delver HD's look switched off (its F8,
# the game's own look), and the cost of the other floors as Delver HD's own timers see it. Make the copy with
# tools\make-test-copy.ps1 -WithHD and start it with tools\run-test.ps1 -HDDev (Delver HD's dev tools are needed to
# switch its look and hold its clock). Pictures and figures go to test\shots, as for test-floors.ps1; the extra figures
# are added to the end of results.txt.
#
#   .\tools\test-floors-hd.ps1 -Port 47832 -HDPort 47842
param([int]$Port = 47830, [int]$HDPort = 47842)
$ErrorActionPreference = 'Stop'
$u = "http://127.0.0.1:$Port"
$hd = "http://127.0.0.1:$HDPort"
$results = Join-Path $PSScriptRoot '..\test\shots\results.txt'
function Get-Dev($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 150).Content }
function Get-HD($path) { (Invoke-WebRequest -UseBasicParsing "$hd$path" -TimeoutSec 150).Content }
function Out-Result($line) { Write-Host $line; Add-Content -Path $results -Value $line }

try { Get-HD '/status' | Out-Null } catch { throw "Delver HD's dev tools don't answer on ${hd}: start the game with tools\run-test.ps1 -HDDev" }
# The game fades in from black after the tower comes up; the dev server answers only once it is up.
Get-Dev '/status' | Out-Null
Start-Sleep -Seconds 10
# Delver HD's clock held, so that its drifting dust and flicker change as little as they can between two pictures.
Get-HD '/still?t=5' | Out-Null
try {
    & (Join-Path $PSScriptRoot 'test-floors.ps1') -Port $Port

    Out-Result ''
    Out-Result "With Delver HD: $(Get-HD '/status')"
    Get-Dev '/limit?fps=60' | Out-Null

    # The cost of the other floors as Delver HD's timers see it: the walls' share of the frame and its filter's.
    Get-Dev '/limit?fps=0' | Out-Null
    Get-Dev '/place?floor=A&x=10&y=7.85&bearing=90&pitch=-58&hold=1' | Out-Null
    foreach ($r in @(@('own floor only', 'on=0'), @('own and B', 'on=1&reach=1'), @('all three', 'on=1&reach=99'))) {
        Get-Dev "/other?$($r[1])" | Out-Null
        Get-Dev '/fps?seconds=1' | Out-Null
        $f = Get-Dev '/fps?seconds=4' | ConvertFrom-Json
        $h = Get-HD '/status' | ConvertFrom-Json
        Out-Result ("HD timings from A down the holes, $($r[0]): {0} frames a second ({1} ms); walls {2} ms, filter {3} ms on the graphics card; Delver HD's code {4} ms" -f $f.fps, $f.averageMs, $h.gpuWorldMs, $h.gpuFilterMs, $h.modCpuMs)
    }
    Get-Dev '/other?on=1&reach=99' | Out-Null
    Get-Dev '/limit?fps=60' | Out-Null

    # The same views and standing-still crossings with Delver HD's look off (F8): the game's own look, with Delver HD
    # still loaded.
    Out-Result "Delver HD's look off (F8): $(Get-HD '/vanilla?on=1')"
    foreach ($v in @(@('f8-1-holes-from-A', 'floor=A&x=10&y=7.85&bearing=90&pitch=-58'), @('f8-2-holes-from-C', 'floor=C&x=10&y=11.2&bearing=270&pitch=58'),
            @('f8-3-stairs-A-to-B-from-A', 'floor=A&x=12.6&y=8&bearing=0&pitch=-22'))) {
        Get-Dev "/place?$($v[1])&hold=1" | Out-Null
        Out-Result "picture $($v[0]): $(Get-Dev "/shot?name=$($v[0])&frames=60")"
    }
    Get-Dev '/auto?on=0' | Out-Null
    $still = @(
        @('f8-5-stairs-A-B-down', 'floor=A&x=18.6&y=8&feet=-2.15&bearing=0&pitch=-12', 'down'),
        @('f8-5-hole-A-B', 'floor=A&x=10&y=10&feet=-2.15&bearing=0&pitch=-15', 'down'),
        @('f8-5-stairs-B-C-up', 'floor=B&x=18.4&y=12&feet=-5.15&bearing=0&pitch=12', 'down'),
        @('f8-5-hole-B-C-across', 'floor=B&x=10&y=10&feet=-5.15&bearing=0&pitch=-15', 'down'),
        @('f8-5-stairs-C-B-climbing', 'floor=C&x=18.4&y=12&feet=-5.15&bearing=0&pitch=12', 'up')
    )
    foreach ($s in $still) {
        $n = $s[0]
        Get-Dev "/place?$($s[1])&hold=1" | Out-Null
        Get-Dev "/shot?name=$n-before&frames=120" | Out-Null
        Get-Dev "/shot?name=$n-before-again&frames=60" | Out-Null
        $crossing = Get-Dev "/cross?dir=$($s[2])"
        Get-Dev "/shot?name=$n-after&frames=60" | Out-Null
        Out-Result "still, Delver HD's look off, $n`: $crossing"
        Out-Result "  before, then before again: $(Get-Dev "/diff?a=$n-before&b=$n-before-again")"
        Out-Result "  before, then after crossing: $(Get-Dev "/diff?a=$n-before&b=$n-after")"
    }
    Get-Dev '/auto?on=1' | Out-Null
} finally {
    try { Get-HD '/vanilla?on=0' | Out-Null } catch { }
    try { Get-HD '/still' | Out-Null } catch { }
}
Write-Host "Figures written to $((Resolve-Path $results).Path)"
