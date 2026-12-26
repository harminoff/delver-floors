# What to run after a change, and the only thing to run: it reads what has changed since master (committed or not), picks
# the few checks that change can break, and runs them side by side, each in a copy of the game of its own (test\lanes), so
# they take as long as the longest and not as long as all of them. It says which it left out and why.
#
#   .\tools\check.ps1                    # build, then the checks for what has changed
#   .\tools\check.ps1 -Plan              # only say which those are, and how long they took last time
#   .\tools\check.ps1 -Only land,finish  # these checks and no others, whatever has changed
#   .\tools\check.ps1 -Seed 393300       # on another land or level: a fault found on one seed is looked at on that seed
#   .\tools\check.ps1 -Wide              # the slower checks further from the change too (a release; a change to what all rests on)
#   .\tools\check.ps1 -All               # every check there is: before a Workshop upload, when asked for
#   .\tools\check.ps1 -List              # every check, what it proves and what it takes
#
# A check that passed is not run again until a source file it covers changes, or its script (-Again runs it all the same).
# So: once when the change is done, again after a fix (only what failed or was touched runs), and not after a change to the
# docs, a commit or a merge that brought nothing near it. One seed is enough, unless the change is to what the seed makes.
#
# Each check is a script of its own here or a part of one; $checks says which, and $covers which files each covers.
# A new source file goes in $covers, a new part in $checks. Results: test\lanes\<n>\test\shots, the logs in test\check.
param(
    [switch]$Plan,
    [string]$Only = '',
    [string]$Seed = '',
    [switch]$Wide,
    [switch]$All,
    [switch]$List,
    [switch]$Again,
    [string]$Base = 'master',
    [int]$Lanes = 4
)
$ErrorActionPreference = 'Stop'
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$test = Join-Path $root 'test'
$dir = Join-Path $test 'check'
$src = 'mod/DelverFloors/src/delverfloors/'

