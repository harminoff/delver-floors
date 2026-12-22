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
#   chores    the story's first jobs (OverworldWood), a land with the story only: apples picked up, trees felled by blows of
#             the blade in hand and their logs picked up, a parcel lost, given again and taken by the hermit on foot, the
#             pond's slimes, a walk to the hill; each paid, two of them saved and started again half done
#   chain     the elder's chain from its first word to its last (its first lairs walkers at level 1), and the rewards' sweep
#   board     the notice board, its window, every kind of notice, and the quest log
#   save      into the maze, saved there, the game started again and left from the loaded save
#   openings  the sealed entrances let go, the first gone into, and all of it over a save outdoors
#   castle    the story's castle, in games of its own from a new save: the hill walked to, the castle risen (saved
#             part-way up), its wards broken one by one, each stage asked for twice, saved, loaded and pictured with
#             everything drawn beside it; in by its gate, a fall and a waking by its fire, and out
#
# (The chain comes after the first jobs: run without the part "chores", it does them in short first.)
# A part run without those before it makes its own start where it has to, and leaves out what rests on them: the board
# is opened by hand (the elder opens it after his lairs); a save without the chain finds the maze new, its thing lying;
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
$known = 'land', 'chores', 'chain', 'board', 'save', 'openings', 'castle'
# (Run with powershell -File, a list arrives as one string: split here.)
$want = @($Parts -split ',' | ForEach-Object { $_.Trim().ToLower() } | Where-Object { $_ })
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

