# Proves the pit's goal and escape (Escape): for each run, starts the test game with the pit (in save slot 3, emptied
# first) and checks that the orb and its boss are there once, on the bottom floor, walked to from the start and back;
# that the way out by the start is the game's exit door, which refuses without the orb and leaves the level as it is;
# fights the boss (a killing blow from the dev server), takes the orb the game's way (stood beside it, the use key),
# watches the chase start (where chasers come, how many, the game's own flashes and shakes), stands the player above
# the crossing of the last way up and puts four chasers, one at a time, on the bottom floor 8 to 14 steps from the way:
# each must climb it, cross and reach them; then takes the player up a floor at a time to the top, checking that new
# chasers go on coming and that no more than six are kept; saves the game mid-escape, starts it again from the save
# and checks the escape goes on, then leaves through the door with the orb and checks the game's ending is reached and
# the mod lets go of it. No monster's speed grown without end, and no exceptions, in the game's log. Then stops the game.
# Pictures and escape-results.txt (escape<Seed>-<Floors>-results.txt for one run) go to test\shots. Look at every
# picture: the door, the orb and its boss, the orb alone, a chaser, a chaser that climbed to the player, the ending.
#
#   .\tools\test-escape.ps1                       # seed 1 at 8 floors
#   .\tools\test-escape.ps1 -Runs 1:8,9:8,47:8,5:2,11:1   # several pits one after another: a change to the chase itself
#   .\tools\test-escape.ps1 -Seed 9 -Floors 8     # one run
#   .\tools\test-escape.ps1 -Port 47852
param(
    [string]$Seed = '',
    [int]$Floors = 8,
    [int]$Port = 47830,
    [int]$Slot = 3,
    [string[]]$Runs = @('1:8')
)
$ErrorActionPreference = 'Stop'
if ($Port -eq 47811) { throw 'not 47811: that is the port of the user''s own Delver HD' }
$tools = $PSScriptRoot
$test = (Resolve-Path (Join-Path $tools '..\test')).Path
$shots = Join-Path $test 'shots'
New-Item -ItemType Directory -Force $shots | Out-Null
if ($Seed) { $Runs = @("$($Seed):$Floors") }
$name = if ($Seed) { "escape$Seed-$Floors" } else { 'escape' }
$results = Join-Path $shots "$name-results.txt"
$u = "http://127.0.0.1:$Port"
$log = Join-Path $test 'game.log'
function Get-Dev([string]$path) {
    try { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 600).Content | ConvertFrom-Json }
    catch {
        $text = $_.ErrorDetails.Message
        if ($text) { $text | ConvertFrom-Json } else { [pscustomobject]@{ error = "$_" } }
    }
}
function Note([string]$text) {
    for ($try = 0; $try -lt 20; $try++) {
        try { Add-Content -Path $results -Value $text -ErrorAction Stop; break } catch { Start-Sleep -Milliseconds 100 }
    }
    Write-Host $text
}
function Bearing($fromX, $fromY, $toX, $toY) { F ([Math]::Atan2([double]$toY - [double]$fromY, [double]$toX - [double]$fromX) * 180 / [Math]::PI) }
function F([double]$v) { $v.ToString('0.##', [Globalization.CultureInfo]::InvariantCulture) }
function Fail([string]$text) { $script:fails++; Note "FAIL: $where$text" }
function Check([bool]$ok, [string]$what) { if ($ok) { Note "ok: $what" } else { Fail $what } }
# A screen over the game (a level up, after the boss dies) pauses it: the chase, the walks and the chasers stop.
function Clear-Screens {
    for ($i = 0; $i -lt 3; $i++) {
        $o = Get-Dev '/overlays?clear=1'
        if (-not $o.cleared) { break }
        Note "took away a screen over the game: $($o.shown)"
        Start-Sleep -Milliseconds 300
    }
}
function Shot([string]$what, [int]$frames = 70) {
    Clear-Screens
    Get-Dev "/shot?name=$tag-$what&frames=$frames" | Out-Null
    $script:pictures += "$tag-$what"
}
function Clear-Slot([int]$s) {
    $saves = Join-Path $test 'game\save'
    $dir = Join-Path $saves "$s"
    if (-not $dir.StartsWith($saves)) { throw "not the test copy's save folder: $dir" }
    if (Test-Path $dir) { Remove-Item -Recurse -Force -LiteralPath $dir }
}
# Starts the game with the pit and waits until it is up and faded in; returns the line that says it is up.
function Start-Pit([string]$s, [int]$n, [int]$slot) {
    & (Join-Path $tools 'run-test.ps1') -Port $Port -Level pit -Floors $n -Seed $s -Slot $slot | Out-Null
    $waited = 0
    while ($waited -lt 400) {
        Start-Sleep 2; $waited += 2
        if ((Test-Path $log) -and (Select-String -Path $log -Pattern 'the tower is up|the saved tower is back|a frame failed' -Quiet)) { break }
    }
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
# Waits up to that many seconds, asking /escape every two, until the test is true of it; returns the last answer.
function Wait-Escape([int]$seconds, [scriptblock]$until) {
    $e = $null
    for ($t = 0; $t -le $seconds; $t += 2) {
        $e = Get-Dev '/escape'
        if (& $until $e) { break }
        Start-Sleep 2
    }
    $e
}

$fails = 0
$pictures = @()
Set-Content -Path $results -Value "The pit's goal and escape, runs $($Runs -join ', ') ($(Get-Date -Format s))"

foreach ($run in $Runs) {
    $s, $n = $run -split ':'
    $n = [int]$n
    $tag = "escape$s-$n"
    $where = "seed $s, $n floors: "
    $before = $fails
    Get-ChildItem $shots -Filter "$tag-*.png" | Remove-Item -Confirm:$false
    Note ''
    Note "---- seed $s, $n floors"
    Clear-Slot $Slot
    Note (Start-Pit $s $n $Slot)
    Select-String -Path $log -Pattern 'Delver Floors\] (the orb and its boss|the pit''s orb|the player taken off|Steam|pit: )' | ForEach-Object { Note $_.Line }
    $p = Get-Dev '/pit'
    if ($p.error) { Fail "no pit ($($p.error))"; Stop-Pit; continue }
    $bottom = $p.floorList[$n - 1].floor

    # 1. The orb and its boss, once each, on the bottom floor, walked to from the start and back.
    $c = Get-Dev '/pitcheck'
    Note "the orb at $($c.orbPlace): reached $($c.orbReached), walked to and back $($c.orbWalkedBothWays); the way out at $($c.exitPlace): a door $($c.exitIsDoor), walked to and back $($c.exitWalkedBothWays), $($c.exitFromStart) squares from the start"
    Check ($c.orbWalkedBothWays -eq $true) 'the orb is walked to from the start and back, with no drop'
    Check ($c.exitIsDoor -eq $true -and $c.exitWalkedBothWays -eq $true) 'the way out is the game''s exit door, walked to from the start and back'
    $e = Get-Dev '/escape'
    $orbs = @($e.orbs); $bosses = @($e.bosses)
    Note "orbs: $($orbs | ConvertTo-Json -Compress)"
    Note "bosses: $($bosses | ConvertTo-Json -Compress)"
    Note "steam: $($e.steam); the player's travel key '$($e.travelKey)'; the level's chase music $($e.actionMusic)"
    Check ($orbs.Count -eq 1 -and $orbs[0].floor -eq $bottom -and $orbs[0].active -and $orbs[0].onFloor) "one orb, lying on the bottom floor ($bottom)"
    Check ($bosses.Count -eq 1 -and $bosses[0].floor -eq $bottom -and $bosses[0].active -and [double]$bosses[0].fromOrbPlace -lt 1.5) 'one boss, awake (the game''s placeMonster found room for it), at the orb'
    Check ($e.exit.isDoor -and $e.exit.tex -eq 6 -and $e.exit.atlas -eq 't1') 'the way out is an ExitTile with the game''s door (t1, 6)'
    Check ("$($e.steam)" -like 'held back*') 'Steam achievements are held back'
    Check (-not $e.travelKey) 'the player is in no warp of the game''s (the exit door leads out)'
    Get-Dev '/look?at=exit&back=2.2&pitch=0' | Out-Null
    Shot 'door'
    Get-Dev '/look?at=orb&back=4&pitch=-15' | Out-Null
    Shot 'orb-boss'

    # 2. The door without the orb: the game's message, and the same level.
    Clear-Screens
    $x = Get-Dev '/useexit'
    Note "the door used without the orb: looking at it '$($x.lookingAt)', message '$($x.message)', level changed $($x.levelChanged), in the pit after $($x.after.inPit)"
    Check ($x.message -match 'ORB' -and $x.levelChanged -eq $false -and $x.after.inPit -eq $true -and $x.after.holdingOrb -eq $false) 'without the orb the door refuses (the game''s message) and the level stays the pit'
    Check ($x.lookingAt -match 'EXIT') 'looking at the door, the game offers to exit the dungeon'

    # 3. The fight (short) and the orb taken the game's way.
    Get-Dev '/look?at=orb&back=3&pitch=-10' | Out-Null
    $k = Get-Dev '/boss?do=kill'
    $alive = @($k.bosses | Where-Object { $_.active -and $_.hp -gt 0 })
    Check ($alive.Count -eq 0) 'the boss dies to the blow'
    Start-Sleep 2
    Get-Dev '/look?at=orb&back=2.5&pitch=-22' | Out-Null
    Shot 'orb'
    Clear-Screens
    $t = Get-Dev '/takeorb'
    Note "the orb taken: $($t | ConvertTo-Json -Compress)"
    Check ($t.holdingOrb -eq $true -and $t.orbInPack -eq 1 -and $t.message -match 'ORB') 'stood beside the orb, the use key picks it up and the game says to escape'
    # The player attacks nothing from here on, so their experience must not change, whatever happens to the chasers.
    $exp0 = Get-Dev '/exp'

    # 4. The chase starts: chasers at legal places, under the cap; the game's flashes and shakes.
    Clear-Screens
    $e = Wait-Escape 24 { param($q) $q.chase.spawned -ge 4 -and $q.sawFlash -and $q.sawShake }
    Note "after the orb: $($e.chase | ConvertTo-Json -Compress -Depth 4)"
    Note "chasers: $(($e.chasers | ForEach-Object { "$($_.id) $($_.name) level $($_.level) on $($_.floor) $(F $_.fromPlayer) from the player" }) -join '; ')"
    Note "spawns: $($e.spawns | ConvertTo-Json -Compress)"
    Check ($e.chase.spawned -ge 3) "chasers come (made $($e.chase.spawned) in the first seconds)"
    Check ($e.chasersNearPlayer -le $e.chase.cap) "no more than the cap ($($e.chase.cap)) within two floors of the player ($($e.chasersNearPlayer))"
    Check ($e.spawnsOnBadGround -eq 0) "every chaser came on ground walked to from the start, in its floor's band, not over the shaft nor on a path ($($e.spawnsOnBadGroundAt -join '; '))"
    Check ($e.spawnsTooNear -eq 0 -and $e.spawnsOnWrongFloor -eq 0) 'every chaser came 6 squares or more from the player, on their floor or one or two above'
    Check ($e.sawFlash -and $e.sawShake) "the game's escape flashes and shakes (most shake $($e.mostShake))"
    Check ([bool]$e.actionMusic) "the level has the game's chase music ($($e.actionMusic)), which the orb starts (the copy's sound is off)"
    Get-Dev '/look?at=chaser&back=3&pitch=-5' | Out-Null
    Shot 'chaser'

    # 5. Across floors, up the way from the bottom floor to the one above. The player is stood (held) 3 steps above
    # the crossing, on the floor above, and one chaser at a time is put on the bottom floor, on ground 8 to 14 steps'
    # walk from the way up and with no crossings: it must find the way, climb it, cross and reach the player. (Held,
    # as a walk up with chasers close behind stalls: a blow knocks the player back even when they can't be hurt.) Its
    # walk is at most 14 steps to the way, about 22 up its part on the bottom floor and 3 more: some 40 squares, which
    # the game's undead walk at about a square a second, so a minute is half again the time it takes.
    if ($n -ge 2) {
        $up = $p.floorList[$n - 2]
        $pts = @($up.path.route -split ';'); [array]::Reverse($pts)
        $cx = [double]$up.path.crossAt[0]; $cy = [double]$up.path.crossAt[1]
        $ci = 0; $cd = 999.0
        for ($i = 0; $i -lt $pts.Count; $i++) {
            $q = $pts[$i] -split ','
            $d = [Math]::Sqrt([Math]::Pow([double]$q[0] - $cx, 2) + [Math]::Pow([double]$q[1] - $cy, 2))
            if ($d -lt $cd) { $cd = $d; $ci = $i }
        }
        $above = $pts[[Math]::Min($pts.Count - 1, $ci + 3)] -split ','; $behind = $pts[[Math]::Max(0, $ci - 1)] -split ','
        Clear-Screens
        Get-Dev '/chase?on=0&clear=1&trace=' | Out-Null
        Get-Dev "/place?floor=$($up.floor)&x=$($above[0])&y=$($above[1])&bearing=$(Bearing $above[0] $above[1] $behind[0] $behind[1])&pitch=-25&hold=1" | Out-Null
        $tries = 4; $climbed = 0; $shotTaken = $false
        for ($r = 1; $r -le $tries; $r++) {
            Clear-Screens
            Get-Dev '/chase?clear=1' | Out-Null
            Start-Sleep 1
            $put = Get-Dev "/chase?put=$bottom&from=8&to=14"
            if (-not $put.put) { Fail "no ground on $bottom 8 to 14 steps from the way up for a chaser"; continue }
            $id = $put.put.id
            # (Reached: within 3 squares of the player on their floor. A skeleton mage that had climbed and crossed
            # stood 1.7 squares off, casting, for the rest of a minute: it doesn't come closer.)
            $isUp = { param($c) $c.id -eq $id -and $c.floor -eq $up.floor -and [double]$c.fromPlayer -lt 3 -and [int]$c.crossings -ge 1 }
            $clock = [Diagnostics.Stopwatch]::StartNew()
            $e = Wait-Escape 60 { param($q) Clear-Screens; @($q.chasers | Where-Object { & $isUp $_ }).Count -gt 0 }
            $took = [Math]::Round($clock.Elapsed.TotalSeconds)
            $c = @($e.chasers | Where-Object { $_.id -eq $id }) | Select-Object -First 1
            $ok = $c -and (& $isUp $c)
            if ($ok) { $climbed++ }
            Note ("chaser $r of ${tries}: $id $($put.put.name), put on $bottom at ($($put.put.place -join ', ')), $($put.put.walkToWay) steps from the way: " +
                $(if ($ok) { "climbed, crossed $($c.crossings) time(s) and reached the player on $($up.floor) in $took s" } elseif ($c) { "not up after $took s: on $($c.floor), $(F $c.fromPlayer) from the player, feet $(F $c.feet), crossed $($c.crossings)" } else { 'gone' }))
            if ($ok -and -not $shotTaken) { Shot 'chase-across'; $shotTaken = $true }
        }
        $why = Get-Dev '/chase'
        Note "why chasers were led or let be, in frames: $($why.guideFrames | ConvertTo-Json -Compress)"
        Check ($climbed -eq $tries) "each chaser put on the bottom floor 8 to 14 steps from the way found it, climbed, crossed and reached the player ($climbed of $tries)"
        Get-Dev '/chase?clear=1' | Out-Null

        # The climb to the top with the chase on, a floor at a time, the player stood (held) at each floor's rim for 20
        # seconds, faster than the chasers follow: new chasers go on coming on every floor (unless six are already within
        # two floors of the player), and those left more than two floors below are taken out, so no more than six are
        # ever kept.
        $e = Get-Dev '/escape'
        $made0 = [int]$e.chase.spawned; $retired0 = [int]$e.retired
        Get-Dev '/chase?on=1' | Out-Null
        $dry = @(); $mostKept = 0; $farKept = 0
        for ($k = $n - 1; $k -ge 0; $k--) {
            $f = $p.floorList[$k]
            Clear-Screens
            Get-Dev "/place?floor=$($f.floor)&x=$($f.view[0])&y=$($f.view[1])&bearing=$($f.view[2])&pitch=0&hold=1" | Out-Null
            $made = [int](Get-Dev '/escape').chase.spawned
            $e = Wait-Escape 20 { param($q) Clear-Screens; $false }
            $kept = @($e.chasers).Count
            $far = @($e.chasers | Where-Object { [Math]::Abs(([int][char]$_.floor) - ([int][char]$f.floor)) -gt 2 }).Count
            $mostKept = [Math]::Max($mostKept, $kept); $farKept = [Math]::Max($farKept, $far)
            $new = [int]$e.chase.spawned - $made
            Note "climbing, on $($f.floor): $new new chaser(s) in 20 s; $kept kept ($($e.chasersNearPlayer) within two floors); taken out so far $([int]$e.retired - $retired0)"
            if ($new -lt 1 -and [int]$e.chasersNearPlayer -lt [int]$e.chase.cap) { $dry += $f.floor }
        }
        $e = Get-Dev '/escape'
        $madeClimbing = [int]$e.chase.spawned - $made0
        Note "over the climb: $madeClimbing chasers made, $([int]$e.retired - $retired0) taken out, at most $mostKept kept at once (before, no more came once 24 were kept anywhere in the level)"
        Check ($dry.Count -eq 0) "new chasers came on every floor of the climb, or six were already near ($(if ($dry.Count) { 'none on ' + ($dry -join ', ') } else { 'all' }))"
        Check ($mostKept -le [int]$e.chase.cap -and $farKept -eq 0) "no more than the cap kept at once ($mostKept), none more than two floors from the player"
        $f = $p.floorList[0]
        Get-Dev "/place?floor=$($f.floor)&x=$($f.view[0])&y=$($f.view[1])&bearing=$($f.view[2])&pitch=0" | Out-Null
    }
    $exp1 = Get-Dev '/exp'
    # The game's escape drops magic beams from the ceiling near the player, the player's own by the game, so a monster
    # they kill gives experience as in the game: it is marked hurt by the player (in the game's output). What must not
    # come is experience from a monster the player did not hurt, such as one killed on another floor in its turn there.
    Note "the player's experience after taking the orb $($exp0.playerExp), after the chase $($exp1.playerExp); from monsters the player did not hurt $([int]$exp1.unexplainedExp - [int]$exp0.unexplainedExp); monsters marked hurt by the player $($exp1.hurtByPlayer); the last rise: $($exp1.lastExpRise)"
    Check ([int]$exp1.unexplainedExp -eq [int]$exp0.unexplainedExp) 'no experience from chasers the player did not hurt'

    # 6. Saved mid-escape, started again from the save: the orb carried, the same chasers, the chase going on.
    Clear-Screens
    $e = Get-Dev '/escape'
    $ids = @($e.chasers | ForEach-Object { $_.id })
    $saved = Get-Dev '/save'
    Note "saved mid-escape with $($ids.Count) chasers: $($saved | ConvertTo-Json -Compress)"
    # (The game's output is started afresh with the game: the first game's is kept beside it.)
    Copy-Item $log (Join-Path $shots "$tag-game-before-save.log") -ErrorAction SilentlyContinue
    Stop-Pit
    Note (Start-Pit $s $n $Slot)
    $e = Get-Dev '/escape'
    $back = @($e.chasers | ForEach-Object { $_.id })
    $missing = @($ids | Where-Object { $back -notcontains $_ })
    Note "after loading: in the pit $($e.inPit), holding the orb $($e.holdingOrb), orb in the pack $($e.orbInPack), $($back.Count) chasers ($(@($missing).Count) of those saved missing)"
    Check ($e.inPit -and $e.holdingOrb -and $e.orbInPack -eq 1) 'after loading, the pit with the orb carried'
    Check ($missing.Count -eq 0 -and $back.Count -ge $ids.Count) 'after loading, the same chasers'
    # (The cap may be full already: then the chasers there are the chase going on.)
    $e = Wait-Escape 45 { param($q) ($q.chase.spawned -ge 1 -or $q.chasersNearPlayer -ge $q.chase.cap) -and $q.sawFlash -and $q.sawShake }
    Check (($e.chase.spawned -ge 1 -or $e.chasersNearPlayer -ge $e.chase.cap) -and $e.sawFlash -and $e.sawShake) "after loading, the chase and the game's escape effects go on (made $($e.chase.spawned), $($e.chasersNearPlayer) near the player, flashes $($e.sawFlash), shakes $($e.sawShake))"

    # 7. Out through the door with the orb: the game's ending, and the mod lets go.
    $x = Get-Dev '/useexit'
    Note "the door used with the orb: looking at it '$($x.lookingAt)', message '$($x.message)', level changed $($x.levelChanged); after: level '$($x.after.level)' file '$($x.after.levelFile)', in the pit $($x.after.inPit), screen $($x.after.screen)"
    Check ($x.holdingOrbBefore -and $x.levelChanged -and $x.after.levelFile -eq 'levels/camp-ending.bin' -and -not $x.after.inPit) 'with the orb the door wins: the game''s ending (levels/camp-ending.bin)'
    Start-Sleep 6
    $e = Get-Dev '/escape'
    $left = Select-String -Path $log -Pattern 'left the pit with the orb' -Quiet
    $again = @(Select-String -Path $log -Pattern 'the tower is up|the saved tower is back').Count
    Note "6 s later: level file '$($e.levelFile)', in the pit $($e.inPit), monsters $($e.monsters), held back achievements $($e.heldAchievements -join ', ')"
    Check ($e.levelFile -eq 'levels/camp-ending.bin' -and -not $e.inPit -and $left -and $again -eq 1) 'the mod lets go: no pit made in the ending, the escape noted (what keeps a played game from making one)'
    # (Not Shot: the screens are taken away by a request that is answered only in a level of floors.)
    Get-Dev "/shot?name=$tag-ending&frames=70" | Out-Null
    $pictures += "$tag-ending"

    Stop-Pit
    # The game's push between two monsters pressed together once grew without end (a chaser against a resting bat).
    $broke = @(Select-String -Path $log -Pattern "a monster's speed broke")
    $held = @(Select-String -Path $log -Pattern "speed held").Count
    Check ($broke.Count -eq 0) "no monster's speed grew without end$(if ($broke.Count) { ": $($broke[0].Line)" }) ($held held back by the chase)"
    $errors = Get-Exceptions
    Check ($errors.Count -eq 0) "no exceptions in the game's log$(if ($errors.Count) { ": $($errors[0].Line)" })"
    Note "seed $s, $n floors: $(if ($fails -eq $before) { 'all held' } else { "$($fails - $before) FAILED" })"
    Copy-Item $log (Join-Path $shots "$tag-game.log") -Force
}

$where = ''
Note ''
Note "pictures to look at: $($pictures -join ', ')"
Note "failures: $fails"
exit $(if ($fails -eq 0) { 0 } else { 1 })