# name = what it proves; the minutes it takes; the script and what it is given; for a script that is run against a game
# already started, what that game is started with (run-test.ps1). -Seed is put in where a check has one.
$checks = [ordered]@{
    # The Adventure
    'land'       = @{ says = 'the land, town, folk, doors, places, walks to the mouths'; min = 2; seed = 9; run = 'test-overworld.ps1', '-Parts', 'land' }
    'chores'     = @{ says = 'the elder''s first five jobs, each done with what the last paid'; min = 2; seed = 9; run = 'test-overworld.ps1', '-Parts', 'chores' }
    'event'      = @{ says = 'the quiet, the day the ground splits, the lairs, the mouths gone into'; min = 4; seed = 9; run = 'test-overworld.ps1', '-Parts', 'event' }
    'chain'      = @{ says = 'the elder''s eleven quests done and paid, the rewards'; min = 3; seed = 9; run = 'test-overworld.ps1', '-Parts', 'chain' }
    'ending'     = @{ says = 'the castle''s lord, the ending, the castle the town''s'; min = 1.5; seed = 9; run = 'test-overworld.ps1', '-Parts', 'ending' }
    'board'      = @{ says = 'every kind of notice taken and paid, the quest log'; min = 1; seed = 9; run = 'test-overworld.ps1', '-Parts', 'board' }
    'save'       = @{ says = 'saved inside a maze, started again, everything as it was'; min = 0.5; seed = 9; run = 'test-overworld.ps1', '-Parts', 'save' }
    'openings'   = @{ says = 'the sealed entrances opened, and kept over a save'; min = 0.5; seed = 9; run = 'test-overworld.ps1', '-Parts', 'openings' }
    'keep'       = @{ says = 'the castle outdoors: risen, its wards broken, its gate gone in by'; min = 4; seed = 9; run = 'test-overworld.ps1', '-Parts', 'castle' }
    'store'      = @{ says = 'the strongbox and the pack''s places'; min = 2; seed = 9; run = 'test-overworld.ps1', '-Parts', 'store' }
    'finish'     = @{ says = 'everything the quests ask for walked to and picked up'; min = 4; seed = 9; run = 'test-overworld.ps1', '-Parts', 'finish' }
    'death'      = @{ says = 'Lost and Found, Safe Return and One Life, a save while dying'; min = 2; seed = 9; run = 'test-death.ps1', '-Parts', 'own,dying,safe,one' }
    'death-deep' = @{ says = 'a death to the looters, in each kind of level of ours, and in the castle'; min = 3; seed = 9; run = 'test-death.ps1', '-Parts', 'floors,castle' }
    # The Custom Game's levels: start to orb to exit walked, the map, the chase, a save, the win
    'maze'       = @{ says = 'the Downward Maze: walked, its stairs, map, chase, save and win'; min = 3; seed = 1; run = 'test-styles.ps1', '-Level', 'maze', '-Floors', '4' }
    'layered'    = @{ says = 'the Layered Maze: walked, its map, chase, save and win'; min = 0.7; seed = 9; run = 'test-styles.ps1', '-Level', 'maze', '-Floors', '8', '-Settings', 'maze=6' }
    'castle'     = @{ says = 'The Castle: walked, its stairs, map, chase, save and win'; min = 4; seed = 9; run = 'test-styles.ps1', '-Level', 'castle', '-Floors', '4' }
    'pit'        = @{ says = 'the pit: walked, its map, chase, save and win'; min = 0.6; seed = 1; run = 'test-styles.ps1', '-Level', 'pit', '-Floors', '4' }
    'dungeon'    = @{ says = 'the stacked dungeon: its map, chase, save and win'; min = 0.6; seed = 1; run = 'test-styles.ps1', '-Level', 'dungeon', '-Floors', '3' }
    'pit-chase'  = @{ says = 'the pit''s orb, door and chase in full, chasers climbing'; min = 4; seed = 1; run = 'test-escape.ps1', '-Floors', '4' }
    'layered-in' = @{ says = 'the Layered Maze''s ramps, wells, doors, map and crossings'; min = 5; seed = 9; run = 'test-maze-layers.ps1', '-Parts', 'pictures,still,walks,falls,map,doors', '-Most', '4'; game = '-Level', 'maze', '-Settings', 'maze=6' }
    'layered-chase' = @{ says = 'chasers up and down the Layered Maze'; min = 5; seed = 9; run = 'test-maze-layers.ps1', '-Parts', 'chase', '-ChaseRamps', '3'; game = '-Level', 'maze', '-Settings', 'maze=6' }
    'dungeon-in' = @{ says = 'the stacked dungeon''s holes, seen and fallen through'; min = 2; seed = 1; run = 'test-dungeon.ps1', '-Floors', '3' }
    'pit-in'     = @{ says = 'the pit''s tiles, light, views and ways down'; min = 9; seed = 1; run = 'test-pit.ps1', '-Floors', '4', '-NoTour', '-NoSave' }
    # What every level of floors rests on
    'tower'      = @{ says = 'crossing and drawing: seen, still, walked and fallen, on 3 floors'; min = 3; run = 'test-floors.ps1', '-NoRates'; game = '-Level', 'tower' }
    'things'     = @{ says = 'monsters, items and sounds across floors, and a save'; min = 4; run = 'test-things.ps1', '-Parts', 'seen,still,fall,chase,sight,sound,save' }
    'thin'       = @{ says = 'monsters and items across thin layers'; min = 3; run = , 'test-layers-things.ps1' }
    'water'      = @{ says = 'water, lava and particles on other floors'; min = 3; run = 'test-water.ps1', '-NoRates' }
}

