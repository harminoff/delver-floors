# The outdoor level's trial (Overworld.java, OVERWORLD.md): starts its own games from test\game and stops them.
# Makes the land from a seed (the town, its people, four entrances, three ruins, roads, lairs of the game's beasts and
# no people), walks from the town to every entrance, and does the elder's chain of quests (OverworldQuests): the chain
# checked (three lairs outdoors to clear first, then eight, small tasks first, every fetch after a smaller task in the
# same place), creatures of another lair and monsters killed in another place counted for nothing, a lair's first kill
# kept over a save outdoors and a start again, then each quest
# taken, its entrance gone into (one of the game's own dungeons, a maze, a pit and a stacked dungeon of ours), the task
# done there by the dev requests (/questkill, /questdeep, /takething), out again and handed in for the gold it named.
# The first kill is kept over a save made inside the game's own dungeon and a start again. Then it goes into the maze
# again, saves there, starts the game again and leaves from the loaded save. Figures go to
# test\shots\overworld-<seed>.json, pictures beside it (ow<seed>-*.png).
# A passing run is the figures, no exceptions in test\game.log (of every game started), and the pictures looked at.
#
#   .\tools\test-overworld.ps1 -Seed 1
param(
    [string]$Seed = '1',
    [int]$Port = 47830,
    [int]$Slot = 5
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$log = Join-Path $root 'test\game.log'
$u = "http://127.0.0.1:$Port"
$script:exceptions = 0
$script:games = 0
function Ask($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content | ConvertFrom-Json }
function Start-Game {
    # Each start writes test\game.log anew: the last game's exceptions are counted first.
    if ($script:games++ -gt 0 -and (Test-Path $log)) { $script:exceptions += @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count }
    & (Join-Path $PSScriptRoot 'run-test.ps1') -Level overworld -Seed $Seed -Port $Port -Slot $Slot | Out-Null
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep 2
        try { $w = Ask '/overworld'; if ($w.level) { return } } catch { }
    }
    throw 'the game did not come up'
}
# A monster killed by /questkill far from the player dies properly when they come near, and the experience can bring the
# game's level-up window, which holds the game still (no warp fires) until it is closed, as a player's choice would.
$script:screensCleared = @()
function Clear-Screens {
    for ($i = 0; $i -lt 3; $i++) {
        $o = Ask '/overlays?clear=1'
        if (-not $o.cleared) { break }
        $script:screensCleared += $o.shown
        Start-Sleep -Milliseconds 300
    }
}
function Wait-Level($outdoors) {
    for ($i = 0; $i -lt 60; $i++) {
        Start-Sleep 1
        try { $w = Ask '/overworld'; if ($w.level -and $w.outdoors -eq $outdoors) { Start-Sleep 2; return (Ask '/overworld') } } catch { }
    }
    throw "the game did not get $(if ($outdoors) { 'back outdoors' } else { 'inside' })"
}
$slotDir = Join-Path $root "test\game\save\$Slot"
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }   # the test copy's own save, never the real game's
$r = [ordered]@{ seed = $Seed; enterDidNothing = @() }
$fail = @()
Start-Game
try {
    do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
    $w = Ask '/overworld'
    $r.land = $w | Select-Object size, kind, things, trees, decorated, builtMs, open, water, sloped, steepest, land, town, houses, roads, tracks, rocks, bushes, props, ruins, shops
    $r.startedMs = [int]((Select-String -Path $log -Pattern 'loading: (\d+) ms' | Select-Object -Last 1).Matches[0].Groups[1].Value)
    $r.paths = Ask '/paths'
    $r.fps = (Ask '/fps?seconds=3').fps
    if (-not $w.outdoors -or $w.entrances.Count -ne 4) { $fail += 'not outdoors with four entrances' }
    if ($w.houses -lt 6 -or $w.ruins.Count -ne 3 -or $w.shops.Count -ne 4 -or -not $w.elder) { $fail += 'the town or the ruins are not all there' }
    if ($r.paths.differing -ne 0 -or $r.paths.gridDiffering -ne 0) { $fail += 'the quick path finding differs from the game''s' }
    Ask "/land?name=ow$Seed-land&scale=5" | Out-Null
    Ask "/shot?name=ow$Seed-start&frames=90" | Out-Null
    # The beasts outdoors (OverworldCreatures): lairs of the game's creatures, no people, the game's spawner off.
    $beasts = $w.beasts
    $r.lairs = @($beasts.lairs | Select-Object kind, place, at, alive)
    $r.otherMonsters = $beasts.otherMonsters
    $people = @($beasts.lairs | Where-Object { $_.kind -notin 'SPIDER', 'SLIME', 'BAT', 'WORM', 'EYE', 'VAMPIRE BAT' })
    if (@($beasts.lairs).Count -lt 6 -or $beasts.otherMonsters -ne 0 -or $people.Count -or $beasts.spawnMonsters) { $fail += 'the creatures outdoors are not the lairs of beasts alone' }
    foreach ($lair in $beasts.lairs) {
        if ($lair.alive -lt 2 -or $lair.alive -ne $lair.inLevel) { $fail += "the lair $($lair.id) has $($lair.alive) of $($lair.inLevel) alive" }
    }
    Ask "/monsters?on=0" | Out-Null   # held out of the level while looking and walking, so none stands in the way
    foreach ($ruin in $w.ruins) {
        Ask "/place?floor=A&x=$($ruin.at[0] + 0.5)&y=$($ruin.at[1] + 8.5)&bearing=270&pitch=0" | Out-Null
        Ask "/shot?name=ow$Seed-$($ruin.kind)&frames=90" | Out-Null
    }
    Ask "/monsters?on=1" | Out-Null
    foreach ($lair in $beasts.lairs) {
        $o = $lair.one
        Ask "/place?floor=A&x=$($o[0])&y=$($o[1] + 3)&bearing=270&pitch=-6" | Out-Null
        Ask "/shot?name=ow$Seed-lair-$($lair.kind -replace ' ', '')-$($lair.at[0])&frames=60" | Out-Null
    }
    Ask "/monsters?on=0" | Out-Null
    Ask "/place?floor=A&x=$($w.town[0] + 0.5)&y=$($w.town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
    # On foot to every entrance, over the slopes and through the water.
    $r.walks = @()
    foreach ($e in $w.entrances) {
        $g = Ask "/goto?x=$($e.at[0])&y=$($e.at[1] + 3)&speed=0.08&seconds=150"
        $r.walks += [ordered]@{ to = $e.name; arrived = $g.arrived; replans = $g.replans }
        if (-not $g.arrived) { $fail += "could not walk to $($e.name)" }
    }
    Ask "/monsters?on=1" | Out-Null
    Ask '/enter?n=0&look=1' | Out-Null
    Ask "/shot?name=ow$Seed-entrance&frames=90" | Out-Null
    # The elder's chain (OverworldQuests): small tasks first, then the fetches; every entrance a small task and a fetch.
    $goldBefore = (Ask '/overworld').gold
    $first = Ask '/talk'
    $r.firstWord = $first.said
    $chain = @((Ask '/quests').quests)
    $r.chainAsBegun = $chain | Select-Object type, key, ring, need, reward
    $keys = @($w.entrances | ForEach-Object { $_.key })
    $clears = @($chain | Where-Object { $_.type -eq 'clear' }).Count
    if ($chain.Count -ne 8 + $clears -or $clears -ne 3) { $fail += "the chain has $($chain.Count) quests, $clears of them lairs, not 3 and 8" }
    if (@($chain[0..2] | Where-Object { $_.type -ne 'clear' }).Count -or $first.held.type -ne 'clear') { $fail += 'the chain does not begin with the lairs to clear' }
    if ($chain[$clears].type -ne 'kill' -or $chain[$clears].key -ne $keys[0]) { $fail += 'the first quest past the lairs is not a kill in the nearest entrance' }
    foreach ($t in 'clear', 'kill', 'deep', 'slay', 'fetch') { if (-not @($chain | Where-Object { $_.type -eq $t }).Count) { $fail += "no $t in the chain" } }
    for ($i = 0; $i -lt $chain.Count; $i++) {
        $c = $chain[$i]
        if ($c.type -ne 'fetch') { continue }
        $smallAt = [array]::IndexOf(@($chain | ForEach-Object { if ($_.type -ne 'fetch') { $_.key } else { '' } }), $c.key)
        $small = $chain[$smallAt]
        if ($smallAt -lt 0 -or $smallAt -gt $i -or $small.reward -ge $c.reward) { $fail += "the fetch from $($c.key) does not come after a smaller task there" }
    }
    if ($chain[$clears].type -eq 'fetch' -or $chain[$clears + 1].type -eq 'fetch') { $fail += 'the chain does not start with two small tasks past the lairs' }
    # Each quest of the chain in turn: the task taken, in by its entrance, done, out again to the same spot, handed in.
    $r.chain = @()
    $paidAll = 0
    $taken = @{}
    $firstKill = $true
    $firstClear = $true
    for ($step = 0; $step -lt $chain.Count; $step++) {
        $held = (Ask '/quests').held
        if (-not $held) { $fail += "step ${step}: the elder gave no task"; break }
        $quest = $chain | Where-Object { $_.type -eq $held.type -and $_.key -eq $held.key } | Select-Object -First 1
        if ($held.type -eq 'clear') {
            # A lair outdoors: creatures of another lair killed count for nothing; its own, killed, do (the first kept over
            # a save outdoors and a start again); then back to the elder.
            $lair = (Ask '/overworld').beasts.lairs | Where-Object { $_.id -eq $held.key }
            # A lair thinned before it was asked for (the other lair's creature killed above may be of it) has those counted.
            $row = [ordered]@{ step = $step; type = 'clear'; key = $held.key; kind = $lair.kind; place = $lair.place; need = $held.need; countGiven = $held.count; aliveBefore = $lair.alive; reward = $quest.reward }
            if ($lair.alive -ne $held.need - $held.count) { $fail += "step ${step}: the lair $($held.key) has $($lair.alive) alive, with $($held.count) of $($held.need) counted" }
            Ask "/place?floor=A&x=$($lair.one[0])&y=$($lair.one[1] + 3)&bearing=270&pitch=-6" | Out-Null
            Start-Sleep 1
            Ask "/shot?name=ow$Seed-q$step-clear-in&frames=60" | Out-Null
            if ($firstClear) {
                $firstClear = $false
                $k = Ask '/questkill?n=1&kind=other'
                $row.otherKilled = $k.names
                $row.countAfterOther = $k.count
                if ($k.killed -lt 1 -or $k.count -ne 0) { $fail += 'a creature of another lair counted for the first lair' }
                $row.firstKill = (Ask '/questkill?n=1').count
                $row.saved = Ask '/questsave'
                & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null
                Start-Game
                do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
                $row.countAfterLoad = (Ask '/quests').held.count
                $row.aliveAfterLoad = ((Ask '/overworld').beasts.lairs | Where-Object { $_.id -eq $held.key }).alive
                if ($row.countAfterLoad -ne 1 -or $row.aliveAfterLoad -ne $held.need - 1) { $fail += "the lair's first kill was not kept over a save outdoors ($($row.countAfterLoad) counted, $($row.aliveAfterLoad) alive)" }
                Start-Sleep 1
                $done = Ask "/questkill?n=$($held.need - 1)"
            } else { $done = Ask "/questkill?n=$($held.need - $held.count)" }
            $row.killed = $done.names
            $row.count = $done.held.count
            if (-not $done.held.done) { $fail += "step ${step}: the lair $($held.key) was not cleared ($($done.held.count) of $($held.need))" }
            $row.news = (Ask '/quests').watch.lastNews
            $row.aliveAfter = ((Ask '/overworld').beasts.lairs | Where-Object { $_.id -eq $held.key }).alive
            Ask "/shot?name=ow$Seed-q$step-clear-done&frames=30" | Out-Null
            Clear-Screens
            $t = Ask '/talk'
            $row.said = $t.said
            $row.paid = $t.paid
            $paidAll += $t.paid
            $after = @((Ask '/quests').quests) | Where-Object { $_.type -eq 'clear' -and $_.key -eq $held.key }
            if ($t.paid -ne $quest.reward -or $after.state -ne 2) { $fail += "step ${step}: the lair $($held.key) paid $($t.paid), not $($quest.reward)" }
            $r.chain += $row
            continue
        }
        if ($held.type -eq 'kill' -and $firstKill) {
            # Kills elsewhere do not count: with the first kill in hand, monsters are killed in the second entrance.
            Clear-Screens
            Ask '/enter?n=1' | Out-Null
            $in = Wait-Level $false
            $qe = Ask '/quests'
            $k = Ask '/questkill?n=2&kind=any'
            $r.killedElsewhere = [ordered]@{ in = $in.travelKey; killed = $k.killed; names = $k.names; countAfter = $k.count; thingsLying = $qe.lying; marked = $qe.marked; orbsLying = $in.orbsLying }
            if ($k.killed -lt 1 -or $k.count -ne 0) { $fail += 'monsters killed in another place counted for the first quest' }
            Ask '/leave' | Out-Null
            Wait-Level $true | Out-Null
        }
        $n = [array]::IndexOf($keys, $held.key)
        # Should an entrance fired do nothing, what it answered, the warps' state and what is on screen are kept, and it
        # is fired once more.
        Clear-Screens
        $entered = Ask "/enter?n=$n"
        try { $in = Wait-Level $false } catch {
            $qd = Ask '/quests'
            $od = Ask '/overworld'
            $shown = try { (Ask '/overlays').shown } catch { 'not answered' }
            Ask "/shot?name=ow$Seed-q$step-did-nothing&frames=30" | Out-Null
            $r.enterDidNothing += @([ordered]@{ step = $step; n = $n; key = $held.key; answered = $entered; warps = $qd.warps; holdingOrb = $qd.holdingOrb; level = $od.level; travelKey = $od.travelKey; player = $od.player; onScreen = $shown })
            Clear-Screens
            $fail += "step ${step}: entrance $n did nothing the first time"
            Ask "/enter?n=$n" | Out-Null
            try { $in = Wait-Level $false } catch { $fail += "step ${step}: entrance $n did nothing the second time either"; break }
        }
        Start-Sleep 1   # the watch looks round on arriving (30 frames in)
        $q = Ask '/quests'
        Ask "/shot?name=ow$Seed-q$step-$($held.type)-in&frames=120" | Out-Null
        $row = [ordered]@{ step = $step; type = $held.type; entrance = $w.entrances[$n].name; key = $held.key; need = $held.need; what = $held.what; reward = $quest.reward
            level = $in.level; kind = $in.kind; floors = $in.floors; monsters = $in.monsters; ofKind = $q.watch.ofKind; bosses = $q.watch.bosses; putIn = $q.watch.putIn
            orbsLying = $in.orbsLying; thingsLying = $q.lying; marked = $q.marked }
        if ($in.travelKey -ne $held.key) { $fail += "step ${step}: entrance $n led to $($in.travelKey)" }
        if ($n -gt 0 -and -not $in.levelOfFloors) { $fail += "entrance $n is not a level of floors" }
        $expectLying = if ($taken.ContainsKey($held.key)) { 0 } else { 1 }
        if ($q.lying -ne $expectLying -or $q.marked -ne 1 -or $in.orbsLying -ne 0) { $fail += "step ${step}: the quest's thing is not there once, in place of the orb" }
        switch ($held.type) {
            'kill' {
                if ($q.watch.ofKind -lt $held.need - $held.count) { $fail += "step ${step}: too few $($held.what) here to kill" }
                if ($firstKill) {
                    # One killed, the game saved where the player stands, started again: the kill is kept.
                    $row.firstKill = (Ask '/questkill?n=1').count
                    $row.saved = Ask '/questsave'
                    & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null
                    Start-Game
                    Start-Sleep 3
                    $loadedIn = Ask '/overworld'
                    $row.countAfterLoad = (Ask '/quests').held.count
                    $row.loadedIn = $loadedIn.travelKey
                    if ($loadedIn.travelKey -ne $held.key -or $row.countAfterLoad -ne 1) { $fail += 'the first kill was not kept over a save and load inside the game''s own dungeon' }
                    $done = Ask "/questkill?n=$($held.need - 1)"
                } else { $done = Ask "/questkill?n=$($held.need)" }
                $firstKill = $false
                $row.killed = $done.names
            }
            'deep' { $row.bottom = Ask '/questdeep'; Start-Sleep 2; $done = [pscustomobject]@{ held = (Ask '/quests').held } }
            'slay' { $done = Ask '/questkill?n=1'; $row.killed = $done.names }
            'fetch' { $row.taken = (Ask '/takething').taken; $taken[$held.key] = $true; $done = [pscustomobject]@{ held = (Ask '/quests').held }
                if (-not $row.taken) { $fail += "step ${step}: the thing could not be taken" } }
        }
        $row.count = $done.held.count
        $row.doneInside = $done.held.done
        if ($held.type -ne 'fetch') {
            if (-not $done.held.done) { $fail += "step ${step}: the $($held.type) in $($held.key) was not done ($($done.held.count) of $($held.need))" }
            $row.news = (Ask '/quests').watch.lastNews
            Ask "/shot?name=ow$Seed-q$step-$($held.type)-done&frames=30" | Out-Null
        }
        if ($n -eq 1 -and $held.type -eq 'fetch') { try { Ask '/useexit' | Out-Null } catch { } }   # the maze: left by its door, as a player does
        else { Ask '/leave' | Out-Null }
        $out = Wait-Level $true
        $row.backAt = $out.player
        if ([Math]::Abs($out.player[0] - $w.entrances[$n].at[0]) -gt 1.5) { $fail += "step ${step}: came back somewhere else" }
        $t = Ask '/talk'
        $row.said = $t.said
        $row.paid = $t.paid
        $row.gold = $t.gold
        $paidAll += $t.paid
        $after = @((Ask '/quests').quests) | Where-Object { $_.type -eq $held.type -and $_.key -eq $held.key }
        if ($t.paid -ne $quest.reward -or $after.state -ne 2) { $fail += "step ${step}: the $($held.type) in $($held.key) paid $($t.paid), not $($quest.reward)" }
        $r.chain += $row
    }
    $q = Ask '/quests'
    $r.quests = $q.quests | Select-Object type, key, state, need, reward, what; $r.gold = $q.gold; $r.paid = $paidAll
    $sum = ($chain | Measure-Object reward -Sum).Sum
    if ($q.gold -ne $goldBefore + $sum -or @($q.quests | Where-Object { $_.state -ne 2 }).Count -or $q.held) { $fail += "the chain was not all done and paid for ($($q.gold) gold, wanted $($goldBefore + $sum))" }
    $r.lastWord = (Ask '/talk').said
    # Still only the lairs' beasts outdoors, the three cleared ones empty.
    $end = (Ask '/overworld').beasts
    $r.beastsAtEnd = [ordered]@{ otherMonsters = $end.otherMonsters; otherNames = $end.otherNames; lairs = @($end.lairs | Select-Object kind, place, alive) }
    if ($end.otherMonsters -ne 0) { $fail += "monsters not of a lair came outdoors: $($end.otherNames -join ', ')" }
    foreach ($c in @($chain | Where-Object { $_.type -eq 'clear' })) {
        if (@($end.lairs | Where-Object { $_.id -eq $c.key -and $_.alive -gt 0 }).Count) { $fail += "the lair $($c.key) has creatures alive again" }
    }
    Ask "/shot?name=ow$Seed-back-out&frames=90" | Out-Null
    # Into the maze again: the saved one, its thing not put in again; saved there, the game started again, left from the loaded save.
    Clear-Screens
    Ask '/enter?n=1' | Out-Null
    $again = Wait-Level $false
    $qa = Ask '/quests'
    $r.mazeAgain = [ordered]@{ level = $again.level; kind = $again.kind; monsters = $again.monsters; orbsLying = $again.orbsLying; thingsLying = $qa.lying; marked = $qa.marked }
    if ($again.orbsLying -ne 0 -or $qa.lying -ne 0 -or $qa.marked -ne 1) { $fail += 'the maze was made anew, or its thing put in again' }
    Ask '/save' | Out-Null
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
Start-Game
try {
    $loaded = Ask '/overworld'
    $r.loaded = $loaded | Select-Object level, kind, floors, travelKey, gold, player
    if ($loaded.kind -ne 'maze' -or $loaded.gold -ne $r.gold) { $fail += 'the save made inside the maze did not load as it was' }
    Ask '/leave' | Out-Null
    $out = Wait-Level $true
    $r.outAfterLoad = $out | Select-Object level, kind, player, things
    $ql = Ask '/quests'
    $r.questsAfterLoad = $ql.quests
    if (@($ql.quests | Where-Object { $_.state -ne 2 }).Count -or $ql.quests.Count -ne $chain.Count) { $fail += 'the elder forgot the quests over the save' }
    Ask "/shot?name=ow$Seed-out-after-load&frames=90" | Out-Null
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
$r.screensCleared = $script:screensCleared
$r.exceptions = $script:exceptions + @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count
if ($r.exceptions -gt 0) { $fail += 'exceptions in test\game.log' }
$r.failed = $fail
$file = Join-Path $root "test\shots\overworld-$Seed.json"
$r | ConvertTo-Json -Depth 6 | Set-Content $file
Write-Host "Figures in $file"
if ($fail.Count) { Write-Host "FAILED: $($fail -join '; ')"; exit 1 } else { Write-Host 'Passed (now look at the pictures).' }
