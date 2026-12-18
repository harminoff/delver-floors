# The outdoor level's trial (Overworld.java, OVERWORLD.md): starts its own games from test\game and stops them.
# Makes the land from a seed (the town, its people, four entrances, three ruins, roads, lairs of the game's beasts and
# no people), walks from the town to every entrance, and does the elder's chain of quests (OverworldQuests): the chain
# checked (three lairs outdoors to clear first, then eight, small tasks first, every fetch after a smaller task in the
# same place), creatures of another lair and monsters killed in another place counted for nothing, a lair's first kill
# kept over a save outdoors and a start again, then each quest
# taken, its entrance gone into (one of the game's own dungeons, a maze, a pit and a stacked dungeon of ours), the task
# done there by the dev requests (/questkill, /questdeep, /takething), out again and handed in for the gold it named.
# The first kill is kept over a save made inside the game's own dungeon and a start again. Then the town's notice board
# (OverworldBoard): two notices swapped, then notices taken as they come up until every kind has been done (a clear, a
# kill, a deep, a gather, a rescue, a delivery to the hermit), each paid, a new notice up in its place. Then it goes into
# the maze again, saves there, starts the game again and leaves from the loaded save, the board as it was. Figures go to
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
    # Water lies below its banks: none level with or above the ground beside it, which looked laid on top of the land.
    $wc = Ask '/landcheck'
    $r.water = [ordered]@{ aboveLand = $wc.waterAboveLand; pools = $wc.pools }
    if ($wc.waterAboveLand -ne 0) { $fail += "water above its banks at $($wc.waterAboveLand) edges" }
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
    # The town's notice board (OverworldBoard). The beasts stay in the level while it is used: a lair held out by
    # /monsters?on=0 looks empty, and a notice put up for it then fills it again.
    Ask '/monsters?on=1' | Out-Null
    Clear-Screens
    $b = Ask '/board'
    $r.boardAtStart = [ordered]@{ notices = @($b.notices | Select-Object type, key, need, reward, brief); grounds = $b.grounds; hermit = $b.hermit; papers = $b.papersShown }
    if (@($b.notices | Where-Object { $_ }).Count -ne 3 -or $b.papersShown -ne 3 -or -not $b.hermit -or @($b.grounds).Count -lt 3) { $fail += 'the board has not three notices up, the hermit and the grounds' }
    Ask "/place?floor=A&x=$($b.board[0])&y=$($b.board[1] + 2.4)&bearing=270&pitch=-4" | Out-Null
    Ask "/shot?name=ow$Seed-board&frames=60" | Out-Null
    Ask "/place?floor=A&x=$([double]$b.hermit.at[0] + 0.8)&y=$([double]$b.hermit.at[1] + 4.5)&bearing=270&pitch=-8" | Out-Null
    Ask "/shot?name=ow$Seed-hermit&frames=60" | Out-Null
    # Two notices swapped: the first goes back up when the second is taken.
    $s0 = Ask '/boardtake?n=0'
    $s1 = Ask '/boardtake?n=1'
    $bs = Ask '/board'
    $r.boardSwap = [ordered]@{ first = $s0.held; second = $s1.held; said = $s1.said; states = @($bs.notices | ForEach-Object { $_.state }) }
    if ($bs.notices[0].state -ne 0 -or $bs.notices[1].state -ne 1 -or $bs.held.key -ne $bs.notices[1].key -or $bs.held.type -ne $bs.notices[1].type) { $fail += 'taking a second notice did not put the first back up' }
    # The task in hand on screen (OverworldTrack): the game's display shown for its picture, then hidden again.
    Ask "/place?floor=A&x=$($b.board[0])&y=$($b.board[1] + 2.4)&bearing=270&pitch=-4" | Out-Null
    Ask '/questtrack?ui=1' | Out-Null
    Start-Sleep 1
    $tr = Ask '/questtrack'
    Ask "/shot?name=ow$Seed-tracker&frames=60" | Out-Null
    Ask '/questtrack?ui=0' | Out-Null
    $r.tracker = $tr.lines
    if (-not $tr.visible -or -not @($tr.lines | Where-Object { $_ -like 'Notice: *' }).Count) { $fail += 'the notice in hand is not on screen' }
    $keysOut = @((Ask '/overworld').entrances | ForEach-Object { $_.key })
    $done = @{}
    $r.board = @()
    $boardPaid = 0
    for ($round = 0; $round -lt 16 -and $done.Count -lt 6; $round++) {
        Clear-Screens
        $b = Ask '/board'
        # A notice of a kind not done yet, if there is one up; else the first, so the board turns over.
        $k = -1
        for ($i = 0; $i -lt 3; $i++) { if ($k -lt 0 -and $b.notices[$i] -and -not $done.ContainsKey($b.notices[$i].type)) { $k = $i } }
        if ($k -lt 0) { $k = $round % 3 }
        $q = $b.notices[$k]
        $row = [ordered]@{ round = $round; slot = $k; type = $q.type; key = $q.key; need = $q.need; what = $q.what; reward = $q.reward; brief = $q.brief }
        if ($q.state -eq 0) { $row.asked = (Ask "/boardtake?n=$k").said }
        Start-Sleep 2   # the watch sees the beasts alive before any is killed
        $paid = 0
        switch ($q.type) {
            'deliver' {
                Ask "/place?floor=A&x=$([double]$b.hermit.at[0] + 0.8)&y=$([double]$b.hermit.at[1] + 1.8)&bearing=270&pitch=-4" | Out-Null
                $h = Ask '/hermit'
                $row.said = $h.said
                $paid = $h.paid
            }
            { $_ -in 'gather', 'clear' } {
                if ($q.key -like 'dfo-ground-*') {
                    $p = $q.key -split '-'
                    Ask "/place?floor=A&x=$([int]$p[4] + 0.5)&y=$([int]$p[5] + 4.5)&bearing=270&pitch=-10" | Out-Null
                    Ask "/shot?name=ow$Seed-b$round-$($q.type)-lying&frames=60" | Out-Null
                } else {
                    $lair = ((Ask '/overworld').beasts.lairs | Where-Object { $_.id -eq $q.key })
                    $row.aliveAtTake = $lair.alive
                    if ($q.type -eq 'clear' -and $lair.alive -ne $q.need) { $fail += "board round ${round}: the lair has $($lair.alive) alive, the notice asks for $($q.need)" }
                    $kill = Ask "/questkill?kind=job&n=$([Math]::Max($q.need, $lair.alive))"
                    $row.killed = $kill.killed
                    Clear-Screens
                    if ($lair.one) {
                        Ask "/place?floor=A&x=$($lair.one[0])&y=$($lair.one[1] + 3)&bearing=270&pitch=-8" | Out-Null
                        Ask "/shot?name=ow$Seed-b$round-$($q.type)-done&frames=60" | Out-Null
                    }
                }
                if ($q.type -eq 'gather') {
                    $row.gathered = (Ask '/questgather').took
                    Start-Sleep 1
                }
            }
            { $_ -in 'kill', 'deep', 'rescue' } {
                $n = [array]::IndexOf($keysOut, $q.key)
                Ask "/enter?n=$n" | Out-Null
                $in = Wait-Level $false
                Start-Sleep 1
                $row.inside = $in.level
                if ($in.travelKey -ne $q.key) { $fail += "board round ${round}: entrance $n led to $($in.travelKey)" }
                if ($q.type -eq 'kill') { $row.killed = (Ask "/questkill?kind=job&n=$($q.need)").killed }
                elseif ($q.type -eq 'deep') { Ask '/questdeep' | Out-Null; Start-Sleep 2 }
                else {
                    $row.lostLook = Ask '/questfind?look=1'
                    Ask "/shot?name=ow$Seed-b$round-rescue-lost&frames=60" | Out-Null
                    Ask '/questfind' | Out-Null
                    Start-Sleep 2
                }
                $row.news = (Ask '/quests').watch.lastNews
                $row.doneInside = (Ask '/questkill?n=0&kind=job').held.done   # the notice in hand, answered anywhere
                Ask '/leave' | Out-Null
                Wait-Level $true | Out-Null
            }
        }
        if ($q.type -ne 'deliver') {
            $held = (Ask '/board').held
            $row.held = $held
            if (-not $held.done) { $fail += "board round ${round}: the $($q.type) was not done ($($held.count) of $($held.need))" }
            $t = Ask "/boardtake?n=$k"
            $row.said = $t.said
            $paid = $t.paid
        }
        $after = Ask '/board'
        $row.paid = $paid
        $row.next = if ($after.notices[$k]) { $after.notices[$k].brief } else { $null }
        $boardPaid += $paid
        if ($paid -ne $q.reward -or $after.held -or -not $after.notices[$k] -or $after.notices[$k].state -ne 0 -or $after.papersShown -ne 3) { $fail += "board round ${round}: the $($q.type) paid $paid of $($q.reward), or no new notice went up" }
        $done[$q.type] = $true
        $r.board += $row
    }
    $b = Ask '/board'
    Start-Sleep 1
    if ((Ask '/questtrack').visible) { $fail += 'tasks on screen with none in hand' }
    $r.boardEnd = [ordered]@{ kindsDone = @($done.Keys); posted = $b.posted; paid = $b.paid; townsfolk = $b.townsfolk; gold = $b.gold; boardPaid = $boardPaid }
    foreach ($kind in 'clear', 'kill', 'deep', 'gather', 'rescue', 'deliver') { if (-not $done.ContainsKey($kind)) { $fail += "the board never gave a $kind" } }
    if ($done.ContainsKey('rescue') -and $b.townsfolk -lt 1) { $fail += 'no one rescued is in the town' }
    if ($b.townsfolk -gt 0) {
        Ask "/place?floor=A&x=$($w.town[0] + 0.5)&y=$($w.town[1] + 6.5)&bearing=270&pitch=-4" | Out-Null
        Ask "/shot?name=ow$Seed-townsfolk&frames=60" | Out-Null
    }
    $r.gold = (Ask '/overworld').gold
    $boardBefore = $b
    # The quest log (OverworldLog): every quest paid is in it, and its figures tally with the elder's and the board's.
    $qlog = Ask '/questlog'
    $elderGold = ($chain | Measure-Object reward -Sum).Sum
    $r.questLog = [ordered]@{ done = @($qlog.done).Count; figures = $qlog.figures; elder = $qlog.elder; notice = $qlog.notice; newest = @($qlog.done | Select-Object -First 3) }
    if (@($qlog.done).Count -ne $chain.Count + $b.paid -or $qlog.figures."Elder's quests" -ne "$($chain.Count) of $($chain.Count)" -or [int]$qlog.figures.'Notices done' -ne $b.paid -or [int]$qlog.figures.'Gold from quests' -ne $elderGold + $boardPaid -or [int]$qlog.figures.'Townsfolk rescued' -ne $b.townsfolk) { $fail += 'the quest log does not tally with the quests paid' }
    # Its three pages, each pictured; the window turned to each by the page's name.
    Ask '/questlog?open=1&tab=current' | Out-Null
    foreach ($page in 'current', 'done', 'deeds') {
        $shown = Ask "/questlog?tab=$page"
        if (-not $shown.open -or $shown.tab -ne $page) { $fail += "the quest log did not turn to its $page page" }
        Ask "/shot?name=ow$Seed-questlog-$page&frames=60" | Out-Null
    }
    Ask '/questlog?shut=1&tab=current' | Out-Null
    Start-Sleep 1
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
    $qa = Ask '/questlog'
    $r.questLogAfterLoad = [ordered]@{ done = @($qa.done).Count; figures = $qa.figures }
    foreach ($f in "Elder's quests", 'Notices done', 'Gold from quests', 'Townsfolk rescued', 'Places explored') { if ($qa.figures.$f -ne $qlog.figures.$f) { $fail += "the quest log's $f was not as it was over the save" } }
    if (@($qa.done).Count -ne @($qlog.done).Count) { $fail += 'the quest log lost quests done over the save' }
    $bl = Ask '/board'
    $r.boardAfterLoad = [ordered]@{ posted = $bl.posted; paid = $bl.paid; townsfolk = $bl.townsfolk; papers = $bl.papersShown; notices = @($bl.notices | ForEach-Object { $_.brief }) }
    if ($bl.posted -ne $boardBefore.posted -or $bl.paid -ne $boardBefore.paid -or $bl.townsfolk -ne $boardBefore.townsfolk -or (@($bl.notices | ForEach-Object { $_.key }) -join ',') -ne (@($boardBefore.notices | ForEach-Object { $_.key }) -join ',')) { $fail += 'the board was not as it was over the save' }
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