# Which checks a source file can break: the first pattern that fits is the one used (-like, the file's name alone). near:
# run after any change to it. wide: further off, run with -Wide (and said to be left out without it).
$covers = @(
    # The Adventure, a piece at a time
    @('OverworldSpar*, OverworldSweep*, QuickStart*', ''),   # the tests' own
    @('OverworldFolk*, OverworldCamp*, OverworldFooting*, OverworldTown*, OverworldTrail*', 'land', 'finish')
    @('OverworldDoors*', 'land, event', 'keep'),
    @('OverworldLand*, OverworldRegions*', 'land, finish', 'event, keep'),
    @('OverworldReach*, OverworldFinish*', 'finish', 'board'),
    @('OverworldWood*, OverworldKit*', 'chores', 'finish'),
    @('OverworldCreatures*', 'event', 'chain, board'),
    @('OverworldStory*, OverworldScene*', 'event', 'ending, death-deep'),
    @('OverworldCastle*', 'keep, ending', 'death-deep'),
    @('OverworldQuests*, OverworldQuestWatch*', 'chain', 'finish, ending'),
    @('OverworldRewards*', 'chain', 'board'),
    @('OverworldBoard*', 'board', 'finish'),
    @('OverworldLog*, OverworldTrack*', 'board', ''),
    @('PadWindow*', 'board, store', ''),
    @('OverworldOpenings*', 'openings', 'event'),
    @('OverworldStore*', 'store', 'death'),
    @('OverworldDeath*', 'death', 'death-deep'),
    @('Overworld.java', 'event, save', 'openings, death'),
    # One kind of level
    @('MazeLayers*', 'layered', 'layered-in, layered-chase'),
    @('MazeShape*, MazeSets*, MazePieces*', 'maze, layered', 'castle'),
    @('Maze.java, Crossover*', 'maze', ''),
    @('Castle*', 'castle', 'ending'),
    @('PitCaverns*', 'pit, layered', 'maze, dungeon'),
    @('Pit.java, PitTests*', 'pit', 'pit-in, pit-chase'),
    @('Dungeon.java, DungeonTests*', 'dungeon, dungeon-in', ''),
    # What several kinds share
    @('Escape*', 'pit-chase, layered', 'maze, castle, layered-chase'),
    @('Ways*, Goal*', 'maze, layered, castle', 'pit, dungeon, layered-chase'),
    @('FloorsMap*, FloorsWalked*', 'layered, pit', 'maze, layered-in'),
    @('ThingsSave*', 'things, save', 'maze'),
    @('ThingsEmitters*, ThingsTileSounds*, FloorsWater*, WaterTest*', 'water', ''),
    @('Things*', 'things', 'thin, water'),
    @('Layout*, Main.java', 'tower, layered, save', 'things, thin, pit, castle, dungeon-in'),
    @('FloorsHook*, FloorsProgram*, SightLines*', 'tower, layered', 'water, keep, castle, pit'),
    @('Finishing*, FloorsPaths*, Loading*', 'pit, dungeon', 'maze, layered, castle'),
    @('Settings*', 'maze, save', 'layered, castle, pit, dungeon'),
    @('Tower.java', 'tower', ''),
    @('Layers.java', 'thin', '')
)
# Files no script proves: what to do for them is said instead.
$byHand = [ordered]@{
    'FloorsMenu*, PauseMenu*'  = 'the menus: tools\play.ps1 -In menu -Port 47860, and /menu (CLAUDE.md, Lessons)'
    'Pad.java'                 = 'a controller: /pad?press=A in each window, with DELVERFLOORS_WINDOW=1280x800'
    'Coop*'                    = 'co-op: tools\coop-pair.ps1, two games'
    'DevServer*, Test*, Weave*' = 'the tests'' own: whatever check uses what was changed'
}

function Names($text) { @("$text" -split '[,\s]+' | Where-Object { $_ }) }
function Fits($file, $patterns) { @(Names $patterns | Where-Object { $file -like $_ }).Count -gt 0 }
function Cover($file) { foreach ($c in $covers) { if (Fits $file $c[0]) { return , $c } } }

