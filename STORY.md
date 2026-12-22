# The Adventure's story: a plan (2026-12-21)

A plan, all built but its last branch, the finale. It answers a first play of the Adventure: the elder's first quest was to kill bats, and the
only wand in the pack was a greater fire wand. What follows is what is wrong today, the story asked for, what the game
and the mod allow (read from the code, nothing run), and how to cut the work into branches.

## What is wrong today

- **The first three quests are fights.** The elder's chain opens with three lairs to clear (`OverworldQuests.begin`),
  the three nearest the town of different kinds. Nothing keeps bats, vampire bats or floating eyes out of them.
- **A bat outdoors is out of a dagger's reach.** A flier chooses its height anywhere between the floor and the ceiling
  (`Monster.tick`), and outdoors the ceiling is the sky, 14 above the lowest ground. A bat never chases
  (`chasetarget` false), is knocked away by every blow, and the dagger reaches 0.45.
- **The starting kit is the game's dice.** `player.dat` gives a dagger, leather armour, worn leather trousers, and one
  potion, one food and one wand chosen at random. The wand is one of eleven: a greater fire wand has 4 charges, a
  lesser missile wand 20. No bow. The first ranged thing the elder gives is by luck.
- **A player who has not seen the game's tutorial may start with nothing.** Then the game makes a bare player (no kit,
  level 2, 12 health; `Game.java` 398). Not tried in an Adventure; the kit must be seen to either way.
- **The story starts after it has happened** ("since the ground split..."), and **it has no end**: after the last
  keepsake the elder says so and the board goes on for ever.
- **Beasts are in the land from the first step**, eyes by the ruins among them (`OVERWORLD.md` says the same).

## The story

Four acts. `act` is kept in a record of its own (below), so every part of the mod can ask where the story is.

1. **A quiet town.** The player is a newcomer taking odd jobs. No beasts in the land, no cave mouths open, the board
   shut. Five small jobs from the elder teach the game: picking up, hitting, the roads, the traders, one easy fight.
2. **The day the ground split.** Handing in the last job starts it: the ground shakes, the sky turns, the four cave
   mouths burst open, a broken castle rises out of the hill the player was sent to look at, beasts come up into the
   land, and looters run into the square. The elder tells what must be done. The board opens.
3. **The uproar.** Today's chain, told as it happens: lairs to clear, a small task and a keepsake in each of the four
   places. A place whose two quests are both paid is *laid to rest*, and each one laid to rest breaks one of the
   castle's four wards: a tower's light goes out and a length of its wall falls. The fourth opens its gate.
4. **The castle.** The last and biggest place: a castle of ours behind the gate, its lord at the bottom. Slay him,
   come back to the elder, and the sky clears. The castle is the town's and the player's: lit, peopled, with a bed.
   The game does not end: the board and the far entrances go on for those who want more.

**Who the enemy is.** Only the game's own monsters, under the names the mod already gives them; no art of ours. The
*looters* are the game's thieves, mages and druids, who come for what the town has while it is in uproar: they raid
the square and carry the keepsakes down. *What came up* is the game's beasts outdoors (spiders, slimes, bats, worms,
floating eyes) and, in the deep places and the castle, its goblins and its dead (skeletons, skulls). The castle's
lord is the game's one boss, the lich: the dead are his, and the castle rose for him.

### The first jobs (act 1)

| # | Job | Kind | What it pays | What it teaches | Code today |
|---|-----|------|--------------|-----------------|------------|
| 1 | Pick 5 wild apples in the wood by the town | gather | gold, bread | the tasks on screen, the map, picking up | The board's gather has it all (`LYING`, `grounds`, `scatter`, counted in the pack). The elder cannot give one yet. |
| 2 | Fell trees and bring 4 logs to the smith | gather | gold, a sword | swinging a blade | New: trees that can be felled (below). |
| 3 | Carry a parcel to the hermit's camp | deliver | gold, two potions | the roads, how far things are, a cache on the way | The board's deliver; `hermit()` looks only at the board's notice. |
| 4 | Kill the three slimes at the pond | clear | gold, a shortbow and arrows | a fight on the ground; a bow before any flier | A clear, of a lair of its own by the town (lairs keep 24 squares from it today). |
| 5 | Go up to the old stones on the hill and look | visit | gold | where the castle will be | New kind: come within reach of a place. The smallest of the new kinds. |