# The sealed entrances let go (OverworldOpenings): run in the game the save was loaded in, or the first if no save is made.
$Openings = {
    # The ground splits (OverworldOpenings): let go, one sealed entrance opens for 10 quests done and one for every 5
    # more, its rocks gone and the game's warp in; the elder has a task there, and a place whose quests are done falls in
    # and leads somewhere new; the elder tells of it; it can be gone into; it stays open over a save.
    $op1 = Ask '/openings'
    $wanted = @(0..3 | Where-Object { 10 + 5 * $_ -le $op1.done }).Count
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
# "chores"; in short (stood at each place, a tree felled by one blow, nothing saved between) where the chain needs them done.
$storied = $Settings -notmatch '(^|;)\s*story=0'
$script:choresDone = $false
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
    $out.apples = Chore-Paid $jobs[0] @('Bread') $row
    if ((Ask '/chores').applesCarried -ne $row.carried - $jobs[0].need) { $script:choreFail += 'the apples were not handed over' }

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
    $out.logs = Chore-Paid $jobs[1] @('sword') $row
    if ((Ask '/chores').logsCarried -ne 0) { $script:choreFail += 'the logs were not handed over' }

    # 3. The parcel: in the pack as it is asked for, once; lost, given again; taken by the hermit; paid by the elder.
    $what = $jobs[2].what
    $row = [ordered]@{ parcel = @(Pack | Where-Object { $_ -eq $what }).Count }
    Ask '/talk' | Out-Null
    $row.afterAsking = @(Pack | Where-Object { $_ -eq $what }).Count
    if ($full) {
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
    $out.parcel = Chore-Paid $jobs[2] @('[Pp]otion') $row

    # 4. The pond's slimes, a lair of their own, at level 1.
    Ask '/chores?stand=pond' | Out-Null
    $row = [ordered]@{ levels = @(((Ask '/overworld').beasts.lairs | Where-Object { $_.id -eq $jobs[3].key }).levels) }
    if ($full) { Ask "/shot?name=ow$Seed-chore-pond&frames=60" | Out-Null }
    Start-Sleep 1
    $k = Ask '/questkill?n=3'
    $row.killed = $k.names; $row.count = $k.count; $row.news = (Ask '/quests').watch.lastNews
    if ($k.count -ne $jobs[3].need -or $k.killed -ne 3 -or $row.levels[1] -ne 1) { $script:choreFail += "$($k.count) of the pond's slimes killed, of levels $($row.levels -join ' to ')" }
    $out.pond = Chore-Paid $jobs[3] @('Shortbow', 'Arrows') $row

    # 5. The hill: nothing counted in the town; walked up to, seen; the last job paid, the story told once.
    Ask '/monsters?on=0' | Out-Null
    $row = [ordered]@{ before = (Ask '/quests').held.count }
    $hill = (Ask '/chores').hill
    if ($full) {
        $row.toldBefore = (Ask '/chores').choresDone
        # On foot from where a new game starts; the walk ends within reach of the place, whatever stands at its middle.
        Ask "/place?floor=A&x=$($w.town[0] + 0.5)&y=$($w.town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
        $g = Ask "/goto?x=$([Math]::Floor($hill[0]))&y=$([Math]::Floor($hill[1]) + 3)&speed=0.08&seconds=115"
        Start-Sleep 1
        $row.walked = (Ask '/quests').held.count -eq 1
        $row.walk = $g | Select-Object arrived, player, error
        if (-not $row.walked) { $script:choreFail += "the hill could not be walked to: $($g.error) $($g.player)" }
    }
    if (-not $row.walked) { Ask '/chores?stand=hill&off=4' | Out-Null }
    Start-Sleep 1
    $row.count = (Ask '/quests').held.count; $row.news = (Ask '/quests').watch.lastNews
    if ($full) { Ask "/place?floor=A&x=$($hill[0])&y=$($hill[1] + 7)&bearing=270&pitch=0" | Out-Null; Ask "/shot?name=ow$Seed-chore-hill&frames=60" | Out-Null }
    if ($row.before -ne 0 -or $row.count -ne 1) { $script:choreFail += "the hill was counted $($row.before) in the town, $($row.count) on it" }
    # The beasts back before he asks for the first lair, or he finds it empty and pays for it at once.
    Ask '/monsters?on=1' | Out-Null; Start-Sleep 1
    $out.hill = Chore-Paid $jobs[4] @() $row
    $c = Ask '/chores'
    $out.told = $c.choresDone
    if ($c.choresDone -ne 1 -or $c.left -ne 0 -or $row.toldBefore) { $script:choreFail += "the story was told $($c.choresDone) times, with $($c.left) of the first jobs left" }
    if ($out.hill.next -ne 'clear' -or (Ask '/board').open) { $script:choreFail += "after the first jobs came a $($out.hill.next), the board open: $((Ask '/board').open)" }
    $script:choresDone = $true
    $out
}

Start-Game
try {
    do { Start-Sleep 2; $l = Ask '/layout' } while ($l.fade -gt 0)
    $w = Ask '/overworld'
    $keys = @($w.entrances | ForEach-Object { $_.key })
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
    $storyWanted = if ($Settings -match '(^|;)\s*story=0') { 0 } else { 1 }
    if ($st.madeWith -ne $storyWanted -or $st.story -ne $storyWanted -or $st.act -ne $storyWanted -or [bool]$st.record -ne [bool]$storyWanted -or ($storyWanted -and $st.record -ne 'story 1|1||0')) { $fail += "the story's record is not as a new land's should be: $($st | Select-Object story, act, record, player, madeWith | ConvertTo-Json -Compress)" }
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
    Ask "/monsters?on=0" | Out-Null
    Ask "/place?floor=A&x=$($w.town[0] + 0.5)&y=$($w.town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
    # On foot to every entrance, over the slopes and through the water.
    $r.walks = @()
    foreach ($e in $w.entrances) {
        $g = Ask "/goto?x=$($e.at[0])&y=$($e.at[1] + 3)&speed=0.08&seconds=150"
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
    Ask "/place?floor=A&x=$($s0.at[0] + 0.5)&y=$($s0.at[1] + 7)&bearing=270&pitch=0" | Out-Null
    $wk = Ask '/walk?dx=0&dy=-1&speed=0.05&seconds=4'
    $endY = [double]($wk.end -replace '^\(([^,]+), ([^,]+),.*$', '$2')
    $r.sealedWalk = [ordered]@{ end = $wk.end; mouth = $s0.at[1] + 3 }
    if ($endY -lt $s0.at[1] + 3.5) { $fail += "the player walked into a sealed entrance (to $($wk.end))" }
    Ask "/monsters?on=1" | Out-Null
    Ask '/enter?n=0&look=1' | Out-Null
    Ask "/shot?name=ow$Seed-entrance&frames=90" | Out-Null
    }   # land
    # ---------------------------------------------------------------------------------------------------- chores
    if (Want 'chores') {
        if ($storied) {
            $r.chores = Do-Chores $true
            $fail += $script:choreFail
            $r.choresLog = @((Ask '/questlog').done)
        } else {
            # A land without the story is left alone: no woodlot, no pond, none of the five jobs.
            $c = Ask '/chores'
            $r.chores = $c
            if (@($c.chores).Count -or $c.trees -or $c.slimes -or $c.pond) { $fail += "a land without the story has $(@($c.chores).Count) first jobs, $($c.trees) trees to fell, $($c.slimes) slimes at a pond" }
        }
    }
    # ------------------------------------------------------------------------------------------------------ chain
    if (Want 'chain') {
    if ($storied -and -not $script:choresDone) {
        $r.choresInShort = Do-Chores $false
        $fail += $script:choreFail
        $w = Ask '/overworld'
    }
    # The elder's chain (OverworldQuests): small tasks first, then the fetches; every entrance a small task and a fetch.
    $goldBefore = (Ask '/overworld').gold
    # The board is shut until the elder sends the player to it, after his lairs (OverworldBoard.opens).
    $b0 = Ask '/board'
    $r.boardBeforeElder = [ordered]@{ open = $b0.open; papers = $b0.papersShown }
    if ($b0.open -or $b0.papersShown -ne 0) { $fail += 'the board was open before the elder sent the player to it' }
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
            if ($clearsDone -lt $clears -and $bo.open) { $fail += "the board opened after $clearsDone of the elder's lairs" }
            if ($clearsDone -eq $clears -and (-not $bo.open -or $bo.papersShown -ne 3 -or $t.said -notlike '*board*')) { $fail += 'the elder did not send the player to the board after his lairs' }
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
    $sum = ($q.quests | Where-Object { $choreKeys -notcontains $_.key } | Measure-Object reward -Sum).Sum   # the first jobs were paid before
    if ($q.gold -ne $goldBefore + $sum -or @($q.quests | Where-Object { $_.state -ne 2 }).Count -or $q.held) { $fail += "the chain was not all done and paid for ($($q.gold) gold, wanted $($goldBefore + $sum))" }
    $r.lastWord = (Ask '/talk').said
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
        Ask "/place?floor=A&x=$($w.town[0] + 0.5)&y=$($w.town[1] + 6.5)&bearing=270&pitch=-4" | Out-Null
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
    # Its three pages, each pictured; the window turned to each by the page's name. (The last notice's kill can gain a
    # level, and the game's window for that keeps the log from opening.)
    Clear-Screens
    Ask '/questlog?open=1&tab=current' | Out-Null
    foreach ($page in 'current', 'done', 'deeds') {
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
    if ((Want 'chain') -and (@($ql.quests | Where-Object { $_.state -ne 2 }).Count -or $ql.quests.Count -ne $chain.Count + $choreKeys.Count)) { $fail += 'the elder forgot the quests over the save' }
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
# A view of the castle, dx and dy squares from its middle and h over its ground (0: standing on the ground).
$views = [ordered]@{ air = 16, 24, 9, 235, -12; front = 0, 21, 3, 270, 2; gate = 0, 'r+4.5', 0, 270, 0; court = 0, 3, 0, 90, 5; keep = 0, 2, 0, 270, 8; back = '-r-6', '-r-6', 8, 45, -10 }
function Stand-To($k, $v) {
    $at = @(foreach ($d in $v[0], $v[1]) { if ("$d" -match '^(-?)r([+-][\d.]+)$') { [double]"$($Matches[1])$($k.half)" + [double]$Matches[2] } else { [double]$d } })
    $h = if ($v[2]) { "&feet=$($k.ground + $v[2])&hold=1" } else { '' }
    Ask "/place?floor=A&x=$($k.at[0] + 0.5 + $at[0])&y=$($k.at[1] + 0.5 + $at[1])&bearing=$($v[3])&pitch=$($v[4])$h" | Out-Null
}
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
    $c.stages += "${when}: stage $($k.stage), stands $($k.stands), $($k.wardsAlight) wards alight with $($k.wardFires) fires, $($k.gateRocks) rocks in the gate, blocked $($k.gateBlocked), warp $($k.warp), $($k.torches) torches, $($k.otherRocks) fallen stones, walk to site $($k.walkToSite), court $($k.walkToCourt), door $($k.walkToDoor)"
    Note ($k.stage -eq $n -and $k.stands -and -not $k.rising) "${when}: not standing at stage $n ($($k.record))"
    if ($n -lt 0) { Note (-not $k.wardsAlight -and -not $k.gateBlocked -and -not $k.warp) "${when}: something of the castle is there before its day"; return }
    Note ($k.wardsAlight -eq 4 - $n -and $k.wardFires -eq 4 - $n) "${when}: $($k.wardsAlight) wards alight"
    $open = $n -eq 4
    Note ($k.gateBlocked -ne $open -and ($k.gateRocks -eq 0) -eq $open -and $k.warp -eq $open -and ($k.torches -eq 4) -eq $open) "${when}: the gate is not as it should be"
    Note ($k.walkToSite -gt 0 -and ($k.walkToCourt -gt 0) -eq $open -and ($k.walkToDoor -gt 0) -eq $open) "${when}: the ways in on foot are wrong ($($k.walkToSite), $($k.walkToCourt), $($k.walkToDoor))"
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
    if ($given -match '(^|;)\s*story=0') {
        $c.none = -not $k.castle
        Note (-not $k.castle) 'a land without the story has a castle'
    } else {
    $x = $k.at[0]; $y = $k.at[1]; $half = $k.half
    $c.site = $k | Select-Object at, half, kind, ground, walkAtSite, walkToSite, key, site, fire
    Note ($k.castle -and $k.site -and $k.fire) 'no hill, no place to stand or no fire'
    Check-Stage $k (-1) 'before'
    # On foot from the town to where the stones are looked at.
    Ask "/place?floor=A&x=$($w.town[0] + 0.5)&y=$($w.town[1] + 6.5)&bearing=270&pitch=0" | Out-Null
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
        Picture-Castle "stage$n"
        Ask '/save' | Out-Null
        Next-Game
        Check-Stage (Keep) $n "stage $n loaded"
        if ($n -in 1, 4) { Picture-Castle "loaded$n" @('air', 'court') }
    }
    # In by the gate and the keep's door, on foot from the fire.
    Ask "/rest?n=$mine&look=1" | Out-Null
    $g = Ask "/goto?x=$x&y=$($y - 1)&speed=0.05&seconds=60"
    $c.walkedToDoor = $g.arrived
    Note $g.arrived 'could not walk through the open gate to the keep''s door'
    Ask '/walk?dx=0&dy=-1&speed=0.05&seconds=1' | Out-Null
    $in = Wait-Level $false
    $lord = Ask '/boss'
    $c.inside = [ordered]@{ level = $in.level; kind = $in.kind; floors = $in.floors; key = $in.travelKey; monsters = $in.monsters; lord = @($lord.bosses | ForEach-Object { "$($_.name) of level $($_.level) on floor $($_.floor)" }); loadingMs = [int]((Select-String -Path $log -Pattern 'loading: (\d+) ms' | Select-Object -Last 1).Matches[0].Groups[1].Value) }
    Note ($in.kind -eq 'castle' -and $in.floors -eq 6 -and $in.travelKey -eq $k.key -and @($lord.bosses).Count -eq 1) "behind the gate: $($c.inside | ConvertTo-Json -Compress)"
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
    Note ([Math]::Abs($o.player[0] - $x - 0.5) -lt 0.6 -and $o.player[1] -gt $y - 1 -and $o.player[1] -lt $y + 3) "came out at $($o.player), not before the keep's door"
    Check-Stage (Keep) 4 'come back out'
    Ask "/shot?name=ow$Seed-castle-out&frames=90" | Out-Null
    }
} finally { & (Join-Path $PSScriptRoot 'stop-test.ps1') | Out-Null; $Settings = $given }
}   # castle
$r.screensCleared = $script:screensCleared
$r.exceptions = $script:exceptions + @(Select-String -Path $log -Pattern 'Exception|a frame failed').Count
if ($r.exceptions -gt 0) { $fail += 'exceptions in test\game.log' }
$r.failed = $fail
$file = Join-Path $root "test\shots\overworld-$Seed$(if ($whole) { '' } else { '-' + ($want -join '-') }).json"
$r | ConvertTo-Json -Depth 6 | Set-Content $file
Write-Host "Figures in $file"
if ($fail.Count) { Write-Host "FAILED: $($fail -join '; ')"; exit 1 } else { Write-Host 'Passed (now look at the pictures).' }