# How long each took last time here, over what is written above.
$timesFile = Join-Path $dir 'times.json'
$passedFile = Join-Path $dir 'passed.json'
function Read-Table($file) { $t = @{}; if (Test-Path $file) { $j = Get-Content -Raw $file | ConvertFrom-Json; foreach ($p in $j.PSObject.Properties) { $t[$p.Name] = $p.Value } }; $t }
New-Item -ItemType Directory -Force $dir | Out-Null
$times = Read-Table $timesFile
$passed = Read-Table $passedFile
function Minutes($name) { if ($times.ContainsKey($name)) { [double]$times[$name] } else { [double]$checks[$name].min } }
function Say-Time($m) { if ($m -lt 1) { "$([int]($m * 60)) s" } else { "$([Math]::Round($m, 1)) min" } }
# The time they take together, the longest first, each put in the lane that is free first.
function Together($names) {
    $ends = @(0.0) * $Lanes
    foreach ($m in @($names | ForEach-Object { Minutes $_ } | Sort-Object -Descending)) { $i = [array]::IndexOf($ends, ($ends | Measure-Object -Minimum).Minimum); $ends[$i] += $m }
    ($ends | Measure-Object -Maximum).Maximum
}
# What a check that passed was run on: the source files it covers, its script, its seed.
$sha = [Security.Cryptography.SHA1]::Create()
function Hash-Of($files, $and) {
    $all = foreach ($f in $files) { if (Test-Path $f) { [BitConverter]::ToString($sha.ComputeHash([IO.File]::ReadAllBytes($f))) } }
    [BitConverter]::ToString($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes(($all -join '') + $and))) -replace '-', ''
}
$sources = @(Get-ChildItem (Join-Path $root $src) -Filter *.java | Sort-Object Name)
function Seed-Of($name) { if (-not $checks[$name].ContainsKey('seed')) { '' } elseif ($Seed) { $Seed } else { "$($checks[$name].seed)" } }
function Print-Of($name) {
    $mine = @($sources | Where-Object { $c = Cover $_.Name; $c -and ((Names $c[1]) + (Names $c[2])) -contains $name } | ForEach-Object { $_.FullName })
    Hash-Of ($mine + (Join-Path $PSScriptRoot $checks[$name].run[0])) "$($checks[$name].run) $(Seed-Of $name)"
}

if ($List) {
    foreach ($n in $checks.Keys) { '{0,-14} {1,8}  {2}' -f $n, (Say-Time (Minutes $n)), $checks[$n].says }
    "all of them, $Lanes at a time: about $(Say-Time (Together @($checks.Keys)))"
    return
}

# ------------------------------------------------------------------------------------------------- what is to be run
$near = @(); $far = @(); $notes = @(); $scripts = @()
if ($Only) {
    $near = Names $Only
    foreach ($n in $near) { if (-not $checks.Contains($n)) { throw "no check '$n' (they are: $($checks.Keys -join ', '))" } }
} elseif ($All) { $near = @($checks.Keys) }
else {
    $from = git -C $root merge-base HEAD $Base
    if ($LASTEXITCODE -ne 0) { throw "no '$Base' to compare with: give -Base, or -Only" }
    $changed = @(@(git -C $root diff --name-only $from) + @(git -C $root ls-files --others --exclude-standard) | Where-Object { $_ } | Select-Object -Unique)
    if (-not $changed.Count) { Write-Host "Nothing has changed since $Base."; return }
    foreach ($f in $changed) {
        $name = Split-Path $f -Leaf
        if ($f -like 'tools/test-*.ps1') {   # a test changed (not one taken away): the checks it holds, by name, are the changer's to pick
            if (Test-Path (Join-Path $root $f)) { $scripts += "$name ($(@($checks.Keys | Where-Object { $checks[$_].run[0] -eq $name }) -join ', '))" }
            continue
        }
        if ($f -like 'mod/DelverFloors/*.png' -or $f -like 'mod/DelverFloors/meshes/*' -or $f -like 'mod/DelverFloors/data/*') { $near += 'land'; continue }
        if ($f -notlike "$src*.java") { continue }   # the docs, the tools, the setup: nothing to play through
        $hand = $byHand.Keys | Where-Object { Fits $name $_ } | Select-Object -First 1
        if ($hand) { $notes += "$name, by hand: $($byHand[$hand])"; continue }
        $c = Cover $name
        if (-not $c) { $notes += "$name is in no line of `$covers (tools\check.ps1): put it in one"; continue }
        $near += Names $c[1]; $far += Names $c[2]
    }
    $near = @($near | Select-Object -Unique); $far = @($far | Where-Object { $near -notcontains $_ } | Select-Object -Unique)
    if ($Wide) { $near += $far; $far = @() }
}
$prints = @{}; foreach ($n in $near) { $prints[$n] = Print-Of $n }
$done = @(if (-not $Again -and -not $Only) { $near | Where-Object { $passed[$_] -eq $prints[$_] } })
$todo = @($near | Where-Object { $done -notcontains $_ } | Sort-Object { - (Minutes $_) })
if ($done.Count) { Write-Host "Passed already on this code, not run again: $($done -join ', ')" }
if ($far.Count) { Write-Host "Left out, further from the change (-Wide runs them too): $($far -join ', ')" }
if ($scripts.Count) { Write-Host "Tests changed, run with -Only the check whose part it was: $($scripts -join '; ')" }
$notes | Select-Object -Unique | ForEach-Object { Write-Host "Note: $_" }
if (-not $todo.Count) { Write-Host 'Nothing to run.'; return }
Write-Host "To run: $(@($todo | ForEach-Object { "$_ ($(Say-Time (Minutes $_)))" }) -join ', '): about $(Say-Time (Together $todo)), $([Math]::Min($Lanes, $todo.Count)) at a time"
if ($Plan) { foreach ($n in $todo) { '  {0,-14} {1}' -f $n, $checks[$n].says }; return }