After these the player has a sword, a bow, potions and some gold, and has met the smith, the fletcher and the hermit.
Every later quest that says "so many of something" is one of the kinds the mod has: kill, clear, gather, deliver, deep,
slay, rescue, fetch.

## What is possible

Read from the decompiled game and the mod. "Has it" means the code is there and proved by `test-overworld.ps1`;
"small" means a few lines in known places; "untried" means it should work by the code but nobody has run it.

| Wanted | How | State |
|--------|-----|-------|
| Trees that can be felled, giving logs | The game's `Breakable` is a public kind of model with hit points, wood sounds and splinters, and a list of things it leaves (`spawns`). The land's trees are plain models of the game's `tree.obj` and `pine.obj`. A tree made as a `Breakable` with 6 hit points and a log (a stack, as gathered things are) in `spawns` is felled in three or four blows of a dagger. The crates at the places of interest are made this way already. | Untried, low risk. A `Breakable` takes a turn every frame and a plain tree none, so only the trees of one woodlot by the town are made so (a dozen or two, standing apart so it reads as a place, on the way to the apples). Every other tree stays as it is. The game has no axe and no stump: any blade fells, and the game's `Log` prop can lie where the tree stood. |
| The elder giving a gather, a delivery, a visit | Each kind is a branch in about a dozen places (`OverworldQuests` ask, reason, progress, thanks, offer; `OverworldQuestWatch`; `OverworldBoard.hermit`, `briefGold`; `OverworldLog.progress`). | Small, spread out. |
| A kit that fits | After the new player is made (`Main.install`, a new Adventure only), swap the wand for a lesser missile wand and see that a dagger, armour, a health potion and bread are there. No game file is changed. | Small. |
| Fliers that can be reached | Outdoors, keep a flier's height near the ground (as `Things.keepLow` does in thin layers). The elder's first lairs never fliers; a lair of the nearest ring at level 1. | Small. |
| A land with no beasts until the event | `OverworldCreatures.place` chooses lairs and fills them at once; `OverworldBoard.refill` already fills a lair while the game runs. Choose at the start, fill at the event. | Small to middling. |
| Cave mouths shut until the event | Sealing and opening are there for the four far entrances (`seal`, `OverworldOpenings.open`: rocks out, warp in, pieces built again). The four near ones sealed the same way and opened together. | Small. |
| The ground shaking, a flash, sounds | `Player.shake` (call it each frame for a long one), `Game.flash`, `Audio.playSound`, the game's `Explosion` for dust. | Has it in the game. |
| The sky turning, and clearing at the end | Fog and view distance can be set each frame (`GlRenderer.fogColor`, `fogStart`, `fogEnd`): smooth and free. The sky's light on the ground is worked into the pieces of the map, so changing it means building them again once, as an opening does now. | Untried. Our own cut of the shader and Delver HD may each have a say; try both. |
| Looters in the square | `MonsterManager.GetMonster("DUNGEON", "THIEF")`, put in by `Level.SpawnEntity`, as the board's refill does. The townsfolk are not monsters and are not attacked. | Small. |
| A castle rising out of the ground | There is no castle seen from outside: build one of raised squares, as the ruins and houses are (`OverworldLand.raised`, `OverworldTown.side`), up to about 9 high. To raise it in play, change the squares' heights over a few seconds and mark their pieces to be built again, which is how the game's own lifts work (`TriggeredElevator.markWorldAsDirty`, `WorldChunk.needsRetessellation`). | Untried, the biggest risk. `SightLines` reads the map once a level and must read it again; so must the path finding and the map. If stepping it is too slow or shows seams, raise it in one step under a white flash. |
| A place for it | The town is the only thing that big (31 squares flattened). Crags keep out of the middle 44 squares, so a site 35 to 60 squares' walk from the town, on high ground, 21 to 25 squares across, should be found on most seeds. | Untried: sweep 50 seeds and count; a keep of 17 where none is found. |
| It breaks as places are laid to rest | A stage from 0 to 4 in a record. A place is laid to rest when its quests are paid, and that is always at the elder: the player is outdoors, in the town, when a stage changes. Lower a length of wall to rubble, put a tower's light out, shake, and say so. At 4, take the gate's rocks away and put the warp in, as an opening does. | Small once the castle stands. |
| A castle behind the gate | `Overworld.behind` takes a maze, a pit or a dungeon; `Main.install` already builds a castle. One line, and names. The lord is the game's own boss (`Goal.seeToBoss`), the task a slay, which the chain has. | Small, untried. Building it there has not been timed. |
| Demons | The game has none, and none are added: looters (thief, mage, druid), goblins, the dead, and one boss, the lich. The story is told with those. Which kinds a place holds is its theme (`DUNGEON`, `SEWER`, `UNDEAD`), which a level of floors takes from its settings (`Settings.theme`: one theme, or the game's own in order down the floors). | Has it; which theme the castle's floors get is the finale's to choose. |
| An ending | Our own card (`MessageOverlay`), the sky cleared, the castle changed, and the game goes on. The game's win screen is not called: it ends the game. | Small. |
| "It is ours" | The game's `Bed`, `Campfire` and braziers are props by name; people as the rescued townsfolk are put in the square (`OverworldBoard.home`). A place to rest is one of the death rules' fires, in the court. | Small. No chest that keeps things was found in the game. |

## The rules of death, and what they change here

The first draft of this plan did not know of them: what a death is (`OverworldDeath`, `Settings.death`, `OVERWORLD.md`'s
twelfth step) was written the same day, and is on `master` now. With
Lost and Found or Safe Return the land has fires to rest by (the town's, one by every way down, the hermit's, the
woodsmen's); a rest heals and saves, a death wakes the player by the last one, and with Lost and Found the pack lies
where they fell and the monsters of a place come back. One Life has no fires and is the game's own death. What follows
from it:

- **It went in first.** Every branch here changes files it changed (`Main`, `OverworldLand`, `Settings`,
  `OverworldLog`, `OverworldOpenings`, `DevServer`), so every thread starts from a `master` that has it.
- **`Settings.story` is made as `Settings.death` was**: a field of `Overworld` handed to the land as it is made, and a
  line written on the player beside the death rule's (`OverworldDeath.begin`, where the kit is seen to as well).
- **The first fight must not end a One Life game unfairly.** The pond's slimes are at level 1, and the looters of the
  event come after the sword, the bow and the potions, three of them at level 1, with the town's fire beside the square.
- **The elder's first words tell of the fire**, where the land has them: rest there, and it is where you wake.
- **Things asked for are kept through a death** only if `OverworldDeath.quest` knows their names (it reads the lists of
  keepsakes, parcels and gathered things). The log goes in the list of gathered things, or it is lost with the pack.
- **Laid to rest means its monsters stay dead.** With Lost and Found a place's monsters come back at each rest. A place
  laid to rest stops (its list of monsters is let go), which is what the words mean; the castle too, once its lord is
  slain. The board's kills there still put in the monsters they ask for.
- **The castle has fires**: one by its gate, as every way down has (the castle's gate is a new kind of way down, so the
  fires' builder must be told of it), and one in its court once it is ours, where the player can wake. This is the
  plan's "bed": nothing new to make. In a One Life land there is neither.
- **A pack lying where the castle will rise.** What was lost lies where the player fell, and the player is sent to that
  hill before the event. The rise, and each fall of wall, moves such a pack and any fire to open ground beside it.
- **No fire below.** A death at the bottom of a deep place is the whole way down again, and the castle is the deepest:
  its number of floors is chosen with that in mind (the finale's to try, with a person playing).
- **The proofs**: `test-death.ps1` joins `test-overworld.ps1`. The base runs its `own` part (the kit, the story's line on
  the player); the event runs `own` and `floors` (monsters coming back, and not in a place laid to rest); the castle
  runs a death and a waking by the gate's fire; the finale runs it whole in a story-1 land, a castle among the places.

## What keeps old games safe

**Decided by the user (2026-12-21): the mod is in beta, and an Adventure saved with an older build need not keep working.** The
handling below (`Settings.story` 0 and the like) is still in the code and is to be taken out by the finale's branch; nothing
new is written or tested for it.

An Adventure's land is saved by the game and never made again from its seed, and its quests are text in hidden
triggers. So:

- **`Settings.story`**: 0 for an Adventure saved before this (no such line in its settings), 1 for a new one. Only a
  land made with 1 has the woodlot, the pond's slimes, the castle's site, the near entrances sealed and the lairs empty.
- **A record of the story**, a hidden trigger `dfo-story` in the outdoor level: `story 1|act|rested|stage`. No record,
  no story: every new piece of code asks for it first and leaves an old Adventure as it was.
- The elder's chain, the board's record and the player's tasks keep their forms. New kinds of task only add.

## The branches

One first, alone; then three side by side; then one to finish. Each is one thread in T3 Code with a worktree of its
own ("Carrying it out in T3 Code", below).

### 0. `feat/adventure-base` (first, small)

Fixes what was met in play, and cuts the seams the others fill, so they change different files.

- The kit for a new Adventure; fliers kept low outdoors; the elder's first lairs never fliers; the nearest lairs at level 1.
- `Settings.story`, written with the land; `OverworldStory.java` with the record, `act()`, and empty hooks:
  `choresDone`, `event`, `rested(key)`, `ending`; a call each frame; `/story` (the state; `act=N` to set it in a test).
- Empty `OverworldWood.java` and `OverworldCastle.java`, each called from `OverworldLand.make()` at its place (the
  castle's site right after the town's, the wood before the plants), and `OverworldCastle.stage(n)`, doing nothing yet.
- `test-overworld.ps1` given `-Parts` (land, chain, board, save, openings), so a branch runs its own part.
- Proved: `test-overworld.ps1` on seeds 9 and 1 as before; a new game's pack read back; a bat's height outdoors.
- **Done** (2026-12-21; `OVERWORLD.md`, thirteenth step, has what was found and what is weak). What the next threads
  build on:
  - `OverworldLand.make()` calls `OverworldCastle.site(this, walk)` (the walking distances from the town, as the
    entrances are placed by), `OverworldWood.plant(this)` and `OverworldStory.build(this)`. Each begins by leaving a land
    without the story alone (`l.o.story < 1`); keep that line.
  - `OverworldStory.act(game)` is 0 with no story, outdoors by the record and inside a place by the line on the player.
    A changed record is written with `OverworldStory.write(game, record)`, which keeps the player's line in step.
    `OverworldCastle.stage(game, n)` is for `OverworldStory.rested` to call.
  - The kit is `OverworldKit` (a file of its own, not in `OverworldDeath.begin`). The elder's first lairs are
    the land's `creatures.first()`, each filled at level 1; `OverworldCreatures.flies(kind)` says which kinds fly.
  - `test-overworld.ps1 -Parts`: a new part is its name in `$known` and a block under `if (Want 'name')`; `-Settings
    'story=0'` makes a land without the story, to prove it is left alone.
  - A land made with `story=1` on this branch has the record and nothing else of the story. Each thread's land changes
    from here, so its tests start new games; don't load one saved on an earlier build.

### 1. `feat/adventure-chores` (act 1)

- `OverworldWood`: the woodlot and the trees that can be felled, the log, the frame rate with them.
- The pond's lair. The elder's gather, deliver and visit, through every place a kind is asked about.
- The chain of a story-1 land: the five jobs, then today's chain (`OverworldQuests.begin`), with what each pays.
- Owns: `OverworldWood`, `OverworldQuestWatch`, the kinds' words in `OverworldQuests` (`begin`, `ask`, `reason`,
  `progress`, `thanks`, `offer`), `OverworldBoard.hermit`, `OverworldLog.progress`. Test part: `chores`.
- **Agreed with the castle and event threads**, who could not see this branch (done so, all of it):
  - When the fifth job is paid, `OverworldStory.choresDone(game)` is called, once, and nothing else is done for the
    event. It is called from `OverworldQuests.told`, itself one line in `talk`, **after** the payment is made and the
    next quest (the first lair) is given: what the elder says next is the event thread's to change.
  - The fifth job's place is a hidden `Trigger` with the id `dfo-castle-site`, which the castle thread puts where the
    player should stand on the hill. With none in the level it is the nearest place of interest 30 squares' walk or more
    from the town. It is looked for once each time the land is come into, so it must be put in as the land is made, not
    later in play. Within 5 squares of it counts.
  - The pond's lair is filled from the start; every other lair the event thread leaves empty until the event. The pond's
    is told by its id, `pond` in place of the lair's number: `dfo-lair-pond-at-X-Y-PLACE`.
  - The log's name (`OverworldWood.LOG`) is in the list of gathered things (`OverworldBoard.LYING`), which
    `OverworldDeath.quest` reads, so it is not lost for good by a death.
  - In `OverworldCreatures` one condition was added (`apart`: no lair within 24 squares of the woodlot), and in the flow of
    `OverworldQuests.talk` one line.
- **Done** (2026-12-21; `OVERWORLD.md`, fourteenth step, has what was found and what is weak). What the other threads
  should know:
  - The elder's chain is 16 quests in a story-1 land: the five jobs (`OverworldWood.chore(q)` is true of them), then the
    eleven as before. In a story-0 land it is the eleven.
  - The three starter gifts and "the board opens after his lairs" still go by the first three lairs, the pond left out.
  - **The jobs count as quests done**; the far entrances' count begins at the event, so they open none sooner.
  - `test-overworld.ps1`: `event` and `chain` do the jobs first, in short, when `chores` was not run (`Do-Chores $false`), all but
    handing in the last (`Hand-In-Last`), which begins the event. The first lair is asked for once the looters are gone. `$chain` there is the eleven, `$choreKeys` the five. `Make-Room` keeps the pack from
    filling up (the test's player uses nothing). Put monsters back (`/monsters?on=1`) before the elder gives a clear: held
    out of the level, a lair counts as cleared at once.

### 2. `feat/adventure-castle` (the castle outdoors)

- `OverworldCastle`: the site and the sweep of seeds; the stones on the hill before the event; the castle risen; the
  rise itself (stepped, or at once); the four stages; the gate; its record; `/keep`.
- `Overworld.behind` taking a castle; a track to its gate; `SightLines`, the paths and the map read again after the
  ground changes.
- Owns: `OverworldCastle`, one call in `OverworldLand`, one line in `Overworld`, a way into `SightLines`. Test part:
  `castle` (pictures before and after each stage, a walk through the gate and back out, save and load at each stage).
- **Agreed with branches 1 and 3**, and kept by what was built:
  - `OverworldCastle.stage(game, n)` is the only way in from the story. 0: the event, the castle rises now. 1 to 3: that
    many wards are broken. 4: the last ward breaks and the gate opens. It is called outdoors, the player in the town. Asked
    twice for the same number nothing more happens, a later number does the earlier ones at once, and a game loaded at any
    stage (part-way up, too) has the castle that stage has. In a land with no castle it does nothing.
  - A hidden trigger `dfo-castle-site` stands on open ground before the stones, walked to from the town: where act 1's last
    job sends the player.
  - A fire burns by the gate where the land has fires (`dfo-fire-castle`: "the old stones", then "the castle gate"), and
    what the player lost on ground that is about to change is moved beside it (`OverworldDeath.moveLost`).
  - The rise makes only what is at the castle itself. The sky, the fog, the shaking, the sounds, the dust and the looters
    are branch 3's. The rise takes 5 seconds, so what is shown of it should last as long.
  - Behind the gate is a castle of 6 floors with its lich, as the Custom Game's: its floors, theme, monsters and lord are
    branch 4's to choose (`OverworldCastle.FLOORS` and the travel key made in `site`, `Overworld.behind`). Its orb is there,
    too, and does nothing outdoors.
- **Done** (2026-12-21; `OVERWORLD.md`, "The castle outdoors", has what was found and what is weak). It rises in steps:
  there was no need of the white flash. For branch 3: the far view of it from the town is over the roofs and only from
  some squares, so the elder should say where to look; `/keep?stage=N` asks for a stage as the story will.

### 3. `feat/adventure-event` (acts 2 and 3)

- The near entrances sealed until the event and opened together; the lairs filled then; the shaking, flash, sounds,
  sky and fog; the looters; the board opening at the event and not after the lairs.
- The elder's words by act; a Story page in the quest log; places laid to rest counted and handed to
  `OverworldCastle.stage`; the far entrances' count begun at the event.
- Owns: `OverworldStory`, `OverworldOpenings`, `OverworldCreatures`, the flow of `OverworldQuests.talk`, the log's new
  page. Test parts: `event`, and `chain` made over for the new order.
- **Agreed with the other two** (2026-12-21), as the three were built side by side:
  - The chores thread calls `OverworldStory.choresDone(game)` when the last of act 1's five jobs is paid, at the elder and
    in the town, and that is what begins the event. Tests can begin it with `/story?event=1`
    too (`event=2`: at once, with none of the shaking).
  - The castle is behind `OverworldCastle.stage(game, n)`: `stage(game, 0)` once, in the event, when it should rise, and
    `stage(game, n)` as the places laid to rest become n (1 to 4, the fourth opening its own gate). Called only
    outdoors. The elder's last task (the castle's lord) is the finale's: at 4 he says only that the gate is open.
  - The pond's lair is the chores thread's and filled from the start: any lair whose id begins `dfo-lair-pond` is left
    filled, out of the record of lairs that wait.
  - The looters must not end a One Life game unfairly: three, at level 1, no enemies until struck or come near to, and
    not before the elder has said to arm.
- **Done** (2026-12-21; `OVERWORLD.md`, sixteenth step), and joined with the first jobs and the castle. What the finale builds on:
  - `OverworldStory.ending(game)` clears the sky and marks the story ended (the record's last field, on the player too:
    `OverworldStory.ended`). Nothing calls it but `/story?end=1`: when, and what else comes of it, is the finale's.
  - The record is `story 1|act|rested|stage`, and from the event on `|step` (1 the ground shakes, 2 it has split, 3 the
    looters are about, 4 over), then `|ended`. The act goes to 2 at the event, to 3 when the elder has told what must be
    done, to 4 at the fourth place laid to rest.
  - The far entrances' count of quests begins at the event (`OverworldOpenings`' record, `from`): the chores before it do
    not count.
  - In a land with no hill for a castle (about one in 140) `stage` does nothing, and the elder and the Story page leave the castle
    out (`OverworldCastle.record(level)` null; on the player, `OverworldStory.NO_CASTLE`). What the story comes to there after the
    fourth place is the finale's to settle.

### 4. `feat/adventure-finale` (after 1 to 3 are merged)

- The castle as the last place: its floors, how strong, who is in it, its lord; the last task given when the gate opens.
- The ending and the castle made ours; the game goes on after it.
- A whole run by the test, start to ending, on two seeds; save and load in each act; a player's copy; with Delver HD.
- The docs (`OVERWORLD.md`, `CLAUDE.md`, `CHANGELOG.md`), and this file made the story's doc. Then the user plays it.

### Where branches will meet

- `OverworldQuests.java`: branch 1 has the kinds and `begin`, branch 3 the flow of `talk` and the speeches.
- `OverworldLand.make()`: one line each, put in by the base.
- `test-overworld.ps1` and `DevServer.java`: each adds its own part and its own requests; merge in the order 1, 2, 3.

## Carrying it out in T3 Code

Read from T3 Code's docs (t3.codes/docs: threads, `t3.json`, subagents, source control, permission modes, workflows).

- **A thread a branch, each begun with New worktree.** Threads that share a checkout share its branch, so five
  branches are five worktrees. A worktree holds only what git holds: no `test\game`, no compiled classes.
- **`t3.json`** (at the repository's root) makes the test copy when a worktree is made (`make-test-copy.ps1`, without
  `-Fresh`, so run in the wrong folder it wipes nothing; 189 MB a worktree), and holds the agent until it is done. It
  also gives Build, Play and Stop test game as actions, the last run when a thread settles. T3 Code skips the first
  for a worktree an agent makes below Full access, and its docs don't say which folder it runs in: **a thread's first
  step is to see that `test\game\delver.jar` is in its own worktree, and run the script itself if not.**
- **Threads run at Full access** (T3 Code's default for new threads). The work is building, starting the game and
  asking it things, over and over; any other mode stops for each command. A thread delegating to a subagent can give it
  no more than it has itself.
- **Threads run on Claude Opus 5.6 at high effort** (`claude-opus-5-6`; asked for by the user, 2026-12-21). Its own
  effort is medium unless set, so it is set when the thread is made. A thread begun on Fable 5.2 keeps what it has
  read when it is moved to this one. Nothing in `CLAUDE.md` was written round an older model, and none of it changed.
- **A port a thread.** T3 Code hands out none, and two games on one port answer each other's tests (CLAUDE.md, "Several
  tests at once"). 47830 is the tests' own in the main checkout, 47831 the user's play copy, 47811 and 47842 Delver HD's:

  | Thread | Branch | Port |
  |---|---|---|
  | base | `feat/adventure-base` | 47832 |
  | chores | `feat/adventure-chores` | 47833 |
  | castle | `feat/adventure-castle` | 47834 |
  | event | `feat/adventure-event` | 47835 |
  | finale | `feat/adventure-finale` | 47836 |

  Every run and test in a thread is given its port (`run-test.ps1 -Port`, each test script's `-Port`).
- **What a worktree starts from must be pushed.** This file and `t3.json` go on `master` and up before the first thread,
  and each later thread starts from `origin/master` after what it needs is merged: the three in the middle after the
  base's pull request, the finale after all three.
- **A pull request a thread.** Made from the thread, it is linked to it; the thread watches its own (T3 Code looks
  every two minutes and wakes the agent for a conflict or a comment) and is settled when it merges. Merge the middle
  three in the order chores, castle, event; the later two bring `master` in and run their part again before merging.
  Merging is asked of the user each time (CLAUDE.md, rule 6).
- **Three games at once strain the PC and spoil frame rates.** Figures that count (the woodlot's cost, the castle's
  rise) are measured with the other threads' games stopped.
- **Trying a branch by hand**: the Play action in that thread's worktree (its own saved games, not the main checkout's).
- **Not used**: T3 Code's workflows (a Labs feature, scripts that chain agents). Five steps with a person playing
  between them need no script. A thread may hand a narrow search to a subagent; the branch's work stays in the thread.

### What to tell each thread

"Read `STORY.md` and `CLAUDE.md`. You are the *N* thread: do the branch `feat/adventure-N` as the plan sets it out,
with port *P* for every game you start. Keep to the files the plan says are yours; where you must change another's,
make it one line. Prove it with your part of `test-overworld.ps1` on seeds 9 and 1, look at every picture, and say
plainly what was not tried. You are asked to commit on your branch as you go, push that branch and open a pull
request: that is the asking CLAUDE.md's rule 6 wants, for your branch alone. Never merge, push `master` or upload to
Steam; those are asked of the user. Work through to the pull request without stopping to ask."

The paragraph says outright what a thread may do by itself. Told only to "commit as CLAUDE.md says", a thread reading
rule 6 to the letter stops before its first push.

## Decided (2026-12-21)

1. **After the castle falls** the game goes on, with an ending of our own; the game's win screen is not called.
2. **No art of our own.** The story is told with the game's monsters (above, "Who the enemy is").
3. **Four places** open the gate: the four near the town.
4. **One woodlot** by the town has the trees that can be felled.

## Not in this plan

Houses that can be gone into, trade (selling), co-op in an Adventure, Delver HD's look outdoors, a chest that keeps
things, and the castle seen from outside matching the one inside.
