# What a death is in an Adventure (OverworldDeath.java, docs/OVERWORLD.md): starts its own games from test\game and stops them.
#
#   own      Lost and Found in one of the game's own dungeons: a fire rested by, monsters killed, a death; woken by that
#            fire whole, the pack, gold and experience lying where the player fell and nothing else gone, the save still
#            there; in again, the monsters killed are back; saved there, the game started again, and all of it taken back.
#            A log of the story's woodlot (OverworldWood) is felled for it first and lost with the rest; then two deaths
#            outdoors, the second before the first's things are fetched: the log, the elder's, is still there to fetch.
#            A strongbox (OverworldStore) with an enchanted blade, a wand and arrows in it, and the pack's new place, are
#            as they were after every one of those deaths. Then the place laid to rest (the story's, OverworldStory): what is killed there stays dead after a rest.
#   floors   first a death at the looters' hands in the square, the day the ground splits: woken by the town's fire, they
#            leave the player be at first; then Lost and Found in a maze, a pit and a stacked dungeon of ours, on a floor below the first, with the elder's
#            thing in the pack; then a second death outdoors before it is fetched: the thing goes with the player's new
#            things, the rest is gone.
#   dying    the game saved and closed while the player lies dying: started again, they wake by the fire, nothing taken twice.
#   safe     Safe Return: woken by the town's fire (none rested at) with everything, and what was killed still dead.
#   castle   the story's castle: a fall at the top of it with the elder's last task in hand; woken by the fire at its
#            gate, the task still in hand, what was killed there back; its lord slain, a rest: none is back, twice; the story
#            ended, and a fall in the land after the ending: woken by the fire before the castle's gate, among the folk there.
#   one      One Life: no fires, and a death ends the game and deletes its save, as before there was a choice.
#
# Figures go to test\shots\death-<seed>.json, pictures beside it (death<seed>-*.png). A passing run is the figures, no
# exceptions in test\game.log (of every game started), and the pictures looked at.
#
#   .\tools\test-death.ps1 -Seed 9 [-Parts own,safe]
param(
    [string]$Seed = '9',
    [int]$Port = 47830,
    [int]$Slot = 6,
    [string]$Parts = 'own,floors,dying,safe,castle,one'
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$log = Join-Path $root 'test\game.log'
$u = "http://127.0.0.1:$Port"
$slotDir = Join-Path $root "test\game\save\$Slot"
$want = @($Parts -split '[,\s]+' | Where-Object { $_ })
foreach ($p in $want) { if ($p -notin 'own', 'floors', 'dying', 'safe', 'castle', 'one') { throw "no such part: $p" } }
$r = [ordered]@{ seed = $Seed }
$fail = @()
$script:exceptions = 0
$script:games = 0
$env:DELVERFLOORS_HOLDOPENINGS = '1'
# The log of each game is kept beside the figures, as the next one writes it anew.
function Ask($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content | ConvertFrom-Json }
# (The game's own screen after a death asks for a sound with no name, and logs an exception for it: not counted.)
function Count-Exceptions {
    if (Test-Path $log) { $script:exceptions += @(Select-String -Path $log -Pattern 'Exception|a frame failed|rules of death failed' -Context 1, 0 | Where-Object { $_.Context.PreContext -notmatch 'DelverAudio\] Error loading' }).Count }
}
# An Adventure begins with nothing (OverworldKit), and the elder's first jobs, which arm the player, are not done here: what
# they pay (OverworldWood.chores) is given and put on, as a player would have it by the day the ground splits.
function Earned { Ask ('/spar?wear=1&pack=' + [Uri]::EscapeDataString('Iron dagger^worn^^^1+Bread^normal^^^1+Iron sword^normal^^^1+Leather armor^normal^^^1+potion:health^normal^^^2+Shortbow^normal^^^1')) | Out-Null }
function Start-Game($rule, [switch]$Fresh) {
    if ($script:games++ -gt 0) { Count-Exceptions; Copy-Item $log (Join-Path $root "test\shots\death-$Seed-game$($script:games - 1).log") }
    if ($Fresh -and (Test-Path $slotDir)) { Remove-Item -Recurse -Force $slotDir }   # the test copy's own save, never the real game's
    & (Join-Path $PSScriptRoot 'run-test.ps1') -Level overworld -Seed $Seed -Port $Port -Slot $Slot -Settings "death=$rule" | Out-Null
    for ($i = 0; $i -lt 90; $i++) {
        Start-Sleep 1
        try { $d = Ask '/death'; if ($d.rule -and ($w = Ask '/overworld') -and ($w.levelOfFloors -or $w.travelKey -like 'dfo-*')) { Start-Sleep 1; if ($Fresh) { Earned }; return } } catch { }
    }
    throw 'the game did not come up'
}
# The land is quiet at first and its ways down shut (OverworldStory): the day the ground splits hurried through, its looters killed.
function Day-Done { Ask '/story?event=2' | Out-Null; Start-Sleep 1; Ask '/story?looters=kill' | Out-Null; Start-Sleep 1; Ask '/overlays?clear=1' | Out-Null }
function Stop-Game { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
function Go-In($n) {
    Ask "/enter?n=$n" | Out-Null
    for ($i = 0; $i -lt 120; $i++) {
        Start-Sleep -Milliseconds 500
        # The game pauses itself when its window is left, and a level gained opens a window: either holds the warp.
        try { Ask '/overlays?clear=1' | Out-Null; $w = Ask '/overworld'; if ($w.level -and -not $w.outdoors -and $w.travelKey -like 'dfo-*') { Start-Sleep 2; return (Ask '/overworld') } } catch { }
    }
    throw "entrance $n was not gone into: asked $($asked | ConvertTo-Json -Compress), window '$((Ask '/overlays').shown)', $(Ask '/overworld' | Select-Object outdoors, travelKey, player | ConvertTo-Json -Compress)"
}
# Dies here, and waits until the player is awake again.
function Fall($gold, $exp) {
    Ask '/overlays?clear=1' | Out-Null
    Ask "/die?gold=$gold&exp=$exp" | Out-Null
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep -Milliseconds 500
        try { Ask '/overlays?clear=1' | Out-Null; $d = Ask '/death'; if ($d.falls -and -not $d.fallen) { Start-Sleep 1; return (Ask '/death') } } catch { }
    }
    throw 'the player never woke'
}
function Check($ok, $said) { if (-not $ok) { $script:fail += $said; Write-Host "FAIL: $said" } }
# What is in the strongbox, each thing with the print of all of it (OverworldStore.info).
function Stored($s) { (@($s.stored | ForEach-Object { "$($_.name) x$($_.count) $($_.charges) [$($_.enchanted)] $($_.print)" }) | Sort-Object) -join '; ' }
function Same($a, $b) { ((@($a) | Sort-Object) -join ';') -eq ((@($b) | Sort-Object) -join ';') }
# Woken by a fire: where they stand, whole, the game not over and its save there.
function Check-Woken($d, $fire, $what) {
    $w = Ask '/overworld'
    $f = $d.fires | Where-Object { $_.id -eq $fire }
    $off = [Math]::Sqrt([Math]::Pow($w.player[0] - $f.stand[0], 2) + [Math]::Pow($w.player[1] - $f.stand[1], 2))
    Check ($w.outdoors -and $off -lt 0.6) "${what}: not woken by the fire ($off off, outdoors $($w.outdoors))"
    Check ($d.hp -eq $d.maxHp -and -not $d.dead -and -not $d.gameOver) "${what}: not whole and alive"
    Check (Test-Path (Join-Path $slotDir 'player.dat')) "${what}: the save is gone"
}

try {
    if ('own' -in $want) {
        Start-Game 'found' -Fresh
        Day-Done
        $b = Ask '/rest?n=1'
        Start-Sleep 1
        $b = Ask '/death'
        Check ($b.rested -eq 'dfo-fire-1' -and $b.turn -eq 1 -and $b.fires.Count -ge 5) 'the fire was not rested by'
        Ask "/shot?name=death$Seed-rest&frames=60" | Out-Null
        # A tree of the woodlot felled by the blade in hand, and its log picked up.
        Ask '/monsters?on=0' | Out-Null
        Ask '/chores?stand=tree&hp=1' | Out-Null
        Start-Sleep 1
        for ($i = 0; $i -lt 6 -and (Ask '/chores').logsLying -eq 0; $i++) { Ask '/exp?swing=1' | Out-Null; Start-Sleep 1 }
        Ask '/chores?stand=log' | Out-Null; Start-Sleep 1
        Ask '/chores?pick=1' | Out-Null; Start-Sleep 1
        Ask '/monsters?on=1' | Out-Null
        Check ("$((Ask '/death').pack -join ';')" -match ':Log x1') 'own: no log was felled and picked up'
        # A strongbox (OverworldStore), once the elder has told of the day, with three things in it, and the pack's new place.
        Ask '/story?act=3' | Out-Null
        $st = Ask '/store?gold=110&buy=1&give=1'
        foreach ($thing in 'Steel mace', 'Fire wand', 'Arrows') { $st = Ask "/store?put=$thing" }
        $kept = Stored $st
        $places = $st.places
        Check ($st.bought -and $st.gold -eq 0 -and @($st.stored).Count -eq 3 -and $st.pockets -eq 1) "own: no strongbox to try (bought $($st.bought), $(@($st.stored).Count) stored, $($st.pockets) places given)"
        $in = Go-In 0
        $d0 = Ask '/death'
        $k = Ask '/questkill?n=4&kind=any'
        Start-Sleep 1
        $after = (Ask '/overworld').monsters
        Ask '/lost?far=1' | Out-Null   # not at the door, where it would be walked into on coming back
        Start-Sleep 1
        $before = Ask '/death'
        $d = Fall 123 5
        Check-Woken $d 'dfo-fire-1' 'own'
        Ask "/shot?name=death$Seed-woken&frames=60" | Out-Null
        Check ($d.lost.key -eq $in.travelKey -and $d.lost.gold -eq 123 -and $d.gold -eq 0) 'own: the gold is not where the player fell'
        Check ($before.pack.Count -ge 3 -and $d.lost.things.Count -eq $before.pack.Count - 1 -and $d.pack.Count -eq 1 -and $d.held -eq $before.held -and (Same $d.worn $before.worn)) 'own: not the pack left, and the weapon and what is worn kept'
        $st = Ask '/store'
        $r.store = [ordered]@{ stored = $kept; afterTheFall = Stored $st; places = "$places, then $($st.places)" }
        Check ((Stored $st) -ceq $kept -and $st.places -eq $places -and $st.square) "own: the strongbox or the pack's places were not left alone by a death: $($r.store | ConvertTo-Json -Compress)"
        $in2 = Go-In 0
        $d2 = Ask '/death'
        Check ($d2.shownHere -eq 3) "own: what was lost is not shown ($($d2.shownHere))"
        Check ($d2.monsters -match '^(\d+) brought back of (\d+) missing' -and [int]$Matches[2] -ge 4 -and [int]$Matches[1] -ge [int]$Matches[2] - 1) "own: the monsters are not back: $($d2.monsters)"
        Ask '/lost?off=2' | Out-Null
        Ask "/shot?name=death$Seed-lost&frames=120" | Out-Null
        Ask '/questsave' | Out-Null
        Stop-Game
        Start-Game 'found'
        Start-Sleep 1
        $d3 = Ask '/death'
        Check ($d3.lost.gold -eq 123 -and $d3.shownHere -eq 3) 'own: what was lost is not there after a save and a start again'
        Ask '/lost?off=0' | Out-Null
        Start-Sleep 1
        $d4 = Ask '/death'
        Check (-not $d4.lost -and $d4.shownHere -eq 0 -and $d4.gold -eq 123 -and $d4.exp -ge $before.exp + 5 -and (Same $d4.pack $before.pack)) 'own: not everything was taken back as it was'
        Check ($d.lost.things -contains 'Log' -and "$($d4.pack -join ';')" -match ':Log x1') 'own: the log was not lost and taken back with the rest'
        Ask '/overlays?clear=1' | Out-Null
        Ask '/leave' | Out-Null
        Start-Sleep 3
        $one = Fall 7 0
        Ask '/place?floor=0&x=99.5&y=92.5' | Out-Null
        Start-Sleep 1
        $two = Fall 5 0
        $st = Ask '/store'
        $r.store.afterThree = "$(Stored $st) / $($st.places) places"
        Check ((Stored $st) -ceq $kept -and $st.places -eq $places) "own: the strongbox or the pack's places were not as they were after a save, a start again and two more deaths: $($r.store.afterThree)"
        $r.log = [ordered]@{ first = $one.lost.things; second = $two.lost.things; gold = $two.lost.gold }
        Check ($one.lost.things -contains 'Log' -and $two.lost.things -contains 'Log' -and $two.lost.things.Count -lt $one.lost.things.Count) "own: the log was not kept through a second death ($($one.lost.things -join ', ') / $($two.lost.things -join ', '))"
        $r.own = [ordered]@{ place = $d.lost.place; monsters = $in.monsters; written = $d0.monsters; afterKills = $after; back = $d2.monsters; monstersAgain = $in2.monsters; lost = $d.lost; packBefore = $before.pack; packAfter = $d4.pack; expBefore = $before.exp; expAfter = $d4.exp }
        # Laid to rest: monsters killed, the place left and laid to rest, a rest by the fire; in again, none is back, twice.
        # The deaths with the log leave the player outdoors, so in again first: killed there, they would be a lair's.
        # (Those missing are put back as the player comes in, a few frames after: counted only once that is done.)
        $first = (Go-In 0).monsters
        Start-Sleep 2
        $backFirst = (Ask '/death').monsters
        $full = (Ask '/overworld').monsters
        $k = Ask '/questkill?n=3&kind=any'
        Start-Sleep 1
        Ask '/overlays?clear=1' | Out-Null
        $o = Ask '/overworld'
        $left = $o.monsters
        Check (-not $o.outdoors -and $k.killed -eq 3) "at rest: three were not killed in the place ($($k.killed), outdoors $($o.outdoors))"
        Ask '/leave' | Out-Null
        for ($i = 0; $i -lt 60 -and -not (Ask '/overworld').outdoors; $i++) { Start-Sleep -Milliseconds 500 }
        Start-Sleep 1
        $laid = Ask '/story?rest=0'
        $r.atRest = [ordered]@{ laid = $laid.did; asCountedAtOnce = $first; broughtBack = $backFirst; full = $full; killed = $k.killed; left = $left; again = @() }
        foreach ($time in 1, 2) {
            $turn = (Ask '/rest?n=1').turn
            Start-Sleep 1
            $in3 = Go-In 0
            $d5 = Ask '/death'
            $r.atRest.again += "turn $((Ask '/death').turn): $($in3.monsters) monsters, $($d5.monsters)"
            Check ($in3.monsters -le $left -and $d5.monsters -like 'laid to rest: none brought back*') "at rest: monsters came back to a place laid to rest ($left left, $($in3.monsters) now, $($d5.monsters))"
            Ask '/leave' | Out-Null
            for ($i = 0; $i -lt 60 -and -not (Ask '/overworld').outdoors; $i++) { Start-Sleep -Milliseconds 500 }
            Start-Sleep 1
        }
        Stop-Game
    }
    if ('floors' -in $want) {
        Start-Game 'found' -Fresh
        # The raid: the day the ground splits as it goes, the looters come to by a player with one point of life left, and
        # their blow, not the test's, the death. No fire was rested by: woken by the town's, a few squares from them.
        Ask '/story?event=1' | Out-Null
        for ($i = 0; $i -lt 60; $i++) { $s = Ask '/story'; if ($s.step -ge 4) { break }; Start-Sleep -Milliseconds 500 }
        $lo = $s.looters[0]
        Ask '/overlays?clear=1' | Out-Null
        Ask "/place?floor=0&x=$($lo.at[0])&y=$($lo.at[1] + 2)&bearing=270" | Out-Null
        Ask '/god?on=0' | Out-Null
        Ask '/die?hp=1' | Out-Null
        $fell = $null
        for ($i = 0; $i -lt 120; $i++) { Start-Sleep -Milliseconds 250; $d = Ask '/death'; if ($d.fallen -or $d.dead) { $fell = $i * 0.25 }; if ($d.falls -and -not $d.fallen) { break } }
        $s1 = Ask '/story'
        Check ($d.falls -eq 1) 'the raid: the looters did not kill a player with one point of life left'
        Check-Woken (Ask '/death') 'dfo-fire-0' 'the raid'
        Start-Sleep 5
        $s2 = Ask '/story'
        $after = Ask '/death'
        Check (@($s2.looters).Count -eq 3 -and $s2.act -eq 2 -and @($s2.looters | Where-Object { $_.enemy }).Count -eq 0 -and $after.hp -eq $after.maxHp) "the raid: the looters did not leave a woken player be (act $($s2.act), $(@($s2.looters).Count) looters, $(@($s2.looters | Where-Object { $_.enemy }).Count) enemies, $($after.hp) of $($after.maxHp) life)"
        Ask '/god?on=1' | Out-Null
        Ask "/shot?name=death$Seed-raid-woken&frames=30" | Out-Null
        $t = Ask '/talk'
        $r.raid = [ordered]@{ fellAfter = $fell; wokenAt = $s1.looters; after5s = $s2.looters; lost = $d.lost; elder = $t.said }
        Day-Done
        Ask '/lost?off=0' | Out-Null
        Start-Sleep 1
        Check (-not (Ask '/death').lost) 'the raid: what was lost in the square was not taken back'
        Ask '/rest?n=0' | Out-Null
        $r.floors = @()
        foreach ($n in 1, 2, 3) {
            $in = Go-In $n
            Ask '/questdeep' | Out-Null
            Start-Sleep 1
            Ask '/freeze?on=1' | Out-Null
            Ask '/takething' | Out-Null
            Start-Sleep 1
            $before = Ask '/death'
            $low = (Ask '/overworld').player
            $d = Fall (50 + $n) 0
            Ask '/freeze?on=0' | Out-Null
            Check-Woken $d 'dfo-fire-0' $in.kind
            Check ($d.lost.key -eq $in.travelKey -and $d.lost.gold -eq 50 + $n -and $d.lost.things.Count -eq $before.pack.Count - 1) "$($in.kind): not everything left where the player fell"
            Go-In $n | Out-Null
            $there = Ask '/death'
            Check ($there.shownHere -eq 3) "$($in.kind): what was lost is not shown"
            Ask '/lost?off=2' | Out-Null
            Ask "/shot?name=death$Seed-$($in.kind)&frames=120" | Out-Null
            Ask '/lost?off=0' | Out-Null
            Start-Sleep 1
            $got = Ask '/death'
            Check (-not $got.lost -and $got.gold -eq 50 + $n -and (Same $got.pack $before.pack)) "$($in.kind): not everything was taken back"
            $r.floors += [ordered]@{ kind = $in.kind; floors = $in.floors; at = $low; lost = $d.lost.things; back = $there.monsters; pack = $got.pack }
            Ask '/overlays?clear=1' | Out-Null
            Ask '/leave' | Out-Null
            Start-Sleep 3
        }
        # The elder's thing from the last place is in the pack: left out in the land, then a second death before it is fetched.
        Ask '/place?floor=0&x=120.5&y=40.5' | Out-Null
        Start-Sleep 1
        $one = Fall 77 0
        Ask "/floorsmap?open=1&reveal=1" | Out-Null
        Ask "/shot?name=death$Seed-map&frames=60" | Out-Null
        Ask '/floorsmap?shut=1' | Out-Null
        Ask '/questlog?open=1&tab=current' | Out-Null
        Ask "/shot?name=death$Seed-log&frames=60" | Out-Null
        Ask '/questlog?shut=1' | Out-Null
        Ask '/place?floor=0&x=99.5&y=92.5' | Out-Null
        Start-Sleep 1
        $two = Fall 5 0
        $had = @($one.lost.things)
        Check ($two.lost.gold -eq 5 -and $one.lost.gold -eq 77) 'a second death did not leave the new gold alone'
        Check ($two.lost.things.Count -ge 1 -and $two.lost.things.Count -lt $had.Count) 'a second death did not leave only what a quest asks for'
        $r.second = [ordered]@{ first = $one.lost; second = $two.lost; message = $two.message; track = (Ask '/questtrack').lines }
        Stop-Game
    }
    if ('dying' -in $want) {
        Start-Game 'found' -Fresh
        Ask '/rest?n=3' | Out-Null
        Ask '/place?floor=0&x=120.5&y=40.5' | Out-Null
        Start-Sleep 1
        $before = Ask '/death'
        Ask '/die?gold=60' | Out-Null
        Start-Sleep 1
        $mid = Ask '/death'
        Ask '/questsave' | Out-Null
        Stop-Game
        Start-Game 'found'
        for ($i = 0; $i -lt 20; $i++) { $d = Ask '/death'; if (-not $d.fallen) { break }; Start-Sleep -Milliseconds 500 }
        Start-Sleep 1
        $d = Ask '/death'
        Check ($mid.dead -and $mid.fallen) 'the game was not saved while the player lay dying'
        Check-Woken $d 'dfo-fire-3' 'dying'
        Check ($d.lost.gold -eq 60 -and $d.lost.things.Count -eq $before.pack.Count - 1 -and $d.falls -eq 1) 'dying: what was lost is not as it was'
        $r.dying = [ordered]@{ mid = $mid.fallen; lost = $d.lost; falls = $d.falls }
        Stop-Game
    }
    if ('safe' -in $want) {
        Start-Game 'safe' -Fresh
        Day-Done
        $in = Go-In 1
        Ask '/questkill?n=4&kind=any' | Out-Null
        Start-Sleep 1
        Ask '/overlays?clear=1' | Out-Null
        $before = Ask '/death'
        $left = (Ask '/overworld').monsters
        $d = Fall 90 0
        Check-Woken $d 'dfo-fire-0' 'safe'
        Check (-not $d.lost -and $d.gold -eq 90 -and (Same $d.pack $before.pack) -and $d.held -eq $before.held -and $d.exp -eq $before.exp) 'safe: something was lost'
        $again = Go-In 1
        Check ($again.monsters -le $left) "safe: what was killed is back ($left left, $($again.monsters) now)"
        $r.safe = [ordered]@{ monsters = $in.monsters; left = $left; again = $again.monsters; pack = $d.pack }
        Stop-Game
    }
    if ('castle' -in $want) {
        Start-Game 'found' -Fresh
        Day-Done
        foreach ($n in 0..3) { Ask "/story?rest=$n" | Out-Null }
        Start-Sleep 1
        $asked = (Ask '/talk').held
        $k = Ask '/keep'
        Check ($asked.type -eq 'slay' -and $asked.key -eq $k.key) "castle: the last task was not given ($($asked | ConvertTo-Json -Compress))"
        function Fire($id) { [array]::IndexOf(@((Ask '/death').fires | ForEach-Object { $_.id }), $id) }
        function Out-Again { Ask '/overlays?clear=1' | Out-Null; Ask '/leave' | Out-Null; for ($i = 0; $i -lt 60 -and -not (Ask '/overworld').outdoors; $i++) { Start-Sleep -Milliseconds 500 }; Start-Sleep 1 }
        Ask "/rest?n=$(Fire 'dfo-fire-castle')" | Out-Null
        Start-Sleep 1
        # Four of the dead killed, and a fall at the top, by the lord.
        $in = Go-In $k.entrance
        $k1 = Ask '/questkill?n=4&kind=any'
        Start-Sleep 1
        $left = (Ask '/overworld').monsters
        Ask '/questdeep' | Out-Null
        Start-Sleep 1
        $d = Fall 50 0
        Check-Woken $d 'dfo-fire-castle' 'castle'
        Ask "/shot?name=death$Seed-castle-woken&frames=60" | Out-Null
        $held = (Ask '/quests').held
        Check ($d.lost.key -eq $k.key -and $d.lost.gold -eq 50) 'castle: what was lost does not lie in the castle'
        Check ($held.type -eq 'slay' -and $held.key -eq $k.key -and -not $held.done) 'castle: the last task was not kept through the death'
        $again = Go-In $k.entrance
        Start-Sleep 2
        $back = (Ask '/death').monsters
        $full = (Ask '/overworld').monsters
        $bosses = @((Ask '/boss').bosses)
        Check ($back -match '^(\d+) brought back of (\d+) missing' -and [int]$Matches[2] -ge 4 -and [int]$Matches[1] -ge [int]$Matches[2] - 1 -and $bosses.Count -eq 1 -and $bosses[0].maxHp -ge 100) "castle: the dead are not back, or their lord not as he was: $back, $($bosses.Count) lords"
        # The lord slain, and three more: a rest brings none back.
        $s = Ask '/questkill?n=1&kind=boss'
        Ask '/questkill?n=3&kind=any' | Out-Null
        Start-Sleep 1
        Check $s.held.done 'castle: the lord slain was not the task done'
        $slain = (Ask '/overworld').monsters
        $r.castle = [ordered]@{ monsters = $in.monsters; leftAfterFour = $left; back = $back; full = $full; afterTheLord = $slain; again = @() }
        Out-Again
        foreach ($time in 1, 2) {
            Ask "/rest?n=$(Fire 'dfo-fire-castle')" | Out-Null
            Start-Sleep 1
            $in3 = Go-In $k.entrance
            Start-Sleep 2
            $m = (Ask '/overworld').monsters; $said = (Ask '/death').monsters
            $r.castle.again += "$m monsters, $said"
            Check ($m -le $slain -and $said -like 'laid to rest: none brought back*' -and -not @((Ask '/boss').bosses | Where-Object { $_.active -and $_.hp -gt 0 }).Count) "castle: the dead are back with their lord slain ($slain left, $m now, $said)"
            Out-Again
            # The second time the elder has been told: the story has ended.
            if ($time -eq 1) { $t = Ask '/talk'; Start-Sleep 3; Ask '/overlays?clear=1' | Out-Null; Check ((Ask '/story').ended -and $t.said -match 'fire before its gate') 'castle: the story did not end, or no fire was told of' }
        }
        # The fire before its gate, with the castle the town's: rested by, and woken by.
        Ask "/rest?n=$(Fire 'dfo-fire-castle')" | Out-Null
        Start-Sleep 1
        Ask "/shot?name=death$Seed-gate-rest&frames=60" | Out-Null
        Ask '/place?floor=0&x=120.5&y=40.5' | Out-Null
        Start-Sleep 1
        $d = Fall 9 0
        Check-Woken $d 'dfo-fire-castle' 'the gate'
        Ask "/shot?name=death$Seed-gate-woken&frames=60" | Out-Null
        $r.castle.gate = [ordered]@{ rested = $d.rested; at = (Ask '/overworld').player }
        Stop-Game
    }
    if ('one' -in $want) {
        Start-Game 'one' -Fresh
        $d = Ask '/death'
        Check ($d.rule -eq 'one' -and $d.fires.Count -eq 0) 'one: there are fires'
        Ask '/questsave' | Out-Null
        Check (Test-Path (Join-Path $slotDir 'player.dat')) 'one: not saved'
        Ask '/die' | Out-Null
        for ($i = 0; $i -lt 30 -and (Test-Path (Join-Path $slotDir 'player.dat')); $i++) { Start-Sleep -Milliseconds 500 }
        Check (-not (Test-Path (Join-Path $slotDir 'player.dat'))) 'one: a death did not end the game'
        $r.one = [ordered]@{ fires = $d.fires.Count; saveDeleted = -not (Test-Path (Join-Path $slotDir 'player.dat')) }
        Stop-Game
    }
} finally {
    Stop-Game
    Count-Exceptions
    $r.exceptions = $script:exceptions
    if ($script:exceptions -gt 0) { $fail += "$($script:exceptions) lines with exceptions in the logs" }
    $r.failed = $fail
    $r | ConvertTo-Json -Depth 6 | Set-Content -Encoding utf8 (Join-Path $root "test\shots\death-$Seed.json")
}
if ($fail.Count) { Write-Host "FAILED:"; $fail | ForEach-Object { Write-Host "  $_" }; exit 1 }
Write-Host "passed: $Parts on seed $Seed"
