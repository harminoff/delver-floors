# The outdoor level's trial (Overworld.java, OVERWORLD.md): starts its own games from test\game and stops them.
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
#   land      the land, the new player's kit and the story's record, the lairs (the fliers' heights), the ruins and
#             places pictured, the walks to the entrances, the sealed entrances shut
#   event     the story's day the ground splits (OverworldStory), in a land made with it: the quiet before (no beasts, the
#             four mouths by the town shut and walked into, the board shut), saved and started again; the shaking, the
#             flash and the sky's turn, read and pictured as they go; the same from a save made as the ground shook, and
#             again from one made with the looters about; the looters, what the elder says, the mouths opened and gone
#             into, the lairs filled, the board open; four places laid to rest and the ending, by hand, not kept. In a
#             land without the story: that a call for the event changes nothing
#   chain     the elder's chain from its first word to its last (its first lairs walkers at level 1), and the rewards' sweep
#   board     the notice board, its window, every kind of notice, and the quest log
#   save      into the maze, saved there, the game started again and left from the loaded save
#   openings  the sealed entrances let go, the first gone into, and all of it over a save outdoors
#
# A part run without those before it makes its own start where it has to, and leaves out what rests on them: in a land
# with the story the day the ground splits is hurried through by hand; in one without it the board is opened by hand
# (the elder opens it there after his lairs); a save without the chain finds the maze new, its thing lying;
# the openings without quests done open the first by hand, and nothing has been finished to fall in. Its figures then go
# to test\shots\overworld-<seed>-<parts>.json.
#
#   .\tools\test-overworld.ps1 -Seed 1
#   .\tools\test-overworld.ps1 -Seed 9 -Parts land,board -Port 47832
#   .\tools\test-overworld.ps1 -Seed 9 -Parts land -Settings 'story=0'     # any setting of an Adventure, as run-test.ps1 takes them
param(
    [string]$Seed = '1',
    [int]$Port = 47830,
    [int]$Slot = 5,
    [string]$Parts = '',
    [string]$Settings = '',
    # kit: the player the game makes with its starting kit. bare: the one it makes in a slot whose tutorial has not been
    # seen (any slot never played in): nothing in the pack, level 2. Either is given an Adventure's kit (OverworldKit).
    [ValidateSet('kit', 'bare')][string]$Player = 'kit'
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$log = Join-Path $root 'test\game.log'
$u = "http://127.0.0.1:$Port"
$known = 'land', 'event', 'chain', 'board', 'save', 'openings'
# (Run with powershell -File, a list arrives as one string: split here.)
$want = @($Parts -split ',' | ForEach-Object { $_.Trim().ToLower() } | Where-Object { $_ })
foreach ($p in $want) { if ($p -notin $known) { throw "no such part: $p (the parts are $($known -join ', '))" } }
$whole = $want.Count -eq 0
if ($whole) { $want = $known }
function Want($part) { $want -contains $part }
# Whether the land is made with the story (OverworldStory): a new one is, unless told not to be.
$story = $Settings -notmatch '(^|;)\s*story=0'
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
$slotDir = Join-Path $root "test\game\save\$Slot"
if (Test-Path $slotDir) { Remove-Item -Recurse -Force $slotDir }   # the test copy's own save, never the real game's
# Whether the slot's tutorial has been seen is kept beside the slots (save\game_<slot>.dat), and says which player the
# game makes: written or taken away here, so a run is the same whatever was run in the slot before.
$progress = Join-Path $root "test\game\save\game_$Slot.dat"
if (Test-Path $progress) { Remove-Item -Force $progress }
if ($Player -eq 'kit') { New-Item -ItemType Directory -Force (Split-Path $progress) | Out-Null; [IO.File]::WriteAllText($progress, "{`n`"sawTutorial`": true`n}") }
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
    # (In a land with the story they are counted from the day the ground split.)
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

Start-Game
try {
    do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
    $w = Ask '/overworld'
    $town = $w.town   # (known to the game that made the land, not to one that loaded it)
    $keys = @($w.entrances | ForEach-Object { $_.key })
    # The four mouths by the town: open ways down, or (in the quiet of a land with the story) shut, by their record.
    $mouths = if ($story) { @((Ask '/openings').near) } else { @($w.entrances) }
    # The sealed entrances are held shut while the quests and the board are done, so the places they go to stay as they were.
    Ask '/openings?hold=1' | Out-Null
    # ------------------------------------------------------------------------------------------------------ land
    if (Want 'land') {
    $r.land = $w | Select-Object size, kind, things, trees, decorated, builtMs, open, water, sloped, steepest, land, town, houses, roads, tracks, rocks, bushes, props, ruins, shops
    $r.startedMs = [int]((Select-String -Path $log -Pattern 'loading: (\d+) ms' | Select-Object -Last 1).Matches[0].Groups[1].Value)
    $r.paths = Ask '/paths'
    $r.fps = (Ask '/fps?seconds=3').fps
    # A new Adventure's kit (OverworldKit): one lesser missile wand and no other, a blade in hand, armour worn, a health
    # potion known for one, bread. And the story's record (OverworldStory), written with the land and on the player.
    $st = Ask '/story'
    $r.story = $st | Select-Object story, act, record, player, madeWith, stage
    $r.kit = [ordered]@{ seenTo = $st.kit; has = $st.has; pack = (Ask '/death').pack }
    $h = $st.has
    if ($h.missileWands -ne 1 -or $h.otherWands -ne 0 -or -not $h.blade -or $h.held -ne $h.blade -or -not $h.body -or -not $h.legs -or $h.healthPotions -lt 1 -or -not $h.healthKnown -or $h.bread -lt 1) { $fail += "the new player's kit is not all there: $($h | ConvertTo-Json -Compress)" }
    $storyWanted = [int]$story
    if ($st.madeWith -ne $storyWanted -or $st.story -ne $storyWanted -or $st.act -ne $storyWanted -or [bool]$st.record -ne [bool]$storyWanted -or ($storyWanted -and $st.record -ne 'story 1|1||0')) { $fail += "the story's record is not as a new land's should be: $($st | Select-Object story, act, record, player, madeWith | ConvertTo-Json -Compress)" }
    if (-not $w.outdoors -or $mouths.Count -ne 4 -or ($story -and @($w.entrances).Count -ne 0)) { $fail += 'not outdoors with four entrances' }
    if ($w.houses -lt 6 -or $w.ruins.Count -ne 3 -or $w.shops.Count -ne 4 -or -not $w.elder) { $fail += 'the town or the ruins are not all there' }
    if ($r.paths.differing -ne 0 -or $r.paths.gridDiffering -ne 0) { $fail += 'the quick path finding differs from the game''s' }
    Ask "/land?name=ow$Seed-land&scale=5" | Out-Null
    # Water lies below its banks: none level with or above the ground beside it, which looked laid on top of the land.
    $wc = Ask '/landcheck'
    $r.water = [ordered]@{ aboveLand = $wc.waterAboveLand; pools = $wc.pools }
    if ($wc.waterAboveLand -ne 0) { $fail += "water above its banks at $($wc.waterAboveLand) edges" }
    Ask "/shot?name=ow$Seed-start&frames=90" | Out-Null
    # The lairs: here in a land without the story; in one with it they are empty until the ground splits (the event's part).
    if (-not $story) { . $Lairs }
    else {
        $r.lairsWaiting = @($w.beasts.waiting | ForEach-Object { "$($_.creatures) $($_.kind), level $($_.level), $($_.id)" })
        if (@($w.beasts.waiting).Count -lt 6 -or @($w.beasts.lairs | Where-Object { $_.id -notlike 'dfo-lair-pond*' }).Count -or $w.beasts.otherMonsters -ne 0) { $fail += 'the land is not quiet: creatures in it, or too few lairs waiting' }
    }
    Ask "/monsters?on=0" | Out-Null
    Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
    # On foot to every entrance, over the slopes and through the water.
    $r.walks = @()
    foreach ($e in $mouths) {
        $g = Ask "/goto?x=$($e.at[0])&y=$($e.at[1] + $(if ($story) { 5 } else { 3 }))&speed=0.08&seconds=150"
        $r.walks += [ordered]@{ to = $e.name; arrived = $g.arrived; replans = $g.replans }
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
    if (-not $story) {
        Ask '/enter?n=0&look=1' | Out-Null
        Ask "/shot?name=ow$Seed-entrance&frames=90" | Out-Null
    }
    }   # land
    # ------------------------------------------------------------------------------------------------------ event
    if ((Want 'event') -and -not $story) {
        # No story in this land: asked for the event, for a place laid to rest and for the ending, nothing changes.
        $was = @((Ask '/overworld'), (Ask '/openings'))
        $no = Ask '/story?event=2&rest=0&end=1'
        Start-Sleep 2
        $now = @((Ask '/overworld'), (Ask '/openings'))
        $r.event = [ordered]@{ story = $no.story; act = $no.act; record = $no.record; sky = $no.sky.picture; entrances = @($now[0].entrances).Count }
        if ($no.act -ne 0 -or $no.record -or $no.sky.picture -ne 'sky.png' -or @($now[1].near).Count -or @($now[0].entrances).Count -ne 4 -or (Ask '/board').open -or @($now[0].beasts.lairs).Count -ne @($was[0].beasts.lairs).Count -or $now[0].beasts.otherMonsters -ne 0) { $fail += 'a land without the story was changed by its event' }
    }
    if ((Want 'event') -and $story) {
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
    # The day: begun as the elder's last job is handed in (by hand, where he still has jobs of the quiet's to give).
    function By-The-Elder { Ask "/place?floor=A&x=$($town[0] + 0.5)&y=$($town[1] + 5.5)&bearing=270&pitch=8" | Out-Null }
    By-The-Elder
    Ask "/shot?name=ow$Seed-ev-sky-before&frames=60" | Out-Null
    $t = Ask '/talk'
    $ev.saidAtFirst = $t.said
    $s1 = Ask '/story'
    $ev.begunByTheElder = $s1.step -eq 1
    if (-not $ev.begunByTheElder) { $s1 = Ask '/story?event=1' }
    if ($s1.step -ne 1 -or $s1.act -ne 2) { $fail += 'the ground did not begin to shake' }
    Start-Sleep 2
    Ask '/questsave' | Out-Null
    $savedAt = Ask '/story'
    # Watched to its end in this game, read and pictured as it goes.
    $rows = @()
    for ($i = 0; $i -lt 60; $i++) {
        $s1 = Ask '/story'
        $rows += [pscustomobject]@{ step = $s1.step; clock = $s1.clock; dim = $s1.sky.dim; picture = $s1.sky.picture; fogEnd = $s1.sky.drawnFogEnd; fog = $s1.sky.drawnFog -join ' '; shake = $s1.shake; looters = @($s1.looters).Count }
        Ask "/shot?name=ow$Seed-ev-sky-$('{0:d2}' -f $i)&frames=2" | Out-Null
        if ($s1.step -ge 4) { break }
        Start-Sleep -Milliseconds 500
    }
    $ev.savedAt = [ordered]@{ step = $savedAt.step; clock = $savedAt.clock }
    $ev.watched = @($rows | ForEach-Object { "step $($_.step) at $($_.clock) s: $($_.picture), dim $($_.dim), fog to $($_.fogEnd) ($($_.fog)), shake $($_.shake), $($_.looters) looters" })
    $jump = 0
    for ($i = 1; $i -lt $rows.Count; $i++) { $dt = $rows[$i].clock - $rows[$i - 1].clock; if ($dt -gt 0.1) { $jump = [Math]::Max($jump, [Math]::Abs($rows[$i].fogEnd - $rows[$i - 1].fogEnd) / $dt) } }
    $ev.fogFastest = [Math]::Round($jump, 1)
    $shaken = ($rows | Measure-Object shake -Maximum).Maximum
    if ($rows[-1].step -ne 4 -or @($rows | Where-Object { $_.step -eq 1 -and $_.picture -ne 'sky2.png' }).Count -or @($rows | Where-Object { $_.step -ge 2 -and $_.picture -ne 'sky.png' }).Count) { $fail += 'the sky did not turn with the ground''s splitting' }
    if (($rows | Measure-Object fogEnd -Minimum).Minimum -gt 30 -or $jump -gt 16 -or $shaken -lt 1.5) { $fail += "the fog did not close in smoothly (fastest $jump a second), or the ground did not shake (most $shaken)" }
    Start-Sleep 1
    By-The-Elder
    Ask "/shot?name=ow$Seed-ev-sky-after&frames=60" | Out-Null
    # The same from the save made as the ground shook: it goes on from there, once.
    Restart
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
    if ($t.held -or $t.said -notmatch 'see them off') { $fail += 'the elder gave a task with looters about' }
    $one = (Ask '/story').looters[0]
    $ty = if ($one.at[1] -gt $town[1]) { $one.at[1] - 3 } else { $one.at[1] + 3 }
    Ask "/place?floor=A&x=$($one.at[0])&y=$ty&bearing=$(if ($ty -gt $one.at[1]) { 270 } else { 90 })&pitch=-4" | Out-Null
    Start-Sleep 1
    Ask "/shot?name=ow$Seed-ev-looters&frames=5" | Out-Null
    $s4 = Ask '/story'
    $ev.looters = [ordered]@{ enemiesBefore = $far; enemiesNear = @($s4.looters | Where-Object { $_.enemy }).Count }
    if ($ev.looters.enemiesNear -ne 3) { $fail += "the looters did not turn on a player near them ($($ev.looters.enemiesNear) of 3)" }
    $kl = Ask '/story?looters=kill'
    $ev.looters.killed = $kl.did
    if (@($kl.looters).Count) { $fail += "looters left alive: $(@($kl.looters).Count)" }
    Start-Sleep 1
    Clear-Screens
    # The elder tells of it and gives the first of his chain; the board is open.
    $t = Ask '/talk'
    $s5 = Ask '/story'
    $b5 = Ask '/board'
    # The beasts of the lairs near the town leave the player be until the elder has told of the day, and no longer.
    $heldAfter = @((Ask '/overworld').beasts.lairs | Where-Object { $_.held -gt 0 }).Count
    $ev.heldBack = [ordered]@{ lairs = @($heldNow | ForEach-Object { "$($_.kind) at $($_.at -join ','): $($_.held) of $($_.alive)" }); afterTheTelling = $heldAfter }
    if (@($heldNow | Where-Object { $_.held -ne $_.alive }).Count -or $heldAfter) { $fail += "the beasts near the town were not held back and let go ($($heldNow.Count) lairs, $heldAfter after)" }
    $ev.told = [ordered]@{ said = $t.said; held = $t.held; act = $s5.act; page = $s5.page; boardOpen = $b5.open; papers = $b5.papersShown }
    if ($s5.act -ne 3 -or $t.held.type -ne 'clear' -or $t.said -notmatch 'ground split' -or $t.said -notmatch 'castle' -or $t.said -notmatch 'board' -or -not $b5.open -or $b5.papersShown -ne 3) { $fail += 'the elder did not tell of the day and give his first task, or the board was not open' }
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
    if (@($w.beasts.waiting).Count -or -not $w.beasts.woken -or @($w.beasts.lairs).Count -lt @($quiet.waiting).Count) { $fail += "the lairs did not all fill ($(@($w.beasts.lairs).Count) of $(@($quiet.waiting).Count))" }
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
            Ask '/walk?dx=0&dy=-1&speed=0.05&seconds=5' | Out-Null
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
    for ($n = 0; $n -lt 4; $n++) { $s7 = Ask "/story?rest=$n"; $ev.byHand += "$($s7.did), act $($s7.act), $($s7.record)" }
    if ($s7.stage -ne 4 -or $s7.act -ne 4 -or @($s7.restedPlaces).Count -ne 4 -or (Ask '/story?rest=0').stage -ne 4) { $fail += 'four places laid to rest did not make stage 4 and act 4' }
    Ask '/questlog?open=1&tab=story' | Out-Null
    Ask "/shot?name=ow$Seed-ev-log&frames=60" | Out-Null
    Ask '/questlog?shut=1&tab=current' | Out-Null
    Ask '/story?end=1' | Out-Null
    Start-Sleep 9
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
    # A land with the story and its day not run through above: hurried, and its looters killed, for the parts that follow.
    elseif ($story -and @($want | Where-Object { $_ -ne 'land' }).Count) {
        Ask '/story?event=2' | Out-Null
        Start-Sleep 1
        $r.hurried = (Ask '/story?looters=kill').did
        Clear-Screens
    }
    $w = Ask '/overworld'
    $keys = @($w.entrances | ForEach-Object { $_.key })
    # ------------------------------------------------------------------------------------------------------ chain
    if (Want 'chain') {
    # The elder's chain (OverworldQuests): small tasks first, then the fetches; every entrance a small task and a fetch.
    $goldBefore = (Ask '/overworld').gold
    # The board is shut until the elder sends the player to it, after his lairs (OverworldBoard.opens).
    $b0 = Ask '/board'
    $r.boardBeforeElder = [ordered]@{ open = $b0.open; papers = $b0.papersShown }
    if (-not $story -and ($b0.open -or $b0.papersShown -ne 0)) { $fail += 'the board was open before the elder sent the player to it' }
    if ($story -and (-not $b0.open -or $b0.papersShown -ne 3)) { $fail += 'the board was not open after the ground split' }
    # The rewards scale with the player (OverworldRewards): a made-up run through levels 1 to 12 taking every reward.
    $rw = Ask '/rewards?level=1&sweep=1'
    $r.rewardSweep = [ordered]@{ given = $rw.sweep.given; none = $rw.sweep.none; broken = $rw.sweep.broken; steps = @($rw.sweep.steps | ForEach-Object { "L$($_.level) $($_.slot) $($_.had) to $($_.got): $($_.what)" }) }
    if ($rw.sweep.broken -ne 0 -or $rw.sweep.given -lt 60) { $fail += "the rewards did not scale: $($rw.sweep.broken) of $($rw.sweep.given) broke the rule" }
    $first = Ask '/talk'
    $r.firstWord = $first.said
    $chain = @((Ask '/quests').quests)
    $r.chainAsBegun = $chain | Select-Object type, key, ring, need, reward
    $clears = @($chain | Where-Object { $_.type -eq 'clear' }).Count
    if ($chain.Count -ne 8 + $clears -or $clears -ne 3) { $fail += "the chain has $($chain.Count) quests, $clears of them lairs, not 3 and 8" }
    # The elder's first lairs are never of fliers, which a dagger can't fight, and their creatures are at level 1.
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
    $clearsDone = 0
    $r.elderItems = @()
    for ($step = 0; $step -lt $chain.Count; $step++) {
        $held = (Ask '/quests').held
        if (-not $held) { $fail += "step ${step}: the elder gave no task"; break }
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
            $clearsDone++
            $bo = Ask '/board'
            $row.boardOpen = $bo.open
            if (-not $story -and $clearsDone -lt $clears -and $bo.open) { $fail += "the board opened after $clearsDone of the elder's lairs" }
            if (-not $story -and $clearsDone -eq $clears -and (-not $bo.open -or $bo.papersShown -ne 3 -or $t.said -notlike '*board*')) { $fail += 'the elder did not send the player to the board after his lairs' }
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
        $row.item = $quest.item
        $row.given = $t.given
        $r.elderItems += "$($held.type) $($held.key): $($quest.item)"
        if ($quest.item -and @($t.given).Count -lt 1) { $fail += "step ${step}: the $($held.type) promised $($quest.item) and gave nothing" }
        $paidAll += $t.paid
        $after = @((Ask '/quests').quests) | Where-Object { $_.type -eq $held.type -and $_.key -eq $held.key }
        if ($t.paid -ne $quest.reward -or $after.state -ne 2) { $fail += "step ${step}: the $($held.type) in $($held.key) paid $($t.paid), not $($quest.reward)" }
        $r.chain += $row
    }
    $q = Ask '/quests'
    $r.quests = $q.quests | Select-Object type, key, state, need, reward, what; $r.gold = $q.gold; $r.paid = $paidAll
    $sum = ($q.quests | Measure-Object reward -Sum).Sum
    if ($q.gold -ne $goldBefore + $sum -or @($q.quests | Where-Object { $_.state -ne 2 }).Count -or $q.held) { $fail += "the chain was not all done and paid for ($($q.gold) gold, wanted $($goldBefore + $sum))" }
    $r.lastWord = (Ask '/talk').said
    if ($story) {
        # Each place by the town laid to rest as the second of its quests was paid, and the castle's gate open at the fourth.
        $se = Ask '/story'
        $rest = @($r.chain | Where-Object { "$($_.said)" -match 'laid to rest' } | ForEach-Object { "step $($_.step): $($_.said -replace '^.*?"([^"]* is laid to rest\.[^"]*)".*$', '$1')" })
        $r.laidToRest = [ordered]@{ said = $rest; act = $se.act; stage = $se.stage; places = $se.restedPlaces; record = $se.record }
        if ($rest.Count -ne 4 -or $se.stage -ne 4 -or $se.act -ne 4 -or @($se.restedPlaces).Count -ne 4 -or $rest[3] -notmatch 'gate is open' -or "$($r.lastWord)" -notmatch 'gate stands open') { $fail += "the four places were not laid to rest as their quests were paid ($($rest.Count) told, stage $($se.stage), act $($se.act))" }
    }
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
    # ------------------------------------------------------------------------------------------------------ board
    if (Want 'board') {
    # The town's notice board (OverworldBoard). The beasts stay in the level while it is used: a lair held out by
    # /monsters?on=0 looks empty, and a notice put up for it then fills it again.
    Ask '/monsters?on=1' | Out-Null
    # Without the chain run, the board is shut still: opened by hand, as the elder opens it after his lairs.
    if (-not (Want 'chain')) { $r.boardOpenedByHand = (Ask '/board?open=1').open }
    Clear-Screens
    $b = Ask '/board'
    $r.boardAtStart = [ordered]@{ notices = @($b.notices | Select-Object type, key, need, reward, brief); grounds = $b.grounds; hermit = $b.hermit; papers = $b.papersShown }
    if (@($b.notices | Where-Object { $_ }).Count -ne 3 -or $b.papersShown -ne 3 -or -not $b.hermit -or @($b.grounds).Count -lt 3) { $fail += 'the board has not three notices up, the hermit and the grounds' }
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
    if ((Ask '/questtrack').visible) { $fail += 'tasks on screen with none in hand' }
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
    # Its pages (the story's only in a land with it), each pictured; the window turned to each by the page's name.
    Ask '/questlog?open=1&tab=current' | Out-Null
    foreach ($page in @('current', 'done', 'deeds') + @(if ($story) { 'story' })) {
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
    $r.storyAfterLoad = [ordered]@{ inside = $storyIn | Select-Object outdoors, act, player; outdoors = $storyOut | Select-Object outdoors, story, act, record, player, madeWith }
    if ($storyIn.act -ne $storyBefore.act -or $storyOut.act -ne $storyBefore.act -or $storyOut.record -ne $storyBefore.record -or $storyOut.madeWith -ne $storyBefore.madeWith -or $storyOut.player -ne $storyBefore.player) { $fail += "the story's record was not as it was over the save: $($r.storyAfterLoad | ConvertTo-Json -Compress -Depth 4)" }
    $ql = Ask '/quests'
    $r.questsAfterLoad = $ql.quests
    if ((@($ql.quests | ForEach-Object { "$($_.type) $($_.key) $($_.state)" }) -join '; ') -ne $questsBefore) { $fail += 'the elder forgot the quests over the save' }
    if ((Want 'chain') -and (@($ql.quests | Where-Object { $_.state -ne 2 }).Count -or $ql.quests.Count -ne $chain.Count)) { $fail += 'the elder forgot the quests over the save' }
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
$r.screensCleared = $script:screensCleared
$r.exceptions = $script:exceptions + @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count
if ($r.exceptions -gt 0) { $fail += 'exceptions in test\game.log' }
$r.failed = $fail
$file = Join-Path $root "test\shots\overworld-$Seed$(if ($whole) { '' } else { '-' + ($want -join '-') }).json"
$r | ConvertTo-Json -Depth 6 | Set-Content $file
Write-Host "Figures in $file"
if ($fail.Count) { Write-Host "FAILED: $($fail -join '; ')"; exit 1 } else { Write-Host 'Passed (now look at the pictures).' }
