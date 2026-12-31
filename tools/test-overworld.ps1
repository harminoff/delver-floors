# The outdoor level's trial (Overworld.java, docs/OVERWORLD.md): starts its own games from test\game and stops them.
# Makes the land from a seed (the town, its people, four entrances, three ruins, roads, lairs of the game's beasts and
# no people), walks from the town to every entrance, and does the elder's chain of quests (OverworldQuests): the chain
# checked (three lairs outdoors to clear first, then eight, small tasks first, every fetch after a smaller task in the
# same place), creatures of another lair and monsters killed in another place counted for nothing, a lair's first kill
# kept over a save outdoors and a start again, then each quest
# taken, its entrance gone into (one of the game's own dungeons, a maze, a pit and a stacked dungeon of ours), the task
# done there by the dev requests (/questkill, /questdeep, /takething), out again and handed in for the gold and the item
# it named (OverworldRewards: first a made-up run through levels 1 to 12 checks that every reward is at least as good as
# what was had and not much better). The board is shut until the elder's three lairs are cleared, and open after.
# The first kill is kept over a save made inside the game's own dungeon and a start again. Then the town's notice board
# (OverworldBoard): its window pictured (each notice's poster, reason and pay), two notices swapped, then notices taken as they come up until every kind has been done (a clear, a
# kill, a deep, a gather, a rescue, a delivery to the hermit), each paid, a new notice up in its place. Then it goes into
# the maze again, saves there, starts the game again and leaves from the loaded save, the board as it was. Figures go to
# test\shots\overworld-<seed>.json, pictures beside it (ow<seed>-*.png). The land's regions and its places of interest are
# checked and pictured first, and the sealed entrances far out found shut and walked into; they are held shut through the
# quests, then let go at the end: those due open (OverworldOpenings), a finished place falls in, the elder tells of it, the
# first opened is gone into, and it is all the same over a save outdoors and a start again.
# A passing run is the figures, no exceptions in test\game.log (of every game started), and the pictures looked at.
#
# It is in parts, all of them run when none is named, in this order (a new part is added the same way: its name in
# $known, and a block under "if (Want 'name')" where it belongs in the run):
#
#   land      the land, the new player with nothing and the story's record, the lairs (the fliers' heights), the ruins and
#             places pictured, the walks to the entrances, the sealed entrances shut
#   chores    the story's first jobs (OverworldWood), each done with what the ones before it paid: apples picked up for a
#             worn dagger, the dagger thrown away and another lent, trees felled by blows of it and their logs picked up,
#             a parcel lost, given again and taken by the hermit on foot, its armour put on, the pond's slimes fought
#             (/spar) with the sword and armour earned, a walk to the hill; two of them saved and started again half done
#   event     the story's day the ground splits (OverworldStory): the quiet before (no beasts, the
#             four mouths by the town shut and walked into, the board shut), saved and started again; the shaking, the
#             flash and the sky's turn, read and pictured as they go; the same from a save made as the ground shook, and
#             again from one made with the looters about; the looters, what the elder says, the mouths opened and gone
#             into, the lairs filled, the board open; four places laid to rest and the ending, by hand, not kept
#   chain     the elder's chain from its first word to its last (its first lairs walkers at level 1), and the rewards' sweep
#   ending    the elder's last task, given as the castle's gate opens (kept over a save outdoors): the castle gone into, its
#             people the game's dead, its lord looked at and slain, saved and loaded there; the elder told, the sky
#             clearing, the ending's card, the castle the town's (pictured before and after, walked into, its folk and
#             lights), all of it over a save and a start again, and a notice taken after it. The parts after it (the board,
#             the save, the openings) are then run in a land whose story has ended
#   board     the notice board, its window, every kind of notice, and the quest log
#   save      into the maze, saved there, the game started again and left from the loaded save
#   openings  the sealed entrances let go, the first gone into, and all of it over a save outdoors
#   castle    the story's castle, in games of its own from a new save: the hill walked to, the castle risen (saved
#             part-way up), its wards broken one by one, each stage asked for twice, saved, loaded and pictured with
#             everything drawn beside it; in by its gate, a fall and a waking by its fire, and out
#   store     what an Adventure gives to keep things in (OverworldStore), in games of its own from a new save: the smith
#             with nothing to offer before the day, everybody indoors while the looters are about and he back after, his price refused without the gold and paid with it; a plain blade, an
#             enchanted one, a wand with two charges, a potion and arrows put in, saved, started again and taken out as they
#             were, the arrows to those already carried; the elder's apples and his parcel locked away (not counted, none
#             given twice) and taken out; the pack's places, one as the elder has told of the day and one for each place
#             laid to rest; the story ended, and the strongbox before the castle's gate with the same things in it
#   finish    whether every quest can be finished (OverworldFinish), in a game of its own from a new save, and quick (3 to 4
#             minutes), to be run over many seeds: what each quest of the elder's and the board's asks for, every lair, ground
#             and mouth, reckoned to be there and walked to, in the quiet and after the day; each apple walked to and picked
#             up; the pond, the woodlot, the hermit, the hill and three lairs walked to; then things gone wrong and put
#             right: apples out of reach, asked for again, beasts astray and gone unseen, trophies, a notice's parcel lost;
#             and in each place by the town its bottom reached, its keepsake walked to, and put there again once lost
#
# (The day comes with the last of the first jobs, and the chain after it: run without the part "chores", "event" and "chain"
# do the jobs in short first.)
# A part run without those before it makes its own start where it has to, and leaves out what rests on them: the day
# the ground splits is hurried through by hand; a save without the chain finds the maze new, its thing lying;
# the openings without quests done open the first by hand, and nothing has been finished to fall in. Its figures then go
# to test\shots\overworld-<seed>-<parts>.json.
#
#   .\tools\test-overworld.ps1 -Seed 1
#   .\tools\test-overworld.ps1 -Seed 9 -Parts land,board -Port 47832
#   .\tools\test-overworld.ps1 -Seed 9 -Parts land -Settings 'death=safe'     # any setting of an Adventure, as run-test.ps1 takes them
param(
    [string]$Seed = '1',
    [int]$Port = 47830,
    [int]$Slot = 5,
    [string]$Parts = '',
    [string]$Settings = '',
    # The player the game makes, which an Adventure begins alike from either (OverworldKit: with nothing, at level 1).
    # kit: the one with its starting kit, in a slot where a game ended with 517 gold, which the game hands to the next.
    # bare: the one of a slot whose tutorial has not been seen (any slot never played in): an empty pack, level 2, 40 gold.
    [ValidateSet('kit', 'bare')][string]$Player = 'kit'
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$log = Join-Path $root 'test\game.log'
$u = "http://127.0.0.1:$Port"
$known = 'land', 'chores', 'event', 'chain', 'ending', 'board', 'save', 'openings', 'castle', 'store', 'finish'
# (A list arrives as one string, with commas from powershell -File and with spaces from a prompt: split here.)
$want = @($Parts -split '[,\s]+' | ForEach-Object { $_.Trim().ToLower() } | Where-Object { $_ })
foreach ($p in $want) { if ($p -notin $known) { throw "no such part: $p (the parts are $($known -join ', '))" } }
$whole = $want.Count -eq 0
if ($whole) { $want = $known }
function Want($part) { $want -contains $part }
$script:exceptions = 0
$script:games = 0
function Ask($path) { (Invoke-WebRequest -UseBasicParsing "$u$path" -TimeoutSec 300).Content | ConvertFrom-Json }
# The sealed entrances are held shut in every game this starts (it starts again more than once) until let go at the end.
$env:DELVERFLOORS_HOLDOPENINGS = '1'
function Start-Game {
    # Each start writes test\game.log anew: the last game's exceptions are counted first.
    if ($script:games++ -gt 0 -and (Test-Path $log)) { $script:exceptions += @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count }
    & (Join-Path $PSScriptRoot 'run-test.ps1') -Level overworld -Seed $Seed -Port $Port -Slot $Slot -Settings $Settings | Out-Null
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
function Wait-Fade { do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0) }
function Restart { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null; Start-Game }
# Walks at a shut mouth from 4 squares before it: how far north the player got (its face is 3 past its place).
function Walk-At($at) {
    Ask "/place?floor=A&x=$($at[0] + 0.5)&y=$($at[1] + 7)&bearing=270&pitch=0" | Out-Null
    $k = Ask '/walk?dx=0&dy=-1&speed=0.05&seconds=4'
    [double]($k.end -replace '^\(([^,]+), ([^,]+),.*$', '$2')
}
# North up to a shut door, which stops the player, then opened by the game's Use and gone through.
function Through-The-Door($x, $seconds) {
    Ask "/place?floor=A&x=$x&y=$((Ask '/overworld').player[1])&bearing=270&pitch=0" | Out-Null
    Ask '/walk?dx=0&dy=-1&speed=0.05&seconds=3' | Out-Null
    $before = Ask '/overworld'
    $doors = @(Ask '/use' | ForEach-Object { $_ })
    Start-Sleep 1
    Ask "/walk?dx=0&dy=-1&speed=0.05&seconds=$seconds" | Out-Null
    [ordered]@{ stopped = $before.outdoors -and @($doors | Where-Object { $_.state -eq 'OPENING' }).Count -eq 1; at = $before.player -join ','; opening = @($doors | Where-Object { $_.state -eq 'OPENING' } | ForEach-Object { $_.key }) -join ',' }
}
# A view of the castle, dx and dy squares from its middle and h over its ground (0: standing on the ground).
$views = [ordered]@{ air = 16, 24, 9, 235, -12; front = 0, 21, 3, 270, 2; gate = 0, 'r+4.5', 0, 270, 0; roofs = 0, 16, 15, 270, -40; left = -15, 17, 14, 310, -30; right = 15, -15, 14, 130, -30; back = '-r-6', '-r-6', 8, 45, -10 }
function Stand-To($k, $v) {
    $at = @(foreach ($d in $v[0], $v[1]) { if ("$d" -match '^(-?)r([+-][\d.]+)$') { [double]"$($Matches[1])$($k.half)" + [double]$Matches[2] } else { [double]$d } })
    $h = if ($v[2]) { "&feet=$($k.ground + $v[2])&hold=1" } else { '' }
    Ask "/place?floor=A&x=$($k.at[0] + 0.5 + $at[0])&y=$($k.at[1] + 0.5 + $at[1])&bearing=$($v[3])&pitch=$($v[4])$h" | Out-Null
}
$slotDir = Join-Path $root "test\game\save\$Slot"
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }   # the test copy's own save, never the real game's
# Whether the slot's tutorial has been seen is kept beside the slots (save\game_<slot>.dat), and says which player the
# game makes: written or taken away here, so a run is the same whatever was run in the slot before.
$progress = Join-Path $root "test\game\save\game_$Slot.dat"
if (Test-Path $progress) { Remove-Item -Force $progress }
if ($Player -eq 'kit') { New-Item -ItemType Directory -Force (Split-Path $progress) | Out-Null; [IO.File]::WriteAllText($progress, "{`n`"sawTutorial`": true, `"gold`": 517`n}") }
$r = [ordered]@{ seed = $Seed; parts = $want; settings = $Settings; player = $Player; enterDidNothing = @() }
$fail = @()
$chain = @()
$taken = @{}
$boardPaid = 0
$boardBefore = $null
$qlog = $null

# The lairs filled, looked at one by one, and the fliers' heights: run once the lairs have their creatures.
$Lairs = {
    # The beasts outdoors (OverworldCreatures): lairs of the game's creatures, no people, the game's spawner off.
    $beasts = $w.beasts
    $lairs = @($beasts.lairs | Where-Object { $_.id -notlike 'dfo-lair-pond*' })   # the pond's is cleared with the first jobs
    $r.lairs = @($lairs | Select-Object kind, place, at, alive)
    $r.otherMonsters = $beasts.otherMonsters
    $people = @($beasts.lairs | Where-Object { $_.kind -notin 'SPIDER', 'SLIME', 'BAT', 'WORM', 'EYE', 'VAMPIRE BAT' })
    if ($lairs.Count -lt 6 -or $beasts.otherMonsters -ne 0 -or $people.Count -or $beasts.spawnMonsters) { $fail += 'the creatures outdoors are not the lairs of beasts alone' }
    foreach ($lair in $lairs) {
        if ($lair.alive -lt 2 -or $lair.alive -ne $lair.inLevel) { $fail += "the lair $($lair.id) has $($lair.alive) of $($lair.inLevel) alive" }
    }
    Ask "/monsters?on=0" | Out-Null   # held out of the level while looking and walking, so none stands in the way
    foreach ($ruin in $w.ruins) {
        Ask "/place?floor=A&x=$($ruin.at[0] + 0.5)&y=$($ruin.at[1] + 8.5)&bearing=270&pitch=0" | Out-Null
        Ask "/shot?name=ow$Seed-$($ruin.kind)&frames=90" | Out-Null
    }
    Ask "/monsters?on=1" | Out-Null
    foreach ($lair in $lairs) {
        $o = $lair.one
        Ask "/place?floor=A&x=$($o[0])&y=$($o[1] + 3)&bearing=270&pitch=-6" | Out-Null
        Ask "/shot?name=ow$Seed-lair-$($lair.kind -replace ' ', '')-$($lair.at[0])&frames=60" | Out-Null
    }
    # The fliers (bats, floating eyes) keep within a blade's reach of the ground outdoors, where the roof is the sky
    # (OverworldCreatures.keepLow): stood by the first lair of them, their heights over the ground read for 20 seconds.
    $fl = @($beasts.lairs | Where-Object { $_.kind -in 'BAT', 'EYE', 'VAMPIRE BAT' } | Select-Object -First 1)
    if ($fl.Count) {
        Ask "/place?floor=A&x=$($fl[0].one[0])&y=$($fl[0].one[1] + 5)&bearing=270&pitch=4" | Out-Null
        $most = (Ask '/fliers').most
        $over = @()
        for ($i = 0; $i -lt 10; $i++) { Start-Sleep 2; $over += @((Ask '/fliers').fliers | Where-Object { $_.lair -eq $fl[0].id } | ForEach-Object { $_.over }) }
        $m = $over | Measure-Object -Average -Maximum
        $r.fliers = [ordered]@{ lair = $fl[0].id; mayBe = $most; samples = $over.Count; mean = [Math]::Round($m.Average, 2); highest = [Math]::Round($m.Maximum, 2) }
        # Pictured from a little further off, once the red of their blows has gone from the screen (a monster's
        # blow reddens it even when the player can't be hurt).
        Ask "/place?floor=A&x=$($fl[0].one[0])&y=$($fl[0].one[1] + 8)&bearing=270&pitch=2" | Out-Null
        $tries = 0
        do { Start-Sleep 1; $l = Ask '/layout'; $tries++ } while ($l.fade -gt 0 -and $tries -lt 20)
        Ask "/shot?name=ow$Seed-fliers&frames=30" | Out-Null
        # (One flown off a crag is over the low ground for a moment as it comes down: the mean is judged, the highest only kept.)
        if ($over.Count -lt 10 -or $m.Average -gt $most + 0.05) { $fail += "the fliers of $($fl[0].id) were $([Math]::Round($m.Average, 2)) over the ground on average, $([Math]::Round($m.Maximum, 2)) at most" }
    } else { $r.fliers = 'no lair of fliers in this land' }
}

# The sealed entrances let go (OverworldOpenings): run in the game the save was loaded in, or the first if no save is made.
$Openings = {
    # The ground splits (OverworldOpenings): let go, one sealed entrance opens for 10 quests done and one for every 5
    # more, its rocks gone and the game's warp in; the elder has a task there, and a place whose quests are done falls in
    # and leads somewhere new; the elder tells of it; it can be gone into; it stays open over a save.
    $op1 = Ask '/openings'
    # (They are counted from the day the ground split.)
    $wanted = @(0..3 | Where-Object { 10 + 5 * $_ -le $op1.done - [int]$op1.from }).Count
    $warpsBefore = @((Ask '/overworld').entrances | ForEach-Object { $_.key })
    Ask '/openings?hold=0' | Out-Null
    Start-Sleep 4
    # Too few quests done in this run (the chain and the board were not run): the first is opened by hand, and no place
    # has had its quests done, so none falls in.
    $byHand = $wanted -lt 1
    if ($byHand -and (Want 'chain') -and (Want 'board')) { $fail += "no sealed entrance was due to open for $($op1.done) quests done" }
    if ($byHand) { Ask '/openings?open=1' | Out-Null; $wanted = 1 }
    $op = Ask '/openings'
    $r.openings = [ordered]@{ done = $op.done; opened = $op.opened; wanted = $wanted; byHand = $byHand; reformed = $op.reformed; news = $op.news; sites = @($op.sites | ForEach-Object { "$($_.name) open $($_.open), $($_.rocks) rocks, warp $($_.warp)" }); warps = $op.warps }
    if ($op.opened -ne $wanted) { $fail += "$($op.opened) sealed entrances opened for $($op.done) quests done, not $wanted" }
    for ($i = 0; $i -lt @($op.sites).Count; $i++) {
        $st = $op.sites[$i]
        if ($i -lt $op.opened -and ($st.rocks -ne 0 -or -not $st.warp)) { $fail += "$($st.name) opened with $($st.rocks) rocks left, warp $($st.warp)" }
        if ($i -ge $op.opened -and ($st.rocks -lt 9 -or $st.warp)) { $fail += "$($st.name) was opened before its time" }
    }
    $qo = Ask '/quests'
    $first = $op.sites[0]
    if (-not @($qo.quests | Where-Object { $_.key -eq $first.key }).Count) { $fail += "the elder has no task in $($first.name)" }
    $warpsAfter = @((Ask '/overworld').entrances | ForEach-Object { $_.key })
    $fell = @($warpsBefore | Where-Object { $warpsAfter -notcontains $_ })
    $r.openings.fellIn = $fell
    if (-not $byHand -and ($op.reformed -lt 1 -or $fell.Count -ne $op.reformed)) { $fail += "no place fell in when the ground split ($($op.reformed), $($fell.Count) keys changed)" }
    $talk = Ask '/talk'
    $r.openings.elderSaid = $talk.said
    if ("$($talk.said)" -notmatch 'split') { $fail += 'the elder said nothing of the ground splitting' }
    Ask "/monsters?on=0" | Out-Null
    Ask "/place?floor=A&x=$($first.at[0] + 0.5)&y=$($first.at[1] + 8.5)&bearing=270&pitch=-4" | Out-Null
    Ask "/shot?name=ow$Seed-opened&frames=90" | Out-Null
    Ask "/monsters?on=1" | Out-Null
    $n = [array]::IndexOf($warpsAfter, $first.key)
    Clear-Screens
    Ask "/enter?n=$n" | Out-Null
    $inNew = Wait-Level $false
    $r.openings.inside = $inNew | Select-Object level, kind, floors, travelKey, monsters
    if ($inNew.travelKey -ne $first.key) { $fail += "the opened entrance led to $($inNew.travelKey), not $($first.key)" }
    Ask "/shot?name=ow$Seed-opened-in&frames=120" | Out-Null
    Ask '/leave' | Out-Null
    Wait-Level $true | Out-Null
    Ask '/save' | Out-Null
}

# The story's first jobs (OverworldWood.chores), the elder's before his first lair: done whole and pictured for the part
# "chores"; in short (stood at each place, a tree felled by one blow, nothing saved between) where the day or the chain
# needs them done. The last job's tablet is left lying on the hill: taken (Take-Tablet), it begins the day the ground splits,
# and handed in after it (Hand-In-Last) it is paid for.
$script:choreFail = @()
function Pack { @((Ask '/quests').pack) }
# Saved where the player stands, the game started again: what was had of the job in hand must be the same after.
# (The monsters held out of the level are put back first, or it is saved without them.)
function Save-Again($what, $before) {
    Ask '/monsters?on=1' | Out-Null
    Ask '/questsave' | Out-Null
    & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null
    Start-Game
    do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
    Start-Sleep 1
    $c = Ask '/chores'
    $after = [ordered]@{ count = (Ask '/quests').held.count; trees = $c.trees; apples = "$($c.applesCarried) carried, $($c.applesLying) lying"; logs = "$($c.logsCarried) carried, $($c.logsLying) lying" }
    if (($after | ConvertTo-Json -Compress) -ne ($before | ConvertTo-Json -Compress)) { $script:choreFail += "$what were not the same over a save and a start again: $($before | ConvertTo-Json -Compress), then $($after | ConvertTo-Json -Compress)" }
    $after
}
function Chore-State { $c = Ask '/chores'; [ordered]@{ count = (Ask '/quests').held.count; trees = $c.trees; apples = "$($c.applesCarried) carried, $($c.applesLying) lying"; logs = "$($c.logsCarried) carried, $($c.logsLying) lying" } }
# The elder paid for the job in hand: its gold, what he gives in the pack, and the next job asked.
function Chore-Paid($job, $gives, $row) {
    Clear-Screens
    $t = Ask '/talk'
    $pack = Pack
    $row.paid = $t.paid; $row.given = $t.given; $row.said = $t.said; $row.next = $t.held.type
    if ($t.paid -ne $job.reward) { $script:choreFail += "the $($job.type) of $($job.what) paid $($t.paid), not $($job.reward)" }
    foreach ($g in $gives) { if (@($pack | Where-Object { $_ -match $g }).Count -lt 1) { $script:choreFail += "the $($job.type) of $($job.what) gave no $g (the pack: $($pack -join ', '))" } }
    $row
}
# The test's player drinks, eats and drops nothing, so the elder's jobs, the quests and the notices fill the pack's 23
# places: before each, some of the potions and food they would have used by then is taken out when fewer than 4 are free.
# Each time is counted (the results' roomMade), and a pack still full after it is a failure of its own, told as that.
$r.roomMade = @()
function Make-Room($for) {
    $free = (Ask '/quests').packFree
    if ($free -ge 4) { return }
    $used = (Ask '/chores?room=6').used
    $now = (Ask '/quests').packFree
    $script:r.roomMade += "before ${for}: $free places free, $used things used, $now free"
    if ($now -lt 2) { $script:fail += "no room could be made in the pack before ${for}: $now places free, $used things used" }
}
# What has been earned put on as a player would, the best of it (the test's player opens no pack); what they then have.
function Wear { Ask '/spar?wear=1' }
# A fight fought out by the player with what they have (/spar: walks up, strikes, never steps back, drinks the potions they
# carry when nearly down): it must be won, or as many as came to them. Any that hung back are left to the test's own way of killing.
function Fight($id, $what) {
    $has = Wear
    $s = Ask "/spar?wear=1&id=$id&seconds=60&potions=$($has.potions)"
    if ($s.foes -lt 1 -or $s.died -or $s.blows -lt 1 -or $s.left -ge $s.foes) { $script:choreFail += "$what were too much for what the player had by then: $($s | ConvertTo-Json -Compress)" }
    "${what}: $($s.foes - $s.left) of $($s.foes) beaten with $($s.held) and armour $($s.armour) in $($s.seconds) s for $($s.lost) of $($s.life) life and $($s.drunk) of $($has.potions) potions$(if ($s.died) { ', and died' })"
}
function Do-Chores([bool]$full) {
    $script:choreFail = @()
    $out = [ordered]@{}
    $c = Ask '/chores'
    # Held out of the level while the player walks and fells (and put back before the elder asks for the pond's slimes: he
    # counts those living).
    Ask '/monsters?on=0' | Out-Null
    $jobs = @($c.chores)
    $out.begun = $c | Select-Object woodlot, trees, apples, pond, slimes, hill, hillName, castleSite
    $out.jobs = @($jobs | ForEach-Object { "$($_.type) $($_.need) $($_.what) ($($_.key)): $($_.pays)" })
    if (($jobs.type -join ',') -ne 'gather,gather,deliver,clear,visit') { $script:choreFail += "the first jobs are $($jobs.type -join ', ')" }
    if ($c.trees -lt 12 -or $c.trees -gt 25 -or $c.slimes -ne 3) { $script:choreFail += "$($c.trees) trees in the woodlot, $($c.slimes) slimes at the pond" }

    # 1. Apples: lying in their wood once asked for, used one by one as a player picks them up.
    $t = Ask '/talk'
    $row = [ordered]@{ asked = $t.said; lying = (Ask '/chores').applesLying }
    if ($t.said -notmatch 'quiet town' -or $t.said -match 'ground split') { $script:choreFail += "the elder's first words are not a quiet town's: $($t.said)" }
    if ($row.lying -lt $jobs[0].need) { $script:choreFail += "$($row.lying) apples lying, for $($jobs[0].need)" }
    if ($full) { Ask '/chores?stand=apple' | Out-Null; Ask "/shot?name=ow$Seed-chore-apple&frames=60" | Out-Null; $row.onScreen = (Ask '/questtrack').lines }
    for ($i = 1; $i -le $jobs[0].need; $i++) {
        $p = Ask '/chores?stand=apple'; Start-Sleep -Milliseconds 400
        $p = Ask '/chores?pick=1'; Start-Sleep -Milliseconds 400
        if ($full -and $i -eq 2) { Start-Sleep 1; $row.saved = Save-Again 'the apples' (Chore-State); Ask '/monsters?on=0' | Out-Null }
    }
    Start-Sleep 1
    $row.carried = (Ask '/chores').applesCarried; $row.count = (Ask '/quests').held.count; $row.news = (Ask '/quests').watch.lastNews
    if ($row.count -ne $jobs[0].need) { $script:choreFail += "$($row.count) apples counted of $($row.carried) carried" }
    $out.apples = Chore-Paid $jobs[0] @('Iron dagger', 'Bread') $row
    if ((Ask '/chores').applesCarried -ne $row.carried - $jobs[0].need) { $script:choreFail += 'the apples were not handed over' }
    # The dagger goes into the empty hand. Thrown away, another is lent when he is asked, and once.
    $row.has = (Ask '/story').has
    if ($row.has.held -ne 'Worn Iron dagger' -or $row.has.weapons -ne 1) { $script:choreFail += "the first blade is not in hand: $($row.has | ConvertTo-Json -Compress)" }
    if ($full) {
        Ask '/spar?wear=1&pack=Bread^normal^^^1' | Out-Null
        $row.lent = (Ask '/talk').said
        $two = (Ask '/talk').said
        $h = (Ask '/story').has
        if ($row.lent -notmatch 'nothing to cut with' -or $two -match 'nothing to cut with' -or $h.held -ne 'Worn Iron dagger' -or $h.weapons -ne 1) { $script:choreFail += "a blade lost was not lent again, once: $($row.lent) / $two / $($h | ConvertTo-Json -Compress)" }
    }

    # 2. Logs: trees felled by blows of the blade in hand, each leaving a log where it stood.
    $row = [ordered]@{ inHand = (Ask '/exp').inHand; blows = @(); trees = (Ask '/chores').trees }
    if ($full) { Ask '/chores?stand=lot' | Out-Null; Ask "/shot?name=ow$Seed-chore-woodlot&frames=60" | Out-Null }
    for ($i = 1; $i -le $jobs[1].need; $i++) {
        $s = Ask $(if ($full) { '/chores?stand=tree' } else { '/chores?stand=tree&hp=1' })
        Start-Sleep -Milliseconds 500
        if ($full -and $i -eq 1) { Ask "/shot?name=ow$Seed-chore-tree&frames=60" | Out-Null }
        $blows = 0
        while ((Ask '/chores').trees -eq $s.trees -and $blows -lt 12) { Ask '/exp?swing=1' | Out-Null; $blows++; Start-Sleep -Milliseconds 900 }
        $row.blows += $blows
        $down = Ask '/chores'
        if ($down.trees -ne $s.trees - 1 -or $down.logsLying -ne 1) { $script:choreFail += "tree ${i}: $($down.trees) of $($s.trees) standing after $blows blows, $($down.logsLying) logs lying" }
        if ($full -and $i -eq 1) {
            Ask "/shot?name=ow$Seed-chore-felled&frames=10" | Out-Null
            Start-Sleep 6   # the splinters gone, the log in view
            Ask "/place?floor=A&x=$($s.tree[0])&y=$($s.tree[1] + 1.2)&bearing=270&pitch=-28" | Out-Null
            Ask "/shot?name=ow$Seed-chore-log&frames=60" | Out-Null
            Ask "/place?floor=A&x=$($s.tree[0] - 1.2)&y=$($s.tree[1])&bearing=0&pitch=-28" | Out-Null
            Ask "/shot?name=ow$Seed-chore-log-side&frames=60" | Out-Null
        }
        Ask '/chores?stand=log' | Out-Null; Start-Sleep -Milliseconds 400
        Ask '/chores?pick=1' | Out-Null; Start-Sleep -Milliseconds 600
        if ($full -and $i -eq 2) { $row.saved = Save-Again 'the logs' (Chore-State); Ask '/monsters?on=0' | Out-Null }
    }
    $row.carried = (Ask '/chores').logsCarried; $row.count = (Ask '/quests').held.count
    if ($full) { Ask '/chores?stand=lot' | Out-Null; Ask "/shot?name=ow$Seed-chore-woodlot-after&frames=60" | Out-Null }
    if ($row.count -ne $jobs[1].need) { $script:choreFail += "$($row.count) logs counted of $($row.carried) carried" }
    $out.logs = Chore-Paid $jobs[1] @('Iron sword') $row
    if ((Ask '/chores').logsCarried -ne 0) { $script:choreFail += 'the logs were not handed over' }

    # 3. The parcel: in the pack as it is asked for, once; lost, given again; taken by the hermit; paid by the elder.
    $what = $jobs[2].what
    $row = [ordered]@{ parcel = @(Pack | Where-Object { $_ -eq $what }).Count }
    Ask '/talk' | Out-Null
    $row.afterAsking = @(Pack | Where-Object { $_ -eq $what }).Count
    if ($full) {
        # Put down and asked about, no second one is given: the elder says where it lies.
        Ask '/chores?drop=1' | Out-Null
        Start-Sleep 1
        $row.putDown = (Ask '/talk').said
        $two = @(Pack | Where-Object { $_ -eq $what }).Count
        $picked = (Ask '/chores?pick=1').picked
        if ($two -ne 0 -or $row.putDown -notmatch 'put it down' -or $picked -ne 1) { $script:choreFail += "a parcel put down was doubled ($two more given, $picked picked up again): $($row.putDown)" }
        Ask '/chores?lose=1' | Out-Null
        $row.lost = @(Pack | Where-Object { $_ -eq $what }).Count
        $row.givenAgain = (Ask '/talk').said
        $h = (Ask '/board').hermit.at
        $g = Ask "/goto?x=$($h[0])&y=$($h[1] + 1)&speed=0.08&seconds=115"
        if (-not $g.arrived) { $g = Ask "/goto?x=$($h[0])&y=$($h[1] + 1)&speed=0.08&seconds=115" }
        $row.walked = $g.arrived
        if (-not $g.arrived) { $script:choreFail += 'the hermit could not be walked to' }
        if ($row.lost -ne 0 -or $row.givenAgain -notmatch 'another') { $script:choreFail += 'a parcel lost was not given again' }
    }
    if ($row.parcel -ne 1 -or $row.afterAsking -ne 1 -or @(Pack | Where-Object { $_ -eq $what }).Count -ne 1) { $script:choreFail += "the parcel was in the pack $($row.parcel) times, $($row.afterAsking) after asking again" }
    Ask '/chores?stand=hermit' | Out-Null
    if ($full) { Ask "/shot?name=ow$Seed-chore-hermit&frames=60" | Out-Null }
    $hm = Ask '/hermit'
    Start-Sleep 1   # the lines on screen are made anew now and then
    $row.hermit = $hm.said; $row.hermitPaid = $hm.paid; $row.count = (Ask '/quests').held.count; $row.onScreen = (Ask '/questtrack').lines
    if ($hm.paid -ne 0 -or $row.count -ne 1 -or @(Pack | Where-Object { $_ -eq $what }).Count -ne 0) { $script:choreFail += "the hermit did not take the elder's parcel ($($hm.said))" }
    if ("$($row.onScreen)" -notmatch 'Back to the elder') { $script:choreFail += "the lines on screen after the parcel was taken: $($row.onScreen -join ' / ')" }
    Ask '/monsters?on=1' | Out-Null
    Start-Sleep 1
    $out.parcel = Chore-Paid $jobs[2] @('Leather armor') $row
    $row.has = Wear
    if ($row.has.worn -ne 'Leather armor' -or $row.has.held -ne 'Iron sword') { $script:choreFail += "the sword and the armour earned are not in use: $($row.has | ConvertTo-Json -Compress)" }

    # 4. The pond's slimes, a lair of their own, at level 1.
    Ask '/chores?stand=pond' | Out-Null
    $row = [ordered]@{ levels = @(((Ask '/overworld').beasts.lairs | Where-Object { $_.id -eq $jobs[3].key }).levels) }
    if ($full) { Ask "/shot?name=ow$Seed-chore-pond&frames=60" | Out-Null }
    Start-Sleep 1
    if ($full) { $row.fought = Fight $jobs[3].key 'the pond''s slimes'; Start-Sleep 1 }
    $left = $jobs[3].need - (Ask '/quests').held.count
    $k = if ($left) { Ask "/questkill?n=$left" } else { [pscustomobject]@{ names = @(); count = $jobs[3].need; killed = 0 } }
    $row.killed = $k.names; $row.count = $k.count; $row.news = (Ask '/quests').watch.lastNews
    if ($k.count -ne $jobs[3].need -or $k.killed -ne $left -or $row.levels[1] -ne 1) { $script:choreFail += "$($k.count) of the pond's slimes killed, of levels $($row.levels -join ' to ')" }
    $out.pond = Chore-Paid $jobs[3] @('[Pp]otion') $row

    # 5. The hill: a tablet lying before its lone stone, walked up to on foot, nothing counted until it is taken.
    Ask '/monsters?on=0' | Out-Null
    $row = [ordered]@{ before = (Ask '/quests').held.count }
    $hill = (Ask '/chores').hill
    if ($full) {
        $row.toldBefore = (Ask '/chores').choresDone
        # On foot from where a new game starts, to the tablet itself.
        Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
        $at = (Ask '/chores').tabletAt
        $g = Ask "/goto?x=$($at[0])&y=$($at[1])&speed=0.08&seconds=115&fine=1"
        Start-Sleep 1
        $p = (Ask '/chores').player
        $row.walked = [Math]::Sqrt([Math]::Pow($p[0] - $at[0], 2) + [Math]::Pow($p[1] - $at[1], 2)) -lt 1.2
        $row.walk = $g | Select-Object arrived, player, error
        if (-not $row.walked) { $script:choreFail += "the hill could not be walked to: $($g.error) $($g.player)" }
    }
    Start-Sleep 1
    $ch = Ask '/chores'
    $row.count = (Ask '/quests').held.count; $row.tablet = $ch.tabletAt; $row.carried = $ch.tabletCarried
    if ($full) { Ask "/place?floor=A&x=$($hill[0])&y=$($hill[1] + 7)&bearing=270&pitch=0" | Out-Null; Ask "/shot?name=ow$Seed-chore-hill&frames=60" | Out-Null }
    if ($row.before -ne 0 -or $row.count -ne 0 -or -not $row.tablet -or $row.carried) { $script:choreFail += "the tablet was counted $($row.before) in the town, $($row.count) on the hill before it was taken; it lies at $($row.tablet), $($row.carried) carried" }
    elseif ([Math]::Sqrt([Math]::Pow($row.tablet[0] - $hill[0], 2) + [Math]::Pow($row.tablet[1] - $hill[1], 2)) -gt 7) { $script:choreFail += "the tablet lies at $($row.tablet -join ', '), away from the hill's $($hill -join ', ')" }
    # The beasts back before he asks for the first lair, or he finds it empty and pays for it at once.
    Ask '/monsters?on=1' | Out-Null; Start-Sleep 1
    $out.hill = $row
    $script:last = [ordered]@{ job = $jobs[4]; row = $row; out = $out }
    $out
}
# The tablet taken from where it lies: counted, and the day begun, once. Taken by the test's own way of picking things up.
function Take-Tablet {
    Ask '/overlays?clear=1' | Out-Null
    $l = $script:last
    if (-not $l.row.tablet) { return }
    Ask "/place?floor=A&x=$($l.row.tablet[0])&y=$($l.row.tablet[1])&bearing=0&pitch=0" | Out-Null
    Start-Sleep -Milliseconds 400
    $l.row.picked = (Ask '/chores?pick=1').picked
    for ($i = 0; $i -lt 15 -and (Ask '/quests').held.count -ne 1; $i++) { Start-Sleep -Milliseconds 100 }
    $l.row.taken = (Ask '/quests').held.count
    if ($l.row.picked -ne 1 -or $l.row.taken -ne 1) { $script:choreFail += "the tablet was not taken: $($l.row.picked) picked up, $($l.row.taken) counted" }
}
# The day's shaking and the castle's rising over, and the eye given back (OverworldScene).
function Wait-Risen {
    for ($i = 0; $i -lt 80; $i++) { $s = Ask '/story'; if ($s.step -ge 3 -and -not $s.scene) { return $s }; Start-Sleep -Milliseconds 500 }
    $script:choreFail += "the day did not come to its end: step $($s.step), scene $($s.scene)"
}
# The last of them paid, with looters in the town: the tablet handed over, no task given. The story was told once, on the hill.
function Hand-In-Last {
    $l = $script:last
    Chore-Paid $l.job @('Shortbow', 'Arrows') $l.row | Out-Null
    $c = Ask '/chores'
    if ($c.tabletCarried) { $script:choreFail += 'the tablet was not handed over' }
    $l.out.told = $c.choresDone
    if ($c.choresDone -ne 1 -or $c.left -ne 0 -or $l.row.toldBefore) { $script:choreFail += "the story was told $($c.choresDone) times, with $($c.left) of the first jobs left" }
    if ($l.row.next -or $l.row.said -notmatch 'see them off') { $script:choreFail += "after the first jobs came a $($l.row.next), and he said: $($l.row.said)" }
}

# A run that stops on an error keeps the figures it had, with why it stopped among its failures.
trap {
    $r.stopped = "$_ (line $($_.InvocationInfo.ScriptLineNumber))"
    $r.failed = @($fail) + "stopped: $($r.stopped)"
    $r | ConvertTo-Json -Depth 6 | Set-Content (Join-Path $root "test\shots\overworld-$Seed-stopped.json")
    break
}
Start-Game
try {
    do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
    $w = Ask '/overworld'
    $town = $w.town   # (known to the game that made the land, not to one that loaded it)
    $keys = @($w.entrances | ForEach-Object { $_.key })
    # The four mouths by the town, shut in the quiet: by their record.
    $mouths = @((Ask '/openings').near)
    # The sealed entrances are held shut while the quests and the board are done, so the places they go to stay as they were.
    Ask '/openings?hold=1' | Out-Null
    # ------------------------------------------------------------------------------------------------------ land
    if (Want 'land') {
    $r.land = $w | Select-Object size, kind, things, trees, decorated, builtMs, open, water, sloped, steepest, land, town, houses, roads, tracks, rocks, bushes, props, ruins, shops
    $r.startedMs = [int]((Select-String -Path $log -Pattern 'loading: (\d+) ms' | Select-Object -Last 1).Matches[0].Groups[1].Value)
    $r.paths = Ask '/paths'
    $r.fps = (Ask '/fps?seconds=3').fps
    # A new Adventure's player (OverworldKit) has nothing: no blade, armour, potion, food or gold, at level 1 with 8 life,
    # whichever of its two the game made. And the story's record (OverworldStory), written with the land and on the player.
    $st = Ask '/story'
    $r.story = $st | Select-Object act, record, player, stage
    $r.kit = [ordered]@{ seenTo = $st.kit; has = $st.has; pack = (Ask '/death').pack }
    $h = $st.has
    if ($h.carried -or $h.held -or $h.worn -or $h.potionsKnown -or $h.gold -or $h.level -ne 1 -or $h.exp -or $h.hp -ne 8 -or $h.maxHp -ne 8 -or $st.kit -notmatch $(if ($Player -eq 'kit') { 'Iron dagger.*; 517 gold; from level 1 ' } else { '^taken: nothing; 40 gold; from level 2 ' })) { $fail += "the new player does not begin with nothing: $($h | ConvertTo-Json -Compress), $($st.kit)" }
    if ($st.act -ne 1 -or $st.record -ne 'story 1|1||0') { $fail += "the story's record is not as a new land's should be: $($st | Select-Object act, record, player | ConvertTo-Json -Compress)" }
    if (-not $w.outdoors -or $mouths.Count -ne 4 -or @($w.entrances).Count -ne 0) { $fail += 'not outdoors with four entrances' }
    if ($w.houses -lt 6 -or $w.ruins.Count -ne 3 -or $w.shops.Count -ne 4 -or -not $w.elder) { $fail += 'the town or the ruins are not all there' }
    # The town's folk (OverworldFolk): all of them there, and a way on foot to every place they go.
    $fk = Ask '/folk?ways=1'
    $r.folk = [ordered]@{ here = @($fk.folk).Count; places = $fk.places; noWayTo = $fk.noWayTo }
    if (@($fk.folk).Count -ne 21 -or @($fk.noWayTo).Count) { $fail += "the town's folk: $(@($fk.folk).Count) of 21, no way to $($fk.noWayTo -join '; ')" }
    # Those of the game's own camp, round the fire in the square (OverworldCamp): all four there, each with a word to say.
    $cp = Ask '/camp'
    if (@($cp.round | Where-Object { $_.here -and $_.speaks }).Count -ne 4) { $fail += 'they are not all round the fire in the square' }
    for ($k = 0; $k -lt 4; $k++) { if (-not (Ask "/camp?say=$k").said) { $fail += "nothing said by $($cp.round[$k].name)" } }
    if ($r.paths.differing -ne 0 -or $r.paths.gridDiffering -ne 0) { $fail += 'the quick path finding differs from the game''s' }
    Ask "/land?name=ow$Seed-land&scale=5" | Out-Null
    # Water lies below its banks: none level with or above the ground beside it, which looked laid on top of the land.
    $wc = Ask '/landcheck'
    $r.water = [ordered]@{ aboveLand = $wc.waterAboveLand; pools = $wc.pools }
    if ($wc.waterAboveLand -ne 0) { $fail += "water above its banks at $($wc.waterAboveLand) edges" }
    Ask "/shot?name=ow$Seed-start&frames=90" | Out-Null
    # The lairs are empty until the ground splits (the event's part looks at them filled).
    $r.lairsWaiting = @($w.beasts.waiting | ForEach-Object { "$($_.creatures) $($_.kind), level $($_.level), $($_.id)" })
    if (@($w.beasts.waiting).Count -lt 6 -or @($w.beasts.lairs | Where-Object { $_.id -notlike 'dfo-lair-pond*' }).Count -or $w.beasts.otherMonsters -ne 0) { $fail += 'the land is not quiet: creatures in it, or too few lairs waiting' }
    Ask "/monsters?on=0" | Out-Null
    Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
    # On foot to every entrance, over the slopes and through the water.
    $r.walks = @()
    foreach ($e in $mouths) {
        $g = Ask "/goto?x=$($e.at[0])&y=$($e.at[1] + 5)&speed=0.08&seconds=150"
        $r.walks += [ordered]@{ to = $e.name; arrived = $g.arrived; replans = $g.replans; error = $g.error }
        if (-not $g.arrived) { $fail += "could not walk to $($e.name)" }
    }
    # The regions (OverworldRegions) and a place of interest in each (OverworldLand.pickPlaces), each with its cache.
    $r.regions = $w.regions
    $r.places = @($w.places | ForEach-Object { "$($_.kind) at $($_.at -join ',') in a $($_.region) region, $($_.cache) cache" })
    foreach ($kind in 'meadow', 'forest', 'highland') { if ($w.regions -notmatch "\d+ $kind") { $fail += "no $kind region" } }
    if (@($w.places).Count -lt 6 -or @($w.places | Where-Object { $_.cache -ne 1 }).Count) { $fail += "the places of interest were $(@($w.places).Count), or one had no cache" }
    $pictured = @{}
    foreach ($pl in $w.places) {
        if ($pictured.ContainsKey($pl.kind)) { continue }
        $pictured[$pl.kind] = 1
        Ask "/place?floor=A&x=$($pl.at[0] + 0.5)&y=$($pl.at[1] + 6.5)&bearing=270&pitch=-8" | Out-Null
        Ask "/shot?name=ow$Seed-place-$($pl.kind -replace '[^a-z]', '')&frames=60" | Out-Null
    }
    # Nobody stands in the ground or over it (OverworldFooting), and one sunk is stood up; every mouth has its door, shut in
    # its frame on the hall's floor (OverworldDoors); the hermit's trail is whole, with a signpost to it.
    # (One of the folk going up a step is in it for a moment: only who is found so each of three times counts.)
    function Sunk { $all = @(for ($i = 0; $i -lt 3; $i++) { Ask '/standing'; Start-Sleep -Milliseconds 700 }); @($all[0].all | Where-Object { $_.feet -lt -0.1 } | ForEach-Object { $_.who } | Where-Object { $who = $_; @($all | Where-Object { @($_.all | Where-Object { $_.who -eq $who -and $_.feet -lt -0.1 }).Count }).Count -eq 3 }) }
    $st = Ask '/standing'
    $before = @(Sunk)
    Ask '/standing?sink=1' | Out-Null
    Start-Sleep 1
    $r.standing = "$($st.people) people, sunk: $($before -join ', '), $($st.floating) floating; after the hermit was sunk: $(@(Sunk) -join ', ')"
    if ($st.people -lt 6 -or $before.Count -or $st.floating -or @(Sunk).Count) { $fail += "people stand wrong: $($r.standing)" }
    $r.doors = @(Ask '/mouthdoors' | ForEach-Object { $_ } | ForEach-Object { "$($_.key): $($_.state), $($_.shapes) shapes, $($_.offFloor) off the floor" })
    if ($r.doors.Count -ne 8 -or @($r.doors | Where-Object { $_ -notmatch ': CLOSED, 3 shapes, -?0(\.0*)? off' }).Count) { $fail += "the mouths' doors: $($r.doors -join '; ')" }
    # The sealed entrances (OverworldOpenings): four, far out, filled with rock, no way in; held shut while the elder's
    # quests and the board are done, so the places they go to stay as they were, and opened at the end.
    $op0 = Ask '/openings'
    $r.sealedAtStart = @($op0.sites | ForEach-Object { "$($_.name) ($($_.key)) ring $($_.ring) at $($_.at -join ','), $($_.rocks) rocks" })
    if (@($op0.sites).Count -ne 4 -or @($op0.sites | Where-Object { $_.open -or $_.warp -or $_.rocks -lt 9 }).Count) { $fail += 'the sealed entrances were not four, shut, with their rocks' }
    $s0 = $op0.sites[0]
    Ask "/place?floor=A&x=$($s0.at[0] + 0.5)&y=$($s0.at[1] + 8.5)&bearing=270&pitch=-4" | Out-Null
    Ask "/shot?name=ow$Seed-sealed&frames=60" | Out-Null
    $endY = Walk-At $s0.at
    $r.sealedWalk = [ordered]@{ end = $endY; mouth = $s0.at[1] + 3 }
    if ($endY -lt $s0.at[1] + 3.5) { $fail += "the player walked into a sealed entrance (to $endY)" }
    Ask "/monsters?on=1" | Out-Null
    }   # land
    # ------------------------------------------------------------------------------------- event: the quiet before it
    if (Want 'event') {
    $ev = $r.event = [ordered]@{}
    # The quiet: no beasts but the pond's (if the land has one), the four mouths shut, the board shut, the evening sky.
    $q0 = Ask '/story'
    $o0 = Ask '/openings'
    $b0 = Ask '/board'
    $quiet = (Ask '/overworld').beasts
    $ev.quiet = [ordered]@{ record = $q0.record; act = $q0.act; sky = $q0.sky; creatures = @($quiet.lairs).Count; waiting = @($quiet.waiting).Count; boardOpen = $b0.open; papers = $b0.papersShown; page = $q0.page }
    if ($q0.act -ne 1 -or $q0.step -ne 0 -or $q0.sky.picture -ne 'sky2.png' -or $b0.open -or $b0.papersShown -ne 0) { $fail += 'the first act is not quiet: its act, sky or board' }
    if (@($quiet.lairs | Where-Object { $_.id -notlike 'dfo-lair-pond*' }).Count -or $quiet.otherMonsters -ne 0 -or $quiet.woken -or @($quiet.waiting).Count -lt 6) { $fail += 'there are beasts in the quiet land' }
    $ev.shutMouths = @()
    foreach ($m in $o0.near) {
        $got = Walk-At $m.at
        $ev.shutMouths += "$($m.name): $($m.rocks) rocks, walked to $got, its face at $($m.at[1] + 3)"
        if ($m.rocks -lt 9 -or -not $m.blocked -or $m.warp -or $got -lt $m.at[1] + 3.5) { $fail += "$($m.name) is not shut ($($m.rocks) rocks, warp $($m.warp), walked to $got)" }
    }
    $m0 = $o0.near[0]
    Ask "/place?floor=A&x=$($m0.at[0] + 0.5)&y=$($m0.at[1] + 8.5)&bearing=270&pitch=-4" | Out-Null
    Ask "/shot?name=ow$Seed-ev-mouth-shut&frames=60" | Out-Null
    # Out in the land, to compare its light and fog before and after.
    function Out-There($name) {
        Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 18.5)&bearing=90&pitch=2" | Out-Null
        Ask "/shot?name=ow$Seed-ev-$name-land&frames=90" | Out-Null
    }
    Out-There 'before'
    Ask '/limit?fps=0' | Out-Null   # (a restarted window can come up held to the screen's own rate)
    $ev.fpsBefore = (Ask '/fps?seconds=3').fps
    # Saved in the quiet and started again: quiet still.
    Ask '/questsave' | Out-Null
    Restart
    Wait-Fade
    $q1 = Ask '/story'
    $o1 = Ask '/openings'
    $quiet1 = (Ask '/overworld').beasts
    if ($q1.record -ne $q0.record -or $q1.sky.picture -ne 'sky2.png' -or $q1.sky.drawn -ne 'sky2.png' -or $o1.nearOpen -or @($o1.near | Where-Object { $_.warp -or -not $_.blocked }).Count -or @($quiet1.waiting).Count -ne @($quiet.waiting).Count) { $fail += 'the quiet was not as it was over a save' }
    }   # event, as far as the quiet
    # ---------------------------------------------------------------------------------------------------- chores
    # Whole for the part "chores", in short where the day or the chain needs them done; the last left to be handed in where
    # the day itself is watched, as that begins it.
    if ((Want 'chores') -or (Want 'event') -or (Want 'chain')) {
        $did = Do-Chores (Want 'chores')
        if (Want 'chores') { $r.chores = $did } else { $r.choresInShort = $did }
        if (-not (Want 'event')) { Take-Tablet; Wait-Risen | Out-Null; Hand-In-Last; $r.choresLog = @((Ask '/questlog').done) }
        $fail += $script:choreFail
        $script:choreFail = @()
    }
    # -------------------------------------------------------------------------------------------- event: the day itself
    if (Want 'event') {
    # Begun by the tablet taken on the hill, the last of the elder's first jobs, and by nothing before it.
    function By-The-Elder { Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 5.5)&bearing=270&pitch=8" | Out-Null }
    By-The-Elder
    Ask "/shot?name=ow$Seed-ev-sky-before&frames=60" | Out-Null
    $q2 = Ask '/story'
    $k0 = Ask '/keep'
    $quiet2 = (Ask '/overworld').beasts
    $ev.stillQuiet = [ordered]@{ record = $q2.record; nearOpen = (Ask '/openings').nearOpen; castle = $k0.stage; waiting = @($quiet2.waiting).Count; lairs = @($quiet2.lairs | ForEach-Object { "$($_.id): $($_.alive) alive" }) }
    if ($q2.act -ne 1 -or $q2.step -ne 0 -or $ev.stillQuiet.nearOpen -or $k0.stage -ne -1 -or @($quiet2.waiting).Count -ne @($quiet.waiting).Count -or $quiet2.woken) { $fail += 'the land was not quiet still with four of the five jobs paid' }
    $ev.trembled = $q2.trembled
    if ($q2.trembled -lt 1) { $fail += 'the ground never trembled before the day' }   # (counted since the game was last started)
    Take-Tablet
    $fail += $script:choreFail; $script:choreFail = @()
    $s1 = Ask '/story'
    $ev.begunByTheTablet = $s1.step -eq 1
    if (-not $ev.begunByTheTablet) { $fail += 'the tablet taken did not begin the day'; $s1 = Ask '/story?event=1' }
    if ($s1.step -ne 1 -or $s1.act -ne 2) { $fail += 'the ground did not begin to shake' }
    if ($k0.castle -and -not $s1.scene) { $fail += 'the eye was not turned to the castle as the ground began to shake' }
    Start-Sleep 2
    Ask '/questsave' | Out-Null
    $savedAt = Ask '/story'
    # Watched to its end in this game, read and pictured as it goes.
    $rows = @()
    for ($i = 0; $i -lt 60; $i++) {
        $s1 = Ask '/story'
        $rows += [pscustomobject]@{ step = $s1.step; clock = $s1.clock; dim = $s1.sky.dim; picture = $s1.sky.picture; fogEnd = $s1.sky.drawnFogEnd; fog = $s1.sky.drawnFog -join ' '; shake = $s1.shake; looters = @($s1.looters).Count; scene = $s1.scene; message = "$($s1.message)" }
        Ask "/shot?name=ow$Seed-ev-sky-$('{0:d2}' -f $i)&frames=2" | Out-Null
        if ($s1.step -ge 4 -and -not $s1.scene) { break }
        Start-Sleep -Milliseconds 500
    }
    $ev.savedAt = [ordered]@{ step = $savedAt.step; clock = $savedAt.clock }
    $ev.watched = @($rows | ForEach-Object { "step $($_.step) at $($_.clock) s: $($_.picture), dim $($_.dim), fog to $($_.fogEnd) ($($_.fog)), shake $($_.shake), $($_.looters) looters$(if ($_.scene) { ', watched' })$(if ($_.message) { ", on screen: $($_.message)" })" })
    # With the castle's hill in the land: watched until it stands, no words over it, and told after to go back.
    if ($k0.castle) {
        $seen = @($rows | Where-Object { $_.scene })
        $ev.scene = [ordered]@{ seconds = $s1.sceneLasted; words = @($seen | Where-Object { $_.message }).Count; after = $rows[-1].message }
        if ($seen.Count -lt 5 -or $s1.scene -or $s1.sceneLasted -lt 10 -or $s1.sceneLasted -gt 24 -or -not (Ask '/keep').stands) { $fail += "the castle's rising was not watched to its end: $($ev.scene | ConvertTo-Json -Compress)" }
        if ($ev.scene.words) { $fail += 'there were words on the screen as the castle rose' }
        if ($ev.scene.after -notmatch 'back to the elder') { $fail += "after the castle's rising the screen said: $($ev.scene.after)" }
    }
    $jump = 0
    for ($i = 1; $i -lt $rows.Count; $i++) { $dt = $rows[$i].clock - $rows[$i - 1].clock; if ($dt -gt 0.1) { $jump = [Math]::Max($jump, [Math]::Abs($rows[$i].fogEnd - $rows[$i - 1].fogEnd) / $dt) } }
    $ev.fogFastest = [Math]::Round($jump, 1)
    $shaken = ($rows | Measure-Object shake -Maximum).Maximum
    if ($rows[-1].step -ne 4 -or @($rows | Where-Object { $_.step -eq 1 -and $_.picture -ne 'sky2.png' }).Count -or @($rows | Where-Object { $_.step -ge 2 -and $_.picture -ne 'sky.png' }).Count) { $fail += 'the sky did not turn with the ground''s splitting' }
    if (($rows | Measure-Object fogEnd -Minimum).Minimum -gt 70 -or $jump -gt 16 -or $shaken -lt 1.5) { $fail += "the fog did not close in smoothly (fastest $jump a second), or the ground did not shake (most $shaken)" }
    Start-Sleep 1
    By-The-Elder
    Ask "/shot?name=ow$Seed-ev-sky-after&frames=60" | Out-Null
    # The castle, called for by the split: risen, whole, its gate shut; and the far entrances counted from this day.
    $k1 = Ask '/keep'
    $ev.castle = $k1 | Select-Object kind, at, stage, stands, wardsAlight, wardFires, gateRocks, gateBlocked, warp, walkToSite, walkToDoor
    if ($k1.stage -ne 0 -or -not $k1.stands -or $k1.wardsAlight -ne 4 -or -not $k1.gateBlocked -or $k1.warp) { $fail += "the castle did not rise with the ground's splitting: $($ev.castle | ConvertTo-Json -Compress)" }
    $ev.farFrom = (Ask '/openings') | Select-Object done, from, opened
    if ($ev.farFrom.done -ne 4 -or $ev.farFrom.from -ne 5 -or $ev.farFrom.opened -ne 0) { $fail += "the far entrances do not count from the day the ground split: $($ev.farFrom | ConvertTo-Json -Compress)" }
    # Seen from the town, the way the elder says to look.
    $dx = $k1.at[0] - $town[0]; $dy = $k1.at[1] - $town[1]
    Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=$([int](([Math]::Atan2($dy, $dx) * 180 / [Math]::PI + 360) % 360))&pitch=6" | Out-Null
    Ask "/shot?name=ow$Seed-ev-castle-from-town&frames=60" | Out-Null
    # The same from the save made as the ground shook: it goes on from there, once. Watched from before the hill this time.
    Restart
    Stand-To (Ask '/keep') $views.air
    $ev.rise = @()
    for ($i = 0; $i -lt 30; $i++) {
        $s2 = Ask '/story'; $k2 = Ask '/keep'
        $ev.rise += "step $($s2.step) at $($s2.clock) s: stage $($k2.stage), $($k2.risen) up, shake $($s2.shake)"
        Ask "/shot?name=ow$Seed-ev-rise-$('{0:d2}' -f $i)&frames=2" | Out-Null
        if ($k2.stage -ge 0 -and -not $k2.rising) { break }
        Start-Sleep -Milliseconds 500
    }
    if ($k2.stage -ne 0 -or -not $k2.stands) { $fail += 'the castle did not rise from a save made as the ground shook' }
    for ($i = 0; $i -lt 40; $i++) { $s2 = Ask '/story'; if ($s2.step -ge 3) { break }; Start-Sleep -Milliseconds 500 }
    $ev.fromShaking = [ordered]@{ step = $s2.step; act = $s2.act; looters = @($s2.looters).Count; said = $s2.said; nearOpen = (Ask '/openings').nearOpen }
    if ($savedAt.step -ne 1 -or $s2.step -lt 3 -or $s2.act -ne 2 -or @($s2.looters).Count -ne 3 -or -not $ev.fromShaking.nearOpen) { $fail += 'the day did not go on from a save made as the ground shook' }
    # Saved with the looters about, and started again: they are there still, and no more of them.
    Ask '/questsave' | Out-Null
    Restart
    Wait-Fade
    $s3 = Ask '/story'
    $ev.fromRaid = [ordered]@{ step = $s3.step; act = $s3.act; looters = $s3.looters; sky = $s3.sky }
    if ($s3.act -ne 2 -or $s3.step -lt 3 -or @($s3.looters).Count -ne 3 -or @($s3.looters | Where-Object { $_.level -ne 1 -or $_.name -ne 'THIEF' }).Count -or $s3.sky.picture -ne 'sky.png') { $fail += 'the looters were not as they were over a save' }
    # The looters: the elder gives no task while they are about; one come near turns them on the player.
    $far = @($s3.looters | Where-Object { $_.enemy }).Count
    $heldNow = @((Ask '/overworld').beasts.lairs | Where-Object { $_.held -gt 0 })
    $t = Ask '/talk'
    $ev.saidWithLooters = $t.said
    # The tablet brought back to him, and the bow for it: in time for the looters.
    if ($t.given -notmatch 'Shortbow' -or (Ask '/chores').tabletCarried -or (Ask '/chores').left) { $fail += "the tablet was not paid for with looters about: $($t.given)" }
    $r.choresLog = @((Ask '/questlog').done)
    if ($t.held -or $t.said -notmatch 'see them off') { $fail += 'the elder gave a task with looters about' }
    Start-Sleep 12   # the shout is heard first, and none of them turns for a while after it
    $one = (Ask '/story').looters[0]
    # From the side the town's middle is on: past them may be the inside of a house.
    $dx = $town[0] + 0.5 - $one.at[0]; $dy = $town[1] + 0.5 - $one.at[1]
    $len = [Math]::Max([Math]::Sqrt($dx * $dx + $dy * $dy), 0.1); $back = [Math]::Min(2.5, [Math]::Max(1.2, $len - 1.2))
    $bearing = ([Math]::Atan2(-$dy, -$dx) * 180 / [Math]::PI + 360) % 360
    Ask "/place?floor=A&x=$($one.at[0] + $dx / $len * $back)&y=$($one.at[1] + $dy / $len * $back)&bearing=$bearing&pitch=-4" | Out-Null
    Start-Sleep 1
    Ask "/shot?name=ow$Seed-ev-looters&frames=5" | Out-Null
    $s4 = Ask '/story'
    $ev.looters = [ordered]@{ enemiesBefore = $far; enemiesNear = @($s4.looters | Where-Object { $_.enemy }).Count }
    if ($ev.looters.enemiesNear -ne 3) { $fail += "the looters did not turn on a player near them ($($ev.looters.enemiesNear) of 3)" }
    # Fought with what the first jobs paid, and nothing else.
    $ev.looters.fought = Fight 'dfo-looter' 'the looters'
    $ev.looters.has = (Ask '/story').has
    $fail += $script:choreFail; $script:choreFail = @()
    $kl = Ask '/story?looters=kill'
    $ev.looters.killed = $kl.did
    if (@($kl.looters).Count) { $fail += "looters left alive: $(@($kl.looters).Count)" }
    Start-Sleep 1
    Clear-Screens
    # The elder tells of it and gives the first of his chain; the board is open.
    $t = Ask '/talk'
    $s5 = Ask '/story'
    $b5 = Ask '/board'
    # The beasts of the lairs leave the player be until the elder has told of the day, and no longer.
    $heldAfter = @((Ask '/overworld').beasts.lairs | Where-Object { $_.held -gt 0 }).Count
    $ev.heldBack = [ordered]@{ lairs = @($heldNow | ForEach-Object { "$($_.kind) at $($_.at -join ','): $($_.held) of $($_.alive)" }); afterTheTelling = $heldAfter }
    if (@($heldNow | Where-Object { $_.held -ne $_.alive }).Count -or $heldAfter) { $fail += "the beasts were not held back and let go ($($heldNow.Count) lairs, $heldAfter after)" }
    $ev.told = [ordered]@{ said = $t.said; held = $t.held; act = $s5.act; page = $s5.page; boardOpen = $b5.open; papers = $b5.papersShown }
    if ($s5.act -ne 3 -or $t.held.type -ne 'clear' -or $t.said -notmatch 'ground split' -or $t.said -notmatch 'castle\. Look for its towers' -or $t.said -notmatch 'board' -or -not $b5.open -or $b5.papersShown -ne 3) { $fail += 'the elder did not tell of the day and give his first task, or the board was not open' }
    # The mouths open, walked to, and gone into one after another; the land and its lairs after.
    Out-There 'after'
    Ask '/limit?fps=0' | Out-Null
    $ev.fpsAfter = (Ask '/fps?seconds=3').fps
    $w = Ask '/overworld'
    $keys = @($w.entrances | ForEach-Object { $_.key })
    $o6 = Ask '/openings'
    if (-not $o6.nearOpen -or @($o6.near | Where-Object { $_.rocks -ne 0 -or $_.blocked -or -not $_.warp }).Count -or ($keys -join ',') -ne (@($o6.near | ForEach-Object { $_.key }) -join ',')) { $fail += 'the four mouths by the town did not all open' }
    if (@($o6.sites | Where-Object { $_.open -or $_.warp }).Count) { $fail += 'a mouth far out opened with those by the town' }
    . $Lairs
    if (@($w.beasts.waiting).Count -or -not $w.beasts.woken -or @($lairs).Count -lt @($quiet.waiting).Count) { $fail += "the lairs did not all fill ($(@($lairs).Count) of $(@($quiet.waiting).Count))" }
    Ask "/monsters?on=0" | Out-Null
    $ev.mouths = @()
    for ($n = 0; $n -lt 4; $n++) {
        $m = $o6.near[$n]
        Ask "/place?floor=A&x=$($m.at[0] + 0.5)&y=$($m.at[1] + 8.5)&bearing=270&pitch=-4" | Out-Null
        Ask "/shot?name=ow$Seed-ev-mouth-open-$n&frames=60" | Out-Null
        Clear-Screens
        # The maze's on foot, in at the mouth, as a player goes; the others by hand (in one of the game's own levels the
        # test's walk waits, and goes on once out again).
        $foot = $n -eq 1
        if ($foot) {
            # From the town by the way there is (a river can lie 7 squares before a mouth), then straight in.
            $e = (Ask '/quests').elder
            Ask "/place?floor=A&x=$($e[0])&y=$($e[1] + 4)&bearing=270&pitch=0" | Out-Null
            Ask "/goto?x=$($m.at[0] + 0.5)&y=$($m.at[1] + 2)&speed=0.08&seconds=100&fine=1" | Out-Null
            $ev.byTheDoor = Through-The-Door ($m.at[0] + 0.5) 5
            if (-not $ev.byTheDoor.stopped) { $fail += "the door of $($m.name) stopped nobody, or did not open: $($ev.byTheDoor | ConvertTo-Json -Compress)" }
            $foot = -not (Ask '/overworld').outdoors
            if (-not $foot) { $fail += "$($m.name) was not gone into on foot" }
        }
        if (-not $foot) { Ask "/enter?n=$n" | Out-Null }
        $in = Wait-Level $false
        $ev.mouths += "$($m.name): $($in.travelKey), $($in.kind), $($in.monsters) monsters$(if ($foot) { ', walked into' } else { ', by hand' })"
        if ($in.travelKey -ne $m.key) { $fail += "$($m.name) led to $($in.travelKey)" }
        if ((Ask '/story').act -ne 3) { $fail += "the act is not known in $($m.name)" }
        Ask '/leave' | Out-Null
        Wait-Level $true | Out-Null
    }
    Ask "/monsters?on=1" | Out-Null
    Ask '/questsave' | Out-Null
    $kept = Ask '/story'
    # By hand, and not kept: the four places laid to rest one after another, then the ending, and the sky clear again.
    $ev.byHand = @()
    for ($n = 0; $n -lt 4; $n++) { $s7 = Ask "/story?rest=$n"; $k7 = Ask '/keep'; $ev.byHand += "$($s7.did), act $($s7.act), $($s7.record); the castle at $($k7.stage), $($k7.wardsAlight) wards alight, warp $($k7.warp)"; if ($k7.stage -ne $n + 1 -or $k7.warp -ne ($n -eq 3)) { $fail += "the castle is at stage $($k7.stage) with $($n + 1) places laid to rest" } }
    if ($s7.stage -ne 4 -or $s7.act -ne 4 -or @($s7.restedPlaces).Count -ne 4 -or (Ask '/story?rest=0').stage -ne 4) { $fail += 'four places laid to rest did not make stage 4 and act 4' }
    Ask '/questlog?open=1&tab=story' | Out-Null
    Ask "/shot?name=ow$Seed-ev-log&frames=60" | Out-Null
    Ask '/questlog?shut=1&tab=current' | Out-Null
    Ask '/story?end=1' | Out-Null
    Start-Sleep 9
    Clear-Screens   # the ending's card
    $s8 = Ask '/story'
    $ev.ending = [ordered]@{ record = $s8.record; sky = $s8.sky; page = $s8.page }
    if (-not $s8.ended -or $s8.sky.picture -ne 'sky2.png' -or [Math]::Abs($s8.sky.drawnFog[0] - 0.32) -gt 0.01) { $fail += 'the sky did not clear at the ending' }
    By-The-Elder
    Ask "/shot?name=ow$Seed-ev-sky-ended&frames=60" | Out-Null
    # And from the save made after the day: as it was then.
    Restart
    Wait-Fade
    $s9 = Ask '/story'
    $w = Ask '/overworld'
    $ev.afterLoad = [ordered]@{ record = $s9.record; looters = @($s9.looters).Count; lairs = @($w.beasts.lairs).Count; entrances = @($w.entrances).Count; boardOpen = (Ask '/board').open; fog = $s9.sky.drawnFog; picture = $s9.sky.drawn }
    if ($s9.record -ne $kept.record -or $s9.player -ne $kept.player -or @($s9.looters).Count -or @($w.entrances).Count -ne 4 -or $s9.sky.drawn -ne 'sky.png' -or -not $ev.afterLoad.boardOpen) { $fail += 'the day after was not as it was over a save' }
    Ask '/openings?hold=1' | Out-Null
    }   # event
    # Its day not run through above: hurried, and its looters killed, for the parts that follow.
    elseif (@($want | Where-Object { $_ -ne 'land' }).Count) {
        Ask '/story?event=2' | Out-Null
        for ($i = 0; $i -lt 20 -and (Ask '/keep').rising; $i++) { Start-Sleep -Milliseconds 500 }
        $r.hurried = (Ask '/story?looters=kill').did
        Clear-Screens
    }
    $w = Ask '/overworld'
    $keys = @($w.entrances | ForEach-Object { $_.key })
    # ------------------------------------------------------------------------------------------------------ chain
    if (Want 'chain') {
    # The elder's chain (OverworldQuests): small tasks first, then the fetches; every entrance a small task and a fetch.
    $goldBefore = (Ask '/overworld').gold
    # The board is open from the day the ground split (OverworldBoard.opens).
    $b0 = Ask '/board'
    $r.boardBeforeElder = [ordered]@{ open = $b0.open; papers = $b0.papersShown }
    if (-not $b0.open -or $b0.papersShown -ne 3) { $fail += 'the board was not open after the ground split' }
    # The rewards scale with the player (OverworldRewards): a made-up run through levels 1 to 12 taking every reward.
    $rw = Ask '/rewards?level=1&sweep=1'
    $r.rewardSweep = [ordered]@{ given = $rw.sweep.given; none = $rw.sweep.none; broken = $rw.sweep.broken; steps = @($rw.sweep.steps | ForEach-Object { "L$($_.level) $($_.slot) $($_.had) to $($_.got): $($_.what)" }) }
    if ($rw.sweep.broken -ne 0 -or $rw.sweep.given -lt 60) { $fail += "the rewards did not scale: $($rw.sweep.broken) of $($rw.sweep.given) broke the rule" }
    $first = Ask '/talk'
    $r.firstWord = $first.said
    $choreKeys = @((Ask '/chores').chores | ForEach-Object { $_.key })
    $chain = @((Ask '/quests').quests | Where-Object { $choreKeys -notcontains $_.key })
    $r.chainAsBegun = $chain | Select-Object type, key, ring, need, reward
    $clears = @($chain | Where-Object { $_.type -eq 'clear' }).Count
    if ($chain.Count -ne 8 + $clears -or $clears -ne 3) { $fail += "the chain has $($chain.Count) quests, $clears of them lairs, not 3 and 8" }
    # The elder's first lairs are never of fliers, which a blade is slow to reach, and their creatures are at level 1.
    $r.firstLairs = @()
    foreach ($c in @($chain | Where-Object { $_.type -eq 'clear' })) {
        $lair = $w.beasts.lairs | Where-Object { $_.id -eq $c.key }
        $r.firstLairs += "$($lair.kind) in $($lair.place), levels $($lair.levels -join ' to ')"
        if ($lair.kind -in 'BAT', 'EYE', 'VAMPIRE BAT' -or $lair.levels[1] -ne 1) { $fail += "the elder's first lairs have $($lair.kind) of level $($lair.levels[1]) at $($lair.id)" }
    }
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
    $rests = 0
    $r.elderItems = @()
    for ($step = 0; $step -lt $chain.Count; $step++) {
        $held = (Ask '/quests').held
        if (-not $held) { $fail += "step ${step}: the elder gave no task"; break }
        Make-Room "step $step of the chain"
        # What it pays was chosen as it was asked (an item, or the gold doubled): read now, not from the chain as begun.
        $quest = @((Ask '/quests').quests) | Where-Object { $_.type -eq $held.type -and $_.key -eq $held.key } | Select-Object -First 1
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
                $row.has = Wear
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
            $row.item = $quest.item
            $row.given = $t.given
            $r.elderItems += "$($held.type) $($held.key): $($quest.item)"
            $paidAll += $t.paid
            $after = @((Ask '/quests').quests) | Where-Object { $_.type -eq 'clear' -and $_.key -eq $held.key }
            if ($t.paid -ne $quest.reward -or $after.state -ne 2) { $fail += "step ${step}: the lair $($held.key) paid $($t.paid), not $($quest.reward)" }
            if (-not $quest.item -or @($t.given).Count -lt 1) { $fail += "step ${step}: the lair $($held.key) gave no starter gift" }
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
                # (Where too few of the kind could be put in, any monster is asked for instead, or fewer: what is asked for on arriving.)
                $here = if ($q.held.what) { $q.watch.ofKind } else { $q.watch.monsters }
                if ($here -lt $q.held.need - $q.held.count) { $fail += "step ${step}: too few $(if ($q.held.what) { $q.held.what } else { 'monsters' }) here to kill" }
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
        $row.item = $quest.item
        $row.given = $t.given
        $r.elderItems += "$($held.type) $($held.key): $($quest.item)"
        if ("$($t.said)" -match 'laid to rest') {
            # A ward of the castle breaks with each; pictured from the air.
            $rests++
            $kp = Ask '/keep'
            $row.castle = "stage $($kp.stage), $($kp.wardsAlight) wards alight, gate blocked $($kp.gateBlocked), warp $($kp.warp), walk to its door $($kp.walkToDoor)"
            if ($kp.stage -ne $rests -or -not $kp.stands -or $kp.wardsAlight -ne 4 - $rests -or $kp.gateBlocked -ne ($rests -lt 4) -or $kp.warp -ne ($rests -eq 4) -or ($kp.walkToDoor -gt 0) -ne ($rests -eq 4)) { $fail += "step ${step}: with $rests places laid to rest the castle is at $($row.castle)" }
            Stand-To $kp $views.air
            Ask "/shot?name=ow$Seed-q$step-castle-$rests&frames=60" | Out-Null
        }
        if ($quest.item -and @($t.given).Count -lt 1) { $fail += "step ${step}: the $($held.type) promised $($quest.item) and gave nothing" }
        $paidAll += $t.paid
        $after = @((Ask '/quests').quests) | Where-Object { $_.type -eq $held.type -and $_.key -eq $held.key }
        if ($t.paid -ne $quest.reward -or $after.state -ne 2) { $fail += "step ${step}: the $($held.type) in $($held.key) paid $($t.paid), not $($quest.reward)" }
        $r.chain += $row
    }
    $q = Ask '/quests'
    $r.quests = $q.quests | Select-Object type, key, state, need, reward, what; $r.gold = $q.gold; $r.paid = $paidAll
    $castleKey = (Ask '/keep').key
    $sum = ($q.quests | Where-Object { $choreKeys -notcontains $_.key -and $_.key -ne $castleKey } | Measure-Object reward -Sum).Sum   # the first jobs were paid before, the last task is not done yet
    if ($q.gold -ne $goldBefore + $sum -or @($q.quests | Where-Object { $_.state -ne 2 -and $_.key -ne $castleKey }).Count -or $q.held.key -ne $castleKey) { $fail += "the chain was not all done and paid for ($($q.gold) gold, wanted $($goldBefore + $sum))" }
    $r.lastWord = (Ask '/talk').said
    # Each place by the town laid to rest as the second of its quests was paid, and the castle's gate open at the fourth.
    $se = Ask '/story'
    $rest = @($r.chain | Where-Object { "$($_.said)" -match 'laid to rest' } | ForEach-Object { "step $($_.step): $($_.said -replace '^.*?"([^"]* is laid to rest\.[^"]*)".*$', '$1')" })
    $r.laidToRest = [ordered]@{ said = $rest; act = $se.act; stage = $se.stage; places = $se.restedPlaces; record = $se.record }
    if ($rest.Count -ne 4 -or $se.stage -ne 4 -or $se.act -ne 4 -or @($se.restedPlaces).Count -ne 4 -or $rest[3] -notmatch 'gate is open' -or "$($r.lastWord)" -notmatch 'slay him') { $fail += "the four places were not laid to rest as their quests were paid ($($rest.Count) told, stage $($se.stage), act $($se.act))" }
    $pk = Ask '/quests'
    $r.packAfterChain = [ordered]@{ free = $pk.packFree; items = $pk.pack }
    # Still only the lairs' beasts outdoors, the three cleared ones empty.
    $end = (Ask '/overworld').beasts
    $r.beastsAtEnd = [ordered]@{ otherMonsters = $end.otherMonsters; otherNames = $end.otherNames; lairs = @($end.lairs | Select-Object kind, place, alive) }
    if ($end.otherMonsters -ne 0) { $fail += "monsters not of a lair came outdoors: $($end.otherNames -join ', ')" }
    foreach ($c in @($chain | Where-Object { $_.type -eq 'clear' })) {
        if (@($end.lairs | Where-Object { $_.id -eq $c.key -and $_.alive -gt 0 }).Count) { $fail += "the lair $($c.key) has creatures alive again" }
    }
    Ask "/shot?name=ow$Seed-back-out&frames=90" | Out-Null
    }   # chain
    # ----------------------------------------------------------------------------------------------------- ending
    if (Want 'ending') {
    # From the gate's opening to the story's end, and on (OverworldStory.ending, OverworldCastle.ours and lord). Without the
    # chain, the four places are laid to rest by hand.
    $en = $r.ending = [ordered]@{}
    if (-not (Want 'chain')) { foreach ($n in 0..3) { Ask "/story?rest=$n" | Out-Null }; Start-Sleep 1; $en.asked = (Ask '/talk').said }
    Clear-Screens
    Make-Room 'the last task'
    function End-Fps { Ask '/limit?fps=0' | Out-Null; [Math]::Round((Ask '/fps?seconds=3').fps) }
    # From before the gate, from the air, over its roofs, beside the fire before it and in the town's square: the same before and after.
    function End-Views($tag) {
        $k = Ask '/keep'
        Ask '/monsters?on=0' | Out-Null
        foreach ($n in 'air', 'front', 'gate', 'roofs') { Stand-To $k $views[$n]; Start-Sleep -Milliseconds 800; Ask "/shot?name=ow$Seed-end-$tag-$n&frames=60" | Out-Null; if ($n -eq 'front') { $en."fpsFront$tag" = End-Fps } }
        Ask "/place?floor=A&x=$($k.views.camp[0])&y=$($k.views.camp[1])&bearing=$($k.views.camp[2])&pitch=$($k.views.camp[3])" | Out-Null
        Ask "/shot?name=ow$Seed-end-$tag-folk&frames=60" | Out-Null
        Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=2" | Out-Null
        Ask "/shot?name=ow$Seed-end-$tag-town&frames=60" | Out-Null
        $en."fpsTown$tag" = End-Fps
        Ask '/monsters?on=1' | Out-Null
    }
    $k0 = Ask '/keep'
    $q0 = Ask '/quests'
    $lq = $q0.quests | Where-Object { $_.key -eq $k0.key }
    $log0 = Ask '/questlog?open=1&tab=current'
    Ask "/shot?name=ow$Seed-end-log&frames=60" | Out-Null
    Ask '/questlog?open=1&tab=story' | Out-Null
    Ask "/shot?name=ow$Seed-end-story&frames=60" | Out-Null
    Ask '/questlog?shut=1&tab=current' | Out-Null
    $en.task = [ordered]@{ held = $q0.held; pays = "$($lq.reward) gold and $($lq.item)"; log = $log0.elder.title; onScreen = (Ask '/questtrack').lines; page = (Ask '/story').page }
    if ($q0.held.type -ne 'slay' -or $q0.held.key -ne $k0.key -or $log0.elder.title -notmatch 'lord of the castle' -or "$($en.task.onScreen)" -notmatch 'lord of the castle' -or "$($en.task.page)" -notmatch 'lord sits at the top') { $fail += "the last task is not in hand, in the log, on the story's page or on screen: $($en.task | ConvertTo-Json -Compress -Depth 4)" }
    if (-not $k0.warp -or $k0.ours) { $fail += 'the castle is not open, or the town''s already' }
    End-Views 'before'
    Ask '/questsave' | Out-Null
    Restart
    Wait-Fade
    if ((Ask '/quests').held.key -ne $k0.key) { $fail += 'the last task was not kept over a save' }
    # In: on the lowest floor, the lord on the highest; the game's dead and no others, his guard, no orb, and the way to him walked both ways.
    Clear-Screens
    Ask "/enter?n=$((Ask '/keep').entrance)" | Out-Null
    $in = Wait-Level $false
    Start-Sleep 1
    $goal = Ask '/goal'
    $boss = @((Ask '/boss').bosses)
    $en.castle = [ordered]@{ key = $in.travelKey; floors = $in.floors; monsters = $in.monsters; kinds = @($in.monsterKinds | ForEach-Object { "$($_.n) $($_.name)" }) -join ', '; lord = "$($boss[0].name), level $($boss[0].level + 1), $($boss[0].hp) of $($boss[0].maxHp) life"; orbs = $in.orbsLying; at = (Ask '/status').floor; lordAt = $goal.orb; wayOut = $goal.exit; squares = $goal.squares -join ', '; walkedBothWays = $goal.orbWalkedBothWays; stuck = $goal.stuck -join ', '; told = (Ask '/quests').watch.lastNews }
    $alive = @($in.monsterKinds | Where-Object { $_.name -notin 'SKELETON', 'SKELETON MINION', 'SKELETON MAGE', 'ANIMATED SKULL', 'LICH' })
    if ($in.kind -ne 'castle' -or $in.travelKey -ne $k0.key -or $in.floors -ne 4 -or $alive.Count -or $boss.Count -ne 1 -or $boss[0].maxHp -lt 100 -or $in.orbsLying -ne 0 -or -not $goal.orbWalkedBothWays -or $en.castle.at -ne 'D' -or $goal.orb -notmatch '^A ' -or $goal.exit -notmatch '^D ' -or $in.monsters -gt 75) { $fail += "the castle behind the gate: $($en.castle | ConvertTo-Json -Compress)" }
    Ask "/shot?name=ow$Seed-end-in&frames=90" | Out-Null
    Ask '/freeze?on=1' | Out-Null
    if ($goal.orb -match '^(\w+) (\d+),(\d+)$') {
        $f = $Matches[1]; $gx = [int]$Matches[2]; $gy = [int]$Matches[3]
        Ask "/place?floor=$f&x=$($gx + 0.5)&y=$($gy + 4)&bearing=270&pitch=0" | Out-Null
        Ask "/shot?name=ow$Seed-end-lord&frames=60" | Out-Null
        Ask "/place?floor=$f&x=$($gx + 4)&y=$($gy + 0.5)&bearing=180&pitch=0" | Out-Null
        Ask "/shot?name=ow$Seed-end-lord-side&frames=60" | Out-Null
    }
    Ask '/freeze?on=0' | Out-Null
    $slain = Ask '/questkill?n=1&kind=boss'
    Start-Sleep 1
    $s1 = Ask '/story'
    $en.slain = [ordered]@{ names = $slain.names; held = $slain.held; told = (Ask '/quests').watch.lastNews; page = $s1.page; onScreen = (Ask '/questtrack').lines }
    if (-not $slain.held.done -or -not $s1.lordSlain -or $s1.ended -or $en.slain.told -notmatch 'lord of the castle is slain' -or "$($s1.page)" -notmatch 'Tell the elder') { $fail += "the lord slain was not the task done: $($en.slain | ConvertTo-Json -Compress -Depth 4)" }
    Clear-Screens
    Ask '/questsave' | Out-Null
    Restart
    $in = Ask '/overworld'
    if ($in.travelKey -ne $k0.key -or @((Ask '/boss').bosses | Where-Object { $_.active -and $_.hp -gt 0 }).Count -or -not (Ask '/quests').held.done) { $fail += 'the lord slain was not kept over a save in the castle' }
    Clear-Screens
    Ask '/leave' | Out-Null
    Wait-Level $true | Out-Null
    # The elder told: paid, the sky clearing, the card, the castle the town's. The game is not over.
    Make-Room 'the last reward'
    $t = Ask '/talk'
    $s2 = Ask '/story'
    $en.told = [ordered]@{ said = $t.said; paid = $t.paid; given = $t.given; held = $t.held }
    if ($t.paid -ne $lq.reward -or @($t.given).Count -lt 1 -or $t.said -notmatch 'sky is clearing' -or -not $s2.ended -or $t.held) { $fail += "the story did not end with the elder told: $($en.told | ConvertTo-Json -Compress -Depth 4)" }
    for ($i = 0; $i -lt 20; $i++) { $s2 = Ask '/story'; if ($s2.card) { break }; Start-Sleep -Milliseconds 500 }
    Start-Sleep 4
    $shown = (Ask '/overlays').shown
    Ask "/shot?name=ow$Seed-end-card&frames=5" | Out-Null
    $en.card = [ordered]@{ said = $s2.card; shown = $shown; gameOver = (Ask '/death').gameOver }
    if (-not $s2.card -or $shown -notmatch 'MessageOverlay' -or $en.card.gameOver) { $fail += "the ending's card was not shown: $($en.card | ConvertTo-Json -Compress)" }
    Clear-Screens
    Start-Sleep 9
    $s3 = Ask '/story'
    $k3 = Ask '/keep'
    $fires = (Ask '/death').rule -ne 'one'
    $en.after = [ordered]@{ sky = $s3.sky.drawn; page = $s3.page; castle = $k3 | Select-Object stage, ours, folk, lit, fire, stands, warp, torches, walkToGate, walkToDoor }
    if ($s3.sky.drawn -ne 'sky2.png' -or -not $k3.ours -or $k3.folk -ne 4 -or -not $k3.lit -or [bool]$k3.fire -ne $fires -or -not $k3.stands -or -not $k3.warp -or $k3.walkToGate -le 0 -or $k3.walkToDoor -le 0 -or $k3.thingsInStone -ne 0) { $fail += "the sky is not clear, or the castle not the town's: $($en.after | ConvertTo-Json -Compress -Depth 4)" }
    End-Views 'after'
    # Up to the gate on foot from the land, past the folk and the fire before it.
    Ask '/monsters?on=0' | Out-Null
    Ask "/place?floor=A&x=$($k3.views.front[0])&y=$($k3.views.front[1])&bearing=270&pitch=0" | Out-Null
    $g = Ask "/goto?x=$($k3.at[0])&y=$($k3.at[1] + $k3.half + 1)&speed=0.06&seconds=60"
    $en.walkedToGate = $g.arrived
    if (-not $g.arrived) { $fail += 'the gate could not be walked up to after the ending' }
    Ask '/monsters?on=1' | Out-Null
    # The game goes on: the elder, a save and a start again with nothing lost, the board.
    $en.afterwards = (Ask '/talk').said
    # (By this part alone his earlier quests are not done, and he still has those to ask for.)
    if ((Want 'chain') -and $en.afterwards -notmatch 'children play|The board will always want hands') { $fail += "the elder after the ending: $($en.afterwards)" }
    $s4 = Ask '/story'; $q4 = Ask '/quests'
    Ask '/questsave' | Out-Null
    Restart
    Wait-Fade
    $s5 = Ask '/story'; $k5 = Ask '/keep'; $q5 = Ask '/quests'
    $en.afterLoad = [ordered]@{ record = $s5.record; sky = $s5.sky.drawn; ours = $k5.ours; folk = $k5.folk; lit = $k5.lit; fire = $k5.fire.value; card = $s5.cardWaiting; held = $q5.held }
    if ($s5.record -ne $s4.record -or $s5.player -ne $s4.player -or $s5.sky.drawn -ne 'sky2.png' -or $k5.record -ne $k3.record -or $k5.folk -ne 4 -or -not $k5.lit -or $k5.fire.value -ne $k3.fire.value -or -not $k5.stands -or $s5.cardWaiting -or ($q5.held | ConvertTo-Json -Compress) -ne ($q4.held | ConvertTo-Json -Compress)) { $fail += "the ending was not as it was over a save: $($en.afterLoad | ConvertTo-Json -Compress -Depth 4)" }
    Clear-Screens
    $b = Ask '/board'
    $tk = Ask '/boardtake?n=0'
    $en.notice = [ordered]@{ notices = @($b.notices | ForEach-Object { $_.brief }); taken = $tk.said; held = $tk.held }
    if (@($b.notices | Where-Object { $_ }).Count -ne 3 -or -not $tk.held.key) { $fail += 'no notice could be taken after the ending' }
    }   # ending
    # ------------------------------------------------------------------------------------------------------ board
    if (Want 'board') {
    # The town's notice board (OverworldBoard). The beasts stay in the level while it is used: a lair held out by
    # /monsters?on=0 looks empty, and a notice put up for it then fills it again.
    Ask '/monsters?on=1' | Out-Null
    Clear-Screens
    $b = Ask '/board'
    $r.boardAtStart = [ordered]@{ notices = @($b.notices | Select-Object type, key, need, reward, brief); grounds = $b.grounds; hermit = $b.hermit; papers = $b.papersShown }
    $up = 3 - [int][bool]$b.held.key   # the one the ending's part took is in hand, its paper down
    if (@($b.notices | Where-Object { $_ }).Count -ne 3 -or $b.papersShown -ne $up -or -not $b.hermit -or @($b.grounds).Count -lt 3) { $fail += 'the board has not three notices up, the hermit and the grounds' }
    Ask "/place?floor=A&x=$($b.board[0])&y=$($b.board[1] + 2.4)&bearing=270&pitch=-4" | Out-Null
    Ask "/shot?name=ow$Seed-board&frames=60" | Out-Null
    # The board's window (OverworldBoardWindow): every notice's poster, reason and reward side by side.
    $bw = Ask '/boardwindow?open=1'
    Ask "/shot?name=ow$Seed-boardwindow&frames=60" | Out-Null
    Ask '/boardwindow?shut=1' | Out-Null
    $r.boardWindow = @($bw.notices | ForEach-Object { "$($_.poster): $($_.task). Pays $($_.pays). $($_.figures)" })
    if (-not $bw.open -or @($bw.notices | Where-Object { $_ -and $_.poster -and $_.why -and $_.pays -match 'gold' }).Count -ne 3) { $fail += 'the board''s window does not show three notices, each with its poster, reason and pay' }
    Start-Sleep 1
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
        $row = [ordered]@{ round = $round; slot = $k; type = $q.type; key = $q.key; need = $q.need; what = $q.what; reward = $q.gold; from = $q.from; pays = $q.pays; brief = $q.brief }
        Make-Room "round $round of the board"
        $row.packFree = (Ask '/quests').packFree
        if ($q.state -eq 0) { $row.asked = (Ask "/boardtake?n=$k").said }
        Start-Sleep 2   # the watch sees the beasts alive before any is killed
        $paid = 0
        switch ($q.type) {
            'deliver' {
                Ask "/place?floor=A&x=$([double]$b.hermit.at[0] + 0.8)&y=$([double]$b.hermit.at[1] + 1.8)&bearing=270&pitch=-4" | Out-Null
                $h = Ask '/hermit'
                $row.said = $h.said
                $row.given = $h.given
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
            $row.given = $t.given
            $paid = $t.paid
        }
        $after = Ask '/board'
        $row.paid = $paid
        $row.next = if ($after.notices[$k]) { $after.notices[$k].brief } else { $null }
        $boardPaid += $paid
        if ($q.item -and $q.item -ne '-' -and @($row.given).Count -lt 1) { $fail += "board round ${round}: the $($q.type) promised $($q.pays) and gave no item" }
        if ($paid -ne $q.gold -or $after.held -or -not $after.notices[$k] -or $after.notices[$k].state -ne 0 -or $after.papersShown -ne 3) { $fail += "board round ${round}: the $($q.type) paid $paid of $($q.gold), or no new notice went up" }
        $done[$q.type] = $true
        $r.board += $row
    }
    $b = Ask '/board'
    Start-Sleep 1
    # (The elder's own may be: after the first jobs without the chain, his first lair is in hand.)
    $tr = Ask '/questtrack'
    if ($tr.visible -and (-not (Ask '/quests').held -or @($tr.lines | Where-Object { $_ -like 'Notice: *' }).Count)) { $fail += "tasks on screen with none in hand: $($tr.lines -join ' / ')" }
    $r.boardEnd = [ordered]@{ kindsDone = @($done.Keys); posted = $b.posted; paid = $b.paid; townsfolk = $b.townsfolk; gold = $b.gold; boardPaid = $boardPaid }
    foreach ($kind in 'clear', 'kill', 'deep', 'gather', 'rescue', 'deliver') { if (-not $done.ContainsKey($kind)) { $fail += "the board never gave a $kind" } }
    if ($done.ContainsKey('rescue') -and $b.townsfolk -lt 1) { $fail += 'no one rescued is in the town' }
    if ($b.townsfolk -gt 0) {
        Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=-4" | Out-Null
        Ask "/shot?name=ow$Seed-townsfolk&frames=60" | Out-Null
    }
    $r.gold = (Ask '/overworld').gold
    $boardBefore = $b
    # The quest log (OverworldLog): every quest paid is in it, and its figures tally with the elder's and the board's.
    $qlog = Ask '/questlog'
    # (After the chain every quest of the elder's is done; without it, none, and the log says "0", or "0 of" his chain
    # once it has been read.)
    $eldersAll = @((Ask '/quests').quests)
    $eldersDone = @($eldersAll | Where-Object { $_.state -eq 2 })
    $elderGold = [int]($eldersDone | Measure-Object reward -Sum).Sum
    $eldersSaid = if ($eldersDone.Count) { "$($eldersDone.Count) of $($eldersAll.Count)" } else { '0' }
    $r.questLog = [ordered]@{ done = @($qlog.done).Count; figures = $qlog.figures; elder = $qlog.elder; notice = $qlog.notice; newest = @($qlog.done | Select-Object -First 3) }
    if (@($qlog.done).Count -ne $eldersDone.Count + $b.paid -or $qlog.figures."Elder's quests" -notin $eldersSaid, "0 of $($eldersAll.Count)" -or [int]$qlog.figures.'Notices done' -ne $b.paid -or [int]$qlog.figures.'Gold from quests' -ne $elderGold + $boardPaid -or [int]$qlog.figures.'Townsfolk rescued' -ne $b.townsfolk) { $fail += 'the quest log does not tally with the quests paid' }
    # Its pages each pictured; the window turned to each by the page's name.
    # (The last notice's kill can gain a level, and the game's window for that keeps the log from opening.)
    Clear-Screens
    Ask '/questlog?open=1&tab=current' | Out-Null
    foreach ($page in 'current', 'done', 'deeds', 'story') {
        $shown = Ask "/questlog?tab=$page"
        if (-not $shown.open -or $shown.tab -ne $page) { $fail += "the quest log did not turn to its $page page" }
        Ask "/shot?name=ow$Seed-questlog-$page&frames=60" | Out-Null
    }
    Ask '/questlog?shut=1&tab=current' | Out-Null
    Start-Sleep 1
    }   # board
    # ------------------------------------------------------------------------------------------------------ save
    if (Want 'save') {
    # Into the maze (again, after the chain: the saved one, its thing not put in again; without the chain a new one, its
    # thing lying there); saved there, the game started again, left from the loaded save.
    if (-not $boardBefore) { $boardBefore = Ask '/board' }
    $r.gold = (Ask '/overworld').gold
    $questsBefore = @((Ask '/quests').quests | ForEach-Object { "$($_.type) $($_.key) $($_.state)" }) -join '; '
    $storyBefore = Ask '/story'
    $keepBefore = Ask '/keep'
    Clear-Screens
    Ask '/enter?n=1' | Out-Null
    $again = Wait-Level $false
    $qa = Ask '/quests'
    $r.mazeAgain = [ordered]@{ level = $again.level; kind = $again.kind; monsters = $again.monsters; orbsLying = $again.orbsLying; thingsLying = $qa.lying; marked = $qa.marked }
    $lying = if ($taken.ContainsKey($keys[1])) { 0 } else { 1 }
    if ($again.orbsLying -ne 0 -or $qa.lying -ne $lying -or $qa.marked -ne 1) { $fail += 'the maze was made anew, or its thing put in again' }
    # The quest log as it is saved: read here, inside, as going in can be the first time this place is seen.
    $qlog = Ask '/questlog'
    Ask '/save' | Out-Null
    }   # save, as far as the save
    elseif (Want 'openings') { . $Openings }
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
if (Want 'save') {
Start-Game
try {
    $loaded = Ask '/overworld'
    $r.loaded = $loaded | Select-Object level, kind, floors, travelKey, gold, player
    if ($loaded.kind -ne 'maze' -or $loaded.gold -ne $r.gold) { $fail += 'the save made inside the maze did not load as it was' }
    # The story's act is known inside a place by the line on the player, and outdoors by the land's record.
    $storyIn = Ask '/story'
    Ask '/openings?hold=1' | Out-Null
    Ask '/leave' | Out-Null
    $out = Wait-Level $true
    $r.outAfterLoad = $out | Select-Object level, kind, player, things
    $storyOut = Ask '/story'
    $r.storyAfterLoad = [ordered]@{ inside = $storyIn | Select-Object outdoors, act, player; outdoors = $storyOut | Select-Object outdoors, act, record, player }
    if ($storyIn.act -ne $storyBefore.act -or $storyOut.act -ne $storyBefore.act -or $storyOut.record -ne $storyBefore.record -or $storyOut.player -ne $storyBefore.player) { $fail += "the story's record was not as it was over the save: $($r.storyAfterLoad | ConvertTo-Json -Compress -Depth 4)" }
    $kp = Ask '/keep'
    $r.castleAfterLoad = [ordered]@{ record = $kp.record; stands = $kp.stands; warp = $kp.warp }
    if ($kp.record -ne $keepBefore.record -or -not $kp.stands -or $kp.warp -ne $keepBefore.warp) { $fail += "the castle was not as it was over the save: $($r.castleAfterLoad | ConvertTo-Json -Compress)" }
    $ql = Ask '/quests'
    $r.questsAfterLoad = $ql.quests
    if ((@($ql.quests | ForEach-Object { "$($_.type) $($_.key) $($_.state)" }) -join '; ') -ne $questsBefore) { $fail += 'the elder forgot the quests over the save' }
    if ((Want 'chain') -and (Want 'ending') -and (@($ql.quests | Where-Object { $_.state -ne 2 }).Count -or $ql.quests.Count -ne $chain.Count + $choreKeys.Count + 1)) { $fail += 'the elder forgot the quests over the save' }
    $qa = Ask '/questlog'
    $r.questLogAfterLoad = [ordered]@{ done = @($qa.done).Count; figures = $qa.figures }
    foreach ($f in "Elder's quests", 'Notices done', 'Gold from quests', 'Townsfolk rescued', 'Places explored') { if ($qa.figures.$f -ne $qlog.figures.$f) { $fail += "the quest log's $f was not as it was over the save" } }
    if (@($qa.done).Count -ne @($qlog.done).Count) { $fail += 'the quest log lost quests done over the save' }
    $bl = Ask '/board'
    $r.boardAfterLoad = [ordered]@{ posted = $bl.posted; paid = $bl.paid; townsfolk = $bl.townsfolk; papers = $bl.papersShown; notices = @($bl.notices | ForEach-Object { $_.brief }) }
    if ($bl.posted -ne $boardBefore.posted -or $bl.paid -ne $boardBefore.paid -or $bl.townsfolk -ne $boardBefore.townsfolk -or (@($bl.notices | ForEach-Object { $_.key }) -join ',') -ne (@($boardBefore.notices | ForEach-Object { $_.key }) -join ',')) { $fail += 'the board was not as it was over the save' }
    Ask "/shot?name=ow$Seed-out-after-load&frames=90" | Out-Null
    if (Want 'openings') { . $Openings }
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
}   # save, from the loaded save
if (Want 'openings') {
Start-Game
try {
    $os = Ask '/openings'
    $r.openingsAfterLoad = [ordered]@{ opened = $os.opened; reformed = $os.reformed; sites = @($os.sites | ForEach-Object { "$($_.name) open $($_.open), $($_.rocks) rocks, warp $($_.warp)" }) }
    if ($os.opened -ne $op.opened -or $os.reformed -ne $op.reformed -or @($os.sites | Where-Object { $_.open -and ($_.rocks -ne 0 -or -not $_.warp) }).Count) { $fail += 'the openings were not as they were over the save' }
    $warpsLoaded = @((Ask '/overworld').entrances | ForEach-Object { $_.key })
    if (($warpsLoaded -join ',') -ne ($warpsAfter -join ',')) { $fail += "the ways down were not as they were over the save: $($warpsLoaded -join ', ')" }
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
}   # openings, over a save
if (Want 'castle') {
# The story's castle outdoors (OverworldCastle), in games of its own from a new save, with fires to rest by.
$given = $Settings
$Settings = (@($given, 'death=found') | Where-Object { $_ }) -join ';'
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }
$c = [ordered]@{ pictures = @(); stages = @() }
$r.castle = $c
function Keep($path = '') { Ask "/keep$path" }
function Next-Game { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null; Start-Game; do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0); Ask '/monsters?on=0' | Out-Null }
# Each view pictured with only what can be seen drawn (the picture kept) and with everything drawn: they must be the same.
function Picture-Castle($tag, $only) {
    $k = Keep
    Ask '/clock?scale=0' | Out-Null
    foreach ($n in $views.Keys) {
        if ($only -and $n -notin $only) { continue }
        Stand-To $k $views[$n]
        Start-Sleep -Milliseconds 1200   # come to rest on the ground, and what was said gone or still
        Same-Drawn "$tag-$n" 10 -Again
    }
    Ask '/clock?scale=1' | Out-Null
}
# The picture just taken against the same with everything drawn (Again: taken here, and up to three times: the player may still be moving).
function Same-Drawn($name, $frames, [switch]$Again) {
    for ($try = 0; $try -lt $(if ($Again) { 3 } else { 1 }); $try++) {
        if ($Again) { Ask "/shot?name=ow$Seed-castle-$name&frames=60" | Out-Null }
        Ask '/cut?on=0' | Out-Null
        Ask "/shot?name=ow$Seed-castle-all&frames=$frames" | Out-Null
        Ask '/cut?on=1' | Out-Null
        $d = Ask "/diff?a=ow$Seed-castle-$name&b=ow$Seed-castle-all"
        $by = [double]($d.pixelsDiffering -replace '%', '')
        if ($by -le 0.05) { break }
    }
    $c.pictures += "${name}: $($d.pixelsDiffering) differ with everything drawn$(if ($try) { ", taken $($try + 1) times" })"
    if ($by -gt 0.05) { $script:fail += "castle: $name is not the same with everything drawn ($($d.pixelsDiffering))" }
}
function Note($ok, $said) { if (-not $ok) { $script:fail += "castle: $said" } }
# What stands at a stage: the squares as planned, the wards' fires, the gate's rock or its warp, the ways in on foot.
function Check-Stage($k, $n, $when) {
    $c.stages += "${when}: stage $($k.stage), stands $($k.stands), $($k.wardsAlight) wards alight with $($k.wardFires) fires, $($k.gateRocks) rocks in the gate, blocked $($k.gateBlocked), warp $($k.warp), $($k.torches) torches, $($k.otherRocks) fallen stones, walk to site $($k.walkToSite), gate $($k.walkToGate), door $($k.walkToDoor)"
    Note ($k.stage -eq $n -and $k.stands -and -not $k.rising) "${when}: not standing at stage $n ($($k.record))"
    if ($n -lt 0) { Note (-not $k.wardsAlight -and -not $k.gateBlocked -and -not $k.warp) "${when}: something of the castle is there before its day"; return }
    Note ($k.wardsAlight -eq 4 - $n -and $k.wardFires -eq 4 - $n) "${when}: $($k.wardsAlight) wards alight"
    $open = $n -eq 4
    Note ($k.gateBlocked -ne $open -and ($k.gateRocks -eq 0) -eq $open -and $k.warp -eq $open -and ($k.torches -eq 4) -eq $open) "${when}: the gate is not as it should be"
    Note ($k.walkToSite -gt 0 -and $k.walkToGate -gt 0 -and ($k.walkToDoor -gt 0) -eq $open) "${when}: the ways up to it and in on foot are wrong ($($k.walkToSite), $($k.walkToGate), $($k.walkToDoor))"
    Note ($k.thingsInStone -eq 0) "${when}: $($k.thingsInStone) things in its stone"
}
# Asked for a stage twice: the second time nothing changes.
function Twice($n) {
    Keep "?stage=$n&now=1" | Out-Null
    $a = Keep; Start-Sleep 1
    $b = Keep "?stage=$n"
    Start-Sleep 1
    $b = Keep
    $same = { param($k) "$($k.record) $($k.wardsAlight) $($k.wardFires) $($k.gateRocks) $($k.otherRocks) $($k.torches) $($k.warp) $($k.rising)" }
    Note ((& $same $a) -eq (& $same $b)) "stage $n asked for twice: $(& $same $a), then $(& $same $b)"
    $b
}
function Fall-Here {
    Ask '/overlays?clear=1' | Out-Null
    Ask '/die?gold=77' | Out-Null
    for ($i = 0; $i -lt 60; $i++) { Start-Sleep -Milliseconds 500; try { Ask '/overlays?clear=1' | Out-Null; $d = Ask '/death'; if ($d.falls -and -not $d.fallen) { Start-Sleep 1; return (Ask '/death') } } catch { } }
    throw 'the player never woke'
}
# A walk straight at a square, from outside: where it ended.
function Walk-At($x, $y, $dx, $dy) {
    Ask "/place?floor=A&x=$x&y=$y&bearing=0&pitch=0" | Out-Null
    $w = Ask "/walk?dx=$dx&dy=$dy&speed=0.05&seconds=3"
    , @([double]($w.end -replace '^\(([^,]+), ([^,]+),.*$', '$1'), [double]($w.end -replace '^\(([^,]+), ([^,]+),.*$', '$2'))
}
try {
    Next-Game
    $k = Keep
    $x = $k.at[0]; $y = $k.at[1]; $half = $k.half
    $c.site = $k | Select-Object at, half, kind, ground, walkAtSite, walkToSite, key, site, fire
    Note ($k.castle -and $k.site -and $k.fire) 'no hill, no place to stand or no fire'
    Check-Stage $k (-1) 'before'
    # On foot from the town to where the stones are looked at.
    Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
    $g = Ask "/goto?x=$([Math]::Floor($k.site[0]))&y=$([Math]::Floor($k.site[1]))&speed=0.08&seconds=150"
    $c.walkedToSite = $g.arrived
    Note $g.arrived 'the stones could not be walked to from the town'
    Picture-Castle 'before' @('air', 'front', 'gate', 'back')
    # Rested by the fire at the stones, then fallen where the castle's east wall will be: what is lost lies on ground that changes.
    $fires = @((Ask '/death').fires)
    $mine = [array]::IndexOf(@($fires | ForEach-Object { $_.id }), 'dfo-fire-castle')
    Ask "/rest?n=$mine" | Out-Null
    Start-Sleep 1
    Ask "/place?floor=A&x=$($x + $half - 0.5)&y=$($y + 0.5)&bearing=0&pitch=0" | Out-Null
    Start-Sleep 1
    $d = Fall-Here
    $c.fellBefore = [ordered]@{ lost = $d.lost.at; wokeBy = ($d.fires | Where-Object { $_.id -eq $d.rested }).place }
    Note ($d.lost.gold -eq 77 -and [Math]::Abs($d.lost.at[0] - $x - $half + 0.5) -lt 1 -and $c.fellBefore.wokeBy -eq 'the old stones') "the fall on the hill: lost at $($d.lost.at), woke by $($c.fellBefore.wokeBy)"
    # The day: it rises. Pictured as it comes, saved part-way (the save the next game starts from), and left to stand.
    Start-Sleep 9   # what is said on waking is gone, or it goes between two pictures
    Stand-To $k $views.air
    Ask "/shot?name=ow$Seed-castle-rise-0&frames=60" | Out-Null
    Keep '?stage=0' | Out-Null
    $c.risen = @()
    for ($i = 1; $i -le 4; $i++) {
        Start-Sleep -Milliseconds 700
        $m = Keep
        $c.risen += $m.risen
        Ask "/shot?name=ow$Seed-castle-rise-$i&frames=3" | Out-Null
        if ($i -eq 3) { Note ($m.rising -and $m.risen -gt 0.1 -and $m.risen -lt 1) "not part-way up when saved ($($m.risen))"; Ask '/save' | Out-Null }
    }
    for ($i = 0; $i -lt 20 -and (Keep).rising; $i++) { Start-Sleep -Milliseconds 500 }
    Ask '/clock?scale=0' | Out-Null
    Ask "/shot?name=ow$Seed-castle-stood&frames=4" | Out-Null
    Same-Drawn 'stood' 4
    Ask '/clock?scale=1' | Out-Null
    $k = Keep
    $c.rise = $k.lastRise
    Check-Stage $k 0 'risen'
    $d = Ask '/death'
    $c.lostMovedTo = $d.lost.at
    Note ([Math]::Max([Math]::Abs($d.lost.at[0] - $x - 0.5), [Math]::Abs($d.lost.at[1] - $y - 0.5)) -gt $half + 0.5 -and $d.shownHere -eq 3) "what was lost is still in the stone, or not shown ($($d.lost.at), $($d.shownHere))"
    # The save made part-way: the castle stands when it is loaded, with everything on it.
    Next-Game
    Check-Stage (Keep) 0 'saved as it rose, loaded'
    Check-Stage (Twice 0) 0 'asked twice'
    Picture-Castle 'risen'
    # Where /keep says to look from is ground to stand on and walk off again.
    $places = (Keep).views
    foreach ($n in $places.PSObject.Properties.Name) {
        $v = $places.$n
        Ask "/place?floor=A&x=$($v[0])&y=$($v[1])&bearing=$($v[2])&pitch=$($v[3])" | Out-Null
        $w = Ask '/walk?dx=1&dy=0&speed=0.05&seconds=0.5'
        Note ([double]($w.end -replace '^\(([^,]+), .*$', '$1') -gt $v[0] + 0.3) "stuck at the view '$n' ($($v -join ', ')): walked to $($w.end)"
    }
    $before = Ask '/death'
    Ask '/lost?off=0' | Out-Null
    Start-Sleep 1
    $d = Ask '/death'
    Note (-not $d.lost -and $d.gold -ge 77) 'what was lost could not be taken back from beside the castle'
    # The wards, one a game: the first picture is taken a few frames after the wall fell, before the slow reading of the whole land comes round.
    foreach ($n in 1..4) {
        if ($n -eq 4) {
            Ask "/rest?n=$mine" | Out-Null
            Start-Sleep 1
            $k = Keep
            # Through the gate's rock or over the rubble there is no way in.
            $c.triedTheWalls = @()
            foreach ($off in 0, -1, 1) { $e = Walk-At ($x + 0.5 + $off) ($y + $half + 3.5) 0 -1; $c.triedTheWalls += "gate $($e -join ', ')"; Note ($e[1] -gt $y + $half + 0.2) "walked into the shut gate to $($e -join ', ')" }
            foreach ($off in 4..($half - 3)) { $e = Walk-At ($x + 0.5 - $off) ($y + $half + 2.5) 0 -1; $c.triedTheWalls += "front $($e -join ', ')"; Note ($e[1] -gt $y + $half - 0.2) "walked over the fallen front wall to $($e -join ', ')" }
            foreach ($off in ($half - 3), ($half - 4), ($half - 5)) { $e = Walk-At ($x - $half - 1.5) ($y + 0.5 + $off) 1 0; $c.triedTheWalls += "side $($e -join ', ')"; Note ($e[0] -lt $x - $half + 1.2) "walked over the fallen side wall to $($e -join ', ')" }
        }
        Stand-To (Keep) $views.air
        Ask '/clock?scale=0' | Out-Null
        Ask "/shot?name=ow$Seed-castle-all&frames=30" | Out-Null
        Keep "?stage=$n" | Out-Null
        Ask "/shot?name=ow$Seed-castle-broke$n&frames=6" | Out-Null
        Same-Drawn "broke$n" 6
        Ask '/clock?scale=1' | Out-Null
        Check-Stage (Twice $n) $n "ward $n broken"
        # From every side whole and open; between, from the two that show the most of what fell.
        if ($n -eq 4) { Picture-Castle "stage$n" } else { Picture-Castle "stage$n" @('air', 'roofs') }
        Ask '/save' | Out-Null
        Next-Game
        Check-Stage (Keep) $n "stage $n loaded"
        if ($n -eq 4) { Picture-Castle "loaded$n" @('air', 'roofs') }
    }
    # In by the gate, on foot from the fire.
    Ask "/rest?n=$mine&look=1" | Out-Null
    $g = Ask "/goto?x=$x&y=$($y + $half + 1)&speed=0.05&seconds=60"
    $c.walkedToDoor = $g.arrived
    Note $g.arrived 'could not walk up to the open gate'
    $c.door = Through-The-Door ($x + 0.5) 3
    Note $c.door.stopped "the gate's door stopped nobody, or did not open: $($c.door | ConvertTo-Json -Compress)"
    $in = Wait-Level $false
    $lord = Ask '/boss'
    $c.inside = [ordered]@{ level = $in.level; kind = $in.kind; floors = $in.floors; key = $in.travelKey; monsters = $in.monsters; lord = @($lord.bosses | ForEach-Object { "$($_.name) of level $($_.level) on floor $($_.floor)" }); loadingMs = [int]((Select-String -Path $log -Pattern 'loading: (\d+) ms' | Select-Object -Last 1).Matches[0].Groups[1].Value) }
    Note ($in.kind -eq 'castle' -and $in.floors -eq 4 -and $in.travelKey -eq $k.key -and @($lord.bosses).Count -eq 1) "behind the gate: $($c.inside | ConvertTo-Json -Compress)"
    Ask "/shot?name=ow$Seed-castle-inside&frames=90" | Out-Null
    # Saved inside, the game started again; fallen there: awake by the gate's fire, the pack left below; in again and out.
    Ask '/save' | Out-Null
    Next-Game
    $in = Ask '/overworld'
    Note ($in.kind -eq 'castle' -and $in.travelKey -eq $k.key) "the save made inside the castle did not load as it was ($($in.kind))"
    $d = Fall-Here
    $by = $d.fires | Where-Object { $_.id -eq 'dfo-fire-castle' }
    $o = Ask '/overworld'
    $c.fellInside = [ordered]@{ lost = $d.lost.place; wokeBy = $by.place; at = $o.player; stand = $by.stand }
    Note ($o.outdoors -and $by.place -eq 'the castle gate' -and [Math]::Abs($o.player[0] - $by.stand[0]) + [Math]::Abs($o.player[1] - $by.stand[1]) -lt 0.8 -and $d.lost.place -eq 'The Risen Castle') "fallen in the castle: $($c.fellInside | ConvertTo-Json -Compress)"
    Ask "/shot?name=ow$Seed-castle-woken&frames=60" | Out-Null
    Ask "/enter?n=$((Keep).entrance)" | Out-Null
    $in = Wait-Level $false
    Note ((Ask '/death').shownHere -eq 3) 'what was lost in the castle is not shown there'
    Ask '/leave' | Out-Null
    $o = Wait-Level $true
    $c.cameOut = $o.player
    Note ([Math]::Abs($o.player[0] - $x - 0.5) -lt 0.6 -and $o.player[1] -gt $y + $half + 1.5 -and $o.player[1] -lt $y + $half + 3.5) "came out at $($o.player), not before the gate"
    Check-Stage (Keep) 4 'come back out'
    Ask "/shot?name=ow$Seed-castle-out&frames=90" | Out-Null
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null; $Settings = $given }
}   # castle
if (Want 'store') {
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }
$s = [ordered]@{ price = 0 }
$r.store = $s
function Store($q = '') { Ask "/store$q" }
function Say($ok, $said) { if (-not $ok) { $script:fail += "store: $said" } }
# Things as one line each, in one order: the name, how many, a wand's charges, a potion's kind, what it is enchanted with, its condition and the print of all of it.
function Lines($things) { @($things | ForEach-Object { "$($_.name) x$($_.count) charges $($_.charges) kind $($_.kind) [$($_.enchanted)] $($_.condition) $($_.print)" } | Sort-Object) }
function Same-Things($a, $b) { ((Lines $a) -join "`n") -ceq ((Lines $b) -join "`n") }
Start-Game
try {
    Wait-Fade
    # Before the day: no offer, whatever the gold.
    $a = Store '?gold=500&smith=1&buy=1'
    $s.before = [ordered]@{ places = $a.places; said = $a.said; did = $a.did[1] }
    Say (-not $a.offered -and -not $a.bought -and $a.gold -eq 500 -and -not $a.square -and $a.said -notmatch 'strongbox|gold') "the smith had something to sell on a quiet evening: $($a.said)"
    Store '?gold=40' | Out-Null
    $places = $a.places
    $lasting = $a.lasting
    # The day hurried through; then the elder tells of it, and sews on the first pocket.
    Ask '/story?event=2' | Out-Null
    Start-Sleep 9
    $a = Store '?smith=1'
    Say (-not $a.offered) 'the smith made his offer with the looters in the square'
    # Everybody indoors but the hens, the smith too (his words are for when he is back); and he comes back once the looters are gone.
    for ($i = 0; $i -lt 40; $i++) {
        $fk = Ask '/folk'
        $out = @($fk.folk | Where-Object { $_.name -notlike '*hen' -and ($_.does -like 'walks*' -or -not ($_.does -like 'inside*' -or $_.does -like 'keeper*' -and $_.does -notlike 'keeper stall*')) } | ForEach-Object { "$($_.name) $($_.does)" })
        if (-not $out.Count) { break }
        Start-Sleep 1
    }
    $s.indoors = "all in $($i + 9) seconds after the day was hurried through: $($out.Count -eq 0); the smith: $(@($fk.folk | Where-Object { $_.name -eq 'Bran' })[0].does)"
    Say ($fk.danger -eq 1 -and $out.Count -eq 0) "still out with the looters about: $($out -join ', ')"
    $down = (Store).smith[2]
    Ask '/story?looters=kill' | Out-Null
    Start-Sleep 1
    Clear-Screens
    for ($i = 0; $i -lt 60; $i++) {
        if (@((Ask '/folk').folk | Where-Object { $_.name -eq 'Bran' })[0].does -like 'bran*' -and ($up = (Store).smith[2]) -gt $down + 20) { break }
        Start-Sleep 1
    }
    $s.smithBack = "$i seconds after the looters"
    Say ($i -lt 60) 'the smith did not come back to his place'
    $t = Ask '/talk'
    Clear-Screens
    $a = Store "?gold=$($a.price - 1)&smith=1&buy=1"
    $s.price = $a.price; $s.holds = $a.holds; $s.refused = $a.did
    $s.places = @("$places new", "$($a.places) told")
    Say ($t.said -match 'Your pack holds one thing more' -and $a.places -eq $places + 1) "the elder's first pocket: $places places, then $($a.places)"
    Say ($a.offered -and -not $a.bought -and $a.gold -eq $a.price - 1 -and -not $a.square -and $a.did[0] -match "costs $($a.price) gold") "a gold piece short: $($a.did -join ' / ')"
    # In play: his word opens the offer, and the button pays (the window pictured).
    Store "?gold=$($a.price + 25)&look=smith" | Out-Null
    Ask "/shot?name=ow$Seed-store-smith&frames=90" | Out-Null
    $o = Store '?offer=1'
    Ask "/shot?name=ow$Seed-store-offer&frames=60" | Out-Null
    Store '?shut=1' | Out-Null
    $a = Store '?buy=1'
    Say ($a.bought -and $a.gold -eq 25 -and $a.square -and $a.parts -eq 6 -and $o.window) "not bought: $($a.did -join ' / '), $($a.gold) gold left, $($a.parts) parts"
    $twice = Store '?gold=500&buy=1'
    Say ($twice.gold -eq 500 -and $twice.parts -eq 6) 'a second one was sold'
    Store '?gold=25' | Out-Null
    # Things a quest asks for: the elder's apples, and his parcel.
    Ask '/monsters?on=0' | Out-Null
    for ($i = 0; $i -lt 5; $i++) { Ask '/chores?stand=apple' | Out-Null; Start-Sleep -Milliseconds 400; Ask '/chores?pick=1' | Out-Null; Start-Sleep -Milliseconds 400 }
    Start-Sleep 1
    $b = Store
    $n = @($b.tasks.count)
    $b = Store '?put=Wild Apple'
    $n += $b.tasks.count
    $lying = (Ask '/chores').applesLying
    $t = Ask '/talk'
    Clear-Screens
    $n += (Ask '/quests').held.count
    $more = (Ask '/chores').applesLying - $lying
    $b = Store '?take=Wild Apple'
    $n += $b.tasks.count
    $s.apples = [ordered]@{ counted = $n; said = $t.said; paidWhileStored = $t.paid; scattered = $more }
    Say (($n -join ',') -eq '5,0,0,5' -and $t.paid -eq 0 -and $more -eq 0 -and $t.said -match 'strongbox') "the apples: counted $($n -join ', ') (carried, stored, asked, taken out), $($t.paid) paid, $more more scattered: $($t.said)"
    $t = Ask '/talk'
    Clear-Screens
    Say (@($t.given).Count -gt 0) 'the apples taken out were not paid for'
    for ($i = 0; $i -lt 4; $i++) {
        $tree = Ask '/chores?stand=tree&hp=1'
        Start-Sleep -Milliseconds 500
        for ($k = 0; $k -lt 12 -and (Ask '/chores').trees -eq $tree.trees; $k++) { Ask '/exp?swing=1' | Out-Null; Start-Sleep -Milliseconds 900 }
        Ask '/chores?stand=log' | Out-Null; Start-Sleep -Milliseconds 400
        Ask '/chores?pick=1' | Out-Null; Start-Sleep -Milliseconds 600
    }
    Make-Room 'the parcel'
    $t = Ask '/talk'
    Clear-Screens
    $what = $t.held.what
    $b = Store "?put=$what"
    $t = Ask '/talk'
    Clear-Screens
    $page = "$((Ask '/questlog') | ConvertTo-Json -Depth 6 -Compress)"
    $c = Store
    $all = @($c.pack; $c.stored | Where-Object { $_ }) | Where-Object { $_.name -eq $what }
    $s.parcel = [ordered]@{ what = $what; put = $b.did; said = $t.said; inAll = @($all).Count }
    Say ($t.held.type -eq 'deliver' -and @($all).Count -eq 1 -and @($c.stored).Count -eq 1 -and $t.said -match 'strongbox' -and $page -match 'in your strongbox') "the parcel locked away: $(@($all).Count) of them in all, $($t.said)"
    $c = Store "?take=$what"
    Say (@($c.pack | Where-Object { $_.name -eq $what }).Count -eq 1 -and @($c.stored).Count -eq 0) 'the parcel did not come out'
    # In: everything carried, and what the test gives.
    $a = Store '?give=1'
    $had = @($a.pack)
    $s.things = Lines $had
    Say (@($had | Where-Object { $_.enchanted }).Count -ge 1 -and @($had | Where-Object { $_.charges -eq 2 }).Count -eq 1 -and @($had | Where-Object { $_.count -eq 7 }).Count -eq 1) "the things to store were not all given: $($a.did -join ', ')"
    $a = Store '?put=all'
    Say ((Same-Things $a.stored $had) -and @($a.pack).Count -eq 0) "not everything went in as it was: $($a.did -join ', ')"
    Store '?look=square' | Out-Null
    Start-Sleep 5   # what was said gone from the screen
    Ask "/shot?name=ow$Seed-store-square&frames=90" | Out-Null
    # Saved and started again: the same store, and the pack's places.
    Ask '/questsave' | Out-Null
    Restart
    Wait-Fade
    $b = Store
    $s.loaded = "$(@($b.stored).Count) stored, $($b.places) places, $($b.parts) parts, bought $($b.bought)"
    Say ((Same-Things $b.stored $had) -and @($b.pack).Count -eq 0 -and $b.places -eq $places + 1 -and $b.square -and $b.parts -eq 6) "not the same over a save and a start again: $($s.loaded)"
    # Out by the pointer in the window (the first two), pictured, then the rest: all as they were.
    Store '?look=square' | Out-Null
    Store '?open=1' | Out-Null
    Start-Sleep 1
    Store '?click=box:0' | Out-Null
    $w1 = Store '?click=box:0'
    $over = Store '?over=box:3'
    Ask "/shot?name=ow$Seed-store-window&frames=60" | Out-Null
    Say ($over.window -and @($w1.pack).Count -eq 2 -and @($w1.stored).Count -eq $had.Count - 2) "the pointer did not move two things out ($(@($w1.pack).Count) carried)"
    $b = Store '?take=all&shut=1'
    Say ((Same-Things $b.pack $had) -and @($b.stored).Count -eq 0) "not everything came out as it was: $((Lines $b.pack) -join ' / ')"
    # A stack to its stack, both ways.
    Store '?put=Arrows' | Out-Null
    Store '?give=1' | Out-Null
    $in = Store '?put=Arrows'
    $one = @($in.stored | Where-Object { $_.name -eq 'Arrows' })
    Store '?take=Arrows' | Out-Null
    Store '?give=1' | Out-Null
    $b = Store
    $two = @($b.pack | Where-Object { $_.name -eq 'Arrows' })
    $s.arrows = "$($one[0].count) in one place stored, $($two[0].count) in one place carried"
    Say ($one.Count -eq 1 -and $one[0].count -eq 14 -and $two.Count -eq 1 -and $two[0].count -eq 21) "the arrows did not join: $($s.arrows)"
    # The pack's places, as each place is laid to rest; and never by the game's lasting upgrade.
    foreach ($k in 0..3) { Ask "/story?rest=$k" | Out-Null; $s.places += "$((Store).places) with $($k + 1) at rest" }
    $c = Store
    Say ($c.places -eq $places + 5 -and $c.pockets -eq 5 -and $c.lasting -eq $lasting) "the pack's places: $($s.places -join ', '); lasting upgrades $lasting, then $($c.lasting)"
    Ask '/questlog?open=1&tab=story' | Out-Null
    Ask "/shot?name=ow$Seed-store-story&frames=60" | Out-Null
    Ask '/questlog?shut=1' | Out-Null
    $s.page = (Ask '/story').page
    # The ending: one before the castle's gate too, onto the same store.
    $c = Store '?put=all'
    $kept = @($c.stored)
    Ask '/story?end=1' | Out-Null
    for ($i = 0; $i -lt 30 -and -not (Store).castle; $i++) { Start-Sleep 1 }
    Start-Sleep 8   # the card read and gone
    Clear-Screens
    $c = Store '?look=castle'
    Ask "/shot?name=ow$Seed-store-castle&frames=90" | Out-Null
    Store '?open=1' | Out-Null
    Ask "/shot?name=ow$Seed-store-castle-window&frames=60" | Out-Null
    $c = Store '?shut=1'
    Say ($c.castle -and $c.square -and $c.parts -eq 12 -and (Same-Things $c.stored $kept) -and $c.gold -eq (Store).gold) "the castle's strongbox: at $($c.castle), $($c.parts) parts, $(@($c.stored).Count) stored of $($kept.Count)"
    Ask '/monsters?on=1' | Out-Null
    Ask '/questsave' | Out-Null
    Restart
    $c = Store
    $s.after = "$(@($c.stored).Count) stored, $($c.places) places, $($c.parts) parts, the castle's at $($c.castle)"
    Say ($c.castle -and $c.parts -eq 12 -and (Same-Things $c.stored $kept) -and $c.places -eq $places + 5) "after the ending, saved and started again: $($s.after)"
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
}   # store
if (Want 'finish') {
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }
$z = [ordered]@{ walks = @() }
$r.finish = $z
function Say($ok, $said) { if (-not $ok) { $script:fail += "finish: $said" } }
# Everything the land's quests ask for, there and walked to.
function Sound($when) {
    $f = Ask '/finishable'
    $bad = @($f.checks | Where-Object { -not $_.ok } | ForEach-Object { "$($_.what) $($_.key): $($_.said)" })
    Say ($bad.Count -eq 0 -and $f.checks.Count -gt 20) "${when}: $($bad -join '; ') ($($f.checks.Count) looked at)"
    $z.$when = "$($f.checks.Count) looked at, $($bad.Count) that can't be finished"
    $f
}
# What lies of a gather in hand: walked to, off the town's ground, in nothing, and under a tree if it grows on one.
function Lying($f, $least, $trees, $when) {
    $l = @($f.lying)
    $bad = @($l | Where-Object { -not $_.walked -or $_.fromTown -lt 15 -or $_.covered -lt 0.28 -or ($trees -and $_.trunk -gt 2.6) })
    Say ($l.Count -ge $least -and $bad.Count -eq 0) "${when}: $($l.Count) lie there, for $least; badly: $($bad | ConvertTo-Json -Compress)"
    "$($l.Count) lying, $($bad.Count) badly; the nearest two $(Closest $l) apart"
}
function Closest($l) {
    $best = 999.0
    for ($i = 0; $i -lt $l.Count; $i++) { for ($j = 0; $j -lt $i; $j++) { $best = [Math]::Min($best, [Math]::Sqrt([Math]::Pow($l[$i].at[0] - $l[$j].at[0], 2) + [Math]::Pow($l[$i].at[1] - $l[$j].at[1], 2))) } }
    [Math]::Round($best, 1)
}
function Go($what, $x, $y, $near = 1.2) {
    for ($try = 0; $try -lt 3; $try++) {
        $g = Ask "/goto?x=$x&y=$y&speed=0.08&seconds=100&fine=1"
        Clear-Screens
        $p = (Ask '/chores').player
        if ($g.arrived -or $g.error -ne 'out of time') { break }
    }
    $off = [Math]::Sqrt([Math]::Pow($p[0] - $x, 2) + [Math]::Pow($p[1] - $y, 2))
    $z.walks += "$what $(if ($off -le $near) { 'reached' } else { "NOT reached, $([Math]::Round($off, 1)) off: $($g.error)" })"
    Say ($off -le $near) "$what could not be walked to, $([Math]::Round($off, 1)) off: $($g.error)"
}
# (The walk is the one the reckoning itself found, by half squares: a way it is wrong about is a walk that sticks.)
# The nearest thing lying walked to on foot and picked up by the game's own use of it.
function Pick-Nearest($what) {
    $f = Ask '/finishable'
    $p = (Ask '/chores').player
    $a = $f.lying | Sort-Object { [Math]::Sqrt([Math]::Pow($_.at[0] - $p[0], 2) + [Math]::Pow($_.at[1] - $p[1], 2)) } | Select-Object -First 1
    if (-not $a) { Say $false "no more $what lie anywhere"; return }
    Go $what $a.at[0] $a.at[1] 1.0
    Start-Sleep -Milliseconds 500
    $u = Ask '/chores?pick=1'
    Say ($u.picked -ge 1) "$what at ($($a.at -join ', ')) was walked to and could not be picked up"
    Start-Sleep -Milliseconds 300
}
function By-Elder { Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=0" | Out-Null }
try {
    Start-Game
    Wait-Fade
    $town = (Ask '/overworld').town
    # The quiet: five jobs in every land, and all that is asked for there.
    $c = Ask '/chores'
    $z.jobs = @($c.chores | ForEach-Object { "$($_.type) $($_.need) $($_.what)" }) -join ', '
    Say ((@($c.chores).type -join ',') -eq 'gather,gather,deliver,clear,visit') "the first jobs are $($z.jobs)"
    Sound 'the quiet land' | Out-Null
    # The apples: asked for, two walked to and picked; the rest put out of reach, and brought back; asked for again; all paid.
    $z.asked = (Ask '/talk').said
    $f = Ask '/finishable'
    $z.applesAsked = Lying $f 8 $true 'the apples asked for'
    $l = $f.lying[0].at
    Ask '/questtrack?ui=1' | Out-Null
    Ask "/place?floor=A&x=$($c.apples[0] + 0.5 + 9 * [Math]::Sign($town[0] - $c.apples[0]))&y=$($c.apples[1] + 0.5)&bearing=$(if ($town[0] -gt $c.apples[0]) { 180 } else { 0 })&pitch=-6" | Out-Null
    Ask "/shot?name=ow$Seed-finish-apples&frames=90" | Out-Null
    $z.onScreen = (Ask '/questtrack').lines
    Say ("$($z.onScreen)" -match 'The nearest is') "nothing on screen of the nearest apple: $($z.onScreen -join ' / ')"
    Ask '/questtrack?ui=0' | Out-Null
    By-Elder
    Pick-Nearest 'an apple'
    Pick-Nearest 'an apple'
    $f = Ask '/finishable?lift=apple'
    $z.applesLifted = "$($f.'dfo-quest'.outOfReach) out of reach, $($f.'dfo-quest'.lying) not"
    Say ($f.'dfo-quest'.outOfReach -ge 6) "the apples were not put out of reach: $($z.applesLifted)"
    $f = Ask '/finishable?look=1'
    $z.applesBack = "$($f.'dfo-quest'.lying) within reach, $($f.'dfo-quest'.outOfReach) not"
    Say ($f.'dfo-quest'.lying -ge 3 -and $f.'dfo-quest'.outOfReach -eq 0) "the apples were not brought back within reach: $($z.applesBack)"
    By-Elder
    $t = Ask '/talk'
    $z.askedAgain = $t.said
    Say ($t.said -match 'more have come down' -and $t.held.count -eq 2) "asked again, the elder said: $($t.said)"
    $z.applesAgain = Lying (Ask '/finishable') 6 $true 'the apples laid again'
    foreach ($i in 1..3) { Pick-Nearest 'an apple' }
    $q = (Ask '/quests').held
    Say ($q.done) "$($q.count) of 5 apples counted"
    By-Elder
    Say (@((Ask '/talk').given).Count -gt 0) 'the five apples were not paid for'
    # The rest of the first jobs' places, on foot from the town.
    Ask '/monsters?on=0' | Out-Null
    Go 'the woodlot' ($c.woodlot[0] + 0.5) ($c.woodlot[1] + 5.5) 2
    Go 'the pond' ($c.pond[0] + 0.5) ($c.pond[1] + 3.5) 2
    $h = (Ask '/board').hermit
    if ($h) { Go 'the hermit' ([double]$h.at[0] + 1) ([double]$h.at[1] + 1.5) 2.2 }
    By-Elder
    Go 'the hill' $c.hill[0] ($c.hill[1] + 3) 4
    Ask '/monsters?on=1' | Out-Null
    # The day the ground splits, by hand.
    Ask '/story?event=2' | Out-Null
    for ($i = 0; $i -lt 30 -and (Ask '/keep').rising; $i++) { Start-Sleep -Milliseconds 500 }
    Ask '/story?looters=kill' | Out-Null
    Clear-Screens
    Sound 'after the day' | Out-Null
    $w = Ask '/overworld'
    $lairs = @($w.beasts.lairs | Where-Object { $_.id -notlike 'dfo-lair-pond*' })
    Ask '/monsters?on=0' | Out-Null
    By-Elder
    foreach ($a in $lairs | Select-Object -First 3) { $p = $a.id -split '-'; Go "the lair $($a.kind)" ([int]$p[4] + 0.5) ([int]$p[5] + 0.5) 3.5 }
    Ask '/monsters?on=1' | Out-Null
    # A clear: its beasts where nobody can get at them brought back, one gone unseen counted, the rest killed.
    By-Elder
    $a = $lairs[0]
    Ask "/finishable?hold=clear&key=$([uri]::EscapeDataString($a.id))&need=$($a.alive)&what=DUNGEON:$($a.kind)" | Out-Null
    Start-Sleep 1
    $f = Ask '/finishable?astray=1'
    $s1 = @($f.checks | Where-Object { $_.what -eq 'lair' -and $_.key -eq $a.id })[0]
    $f = Ask '/finishable?look=1'
    $s2 = @($f.checks | Where-Object { $_.what -eq 'lair' -and $_.key -eq $a.id })[0]
    Ask '/finishable?vanish=1' | Out-Null
    Start-Sleep 6
    $n = (Ask '/quests').held.count
    $k = Ask "/questkill?n=$($a.alive)"
    $z.clear = "$($s1.said); then $($s2.said), $($f.sentHome) sent home; one gone: $n counted; $($k.count) of $($a.alive) in the end"
    Say (-not $s1.ok -and $s2.ok -and $f.sentHome -ge $a.alive - 1 -and $n -eq 1 -and $k.held.done) "a clear: $($z.clear)"
    Clear-Screens
    # The board: a trophy put out of reach, all of them lost once; a parcel lost; a ground's things asked for again.
    $z.lair = (Ask '/finishable?post=lair').posted
    $t = Ask '/boardtake?n=0'
    Start-Sleep 2
    Ask '/questkill?kind=job&n=20' | Out-Null
    Start-Sleep 1
    Clear-Screens
    By-Elder
    $what = $t.held.what
    $f = Ask "/finishable?lift=$([uri]::EscapeDataString("$what".ToLower()))"
    $out1 = $f.'dfo-job'.outOfReach
    $f = Ask '/finishable?look=1'
    $z.trophies = "$($f.'dfo-job'.lying) $what lying for $($t.held.need), $out1 put out of reach, $($f.'dfo-job'.outOfReach) still"
    Say ($out1 -ge $t.held.need -and $f.'dfo-job'.outOfReach -eq 0 -and $f.'dfo-job'.lying -ge $t.held.need) "the trophies: $($z.trophies)"
    Ask '/questgather' | Out-Null
    Ask '/finishable?lose=1' | Out-Null
    Start-Sleep 1
    $t2 = Ask '/boardtake?n=0'
    $f = Ask '/finishable'
    $z.trophiesLost = "$($t2.said) $($f.'dfo-job'.yield) beasts there, for $($t.held.need)"
    Say ($f.'dfo-job'.yield + $f.'dfo-job'.lying -ge $t.held.need) "trophies lost, and none to be had: $($z.trophiesLost)"
    Clear-Screens
    if ($h) {
        $z.parcel = (Ask '/finishable?post=deliver').posted
        $t = Ask '/boardtake?n=0'
        $one = (Ask '/finishable?lose=1').lost
        $t2 = Ask '/boardtake?n=0'
        $z.parcelLost = $t2.said
        Say ($one -eq 1 -and $t2.said -match 'another' -and @(Pack | Where-Object { $_ -eq $t.held.what }).Count -eq 1) "a notice's parcel lost: $($t2.said)"
    }
    $z.ground = (Ask '/finishable?post=ground').posted
    $t = Ask '/boardtake?n=0'
    $f = Ask '/finishable'
    $z.groundLying = Lying $f ($t.held.need + 3) ($t.held.what -eq 'Wild Apple') "the notice's $($t.held.what)"
    Ask '/monsters?on=0' | Out-Null
    $at = @($f.lying)[0].at
    Go "one of the notice's $($t.held.what)" $at[0] $at[1] 1.0
    Ask '/monsters?on=1' | Out-Null
    By-Elder
    $t2 = Ask '/boardtake?n=0'
    Say ($t2.said -match 'More have been seen') "asked for again, the board said: $($t2.said)"
    $z.groundAgain = Lying (Ask '/finishable') ($t.held.need + 3) ($t.held.what -eq 'Wild Apple') "the notice's $($t.held.what), again"
    # Behind each mouth by the town: its bottom, its keepsake, and the keepsake again once it is lost.
    $z.places = @()
    $w = Ask '/overworld'
    for ($n = 0; $n -lt @($w.entrances).Count; $n++) {
        Clear-Screens
        Ask "/enter?n=$n" | Out-Null
        $in = Wait-Level $false
        $key = [uri]::EscapeDataString($in.travelKey)
        $f = Ask '/finishable'
        $row = "$($in.level): $(@($f.checks | ForEach-Object { "$($_.what) $($_.said)" }) -join ', ')"
        Say (@($f.checks | Where-Object { $_.what -eq 'keepsake' }).Count -eq 1 -and $f.bad -eq 0) "the keepsake in $row"
        if ($in.levelOfFloors) {
            $floors = [int](($in.travelKey -split '-')[2])
            Ask "/finishable?hold=deep&key=$key&need=$floors" | Out-Null
            Start-Sleep 1
            Ask '/questdeep' | Out-Null
            Start-Sleep 2
            $deep = (Ask '/quests').held
            $row += "; floor $($deep.count) of $floors at the bottom"
            Say ($deep.done) "the bottom of ${row}"
            if ($in.kind -ne 'dungeon') {
                $goal = Ask '/goal'
                $row += "; the orb's place walked to and back: $($goal.orbWalkedBothWays)"
                Say ($goal.orbWalkedBothWays) "the way to $row"
            }
        }
        Ask "/finishable?hold=fetch&key=$key&need=1" | Out-Null
        $got = (Ask '/takething').taken
        Ask '/finishable?lose=1' | Out-Null
        Start-Sleep 7   # looked at every five seconds
        $q = Ask '/quests'
        $f = Ask '/finishable'
        $row += "; $got taken and lost, $($q.lying) lying after"
        Say ($got -and $q.lying -eq 1 -and $f.bad -eq 0) "the keepsake lost in $row"
        $z.places += $row
        Clear-Screens
        Ask '/leave' | Out-Null
        Wait-Level $true | Out-Null
    }
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null }
}   # finish
$r.screensCleared = $script:screensCleared
$r.exceptions = $script:exceptions + @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count
if ($r.exceptions -gt 0) { $fail += 'exceptions in test\game.log' }
$r.failed = $fail
$file = Join-Path $root "test\shots\overworld-$Seed$(if ($whole) { '' } else { '-' + ($want -join '-') }).json"
$r | ConvertTo-Json -Depth 6 | Set-Content $file
Write-Host "Figures in $file"
if ($fail.Count) { Write-Host "FAILED: $($fail -join '; ')"; exit 1 } else { Write-Host 'Passed (now look at the pictures).' }