# ---------------------------------------------------------------------------------------------------------- the lanes
$started = Get-Date
if (-not (Test-Path (Join-Path $test 'game\delver.jar'))) { throw 'no test copy of the game: run tools\make-test-copy.ps1 first' }
& (Join-Path $PSScriptRoot 'build.ps1') -Install | Out-Null
$count = [Math]::Min($Lanes, $todo.Count)
$laneDir = Join-Path $test 'lanes'
# Ports of this folder's own, so another worktree's checks can run at the same time; never 47811, the user's own Delver HD's.
$first = 48000 + ([BitConverter]::ToUInt16($sha.ComputeHash([Text.Encoding]::UTF8.GetBytes($root.ToLower())), 0) % 200) * 10
$lane = @()
for ($i = 0; $i -lt $count; $i++) {
    $at = Join-Path $laneDir "$i"
    $game = Join-Path $at 'test\game'
    New-Item -ItemType Directory -Force (Join-Path $game 'save'), (Join-Path $at 'test\shots') | Out-Null
    if (Test-Path (Join-Path $at 'test\game.pid')) { & (Join-Path $at 'tools\stop-test.ps1') | Out-Null }   # left by a run that was cut off
    if (-not (Test-Path (Join-Path $game 'delver.jar'))) { foreach ($f in 'delver.jar', 'jre-x64-windows') { Copy-Item -Recurse (Join-Path $test "game\$f") $game } }
    # The tools and the mod anew, the last run's saves and pictures gone (this lane's own, never the ones in test\game).
    foreach ($f in 'tools', 'test\game\mods') { if (Test-Path (Join-Path $at $f)) { Remove-Item -Recurse -Force (Join-Path $at $f) } }
    Get-ChildItem (Join-Path $game 'save'), (Join-Path $at 'test\shots') | Remove-Item -Recurse -Force
    New-Item -ItemType Directory -Force (Join-Path $at 'tools'), (Join-Path $game 'mods') | Out-Null
    Copy-Item (Join-Path $PSScriptRoot '*.ps1') (Join-Path $at 'tools')
    Copy-Item -Recurse (Join-Path $test 'game\mods\DelverFloors') (Join-Path $game 'mods')
    [IO.File]::WriteAllText((Join-Path $game 'save\options.txt'), "{`n`"fullScreen`": false,`n`"musicVolume`": 0,`n`"sfxVolume`": 0,`n`"fpsLimit`": 0,`n`"vsyncEnabled`": false`n}`n")
    $lane += @{ n = $i; at = $at; port = $first + $i; job = $null }
}
function Quote($text) { "'" + ("$text" -replace "'", "''") + "'" }
function Start-Check($l, $name) {
    $c = $checks[$name]
    $seedOf = Seed-Of $name
    $given = { param($list) @(for ($i = 1; $i -lt $list.Count; $i++) { if ($list[$i] -like '-*') { $list[$i] } else { Quote $list[$i] } }) -join ' ' }
    $s = "`$ErrorActionPreference = 'Stop'; `$ProgressPreference = 'SilentlyContinue'; Set-Location $(Quote $l.at)`n"
    if ($c.ContainsKey('game')) {
        # Run against a game already started: begun here, waited for until it answers, and stopped at the end.
        $s += "& .\tools\run-test.ps1 $(& $given (@('') + $c.game)) -Port $($l.port)$(if ($seedOf) { " -Seed $(Quote $seedOf)" })`n"
        $s += "for (`$i = 0; `$i -lt 180; `$i++) { Start-Sleep 1; if (Select-String -Path .\test\game.log -Pattern 'the tower is up' -Quiet) { break } }`n"
        $s += "try { & .\tools\$($c.run[0]) $(& $given $c.run) -Port $($l.port) } finally { .\tools\stop-test.ps1 }`n"
    } else { $s += "& .\tools\$($c.run[0]) $(& $given $c.run) -Port $($l.port)$(if ($seedOf) { " -Seed $(Quote $seedOf)" })`n" }
    $s += "exit `$LASTEXITCODE"
    $out = Join-Path $dir "$name.txt"
    $l.name = $name; $l.out = $out; $l.began = Get-Date
    $l.job = Start-Process powershell -PassThru -WindowStyle Hidden -RedirectStandardOutput $out -RedirectStandardError "$out.err" `
        -ArgumentList '-NoProfile', '-ExecutionPolicy', 'Bypass', '-EncodedCommand', ([Convert]::ToBase64String([Text.Encoding]::Unicode.GetBytes($s)))
    $null = $l.job.Handle   # or its exit code can't be read
}
function Save-Table($table, $file) { $o = [ordered]@{}; foreach ($k in @($table.Keys | Sort-Object)) { $o[$k] = $table[$k] }; $o | ConvertTo-Json | Set-Content $file }
$queue = [Collections.Generic.Queue[string]]::new([string[]]$todo)
$failed = @()
try {
    while ($queue.Count -or @($lane | Where-Object { $_.job }).Count) {
        foreach ($l in $lane) {
            if ($l.job -and $l.job.HasExited) {
                $took = ((Get-Date) - $l.began).TotalMinutes
                $text = @(Get-Content $l.out -ErrorAction SilentlyContinue)
                $errs = @(Get-Content "$($l.out).err" -ErrorAction SilentlyContinue)
                $bad = @($text | Where-Object { $_ -cmatch '\bFAIL(ED)?\b' -or $_ -match '\b[1-9]\d* lines with an exception' })
                # Over in a fifth of its time, it can't have done what it is for: a part it was given that it doesn't know, once.
                if ($l.job.ExitCode -eq 0 -and -not $bad.Count -and $took -lt $checks[$l.name].min / 5) { $bad = @("over in $(Say-Time $took), where it takes about $($checks[$l.name].min) min: it did nothing (or is much quicker now: put that in `$checks)") }
                $ok = $l.job.ExitCode -eq 0 -and -not $bad.Count
                Write-Host ("{0,-7}{1,-14} {2,8}  pictures in test\lanes\{3}\test\shots" -f $(if ($ok) { 'passed' } else { 'FAILED' }), $l.name, (Say-Time $took), $l.n)
                if ($ok) { $times[$l.name] = [Math]::Round($took, 2); $passed[$l.name] = $prints[$l.name] }
                else {
                    $failed += $l.name; $passed.Remove($l.name)
                    foreach ($line in @($bad | Select-Object -First 8)) { Write-Host "       $($line.Substring(0, [Math]::Min(600, $line.Length)))" }
                    if (-not $bad.Count) { @($text + ($errs | Where-Object { $_ -notmatch 'CLIXML|<Obj' })) | Select-Object -Last 6 | ForEach-Object { Write-Host "       $_" } }
                    Write-Host "       all of it: $($l.out)"
                }
                Save-Table $times $timesFile; Save-Table $passed $passedFile
                $l.job = $null
            }
            if (-not $l.job -and $queue.Count) { Start-Check $l $queue.Dequeue() }
        }
        Start-Sleep -Milliseconds 500
    }
} finally {
    foreach ($l in $lane) { if ($l.job -and -not $l.job.HasExited) { Stop-Process -Id $l.job.Id -Force }; if (Test-Path (Join-Path $l.at 'test\game.pid')) { & (Join-Path $l.at 'tools\stop-test.ps1') | Out-Null } }
}
Write-Host "$($todo.Count - $failed.Count) of $($todo.Count) passed in $(Say-Time ((Get-Date) - $started).TotalMinutes)$(if ($failed.Count) { ". After a fix, run it again: only what failed or was touched is run" })"
exit $(if ($failed.Count) { 1 } else { 0 })
